package com.crystaelix.simurail.addon.client.bbmodel;

import com.crystaelix.simurail.addon.SteamWheel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * 解析 Blockbench 组 UUID 上的 linear 位移/旋转/缩放。
 * Parsed Generic clips: linear position/rotation/scale on group UUIDs.
 */
public final class BbModelAnimation {

	public static final int MAX_CLIPS = 32;
	public static final int MAX_BONES = 256;
	public static final int MAX_KEYS = 256;

	private static final Pattern NUMBER = Pattern.compile("^-?\\d+(\\.\\d+)?([eE][+-]?\\d+)?$");
	private static final float[] ZERO = {0, 0, 0};
	private static final float[] ONE = {1, 1, 1};

	private final String name;
	private final double length;
	private final boolean loop;
	private final Map<String, Bone> bones;
	private Map<String, String> steamGroups = Map.of();
	private Map<String, C571Gear.Transform> steamPose = Map.of();
	private BbModelAnimation layout = this;
	private BbModelAnimation neutral, reverse, smallWheels;
	private SteamWheel.Frame phase;

	// The group union is stable across the entire travel range, including zero.
	void bindTracks(List<BbModelAnimation> clips) {
		if (!name.endsWith("_forward") || name.equals("c571_forward")) return;
		String prefix = name.substring(0, name.length() - "forward".length());
		for (var clip : clips) {
			if (clip.name.equals(prefix + "neutral")) neutral = clip;
			if (clip.name.equals(prefix + "reverse")) reverse = clip;
			if (clip.name.equals(prefix + "roll")) smallWheels = clip;
		}
	}

	// Resolve names only when importing the model. Pose plans remain keyed by the
	// immutable clip, while each bogey receives its own instantaneous joint state.
	void bindSteam(Map<String, JsonObject> groups) {
		if (!name.equals("c571_forward")) return;
		var names = new LinkedHashMap<String, String>();
		groups.forEach((id, group) -> {
			String label = string(group, "name", "");
			if (bones.containsKey(id) || label.equals("从轮")) names.put(id, label);
		});
		steamGroups = Map.copyOf(names);
	}

	BbModelAnimation layout() { return layout; }

	BbModelAnimation steam(SteamWheel.Frame frame) {
		if (steamGroups.isEmpty() && (neutral == null || reverse == null) && smallWheels == null) return this;
		var result = new BbModelAnimation(name, length, loop, bones);
		result.layout = this;
		result.steamGroups = steamGroups;
		if (!steamGroups.isEmpty()) result.steamPose = C571Gear.sample(frame);
		else result.phase = frame;
		return result;
	}

	private C571Gear.Transform motion(String uuid) {
		if (steamPose.isEmpty()) return null;
		String group = steamGroups.get(uuid);
		return group == null ? null : steamPose.get(group);
	}

	private BbModelAnimation(String name, double length, boolean loop, Map<String, Bone> bones) {
		this.name = name;
		this.length = length;
		this.loop = loop;
		this.bones = bones;
	}

	public String name() {
		return name;
	}

	public double length() {
		return length;
	}

	public boolean loop() {
		return loop;
	}

	public boolean isPlayable() {
		return length > 1.0e-4 && !bones.isEmpty();
	}

	private enum Component { POSITION, ROTATION, SCALE }

	private float[] key(String id, double time, Component channel) {
		var bone = bones.get(id);
		if (bone == null) return channel == Component.SCALE ? ONE.clone() : ZERO.clone();
		return switch (channel) {
			case POSITION -> bone.position.sample(wrap(time), ZERO);
			case ROTATION -> bone.rotation.sample(wrap(time), ZERO);
			case SCALE -> bone.scale.sample(wrap(time), ONE);
		};
	}

	private float[] channel(String id, double time, Component channel) {
		if (phase == null) return key(id, time, channel);
		var small = layout.smallWheels;
		if (small != null && small.bones.containsKey(id)) {
			return small.key(id, phase.rolling() * small.length, channel);
		}
		var mid = layout.neutral;
		if (mid == null || layout.reverse == null) return key(id, time, channel);
		var end = phase.travel() < 0 ? layout.reverse : layout;
		double weight = Math.min(1, Math.abs(phase.travel()));
		var from = mid.key(id, phase.turns() * mid.length, channel);
		if (weight == 0) return from;
		var to = end.key(id, phase.turns() * end.length, channel);
		if (weight == 1) return to;
		for (int i = 0; i < 3; i++) {
			double delta = to[i] - from[i];
			if (channel == Component.ROTATION) delta = Math.IEEEremainder(delta, 360);
			from[i] += (float)(delta * weight);
		}
		return from;
	}

	public float[] position(String uuid, double time) {
		var pose = motion(uuid);
		if (pose != null) return new float[]{0, pose.y(), pose.z()};
		return channel(uuid, time, Component.POSITION);
	}

	public float[] rotation(String uuid, double time) {
		var pose = motion(uuid);
		if (pose != null) return new float[]{pose.rx(), 0, 0};
		return channel(uuid, time, Component.ROTATION);
	}

	public float[] scale(String uuid, double time) {
		return channel(uuid, time, Component.SCALE);
	}

	public boolean animates(String uuid) {
		return uuid != null && (bones.containsKey(uuid) || steamGroups.containsKey(uuid)
				|| layout.neutral != null && layout.neutral.bones.containsKey(uuid)
				|| layout.reverse != null && layout.reverse.bones.containsKey(uuid)
				|| layout.smallWheels != null && layout.smallWheels.bones.containsKey(uuid));
	}

	public double wrap(double time) {
		if(!Double.isFinite(time)) return 0;
		if(length <= 1.0e-4) return 0;
		if(loop) {
			double wrapped = time % length;
			return wrapped < 0 ? wrapped + length : wrapped;
		}
		return Math.max(0, Math.min(length, time));
	}

	public static List<BbModelAnimation> parse(JsonArray array) {
		if(array == null || array.isEmpty()) return List.of();
		List<BbModelAnimation> clips = new ArrayList<>();
		int limit = Math.min(array.size(), MAX_CLIPS);
		for(int i = 0; i < limit; i++) {
			JsonElement raw = array.get(i);
			if(!raw.isJsonObject()) continue;
			BbModelAnimation clip = parseClip(raw.getAsJsonObject());
			if(clip != null && clip.isPlayable()) clips.add(clip);
		}
		for (var clip : clips) clip.bindTracks(clips);
		return List.copyOf(clips);
	}

	public static BbModelAnimation find(List<BbModelAnimation> clips, String name) {
		if(clips == null || clips.isEmpty()) return null;
		if(name != null && !name.isBlank()) {
			for(BbModelAnimation clip : clips) {
				if(name.equalsIgnoreCase(clip.name)) return clip;
			}
		}
		return clips.getFirst();
	}

	private static BbModelAnimation parseClip(JsonObject object) {
		String name = string(object, "name", "");
		double length = number(object.get("length"), 0);
		if(!Double.isFinite(length) || length <= 0 || length > 600) return null;
		String loopValue = string(object, "loop", "once").toLowerCase(Locale.ROOT);
		boolean loop = "loop".equals(loopValue) || "true".equals(loopValue);
		JsonElement rawAnimators = object.get("animators");
		if(rawAnimators == null || !rawAnimators.isJsonObject()) return null;
		Map<String, Bone> bones = new LinkedHashMap<>();
		int count = 0;
		for(var entry : rawAnimators.getAsJsonObject().entrySet()) {
			if(count >= MAX_BONES) break;
			String uuid = entry.getKey();
			if(uuid == null || uuid.isBlank() || !entry.getValue().isJsonObject()) continue;
			Bone bone = parseBone(entry.getValue().getAsJsonObject());
			if(bone == null) continue;
			bones.put(uuid, bone);
			count++;
		}
		if(bones.isEmpty()) return null;
		if(name.isBlank()) name = "animation";
		return new BbModelAnimation(name, length, loop, Map.copyOf(bones));
	}

	private static Bone parseBone(JsonObject object) {
		JsonArray keyframes = object.getAsJsonArray("keyframes");
		if(keyframes == null || keyframes.isEmpty()) return null;
		Channel position = Channel.empty();
		Channel rotation = Channel.empty();
		Channel scale = Channel.empty();
		for(JsonElement raw : keyframes) {
			if(!raw.isJsonObject()) continue;
			JsonObject key = raw.getAsJsonObject();
			String channel = string(key, "channel", "").toLowerCase(Locale.ROOT);
			double time = number(key.get("time"), 0);
			if(!Double.isFinite(time) || time < 0 || time > 600) continue;
			float[] values = point(key.get("data_points"));
			if(values == null) continue;
			switch(channel) {
				case "position" -> position.add(time, values);
				case "rotation" -> rotation.add(time, values);
				case "scale" -> scale.add(time, values);
				default -> { }
			}
		}
		position.sort();
		rotation.sort();
		scale.sort();
		if(position.isEmpty() && rotation.isEmpty() && scale.isEmpty()) return null;
		return new Bone(position, rotation, scale);
	}

	private static float[] point(JsonElement raw) {
		if(raw == null || !raw.isJsonArray() || raw.getAsJsonArray().isEmpty()) return null;
		JsonElement first = raw.getAsJsonArray().get(0);
		if(first == null || !first.isJsonObject()) return null;
		JsonObject point = first.getAsJsonObject();
		return new float[] {component(point, "x"), component(point, "y"), component(point, "z")};
	}

	private static float component(JsonObject point, String key) {
		JsonElement value = point.get(key);
		if(value == null || !value.isJsonPrimitive()) return 0;
		try {
			if(value.getAsJsonPrimitive().isNumber()) return value.getAsFloat();
			String text = value.getAsString().trim();
			if(text.isEmpty() || !NUMBER.matcher(text).matches()) return 0;
			return Float.parseFloat(text);
		}
		catch(RuntimeException ignored) {
			return 0;
		}
	}

	private static String string(JsonObject object, String key, String fallback) {
		JsonElement value = object.get(key);
		if(value == null || !value.isJsonPrimitive()) return fallback;
		try {
			String text = value.getAsString();
			return text == null || text.isBlank() ? fallback : text;
		}
		catch(RuntimeException ignored) {
			return fallback;
		}
	}

	private static double number(JsonElement value, double fallback) {
		if(value == null || !value.isJsonPrimitive()) return fallback;
		try {
			if(value.getAsJsonPrimitive().isNumber()) return value.getAsDouble();
			String text = value.getAsString().trim();
			if(text.isEmpty() || !NUMBER.matcher(text).matches()) return fallback;
			return Double.parseDouble(text);
		}
		catch(RuntimeException ignored) {
			return fallback;
		}
	}

	private record Bone(Channel position, Channel rotation, Channel scale) { }

	private static final class Channel {
		private final List<Key> keys = new ArrayList<>();

		static Channel empty() {
			return new Channel();
		}

		void add(double time, float[] values) {
			if(keys.size() >= MAX_KEYS) return;
			keys.add(new Key(time, values[0], values[1], values[2]));
		}

		void sort() {
			keys.sort((a, b) -> Double.compare(a.time, b.time));
		}

		boolean isEmpty() {
			return keys.isEmpty();
		}

		float[] sample(double time, float[] fallback) {
			if(keys.isEmpty()) return fallback.clone();
			if(keys.size() == 1 || time <= keys.getFirst().time) {
				return keys.getFirst().values();
			}
			Key last = keys.getLast();
			if(time >= last.time) return last.values();
			for(int i = 1; i < keys.size(); i++) {
				Key next = keys.get(i);
				if(time > next.time) continue;
				Key prev = keys.get(i - 1);
				double span = next.time - prev.time;
				float t = span <= 1.0e-8 ? 1f : (float)((time - prev.time) / span);
				return new float[] {
						prev.x + (next.x - prev.x) * t,
						prev.y + (next.y - prev.y) * t,
						prev.z + (next.z - prev.z) * t
				};
			}
			return last.values();
		}
	}

	private record Key(double time, float x, float y, float z) {
		float[] values() {
			return new float[] {x, y, z};
		}
	}
}

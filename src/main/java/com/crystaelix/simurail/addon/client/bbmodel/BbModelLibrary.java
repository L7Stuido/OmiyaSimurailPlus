package com.crystaelix.simurail.addon.client.bbmodel;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import org.joml.Matrix4f;
import com.crystaelix.simurail.addon.client.bbmodel.TrainModelFrame.*;
import org.joml.Vector3f;
import com.crystaelix.simurail.addon.GangwaySpan;
import com.crystaelix.simurail.addon.SteamWheel;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.crystaelix.simurail.addon.bbmodel.BbModelPackages;
import com.crystaelix.simurail.addon.bbmodel.BlueprintModelArchive;
import java.util.function.Supplier;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * 客户端 Blockbench Generic 加载器：静态 mesh、组动画、安装服务器包。
 * Client Generic loader: mesh, group animation, and installing server packages.
 */
public final class BbModelLibrary {

	/** Bake the visible rest pose once. The car end is the minimum Z plane. */
	public static boolean renderGangway(String id, GangwaySpan span, PoseStack pose,
			MultiBufferSource buffers, int light, int overlay) {
		Model model = MODELS.get(id);
		if (model == null || !model.isRenderable()) return false;
		for (Texture texture : model.textures) texture.prepare();
		if (model.gangway == null) model.gangway = new GangwayMesh(model);
		model.gangway.draw(span, pose.last(), buffers, light, overlay);
		return true;
	}

	private record GangwayVertex(Vector3f point, float u, float v) {}

	private static final class GangwayDepth {
		float start = Float.POSITIVE_INFINITY;
		float end = Float.NEGATIVE_INFINITY;
		float curtainEnd = Float.NEGATIVE_INFINITY;

		void include(Vector3f point) {
			start = Math.min(start, point.z);
			end = Math.max(end, point.z);
			if (point.y > GangwaySpan.HEIGHT) curtainEnd = Math.max(curtainEnd, point.z);
		}
	}

	private static final class GangwayMesh {
		private final Map<Texture, List<GangwayVertex>> vertices = new LinkedHashMap<>();


		GangwayMesh(Model model) {
			var depth = new GangwayDepth();
			model.visit(new PoseStack(), null, 0, null, (index, stack) -> {
				for (var batch : model.geometry.get(index).batches) {
					var target = vertices.computeIfAbsent(batch.texture, key -> new ArrayList<>());
					for (var q : batch.quads) {
						for (var v : List.of(q.a, q.b, q.c, q.d)) {
							var point = stack.last().pose().transformPosition(new Vector3f(v.x(), v.y(), v.z()));
							depth.include(point);
							target.add(new GangwayVertex(point, v.u(), v.v()));
						}
					}
				}
			});
			// A projecting tread must not hold the flexible curtain short of the seal.
			float start = depth.start;
			float end = GangwaySpan.contactDepth(start, depth.end, depth.curtainEnd);
			for (var group : vertices.values()) {
				for (var vertex : group) {
					var point = vertex.point;
					point.z = end - start < 1e-6 ? 1 : Math.min(1, (point.z - start) / (end - start));
				}
			}
		}

		void draw(GangwaySpan span, PoseStack.Pose pose, MultiBufferSource buffers, int light, int overlay) {
			var corners = new Vector3f[]{new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
			var normal = new Vector3f();
			var edge = new Vector3f();
			for (var entry : vertices.entrySet()) {
				var buffer = buffers.getBuffer(entry.getKey().renderType());
				var list = entry.getValue();
				for (int i = 0; i < list.size(); i += 4) {
					for (int k = 0; k < 4; k++) {
						var p = list.get(i + k).point;
						span.pointInto(p.x, p.y, p.z, corners[k]);
					}
					corners[1].sub(corners[0], normal).cross(corners[2].sub(corners[0], edge));
					if (normal.lengthSquared() < 1e-16f) continue;
					normal.normalize();
					for (int k = 0; k < 4; k++) {
						var v = list.get(i + k);
						var point = corners[k];
						buffer.addVertex(pose, point.x, point.y, point.z).setColor(0xffffffff)
								.setUv(v.u, v.v).setOverlay(overlay).setLight(light)
								.setNormal(pose, normal.x, normal.y, normal.z);
					}
				}
			}
		}
	}


	public static final Path CONFIG_DIRECTORY = Path.of("omiya_simurail", "models");
	public static final long MAX_MODEL_BYTES = com.crystaelix.simurail.addon.bbmodel.BbModelPackages.MAX_PACKAGE_BYTES;
	public static final int MAX_ELEMENTS = 1024;
	public static final int MAX_TEXTURES = 32;
	/** Bounds for Generic mesh data.  They keep malformed imports from creating
	 * unbounded vertex/face lists while still covering ordinary Blockbench
	 * exports (including the larger bogey meshes shipped by Railways). */
	private static final int MAX_MESH_VERTICES = 8192;
	private static final int MAX_MESH_FACES = 8192;
	private static final int MAX_MESH_FACE_VERTICES = 64;
	private static final Pattern SAFE_ID = Pattern.compile("[^a-z0-9._-]+");
	private static final Map<String, Model> MODELS = new ConcurrentHashMap<>();
	private static final Map<Path, String> SOURCE_IDS = new ConcurrentHashMap<>();
	private static final AtomicLong TEXTURE_GENERATION = new AtomicLong();
	private static final Pattern PERSISTED_ID = Pattern.compile("[a-z0-9._-]+-[0-9a-f]{16}");
	/*
	 * Directory loading is intentionally cached. FreeBogeyRenderer can ask for a
	 * configured model while rendering; scanning the filesystem and re-registering
	 * runtime textures every frame would otherwise be expensive. Explicit
	 * reload/clear calls invalidate the cache when a resource/config reload is
	 * requested.
	 */
	private static volatile boolean configuredLoaded;
	private static volatile List<String> configuredModelIds = List.of();
	private static final ConcurrentLinkedQueue<ResourceLocation> PENDING_RELEASES = new ConcurrentLinkedQueue<>();

	private BbModelLibrary() {}

	/** Imports one .bbmodel file and returns its stable, safe model id. */
	public static String importFile(Path file) throws IOException {
		return importFile(file, null);
	}

	/**
	 * Imports a model selected outside the game directory and keeps a client-side
	 * copy in {@code config/omiya_simurail/models}.  The copy is placed in a
	 * package directory named after a content-addressed id, so the NBT id remains
	 * valid after a client restart and two files with the same name cannot
	 * overwrite each other's textures.  External texture references are copied
	 * only when they resolve below the source model's directory; embedded textures
	 * need no extra file.
	 */
	public static synchronized String importPersistentFile(Path file) throws IOException {
		Objects.requireNonNull(file, "file");
		Path source = file.toAbsolutePath().normalize();
		validateSource(source);
		String id = persistentId(source);
		Path config = configuredDirectory();
		Path packageDir = config.resolve(id).normalize();
		if(!packageDir.startsWith(config)) {
			throw new IOException("invalid persistent model id");
		}
		Files.createDirectories(packageDir);

		// Keep the original filename so relative texture paths in the Generic
		// model remain meaningful inside the package directory.
		String fileName = source.getFileName().toString();
		Path targetModel = packageDir.resolve(fileName).normalize();
		if(!targetModel.startsWith(packageDir)) {
			throw new IOException("invalid bbmodel filename");
		}
		copyReferencedTextures(source, packageDir);
		if(!source.equals(targetModel)) {
			Files.copy(source, targetModel, StandardCopyOption.REPLACE_EXISTING);
		}
		// Register the copied path with an explicit id.  This also refreshes an
		// already loaded model when the user imports a newer revision.
		return importFile(targetModel, id);
	}

	private static String importFile(Path file, String preferredId) throws IOException {
		Objects.requireNonNull(file, "file");
		Path source = file.toAbsolutePath().normalize();
		validateSource(source);
		JsonObject root;
		try(Reader reader = Files.newBufferedReader(source, StandardCharsets.UTF_8)) {
			JsonElement parsed = JsonParser.parseReader(reader);
			if(!parsed.isJsonObject()) throw new IOException("bbmodel root must be an object");
			root = parsed.getAsJsonObject();
		}
		String id = preferredId == null || preferredId.isBlank()
				? SOURCE_IDS.computeIfAbsent(source, p -> uniqueId(p.getFileName().toString()))
				: preferredId;
		SOURCE_IDS.put(source, id);
		Model model;
		try {
			model = Model.parse(id, source.getParent(), root, TEXTURE_GENERATION.incrementAndGet());
		}
		catch(RuntimeException e) {
			throw new IOException("invalid bbmodel " + source.getFileName() + ": " + e.getMessage(), e);
		}
		Model old = MODELS.put(id, model);
		if(old != null) old.close();
		if(isConfiguredModelPath(source)) {
			configuredLoaded = false;
		}
		return id;
	}

	private static void validateSource(Path source) throws IOException {
		if(!Files.isRegularFile(source)) {
			throw new IOException("bbmodel file does not exist: " + source);
		}
		if(!source.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".bbmodel")) {
			throw new IOException("file is not a .bbmodel: " + source.getFileName());
		}
		long size = Files.size(source);
		if(size > MAX_MODEL_BYTES) {
			throw new IOException("bbmodel exceeds " + MAX_MODEL_BYTES + " bytes");
		}
	}

	public static Path configuredDirectory() {
		return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve(CONFIG_DIRECTORY)
				.toAbsolutePath().normalize();
	}

	private static String persistentId(Path source) throws IOException {
		validateSource(source);
		String stem = source.getFileName().toString().replaceFirst("(?i)\\.bbmodel$", "").toLowerCase(Locale.ROOT);
		stem = SAFE_ID.matcher(stem).replaceAll("_");
		if(stem.isBlank()) stem = "model";
		if(stem.length() > 48) stem = stem.substring(0, 48);
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			List<ExternalTexture> externalTextures = referencedTextures(source);
			byte[] hash;
			if(externalTextures.isEmpty()) {
				/* Keep the pre-texture-ID format for models that have no external
				 * assets. Existing directly placed files and saved bogies therefore
				 * retain their old model id across this upgrade. */
				hash = digest.digest(Files.readAllBytes(source));
			}
			else {
				updateDigest(digest, source);
				for(ExternalTexture texture : externalTextures) {
				byte[] relativeName = portablePath(texture.relative()).getBytes(StandardCharsets.UTF_8);
				updateDigestLength(digest, relativeName.length);
				digest.update(relativeName);
				updateDigest(digest, texture.source());
				}
				hash = digest.digest();
			}
			StringBuilder suffix = new StringBuilder(16);
			for(int i = 0; i < 8; i++) suffix.append(String.format(Locale.ROOT, "%02x", hash[i]));
			return stem + "-" + suffix;
		}
		catch(NoSuchAlgorithmException e) {
			throw new IOException("SHA-256 is unavailable", e);
		}
	}

	private static void copyReferencedTextures(Path source, Path packageDir) throws IOException {
		for(ExternalTexture texture : referencedTextures(source)) {
			Path target = packageDir.resolve(texture.relative()).normalize();
			if(!target.startsWith(packageDir)) continue;
			Files.createDirectories(target.getParent());
			if(!texture.source().equals(target)) {
				Files.copy(texture.source(), target, StandardCopyOption.REPLACE_EXISTING);
			}
		}
	}

	private static List<ExternalTexture> referencedTextures(Path source) throws IOException {
		JsonObject root;
		try(Reader reader = Files.newBufferedReader(source, StandardCharsets.UTF_8)) {
			JsonElement parsed = JsonParser.parseReader(reader);
			if(!parsed.isJsonObject()) throw new IOException("bbmodel root must be an object");
			root = parsed.getAsJsonObject();
		}
		JsonElement rawTextures = root.get("textures");
		if(rawTextures == null || !rawTextures.isJsonArray()) return List.of();
		JsonArray textures = rawTextures.getAsJsonArray();
		Path sourceDir = source.getParent().toAbsolutePath().normalize();
		Map<String, ExternalTexture> found = new LinkedHashMap<>();
		MaterialImages layout = new MaterialImages(root);
		for(int index = 0; index < textures.size(); index++) {
			var slot = layout.slots.get(index);
			var texture = slot.json();
			String sourceField = texture.has("source") && texture.get("source").isJsonPrimitive()
					? texture.get("source").getAsString().stripLeading() : "";
			List<String> references = new ArrayList<>();
			if(!sourceField.regionMatches(true, 0, "data:image/", 0, 11)) references.add(textureReference(texture));
			for(boolean normal : List.of(true, false)) references.addAll(layout.sidecars(index, normal));
			for(String name : references) {
				Path relative = MaterialImages.safePath(name);
				if(relative == null) continue;
				Path file = sourceDir.resolve(relative);
				if(Files.isRegularFile(file) && file.toRealPath().startsWith(sourceDir.toRealPath())
						&& Files.size(file) <= MAX_MODEL_BYTES)
					found.putIfAbsent(portablePath(relative), new ExternalTexture(relative, file));
			}
		}
		long total = Files.size(source);
		for(var texture : found.values()) total += Files.size(texture.source());
		if(total > MAX_MODEL_BYTES) throw new IOException("Model package exceeds 50 MiB");
		List<ExternalTexture> result = new ArrayList<>(found.values());
		result.sort(Comparator.comparing(texture -> portablePath(texture.relative())));
		return List.copyOf(result);
	}

	private static void updateDigest(MessageDigest digest, Path file) throws IOException {
		updateDigestLength(digest, Files.size(file));
		try(InputStream input = Files.newInputStream(file)) {
			byte[] buffer = new byte[8192];
			for(int read; (read = input.read(buffer)) >= 0;) {
				if(read > 0) digest.update(buffer, 0, read);
			}
		}
	}

	private static void updateDigestLength(MessageDigest digest, long value) {
		for(int shift = 56; shift >= 0; shift -= 8) {
			digest.update((byte)(value >>> shift));
		}
	}

	private static String portablePath(Path path) {
		StringBuilder result = new StringBuilder();
		for(Path segment : path) {
			if(!result.isEmpty()) result.append('/');
			result.append(segment);
		}
		return result.toString();
	}

	private record ExternalTexture(Path relative, Path source) { }

	/** Blockbench exports use relative_path, name, or (in older versions) path. */
	static String textureReference(JsonObject texture) {
		for(String key : List.of("relative_path", "name", "path", "source")) {
			JsonElement value = texture.get(key);
			if(value != null && value.isJsonPrimitive()) {
				String candidate = value.getAsString();
				if(!candidate.isBlank()) return candidate;
			}
		}
		return "";
	}

	static byte[] embeddedTextureBytes(String source) throws IOException {
		String normalized = source == null ? "" : source.trim();
		int base64Marker = normalized.toLowerCase(Locale.ROOT).indexOf("base64,");
		if(!normalized.regionMatches(true, 0, "data:image/", 0, 11) || base64Marker < 0) return null;
		byte[] bytes = Base64.getDecoder().decode(normalized.substring(base64Marker + 7));
		if(bytes.length > MAX_MODEL_BYTES) throw new IOException("embedded texture is too large");
		return bytes;
	}

	private static final Map<String, Long> retryAfter = new ConcurrentHashMap<>();

	/** Renderers request one package. Loose legacy files still use the directory scan. */
	public static void loadRequested(String id) {
		if (MODELS.containsKey(id)) return;
		if (!BbModelPackages.isId(id)) {
			loadConfiguredModels();
			return;
		}
		long now = System.nanoTime();
		Long last = retryAfter.get(id);
		if (last != null && now - last < 8_000_000_000L) return;
		retryAfter.put(id, now);
		Path dir = configuredDirectory();
		try {
			Path file = findPackageModel(dir.resolve(id));
			if (file != null) {
				importFile(file, id);
				retryAfter.remove(id);
				return;
			}
			if (Files.isDirectory(dir)) {
				try (var files = Files.list(dir)) {
					for (var loose : files.filter(Files::isRegularFile).toList()) {
						if (loose.toString().toLowerCase(Locale.ROOT).endsWith(".bbmodel") && persistentId(loose).equals(id)) {
							importFile(loose, id);
							return;
						}
					}
				}
			}
		} catch (IOException ignored) {
			// Renderers fall back to a server request.
		}
	}

	/** Loads every .bbmodel from config/omiya_simurail/models. */
	public static synchronized List<String> loadConfiguredModels() {
		if(configuredLoaded) return configuredModelIds;
		Path dir = configuredDirectory();
		try { Files.createDirectories(dir); } catch(IOException ignored) {
			configuredModelIds = List.of();
			configuredLoaded = true;
			return configuredModelIds;
		}
		List<String> loaded = new ArrayList<>();
		try(var stream = Files.walk(dir, 8)) {
			stream.filter(p -> Files.isRegularFile(p)
					&& p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".bbmodel"))
				.sorted(Comparator.comparing(Path::toString)).forEach(p -> {
					try {
						String preferred = configuredPreferredId(p, dir);
						String id = importFile(p, preferred);
						if(!loaded.contains(id)) loaded.add(id);
					} catch(IOException | RuntimeException ignored) { }
				});
		}
		catch(IOException | RuntimeException ignored) { }
		configuredModelIds = List.copyOf(loaded);
		configuredLoaded = true;
		return configuredModelIds;
	}

	private static String configuredPreferredId(Path model, Path directory) throws IOException {
		try {
			Path relative = directory.relativize(model);
			if(relative.getNameCount() >= 2) {
				String candidate = relative.getName(relative.getNameCount() - 2).toString();
				if(PERSISTED_ID.matcher(candidate).matches()) return candidate;
			}
		}
		catch(RuntimeException ignored) { }
		// Directly placed files also need an id that survives scan-order changes.
		// Matching model bytes on another client therefore produce the same id,
		// which keeps saved bogies and Sable blueprints portable.
		return persistentId(model);
	}

	/** Releases previously loaded files and loads the current config directory. */
	public static List<String> reloadConfiguredModels() {
		clear();
		return loadConfiguredModels();
	}

	/** Stage a directly placed model and its adjacent images before offering it to another client. */
	public static synchronized String ensureConfiguredPackage(String id) throws IOException {
		if (hasConfiguredPackage(id)) return id;
		for (var source : SOURCE_IDS.entrySet()) {
			if (source.getValue().equals(id) && isConfiguredModelPath(source.getKey()) && Files.isRegularFile(source.getKey()))
				return importPersistentFile(source.getKey());
		}
		throw new IOException("Missing model package: " + id);
	}

	public static boolean hasConfiguredPackage(String id) {
		if(id == null || id.isBlank()) return false;
		try {
			Path dir = configuredDirectory().resolve(id).normalize();
			return dir.startsWith(configuredDirectory()) && findPackageModel(dir) != null;
		}
		catch(RuntimeException ignored) {
			return false;
		}
	}

	public static byte[] exportConfiguredPackage(String id) throws IOException {
		Path dir = configuredDirectory().resolve(id).normalize();
		if(!dir.startsWith(configuredDirectory()) || findPackageModel(dir) == null) {
			throw new IOException("missing local model package");
		}
		return com.crystaelix.simurail.addon.bbmodel.BbModelPackages.zip(dir);
	}

	public static synchronized void installConfiguredPackage(String id, byte[] zip) throws IOException {
		Path root = configuredDirectory();
		Files.createDirectories(root);
		Path dir = root.resolve(id).normalize();
		if(!dir.startsWith(root)) throw new IOException("invalid model id");
		var archive = new net.minecraft.nbt.CompoundTag();
		archive.putByteArray(id, zip);
		BlueprintModelArchive.install(archive, root, true);
		Path model = findPackageModel(dir);
		if(model == null) throw new IOException("downloaded package has no bbmodel");
		importFile(model, id);
		if(!configuredModelIds.contains(id)) {
			java.util.ArrayList<String> next = new java.util.ArrayList<>(configuredModelIds);
			next.add(id);
			configuredModelIds = List.copyOf(next);
		}
	}

	private static Path findPackageModel(Path dir) {
		try {
			return com.crystaelix.simurail.addon.bbmodel.BbModelPackages.findBbmodel(dir);
		}
		catch(IOException | RuntimeException ignored) {
			return null;
		}
	}

	public static List<String> getModelIds() {
		List<String> result = new ArrayList<>(MODELS.keySet());
		Collections.sort(result);
		return List.copyOf(result);
	}

	public static boolean remove(String id) {
		Model model = MODELS.remove(id);
		if(model == null) return false;
		model.close();
		SOURCE_IDS.values().removeIf(id::equals);
		configuredLoaded = false;
		return true;
	}

	/** Invalidates all model and runtime texture resources, useful on reload. */
	public static void clear() {
		for(Model model : MODELS.values()) model.close();
		MODELS.clear();
		SOURCE_IDS.clear();
		configuredModelIds = List.of();
		configuredLoaded = false;
	}

	/** Releases GPU textures and their runtime resources on the client thread. */
	public static void tickClient() {
		Minecraft minecraft = Minecraft.getInstance();
		if(minecraft == null || !minecraft.isSameThread()) return;
		ResourceLocation id;
		while((id = PENDING_RELEASES.poll()) != null) {
			try {
				minecraft.getTextureManager().release(id);
			}
			catch(RuntimeException ignored) { }
			finally { ModelTexturePack.release(id); }
		}
	}

	static Model model(String id) { return MODELS.get(id); }

	public static boolean contains(String id) { return MODELS.containsKey(id); }
	public static boolean isRenderable(String id) {
		Model model = MODELS.get(id);
		return model != null && model.isRenderable();
	}

	/** Renders a model in Blockbench pixel coordinates (1/16 block per pixel). */
	public static boolean render(String id, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
		return render(id, poseStack, buffers, light, overlay, null, 0);
	}

	public static boolean render(String id, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay,
			String animation, double time) {
		return renderBogey(id, poseStack, buffers, light, overlay, animation, time, null);
	}

	public static boolean renderBogey(String id, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay,
			String animation, double time, Supplier<Matrix4f> bodyPose) {
		return renderBogey(id, poseStack, buffers, light, overlay, animation, time, bodyPose, false);
	}

	public static boolean renderSteamBogey(String id, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
			String animation, SteamWheel.Frame frame, Supplier<Matrix4f> bodyPose) {
		return renderSteamBogey(id, pose, buffers, light, overlay, animation, frame, bodyPose, null);
	}

	public static boolean renderSteamBogey(String id, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
			String animation, SteamWheel.Frame frame, Supplier<Matrix4f> bodyPose, BlockEntity bogey) {
		Model model = MODELS.get(id);
		if (model == null || !model.isRenderable()) return false;
		Matrix4f body = bodyPose != null && model.hasLinks() ? bodyPose.get() : null;
		var clip = model.animation(animation);
		model.render(pose, buffers, light, overlay, clip == null ? null : clip.steam(frame),
				steamTime(clip, frame), body, BogeyVertexBuffer.supportsDirectDraw(), bogey);
		return true;
	}

	static double steamTime(BbModelAnimation clip, SteamWheel.Frame frame) {
		if (clip == null) return 0;
		return clip.length() * (clip.name().endsWith("_roll") ? frame.rolling() : frame.turns());
	}

	public static boolean renderWorldBogey(String id, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay,
			String animation, double time, Supplier<Matrix4f> bodyPose) {
		return renderBogey(id, poseStack, buffers, light, overlay, animation, time, bodyPose, BogeyVertexBuffer.supportsDirectDraw());
	}

	private static boolean renderBogey(String id, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay,
			String animation, double time, Supplier<Matrix4f> bodyPose, boolean gpu) {
		return renderMountedBogey(id, poseStack, buffers, light, overlay, animation, time, bodyPose, null, gpu);
	}

	public static boolean renderMountedBogey(String id, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay,
			String animation, double time, Supplier<Matrix4f> bodyPose, BlockEntity bogey) {
		return renderMountedBogey(id, poseStack, buffers, light, overlay, animation, time, bodyPose, bogey,
				bogey != null && BogeyVertexBuffer.supportsDirectDraw());
	}

	private static boolean renderMountedBogey(String id, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay,
			String animation, double time, Supplier<Matrix4f> bodyPose, BlockEntity bogey, boolean gpu) {
		Model model = MODELS.get(id);
		if(model == null || !model.isRenderable()) return false;
		Matrix4f body = bodyPose != null && !model.links.isEmpty() ? bodyPose.get() : null;
		model.render(poseStack, buffers, light, overlay, model.animation(animation), time, body, gpu, bogey);
		return true;
	}

	public static List<String> animationNames(String id) {
		Model model = MODELS.get(id);
		if(model == null) return List.of();
		List<String> names = new ArrayList<>(model.animations.size());
		for(BbModelAnimation clip : model.animations) names.add(clip.name());
		return List.copyOf(names);
	}

	public static double animationLength(String id, String animation) {
		Model model = MODELS.get(id);
		if(model == null) return 0;
		BbModelAnimation clip = BbModelAnimation.find(model.animations, animation);
		return clip == null ? 0 : clip.length();
	}

	private static String uniqueId(String name) {
		String stem = name.replaceFirst("(?i)\\.bbmodel$", "").toLowerCase(Locale.ROOT);
		stem = SAFE_ID.matcher(stem).replaceAll("_");
		if(stem.isBlank()) stem = "model";
		String id = stem;
		int i = 2;
		while(MODELS.containsKey(id)) id = stem + "_" + i++;
		return id;
	}

	private static boolean isConfiguredModelPath(Path source) {
		try {
			Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve(CONFIG_DIRECTORY)
					.toAbsolutePath().normalize();
			return source.startsWith(dir);
		}
		catch(RuntimeException ignored) {
			return false;
		}
	}

	private static boolean isFinite(float[] values) {
		for(float value : values) if(!Float.isFinite(value) || Math.abs(value) > 4096) return false;
		return true;
	}

	private static float number(JsonObject object, String key, float fallback) {
		JsonElement e = object.get(key);
		return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsFloat() : fallback;
	}

	private static float positiveDimension(JsonObject object, String key, float fallback) {
		float value = number(object, key, fallback);
		return Float.isFinite(value) && value > 0 && value <= 65536 ? value : fallback;
	}

	private static float[] vector(JsonObject object, String key, float[] fallback) {
		JsonElement e = object.get(key);
		return vectorValue(e, fallback);
	}

	private static float[] vectorValue(JsonElement e, float[] fallback) {
		if(e == null || !e.isJsonArray() || e.getAsJsonArray().size() < 3) return fallback.clone();
		try {
			JsonArray a = e.getAsJsonArray();
			return new float[] {a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
		}
		catch(RuntimeException ignored) {
			return fallback.clone();
		}
	}

	private static boolean enabled(JsonObject object, String key, boolean fallback) {
		JsonElement value = object.get(key);
		if(value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) return fallback;
		return value.getAsBoolean();
	}

	private static String uuid(JsonObject object) {
		for(String key : List.of("uuid", "id")) {
			JsonElement value = object.get(key);
			if(value != null && value.isJsonPrimitive()) {
				String id = value.getAsString();
				if(id != null && !id.isBlank()) return id;
			}
		}
		return "";
	}

	private static void transformAnimated(PoseStack pose, float[] origin, float[] rotation,
			BbModelAnimation clip, String uuid, double time, boolean mesh) {
		boolean animated = clip != null && clip.animates(uuid);
		float[] animPos = animated ? clip.position(uuid, time) : null;
		float[] animRot = animated ? clip.rotation(uuid, time) : null;
		float[] animScale = animated ? clip.scale(uuid, time) : null;
		boolean hasAnim = animPos != null && (animPos[0] != 0 || animPos[1] != 0 || animPos[2] != 0
				|| animRot[0] != 0 || animRot[1] != 0 || animRot[2] != 0
				|| animScale[0] != 1 || animScale[1] != 1 || animScale[2] != 1);
		if(!hasAnim) {
			if(mesh) transformMesh(pose, origin, rotation, "");
			else transform(pose, origin, rotation);
			return;
		}
		pose.translate(origin[0] + animPos[0], origin[1] + animPos[1], origin[2] + animPos[2]);
		float rx = rotation[0] + animRot[0];
		float ry = rotation[1] + animRot[1];
		float rz = rotation[2] + animRot[2];
		if(rx != 0) pose.mulPose(com.mojang.math.Axis.XP.rotation((float)Math.toRadians(rx)));
		if(ry != 0) pose.mulPose(com.mojang.math.Axis.YP.rotation((float)Math.toRadians(ry)));
		if(rz != 0) pose.mulPose(com.mojang.math.Axis.ZP.rotation((float)Math.toRadians(rz)));
		if(animScale[0] != 1 || animScale[1] != 1 || animScale[2] != 1) {
			pose.scale(animScale[0] == 0 ? 1e-4f : animScale[0],
					animScale[1] == 0 ? 1e-4f : animScale[1],
					animScale[2] == 0 ? 1e-4f : animScale[2]);
		}
		if(!mesh) pose.translate(-origin[0], -origin[1], -origin[2]);
	}

	/** Accept both Generic outliner's usual [x,y,z] rotation and the legacy
	 * {angle,axis} representation used by a few exporters. */
	private static float[] rotationVector(JsonObject object) {
		JsonElement raw = object.get("rotation");
		float[] rotation = vectorValue(raw, new float[] {0, 0, 0});
		if(raw != null && raw.isJsonObject()) {
			JsonObject r = raw.getAsJsonObject();
			if(r.has("x") || r.has("y") || r.has("z")) {
				rotation = new float[] {number(r, "x", 0), number(r, "y", 0), number(r, "z", 0)};
			}
			else {
				float angle = number(r, "angle", 0);
				if(!Float.isFinite(angle) || Math.abs(angle) > 3600) angle = 0;
				String axis = r.has("axis") && r.get("axis").isJsonPrimitive()
						? r.get("axis").getAsString().toLowerCase(Locale.ROOT) : "y";
				int index = "x".equals(axis) ? 0 : "z".equals(axis) ? 2 : 1;
				rotation[index] = angle;
			}
		}
		return rotation;
	}

	static final class Model {
		private final String id;
		private final List<Element> elements;
		private final List<Node> roots;
		private final List<Texture> textures;
		private final List<BbModelAnimation> animations;
		private final Map<Node, Link> links;
		private final List<Geometry> geometry;
		private final boolean renderable;
		private volatile boolean closed;
		private CeePantographSkin.Binding pantograph;
		private GpuPlan gpuPlan;
		private final boolean snowMarked;
		private List<List<SnowFace>> snowFaces;
		private GangwayMesh gangway;
		private boolean gpuUnavailable;
		private final Map<PoseMode, PosePlan> posePlans = new HashMap<>();
		private record PoseMode(BbModelAnimation clip, boolean linked) {}
		private record PosePlan(java.util.Set<Node> fixed, List<NodePose> rest) {}

		private Model(String id, List<Element> elements, List<Node> roots, List<Texture> textures,
				List<BbModelAnimation> animations) {
			this.id = id; this.elements = elements; this.roots = roots; this.textures = textures;
			this.animations = animations;
			this.links = Link.bind(roots);
			snowMarked = elements.stream().anyMatch(e -> e.snow != null);
			List<Geometry> meshes = new ArrayList<>();
			for(int i = 0; i < elements.size(); i++) meshes.add(elements.get(i).bake(i, textures));
			geometry = List.copyOf(meshes);
			renderable = roots.stream().anyMatch(node -> node.isRenderable(this));
		}

		static Model parse(String id, Path base, JsonObject root, long generation) throws IOException {
			return parseWithSource(id, MaterialImages.directory(base), root, generation);
		}

		static Model parseWithSource(String id, MaterialImages.Source source, JsonObject root, long generation) throws IOException {
			JsonElement rawResolution = root.get("resolution");
			JsonObject resolution = rawResolution != null && rawResolution.isJsonObject()
					? rawResolution.getAsJsonObject() : null;
			List<Texture> textures = parseTextures(id + "/" + generation, source, root, resolution);
			try {
				JsonArray array = root.getAsJsonArray("elements");
				if(array == null || array.size() > MAX_ELEMENTS) throw new IOException("bbmodel has too many elements");
				List<Element> elements = new ArrayList<>();
				Map<String, Integer> elementIds = new HashMap<>();
				for(JsonElement e : array) {
					if(!e.isJsonObject()) continue;
					int parsedIndex = elements.size();
					JsonObject object = e.getAsJsonObject();
					elements.add(Element.parse(object));
					for(String key : List.of("uuid", "id")) {
						JsonElement value = object.get(key);
						if(value != null && value.isJsonPrimitive()) {
							String alias = value.getAsString();
							if(!alias.isBlank()) elementIds.putIfAbsent(alias, parsedIndex);
						}
					}
				}
				/* Blockbench Generic outliner children normally contain element UUID
				 * strings, rather than array indexes. Keep both UUID and explicit id
				 * aliases so exported files from older Blockbench versions work too. */
				Map<String, JsonObject> groups = parseGroups(root.getAsJsonArray("groups"));
				List<Node> roots = new ArrayList<>();
				boolean[] referenced = new boolean[elements.size()];
				JsonArray outliner = root.getAsJsonArray("outliner");
				if(outliner != null) for(JsonElement e : outliner) {
					Node n = Node.parse(e, elements, elementIds, groups, referenced, 0);
					if(n != null) roots.add(n);
				}
				for(int i = 0; i < elements.size(); i++) if(!referenced[i]) roots.add(new ElementNode(i));
				List<BbModelAnimation> animations = BbModelAnimation.parse(root.getAsJsonArray("animations"));
				for (var clip : animations) clip.bindSteam(groups);
				return new Model(id + "/" + generation, List.copyOf(elements), List.copyOf(roots), List.copyOf(textures), animations);
			}
			catch(IOException | RuntimeException e) {
				closeTextures(textures);
				throw e;
			}
		}

		private static Map<String, JsonObject> parseGroups(JsonArray array) {
			if(array == null) return Map.of();
			Map<String, JsonObject> result = new HashMap<>();
			for(JsonElement value : array) {
				if(!value.isJsonObject()) continue;
				JsonObject group = value.getAsJsonObject();
				for(String key : List.of("uuid", "id")) {
					JsonElement alias = group.get(key);
					if(alias != null && alias.isJsonPrimitive()) {
						String id = alias.getAsString();
						if(!id.isBlank()) result.putIfAbsent(id, group);
					}
				}
			}
			return Map.copyOf(result);
		}

		private static List<Texture> parseTextures(String id, MaterialImages.Source source, JsonObject root,
				JsonObject resolution) throws IOException {
			MaterialImages layout = new MaterialImages(root);
			List<Texture> result = new ArrayList<>();
			for(int i = 0; i < layout.slots.size(); i++) {
				var slot = layout.slots.get(i);
				var base = slot.role() == MaterialImages.Role.BASE ? layout.base(i, source) : null;
				float width = resolveUvDimension(slot.json(), resolution, "uv_width", "width", base == null ? 16 : base.width());
				float height = resolveUvDimension(slot.json(), resolution, "uv_height", "height", base == null ? 16 : base.height());
				ResourceLocation location = base == null ? null : ResourceLocation.fromNamespaceAndPath("simurail_brake_weakener",
						"textures/bbmodel/" + id + "/" + i + ".png");
				result.add(new Texture(i, location, width, height, base,
						base == null ? null : layout.companion(i, true, source),
						base == null ? null : layout.companion(i, false, source)));
			}
			return result;
		}

		private static float resolveUvDimension(JsonObject texture, JsonObject resolution,
				String textureKey, String resolutionKey, float bitmapDimension) {
			float bitmapFallback = Float.isFinite(bitmapDimension) && bitmapDimension > 0
					? bitmapDimension : 16;
			float projectDimension = resolution == null ? bitmapFallback
					: positiveDimension(resolution, resolutionKey, bitmapFallback);
			return texture == null ? projectDimension
					: positiveDimension(texture, textureKey, projectDimension);
		}

		private static void closeTextures(List<Texture> textures) {
			for(Texture texture : textures) {
				try { texture.close(); } catch(RuntimeException ignored) { }
			}
		}

		void render(PoseStack pose, MultiBufferSource buffers, int light, int overlay, BbModelAnimation clip,
				double time, Matrix4f body) {
			render(pose, buffers, light, overlay, clip, time, body, false, null);
		}

		private void render(PoseStack pose, MultiBufferSource buffers, int light, int overlay, BbModelAnimation clip,
				double time, Matrix4f body, boolean gpu, BlockEntity bogey) {
			renderBase(pose, buffers, light, overlay, clip, time, body, gpu);
			if (!snowMarked || bogey == null) return;
			float amount = BogeySnow.amount(bogey);
			if (amount <= 0) return;
			if (snowFaces == null) snowFaces = bakeSnow();
			var writer = new SnowWriter(buffers, light, overlay, amount);
			visit(pose, clip, time, body, (index, stack) -> {
				for (var face : snowFaces.get(index)) writer.draw(face, stack.last());
			});
		}

		private List<List<SnowFace>> bakeSnow() {
			List<List<SnowFace>> result = new ArrayList<>(Collections.nCopies(elements.size(), List.of()));
			visit(new PoseStack(), null, 0, null, (index, stack) -> {
				var mark = elements.get(index).snow;
				if (mark == null) return;
				List<SnowFace> faces = new ArrayList<>();
				for (var batch : geometry.get(index).batches) {
					if (batch.texture.base.translucent()) continue;
					for (var quad : batch.quads) SnowFace.bake(quad, stack.last(), mark, faces);
				}
				result.set(index, List.copyOf(faces));
			});
			return result;
		}

		private void renderBase(PoseStack pose, MultiBufferSource buffers, int light, int overlay, BbModelAnimation clip,
				double time, Matrix4f body, boolean gpu) {
			for(Texture texture : textures) texture.prepare();
			GpuPlan plan = gpu ? gpuPlan() : null;
			if(plan != null) plan.draw(null, pose.last(), light, overlay);
			if(plan != null && plan.live.isEmpty()) return;
			var writer = new QuadWriter();
			visit(pose, clip, time, body, new Visitor() {
				public boolean include(Node node) { return plan == null || plan.live.contains(node); }
				public void posed(Node node, PoseStack stack) {
					if(plan != null) plan.draw(node, stack.last(), light, overlay);
				}
				public void element(int index, PoseStack stack) {
					for(Batch batch : geometry.get(index).batches) {
						if(plan == null || batch.texture.base.translucent())
							batch.write(buffers.getBuffer(batch.texture.renderType()), stack.last(), light, overlay, writer);
					}
				}
			});
		}

		private synchronized GpuPlan gpuPlan() {
			if(closed || gpuUnavailable) return null;
			if(gpuPlan == null) {
				try {
					gpuPlan = new GpuPlan(this);
				} catch(RuntimeException e) {
					gpuUnavailable = true;
					com.mojang.logging.LogUtils.getLogger().warn("Could not upload bogey model {}, using buffered rendering", id, e);
				}
			}
			return gpuPlan;
		}

		Instance instance(Key key, org.joml.Matrix4dc world, BbModelAnimation clip, double time, Matrix4f body) {
			for(Texture texture : textures) texture.prepare();
			PosePlan plan = posePlans.computeIfAbsent(new PoseMode(clip == null ? null : clip.layout(), body != null), this::plan);
			if(roots.stream().allMatch(plan.fixed::contains)) return new Instance(key, id, world, plan.rest);
			List<NodePose> nodes = new ArrayList<>(plan.rest);
			visit(new PoseStack(), clip, time, body, collector(nodes, plan.fixed));
			return new Instance(key, id, world, List.copyOf(nodes));
		}

		private PosePlan plan(PoseMode mode) {
			java.util.Set<Node> fixed = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
			java.util.Set<Node> moving = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
			for(Node root : roots) classify(root, mode.clip, mode.linked && links.containsKey(root), fixed, moving);
			List<NodePose> rest = new ArrayList<>();
			visit(new PoseStack(), null, 0, null, collector(rest, moving));
			return new PosePlan(fixed, List.copyOf(rest));
		}

		private boolean classify(Node node, BbModelAnimation clip, boolean parentMoves,
				java.util.Set<Node> fixed, java.util.Set<Node> moving) {
			boolean changes = parentMoves;
			if(node instanceof GroupNode group) {
				changes |= clip != null && clip.animates(group.uuid);
				boolean subtree = changes;
				for(Node child : group.children) subtree |= classify(child, clip, changes, fixed, moving);
				if(changes) moving.add(node);
				changes = subtree;
			} else if(node instanceof ElementNode element) {
				changes |= clip != null && clip.animates(elements.get(element.index).uuid);
				if(changes) moving.add(node);
			}
			if(!changes) fixed.add(node);
			return changes;
		}

		private Visitor collector(List<NodePose> out, java.util.Set<Node> skip) {
			return new Visitor() {
				public boolean include(Node node) { return !skip.contains(node); }
				public void element(int index, PoseStack stack) {
					var mesh = geometry.get(index).mesh;
					if(!mesh.triangles().isEmpty()) out.add(new NodePose(mesh, new Matrix4f(stack.last().pose())));
				}
			};
		}

		private void visit(PoseStack pose, BbModelAnimation clip, double time, Matrix4f body, Visitor visitor) {
			pose.pushPose();
			try {
				pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
				for(Node node : roots) {
					if(!visitor.include(node)) continue;
					Link link = body == null ? null : links.get(node);
					if(link == null) {
						node.visit(this, pose, clip, time, visitor);
						continue;
					}
					Matrix4f transform = node == link.body ? body : link.rodTransform(body, clip, time);
					if(transform == null) continue;
					pose.pushPose();
					try {
						pose.mulPose(transform);
						node.visit(this, pose, clip, time, visitor);
					} finally {
						pose.popPose();
					}
				}
			} finally {
				pose.popPose();
			}
		}

		boolean isRenderable() {
			return renderable && !closed;
		}

		synchronized void close() {
			closed = true;
			if(gpuPlan != null) {
				var old = gpuPlan;
				gpuPlan = null;
				if(RenderSystem.isOnRenderThread()) old.close();
				else RenderSystem.recordRenderCall(old::close);
			}
			closeTextures(textures);
		}

		BbModelAnimation animation(String name) { return BbModelAnimation.find(animations, name); }
		CeePantographSkin.Binding pantograph() {
			if (pantograph == null) pantograph = CeePantographSkin.inspect(this);
			return pantograph;
		}

		void disablePantograph(RuntimeException cause) {
			pantograph = new CeePantographSkin.Binding(null, "render_failed");
			com.mojang.logging.LogUtils.getLogger().warn("Could not draw pantograph model {}, using the CEE appearance", id, cause);
		}

		boolean hasLinks() { return !links.isEmpty(); }

		BbModelAnimation clip(String name) {
			for (BbModelAnimation clip : animations) if (name.equals(clip.name())) return clip;
			return null;
		}

		/** Evaluate a nested group's pivot in the same pixel space as the rendered mesh. */
		Vector3f marker(String name, BbModelAnimation clip, double time) {
			return marker(roots, name, clip, time, new PoseStack());
		}

		private static Vector3f marker(List<Node> nodes, String name, BbModelAnimation clip, double time, PoseStack pose) {
			for (Node node : nodes) {
				if (!(node instanceof GroupNode group) || !group.enabled) continue;
				pose.pushPose();
				transformAnimated(pose, group.origin, group.rotation, clip, group.uuid, time, false);
				Vector3f found = name.equals(group.name)
						? pose.last().pose().transformPosition(new Vector3f(group.origin))
						: marker(group.children, name, clip, time, pose);
				pose.popPose();
				if (found != null) return found;
			}
			return null;
		}
	}

	private record Link(GroupNode body, GroupNode bogey) {
		static Map<Node, Link> bind(List<Node> roots) {
			Map<String, GroupNode> groups = new HashMap<>();
			for(Node root : roots) {
				if(root instanceof GroupNode group && group.name.startsWith("omiya_")) {
					// An ambiguous name cannot determine which mounting point the author intended.
					groups.put(group.name, groups.containsKey(group.name) ? null : group);
				}
			}
			Map<Node, Link> bindings = new java.util.IdentityHashMap<>();
			for(var entry : groups.entrySet()) {
				String name = entry.getKey();
				if(!name.startsWith("omiya_rod_") || name.length() == "omiya_rod_".length() || entry.getValue() == null) continue;
				String suffix = name.substring("omiya_rod_".length());
				GroupNode body = groups.get("omiya_body_" + suffix);
				GroupNode bogey = groups.get("omiya_bogey_" + suffix);
				if(body == null || bogey == null) continue;
				Link link = new Link(body, bogey);
				bindings.put(body, link);
				bindings.put(entry.getValue(), link);
			}
			return bindings;
		}

		Matrix4f rodTransform(Matrix4f bodyFrame, BbModelAnimation clip, double time) {
			Vector3f lower = new Vector3f(bogey.origin);
			Vector3f upper = new Vector3f(body.origin);
			Vector3f liveLower = bogey.pin(clip, time);
			Vector3f liveUpper = bodyFrame.transformPosition(body.pin(clip, time));
			return BogeyLinkPose.rod(lower, upper, liveLower, liveUpper);
		}
	}

	private interface Visitor {
		default boolean include(Node node) { return true; }
		default void posed(Node node, PoseStack stack) {}
		void element(int index, PoseStack stack);
	}

	/** A rigid part ends at an animation track or body/rod attachment. Its vertices
	 * are baked relative to that node, so all clips and all bogeys share the buffers. */
	private static final class GpuPlan {
		final java.util.Set<Node> live = Collections.newSetFromMap(new IdentityHashMap<>());
		private final java.util.Set<Node> anchors = Collections.newSetFromMap(new IdentityHashMap<>());
		private final Map<Node, List<BogeyVertexBuffer>> buffers = new IdentityHashMap<>();
		private record Piece(Batch batch, PoseStack.Pose pose) {}

		GpuPlan(Model model) {
			for(Node node : model.roots) classify(model, node);
			try {
				bake(model, null);
				for(Node anchor : anchors) bake(model, anchor);
			} catch(RuntimeException | Error e) {
				close();
				throw e;
			}
		}

		private boolean classify(Model model, Node node) {
			String uuid;
			boolean needed = false;
			if(node instanceof GroupNode group) {
				if(!group.enabled) return false;
				uuid = group.uuid;
				for(Node child : group.children) needed |= classify(model, child);
			} else {
				ElementNode leaf = (ElementNode)node;
				Element element = model.elements.get(leaf.index);
				if(!leaf.enabled || !element.visible || !element.exported) return false;
				uuid = element.uuid;
				needed = model.geometry.get(leaf.index).batches.stream().anyMatch(b -> b.texture.base.translucent());
			}
			if(model.links.containsKey(node) || model.animations.stream().anyMatch(clip -> clip.animates(uuid))) {
				anchors.add(node);
				needed = true;
			}
			if(needed) live.add(node);
			return needed;
		}

		private void bake(Model model, Node anchor) {
			Map<Texture, List<Piece>> materials = new LinkedHashMap<>();
			Visitor collect = new Visitor() {
				public boolean include(Node node) { return !anchors.contains(node); }
				public void element(int index, PoseStack stack) {
					for(Batch batch : model.geometry.get(index).batches) {
						if(!batch.texture.base.translucent())
							materials.computeIfAbsent(batch.texture, key -> new ArrayList<>())
									.add(new Piece(batch, stack.last().copy()));
					}
				}
			};
			PoseStack local = new PoseStack();
			if(anchor == null) model.visit(local, null, 0, null, collect);
			else if(anchor instanceof ElementNode leaf) collect.element(leaf.index, local);
			else for(Node child : ((GroupNode)anchor).children) {
				if(collect.include(child)) child.visit(model, local, null, 0, collect);
			}
			if(materials.isEmpty()) return;
			List<BogeyVertexBuffer> result = new ArrayList<>();
			buffers.put(anchor, result);
			var writer = new QuadWriter();
			materials.forEach((texture, pieces) -> result.add(BogeyVertexBuffer.upload(texture.location, buffer -> {
				for(Piece piece : pieces) piece.batch.write(buffer, piece.pose, 0, 0, writer);
			})));
		}

		void draw(Node node, PoseStack.Pose pose, int light, int overlay) {
			var batches = buffers.get(node);
			if(batches != null) for(var batch : batches) batch.draw(pose, light, overlay);
		}

		void close() { buffers.values().forEach(parts -> parts.forEach(BogeyVertexBuffer::close)); }
	}

	private record Geometry(List<Batch> batches, NodeMesh mesh) {}
	private record Batch(Texture texture, List<Quad> quads) {
		static List<Batch> partition(List<Quad> source) {
			List<Quad> quads = List.copyOf(source);
			List<Batch> batches = new ArrayList<>();
			for(int start = 0; start < quads.size();) {
				Texture texture = quads.get(start).texture;
				int end = start + 1;
				while(end < quads.size() && quads.get(end).texture == texture) end++;
				batches.add(new Batch(texture, quads.subList(start, end)));
				start = end;
			}
			return List.copyOf(batches);
		}
		void write(VertexConsumer buffer, PoseStack.Pose pose, int light, int overlay, QuadWriter writer) {
			for(Quad quad : quads) writer.write(quad, buffer, pose, light, overlay);
		}
	}

	// Project once in the model's rest pose so grain stays fixed to moving parts.
	private record SnowVertex(float x, float y, float z, float u, float v, float opacity) {}
	private record SnowFace(SnowVertex a, SnowVertex b, SnowVertex c, SnowVertex d, float nx, float ny, float nz) {
		static void bake(Quad q, PoseStack.Pose rest, BogeySnow mark, List<SnowFace> out) {
			Vector3f n = rest.transformNormal(q.nx, q.ny, q.nz, new Vector3f()).normalize();
			if (!n.isFinite() || n.y <= -.35f) return;
			var a = position(q.a, rest);
			var b = position(q.b, rest);
			var c = position(q.c, rest);
			var d = position(q.d, rest);
			float top = Math.max(Math.max(a.y, b.y), Math.max(c.y, d.y));
			out.add(new SnowFace(vertex(q, q.a, a, n, top, mark), vertex(q, q.b, b, n, top, mark),
					vertex(q, q.c, c, n, top, mark), vertex(q, q.d, d, n, top, mark), q.nx, q.ny, q.nz));
		}

		private static Vector3f position(Vertex v, PoseStack.Pose rest) {
			return rest.pose().transformPosition(v.x(), v.y(), v.z(), new Vector3f());
		}

		private static SnowVertex vertex(Quad q, Vertex v, Vector3f p, Vector3f n, float top, BogeySnow mark) {
			float edge = Math.clamp(1 - (top - p.y) * 12, 0f, 1f);
			float u = Math.abs(n.x) > Math.abs(n.z) && Math.abs(n.x) >= n.y ? p.z : p.x;
			float t = n.y > Math.max(Math.abs(n.x), Math.abs(n.z)) ? p.z : p.y;
			float lift = .0015f;
			return new SnowVertex(v.x() + lift * q.nx, v.y() + lift * q.ny, v.z() + lift * q.nz,
					u, t, mark.coverage(n.y, edge));
		}
	}

	private static final class SnowWriter {
		private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
				"simurail_brake_weakener", "textures/misc/bogey_snow.png");
		private final VertexConsumer buffer;
		private final int light, overlay;
		private final float alpha;
		private final Vector3f normal = new Vector3f(), point = new Vector3f();

		SnowWriter(MultiBufferSource buffers, int light, int overlay, float amount) {
			buffer = buffers.getBuffer(RenderType.entityTranslucentCull(TEXTURE));
			this.light = light;
			this.overlay = overlay;
			alpha = 255 * amount;
		}

		void draw(SnowFace face, PoseStack.Pose pose) {
			pose.transformNormal(face.nx, face.ny, face.nz, normal);
			vertex(face.a, pose.pose());
			vertex(face.b, pose.pose());
			vertex(face.c, pose.pose());
			vertex(face.d, pose.pose());
		}

		private void vertex(SnowVertex v, Matrix4f pose) {
			pose.transformPosition(v.x, v.y, v.z, point);
			int color = Math.round(v.opacity * alpha) << 24 | 0xffffff;
			buffer.addVertex(point.x, point.y, point.z, color, v.u, v.v, overlay, light, normal.x, normal.y, normal.z);
		}
	}

	private static final class QuadWriter {
		private final Vector3f normal = new Vector3f(), point = new Vector3f();

		void write(Quad q, VertexConsumer buffer, PoseStack.Pose pose, int light, int overlay) {
			pose.transformNormal(q.nx, q.ny, q.nz, normal);
			vertex(buffer, pose.pose(), q.a, light, overlay);
			vertex(buffer, pose.pose(), q.b, light, overlay);
			vertex(buffer, pose.pose(), q.c, light, overlay);
			vertex(buffer, pose.pose(), q.d, light, overlay);
		}
		private void vertex(VertexConsumer buffer, Matrix4f pose, Vertex v, int light, int overlay) {
			pose.transformPosition(v.x(), v.y(), v.z(), point);
			buffer.addVertex(point.x, point.y, point.z, 0xffffffff, v.u(), v.v(), overlay, light,
					normal.x, normal.y, normal.z);
		}
	}
	private record Quad(Texture texture, int surface, Vertex a, Vertex b, Vertex c, Vertex d, float nx, float ny, float nz) {
		// Preserve triangle sorting and shader-pack tangents on transparent,
		// folded or non-affine faces. Both paths use the same a-c diagonal.
		boolean canJoin(Quad next) {
			return !texture.base.translucent() && nx == next.nx && ny == next.ny && nz == next.nz
					&& a.x() + c.x() == b.x() + next.c.x()
					&& a.y() + c.y() == b.y() + next.c.y()
					&& a.z() + c.z() == b.z() + next.c.z()
					&& a.u() + c.u() == b.u() + next.c.u()
					&& a.v() + c.v() == b.v() + next.c.v();
		}
		void triangles(List<Triangle> out) {
			triangle(out, a, b, c);
			if(c != d) triangle(out, a, c, d);
		}
		private void triangle(List<Triangle> out, Vertex p, Vertex q, Vertex r) {
			float ax = q.x() - p.x(), ay = q.y() - p.y(), az = q.z() - p.z();
			float bx = r.x() - p.x(), by = r.y() - p.y(), bz = r.z() - p.z();
			if(ay * bz != az * by || az * bx != ax * bz || ax * by != ay * bx)
				out.add(new Triangle(surface, texture.material, p, q, r, nx, ny, nz));
		}
	}

	private sealed interface Node permits ElementNode, GroupNode {
		void visit(Model model, PoseStack pose, BbModelAnimation clip, double time, Visitor visitor);
		boolean isRenderable(Model model);
		static Node parse(JsonElement json, List<Element> elements, Map<String, Integer> elementIds,
				Map<String, JsonObject> groups, boolean[] referenced, int depth) {
			if(depth > 32 || json == null) return null;
			if(json.isJsonPrimitive()) {
				try {
					int index = -1;
					if(json.getAsJsonPrimitive().isNumber()) {
						index = json.getAsInt();
					}
					else if(json.getAsJsonPrimitive().isString()) {
						String alias = json.getAsString();
						JsonObject group = groups.get(alias);
						if(group != null) return parseGroup(group, group, elements, elementIds, groups, referenced, depth);
						Integer mapped = elementIds.get(alias);
						if(mapped != null) index = mapped;
						else {
							try { index = Integer.parseInt(alias); } catch(NumberFormatException ignored) { }
						}
					}
					if(index >= 0 && index < elements.size()) {
						referenced[index] = true;
						return new ElementNode(index);
					}
				} catch(RuntimeException ignored) { }
				return null;
			}
			if(!json.isJsonObject()) return null;
			JsonObject object = json.getAsJsonObject();
			JsonObject group = referencedGroup(object, groups);
			JsonObject metadata = group == null ? object : group;
			// Blockbench keeps hidden/non-exported groups in the outliner. They are
			// editor metadata and must not leak into the in-game mesh.
			boolean visible = enabled(metadata, "visibility", true);
			boolean exported = enabled(metadata, "export", true);
			/* Some exporters put an element object directly in the outliner. */
			if(group == null) {
				for(String key : List.of("uuid", "id")) {
					JsonElement value = object.get(key);
					if(value != null && value.isJsonPrimitive()) {
						Integer index = elementIds.get(value.getAsString());
						if(index != null && !object.has("children")) {
							referenced[index] = true;
							return new ElementNode(index, visible && exported);
						}
					}
				}
			}
			return parseGroup(object, metadata, elements, elementIds, groups, referenced, depth);
		}

		private static JsonObject referencedGroup(JsonObject object, Map<String, JsonObject> groups) {
			for(String key : List.of("uuid", "id")) {
				JsonElement value = object.get(key);
				if(value != null && value.isJsonPrimitive()) {
					JsonObject group = groups.get(value.getAsString());
					if(group != null) return group;
				}
			}
			return null;
		}

		private static Node parseGroup(JsonObject outliner, JsonObject metadata, List<Element> elements,
				Map<String, Integer> elementIds, Map<String, JsonObject> groups,
				boolean[] referenced, int depth) {
			List<Node> children = new ArrayList<>();
			JsonArray childArray = outliner.getAsJsonArray("children");
			if(childArray != null) for(JsonElement child : childArray) {
				Node n = parse(child, elements, elementIds, groups, referenced, depth + 1);
				if(n != null) children.add(n);
			}
			float[] rotation = rotationVector(metadata);
			float[] origin = vector(metadata, "origin", new float[] {0, 0, 0});
			if(!isFinite(origin) || !isFinite(rotation)) return null;
			boolean visible = enabled(metadata, "visibility", true);
			boolean exported = enabled(metadata, "export", true);
			JsonElement name = metadata.get("name");
			return new GroupNode(uuid(metadata), name != null && name.isJsonPrimitive() ? name.getAsString() : "",
					origin, rotation, List.copyOf(children), visible && exported);
		}
	}

	private record ElementNode(int index, boolean enabled) implements Node {
		private ElementNode(int index) { this(index, true); }
		public void visit(Model model, PoseStack pose, BbModelAnimation clip, double time, Visitor visitor) {
			Element element = model.elements.get(index);
			if(!enabled || !element.visible || !element.exported) return;
			pose.pushPose();
			try {
				transformAnimated(pose, element.origin, element.rotation, clip, element.uuid, time, element.mesh);
				pose.scale(16, 16, 16); // Geometry vertices are already in blocks.
				visitor.posed(this, pose);
				visitor.element(index, pose);
			} finally {
				pose.popPose();
			}
		}
		public boolean isRenderable(Model model) {
			return enabled && model.elements.get(index).isRenderable(model.textures);
		}
	}
	private record GroupNode(String uuid, String name, float[] origin, float[] rotation, List<Node> children, boolean enabled)
			implements Node {
		Vector3f pin(BbModelAnimation clip, double time) {
			Vector3f point = new Vector3f(origin);
			if (clip != null && uuid != null && !uuid.isBlank()) point.add(new Vector3f(clip.position(uuid, time)));
			return point;
		}
		public void visit(Model model, PoseStack pose, BbModelAnimation clip, double time, Visitor visitor) {
			if(!enabled) return;
			pose.pushPose();
			try {
				transformAnimated(pose, origin, rotation, clip, uuid, time, false);
				visitor.posed(this, pose);
				for(Node child : children) if(visitor.include(child)) child.visit(model, pose, clip, time, visitor);
			} finally {
				pose.popPose();
			}
		}
		public boolean isRenderable(Model model) {
			if(!enabled) return false;
			for(Node child : children) if(child.isRenderable(model)) return true;
			return false;
		}
	}

	private static final class Element {
		private final String uuid;
		private final float[] from, to, origin, rotation;
		private final String axis;
		private final Map<String, Face> faces;
		private final Map<String, float[]> meshVertices;
		private final List<MeshFace> meshFaces;
		private final boolean mesh, visible, exported;
		private final BogeySnow snow;

		private Element(String uuid, float[] from, float[] to, float[] origin, float[] rotation, String axis,
				Map<String, Face> faces, Map<String, float[]> meshVertices, List<MeshFace> meshFaces,
				boolean mesh, boolean visible, boolean exported, BogeySnow snow) {
			this.snow = snow;
			this.uuid=uuid; this.from=from; this.to=to; this.origin=origin; this.rotation=rotation; this.axis=axis;
			this.faces=faces; this.meshVertices=meshVertices; this.meshFaces=meshFaces;
			this.mesh=mesh; this.visible=visible; this.exported=exported;
		}

		static Element parse(JsonObject o) {
			JsonElement rawRotation = o.get("rotation");
			JsonObject r = rawRotation != null && rawRotation.isJsonObject() ? rawRotation.getAsJsonObject() : null;
			String type = o.has("type") && o.get("type").isJsonPrimitive()
					? o.get("type").getAsString().toLowerCase(Locale.ROOT) : "cube";
			boolean mesh = "mesh".equals(type)
					|| (o.has("vertices") && o.get("vertices").isJsonObject() && !o.has("from"));

			Map<String, Face> faces = new LinkedHashMap<>();
			if(o.has("faces") && o.get("faces").isJsonObject()) {
				for(var e : o.getAsJsonObject("faces").entrySet()) {
					if(e.getValue().isJsonObject()) faces.put(e.getKey(), Face.parse(e.getValue().getAsJsonObject()));
				}
			}
			Map<String, float[]> meshVertices = mesh ? parseMeshVertices(o) : Map.of();
			List<MeshFace> meshFaces = mesh ? parseMeshFaces(o, meshVertices) : List.of();

			float[] from = vector(o, "from", new float[] {0,0,0});
			float[] to = vector(o, "to", new float[] {0,0,0});
			float inflate = number(o, "inflate", 0);
			if(!Float.isFinite(inflate) || Math.abs(inflate) > 64) inflate = 0;
			if(!mesh && inflate != 0) {
				for(int i = 0; i < 3; i++) {
					from[i] -= inflate;
					to[i] += inflate;
				}
			}
			float[] origin = r == null ? vector(o, "origin", new float[] {0,0,0})
					: vector(r, "origin", vector(o, "origin", new float[] {0,0,0}));
			if(!isFinite(from) || !isFinite(to) || !isFinite(origin))
				throw new IllegalArgumentException("bbmodel element coordinates are invalid");
			float[] rotation = new float[] {0, 0, 0};
			String axis = "";
			if(rawRotation != null && rawRotation.isJsonArray()) {
				rotation = vectorValue(rawRotation, rotation);
			}
			else if(r != null) {
				// Newer Java/Generic writers may use an object with x/y/z fields;
				// older Java writers use {angle,axis}. Prefer the explicit vector when
				// any of its fields are present.
				boolean vectorObject = r.has("x") || r.has("y") || r.has("z");
				if(vectorObject) {
					rotation = new float[] {number(r, "x", 0), number(r, "y", 0), number(r, "z", 0)};
				}
				else {
					float angle = number(r, "angle", 0);
					if(!Float.isFinite(angle) || Math.abs(angle) > 3600) angle = 0;
					String candidate = r.has("axis") && r.get("axis").isJsonPrimitive()
							? r.get("axis").getAsString().toLowerCase(Locale.ROOT) : "y";
					axis = candidate.equals("x") || candidate.equals("y") || candidate.equals("z") ? candidate : "y";
					rotation["x".equals(axis) ? 0 : "y".equals(axis) ? 1 : 2] = angle;
				}
			}
			if(!isFinite(rotation)) throw new IllegalArgumentException("bbmodel element rotation is invalid");
			return new Element(uuid(o), from, to, origin, rotation, axis, faces, meshVertices, meshFaces, mesh,
					enabled(o, "visibility", true), enabled(o, "export", true),
					o.has("name") && o.get("name").isJsonPrimitive() ? BogeySnow.parse(o.get("name").getAsString()) : null);
		}

		private static Map<String, float[]> parseMeshVertices(JsonObject object) {
			JsonElement raw = object.get("vertices");
			if(raw == null || !raw.isJsonObject()) return Map.of();
			JsonObject values = raw.getAsJsonObject();
			if(values.size() > MAX_MESH_VERTICES)
				throw new IllegalArgumentException("bbmodel mesh has too many vertices");
			Map<String, float[]> result = new LinkedHashMap<>();
			for(var entry : values.entrySet()) {
				if(entry.getKey().isBlank()) continue;
				float[] point = vectorValue(entry.getValue(), new float[] {Float.NaN, Float.NaN, Float.NaN});
				if(!isFinite(point)) throw new IllegalArgumentException("bbmodel mesh vertex is invalid");
				result.put(entry.getKey(), point);
			}
			return Map.copyOf(result);
		}

		private static List<MeshFace> parseMeshFaces(JsonObject object, Map<String, float[]> meshVertices) {
			JsonElement raw = object.get("faces");
			if(raw == null || !raw.isJsonObject()) return List.of();
			JsonObject values = raw.getAsJsonObject();
			if(values.size() > MAX_MESH_FACES)
				throw new IllegalArgumentException("bbmodel mesh has too many faces");
			List<MeshFace> result = new ArrayList<>();
			for(JsonElement value : values.entrySet().stream().map(Map.Entry::getValue).toList()) {
				if(value.isJsonObject()) {
					MeshFace face = MeshFace.parse(value.getAsJsonObject()).sorted(meshVertices);
					if(face.vertices.size() >= 3) result.add(face);
				}
			}
			return List.copyOf(result);
		}

		Geometry bake(int index, List<Texture> textures) {
			List<Quad> quads = new ArrayList<>();
			if(visible && exported) {
				if(mesh) bakeMesh(quads, textures);
				else for(var entry : faces.entrySet()) {
					Face face = entry.getValue();
					if(validTexture(face.texture, textures))
						quads.add(cubeFace(textures.get(face.texture), quads.size(), entry.getKey(), from, to, face));
				}
			}
			List<Triangle> triangles = new ArrayList<>();
			for(Quad quad : quads) quad.triangles(triangles);
			return new Geometry(Batch.partition(quads), new NodeMesh(index, uuid, List.copyOf(triangles)));
		}

		boolean isRenderable(List<Texture> textures) {
			if(!visible || !exported) return false;
			if(mesh) {
				for(MeshFace face : meshFaces) {
					if(validTexture(face.texture, textures) && face.hasRenderableTriangle(meshVertices)) return true;
				}
				return false;
			}
			for(Face face : faces.values()) if(validTexture(face.texture, textures)) return true;
			return false;
		}

		private static boolean validTexture(int index, List<Texture> textures) {
			return index >= 0 && index < textures.size() && textures.get(index).hasImage();
		}

		private void bakeMesh(List<Quad> quads, List<Texture> textures) {
			for(MeshFace face : meshFaces) {
				if(face.texture < 0 || face.texture >= textures.size()) continue;
				Texture texture = textures.get(face.texture);
				if(!texture.hasImage() || texture.width <= 0 || texture.height <= 0) continue;
				int surface = quads.size();
				List<String> ids = face.vertices;
				float[] first = meshVertices.get(ids.get(0));
				if(first == null) continue;
				for(int i = 1; i + 1 < ids.size(); i++) {
					float[] second = meshVertices.get(ids.get(i));
					float[] third = meshVertices.get(ids.get(i + 1));
					if(second == null || third == null) continue;
					float ax = second[0] - first[0], ay = second[1] - first[1], az = second[2] - first[2];
					float bx = third[0] - first[0], by = third[1] - first[1], bz = third[2] - first[2];
					float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
					float length = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
					if(!Float.isFinite(length) || length < 1.0E-6f) continue;
					nx /= length; ny /= length; nz /= length;
					Vertex a = vertex(first, face.uvFor(ids.get(0), 0), texture);
					Vertex b = vertex(second, face.uvFor(ids.get(i), i), texture);
					Vertex c = vertex(third, face.uvFor(ids.get(i + 1), i + 1), texture);
					Quad triangle = new Quad(texture, surface, a, b, c, c, nx, ny, nz);
					if(ids.size() == 4 && i == 2 && surface < quads.size()) {
						Quad firstTriangle = quads.get(surface);
						if(firstTriangle.canJoin(triangle)) {
							quads.set(surface, new Quad(texture, surface, firstTriangle.a, firstTriangle.b,
									firstTriangle.c, c, firstTriangle.nx, firstTriangle.ny, firstTriangle.nz));
							continue;
						}
					}
					quads.add(triangle);
				}
			}
		}
	}

	private record Face(float[] uv, int texture, int rotation) {
		static Face parse(JsonObject o) {
			float[] uv = new float[] {0, 0, 16, 16};
			JsonElement raw = o.get("uv");
			if(raw != null && raw.isJsonArray() && raw.getAsJsonArray().size() >= 4) {
				try {
					JsonArray values = raw.getAsJsonArray();
					float[] parsed = new float[] {values.get(0).getAsFloat(), values.get(1).getAsFloat(),
							values.get(2).getAsFloat(), values.get(3).getAsFloat()};
					if(isFinite(parsed)) uv = parsed;
				}
				catch(RuntimeException ignored) { }
			}
			int texture = -1;
			try {
				if(o.has("texture")) texture = o.get("texture").getAsInt();
			}
			catch(RuntimeException ignored) { }
			int rotation = 0;
			try {
				if(o.has("rotation") && o.get("rotation").isJsonPrimitive())
					rotation = Math.floorMod(o.get("rotation").getAsInt(), 360);
			}
			catch(RuntimeException ignored) { }
			if(rotation != 90 && rotation != 180 && rotation != 270) rotation = 0;
			return new Face(uv, texture, rotation);
		}
	}

	/** A polygon from a Generic Blockbench mesh element.  Mesh UVs are keyed by
	 * vertex id in the format 4.x/5.x; the optional rectangle fallback keeps
	 * older exporters that wrote an array instead of a keyed object usable. */
	private static final class MeshFace {
		private final List<String> vertices;
		private final Map<String, float[]> uvByVertex;
		private final float[] uvRectangle;
		private final int texture;

		private MeshFace(List<String> vertices, Map<String, float[]> uvByVertex,
				float[] uvRectangle, int texture) {
			this.vertices = vertices;
			this.uvByVertex = uvByVertex;
			this.uvRectangle = uvRectangle;
			this.texture = texture;
		}

		static MeshFace parse(JsonObject object) {
			List<String> vertices = new ArrayList<>();
			JsonElement rawVertices = object.get("vertices");
			if(rawVertices != null && rawVertices.isJsonArray()) {
				JsonArray array = rawVertices.getAsJsonArray();
				int limit = Math.min(array.size(), MAX_MESH_FACE_VERTICES);
				for(int i = 0; i < limit; i++) {
					JsonElement value = array.get(i);
					if(value.isJsonPrimitive() && (value.getAsJsonPrimitive().isString()
							|| value.getAsJsonPrimitive().isNumber())) {
						String id = value.getAsString();
						if(!id.isBlank()) vertices.add(id);
					}
				}
			}

			Map<String, float[]> uvByVertex = new LinkedHashMap<>();
			float[] uvRectangle = null;
			JsonElement rawUv = object.get("uv");
			if(rawUv != null && rawUv.isJsonObject()) {
				for(var entry : rawUv.getAsJsonObject().entrySet()) {
					float[] pair = vector2Value(entry.getValue());
					if(pair != null) uvByVertex.put(entry.getKey(), pair);
				}
			}
			else if(rawUv != null && rawUv.isJsonArray() && rawUv.getAsJsonArray().size() >= 4) {
				JsonArray values = rawUv.getAsJsonArray();
				try {
					float[] parsed = new float[] {values.get(0).getAsFloat(), values.get(1).getAsFloat(),
							values.get(2).getAsFloat(), values.get(3).getAsFloat()};
					if(isFinite(parsed)) uvRectangle = parsed;
				}
				catch(RuntimeException ignored) { }
			}

			int texture = -1;
			try {
				if(object.has("texture") && !object.get("texture").isJsonNull()) texture = object.get("texture").getAsInt();
			}
			catch(RuntimeException ignored) { }
			return new MeshFace(List.copyOf(vertices), Map.copyOf(uvByVertex), uvRectangle, texture);
		}

		/** Blockbench may serialize a quad with crossed vertex order. Its renderer
		 * resolves the winding with MeshFace#getSortedVertices before triangulating;
		 * mirror that operation so imported quads use the same diagonal and UV keys. */
		private MeshFace sorted(Map<String, float[]> meshVertices) {
			if(vertices.size() != 4) return this;
			float[] v0 = meshVertices.get(vertices.get(0));
			float[] v1 = meshVertices.get(vertices.get(1));
			float[] v2 = meshVertices.get(vertices.get(2));
			float[] v3 = meshVertices.get(vertices.get(3));
			if(v0 == null || v1 == null || v2 == null || v3 == null) return this;

			List<String> sorted = null;
			if(isOnOppositeSide(v1, v2, v0, v3)) {
				sorted = List.of(vertices.get(2), vertices.get(0), vertices.get(1), vertices.get(3));
			}
			else if(isOnOppositeSide(v0, v1, v2, v3)) {
				sorted = List.of(vertices.get(0), vertices.get(2), vertices.get(1), vertices.get(3));
			}
			return sorted == null ? this : new MeshFace(sorted, uvByVertex, uvRectangle, texture);
		}

		/** Tests whether check lies across the plane through base1/base2 from top.
		 * This is the vector form of Blockbench's Line3/Plane implementation. */
		private static boolean isOnOppositeSide(float[] base1, float[] base2, float[] top, float[] check) {
			double edgeX = base2[0] - base1[0];
			double edgeY = base2[1] - base1[1];
			double edgeZ = base2[2] - base1[2];
			double edgeLengthSquared = edgeX * edgeX + edgeY * edgeY + edgeZ * edgeZ;
			if(!Double.isFinite(edgeLengthSquared) || edgeLengthSquared <= 0) return false;

			double projection = ((top[0] - base1[0]) * edgeX
					+ (top[1] - base1[1]) * edgeY
					+ (top[2] - base1[2]) * edgeZ) / edgeLengthSquared;
			double normalX = base1[0] + projection * edgeX - top[0];
			double normalY = base1[1] + projection * edgeY - top[1];
			double normalZ = base1[2] + projection * edgeZ - top[2];
			double distance = normalX * (check[0] - base2[0])
					+ normalY * (check[1] - base2[1])
					+ normalZ * (check[2] - base2[2]);
			return Double.isFinite(distance) && distance > 0;
		}

		private float[] uvFor(String id, int index) {
			float[] pair = uvByVertex.get(id);
			if(pair != null) return pair;
			if(uvRectangle != null) {
				float[][] corners = {
						{uvRectangle[0], uvRectangle[1]}, {uvRectangle[0], uvRectangle[3]},
						{uvRectangle[2], uvRectangle[3]}, {uvRectangle[2], uvRectangle[1]}};
				return corners[index & 3];
			}
			return new float[] {0, 0};
		}

		private boolean hasRenderableTriangle(Map<String, float[]> meshVertices) {
			if(vertices.size() < 3) return false;
			float[] first = meshVertices.get(vertices.get(0));
			if(first == null) return false;
			for(int i = 1; i + 1 < vertices.size(); i++) {
				float[] second = meshVertices.get(vertices.get(i));
				float[] third = meshVertices.get(vertices.get(i + 1));
				if(second == null || third == null) continue;
				float ax = second[0] - first[0], ay = second[1] - first[1], az = second[2] - first[2];
				float bx = third[0] - first[0], by = third[1] - first[1], bz = third[2] - first[2];
				float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
				float lengthSquared = nx * nx + ny * ny + nz * nz;
				if(Float.isFinite(lengthSquared) && lengthSquared >= 1.0E-12f) return true;
			}
			return false;
		}
	}

	private static float[] vector2Value(JsonElement value) {
		if(value == null || !value.isJsonArray() || value.getAsJsonArray().size() < 2) return null;
		try {
			JsonArray array = value.getAsJsonArray();
			float[] pair = new float[] {array.get(0).getAsFloat(), array.get(1).getAsFloat()};
			return isFinite(pair) ? pair : null;
		}
		catch(RuntimeException ignored) {
			return null;
		}
	}

	private static final class Texture {
		private final ResourceLocation location;
		private final float width, height;
		private final MaterialImages.Image base, normal, specular;
		private boolean uploaded, closed;

		private final Material material;

		Texture(int index, ResourceLocation location, float width, float height, MaterialImages.Image base,
				MaterialImages.Image normal, MaterialImages.Image specular) {
			this.location = location;
			this.width = width;
			this.height = height;
			this.base = base;
			this.normal = normal;
			this.specular = specular;
			material = base == null ? null : new Material(index, location, base, normal != null, specular != null);
		}

		boolean hasImage() { return base != null && !closed; }
		RenderType renderType() {
			return base.translucent() ? RenderType.entityTranslucent(location) : RenderType.entityCutoutNoCull(location);
		}

		synchronized void prepare() {
			if(!hasImage() || uploaded) return;
			Minecraft minecraft = Minecraft.getInstance();
			if(minecraft == null || !minecraft.isSameThread() || !RenderSystem.isOnRenderThread()) return;
			ModelTexturePack.publish(location, base);
			ModelTexturePack.publish(ModelTexturePack.companion(location, "_n"), normal);
			ModelTexturePack.publish(ModelTexturePack.companion(location, "_s"), specular);
			minecraft.getTextureManager().register(location, new SimpleTexture(location));
			uploaded = true;
		}

		synchronized void close() {
			closed = true;
			if(uploaded) PENDING_RELEASES.add(location);
			uploaded = false;
		}
	}

	private static void transform(PoseStack pose, float[] origin, float angle, String axis) {
		if(angle == 0) return;
		pose.translate(origin[0], origin[1], origin[2]);
		float radians = (float)Math.toRadians(angle);
		switch(axis.toLowerCase(Locale.ROOT)) { case "x" -> pose.mulPose(com.mojang.math.Axis.XP.rotation(radians)); case "z" -> pose.mulPose(com.mojang.math.Axis.ZP.rotation(radians)); default -> pose.mulPose(com.mojang.math.Axis.YP.rotation(radians)); }
		pose.translate(-origin[0], -origin[1], -origin[2]);
	}

	private static void transform(PoseStack pose, float[] origin, float[] rotation) {
		if(rotation[0] == 0 && rotation[1] == 0 && rotation[2] == 0) return;
		pose.translate(origin[0], origin[1], origin[2]);
		if(rotation[0] != 0) pose.mulPose(com.mojang.math.Axis.XP.rotation((float)Math.toRadians(rotation[0])));
		if(rotation[1] != 0) pose.mulPose(com.mojang.math.Axis.YP.rotation((float)Math.toRadians(rotation[1])));
		if(rotation[2] != 0) pose.mulPose(com.mojang.math.Axis.ZP.rotation((float)Math.toRadians(rotation[2])));
		pose.translate(-origin[0], -origin[1], -origin[2]);
	}

	private static void transform(PoseStack pose, float[] origin, float[] rotation, String axis) {
		if(axis == null || axis.isBlank()) {
			transform(pose, origin, rotation);
			return;
		}
		float angle = switch(axis.toLowerCase(Locale.ROOT)) {
			case "x" -> rotation[0];
			case "z" -> rotation[2];
			default -> rotation[1];
		};
		transform(pose, origin, angle, axis);
	}

	/** Generic mesh vertices are local to the element origin. Cuboid from/to
	 * coordinates are model-space instead, so meshes need a separate transform:
	 * translate to the element origin, then rotate their local vertices there. */
	private static void transformMesh(PoseStack pose, float[] origin, float[] rotation, String axis) {
		pose.translate(origin[0], origin[1], origin[2]);
		if(axis == null || axis.isBlank()) {
			if(rotation[0] != 0) pose.mulPose(com.mojang.math.Axis.XP.rotation((float)Math.toRadians(rotation[0])));
			if(rotation[1] != 0) pose.mulPose(com.mojang.math.Axis.YP.rotation((float)Math.toRadians(rotation[1])));
			if(rotation[2] != 0) pose.mulPose(com.mojang.math.Axis.ZP.rotation((float)Math.toRadians(rotation[2])));
			return;
		}
		float angle = switch(axis.toLowerCase(Locale.ROOT)) {
			case "x" -> rotation[0];
			case "z" -> rotation[2];
			default -> rotation[1];
		};
		if(angle != 0) {
			float radians = (float)Math.toRadians(angle);
			switch(axis.toLowerCase(Locale.ROOT)) {
				case "x" -> pose.mulPose(com.mojang.math.Axis.XP.rotation(radians));
				case "z" -> pose.mulPose(com.mojang.math.Axis.ZP.rotation(radians));
				default -> pose.mulPose(com.mojang.math.Axis.YP.rotation(radians));
			}
		}
	}

	private static Vertex vertex(float[] p, float[] uv, Texture texture) {
		return new Vertex(p[0] / 16, p[1] / 16, p[2] / 16, uv[0] / texture.width, uv[1] / texture.height);
	}

	private static Quad cubeFace(Texture texture, int surface, String side, float[] from, float[] to, Face face) {
		float x1=from[0], y1=from[1], z1=from[2], x2=to[0], y2=to[1], z2=to[2];
		float[][] p; float[] n;
		switch(side) {
			case "north" -> { p=new float[][]{{x2,y2,z1},{x2,y1,z1},{x1,y1,z1},{x1,y2,z1}}; n=new float[]{0,0,-1}; }
			case "south" -> { p=new float[][]{{x1,y2,z2},{x1,y1,z2},{x2,y1,z2},{x2,y2,z2}}; n=new float[]{0,0,1}; }
			case "west" -> { p=new float[][]{{x1,y2,z1},{x1,y1,z1},{x1,y1,z2},{x1,y2,z2}}; n=new float[]{-1,0,0}; }
			case "east" -> { p=new float[][]{{x2,y2,z2},{x2,y1,z2},{x2,y1,z1},{x2,y2,z1}}; n=new float[]{1,0,0}; }
			case "up" -> { p=new float[][]{{x1,y2,z1},{x1,y2,z2},{x2,y2,z2},{x2,y2,z1}}; n=new float[]{0,1,0}; }
			default -> { p=new float[][]{{x1,y1,z2},{x1,y1,z1},{x2,y1,z1},{x2,y1,z2}}; n=new float[]{0,-1,0}; }
		}
		float[] u = face.uv;
		float[][] baseUv={{u[0],u[1]},{u[0],u[3]},{u[2],u[3]},{u[2],u[1]}};
		// Blockbench stores face UV rotation clockwise in quarter turns. Rotate
		// the corner assignment while keeping the UV rectangle unchanged.
		// Match Minecraft's BlockFaceUV convention: getShiftedIndex uses
		// (vertexIndex + rotation / 90) modulo four.
		int shift = switch(face.rotation) { case 90 -> 1; case 180 -> 2; case 270 -> 3; default -> 0; };
		float[][] uv = new float[4][2];
		for(int i = 0; i < 4; i++) uv[i] = baseUv[(i + shift) & 3];
		return new Quad(texture, surface, vertex(p[0], uv[0], texture), vertex(p[1], uv[1], texture),
				vertex(p[2], uv[2], texture), vertex(p[3], uv[3], texture), n[0], n[1], n[2]);
	}
}

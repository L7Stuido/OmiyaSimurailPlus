package com.crystaelix.simurail.addon;

import java.util.WeakHashMap;

import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import java.util.UUID;
import dev.ryanhcode.sable.Sable;
import net.minecraft.nbt.CompoundTag;

/**
 * 客户端墙钟驱动 BB 动画。visualSpeed 只作速率提示，包到达不重设播放时间。
 * Client wall-clock BB animation. visualSpeed is a rate hint; packets never rebase the clip.
 */
public final class FreeBogeyAnimationClock {

	private static final ThreadLocal<PhysicsBogeyBlockEntity> CURRENT = new ThreadLocal<>();
	private static final WeakHashMap<PhysicsBogeyBlockEntity, State> STATES = new WeakHashMap<>();
	private static final java.util.concurrent.ConcurrentHashMap<Mount, State> BY_POS = new java.util.concurrent.ConcurrentHashMap<>();
	private static long frame;
	public static void beginFrame() { frame++; }
	public static void clearWorld() { STATES.clear(); BY_POS.clear(); CURRENT.remove(); }

	private static final double RATE_TAU = 0.12;
	private static final double ACCEL_REF = 8.0;
	private static final double ACCEL_BOOST = 0.15;

	private FreeBogeyAnimationClock() {}

	public static void bind(PhysicsBogeyBlockEntity bogey, float partialTick) {
		CURRENT.set(bogey);
	}

	public static void unbind() {
		CURRENT.remove();
	}

	public static double sample(String modelId, CompoundTag extra, float wheelAngle, double wheelRadius) {
		return sample(CURRENT.get(), modelId, extra, wheelAngle, wheelRadius);
	}

	public static double sample(PhysicsBogeyBlockEntity bogey, String modelId, CompoundTag extra, float wheelAngle, double wheelRadius) {
		double length = animationLength(modelId, extra);
		if(length <= 1.0e-4) return 0;
		double revs = Math.max(1, FreeBogeyCompat.animationRevs(extra));
		double userRate = FreeBogeyCompat.animationRate(extra) / 100.0
				* (FreeBogeyCompat.animationInverted(extra) ? -1 : 1);
		if(bogey == null) {
			return wrap((wheelAngle / 360.0) * (length / revs) * userRate, length);
		}
		long nanos = System.nanoTime();
		State state = stateOf(bogey, nanos, bogey.visualSpeed);
		if(state.sampleFrame == frame) return wrap(state.clock, length);
		state.sampleFrame = frame;
		double dt = Math.max(0, Math.min(0.25, (nanos - state.lastNanos) / 1_000_000_000.0));
		double radius = bogey.getOptions() != null && bogey.getOptions().type != null
				? bogey.getOptions().type.wheelRadius() : wheelRadius;
		if(!(radius > 1.0e-4)) radius = 0.5;
		double revPerSec = bogey.visualSpeed / (2.0 * Math.PI * radius);
		double accel = dt > 1.0e-4 ? (bogey.visualSpeed - state.visualSpeed) / dt : 0;
		double accelAlong = bogey.visualSpeed >= 0 ? accel : -accel;
		double boost = 1.0 + ACCEL_BOOST * clamp(accelAlong / ACCEL_REF, 0, 1);
		double target = userRate * revPerSec * (length / revs) * boost;
		if(!Double.isFinite(target)) target = state.smoothedRate;
		if(dt > 0) {
			double alpha = 1.0 - Math.exp(-dt / RATE_TAU);
			state.smoothedRate += (target - state.smoothedRate) * alpha;
			state.clock += state.smoothedRate * dt;
		}
		state.lastNanos = nanos;
		state.visualSpeed = bogey.visualSpeed;
		return wrap(state.clock, length);
	}

	private static State stateOf(PhysicsBogeyBlockEntity bogey, long nanos, double visualSpeed) {
		synchronized(STATES) {
			State existing = STATES.get(bogey);
			if(existing != null) return existing;
			BlockPos pos = bogey.getBlockPos();
			var vehicle = Sable.HELPER.getContaining(bogey);
			Mount mount = pos == null || bogey.getLevel() == null ? null : new Mount(bogey.getLevel().dimension(),
					vehicle == null ? null : vehicle.getUniqueId(), pos.asLong());
			State byPos = mount == null ? null : BY_POS.get(mount);
			if(byPos == null) byPos = new State(nanos, visualSpeed);
			STATES.put(bogey, byPos);
			if(mount != null) BY_POS.put(mount, byPos);
			return byPos;
		}
	}

	private static double animationLength(String modelId, CompoundTag extra) {
		try {
			Class<?> loader = Class.forName("com.crystaelix.simurail.addon.client.bbmodel.BbModelLibrary");
			Object length = loader.getMethod("animationLength", String.class, String.class)
					.invoke(null, modelId, FreeBogeyCompat.animationName(extra));
			return length instanceof Number number ? number.doubleValue() : 0;
		}
		catch(ReflectiveOperationException | LinkageError | RuntimeException ignored) {
			return 0;
		}
	}

	private static double wrap(double time, double length) {
		if(length <= 1.0e-4 || !Double.isFinite(time)) return 0;
		double wrapped = time % length;
		return wrapped < 0 ? wrapped + length : wrapped;
	}

	private static double clamp(double value, double min, double max) {
		return Math.max(min, Math.min(max, value));
	}

	private record Mount(ResourceKey<Level> dimension, UUID vehicle, long position) {}

	private static final class State {
		private long sampleFrame = Long.MIN_VALUE;
		private long lastNanos;
		private double visualSpeed;
		private double smoothedRate;
		private double clock;

		private State(long lastNanos, double visualSpeed) {
			this.lastNanos = lastNanos;
			this.visualSpeed = visualSpeed;
		}
	}
}

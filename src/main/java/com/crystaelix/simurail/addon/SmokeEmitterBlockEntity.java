package com.crystaelix.simurail.addon;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.joml.Vector3d;

import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 按红石或行驶里程喷气鸣烟囱粒子。
 * Emits Railways chimney puffs from redstone or distance travelled.
 */
public final class SmokeEmitterBlockEntity extends SmartBlockEntity implements MenuProvider {

	public static final int MIN_DISTANCE = 2;
	public static final int MAX_DISTANCE = 15;
	public static final int MIN_DENSITY = 1;
	public static final int MAX_DENSITY = 10;
	public static final int MIN_EMISSION_ACCELERATION = 1;
	public static final int MAX_EMISSION_ACCELERATION = 10;
	public static final int MIN_EMISSION_SPEED = 1;
	public static final int MAX_EMISSION_SPEED = 50;
	private static final int TICKS_PER_SECOND = 20;
	private static final int AUTOMATIC_BURST_TICKS = TICKS_PER_SECOND / 2;
	private static final int MAX_AUTOMATIC_ACTIVE_BURSTS = 32;
	private static final double METRES_PER_AUTOMATIC_BURST = 10.0D;
	private static final double PAIR_SEARCH_DISTANCE_SQUARED = 32.0D * 32.0D;
	private static final double STOPPED_SPEED = 0.05D;
	private static final double ACCELERATION_STEP = 0.0005D;
	private static final double SPEED_STEP = 0.01D;
	private static final Set<SmokeEmitterBlockEntity> LOADED_EMITTERS = ConcurrentHashMap.newKeySet();

	private int maximumDistance = 6;
	private int density = 4;
	private int emissionAcceleration = 4;
	private int emissionSpeed = 10;
	private final ArrayDeque<Long> automaticBurstEndTicks = new ArrayDeque<>();
	private double automaticMetresSinceBurst;
	private boolean automaticWasRunning;
	private boolean pairedAutomaticModeActive;

	public SmokeEmitterBlockEntity(BlockPos pos, BlockState state) {
		super(SimurailBrakeWeakenerBlocks.SMOKE_EMITTER.get(), pos, state);
	}

	@Override
	public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
	}

	@Override
	public void tick() {
		super.tick();
		if (level == null || level.isClientSide()) {
			return;
		}

		boolean powered = level.hasNeighborSignal(worldPosition);
		if (!isAutomatic()) {
			resetAutomaticBursts();
			if (powered) {
				emitSmoke();
			}
			return;
		}
		tickAutomaticEmitter(powered);
	}

	private void tickAutomaticEmitter(boolean powered) {
		if (powered) {
			resetAutomaticBursts();
			return;
		}

		double speed = getPhysicsBogeySpeed();
		if (speed < STOPPED_SPEED) {
			resetAutomaticBursts();
			return;
		}

		long gameTime = level.getGameTime();
		if (hasOppositeHorizontalAutomaticEmitter()) {
			if (!pairedAutomaticModeActive) {
				clearAutomaticBursts();
				pairedAutomaticModeActive = true;
			}
			tickPhaseShiftedAutomaticEmitter(gameTime, speed);
			return;
		}
		if (pairedAutomaticModeActive) {
			clearAutomaticBursts();
			pairedAutomaticModeActive = false;
		}
		tickStandaloneAutomaticEmitter(gameTime, speed);
	}

	/**
	 * Each 10 metres travelled begins one half-second smoke batch. Keeping all
	 * active batch end ticks makes high-speed batches overlap naturally.
	 */
	private void tickStandaloneAutomaticEmitter(long gameTime, double speed) {
		discardExpiredAutomaticBursts(gameTime);
		if (!automaticWasRunning) {
			automaticWasRunning = true;
			automaticMetresSinceBurst = 0.0D;
			startAutomaticBurst(gameTime);
		}
		else {
			double distanceThisTick = Math.min(speed / TICKS_PER_SECOND,
					METRES_PER_AUTOMATIC_BURST * MAX_AUTOMATIC_ACTIVE_BURSTS);
			automaticMetresSinceBurst += distanceThisTick;
			double startedBursts = Math.floor(automaticMetresSinceBurst / METRES_PER_AUTOMATIC_BURST);
			automaticMetresSinceBurst -= startedBursts * METRES_PER_AUTOMATIC_BURST;

			int availableSlots = MAX_AUTOMATIC_ACTIVE_BURSTS - automaticBurstEndTicks.size();
			int startCount = Math.min(availableSlots, (int)Math.min(startedBursts, Integer.MAX_VALUE));
			for (int i = 0; i < startCount; i++) {
				startAutomaticBurst(gameTime);
			}
		}

		for (int i = 0, activeBurstCount = automaticBurstEndTicks.size(); i < activeBurstCount; i++) {
			emitSmoke();
		}
	}

	/**
	 * Opposed horizontal emitters on one physical body imitate alternating valve
	 * gear by starting their half-second batches half a pulse apart. At high speed
	 * the batches can overlap, but their start ticks never coincide.
	 */
	private void tickPhaseShiftedAutomaticEmitter(long gameTime, double speed) {
		discardExpiredAutomaticBursts(gameTime);
		int intervalTicks = Math.max(1, (int)Math.round(
				METRES_PER_AUTOMATIC_BURST * TICKS_PER_SECOND / speed));
		long sidePhase = horizontalSidePhase(getBlockState().getValue(SmokeEmitterBlock.FACING));
		boolean startsBurst;
		if (intervalTicks == 1) {
			// A full-tick pulse period cannot be split further. Alternate ticks so
			// opposite sides still never begin a burst on the same game tick.
			startsBurst = Math.floorMod(gameTime, 2L) == sidePhase;
		}
		else {
			long startOffset = sidePhase == 0L ? 0L : Math.max(1, intervalTicks / 2);
			startsBurst = Math.floorMod(gameTime, (long)intervalTicks) == startOffset;
		}
		if (startsBurst) {
			startAutomaticBurst(gameTime);
		}

		for (int i = 0, activeBurstCount = automaticBurstEndTicks.size(); i < activeBurstCount; i++) {
			emitSmoke();
		}
	}

	private void startAutomaticBurst(long gameTime) {
		if (automaticBurstEndTicks.size() < MAX_AUTOMATIC_ACTIVE_BURSTS) {
			automaticBurstEndTicks.addLast(gameTime + AUTOMATIC_BURST_TICKS);
		}
	}

	private void discardExpiredAutomaticBursts(long gameTime) {
		while (!automaticBurstEndTicks.isEmpty() && automaticBurstEndTicks.peekFirst() <= gameTime) {
			automaticBurstEndTicks.removeFirst();
		}
	}

	private void clearAutomaticBursts() {
		automaticBurstEndTicks.clear();
		automaticMetresSinceBurst = 0.0D;
		automaticWasRunning = false;
	}

	private void resetAutomaticBursts() {
		clearAutomaticBursts();
		pairedAutomaticModeActive = false;
	}

	private boolean hasOppositeHorizontalAutomaticEmitter() {
		Direction facing = getBlockState().getValue(SmokeEmitterBlock.FACING);
		if (!facing.getAxis().isHorizontal()) {
			return false;
		}

		Direction oppositeFacing = facing.getOpposite();
		for (SmokeEmitterBlockEntity candidate : LOADED_EMITTERS) {
			if (candidate == this || candidate.isRemoved() || candidate.getLevel() != level || !candidate.isAutomatic()) {
				continue;
			}
			if (candidate.getBlockState().getValue(SmokeEmitterBlock.FACING) == oppositeFacing
					&& isOnSamePhysicalCarrier(candidate)) {
				return true;
			}
		}
		return false;
	}

	private boolean isOnSamePhysicalCarrier(SmokeEmitterBlockEntity candidate) {
		SubLevel ownSubLevel = Sable.HELPER.getContaining(this);
		SubLevel candidateSubLevel = Sable.HELPER.getContaining(candidate);
		if (ownSubLevel != null || candidateSubLevel != null) {
			return ownSubLevel != null && ownSubLevel == candidateSubLevel;
		}
		return worldPosition.distSqr(candidate.worldPosition) <= PAIR_SEARCH_DISTANCE_SQUARED;
	}

	private static long horizontalSidePhase(Direction facing) {
		return switch (facing) {
			case NORTH, WEST -> 0L;
			case SOUTH, EAST -> 1L;
			default -> 0L;
		};
	}

	public void onRedstoneChanged() {
		// Tick reads the signal directly, so an update is reflected on the first following game tick.
	}

	@Override
	public void onLoad() {
		super.onLoad();
		LOADED_EMITTERS.add(this);
	}

	@Override
	public void invalidate() {
		LOADED_EMITTERS.remove(this);
		resetAutomaticBursts();
		super.invalidate();
	}

	public int getMaximumDistance() {
		return maximumDistance;
	}

	public int getDensity() {
		return density;
	}

	public int getEmissionAcceleration() {
		return emissionAcceleration;
	}

	public int getEmissionSpeed() {
		return emissionSpeed;
	}

	public void setSettings(int maximumDistance, int density, int emissionSpeed, int emissionAcceleration) {
		this.maximumDistance = Mth.clamp(maximumDistance, MIN_DISTANCE, MAX_DISTANCE);
		this.density = Mth.clamp(density, MIN_DENSITY, MAX_DENSITY);
		this.emissionSpeed = Mth.clamp(emissionSpeed, MIN_EMISSION_SPEED, MAX_EMISSION_SPEED);
		this.emissionAcceleration = Mth.clamp(emissionAcceleration,
				MIN_EMISSION_ACCELERATION, MAX_EMISSION_ACCELERATION);
		setChanged();
		sendData();
	}

	private boolean isAutomatic() {
		return getBlockState().getBlock() instanceof SmokeEmitterBlock block && block.isAutomatic();
	}

	private double getPhysicsBogeySpeed() {
		SubLevel emitterSubLevel = Sable.HELPER.getContaining(this);
		if (emitterSubLevel instanceof ServerSubLevel subLevel) {
			return finiteSpeed(subLevel);
		}

		// A smoke block may sit beside a physical bogey rather than inside its sub-level.
		// In that case use the nearest loaded Simurail physical bogey in the same dimension.
		double nearestDistanceSquared = 16.0D * 16.0D;
		ServerSubLevel nearestBogeySubLevel = null;
		for (PhysicsBogeyBlockEntity bogey : PhysicsBogeyBlockEntity.LOADED_BOGEYS) {
			if (bogey == null || bogey.isRemoved() || bogey.getLevel() != level) {
				continue;
			}
			if (!(Sable.HELPER.getContaining(bogey) instanceof ServerSubLevel bogeySubLevel)) {
				continue;
			}
			double distanceSquared = bogey.getBlockPos().distSqr(worldPosition);
			if (distanceSquared < nearestDistanceSquared) {
				nearestDistanceSquared = distanceSquared;
				nearestBogeySubLevel = bogeySubLevel;
			}
		}
		return nearestBogeySubLevel == null ? 0.0D : finiteSpeed(nearestBogeySubLevel);
	}

	private static double finiteSpeed(ServerSubLevel subLevel) {
		double speed = subLevel.latestLinearVelocity.length();
		return Double.isFinite(speed) ? speed : 0.0D;
	}

	private void emitSmoke() {
		if (!(level instanceof ServerLevel serverLevel)) {
			return;
		}

		Direction facing = getBlockState().getValue(SmokeEmitterBlock.FACING);
		Vector3d origin = new Vector3d(worldPosition.getX() + 0.5D + facing.getStepX() * 0.55D,
				worldPosition.getY() + 0.5D + facing.getStepY() * 0.55D,
				worldPosition.getZ() + 0.5D + facing.getStepZ() * 0.55D);
		Vector3d direction = new Vector3d(facing.getStepX(), facing.getStepY(), facing.getStepZ());
		ServerLevel particleLevel = serverLevel;

		if (Sable.HELPER.getContaining(this) instanceof ServerSubLevel subLevel) {
			if (subLevel.isRemoved()) {
				// Plot removal can leave the block entity in the tick list for one
				// more server tick.  Its pose and player target are no longer valid.
				return;
			}
			subLevel.logicalPose().transformPosition(origin);
			subLevel.logicalPose().transformNormal(direction);
			ServerLevel resolvedLevel = subLevel.getLevel();
			if (resolvedLevel == null) {
				// A sub-level can briefly be detached while a plot is restored or
				// unloaded. Do not attempt to create or broadcast particles then.
				return;
			}
			particleLevel = resolvedLevel;
		}
		if (direction.lengthSquared() < 1.0E-8D) {
			return;
		}
		direction.normalize();

		Vector3d firstPerpendicular = perpendicularTo(direction);
		Vector3d secondPerpendicular = new Vector3d(direction).cross(firstPerpendicular).normalize();
		RandomSource random = particleLevel.getRandom();
		// Railways' original puff factory only consumes its vertical velocity.
		// The custom directional variant retains its original animation while
		// supplying an explicit all-axis nozzle velocity and acceleration.
		double initialSpeed = emissionSpeed * SPEED_STEP;
		double acceleration = emissionAcceleration * ACCELERATION_STEP;
		for (int i = 0; i < density; i++) {
			double lateralA = random.nextGaussian() * 0.09D;
			double lateralB = random.nextGaussian() * 0.09D;
			Vector3d position = new Vector3d(origin).fma(lateralA, firstPerpendicular).fma(lateralB, secondPerpendicular);
			Vector3d velocity = new Vector3d(direction).mul(initialSpeed)
					.fma(random.nextGaussian() * 0.018D, firstPerpendicular)
					.fma(random.nextGaussian() * 0.018D, secondPerpendicular);
			Vector3d directionalAcceleration = new Vector3d(direction).mul(acceleration);
			DirectionalPuffSmokeParticleData particle = new DirectionalPuffSmokeParticleData(
					velocity.x, velocity.y, velocity.z,
					directionalAcceleration.x, directionalAcceleration.y, directionalAcceleration.z, maximumDistance);
			// Use the long-distance packet so the server broadcasts smoke to players
			// within the vanilla extended particle range (256 blocks) instead of the
			// normal short-range particle radius.
			// ServerLevel's player-targeted overload dereferences the target while
			// constructing the packet.  A Sable sub-level can legitimately have no
			// resolved target during plot restoration or a dimension transition, so
			// never pass null; broadcast once per current player instead.
			for (ServerPlayer player : particleLevel.players()) {
				if (player == null || player.isRemoved() || !player.isAlive()) {
					continue;
				}
				particleLevel.sendParticles(player, particle, true,
						position.x, position.y, position.z, 0, 0.0D, 0.0D, 0.0D, 0.0D);
			}
		}
	}

	private static Vector3d perpendicularTo(Vector3d direction) {
		Vector3d reference = Math.abs(direction.y) < 0.9D ? new Vector3d(0.0D, 1.0D, 0.0D) : new Vector3d(1.0D, 0.0D, 0.0D);
		return reference.cross(direction).normalize();
	}

	@Override
	public Component getDisplayName() {
		return getBlockState().getBlock().getName();
	}

	@Override
	public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
		return new SmokeEmitterMenu(containerId, this);
	}

	@Override
	protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.write(tag, registries, clientPacket);
		tag.putInt("maximum_distance", maximumDistance);
		tag.putInt("density", density);
		tag.putInt("emission_speed", emissionSpeed);
		tag.putInt("emission_acceleration", emissionAcceleration);
	}

	@Override
	protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.read(tag, registries, clientPacket);
		maximumDistance = Mth.clamp(tag.contains("maximum_distance") ? tag.getInt("maximum_distance") : 6,
				MIN_DISTANCE, MAX_DISTANCE);
		density = Mth.clamp(tag.contains("density") ? tag.getInt("density") : 4, MIN_DENSITY, MAX_DENSITY);
		emissionSpeed = Mth.clamp(tag.contains("emission_speed") ? tag.getInt("emission_speed") : 10,
				MIN_EMISSION_SPEED, MAX_EMISSION_SPEED);
		emissionAcceleration = Mth.clamp(tag.contains("emission_acceleration") ? tag.getInt("emission_acceleration") : 4,
				MIN_EMISSION_ACCELERATION, MAX_EMISSION_ACCELERATION);
	}
}

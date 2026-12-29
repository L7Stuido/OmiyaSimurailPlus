package com.crystaelix.simurail.addon;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.joml.Vector3d;

import com.crystaelix.simurail.addon.compat.DriveBySableSmokeInput;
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
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 按红石、DriveBySable 线缆信号或行驶里程触发排烟。
 * Emit one smoke batch per active pulse and tick.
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
	private static final double STOPPED_SPEED = DieselExhaust.STOPPED_SPEED;
	private static final double ACCELERATION_STEP = 0.0005D;
	private static final double SPEED_STEP = 0.01D;
	private static final Set<SmokeEmitterBlockEntity> LOADED_EMITTERS = ConcurrentHashMap.newKeySet();

	public static Iterable<SmokeEmitterBlockEntity> loadedEmitters() {
		return java.util.Collections.unmodifiableSet(LOADED_EMITTERS);
	}

	private SmokeEmitterTransform transform = SmokeEmitterTransform.ZERO;
	private int maximumDistance = 6;
	private int density = 4;
	private int emissionAcceleration = 4;
	private int emissionSpeed = 10;
	private final ArrayDeque<Long> automaticBurstEndTicks = new ArrayDeque<>();
	private double automaticMetresSinceBurst;
	private boolean automaticWasRunning;
	private boolean pairedAutomaticModeActive;
	private boolean fourBeat;
	private boolean diesel;
	private final DieselExhaust exhaust = new DieselExhaust();
	private long dieselInputUntil;
	private boolean engineRunning;
	private double rpmRatio;
	private double engineLoad;
	private net.minecraft.core.BlockPos driverPos;

	public boolean fourBeat() { return fourBeat; }
	public boolean diesel() { return diesel; }

	void setDieselInput(boolean running, double rpm, double load) {
		if (dieselInputUntil <= level.getGameTime()) resetAutomaticBursts();
		engineRunning = running;
		rpmRatio = Math.clamp(rpm, 0, 1);
		engineLoad = Math.clamp(load, 0, 1);
		dieselInputUntil = level.getGameTime() + SmokeEmitterAccess.INPUT_TICKS;
	}

	void clearDieselInput() {
		exhaust.reset();
		dieselInputUntil = 0;
	}

	public void setFourBeat(boolean enabled) {
		fourBeat = enabled && isAutomatic();
		resetAutomaticBursts();
		setChanged();
		sendData();
	}

	public SmokeEmitterBlockEntity(BlockPos pos, BlockState state) {
		super(SimurailBrakeWeakenerBlocks.SMOKE_EMITTER.get(), pos, state);
	}

	@Override
	public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
	}

	@Override
	public void tick() {
		super.tick();
		if (level == null || level.isClientSide() || isRemoved() || !level.hasChunkAt(worldPosition)
				|| level.getBlockEntity(worldPosition) != this) {
			return;
		}

		boolean powered = DriveBySableSmokeInput.isPowered(level, worldPosition)
				|| level.hasNeighborSignal(worldPosition);
		if (diesel && level.getGameTime() < dieselInputUntil) {
			// An external engine can idle at a standstill. The automatic
			// emitter's redstone/cable cut-off still takes priority.
			if (engineRunning && !(isAutomatic() && powered)) emitDiesel(DieselExhaust.puff(density, rpmRatio, engineLoad));
			return;
		}
		if (!isAutomatic()) {
			resetAutomaticBursts();
			if (powered) {
				emitSmoke();
			}
			return;
		}
		tickAutomaticEmitter(powered);
	}

	private void emitDiesel(DieselExhaust.Puff puff) {
		if (puff.count() > 0) emitSmoke(puff.count(), puff.soot(), puff.speedScale());
	}

	// DP owns the 16-tick snapshot TTL. Never extend it by copying a sample into
	// the explicit ten-tick input, which has its own independently refreshed lease.
	private static final class VehicleEngine {
		private static final Method SAMPLE = lookup("sample", BlockEntity.class);
		// DP audio.3 separated the engine bit from cab inputs. Its engineRunning
		// and sample methods read the same UUID-checked, expiring frame. Probe
		// the API once so load, running and rpm always come from a single read.
		private static final boolean PHYSICAL = lookup("engineRunning", Level.class, BlockPos.class) != null;

		private static Method lookup(String name, Class<?>... arguments) {
			try {
				Class<?> api = Class.forName("com.shanhaii.omiyadashpanels.api.VehicleAudioAccess");
				return api.getMethod(name, arguments);
			} catch (ReflectiveOperationException | LinkageError unavailable) {
				return null;
			}
		}

		static float[] sample(BlockEntity emitter) {
			if (SAMPLE == null) return null;
			try {
				if (SAMPLE.invoke(null, emitter) instanceof float[] frame) return frame;
			} catch (ReflectiveOperationException | LinkageError unavailable) {
				// A missing bridge leaves the existing travel scheduler in control.
			}
			return null;
		}
	}

	private void tickAutomaticEmitter(boolean powered) {
		if (powered) {
			exhaust.reset();
			resetAutomaticBursts();
			return;
		}

		if (diesel && Sable.HELPER.getContaining(this) instanceof ServerSubLevel body) {
			if (body.isRemoved() || body.getLevel() != level) {
				exhaust.reset();
				resetAutomaticBursts();
				return;
			}
			var puff = exhaust.sample(body.getUniqueId(), level.getGameTime(), finiteSpeed(body), density,
					VehicleEngine.sample(this), VehicleEngine.PHYSICAL);
			if (puff != null) {
				resetAutomaticBursts();
				emitDiesel(puff);
				return;
			}
		}

		if (fourBeat) {
			if (Sable.HELPER.getContaining(this) instanceof ServerSubLevel body) emitExhaust(body);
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

	private boolean isDriver(PhysicsBogeyBlockEntity bogey, ServerSubLevel body) {
		return !bogey.isRemoved() && Sable.HELPER.getContaining(bogey) == body
				&& bogey.getOptions() != null && bogey.getOptions().type != null
				&& SteamWheel.driver(bogey.getOptions().type.extra());
	}

	private void emitExhaust(ServerSubLevel body) {
		PhysicsBogeyBlockEntity driver = null;
		if (driverPos != null && level.hasChunkAt(driverPos)
				&& level.getBlockEntity(driverPos) instanceof PhysicsBogeyBlockEntity cached && isDriver(cached, body)) {
			driver = cached;
		} else {
			for (var actor : body.getPlot().getBlockEntityActors()) {
				if (actor instanceof PhysicsBogeyBlockEntity bogey && isDriver(bogey, body)) {
					driver = bogey;
					driverPos = bogey.getBlockPos();
					break;
				}
			}
		}
		if (driver == null) return;
		var motion = ((SteamWheel.Carrier)driver).simurail$steamWheel();
		motion.update(driver);
		for (int i = 0; i < motion.beats(); i++) emitSmoke(Math.max(1, (int)Math.round(density * motion.exhaust())));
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
	public void onChunkUnloaded() {
		clearDieselInput();
		resetAutomaticBursts();
		super.onChunkUnloaded();
	}

	@Override
	public void invalidate() {
		LOADED_EMITTERS.remove(this);
		clearDieselInput();
		resetAutomaticBursts();
		super.invalidate();
	}

	public SmokeEmitterTransform transform() {
		return transform;
	}

	public void setTransform(SmokeEmitterTransform next) {
		if (transform.equals(next)) return;
		transform = next;
		setChanged();
		sendData();
	}

	@Override
	protected net.minecraft.world.phys.AABB createRenderBoundingBox() {
		return new net.minecraft.world.phys.AABB(worldPosition).inflate(3.5);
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
		setSettings(maximumDistance, density, emissionSpeed, emissionAcceleration, fourBeat, diesel);
	}

	public void setSettings(int maximumDistance, int density, int emissionSpeed, int emissionAcceleration,
			boolean fourBeat, boolean diesel) {
		boolean useBeats = fourBeat && isAutomatic();
		if (useBeats != this.fourBeat) resetAutomaticBursts();
		if (this.diesel != diesel) clearDieselInput();
		this.fourBeat = useBeats;
		this.diesel = diesel;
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

	private void emitSmoke() { emitSmoke(density); }

	private void emitSmoke(int particleCount) {
		emitSmoke(particleCount, diesel ? DirectionalPuffSmokeParticleData.MAX_SOOT : 0, 1);
	}

	private void emitSmoke(int particleCount, int soot, double speedScale) {
		if (!(level instanceof ServerLevel serverLevel)) {
			return;
		}

		Direction facing = getBlockState().getValue(SmokeEmitterBlock.FACING);
		Vector3d direction = transform.direction(facing);
		Vector3d origin = transform.nozzle(worldPosition, direction);
		ServerLevel particleLevel = serverLevel;
		Vector3d carrier = new Vector3d();

		if (Sable.HELPER.getContaining(this) instanceof ServerSubLevel subLevel) {
			if (subLevel.isRemoved()) {
				// Plot removal can leave the block entity in the tick list for one
				// more server tick.  Its pose and player target are no longer valid.
				return;
			}
			subLevel.logicalPose().transformPosition(origin);
			subLevel.logicalPose().transformNormal(direction);
			// Rigid-body point velocity at the nozzle, converted from blocks/second to blocks/tick.
			Vector3d arm = new Vector3d(origin).sub(subLevel.logicalPose().position());
			subLevel.latestAngularVelocity.cross(arm, carrier);
			carrier.add(subLevel.latestLinearVelocity).div(TICKS_PER_SECOND);
			if (!carrier.isFinite()) carrier.zero();
			ServerLevel resolvedLevel = subLevel.getLevel();
			if (resolvedLevel == null) {
				// A sub-level can briefly be detached while a plot is restored or
				// unloaded. Do not attempt to create or broadcast particles then.
				return;
			}
			particleLevel = resolvedLevel;
		}
		if (!origin.isFinite() || !direction.isFinite() || direction.lengthSquared() < 1.0E-8D) {
			return;
		}
		direction.normalize();

		double speed = emissionSpeed * SPEED_STEP * speedScale;
		double acceleration = emissionAcceleration * ACCELERATION_STEP;
		var batch = new DirectionalPuffSmokeParticleData(direction.x * speed, direction.y * speed, direction.z * speed,
				direction.x * acceleration, direction.y * acceleration, direction.z * acceleration, maximumDistance, particleCount, soot);
		// Vanilla count zero passes the three offsets as a velocity. Keep it separate from the
		// nozzle jet so that the train's movement never consumes the configured spray distance.
		for (ServerPlayer player : particleLevel.players()) {
			if (player == null || player.isRemoved() || !player.isAlive()) continue;
			particleLevel.sendParticles(player, batch, true, origin.x, origin.y, origin.z,
					0, carrier.x, carrier.y, carrier.z, 1.0D);
		}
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
		transform.write(tag);
		tag.putBoolean("OmiyaDieselSmoke", diesel);
		if (fourBeat) tag.putBoolean("OmiyaFourBeat", true);
		tag.putInt("maximum_distance", maximumDistance);
		tag.putInt("density", density);
		tag.putInt("emission_speed", emissionSpeed);
		tag.putInt("emission_acceleration", emissionAcceleration);
	}

	@Override
	protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.read(tag, registries, clientPacket);
		transform = SmokeEmitterTransform.read(tag);
		clearDieselInput();
		resetAutomaticBursts();
		diesel = tag.getBoolean("OmiyaDieselSmoke");
		fourBeat = isAutomatic() && tag.getBoolean("OmiyaFourBeat");
		maximumDistance = Mth.clamp(tag.contains("maximum_distance") ? tag.getInt("maximum_distance") : 6,
				MIN_DISTANCE, MAX_DISTANCE);
		density = Mth.clamp(tag.contains("density") ? tag.getInt("density") : 4, MIN_DENSITY, MAX_DENSITY);
		emissionSpeed = Mth.clamp(tag.contains("emission_speed") ? tag.getInt("emission_speed") : 10,
				MIN_EMISSION_SPEED, MAX_EMISSION_SPEED);
		emissionAcceleration = Mth.clamp(tag.contains("emission_acceleration") ? tag.getInt("emission_acceleration") : 4,
				MIN_EMISSION_ACCELERATION, MAX_EMISSION_ACCELERATION);
	}
}

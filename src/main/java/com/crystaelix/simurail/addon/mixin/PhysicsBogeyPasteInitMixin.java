package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.BogeyBlueprintNbt;
import com.crystaelix.simurail.addon.BogeyPasteRecovery;
import com.crystaelix.simurail.addon.BogeyRecoveryScheduler;
import com.crystaelix.simurail.addon.FreeBogeyCompat;
import com.crystaelix.simurail.addon.PhysicsBogeyPasteInit;
import com.crystaelix.simurail.addon.PhysicsBogeyTrackRecovery;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.api.physics.AuxiliaryPhysicsBody;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyAxle;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyOptions;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyRenderDataPacket;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintHandle;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import foundry.veil.api.network.VeilPacketManager;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import com.crystaelix.simurail.addon.SteamWheel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Restore loaded bogey physics once, then probe without rebuilding it. */
@Mixin(PhysicsBogeyBlockEntity.class)
public abstract class PhysicsBogeyPasteInitMixin implements PhysicsBogeyPasteInit, SteamWheel.Carrier {
	@Unique private SteamWheel simurail$steam;

	@Override public SteamWheel simurail$steamWheel() {
		if (simurail$steam == null) simurail$steam = new SteamWheel();
		return simurail$steam;
	}


	@Shadow protected boolean initialized;
	@Shadow protected AuxiliaryPhysicsBody pivot;
	@Shadow protected CompoundTag pivotTag;
	@Shadow protected Vector3d localPivotOffset;
	@Shadow protected Quaterniond localPivotRot;
	@Shadow protected GenericConstraintHandle pivotJoint;
	@Shadow protected GenericConstraintHandle motorJoint;
	@Shadow @Final protected Vector3d lastLocalPivotOffset;
	@Shadow @Final protected Quaterniond lastLocalPivotRot;
	@Shadow protected double lastVisualSpeed;
	@Shadow @Final protected PhysicsBogeyAxle axleFront;
	@Shadow @Final protected PhysicsBogeyAxle axleBack;
	@Shadow @Final public PhysicsBogeyOptions options;
	@Shadow protected abstract void removePivot(ServerSubLevel subLevel);

	@Unique private static final Logger simurail$PASTE_LOG = LoggerFactory.getLogger(SimurailBrakeWeakener.MOD_ID);
	@Unique private final BogeyPasteRecovery simurail$recovery = new BogeyPasteRecovery();
	@Unique private long simurail$lastRecoveryWarning = Long.MIN_VALUE;
	@Unique private boolean simurail$preparedByScheduler;
	/* A paste can finish before the client starts tracking the new block entity.
	 * Keep sending the authoritative render state for a short window so the
	 * first packet is not the only opportunity to initialize client animation. */
	@Unique private int simurail$renderSyncTicks;
	@Unique private long simurail$lastGameTick = Long.MIN_VALUE;
	@Unique private CompoundTag simurail$mappedBlueprintPivot;

	@Override
	public long simurail$lastGameTick() { return simurail$lastGameTick; }

	@Inject(method = "read", at = @At("TAIL"), require = 1)
	private void simurail$queueLoadedOptions(CompoundTag tag, HolderLookup.Provider registries,
			boolean clientPacket, CallbackInfo callbackInfo) {
		if (tag.contains("OmiyaDriverPhase") && (!clientPacket || simurail$steam == null)) {
			simurail$steamWheel().load(tag);
		}
		if(!clientPacket && tag.contains("options")) {
			simurail$mappedBlueprintPivot = tag.contains(BogeyBlueprintNbt.MAPPED_PIVOT)
					? tag.getCompound(BogeyBlueprintNbt.MAPPED_PIVOT).copy() : null;
			simurail$requestRecovery(tag.getBoolean(BogeyBlueprintNbt.PASTED));
		}
	}

	@Override
	public void simurail$reinitializeFromNbt() {
		simurail$requestRecovery(true);
	}

	@Override
	public void simurail$restoreBlueprintPivot(CompoundTag mappedPivot) {
		simurail$mappedBlueprintPivot = mappedPivot == null ? null : mappedPivot.copy();
	}

	@Override
	public void simurail$ensureRecovery(boolean pasted) {
		if(!simurail$recovery.needsRebuild() && !simurail$hasValidPhysics()) {
			simurail$recovery.request(pasted);
		}
	}

	@Override
	public boolean simurail$needsRecovery() { return simurail$recovery.needsRebuild(); }

	@Override
	public boolean simurail$hasValidPhysics() {
		return initialized && pivot != null && !pivot.isRemoved()
				&& pivotJoint != null && pivotJoint.isValid() && motorJoint != null && motorJoint.isValid();
	}

	@Override
	public boolean simurail$discardStalePhysics(ServerSubLevel subLevel) {
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		if(subLevel.getLevel().getBlockEntity(bogey.getBlockPos()) == bogey) return false;
		try {
			removePivot(subLevel);
			initialized = false;
			return true;
		} catch(RuntimeException exception) {
			simurail$warnRecovery(subLevel, "Retrying stale bogey physics cleanup at {}", exception);
			return false;
		}
	}

	@Override
	public void simurail$prepareRecovery(ServerSubLevel subLevel, RigidBodyHandle handle, double timeStep) {
		// Do not tick forces or axles here. The normal actor callback does that once.
		simurail$preparedByScheduler = true;
		simurail$tryRestore(subLevel, handle, timeStep);
	}

	@Inject(method = "write", at = @At("TAIL"), require = 1)
	private void simurail$savePendingPaste(CompoundTag tag, HolderLookup.Provider registries,
			boolean clientPacket, CallbackInfo callbackInfo) {
		if (simurail$steam != null) simurail$steam.save(tag);
		if(!clientPacket && simurail$recovery.isPastePending()) {
			tag.putBoolean(BogeyBlueprintNbt.PASTED, true);
			if(simurail$mappedBlueprintPivot != null) tag.put(BogeyBlueprintNbt.MAPPED_PIVOT, simurail$mappedBlueprintPivot.copy());
		}
	}

	@Unique
	private void simurail$requestRecovery(boolean pasted) {
		Level level = ((PhysicsBogeyBlockEntity)(Object)this).getLevel();
		// loadStatic() reads before attaching a level. Retain that request.
		if(level != null && level.isClientSide()) return;
		CompoundTag extra = options != null && options.type != null ? options.type.extra() : null;
		if(pasted || FreeBogeyCompat.isFree(extra)) {
			simurail$recovery.request(pasted);
			BogeyRecoveryScheduler.watch((PhysicsBogeyBlockEntity)(Object)this, pasted);
		}
	}

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 1)
	private void simurail$deferGameTickInit(CallbackInfo callbackInfo) {
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		Level level = bogey.getLevel();
		if(simurail$recovery.needsRebuild() && level != null && !level.isClientSide()
				&& Sable.HELPER.getContaining(bogey) instanceof ServerSubLevel) {
			// tick() dereferences pivot after init(): defer the entire callback
			// until physics has safely completed the pending rebuild.
			callbackInfo.cancel();
		}
	}

	@Inject(method = "tick", at = @At("TAIL"), require = 1)
	private void simurail$sendRecoveryRenderData(CallbackInfo callbackInfo) {
		Level tickLevel = ((PhysicsBogeyBlockEntity)(Object)this).getLevel();
		if(tickLevel != null && !tickLevel.isClientSide()) {
			simurail$lastGameTick = tickLevel.getGameTime();
			if (options != null && options.type != null && SteamWheel.enabled(options.type.extra())) {
				simurail$steamWheel().update((PhysicsBogeyBlockEntity)(Object)this);
			}
		}
		if(simurail$renderSyncTicks <= 0) {
			return;
		}
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		Level level = bogey.getLevel();
		if(level == null || level.isClientSide() || simurail$recovery.needsRebuild() || bogey.isRemoved()) {
			return;
		}
		VeilPacketManager.tracking(bogey).sendPacket(new PhysicsBogeyRenderDataPacket(bogey));
		simurail$renderSyncTicks--;
	}

	@Inject(method = "sable$physicsTick", at = @At(value = "INVOKE",
			target = "Lcom/crystaelix/simurail/content/bogey/PhysicsBogeyBlockEntity;init()V"),
			cancellable = true, require = 1)
	private void simurail$restoreOnPhysicsTick(ServerSubLevel subLevel, RigidBodyHandle handle,
			double timeStep, CallbackInfo callbackInfo) {
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		boolean prepared = simurail$preparedByScheduler;
		simurail$preparedByScheduler = false;
		// An old actor must never initialize or apply forces for a replaced BE.
		if(bogey.isRemoved() || subLevel.getLevel().getBlockEntity(bogey.getBlockPos()) != bogey
				|| (prepared ? simurail$recovery.needsRebuild() : !simurail$tryRestore(subLevel, handle, timeStep))) {
			callbackInfo.cancel();
			return;
		}
		if(options.enabled && simurail$recovery.probeDue(timeStep, !bogey.isDerailed())) {
			((PhysicsBogeyTrackRecovery)axleFront).simurail$probeMissingTrack();
			((PhysicsBogeyTrackRecovery)axleBack).simurail$probeMissingTrack();
		}
	}

	@Unique
	private boolean simurail$tryRestore(ServerSubLevel subLevel, RigidBodyHandle handle, double timeStep) {
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		if(simurail$recovery.needsRebuild()) {
			boolean ready = subLevel != null && !subLevel.isRemoved() && !bogey.isRemoved()
					&& handle != null && handle.isValid()
					&& Sable.HELPER.getContaining(bogey) == subLevel
					&& subLevel.getLevel().getBlockEntity(bogey.getBlockPos()) == bogey;
			BogeyPasteRecovery.Attempt attempt = simurail$recovery.beginRebuild(timeStep, ready);
			if(attempt == null) return false;
			try {
				// Invalidate axles even when pivot is null/already removed.
				removePivot(subLevel);
				((PhysicsBogeyTrackRecovery)axleFront).simurail$resetAxleForLoad();
				((PhysicsBogeyTrackRecovery)axleBack).simurail$resetAxleForLoad();
				if(attempt.resetPose()) {
					pivot = null;
					pivotTag = simurail$mappedBlueprintPivot == null ? null : simurail$mappedBlueprintPivot.copy();
					localPivotOffset = null;
					localPivotRot = null;
				}
				initialized = false;
				bogey.init();
				if(!simurail$hasValidPhysics()) {
					throw new IllegalStateException("Loaded bogey pivot or constraints are not ready");
				}
				simurail$recovery.rebuilt(attempt);
				simurail$mappedBlueprintPivot = null;
				// Force the stock tick path to publish too, then keep retrying after
				// recovery so a newly tracked client cannot miss the state transition.
				lastVisualSpeed = Double.NaN;
				simurail$renderSyncTicks = 20;
			}
			catch(RuntimeException exception) {
				simurail$warnRecovery(subLevel, "Retrying loaded bogey physics at {}", exception);
				return false;
			}
		}
		return !simurail$recovery.needsRebuild();
	}

	@Unique
	private void simurail$warnRecovery(ServerSubLevel subLevel, String message, RuntimeException exception) {
		long tick = subLevel.getLevel().getGameTime();
		if(simurail$lastRecoveryWarning == Long.MIN_VALUE || tick - simurail$lastRecoveryWarning >= 100) {
			simurail$lastRecoveryWarning = tick;
			simurail$PASTE_LOG.warn(message, ((PhysicsBogeyBlockEntity)(Object)this).getBlockPos(), exception);
		}
	}
}

package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.PhysicsBogeyInertia;
import com.crystaelix.simurail.addon.SimurailBrakeWeakenerConfig;
import com.crystaelix.simurail.api.physics.AuxiliaryPhysicsBody;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;

import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;

import org.joml.Vector3d;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 按配置与滑条放大 BoxAuxiliaryPhysicsBody 质量。
 * Scale BoxAuxiliaryPhysicsBody mass from config and the inertia slider.
 */
@Mixin(targets = "com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity")
public abstract class PhysicsBogeyInertiaMixin implements PhysicsBogeyInertia {

	@Unique private static final String simurail$INERTIA_KEY = "simurail_inertia_size";

	@Shadow protected AuxiliaryPhysicsBody pivot;
	@Shadow @Final protected Pose3d pivotPose;
	@Shadow protected abstract void removePivot(ServerSubLevel subLevel);
	@Shadow protected abstract void createPivot(ServerSubLevel subLevel);

	@Unique private volatile int simurail$inertiaSize = DEFAULT_SIZE;
	@Unique private volatile boolean simurail$rebuildPivotPending;
	@Unique private final Vector3d simurail$parentLinearVelocity = new Vector3d();
	@Unique private final Vector3d simurail$parentAngularVelocity = new Vector3d();
	@Unique private final Vector3d simurail$pivotOffset = new Vector3d();
	@Unique private final Vector3d simurail$pivotPointVelocity = new Vector3d();

	@Override
	public int simurail$getInertiaSize() {
		return simurail$inertiaSize;
	}

	@Override
	public void simurail$setInertiaSize(int size) {
		int sanitized = PhysicsBogeyInertia.clampSize(size);
		if(simurail$inertiaSize == sanitized) {
			return;
		}
		simurail$inertiaSize = sanitized;

		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		Level level = bogey.getLevel();
		if(level != null && !level.isClientSide() && !bogey.isRemoved()) {
			simurail$rebuildPivotPending = true;
			bogey.setChanged();
			try {
				bogey.sendData();
			}
			catch(RuntimeException ignored) {
				// A chunk can unload after the server accepted an options packet.
			}
		}
	}

	@Inject(method = "write", at = @At("TAIL"), require = 0)
	private void simurail$writeInertia(CompoundTag tag, HolderLookup.Provider registries,
			boolean clientPacket, CallbackInfo callbackInfo) {
		tag.putInt(simurail$INERTIA_KEY, simurail$inertiaSize);
	}

	@Inject(method = "writeSafe", at = @At("TAIL"), require = 0)
	private void simurail$writeSafeInertia(CompoundTag tag, HolderLookup.Provider registries,
			CallbackInfo callbackInfo) {
		tag.putInt(simurail$INERTIA_KEY, simurail$inertiaSize);
	}

	@Inject(method = "read", at = @At("TAIL"), require = 0)
	private void simurail$readInertia(CompoundTag tag, HolderLookup.Provider registries,
			boolean clientPacket, CallbackInfo callbackInfo) {
		if(tag.contains(simurail$INERTIA_KEY, Tag.TAG_INT)) {
			simurail$inertiaSize = PhysicsBogeyInertia.clampSize(tag.getInt(simurail$INERTIA_KEY));
		}
	}

	/**
	 * Recreate only from Sable's physics callback. Replacing a pivot on the
	 * server game thread can race the constraint solver. The new pivot starts
	 * with the parent body's point velocity so changing the setting does not
	 * turn a moving train into a stationary constraint target.
	 */
	@Inject(method = "sable$physicsTick", at = @At("HEAD"), cancellable = true, require = 0)
	private void simurail$rebuildPivotForInertia(ServerSubLevel subLevel, RigidBodyHandle handle,
			double timeStep, CallbackInfo callbackInfo) {
		if(!simurail$rebuildPivotPending) {
			return;
		}
		simurail$rebuildPivotPending = false;
		try {
			if(pivot != null && !pivot.isRemoved()) {
				removePivot(subLevel);
			}
			createPivot(subLevel);
			if(pivot == null || pivot.isRemoved()) {
				simurail$rebuildPivotPending = true;
				callbackInfo.cancel();
				return;
			}
			simurail$restorePivotVelocity(subLevel, handle);
		}
		catch(RuntimeException ignored) {
			// Do not let Simurail dereference a partially removed pivot this tick.
			simurail$rebuildPivotPending = true;
			callbackInfo.cancel();
		}
	}

	@Unique
	private void simurail$restorePivotVelocity(ServerSubLevel subLevel, RigidBodyHandle parentHandle) {
		RigidBodyHandle pivotHandle = pivot == null || pivot.physicsBody() == null
				? null : RigidBodyHandle.of(subLevel.getLevel(), pivot.physicsBody());
		if(pivotHandle == null || !pivotHandle.isValid() || parentHandle == null || !parentHandle.isValid()
				|| !Double.isFinite(pivotPose.position().x()) || !Double.isFinite(pivotPose.position().y())
				|| !Double.isFinite(pivotPose.position().z())
				|| !Double.isFinite(subLevel.logicalPose().position().x())
				|| !Double.isFinite(subLevel.logicalPose().position().y())
				|| !Double.isFinite(subLevel.logicalPose().position().z())) {
			return;
		}

		parentHandle.getLinearVelocity(simurail$parentLinearVelocity);
		parentHandle.getAngularVelocity(simurail$parentAngularVelocity);
		if(!simurail$isFinite(simurail$parentLinearVelocity) || !simurail$isFinite(simurail$parentAngularVelocity)) {
			return;
		}

		simurail$pivotOffset.set(pivotPose.position()).sub(subLevel.logicalPose().position());
		simurail$parentAngularVelocity.cross(simurail$pivotOffset, simurail$pivotPointVelocity);
		if(!simurail$isFinite(simurail$pivotPointVelocity)) {
			return;
		}
		simurail$pivotPointVelocity.add(simurail$parentLinearVelocity);
		pivotHandle.addLinearAndAngularVelocity(simurail$pivotPointVelocity, simurail$parentAngularVelocity);
	}

	@Unique
	private static boolean simurail$isFinite(Vector3d value) {
		return Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
	}

	@ModifyArg(
			method = "createPivot",
			at = @At(
					value = "INVOKE",
					target = "Lcom/crystaelix/simurail/api/physics/BoxAuxiliaryPhysicsBody;<init>(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lorg/joml/Vector3dc;D)V"
			),
			index = 3,
			require = 0
	)
	private double simurailBrakeWeakener$increasePivotMass(double originalMass) {
		double configuredMultiplier = SimurailBrakeWeakenerConfig.PIVOT_MASS_MULTIPLIER.get();
		double perBogeyMultiplier = simurail$inertiaSize / 100.0D;
		if(!Double.isFinite(originalMass) || originalMass <= 0 || !Double.isFinite(configuredMultiplier)
				|| configuredMultiplier < 1 || !Double.isFinite(perBogeyMultiplier) || perBogeyMultiplier <= 0) {
			return originalMass;
		}

		double adjustedMass = originalMass * configuredMultiplier * perBogeyMultiplier;
		return Double.isFinite(adjustedMass) && adjustedMass > 0 ? adjustedMass : originalMass;
	}
}

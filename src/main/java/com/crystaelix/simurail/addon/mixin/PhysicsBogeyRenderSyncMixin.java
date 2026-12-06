package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.crystaelix.simurail.api.math.MovingQuaternionfLerp;
import com.crystaelix.simurail.api.math.MovingVector3fLerp;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Prime client interpolation when a bogey receives its first post-paste state. */
@Mixin(PhysicsBogeyBlockEntity.class)
public abstract class PhysicsBogeyRenderSyncMixin {

	@Shadow @Final protected MovingVector3fLerp renderPivotOffset;
	@Shadow @Final protected MovingQuaternionfLerp renderPivotRot;
	@Shadow protected Vector3d localPivotOffset;
	@Shadow protected Quaterniond localPivotRot;

	@Unique private boolean simurail$renderStatePrimed;

	@Inject(method = "read", at = @At("TAIL"), require = 1)
	private void simurail$resetRenderInterpolation(CompoundTag tag, HolderLookup.Provider registries,
			boolean clientPacket, CallbackInfo callbackInfo) {
		// A blueprint/update tag can arrive before the first client tick. Let
		// the next authoritative packet seed both lerps for this loaded state.
		simurail$renderStatePrimed = false;
	}

	@Inject(method = "updateRenderData", at = @At("HEAD"), require = 1)
	private void simurail$prepareRenderFields(Vector3dc pivotOffset, Quaterniondc pivotRot,
			float visualSpeed, float slipSpeed, float movementSpeed, CallbackInfo callbackInfo) {
		// The upstream handler calls .set() even if init() has not run yet.
		// Prepare only the nullable pose containers, not physics or speed state.
		if(localPivotOffset == null) localPivotOffset = new Vector3d();
		if(localPivotRot == null) localPivotRot = new Quaterniond();
	}

	@Inject(method = "updateRenderData", at = @At("TAIL"), require = 1)
	private void simurail$primeRenderInterpolation(Vector3dc pivotOffset, Quaterniondc pivotRot,
			float visualSpeed, float slipSpeed, float movementSpeed, CallbackInfo callbackInfo) {
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		Level level = bogey.getLevel();
		if(simurail$renderStatePrimed || level == null || !level.isClientSide()) {
			return;
		}
		renderPivotOffset.initialize(pivotOffset);
		renderPivotRot.initialize(pivotRot);
		simurail$renderStatePrimed = true;
	}
}

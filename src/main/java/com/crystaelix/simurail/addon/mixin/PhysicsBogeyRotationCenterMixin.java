package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.FreeBogeyCompat;
import com.crystaelix.simurail.api.physics.AuxiliaryPhysicsBody;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyOptions;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 把 GUI 旋转中心加到 pivot/motor 关节锚点。
 * Add the GUI rotation center onto pivot/motor joint anchors.
 */
@Mixin(targets = "com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity")
public abstract class PhysicsBogeyRotationCenterMixin {

	@Shadow protected AuxiliaryPhysicsBody pivot;
	@Shadow public PhysicsBogeyOptions options;

	@Shadow
	public abstract Quaterniondc getJointOrientation();

	@Shadow
	protected abstract void removePivot(ServerSubLevel subLevel);

	@Shadow
	protected abstract void createPivot(ServerSubLevel subLevel);

	@Unique private final Vector3d simurail$rotationCenter = new Vector3d();
	@Unique private volatile boolean simurail$rebuildPivotPending;

	@ModifyArg(
			method = "createPivot",
			at = @At(value = "INVOKE", target = "Lcom/crystaelix/simurail/api/physics/SimurailJoints;pivotJoint(Lorg/joml/Vector3dc;Lorg/joml/Vector3dc;Lorg/joml/Quaterniondc;Lorg/joml/Quaterniondc;)Ldev/ryanhcode/sable/api/physics/constraint/GenericConstraintConfiguration;"),
			index = 0,
			require = 0)
	private Vector3dc simurail$shiftPivotJoint(Vector3dc original) {
		return simurail$shiftedCenter(original);
	}

	@ModifyArg(
			method = "createPivot",
			at = @At(value = "INVOKE", target = "Lcom/crystaelix/simurail/api/physics/SimurailJoints;freeJoint(Lorg/joml/Vector3dc;Lorg/joml/Vector3dc;Lorg/joml/Quaterniondc;Lorg/joml/Quaterniondc;)Ldev/ryanhcode/sable/api/physics/constraint/GenericConstraintConfiguration;"),
			index = 0,
			require = 0)
	private Vector3dc simurail$shiftMotorJoint(Vector3dc original) {
		return simurail$shiftedCenter(original);
	}

	@Inject(method = "setOptions", at = @At("TAIL"), require = 0)
	private void simurail$rebuildAfterRotationCenter(PhysicsBogeyOptions newOptions, CallbackInfo callbackInfo) {
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		Level level = bogey.getLevel();
		if(level != null && !level.isClientSide() && !bogey.isRemoved() && FreeBogeyCompat.isFree(simurail$extra())) {
			simurail$rebuildPivotPending = true;
		}
	}

	@Inject(method = "sable$physicsTick", at = @At("HEAD"), require = 0)
	private void simurail$rebuildPivotForRotationCenter(ServerSubLevel subLevel, RigidBodyHandle handle,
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
		}
		catch(RuntimeException ignored) {
			simurail$rebuildPivotPending = true;
		}
	}

	@Unique
	private Vector3dc simurail$shiftedCenter(Vector3dc original) {
		CompoundTag extra = simurail$extra();
		if(!FreeBogeyCompat.isFree(extra) || !FreeBogeyCompat.hasRotationCenter(extra)) {
			return original;
		}
		FreeBogeyCompat.rotationCenter(extra, simurail$rotationCenter);
		getJointOrientation().transform(simurail$rotationCenter);
		return simurail$rotationCenter.add(original);
	}

	@Unique
	private CompoundTag simurail$extra() {
		return options != null && options.type != null ? options.type.extra() : null;
	}
}

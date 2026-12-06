package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;

import net.minecraft.core.BlockPos;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 旧回生源转向架不能再 attachKinetics，否则会走进 RotationPropagator 环。
 * Leftover regen bogeys must not re-enter Create's kinetic propagator.
 */
@Mixin(KineticBlockEntity.class)
public abstract class KineticBlockEntityStaleBogeyMixin {

	@Inject(method = "attachKinetics", at = @At("HEAD"), cancellable = true, require = 0)
	private void simurail$skipStaleBogeyAttach(CallbackInfo callbackInfo) {
		KineticBlockEntity kinetic = (KineticBlockEntity)(Object)this;
		if(!(kinetic instanceof PhysicsBogeyBlockEntity) || kinetic.getGeneratedSpeed() != 0) {
			return;
		}
		BlockPos pos = kinetic.getBlockPos();
		boolean selfSource = kinetic.source != null && kinetic.source.equals(pos);
		boolean selfNetwork = kinetic.network != null && kinetic.network == pos.asLong();
		if(!selfSource && !selfNetwork) {
			return;
		}
		kinetic.source = null;
		kinetic.network = null;
		kinetic.setSpeed(0);
		kinetic.updateSpeed = false;
		callbackInfo.cancel();
	}
}

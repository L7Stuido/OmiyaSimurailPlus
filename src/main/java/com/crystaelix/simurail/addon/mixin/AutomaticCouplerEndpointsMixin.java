package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.AutomaticCouplerOffset;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCoupler;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 1023 declares these defaults on the interface, including copycat dispatch. */
@Mixin(AutomaticCoupler.class)
public interface AutomaticCouplerEndpointsMixin {

	@Inject(method = {"getCouplerEndPos", "getCouplerJointPos"}, at = @At("RETURN"), require = 1)
	private void simurail$moveEndpoint(Vector3d dest, CallbackInfoReturnable<Vector3d> cir) {
		if(this instanceof AutomaticCouplerOffset offset) {
			cir.getReturnValue().add(offset.simurail$getCouplerOffsetX(),
					offset.simurail$getCouplerOffsetY(), offset.simurail$getCouplerOffsetZ());
		}
	}

	@Inject(method = "getOutline", at = @At("RETURN"), cancellable = true, require = 1)
	private void simurail$moveOutline(Direction direction, CallbackInfoReturnable<AABB> cir) {
		if(this instanceof AutomaticCouplerOffset offset) {
			cir.setReturnValue(cir.getReturnValue().move(offset.simurail$getCouplerOffsetX(),
					offset.simurail$getCouplerOffsetY(), offset.simurail$getCouplerOffsetZ()));
		}
	}
}

package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;

import net.minecraft.resources.ResourceLocation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Omiya 华氏动轮视觉轮角 ×1.2。
 * Scale visual wheel angle 1.2× for Omiya Walschaerts drivers.
 */
@Mixin(PhysicsBogeyBlockEntity.class)
public abstract class PhysicsBogeyWalschaertsWheelAngleMixin {

	@Shadow public abstract com.crystaelix.simurail.content.bogey.PhysicsBogeyOptions getOptions();

	@Redirect(
			method = "getWheelAngle",
			at = @At(value = "INVOKE", target = "Ljava/lang/Math;toDegrees(D)D"),
			require = 0
	)
	private double simurail$adjustWalschaertsWheelAngle(double radians) {
		double degrees = Math.toDegrees(radians);
		try {
			ResourceLocation styleId = getOptions().type.style().id;
			if(styleId != null && "create_bb".equals(styleId.getNamespace())
					&& styleId.getPath().contains("walschaerts")) {
				return degrees * 1.2D;
			}
		}
		catch(RuntimeException ignored) {
			// Keep Simurail's original angle while a bogey is being reconfigured.
		}
		return degrees;
	}
}

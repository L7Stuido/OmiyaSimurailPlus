package com.crystaelix.simurail.addon.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import net.minecraft.util.Mth;

/**
 * 仅把红石制动贡献减半，不影响电脑/导航器。
 * Halve redstone brake only; computer and navigator brakes stay unchanged.
 */
@Mixin(targets = "com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity")
public abstract class PhysicsBogeyBrakeMixin {

	private static final float REDSTONE_BRAKE_MULTIPLIER = 0.5F;

	@Redirect(
		method = "getBrakeStrength",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;square(F)F"),
		require = 0
	)
	private float simurailBrakeWeakener$halveRedstoneBrake(float redstoneStrength) {
		return Mth.square(redstoneStrength) * REDSTONE_BRAKE_MULTIPLIER;
	}
}

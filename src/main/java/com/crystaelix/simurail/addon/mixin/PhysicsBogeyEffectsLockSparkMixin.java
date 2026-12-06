package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyEffects;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 抱死滑行用独立滑差驱动火花，不改写 slipSpeed。
 * Drive lock-slide sparks from wheel/body speed without clobbering slipSpeed.
 */
@Mixin(PhysicsBogeyEffects.class)
public abstract class PhysicsBogeyEffectsLockSparkMixin {

	@Redirect(
			method = "tick",
			at = @At(
					value = "FIELD",
					target = "Lcom/crystaelix/simurail/content/bogey/PhysicsBogeyBlockEntity;slipSpeed:D",
					opcode = Opcodes.GETFIELD
			),
			require = 0
	)
	private double simurail$sparkFromSpinOrLock(PhysicsBogeyBlockEntity bogey) {
		double spin = bogey.slipSpeed;
		if(!(bogey instanceof PhysicsBogeyMovementSpeedAccessor accessor)) {
			return spin;
		}
		double movement = accessor.simurail$getSyncedMovementSpeed();
		double visual = bogey.visualSpeed;
		if(!Double.isFinite(movement) || !Double.isFinite(visual) || Math.abs(movement) < 0.4D
				|| Math.abs(visual) + 0.15D >= Math.abs(movement)) {
			return spin;
		}
		double lockSlide = movement - visual;
		return Math.abs(spin) >= Math.abs(lockSlide) ? spin : lockSlide;
	}
}

package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.AutomaticCouplerOffset;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerVisual;

import org.joml.Vector3f;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 隐藏或移动 Flywheel 车钩实例。
 * Hide or move the Flywheel coupler visual.
 */
@Mixin(AutomaticCouplerVisual.class)
public abstract class AutomaticCouplerVisualOffsetMixin {

	@Shadow @Final private Vector3f couplerOffset;
	@Unique private float simurail$offsetX;
	@Unique private float simurail$offsetY;
	@Unique private float simurail$offsetZ;

	@Inject(method = "beginFrame", at = @At("HEAD"), cancellable = true, require = 0)
	private void simurail$hideFlywheelWhenOffset(CallbackInfo callbackInfo) {
		AutomaticCouplerBlockEntity coupler = simurail$blockEntity();
		if(!(coupler instanceof AutomaticCouplerOffset offset) || (!simurail$hasOffset(offset) && !offset.simurail$customHead())) {
			return;
		}
		simurail$hideInstance("bar");
		simurail$hideInstance("head");
		callbackInfo.cancel();
	}

	@Redirect(
			method = "beginFrame",
			at = @At(value = "INVOKE", target = "Lcom/crystaelix/simurail/content/automatic_coupler/AutomaticCouplerBlockEntity;getDirection()Lorg/joml/Vector3dc;"),
			require = 0
	)
	private Vector3dc simurail$captureOffset(AutomaticCouplerBlockEntity coupler) {
		if(coupler instanceof AutomaticCouplerOffset offset) {
			simurail$offsetX = (float)offset.simurail$getCouplerOffsetX();
			simurail$offsetY = (float)offset.simurail$getCouplerOffsetY();
			simurail$offsetZ = (float)offset.simurail$getCouplerOffsetZ();
		}
		else {
			simurail$offsetX = 0;
			simurail$offsetY = 0;
			simurail$offsetZ = 0;
		}
		return coupler.getDirection();
	}

	@Inject(
			method = "beginFrame",
			at = @At(value = "INVOKE", target = "Lorg/joml/Vector3f;mul(F)Lorg/joml/Vector3f;", shift = At.Shift.AFTER),
			require = 0
	)
	private void simurail$moveInstancedCoupler(CallbackInfo callbackInfo) {
		couplerOffset.add(simurail$offsetX, simurail$offsetY, simurail$offsetZ);
	}

	@Unique
	private static boolean simurail$hasOffset(AutomaticCouplerOffset offset) {
		return offset.simurail$getCouplerOffsetX() != 0 || offset.simurail$getCouplerOffsetY() != 0
				|| offset.simurail$getCouplerOffsetZ() != 0;
	}

	@Unique
	private AutomaticCouplerBlockEntity simurail$blockEntity() {
		try {
			Class<?> owner = AutomaticCouplerVisual.class;
			while(owner != null && owner != Object.class) {
				try {
					var field = owner.getDeclaredField("blockEntity");
					field.setAccessible(true);
					Object value = field.get(this);
					return value instanceof AutomaticCouplerBlockEntity coupler ? coupler : null;
				}
				catch(NoSuchFieldException ignored) {
					owner = owner.getSuperclass();
				}
			}
		}
		catch(ReflectiveOperationException | RuntimeException ignored) {
		}
		return null;
	}

	@Unique
	private void simurail$hideInstance(String fieldName) {
		try {
			var field = AutomaticCouplerVisual.class.getDeclaredField(fieldName);
			field.setAccessible(true);
			Object instance = field.get(this);
			if(instance == null) {
				return;
			}
			instance.getClass().getMethod("setZeroTransform").invoke(instance);
			instance.getClass().getMethod("setChanged").invoke(instance);
		}
		catch(ReflectiveOperationException | RuntimeException ignored) {
		}
	}
}

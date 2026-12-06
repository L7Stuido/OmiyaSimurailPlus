package com.crystaelix.simurail.addon.mixin;

import java.util.function.Function;

import com.crystaelix.simurail.content.bogey.PhysicsBogeyMenuScreen;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour.StepContext;
import com.simibubi.create.foundation.gui.widget.ScrollInput;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 把 Simurail 目标值滚轮改成 Create 的增量步进。
 * Convert Simurail target-value scrolling into Create delta steps.
 */
@Mixin(PhysicsBogeyMenuScreen.class)
public abstract class PhysicsBogeyMenuNumericStepMixin {

	@Redirect(method = "updateDataOptionWidgets", at = @At(value = "INVOKE",
			target = "Lcom/simibubi/create/foundation/gui/widget/ScrollInput;withStepFunction(Ljava/util/function/Function;)Lcom/simibubi/create/foundation/gui/widget/ScrollInput;"),
			require = 0)
	private ScrollInput simurail$adaptNumericStep(ScrollInput input, Function<StepContext, Integer> targetFunction) {
		input.withShiftStep(1);
		return input.withStepFunction(context ->
				Math.abs(targetFunction.apply(context) - context.currentValue));
	}
}

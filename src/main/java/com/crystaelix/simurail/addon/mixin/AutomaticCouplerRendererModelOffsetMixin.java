package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.AutomaticCouplerOffset;
import com.crystaelix.simurail.addon.OffsetRenderState;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * BER 补画偏移后的车钩方块模型。
 * BER draws the coupler baked model at the offset pose.
 */
@Mixin(AutomaticCouplerRenderer.class)
public abstract class AutomaticCouplerRendererModelOffsetMixin {

	@Inject(
			method = "renderSafe(Lcom/crystaelix/simurail/content/automatic_coupler/AutomaticCouplerBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
			at = @At("HEAD"),
			require = 0)
	private void simurail$renderOffsetModel(AutomaticCouplerBlockEntity coupler, float partialTick,
			PoseStack poseStack, MultiBufferSource bufferSource, int light, int overlay, CallbackInfo callbackInfo) {
		if(!(coupler instanceof AutomaticCouplerOffset offset)
				|| (offset.simurail$getCouplerOffsetX() == 0 && offset.simurail$getCouplerOffsetY() == 0
						&& offset.simurail$getCouplerOffsetZ() == 0)) {
			return;
		}

		poseStack.pushPose();
		poseStack.translate(offset.simurail$getCouplerOffsetX(), offset.simurail$getCouplerOffsetY(),
				offset.simurail$getCouplerOffsetZ());
		OffsetRenderState.pushOffsetCopy();
		try {
			Minecraft.getInstance().getBlockRenderer().renderSingleBlock(coupler.getBlockState(), poseStack, bufferSource,
					light, overlay);
		}
		finally {
			OffsetRenderState.popOffsetCopy();
			poseStack.popPose();
		}
	}
}



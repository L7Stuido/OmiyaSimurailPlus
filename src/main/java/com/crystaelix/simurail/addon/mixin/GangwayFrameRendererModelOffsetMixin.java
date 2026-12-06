package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.GangwayFrameOffset;
import com.crystaelix.simurail.addon.OffsetRenderState;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockEntity;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * BER 补画偏移后的风挡方块模型。
 * BER draws the gangway baked model at the offset pose.
 */
@Mixin(GangwayFrameRenderer.class)
public abstract class GangwayFrameRendererModelOffsetMixin {

	@Inject(
			method = "renderSafe(Lcom/crystaelix/simurail/content/gangway_frame/GangwayFrameBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
			at = @At("HEAD"),
			require = 0)
	private void simurail$renderOffsetModel(GangwayFrameBlockEntity frame, float partialTick,
			PoseStack poseStack, MultiBufferSource bufferSource, int light, int overlay, CallbackInfo callbackInfo) {
		if(!(frame instanceof GangwayFrameOffset offset)
				|| (offset.simurail$getGangwayOffsetX() == 0 && offset.simurail$getGangwayOffsetY() == 0
						&& offset.simurail$getGangwayOffsetZ() == 0)) {
			return;
		}

		poseStack.pushPose();
		poseStack.translate(offset.simurail$getGangwayOffsetX(), offset.simurail$getGangwayOffsetY(),
				offset.simurail$getGangwayOffsetZ());
		OffsetRenderState.pushOffsetCopy();
		try {
			Minecraft.getInstance().getBlockRenderer().renderSingleBlock(frame.getBlockState(), poseStack, bufferSource,
					light, overlay);
		}
		finally {
			OffsetRenderState.popOffsetCopy();
			poseStack.popPose();
		}
	}
}

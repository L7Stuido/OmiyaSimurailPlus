package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.GangwayFrameOffset;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockEntity;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameRenderer;
import com.crystaelix.simurail.api.math.Quad3d;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.ryanhcode.sable.companion.math.Pose3d;

import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 风挡布与休息姿态随偏移移动。
 * Move gangway cloth and rest pose with the offset.
 */
@Mixin(GangwayFrameRenderer.class)
public abstract class GangwayFrameRendererOffsetMixin {

	@Shadow @Final private Pose3d restPose;
	@Shadow @Final private Quad3d selfQuad;

	@Inject(
			method = "renderSafe",
			at = @At(value = "INVOKE", target = "Lcom/crystaelix/simurail/content/gangway_frame/GangwayFrameBlockShape;quad(ILnet/minecraft/core/Direction;Lcom/crystaelix/simurail/api/math/Quad3d;)Lcom/crystaelix/simurail/api/math/Quad3d;", ordinal = 0, shift = At.Shift.AFTER),
			require = 1)
	private void simurail$moveRenderedStart(GangwayFrameBlockEntity frame, float partialTick, PoseStack poseStack,
			MultiBufferSource bufferSource, int light, int overlay, CallbackInfo callbackInfo) {
		if(frame instanceof GangwayFrameOffset offset) {
			selfQuad.add(offset.simurail$getGangwayOffsetX(), offset.simurail$getGangwayOffsetY(),
					offset.simurail$getGangwayOffsetZ());
		}
	}

	@Inject(
			method = "renderSafe",
			at = @At(value = "INVOKE", target = "Lcom/crystaelix/simurail/content/gangway_frame/GangwayFrameBlockShape;anchor(Lnet/minecraft/core/Direction;Lorg/joml/Vector3d;)Lorg/joml/Vector3d;", ordinal = 0, shift = At.Shift.AFTER),
			require = 1)
	private void simurail$moveRenderedRest(GangwayFrameBlockEntity frame, float partialTick, PoseStack poseStack,
			MultiBufferSource bufferSource, int light, int overlay, CallbackInfo callbackInfo) {
		if(frame instanceof GangwayFrameOffset offset) {
			restPose.position().add(offset.simurail$getGangwayOffsetX(), offset.simurail$getGangwayOffsetY(),
					offset.simurail$getGangwayOffsetZ());
		}
	}
}

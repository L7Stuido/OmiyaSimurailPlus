package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.AutomaticCouplerOffset;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerRenderer;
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
 * 车钩上的风挡布随偏移移动。
 * Move gangway cloth drawn on an offset coupler.
 */
@Mixin(AutomaticCouplerRenderer.class)
public abstract class AutomaticCouplerRendererGangwayOffsetMixin {

	@Shadow @Final private Pose3d restPose;
	@Shadow @Final private Quad3d selfQuad;

	@Inject(
			method = "renderSafe",
			at = @At(value = "INVOKE", target =
					"Lcom/crystaelix/simurail/content/gangway_frame/GangwayFrameBlockShape;quad(ILnet/minecraft/core/Direction;Lcom/crystaelix/simurail/api/math/Quad3d;)Lcom/crystaelix/simurail/api/math/Quad3d;",
					ordinal = 0, shift = At.Shift.AFTER),
			require = 1)
	private void simurail$moveRenderedStart(AutomaticCouplerBlockEntity coupler, float partialTick,
			PoseStack poseStack, MultiBufferSource bufferSource, int light, int overlay, CallbackInfo callbackInfo) {
		if(coupler instanceof AutomaticCouplerOffset offset) {
			selfQuad.add(offset.simurail$getCouplerOffsetX(), offset.simurail$getCouplerOffsetY(),
					offset.simurail$getCouplerOffsetZ());
		}
	}

	@Inject(
			method = "renderSafe",
			at = @At(value = "INVOKE", target =
					"Lcom/crystaelix/simurail/content/gangway_frame/GangwayFrameBlockShape;anchor(Lnet/minecraft/core/Direction;Lorg/joml/Vector3d;)Lorg/joml/Vector3d;",
					ordinal = 0, shift = At.Shift.AFTER),
			require = 1)
	private void simurail$moveRenderedRest(AutomaticCouplerBlockEntity coupler, float partialTick,
			PoseStack poseStack, MultiBufferSource bufferSource, int light, int overlay, CallbackInfo callbackInfo) {
		if(coupler instanceof AutomaticCouplerOffset offset) {
			restPose.position().add(offset.simurail$getCouplerOffsetX(), offset.simurail$getCouplerOffsetY(),
					offset.simurail$getCouplerOffsetZ());
		}
	}
}

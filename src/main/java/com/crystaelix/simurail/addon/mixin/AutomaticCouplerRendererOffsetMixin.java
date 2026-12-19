package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.AutomaticCouplerOffset;
import com.crystaelix.simurail.addon.OffsetRenderState;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerRenderer;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;

import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.LevelAccessor;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createmod.catnip.render.SuperByteBuffer;
import org.joml.Quaternionf;

/**
 * 强制 BER 并平移车钩网格。
 * Force BER and translate the coupler mesh.
 */
@Mixin(AutomaticCouplerRenderer.class)
public abstract class AutomaticCouplerRendererOffsetMixin {

	@Shadow @Final private Vector3f couplerOffset;
	@Shadow @Final private Quaternionf couplerRot;

	// Flywheel can publish the partial before its bake. Check the exact bar or head
	// consumed by CachedBuffers.partial and retry naturally on the next render.
	@ModifyExpressionValue(
			method = "renderSafe(Lcom/crystaelix/simurail/content/automatic_coupler/AutomaticCouplerBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
			at = {
					@At(value = "FIELD", target = "Lcom/crystaelix/simurail/content/SimurailPartialModels;COUPLER_BAR:Ldev/engine_room/flywheel/lib/model/baked/PartialModel;"),
					@At(value = "INVOKE", target = "Ldev/engine_room/flywheel/lib/model/baked/PartialModel;of(Lnet/minecraft/resources/ResourceLocation;)Ldev/engine_room/flywheel/lib/model/baked/PartialModel;")
			}, require = 2)
	private PartialModel simurail$checkBakedCoupler(PartialModel model, @Cancellable CallbackInfo ci) {
		if (model == null || model.get() == null) {
			simurail$forceBer.remove();
			ci.cancel();
		}
		return model;
	}

	@Redirect(method = "renderSafe(Lcom/crystaelix/simurail/content/automatic_coupler/AutomaticCouplerBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
			at = @At(value = "INVOKE", target = "Lnet/createmod/catnip/render/SuperByteBuffer;renderInto(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;)V", ordinal = 1), require = 1)
	private void simurail$drawHeads(SuperByteBuffer head, PoseStack pose,
			VertexConsumer vertices, AutomaticCouplerBlockEntity be, float tick,
			PoseStack renderPose, MultiBufferSource buffers, int light, int overlay) {
		var settings = (AutomaticCouplerOffset)be;
		if(!settings.simurail$customHead()) {
			head.renderInto(pose, vertices);
			return;
		}
		// The native renderer already transformed the cached buffer for the active head.
		// Both heads below use the shared pivot instead, including that same cached buffer.
		head.reset();
		var skin = settings.simurail$equipment();
		pose.pushPose();
		try {
			pose.translate(.5, .5, .5);
			pose.translate(couplerOffset.x, couplerOffset.y, couplerOffset.z);
			if (!skin.model().isEmpty()) pose.translate(skin.x(),skin.y(),skin.z());
			pose.mulPose(couplerRot);
			pose.translate(be.getCouplerLength(), 0, 0);
			com.crystaelix.simurail.addon.client.CouplerHeadModels.render(be,tick,pose,buffers,vertices,light,overlay);
		} finally { pose.popPose(); }
	}

	@Unique private static final ThreadLocal<Boolean> simurail$forceBer = ThreadLocal.withInitial(() -> Boolean.FALSE);

	@Inject(method = "renderSafe", at = @At("HEAD"), require = 0)
	private void simurail$beginOffsetBer(AutomaticCouplerBlockEntity coupler, float partialTick, PoseStack poseStack,
			MultiBufferSource bufferSource, int light, int overlay, CallbackInfo callbackInfo) {
		simurail$forceBer.set(coupler instanceof AutomaticCouplerOffset offset
				&& (OffsetRenderState.hasCouplerOffset(offset) || offset.simurail$customHead()));
	}

	@Redirect(method = "renderSafe", at = @At(value = "INVOKE", target =
			"Ldev/engine_room/flywheel/api/visualization/VisualizationManager;supportsVisualization(Lnet/minecraft/world/level/LevelAccessor;)Z"),
			require = 0)
	private boolean simurail$forceBerWhenOffset(LevelAccessor level) {
		if(Boolean.TRUE.equals(simurail$forceBer.get())) {
			return false;
		}
		try {
			Class<?> type = Class.forName("dev.engine_room.flywheel.api.visualization.VisualizationManager");
			Object result = type.getMethod("supportsVisualization", LevelAccessor.class).invoke(null, level);
			return result instanceof Boolean enabled && enabled;
		}
		catch(ReflectiveOperationException | LinkageError | RuntimeException ignored) {
			return false;
		}
	}

	@Inject(
			method = "renderSafe",
			at = @At(value = "INVOKE", target = "Lorg/joml/Vector3f;mul(F)Lorg/joml/Vector3f;", shift = At.Shift.AFTER),
			require = 0
	)
	private void simurail$moveRenderedCoupler(AutomaticCouplerBlockEntity coupler, float partialTick,
			PoseStack poseStack, MultiBufferSource bufferSource, int light, int overlay, CallbackInfo callbackInfo) {
		if(coupler instanceof AutomaticCouplerOffset offset) {
			couplerOffset.add((float)offset.simurail$getCouplerOffsetX(), (float)offset.simurail$getCouplerOffsetY(),
					(float)offset.simurail$getCouplerOffsetZ());
		}
	}

	@Inject(method = "renderSafe", at = @At("RETURN"), require = 0)
	private void simurail$endOffsetBer(CallbackInfo callbackInfo) {
		simurail$forceBer.remove();
	}
}

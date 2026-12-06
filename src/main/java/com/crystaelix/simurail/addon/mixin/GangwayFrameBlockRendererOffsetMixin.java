package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.OffsetRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 网格编译时跳过已偏移风挡/车钩原模型。
 * Skip unshifted gangway/coupler quads during chunk compile.
 */
@Mixin(BlockRenderDispatcher.class)
public abstract class GangwayFrameBlockRendererOffsetMixin {

	@Inject(method = "renderBatched(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void simurail$hideOffsetBase(BlockState state, BlockPos pos, BlockAndTintGetter level,
			PoseStack poseStack, VertexConsumer consumer, boolean cull, RandomSource random, CallbackInfo callbackInfo) {
		if(OffsetRenderState.hidesOriginalMesh(state, pos, level)) {
			callbackInfo.cancel();
		}
	}

	@Inject(method = "renderBatched(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;Lnet/neoforged/neoforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void simurail$hideOffsetBaseNeo(BlockState state, BlockPos pos, BlockAndTintGetter level,
			PoseStack poseStack, VertexConsumer consumer, boolean cull, RandomSource random, ModelData modelData,
			RenderType renderType, CallbackInfo callbackInfo) {
		if(OffsetRenderState.hidesOriginalMesh(state, pos, level)) {
			callbackInfo.cancel();
		}
	}
}

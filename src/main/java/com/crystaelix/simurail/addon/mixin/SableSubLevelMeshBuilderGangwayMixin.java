package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.OffsetRenderState;

import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Collections;
import java.util.List;

/**
 * Sable Fancy 网格中隐藏已偏移风挡/车钩以及隐藏底座的转向架。
 * Hide offset gangway/coupler quads and hidden bogey bases in the Sable Fancy mesh.
 */
@Mixin(targets = "dev.ryanhcode.sable.sublevel.render.fancy.SubLevelMeshBuilder")
public abstract class SableSubLevelMeshBuilderGangwayMixin {

	@Unique
	private static final ThreadLocal<RenderChunkRegion> simurail$region = new ThreadLocal<>();
	@Unique
	private static final ThreadLocal<BlockPos> simurail$pos = new ThreadLocal<>();

	@Redirect(
			method = "compile",
			at = @At(value = "INVOKE", target =
					"Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),
			require = 0)
	private BlockState simurail$captureGangwayOffset(RenderChunkRegion region, BlockPos pos) {
		simurail$region.set(region);
		simurail$pos.set(pos.immutable());
		return region.getBlockState(pos);
	}

	@Redirect(
			method = "compile",
			at = @At(value = "INVOKE", target =
					"Lnet/minecraft/world/level/block/state/BlockState;getRenderShape()Lnet/minecraft/world/level/block/RenderShape;"),
			require = 0)
	private RenderShape simurail$hideOffsetGangwayModel(BlockState state) {
		return simurail$shouldSkip(state) ? RenderShape.INVISIBLE : state.getRenderShape();
	}

	@Redirect(
			method = "compile",
			at = @At(value = "INVOKE", target =
					"Lnet/minecraft/client/resources/model/BakedModel;getQuads(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;Lnet/minecraft/util/RandomSource;)Ljava/util/List;"),
			require = 0)
	private List<BakedQuad> simurail$hideOffsetGangwayQuads(BakedModel model, BlockState state,
			Direction direction, RandomSource random) {
		if(simurail$shouldSkip(state)) {
			return Collections.emptyList();
		}
		return model.getQuads(state, direction, random);
	}

	@Unique
	private static boolean simurail$shouldSkip(BlockState state) {
		return OffsetRenderState.hidesOriginalMesh(state, simurail$pos.get(), simurail$region.get());
	}
}

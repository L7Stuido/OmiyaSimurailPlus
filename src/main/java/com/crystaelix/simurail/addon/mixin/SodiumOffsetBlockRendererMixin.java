package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.OffsetRenderState;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sodium 网格同样跳过已偏移底座。
 * Skip offset casings in Sodium chunk meshing too.
 */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer", remap = false)
public abstract class SodiumOffsetBlockRendererMixin {

	@Inject(method = "renderModel", at = @At("HEAD"), cancellable = true, require = 0)
	private void simurail$hideOffsetBase(BakedModel model, BlockState state, BlockPos pos, BlockPos origin,
			CallbackInfo callbackInfo) {
		if(OffsetRenderState.hidesOriginalMesh(state, pos, null)) {
			callbackInfo.cancel();
		}
	}
}

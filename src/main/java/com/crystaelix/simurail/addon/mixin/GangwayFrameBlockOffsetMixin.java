package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.GangwayFrameOffset;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlock;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 风挡碰撞/轮廓跟随偏移。
 * Gangway collision and outline follow the offset.
 */
@Mixin(GangwayFrameBlock.class)
public abstract class GangwayFrameBlockOffsetMixin {

	@Inject(method = "getShape", at = @At("RETURN"), cancellable = true, require = 0)
	private void simurail$moveFrameShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context,
			CallbackInfoReturnable<VoxelShape> callbackInfo) {
		if(level != null && pos != null && level.getBlockEntity(pos) instanceof GangwayFrameBlockEntity frame
				&& frame instanceof GangwayFrameOffset offset) {
			callbackInfo.setReturnValue(callbackInfo.getReturnValue().move(
					offset.simurail$getGangwayOffsetX(), offset.simurail$getGangwayOffsetY(), offset.simurail$getGangwayOffsetZ()));
		}
	}
}

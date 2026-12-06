package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.AutomaticCouplerOffset;
import com.crystaelix.simurail.addon.GangwayFrameOffset;
import com.crystaelix.simurail.addon.OffsetRenderState;
import com.crystaelix.simurail.addon.SeatOffset;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlock;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlock;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlock;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockEntity;
import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sable 原版单格路径跳过已偏移方块。
 * Skip offset blocks on Sable vanilla single-cell rendering.
 */
@Mixin(targets = "dev.ryanhcode.sable.sublevel.render.vanilla.VanillaSingleSubLevelRenderData")
public abstract class SableVanillaSingleSubLevelRenderDataOffsetMixin {

	@Shadow private ClientSubLevel subLevel;
	@Shadow private BlockState singleBlockState;
	@Shadow private BlockPos singleBlockPos;
	@Shadow private BlockEntity singleBlockEntity;

	@Inject(method = "renderSingleBlock", at = @At("HEAD"), cancellable = true, require = 0)
	private void simurail$hideOffsetModel(RenderType layer, VertexConsumer consumer, Matrix4f modelView,
			double camX, double camY, double camZ, CallbackInfo callbackInfo) {
		if(singleBlockState == null || singleBlockPos == null || subLevel == null) {
			return;
		}

		BlockEntity blockEntity = singleBlockEntity;
		if(blockEntity == null) {
			// During Sable plot teardown the client level can be detached before
			// render data is removed.  Treat that frame as not renderable instead
			// of dereferencing a transiently null level.
			var clientLevel = subLevel.getLevel();
			if(clientLevel == null) {
				return;
			}
			blockEntity = clientLevel.getBlockEntity(singleBlockPos);
		}
		if(blockEntity instanceof GangwayFrameBlockEntity frame
				&& frame instanceof GangwayFrameOffset offset
				&& (offset.simurail$getGangwayOffsetX() != 0 || offset.simurail$getGangwayOffsetY() != 0
						|| offset.simurail$getGangwayOffsetZ() != 0)) {
			callbackInfo.cancel();
			return;
		}
		if(blockEntity instanceof AutomaticCouplerBlockEntity coupler
				&& coupler instanceof AutomaticCouplerOffset offset
				&& (offset.simurail$getCouplerOffsetX() != 0 || offset.simurail$getCouplerOffsetY() != 0
						|| offset.simurail$getCouplerOffsetZ() != 0)) {
			callbackInfo.cancel();
			return;
		}
		if(blockEntity instanceof PhysicsBogeyBlockEntity bogey
				&& OffsetRenderState.hidesBogeyBase(bogey)) {
			callbackInfo.cancel();
			return;
		}
		if(blockEntity instanceof SeatOffset seat && seat.simurail$hasSeatOffset()) {
			callbackInfo.cancel();
			return;
		}
		// Sable can compile this single-block path while the block entity is
		// temporarily absent during a plot restore. Keep the original baked base
		// out of that frame by using the client-side snapshot populated by the
		// offset mixins and NBT load path.
		if((singleBlockState.getBlock() instanceof GangwayFrameBlock
				|| singleBlockState.getBlock() instanceof AutomaticCouplerBlock
				|| singleBlockState.getBlock() instanceof PhysicsBogeyBlock
				|| singleBlockState.getBlock() instanceof SeatBlock)
				&& OffsetRenderState.hasOffset(singleBlockPos)) {
			callbackInfo.cancel();
		}
	}
}

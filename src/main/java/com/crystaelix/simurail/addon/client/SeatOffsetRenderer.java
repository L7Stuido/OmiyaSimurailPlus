package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.OffsetRenderState;
import com.crystaelix.simurail.addon.SeatOffsetBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * 在偏移处重画坐垫模型。
 * Redraw the seat model at the configured offset.
 */
public final class SeatOffsetRenderer implements BlockEntityRenderer<SeatOffsetBlockEntity> {

	public SeatOffsetRenderer(BlockEntityRendererProvider.Context context) {}

	@Override
	public void render(SeatOffsetBlockEntity seat, float partialTick, PoseStack pose,
			MultiBufferSource buffers, int light, int overlay) {
		var screen = Minecraft.getInstance().screen;
		var draft = screen instanceof SeatOffsetScreen editor && editor.seat == seat ? editor.draft() : null;
		if(draft == null && !seat.simurail$hasSeatOffset()) {
			return;
		}
		BlockState state = seat.getBlockState();
		pose.pushPose();
		if (draft != null) pose.translate(draft.x, draft.y, draft.z);
		else pose.translate(seat.simurail$getSeatOffsetX(), seat.simurail$getSeatOffsetY(), seat.simurail$getSeatOffsetZ());
		OffsetRenderState.pushOffsetCopy();
		try {
			Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers, light, overlay,
					ModelData.EMPTY, null);
		}
		finally {
			OffsetRenderState.popOffsetCopy();
			pose.popPose();
		}
	}

	@Override
	public boolean shouldRenderOffScreen(SeatOffsetBlockEntity seat) {
		return seat.simurail$hasSeatOffset() || Minecraft.getInstance().screen instanceof SeatOffsetScreen editor && editor.seat == seat;
	}

	@Override
	public int getViewDistance() {
		return 128;
	}
}

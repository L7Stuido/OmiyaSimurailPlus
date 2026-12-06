package com.crystaelix.simurail.addon;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 标记普通世界与 Sable 子世界网格变脏，隐藏原位置底座。
 * Dirty vanilla/Sable meshes so the unshifted casing is hidden.
 */
public final class OffsetRenderUtil {

	private OffsetRenderUtil() {}

	public static void markClientRenderDirty(BlockEntity blockEntity, boolean hasOffset) {
		if(blockEntity == null) {
			return;
		}
		BlockPos pos = blockEntity.getBlockPos();
		OffsetRenderState.update(pos, hasOffset);
		Level level = blockEntity.getLevel();
		if(level == null || !level.isClientSide()) {
			return;
		}
		BlockState state = blockEntity.getBlockState();
		if(!blockEntity.isRemoved()) {
			// UPDATE_CLIENTS | UPDATE_IMMEDIATE so the original cube is dropped
			// from the current frame instead of waiting for a later rebuild.
			level.sendBlockUpdated(pos, state, state, 2 | 8);
		}
		if(Sable.HELPER.getContaining(blockEntity) instanceof ClientSubLevel subLevel
				&& subLevel.getRenderData() != null) {
			// Fancy/vanilla Sable render data indexes sections, not blocks.
			subLevel.getRenderData().setDirty(
					SectionPos.blockToSectionCoord(pos.getX()),
					SectionPos.blockToSectionCoord(pos.getY()),
					SectionPos.blockToSectionCoord(pos.getZ()),
					true);
		}
	}
}

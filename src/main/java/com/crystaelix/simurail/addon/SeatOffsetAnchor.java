package com.crystaelix.simurail.addon;

import net.minecraft.core.BlockPos;

/**
 * SeatEntity 记住所属坐垫格，偏移后仍能校验方块。
 * SeatEntity remembers its owning seat block after being moved.
 */
public interface SeatOffsetAnchor {

	BlockPos simurail$getSeatBlockPos();

	void simurail$setSeatBlockPos(BlockPos pos);
}

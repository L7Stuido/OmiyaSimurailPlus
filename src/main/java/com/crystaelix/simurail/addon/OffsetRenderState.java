package com.crystaelix.simurail.addon;

import java.util.concurrent.ConcurrentHashMap;

import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlock;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlock;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlock;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockEntity;
import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 客户端记录某格是否已偏移，供网格隐藏在拿不到 BE 时回退。
 * Client flag that a block is offset, used when mesh hiding cannot see the BE.
 */
public final class OffsetRenderState {

	private static final ConcurrentHashMap<Long, Boolean> OFFSET_BLOCKS = new ConcurrentHashMap<>();
	private static final ThreadLocal<Integer> OFFSET_COPY_DEPTH = ThreadLocal.withInitial(() -> 0);
	private static volatile BlockPos previewSeat;

	public static void setPreviewSeat(BlockPos pos) { previewSeat = pos; }

	private OffsetRenderState() {}

	public static void pushOffsetCopy() {
		OFFSET_COPY_DEPTH.set(OFFSET_COPY_DEPTH.get() + 1);
	}

	public static void popOffsetCopy() {
		int depth = OFFSET_COPY_DEPTH.get() - 1;
		if(depth <= 0) {
			OFFSET_COPY_DEPTH.remove();
		}
		else {
			OFFSET_COPY_DEPTH.set(depth);
		}
	}

	public static boolean isDrawingOffsetCopy() {
		return OFFSET_COPY_DEPTH.get() > 0;
	}

	public static void update(BlockPos pos, boolean hasOffset) {
		if(pos == null) {
			return;
		}
		long key = pos.asLong();
		if(hasOffset) {
			OFFSET_BLOCKS.put(key, Boolean.TRUE);
		}
		else {
			OFFSET_BLOCKS.remove(key);
		}
	}

	public static boolean hasOffset(BlockPos pos) {
		return pos != null && (pos.equals(previewSeat) || OFFSET_BLOCKS.containsKey(pos.asLong()));
	}

	public static boolean hidesOriginalMesh(BlockState state, BlockPos pos, BlockAndTintGetter level) {
		if(state == null || pos == null) {
			return false;
		}
		if(isDrawingOffsetCopy()) {
			return false;
		}
		if(!(state.getBlock() instanceof GangwayFrameBlock)
				&& !(state.getBlock() instanceof AutomaticCouplerBlock)
				&& !(state.getBlock() instanceof PhysicsBogeyBlock)
				&& !(state.getBlock() instanceof SeatBlock)) {
			return false;
		}
		if(hasOffset(pos)) {
			return true;
		}
		if(hidesFromLevel(state, pos, level)) {
			return true;
		}
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft != null && hidesFromLevel(state, pos, minecraft.level);
	}

	public static boolean hidesOriginalMesh(BlockEntity blockEntity) {
		if(blockEntity instanceof GangwayFrameOffset offset) {
			return hasGangwayOffset(offset);
		}
		if(blockEntity instanceof AutomaticCouplerOffset offset) {
			return hasCouplerOffset(offset);
		}
		if(blockEntity instanceof PhysicsBogeyBlockEntity bogey) {
			return hidesBogeyBase(bogey);
		}
		if(blockEntity instanceof SeatOffset offset) {
			return offset.simurail$hasSeatOffset() || blockEntity.getBlockPos().equals(previewSeat);
		}
		return false;
	}

	public static boolean hasGangwayOffset(GangwayFrameOffset offset) {
		return offset != null && (offset.simurail$getGangwayOffsetX() != 0
				|| offset.simurail$getGangwayOffsetY() != 0
				|| offset.simurail$getGangwayOffsetZ() != 0);
	}

	public static boolean hasCouplerOffset(AutomaticCouplerOffset offset) {
		return offset != null && (offset.simurail$getCouplerOffsetX() != 0
				|| offset.simurail$getCouplerOffsetY() != 0
				|| offset.simurail$getCouplerOffsetZ() != 0);
	}

	private static boolean hidesFromLevel(BlockState state, BlockPos pos, BlockAndTintGetter level) {
		if(level == null) {
			return false;
		}
		if(state.getBlock() instanceof GangwayFrameBlock
				&& level.getBlockEntity(pos) instanceof GangwayFrameBlockEntity frame
				&& frame instanceof GangwayFrameOffset offset) {
			return hasGangwayOffset(offset);
		}
		if(state.getBlock() instanceof AutomaticCouplerBlock
				&& level.getBlockEntity(pos) instanceof AutomaticCouplerBlockEntity coupler
				&& coupler instanceof AutomaticCouplerOffset offset) {
			return hasCouplerOffset(offset);
		}
		if(state.getBlock() instanceof PhysicsBogeyBlock
				&& level.getBlockEntity(pos) instanceof PhysicsBogeyBlockEntity bogey) {
			return hidesBogeyBase(bogey);
		}
		if(state.getBlock() instanceof SeatBlock
				&& level.getBlockEntity(pos) instanceof SeatOffset offset) {
			return offset.simurail$hasSeatOffset();
		}
		return false;
	}

	public static boolean hidesBogeyBase(PhysicsBogeyBlockEntity bogey) {
		if(bogey == null) {
			return false;
		}
		if(FreeBogeyCompat.hideBase(bogey.getBogeyData())) {
			return true;
		}
		return bogey.getOptions() != null && bogey.getOptions().type != null
				&& FreeBogeyCompat.hideBase(bogey.getOptions().type.extra());
	}
}

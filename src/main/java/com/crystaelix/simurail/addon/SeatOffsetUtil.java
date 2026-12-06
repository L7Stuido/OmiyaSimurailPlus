package com.crystaelix.simurail.addon;

import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;
import com.simibubi.create.content.contraptions.actors.seat.SeatEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 把 SeatEntity 挪到坐垫偏移后的落点。
 * Move Create seat entities to the offset sitting origin.
 */
public final class SeatOffsetUtil {

	private SeatOffsetUtil() {}

	public static AABB occupancyBox(BlockPos pos) {
		return new AABB(pos).inflate(SeatOffset.MAX_OFFSET);
	}

	public static Vec3 sittingOrigin(Level level, BlockPos pos) {
		SeatOffsetBlockEntity seat = SeatOffsetBlockEntity.of(level, pos);
		if(seat != null) {
			return seat.sittingOrigin();
		}
		return new Vec3(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
	}

	public static boolean belongsTo(SeatEntity seat, BlockPos pos) {
		if (seat instanceof SeatOffsetAnchor anchor && anchor.simurail$getSeatBlockPos() != null) {
			return pos.equals(anchor.simurail$getSeatBlockPos());
		}
		return pos.equals(seat.blockPosition());
	}

	public static void moveSeatEntities(Level level, BlockPos pos, SeatOffset offset) {
		if(level == null || pos == null) {
			return;
		}
		Vec3 origin = sittingOrigin(level, pos);
		for(SeatEntity entity : level.getEntitiesOfClass(SeatEntity.class, occupancyBox(pos))) {
			if(!belongsTo(entity, pos)) {
				continue;
			}
			if(entity instanceof SeatOffsetAnchor anchor) {
				anchor.simurail$setSeatBlockPos(pos);
			}
			entity.setPos(origin.x, origin.y, origin.z);
		}
	}

	public static boolean isSeatBlock(Level level, BlockPos pos) {
		return level != null && pos != null && level.getBlockState(pos).getBlock() instanceof SeatBlock;
	}
}

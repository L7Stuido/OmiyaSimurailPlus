package com.crystaelix.simurail.addon;

/**
 * 坐垫持久 XYZ 偏移，范围正负 2 格。
 * Persistent seat XYZ offset, clamped to +/- 2 blocks.
 */
public interface SeatOffset {

	double MAX_OFFSET = 2.0D;
	// Rapier bakes rigid-body terrain per block state and cannot read block entity NBT.
	net.minecraft.world.level.block.state.properties.BooleanProperty MOVED =
			net.minecraft.world.level.block.state.properties.BooleanProperty.create("omiya_seat_moved");

	double simurail$getSeatOffsetX();

	double simurail$getSeatOffsetY();

	double simurail$getSeatOffsetZ();

	void simurail$setSeatOffset(double x, double y, double z);

	default boolean simurail$hasSeatOffset() {
		return simurail$getSeatOffsetX() != 0 || simurail$getSeatOffsetY() != 0 || simurail$getSeatOffsetZ() != 0;
	}

	static double clamp(double value) {
		if(!Double.isFinite(value)) {
			return 0;
		}
		return Math.max(-MAX_OFFSET, Math.min(MAX_OFFSET, value));
	}
}

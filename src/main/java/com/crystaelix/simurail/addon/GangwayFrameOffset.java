package com.crystaelix.simurail.addon;

/**
 * 风挡方块实体的持久 XYZ 偏移接口。
 * Persistent XYZ offset on a gangway frame block entity.
 */
public interface GangwayFrameOffset {

	double MAX_OFFSET = 4.0D;

	double simurail$getGangwayOffsetX();

	double simurail$getGangwayOffsetY();

	double simurail$getGangwayOffsetZ();

	void simurail$setGangwayOffset(double x, double y, double z);

	static double clamp(double value) {
		if(!Double.isFinite(value)) {
			return 0;
		}
		return Math.max(-MAX_OFFSET, Math.min(MAX_OFFSET, value));
	}
}

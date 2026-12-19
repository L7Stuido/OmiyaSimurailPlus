package com.crystaelix.simurail.addon;

/**
 * 车钩方块实体的持久 XYZ 偏移接口。
 * Persistent XYZ offset on an automatic coupler block entity.
 */
public interface AutomaticCouplerOffset extends KnuckleLatch {

	CouplerBuffer simurail$buffer();
	void simurail$buffer(CouplerBuffer buffer);
	CouplerEquipment simurail$equipment();
	void simurail$equipment(CouplerEquipment equipment);
	boolean simurail$inhibited();
	void simurail$inhibited(boolean inhibited);
	float simurail$contactPose(float partialTick);
	default boolean simurail$customHead() {
		return simurail$dual() || this instanceof com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity be
				&& be.getCouplerType() == com.crystaelix.simurail.content.SimurailCouplers.KNUCKLE
				|| !simurail$equipment().model().isEmpty() || simurail$equipment().electric();
	}
	boolean simurail$dual();
	void simurail$dual(boolean dual);
	int simurail$lengthMode();
	int simurail$color();
	float simurail$headAngle(float partialTick);

	double MAX_OFFSET = 4.0D;

	double simurail$getCouplerOffsetX();

	double simurail$getCouplerOffsetY();

	double simurail$getCouplerOffsetZ();

	void simurail$setCouplerOffset(double x, double y, double z);

	static double clamp(double value) {
		if(!Double.isFinite(value)) {
			return 0;
		}
		return Math.max(-MAX_OFFSET, Math.min(MAX_OFFSET, value));
	}
}

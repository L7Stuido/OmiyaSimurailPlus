package com.crystaelix.simurail.addon;

/**
 * 每台转向架竖向弹簧刚度百分比。
 * Per-bogey vertical spring stiffness percent.
 */
public interface PhysicsBogeyVerticalSuspension {

	int MIN_STRENGTH = 25;
	int MAX_STRENGTH = 150;
	int DEFAULT_STRENGTH = 55;

	int simurail$getVerticalSuspensionStrength();

	void simurail$setVerticalSuspensionStrength(int strength);

	static int clampStrength(int strength) {
		return Math.clamp(strength, MIN_STRENGTH, MAX_STRENGTH);
	}
}

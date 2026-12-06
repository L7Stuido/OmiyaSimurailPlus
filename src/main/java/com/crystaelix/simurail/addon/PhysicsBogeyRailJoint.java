package com.crystaelix.simurail.addon;

/**
 * 每台转向架的钢轨接缝类型与左右摇晃强度。
 * Per-bogey rail-joint audio mode and roll sway strength.
 */
public interface PhysicsBogeyRailJoint {

	int MODE_OFF = 0;
	int MODE_SEAMED = 1;
	int MODE_SEAMLESS = 2;
	int DEFAULT_MODE = MODE_SEAMED;
	int MIN_BUMP = 0;
	int MAX_BUMP = 0;
	int DEFAULT_BUMP = 0;
	int MIN_SWAY = 0;
	int MAX_SWAY = 500;
	int DEFAULT_SWAY = 40;

	int simurail$getRailJointMode();

	void simurail$setRailJointMode(int mode);

	/** Legacy API retained for compatibility; vertical bumps are disabled. */
	default int simurail$getJointBumpStrength() { return 0; }

	default void simurail$setJointBumpStrength(int strength) {}

	int simurail$getJointSwayStrength();

	void simurail$setJointSwayStrength(int strength);

	void simurail$onAxleTrackChanged(boolean logicalFront, Object previousEdge, Object currentEdge,
			double speed);

	static int clampMode(int mode) {
		return Math.clamp(mode, MODE_OFF, MODE_SEAMLESS);
	}

	static int clampBump(int strength) {
		return 0;
	}

	static int clampSway(int strength) {
		return Math.clamp(strength, MIN_SWAY, MAX_SWAY);
	}
}

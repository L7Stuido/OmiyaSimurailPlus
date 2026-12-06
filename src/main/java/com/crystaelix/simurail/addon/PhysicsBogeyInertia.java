package com.crystaelix.simurail.addon;

/**
 * 每台转向架的惯性百分比（相对服务器质量倍率）。
 * Per-bogey inertia percent, multiplied by the server mass setting.
 */
public interface PhysicsBogeyInertia {

	int MIN_SIZE = 25;
	int MAX_SIZE = 400;
	int DEFAULT_SIZE = 100;

	int simurail$getInertiaSize();

	void simurail$setInertiaSize(int size);

	static int clampSize(int size) {
		return Math.clamp(size, MIN_SIZE, MAX_SIZE);
	}
}

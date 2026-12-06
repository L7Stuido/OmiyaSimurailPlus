package com.crystaelix.simurail.addon;

/**
 * 护目镜用的服务端轮轨计算快照。
 * Server snapshot of the last wheel-rail calculation for Engineer's Goggles.
 */
public interface PhysicsBogeyTelemetry {

	/** Records the kinematic speed used to keep server physics and goggles in sync. */
	void simurail$recordKinematicTelemetry(double authoritativeSpeed, double axleSampledSpeed,
			double bodyPointSpeed, double trackPointSpeed);

	void simurail$recordAdhesionTelemetry(double requestedTractionImpulse, double tractionImpulse,
			double brakeImpulse, double adhesionLimit, double normalLoad, boolean sliding,
			boolean wheelSpin, boolean wheelLock, double wheelSurfaceSpeed);
}

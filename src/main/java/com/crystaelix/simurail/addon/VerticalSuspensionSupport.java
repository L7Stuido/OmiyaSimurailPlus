package com.crystaelix.simurail.addon;

/** Keeps the vertical spring through a short single-axle track reacquisition. */
public final class VerticalSuspensionSupport {

	// Upstream normally retries missing track after 0.1 s. Cover that retry and
	// a following physics step, without suspending a genuinely derailed car.
	public static final double MAX_CONTACT_GAP_SECONDS = 0.25D;
	private double remaining;

	public boolean update(boolean enabled, boolean bothOnTrack, boolean anyOnTrack, double timeStep) {
		if(!enabled || !anyOnTrack || !Double.isFinite(timeStep) || timeStep <= 0) {
			reset();
			return false;
		}
		if(bothOnTrack) {
			remaining = MAX_CONTACT_GAP_SECONDS;
			return true;
		}
		if(remaining <= 0 || timeStep > remaining + 1E-9) {
			reset();
			return false;
		}
		remaining = Math.max(0, remaining - timeStep);
		return true;
	}

	public void reset() {
		remaining = 0;
	}

	public static double stiffness(double frequency, double strength) {
		return frequency * frequency * strength;
	}

	public static double damping(double frequency, double dampingRatio, double strength) {
		// Scaling stiffness by s changes natural frequency by sqrt(s). Preserve
		// the upstream damping ratio instead of additionally reducing it to 55%.
		return 2 * frequency * dampingRatio * Math.sqrt(strength);
	}
}

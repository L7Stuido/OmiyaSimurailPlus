package com.crystaelix.simurail.addon;

/** Separates rebuilding physics from waiting for rails to become available. */
public final class BogeyPasteRecovery {
	private static final double RETRY_SECONDS = 0.25;
	private long requested;
	private long applied;
	private boolean resetPose;
	private boolean awaitingTrack;
	private double rebuildDelay;
	private double probeDelay;

	public record Attempt(long generation, boolean resetPose) {}

	public synchronized void request(boolean pasted) {
		requested++;
		resetPose |= pasted;
		rebuildDelay = 0;
	}

	public synchronized boolean needsRebuild() {
		return requested != applied;
	}

	/** Keep this marker if the world is saved before paste recovery completes. */
	public synchronized boolean isPastePending() {
		return needsRebuild() && resetPose;
	}

	/** A request survives missing levels, invalid handles and failed attempts. */
	public synchronized Attempt beginRebuild(double timeStep, boolean ready) {
		if(!needsRebuild() || !ready) return null;
		rebuildDelay -= elapsed(timeStep);
		if(rebuildDelay > 1.0E-9) return null;
		rebuildDelay = RETRY_SECONDS;
		return new Attempt(requested, resetPose);
	}

	public synchronized void rebuilt(Attempt attempt) {
		applied = attempt.generation();
		if(!needsRebuild()) resetPose = false;
		awaitingTrack = true;
		probeDelay = 0;
	}

	/** Missing rails schedule a probe, never another pivot rebuild. */
	public synchronized boolean probeDue(double timeStep, boolean bothAxlesAttached) {
		if(needsRebuild() || !awaitingTrack) return false;
		if(bothAxlesAttached) {
			awaitingTrack = false;
			return false;
		}
		probeDelay -= elapsed(timeStep);
		if(probeDelay > 1.0E-9) return false;
		probeDelay = RETRY_SECONDS;
		return true;
	}

	private static double elapsed(double timeStep) {
		return Double.isFinite(timeStep) && timeStep > 0 ? timeStep : 0;
	}
}

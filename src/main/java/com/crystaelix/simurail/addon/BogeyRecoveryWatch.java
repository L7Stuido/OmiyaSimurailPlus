package com.crystaelix.simurail.addon;

import java.lang.ref.WeakReference;

/** Lifetime of a position-based recovery, independent of the BE's own ticks. */
public final class BogeyRecoveryWatch<T> {
	public enum Phase { WAITING_ENTITY, WAITING_PHYSICS, WAITING_GAME_TICK, WAITING_TRACK, ATTACHED, DISABLED }
	private WeakReference<T> instance = new WeakReference<>(null);
	private boolean pasted;
	private Phase phase;
	private long settledSince = -1;
	private long lastReport = Long.MIN_VALUE;

	public BogeyRecoveryWatch(boolean pasted) { this.pasted = pasted; }

	public void request(boolean pasted) {
		this.pasted |= pasted;
		settledSince = -1;
	}

	public boolean bind(T current) {
		if(instance.get() == current) return false;
		instance = new WeakReference<>(current);
		settledSince = -1;
		phase = null;
		return true;
	}

	public boolean pasted() { return pasted; }

	/** Log transitions immediately; persistent waits at most once per minute. */
	public boolean observe(Phase current, long tick) {
		boolean changed = phase != current;
		if(current == Phase.ATTACHED || current == Phase.DISABLED) {
			if(settledSince < 0) settledSince = tick;
		} else {
			settledSince = -1;
		}
		phase = current;
		if(changed || lastReport == Long.MIN_VALUE || tick - lastReport >= 1200) {
			lastReport = tick;
			return true;
		}
		return false;
	}

	/** Retain a one-second guard for replacements by deferred paste callbacks. */
	public boolean settled(long tick) { return settledSince >= 0 && tick - settledSince >= 20; }
}

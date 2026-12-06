package com.crystaelix.simurail.addon;

import java.util.Collection;
import java.util.function.Consumer;

/** The chunk map can retain a wrapper after Level has discarded its old BE. */
public final class BogeyTickerRegistration {
	private BogeyTickerRegistration() {}

	public static <T> boolean ensureQueued(T ticker, Collection<T> active,
			Collection<T> pending, Consumer<T> register) {
		if(ticker == null || active.contains(ticker) || pending.contains(ticker)) return false;
		register.accept(ticker);
		return true;
	}
}

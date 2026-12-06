package com.crystaelix.simurail.addon;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class BogeyTickerRegistrationTest {
	@Test void orphanedReboundWrapperIsQueuedExactlyOnce() {
		Object wrapper = new Object();
		var active = new ArrayList<>(List.of(wrapper));
		var pending = new ArrayList<Object>();
		// Level prunes a removed paste instance; the chunk still owns its wrapper.
		active.remove(wrapper);
		assertTrue(BogeyTickerRegistration.ensureQueued(wrapper, active, pending, pending::add));
		assertFalse(BogeyTickerRegistration.ensureQueued(wrapper, active, pending, pending::add));
		active.addAll(pending);
		pending.clear();
		assertFalse(BogeyTickerRegistration.ensureQueued(wrapper, active, pending, pending::add));
		assertEquals(List.of(wrapper), active);
		assertTrue(pending.isEmpty());
	}

	@Test void healthyOrMissingTickerDoesNotAddAnything() {
		Object wrapper = new Object();
		assertFalse(BogeyTickerRegistration.ensureQueued(wrapper, List.of(wrapper), List.of(),
				t -> fail("Healthy ticker must not be duplicated")));
		assertFalse(BogeyTickerRegistration.ensureQueued(null, List.of(), List.of(),
				t -> fail("Null ticker must not be registered")));
	}

	@Test void physicsAttachmentCannotFinishWithoutGameTicks() {
		var watch = new BogeyRecoveryWatch<Object>(true);
		watch.observe(BogeyRecoveryWatch.Phase.ATTACHED, 0);
		for(int tick = 1; tick < 100; tick++) {
			watch.observe(BogeyRecoveryWatch.Phase.WAITING_GAME_TICK, tick);
			assertFalse(watch.settled(tick));
		}
		watch.observe(BogeyRecoveryWatch.Phase.ATTACHED, 100);
		assertTrue(watch.settled(120));
	}
}

package com.crystaelix.simurail.addon;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

final class BogeyPasteRecoveryTest {

	@Test
	void saveBeforePhysicsPreservesPasteIntentAcrossWorldReload() {
		BogeyPasteRecovery original = new BogeyPasteRecovery();
		original.request(true);
		assertNull(original.beginRebuild(.05, false));
		BogeyPasteRecovery reloaded = new BogeyPasteRecovery();
		reloaded.request(original.isPastePending());
		var attempt = reloaded.beginRebuild(.05, true);
		assertTrue(attempt.resetPose());
		reloaded.rebuilt(attempt);
		assertFalse(reloaded.isPastePending());
	}

	@Test
	void failedOrSupersededRebuildCannotClearSavedPasteIntent() {
		BogeyPasteRecovery recovery = new BogeyPasteRecovery();
		recovery.request(true);
		var old = recovery.beginRebuild(.05, true);
		assertTrue(recovery.isPastePending());
		recovery.request(false);
		recovery.rebuilt(old);
		assertTrue(recovery.isPastePending());
		var current = recovery.beginRebuild(.05, true);
		recovery.rebuilt(current);
		assertFalse(recovery.isPastePending());
		recovery.request(false);
		assertFalse(recovery.isPastePending());
	}

	@Test
	void extraBeforeLevelOrInitializationIsNotLost() {
		BogeyPasteRecovery recovery = new BogeyPasteRecovery();
		recovery.request(true);
		for(int i = 0; i < 100; i++) {
			assertNull(recovery.beginRebuild(.01, false));
			assertTrue(recovery.needsRebuild());
		}
		var attempt = recovery.beginRebuild(.01, true);
		assertNotNull(attempt);
		assertTrue(attempt.resetPose());
		recovery.rebuilt(attempt);
		assertFalse(recovery.needsRebuild());
	}

	@Test
	void removedPivotOrFailedCleanupRetriesWithoutLosingRequest() {
		BogeyPasteRecovery recovery = new BogeyPasteRecovery();
		recovery.request(true);
		assertNotNull(recovery.beginRebuild(.01, true));
		// No completion: cleanup failed or the recreated pivot is still removed.
		for(int i = 0; i < 24; i++) assertNull(recovery.beginRebuild(.01, true));
		assertTrue(recovery.needsRebuild());
		var retry = recovery.beginRebuild(.01, true);
		assertNotNull(retry);
		recovery.rebuilt(retry);
		assertFalse(recovery.needsRebuild());
	}

	@Test
	void delayedRailsAreProbedWithoutResettingInitializationOrTimer() {
		BogeyPasteRecovery recovery = new BogeyPasteRecovery();
		recovery.request(true);
		recovery.rebuilt(recovery.beginRebuild(.01, true));
		int probes = 0;
		for(int step = 0; step < 1000; step++) {
			assertNull(recovery.beginRebuild(.01, true), "Missing track must not rebuild the pivot");
			if(recovery.probeDue(.01, false)) probes++;
		}
		assertEquals(40, probes, "Retry every 0.25 seconds, not every physics substep");
		assertFalse(recovery.probeDue(.01, true));
		for(int i = 0; i < 100; i++) assertFalse(recovery.probeDue(.01, false));
	}

	@Test
	void newerExtraDuringRebuildIsNotAcknowledgedByOlderAttempt() {
		BogeyPasteRecovery recovery = new BogeyPasteRecovery();
		recovery.request(false);
		var old = recovery.beginRebuild(.01, true);
		recovery.request(true);
		recovery.rebuilt(old);
		assertTrue(recovery.needsRebuild());
		assertFalse(recovery.probeDue(.01, false));
		var latest = recovery.beginRebuild(.01, true);
		assertTrue(latest.resetPose());
		recovery.rebuilt(latest);
		assertFalse(recovery.needsRebuild());
	}

	@Test
	void repeatedLoadCallbacksCoalesceAndWorldReloadKeepsPose() {
		BogeyPasteRecovery recovery = new BogeyPasteRecovery();
		recovery.request(true);
		recovery.request(false);
		recovery.request(true);
		var paste = recovery.beginRebuild(.01, true);
		assertTrue(paste.resetPose());
		recovery.rebuilt(paste);
		assertNull(recovery.beginRebuild(1, true));
		recovery.request(false);
		assertFalse(recovery.beginRebuild(.01, true).resetPose());
	}
}

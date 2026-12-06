package com.crystaelix.simurail.addon;

import static com.crystaelix.simurail.addon.BogeyRecoveryWatch.Phase.*;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

final class BogeyRecoveryWatchTest {
	@Test
	void missingPhysicsCallbacksNeverCompleteTheWatch() {
		var watch = new BogeyRecoveryWatch<Object>(true);
		watch.bind(new Object());
		for(int tick = 0; tick < 12000; tick++) {
			watch.observe(WAITING_PHYSICS, tick);
			assertFalse(watch.settled(tick));
		}
		assertTrue(watch.pasted());
	}

	@Test
	void replacementAfterAttachmentNeedsItsOwnStableCompletion() {
		var watch = new BogeyRecoveryWatch<Object>(true);
		Object original = new Object(), replacement = new Object();
		assertTrue(watch.bind(original));
		watch.observe(ATTACHED, 10);
		assertFalse(watch.settled(29));
		assertTrue(watch.bind(replacement));
		watch.observe(WAITING_PHYSICS, 29);
		assertFalse(watch.settled(30));
		assertFalse(watch.bind(replacement));
		watch.observe(ATTACHED, 32);
		assertFalse(watch.settled(51));
		assertTrue(watch.settled(52));
	}

	@Test
	void delayedRailsKeepWatchAliveWithoutRebuildingPhysics() {
		var watch = new BogeyRecoveryWatch<Object>(true);
		var recovery = new BogeyPasteRecovery();
		recovery.request(true);
		recovery.rebuilt(recovery.beginRebuild(.05, true));
		for(int tick = 0; tick < 2000; tick++) {
			watch.observe(WAITING_TRACK, tick);
			assertFalse(watch.settled(tick));
			assertNull(recovery.beginRebuild(.05, true));
		}
		watch.observe(ATTACHED, 2000);
		assertTrue(watch.settled(2020));
	}

	@Test
	void newLoadAndLostTrackResetCompletionGrace() {
		var watch = new BogeyRecoveryWatch<Object>(false);
		watch.observe(ATTACHED, 0);
		watch.request(true);
		assertTrue(watch.pasted());
		assertFalse(watch.settled(100));
		watch.observe(ATTACHED, 101);
		watch.observe(WAITING_TRACK, 119);
		assertFalse(watch.settled(121));
		watch.observe(ATTACHED, 130);
		assertTrue(watch.settled(150));
	}

	@Test
	void disabledBogeysCanFinishWithoutRequiringTrack() {
		var watch = new BogeyRecoveryWatch<Object>(false);
		watch.observe(DISABLED, 3);
		assertFalse(watch.settled(22));
		assertTrue(watch.settled(23));
	}

	@Test
	void diagnosticsSeparateStagesAndRateLimitUnchangedWaits() {
		var watch = new BogeyRecoveryWatch<Object>(true);
		assertTrue(watch.observe(WAITING_ENTITY, 0));
		assertTrue(watch.observe(WAITING_PHYSICS, 1));
		for(int tick = 2; tick < 1201; tick++) assertFalse(watch.observe(WAITING_PHYSICS, tick));
		assertTrue(watch.observe(WAITING_PHYSICS, 1201));
		assertTrue(watch.observe(WAITING_TRACK, 1202));
		assertTrue(watch.observe(ATTACHED, 1203));
	}
}

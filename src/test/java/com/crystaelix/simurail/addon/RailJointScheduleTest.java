package com.crystaelix.simurail.addon;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

final class RailJointScheduleTest {

	private RailJointSchedule<String> seamed() {
		var schedule = new RailJointSchedule<String>();
		schedule.setMode(PhysicsBogeyRailJoint.MODE_SEAMED);
		return schedule;
	}

	@Test
	void slowRearPhysicalAxleNeverStartsAnotherBurst() {
		var schedule = seamed();
		assertTrue(schedule.cross("A", true, 0.5, new double[]{0, 1}));
		assertEquals(1, schedule.drainReady(0.5));
		schedule.advance(0.5, 1, 1, () -> 0.5);
		assertEquals(0, schedule.drainReady(0.5));
		schedule.advance(0.5, 1, 1, () -> 0.5);
		assertEquals(1, schedule.drainReady(0.5));
		assertFalse(schedule.cross("A", false, 0.5, new double[]{0, 1}));
		assertEquals(0, schedule.drainReady(0.5));
	}

	@Test
	void distinctNearbyJointsOverlapWithoutLosingAnyOfFiveAxles() {
		var schedule = seamed();
		double[] axles = {0, 1, 2, 3, 4};
		assertTrue(schedule.cross("A", true, 1, axles));
		int heard = schedule.drainReady(1);
		schedule.advance(1, 0.25, 1, () -> 0.5);
		assertTrue(schedule.cross("B", true, 1, axles));
		heard += schedule.drainReady(1);
		for(int i = 0; i < 17; i++) {
			schedule.advance(1, 0.25, 1, () -> 0.5);
			heard += schedule.drainReady(1);
		}
		assertEquals(10, heard);
	}

	@Test
	void accelerationAndStoppingUseDistanceInsteadOfTime() {
		var schedule = seamed();
		schedule.cross("A", true, 0.5, new double[]{0, 1, 2});
		assertEquals(1, schedule.drainReady(0.5));
		schedule.advance(0.5, 1, 1, () -> 0.5);
		schedule.advance(0, 100, 1, () -> 0.5);
		assertEquals(0, schedule.drainReady(0));
		schedule.advance(2, 0.25, 1, () -> 0.5);
		assertEquals(1, schedule.drainReady(2));
		schedule.advance(4, 0.25, 1, () -> 0.5);
		assertEquals(1, schedule.drainReady(4));
	}

	@Test
	void reverseUsesOtherPhysicalAxleAndReversesUnevenSpacing() {
		var schedule = seamed();
		double[] axles = {-1, 0, 2};
		schedule.cross("A", true, 1, axles);
		assertEquals(1, schedule.drainReady(1));
		assertFalse(schedule.cross("A", true, -1, axles));
		assertTrue(schedule.cross("A", false, -1, axles));
		assertEquals(1, schedule.drainReady(-1));
		schedule.advance(-1, 1, 1, () -> 0.5);
		assertEquals(1, schedule.drainReady(-1));
		schedule.advance(-1, 1, 1, () -> 0.5);
		assertEquals(0, schedule.drainReady(-1));
		schedule.advance(-1, 1, 1, () -> 0.5);
		assertEquals(1, schedule.drainReady(-1));
	}

	@Test
	void closeNodeRechecksAreDeduplicatedButLaterLapCanTriggerAgain() {
		var schedule = seamed();
		assertTrue(schedule.cross("A", true, 1, new double[]{0}));
		schedule.advance(1, 0.25, 1, () -> 0.5);
		assertFalse(schedule.cross("A", true, 1, new double[]{0}));
		assertTrue(schedule.cross("B", true, 1, new double[]{0}));
		schedule.advance(1, 1, 1, () -> 0.5);
		assertTrue(schedule.cross("A", true, 1, new double[]{0}));
	}

	@Test
	void turningOffClearsDueAndFutureSoundsAndRearmsOnEnable() {
		var schedule = seamed();
		schedule.cross("A", true, 1, new double[]{0, 1, 2});
		schedule.setMode(PhysicsBogeyRailJoint.MODE_OFF);
		assertEquals(0, schedule.drainReady(1));
		schedule.setMode(PhysicsBogeyRailJoint.MODE_SEAMED);
		schedule.advance(10, 1, 1, () -> 0.5);
		assertEquals(0, schedule.drainReady(10));
		assertTrue(schedule.cross("A", true, 1, new double[]{0, 1}));
	}

	@Test
	void stoppingSuppressesAlreadyReadyAudio() {
		var schedule = seamed();
		schedule.cross("A", true, 1, new double[]{0});
		assertEquals(0, schedule.drainReady(0));
		assertEquals(0, schedule.drainReady(1));
	}

	@Test
	void highSpeedPreservesAllAxlesDueInOneTick() {
		var schedule = seamed();
		schedule.cross("A", true, 100, new double[]{0, 1, 2, 3, 4});
		schedule.advance(100, 0.05, 1, () -> 0.5);
		assertEquals(5, schedule.drainReady(100));
		assertEquals(0, schedule.drainReady(100));
	}

	@Test
	void seamlessUsesRandomSpacingFromFirstEventAndKeepsExcessDistance() {
		var schedule = new RailJointSchedule<String>();
		schedule.setMode(PhysicsBogeyRailJoint.MODE_SEAMLESS);
		assertEquals(0, schedule.advance(1, 1, 2, () -> 0));
		assertEquals(0, schedule.drainReady(1));
		assertEquals(1, schedule.advance(1, 0.5, 2, () -> 0));
		assertEquals(1, schedule.drainReady(1));
		assertEquals(1, schedule.advance(1, 1.1, 2, () -> 0));
		assertEquals(1, schedule.drainReady(1));
	}
}

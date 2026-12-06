package com.crystaelix.simurail.addon;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

final class VerticalSuspensionSupportTest {

	@Test
	void crossingKeepsVerticalSupportThroughTheNormalTrackRetry() {
		var support = new VerticalSuspensionSupport();
		assertTrue(support.update(true, true, true, 0.02));
		// One axle temporarily misses a segment. Native isActive() is false,
		// but the other physical axle still carries the pivot on the rail.
		for(int i = 0; i < 6; i++) assertTrue(support.update(true, false, true, 0.02));
		assertTrue(support.update(true, true, true, 0.02));
		// A later crossing has its own budget after both contacts return.
		for(int i = 0; i < 6; i++) assertTrue(support.update(true, false, true, 0.02));
	}

	@Test
	void aBogeyPlacedWithOnlyOneContactCannotArmTheBridge() {
		var support = new VerticalSuspensionSupport();
		for(int i = 0; i < 50; i++) assertFalse(support.update(true, false, true, 0.02));
	}

	@Test
	void losingBothContactsImmediatelyReleasesAndDisarmsSupport() {
		var support = new VerticalSuspensionSupport();
		assertTrue(support.update(true, true, true, 0.02));
		assertFalse(support.update(true, false, false, 0.02));
		assertFalse(support.update(true, false, true, 0.02));
	}

	@Test
	void partialDerailmentExpiresInPhysicsTimeAtDifferentStepSizes() {
		for(double step : new double[]{0.01, 0.025, 0.05}) {
			var support = new VerticalSuspensionSupport();
			support.update(true, true, true, step);
			int steps = (int)Math.round(VerticalSuspensionSupport.MAX_CONTACT_GAP_SECONDS / step);
			for(int i = 0; i < steps; i++) assertTrue(support.update(true, false, true, step));
			for(int i = 0; i < 100; i++) assertFalse(support.update(true, false, true, step));
		}
	}

	@Test
	void disablingOrRecreatingTheMotorDiscardsTheOldContactHistory() {
		var support = new VerticalSuspensionSupport();
		support.update(true, true, true, 0.02);
		assertFalse(support.update(false, true, true, 0.02));
		assertFalse(support.update(true, false, true, 0.02));
		support.update(true, true, true, 0.02);
		support.reset();
		assertFalse(support.update(true, false, true, 0.02));
	}

	@Test
	void invalidOrOversizedStepsCannotExtendAContactGap() {
		for(double step : new double[]{0, -0.02, Double.NaN, Double.POSITIVE_INFINITY, 0.5}) {
			var support = new VerticalSuspensionSupport();
			support.update(true, true, true, 0.02);
			assertFalse(support.update(true, false, true, step));
			assertFalse(support.update(true, false, true, 0.02));
		}
	}

	@Test
	void fullStrengthMatchesTheNativeSpringExactly() {
		assertEquals(100, VerticalSuspensionSupport.stiffness(10, 1), 1E-10);
		assertEquals(25, VerticalSuspensionSupport.damping(10, 1.25, 1), 1E-10);
	}

	@Test
	void softerSpringsKeepTheNativeDampingRatioInsteadOfBecomingUnderdamped() {
		for(double strength : new double[]{0.25, 0.55, 1, 1.5}) {
			double stiffness = VerticalSuspensionSupport.stiffness(10, strength);
			double damping = VerticalSuspensionSupport.damping(10, 1.25, strength);
			assertEquals(1.25, damping / (2 * Math.sqrt(stiffness)), 1E-10);
		}
	}
}

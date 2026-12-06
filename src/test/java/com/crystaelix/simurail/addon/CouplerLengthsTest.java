package com.crystaelix.simurail.addon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

class CouplerLengthsTest {
    @Test void existingPresetsRoundTrip() {
        double[] lengths = {0.9375, 0.4375, 1.9375};
        for (int mode = 0; mode < lengths.length; mode++) {
            assertEquals(mode, CouplerLengths.mode(lengths[mode]));
            assertEquals(lengths[mode], CouplerLengths.selected(1.125, mode, false));
        }
    }

    @Test void nativeCustomLengthSurvivesAnUnrelatedEdit() {
        assertEquals(CouplerLengths.CUSTOM, CouplerLengths.mode(1.4375));
        assertEquals(1.4375, CouplerLengths.selected(1.4375, CouplerLengths.CUSTOM, false));
    }

    @Test void coupledEndsKeepLegacyExtraLongRestrictions() {
        assertEquals(1.9375, CouplerLengths.selected(1.9375, 0, true));
        assertEquals(0.9375, CouplerLengths.selected(0.9375, 2, true));
        assertEquals(0.4375, CouplerLengths.selected(0.9375, 1, true));
    }
}

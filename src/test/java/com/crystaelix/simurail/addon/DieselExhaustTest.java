package com.crystaelix.simurail.addon;

import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DieselExhaustTest {
    private final UUID body = UUID.randomUUID();
    private final DieselExhaust exhaust = new DieselExhaust();
    private static final float[] FULL = {1, 0, 0, 0, 0, 1, 1};
    private static final float[] IDLE = {0, 0, 0, 0, 0, 1, .22f, .75f};
    private static final float[] OFF = new float[8];

    @Test void cabAudioResetWhileMovingFallsBackToTravel() {
        assertEquals(4, exhaust.sample(body, 1, 8, 4, FULL, false).count());
        for (int tick = 2; tick <= 60; tick++) {
            assertNull(exhaust.sample(body, tick, 8, 4, tick < 22 ? OFF : null, false));
        }
        assertEquals(0, exhaust.sample(body, 61, 0, 4, null, false).count());
    }

    @Test void automaticAndRemoteUseTheirOwnPhysicalFrames() {
        var remote = new DieselExhaust();
        UUID second = UUID.randomUUID();
        for (int tick = 1; tick <= 80; tick++) {
            var powered = exhaust.sample(body, tick, 12, 4, FULL, true);
            var coast = remote.sample(second, tick, 12, 4, IDLE, true);
            assertEquals(4, powered.count());
            assertEquals(15, powered.soot());
            assertEquals(1, coast.count());
            assertEquals(.493, coast.speedScale(), 1e-6);
        }
    }

    @Test void knownShutdownCutsOffEvenWhenTowed() {
        exhaust.sample(body, 1, 10, 4, FULL, true);
        assertEquals(0, exhaust.sample(body, 2, 10, 4, OFF, true).count());
        assertEquals(0, exhaust.sample(body, 30, 10, 4, null, false).count());
        assertEquals(1, exhaust.sample(body, 31, 0, 4, IDLE, true).count());
    }

    @Test void stopFadesWithNoFreshEngineAndDoesNotReignite() {
        exhaust.sample(body, 200, 10, 8, FULL, false);
        for (int t = 1; t <= 8; t++) {
            assertEquals(8 - t, exhaust.sample(body, 200 + t, 0, 8, OFF, false).count());
        }
        assertEquals(0, exhaust.sample(body, 400, 0, 8, OFF, false).count());
    }

    @Test void expiredSnapshotCannotReplayAnOldPuffWhileBraking() {
        exhaust.sample(body, 1, 25, 10, FULL, true);
        for (int i = 2; i <= 200; i++) assertNull(exhaust.sample(body, i, 4, 10, null, false));
        assertEquals(0, exhaust.sample(body, 201, 0, 10, null, false).count());
    }

    @Test void missingOrBrokenAudioKeepsDistanceFallback() {
        assertNull(exhaust.sample(body, 1, .5, 4, null, false));
        assertNull(exhaust.sample(body, 2, .5, 4, new float[5], false));
        float[] broken = FULL.clone();
        broken[6] = Float.NaN;
        assertNull(exhaust.sample(body, 3, .5, 4, broken, true));
    }

    @Test void plotReuseAndLoadClearRunState() {
        exhaust.sample(body, 10, 10, 8, FULL, true);
        assertEquals(0, exhaust.sample(UUID.randomUUID(), 11, 0, 8, OFF, false).count());
        exhaust.sample(body, 20, 10, 8, FULL, true);
        exhaust.reset();
        assertNull(exhaust.sample(body, 21, 0, 8, null, false));
    }
}

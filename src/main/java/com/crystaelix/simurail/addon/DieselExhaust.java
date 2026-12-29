package com.crystaelix.simurail.addon;

import java.util.UUID;

/** Per-nozzle state. No player, cab or plot coordinates are retained or saved. */
final class DieselExhaust {
    static final int STOP_FADE_TICKS = 8;
    static final double STOPPED_SPEED = 0.05;
    static final Puff STOP = new Puff(0, 0, 0);

    record Puff(int count, int soot, double speedScale) {}

    private UUID bodyId;
    private long lastMoving = Long.MIN_VALUE;
    private Puff residual = STOP;
    private boolean shutDown;

    static boolean valid(float[] frame) {
        return frame != null && frame.length >= 7 && Float.isFinite(frame[0])
                && Float.isFinite(frame[5]) && Float.isFinite(frame[6]);
    }

    static Puff puff(int density, double rpm, double load) {
        int count = Math.max(1, (int)Math.round(density * (0.2 + 0.3 * rpm + 0.5 * load)));
        int soot = 1 + (int)Math.round(load * (DirectionalPuffSmokeParticleData.MAX_SOOT - 1));
        return new Puff(count, soot, 0.35 + 0.65 * rpm);
    }

    void reset() {
        bodyId = null;
        lastMoving = Long.MIN_VALUE;
        residual = STOP;
        shutDown = false;
    }

    /** A null result delegates to the original distance/beat scheduler. */
    Puff sample(UUID body, long tick, double speed, int density, float[] frame, boolean physical) {
        if (!body.equals(bodyId) || tick < lastMoving) {
            reset();
            bodyId = body;
        }
        boolean moving = Double.isFinite(speed) && speed >= STOPPED_SPEED;
        if (valid(frame)) {
            if (frame[5] > 0) {
                shutDown = false;
                var puff = puff(density, Math.clamp(frame[6], 0, 1), Math.clamp(frame[0], 0, 1));
                if (moving) {
                    lastMoving = tick;
                    residual = puff;
                } else {
                    lastMoving = Long.MIN_VALUE;
                    residual = STOP;
                }
                return puff;
            }
            if (physical) {
                // A confirmed engine shutdown overrides coasting, even after the frame expires.
                shutDown = true;
                residual = STOP;
                return STOP;
            }
            // Legacy audio can clear on leaving a cab. It cannot authorize a cold start.
            if (residual == STOP) return STOP;
        }
        if (shutDown) return STOP;
        if (residual == STOP) return null;
        // Never extend the last powered puff on a travel-only tick. Otherwise a
        // later stop could replay full-load exhaust after a long unpowered coast.
        if (moving) return null;
        long elapsed = tick - lastMoving;
        if (elapsed >= STOP_FADE_TICKS) {
            residual = STOP;
            return STOP;
        }
        double gain = 1 - (double)elapsed / STOP_FADE_TICKS;
        return new Puff((int)Math.round(residual.count * gain), residual.soot, residual.speedScale * gain);
    }
}

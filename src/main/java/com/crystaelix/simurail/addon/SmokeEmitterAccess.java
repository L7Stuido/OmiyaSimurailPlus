package com.crystaelix.simurail.addon;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Optional server-thread API for manual and automatic smoke emitters. */
public final class SmokeEmitterAccess {
    public static final int INPUT_TICKS = 10;

    private SmokeEmitterAccess() {}

    private static SmokeEmitterBlockEntity live(BlockEntity target) {
        if (!(target instanceof SmokeEmitterBlockEntity emitter) || emitter.isRemoved()
                || !(emitter.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || !level.hasChunkAt(emitter.getBlockPos()) || level.getBlockEntity(emitter.getBlockPos()) != emitter) {
            return null;
        }
        return emitter;
    }

    /** Save the wrench settings once. Values use the GUI scales and are clamped to its ranges. */
    public static boolean configure(BlockEntity target, boolean diesel, int distance, int density,
                                    int speed, int acceleration) {
        var emitter = live(target);
        if (emitter == null) return false;
        emitter.setSettings(distance, density, speed, acceleration, emitter.fourBeat(), diesel);
        return true;
    }

    /**
     * Temporarily drive a diesel emitter. Pass normalized engine speed and load (0..1).
     * Refresh before INPUT_TICKS elapse, including when stopped. No block data is saved or synced.
     */
    public static boolean setDieselInput(BlockEntity target, boolean running, double rpmRatio, double load) {
        var emitter = live(target);
        if (emitter == null || !emitter.diesel() || !Double.isFinite(rpmRatio) || !Double.isFinite(load)) {
            return false;
        }
        emitter.setDieselInput(running, rpmRatio, load);
        return true;
    }

    /** Return control to the emitter's normal signal or travel logic immediately. */
    public static boolean clearDieselInput(BlockEntity target) {
        var emitter = live(target);
        if (emitter == null) return false;
        emitter.clearDieselInput();
        return true;
    }
}

package com.crystaelix.simurail.addon;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public interface SeatOutlineRay {
    // Sable constructs fresh ClipContexts for each plot on the picking thread.
    static boolean ignoresSeats() {
        return PanelProbe.owner.get() != null;
    }

    static boolean ignoresPanel(BlockPos pos) {
        return pos.equals(PanelProbe.owner.get());
    }

    static HitResult pickThroughSeats(BlockPos panel, Supplier<HitResult> pick) {
        BlockPos previous = PanelProbe.owner.get();
        PanelProbe.owner.set(panel);
        try {
            return pick.get();
        } finally {
            if (previous == null) PanelProbe.owner.remove();
            else PanelProbe.owner.set(previous);
        }
    }

    final class PanelProbe {
        private static final ThreadLocal<BlockPos> owner = new ThreadLocal<>();
        private PanelProbe() {}
    }

    void simurail$beginSeatRay();
    BlockHitResult simurail$finishSeatRay(BlockHitResult nativeHit);
}

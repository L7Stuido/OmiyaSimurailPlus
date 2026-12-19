package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import dev.ryanhcode.sable.Sable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Optional integration for train audio. Call on the game thread. */
public final class SteamAudioAccess {
    private SteamAudioAccess() {}

    /** Borrowed read-only extra tag, valid until the bogey settings change. */
    public static CompoundTag options(BlockEntity bogey) {
        if (!(bogey instanceof PhysicsBogeyBlockEntity axle) || axle.isRemoved()) return null;
        var options = axle.getOptions();
        return options == null || options.type == null ? null : options.type.extra();
    }

    /** Client snapshot in model coordinates: phase, exhaust gain, signed turns per tick. */
    public static float[] sample(BlockEntity bogey) {
        var data = options(bogey);
        if (!SteamWheel.driver(data) || !(bogey instanceof SteamWheel.Carrier carrier)) return null;
        var level = bogey.getLevel();
        if (level == null || !level.isClientSide() || !level.hasChunkAt(bogey.getBlockPos())
                || level.getBlockEntity(bogey.getBlockPos()) != bogey) return null;
        var body = Sable.HELPER.getContaining(bogey);
        if (body == null || body.isRemoved()) return null;
        int facing = ((PhysicsBogeyBlockEntity)bogey).getFacing().getAxisDirection().getStep();
        return carrier.simurail$steamWheel().audioSample(body.getUniqueId(), data, facing, level.getGameTime());
    }
}

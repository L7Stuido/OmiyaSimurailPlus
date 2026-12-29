package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.addon.mixin.PhysicsBogeyMovementSpeedAccessor;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import dev.ryanhcode.sable.Sable;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Optional client audio bridge. All velocities use the wheel's signed longitudinal axis. */
public final class RunningAudioAccess {
    private RunningAudioAccess() {}

    /** Signed revolutions/s, diameter (m), rim speed (m/s), rim minus track speed (m/s). */
    public static float[] sample(BlockEntity node) {
        if (!(node instanceof PhysicsBogeyBlockEntity bogey) || bogey.isRemoved()) return null;
        var level = bogey.getLevel();
        var options = bogey.getOptions();
        if (level == null || !level.isClientSide() || options == null || options.type == null || !options.enabled
                || !level.hasChunkAt(bogey.getBlockPos()) || level.getBlockEntity(bogey.getBlockPos()) != bogey) return null;
        var body = Sable.HELPER.getContaining(bogey);
        if (body == null || body.isRemoved()) return null;
        var extra = options.type.extra();
        if (SteamWheel.enabled(extra)) {
            if (!(bogey instanceof SteamWheel.Carrier carrier)) return null;
            return carrier.simurail$steamWheel().runningSample(body.getUniqueId(), extra);
        }
        if (!(bogey instanceof PhysicsBogeyMovementSpeedAccessor sync)) return null;
        double rim = bogey.visualSpeed;
        return values(rim, 2 * options.type.wheelRadius(), rim - sync.simurail$getSyncedMovementSpeed());
    }

    static float[] values(double rim, double diameter, double slip) {
        float turns = (float)(rim / (Math.PI * diameter));
        if (!Float.isFinite(turns) || !Float.isFinite((float)rim) || !Float.isFinite((float)slip)
                || !Float.isFinite((float)diameter) || (float)diameter <= 0) return null;
        return new float[]{turns, (float)diameter, (float)rim, (float)slip};
    }
}

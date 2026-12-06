package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockCollisions;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockShape;
import com.google.common.collect.Iterators;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import net.minecraft.core.Direction;

public final class OffsetGangwayCollisions {
    private OffsetGangwayCollisions() {}

    public static Iterable<BoundingBox3dc> at(GangwayFrameBlockShape shape, Direction facing,
            float restLength, boolean connected, Pose3dc endPose, double x, double y, double z) {
        // Simurail already includes the partner's offset in endPose. Build its curve in
        // the displaced root frame, then return each box in block-local coordinates.
        Pose3d relativeEnd = new Pose3d(endPose);
        relativeEnd.position().sub(x, y, z);
        return () -> {
            var nativeBoxes = new GangwayFrameBlockCollisions(() -> shape, () -> facing,
                    () -> restLength, () -> connected, relativeEnd);
            var translated = new BoundingBox3d();
            return Iterators.transform(nativeBoxes.iterator(), box -> translated.set(box).move(x, y, z));
        };
    }
}

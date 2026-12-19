package com.crystaelix.simurail.addon;

import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3f;

/** One half of a joint. Both ends compute the same seam, with opposite X axes. */
public record GangwaySpan(Vec3 root, Vec3 across, Vec3 up, Vec3 seam, Vec3 seamAcross, Vec3 seamUp) {
    public static final double HEIGHT = .125;
    public static final double REST = .625;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    /** Ignore a small projecting floor lip, but retain the full span for a floor-only or rigid model. */
    public static float contactDepth(float start, float end, float curtainEnd) {
        float lip = end - curtainEnd;
        return lip > 0 && lip <= (end - start) * .1f ? curtainEnd : end;
    }

    public static Vec3 anchor(Direction facing, Vec3 offset) {
        return offset.add(.5, HEIGHT, .5).relative(facing, -.5);
    }

    public static GangwaySpan rest(Direction facing, Vec3 offset) {
        Vec3 root = anchor(facing, offset);
        Vec3 width = UP.cross(Vec3.atLowerCornerOf(facing.getNormal()));
        return new GangwaySpan(root, width, UP, root.relative(facing, REST), width, UP);
    }

    public GangwaySpan join(BlockPos pos, Pose3dc pose, GangwaySpan other, BlockPos peerPos, Pose3dc peerPose) {
        Vec3 otherRoot = peerPose.transformPosition(other.root.add(Vec3.atLowerCornerOf(peerPos)));
        otherRoot = pose.transformPositionInverse(otherRoot).subtract(Vec3.atLowerCornerOf(pos));
        Vec3 otherX = relative(other.across, pose, peerPose);
        Vec3 otherY = relative(other.up, pose, peerPose);
        Vec3 jointX = across.subtract(otherX).normalize();
        Vec3 jointY = up.add(otherY);
        jointY = jointY.subtract(jointX.scale(jointY.dot(jointX))).normalize();
        return new GangwaySpan(root, across, up, root.lerp(otherRoot, .5), jointX, jointY);
    }

    private static Vec3 relative(Vec3 axis, Pose3dc pose, Pose3dc other) {
        var v = new Vector3d(axis.x, axis.y, axis.z);
        other.transformNormal(v);
        pose.transformNormalInverse(v);
        return new Vec3(v.x, v.y, v.z).normalize();
    }

    public Vec3 point(double x, double y, double t) {
        Vec3 start = root.add(across.scale(x)).add(up.scale(y));
        Vec3 end = seam.add(seamAcross.scale(x)).add(seamUp.scale(y));
        return start.lerp(end, t);
    }

    /** Store the interpolated point directly in the renderer's reusable corner. */
    public void pointInto(double x, double y, double t, Vector3f corner) {
        double ax = root.x + across.x * x + up.x * y;
        double ay = root.y + across.y * x + up.y * y;
        double az = root.z + across.z * x + up.z * y;
        double bx = seam.x + seamAcross.x * x + seamUp.x * y;
        double by = seam.y + seamAcross.y * x + seamUp.y * y;
        double bz = seam.z + seamAcross.z * x + seamUp.z * y;
        corner.set(ax + t * (bx - ax), ay + t * (by - ay), az + t * (bz - az));
    }

    public AABB bounds() {
        var start = new AABB(point(-.5, 0, 0), point(.5, 0, 0));
        var end = new AABB(point(-.5, 0, 1), point(.5, 0, 1));
        return start.minmax(end).expandTowards(0, -HEIGHT, 0);
    }

    /** Short strips let players cross a pitching or skewed floor without a full-block step. */
    public List<BoundingBox3dc> floor() {
        int steps = Math.clamp((int)Math.ceil(root.distanceTo(seam) * 4), 1, 20);
        List<BoundingBox3dc> boxes = new ArrayList<>(steps * 4);
        for (int i = 0; i < steps; i++) {
            for (int j = 0; j < 4; j++) {
                double x = j * .25 - .5;
                var a = point(x, 0, i / (double)steps);
                var b = point(x + .25, 0, i / (double)steps);
                var c = point(x, 0, (i + 1.) / steps);
                var d = point(x + .25, 0, (i + 1.) / steps);
                var bounds = new AABB(a,b).minmax(new AABB(c,d));
                boxes.add(new BoundingBox3d().set(bounds.minX, bounds.minY - HEIGHT, bounds.minZ,
                        bounds.maxX, bounds.maxY, bounds.maxZ));
            }
        }
        return boxes;
    }
}

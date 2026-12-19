package com.crystaelix.simurail.addon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Per-emitter translation in 1/64 blocks, followed by Euler angles in tenths of a degree. */
public record SmokeEmitterTransform(int x, int y, int z, int rx, int ry, int rz) {
    public static final int UNITS = 64;
    public static final int LIMIT = 3 * UNITS;
    public static final int DEGREES = 10;
    public static final int COMPONENTS = 6;
    private static final String TAG = "OmiyaSmokeTransform";
    public static final SmokeEmitterTransform ZERO = new SmokeEmitterTransform(0, 0, 0, 0, 0, 0);

    public SmokeEmitterTransform {
        x = Math.clamp(x, -LIMIT, LIMIT);
        y = Math.clamp(y, -LIMIT, LIMIT);
        z = Math.clamp(z, -LIMIT, LIMIT);
        rx = wrap(rx);
        ry = wrap(ry);
        rz = wrap(rz);
    }

    private static int wrap(int value) {
        return Math.floorMod(value % 3600 + 1800, 3600) - 1800;
    }

    public int component(int index) {
        return switch (index) {
            case 0 -> x;
            case 1 -> y;
            case 2 -> z;
            case 3 -> rx;
            case 4 -> ry;
            case 5 -> rz;
            default -> throw new IllegalArgumentException("Unknown transform component " + index);
        };
    }

    private int[] values() { return new int[]{x, y, z, rx, ry, rz}; }

    private static SmokeEmitterTransform from(int[] a) {
        return a.length == COMPONENTS ? new SmokeEmitterTransform(a[0], a[1], a[2], a[3], a[4], a[5]) : ZERO;
    }

    public SmokeEmitterTransform with(int index, int value) {
        int[] values = values();
        values[index] = value;
        return from(values);
    }

    public void write(CompoundTag tag) {
        if (equals(ZERO)) tag.remove(TAG);
        else tag.putIntArray(TAG, values());
    }

    public static SmokeEmitterTransform read(CompoundTag tag) {
        return from(tag.getIntArray(TAG));
    }

    public Vec3 offset() {
        return new Vec3(x / (double) UNITS, y / (double) UNITS, z / (double) UNITS);
    }

    public Quaterniond rotation() {
        return new Quaterniond().rotationXYZ(Math.toRadians(rx / 10.0), Math.toRadians(ry / 10.0), Math.toRadians(rz / 10.0));
    }

    /** Inverse of the renderer's center, rotation and offset, in the body's coordinates. */
    public BlockHitResult clip(BlockPos pos, Vec3 from, Vec3 to) {
        Vec3 center = pos.getCenter().add(offset());
        double reach = from.distanceTo(to);
        if (reach == 0 || center.distanceToSqr(from) > (reach + 1) * (reach + 1)) return null;
        Quaterniond inverse = rotation().conjugate();
        Vec3 localFrom = unrotate(from.subtract(center), inverse);
        Vec3 localTo = unrotate(to.subtract(center), inverse);
        var hit = Shapes.block().clip(localFrom, localTo, BlockPos.ZERO);
        if (hit == null) return null;
        double fraction = localFrom.distanceTo(hit.getLocation()) / reach;
        return new BlockHitResult(from.lerp(to, fraction), hit.getDirection(), pos, hit.isInside());
    }

    private static Vec3 unrotate(Vec3 relative, Quaterniond inverse) {
        var point = inverse.transform(new Vector3d(relative.x, relative.y, relative.z));
        return new Vec3(point.x + .5, point.y + .5, point.z + .5);
    }

    public Vector3d direction(Direction facing) {
        return rotation().transform(new Vector3d(facing.getStepX(), facing.getStepY(), facing.getStepZ()));
    }

    public Vector3d nozzle(BlockPos pos, Vector3d direction) {
        Vec3 center = Vec3.atCenterOf(pos).add(offset());
        return new Vector3d(center.x, center.y, center.z).fma(.55, direction);
    }
}

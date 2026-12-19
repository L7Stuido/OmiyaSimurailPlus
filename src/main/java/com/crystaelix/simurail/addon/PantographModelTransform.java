package com.crystaelix.simurail.addon;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

/** Translation in Blockbench units and model-local rotation in degrees. */
public record PantographModelTransform(Axes offset, Axes rotation) {
    private static final String TAG = "OmiyaPantographTransform";
    public static final PantographModelTransform IDENTITY = new PantographModelTransform(Axes.ZERO, Axes.ZERO);
    public static final int OFFSET_LIMIT = 256, ROTATION_LIMIT = 180;

    public record Axes(int x, int y, int z) {
        public static final Axes ZERO = new Axes(0, 0, 0);

        public int value(int axis) {
            return switch (axis) {
                case 0 -> x;
                case 1 -> y;
                case 2 -> z;
                default -> throw new IllegalArgumentException("Unknown axis " + axis);
            };
        }

        Axes step(int axis, int delta) {
            return new Axes(axis == 0 ? x + delta : x, axis == 1 ? y + delta : y, axis == 2 ? z + delta : z);
        }

        Axes clamp(int max) {
            return new Axes(Mth.clamp(x, -max, max), Mth.clamp(y, -max, max), Mth.clamp(z, -max, max));
        }
    }

    public PantographModelTransform {
        offset = offset.clamp(OFFSET_LIMIT);
        rotation = rotation.clamp(ROTATION_LIMIT);
    }

    /** A zero delta resets all three values in the selected row. */
    public PantographModelTransform adjust(boolean turn, int axis, int delta) {
        int largeStep = turn ? 15 : 16;
        if (axis < 0 || axis > 2 || (delta != 0 && delta != 1 && delta != -1 && delta != largeStep && delta != -largeStep))
            return this;
        Axes next = delta == 0 ? Axes.ZERO : (turn ? rotation : offset).step(axis, delta);
        return turn ? new PantographModelTransform(offset, next) : new PantographModelTransform(next, rotation);
    }

    public static PantographModelTransform read(CompoundTag tag) {
        if (tag == null) return IDENTITY;
        int[] a = tag.getIntArray(TAG);
        if (a.length != 6) return IDENTITY;
        return new PantographModelTransform(new Axes(a[0], a[1], a[2]), new Axes(a[3], a[4], a[5]));
    }

    public void write(CompoundTag tag) {
        if (equals(IDENTITY)) tag.remove(TAG);
        else tag.putIntArray(TAG, new int[]{offset.x, offset.y, offset.z, rotation.x, rotation.y, rotation.z});
    }
}

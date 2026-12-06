package com.crystaelix.simurail.addon;

/** OSP presets expressed in Simurail's joint-to-head units. */
public final class CouplerLengths {
    public static final float LONG = 15 / 16f;
    public static final float SHORT = 7 / 16f;
    public static final float EXTRA_LONG = 31 / 16f;
    public static final int CUSTOM = -1;

    private CouplerLengths() {}

    public static int mode(double length) {
        if (length == LONG) return 0;
        if (length == SHORT) return 1;
        if (length == EXTRA_LONG) return 2;
        return CUSTOM;
    }

    public static double selected(double current, int mode, boolean coupled) {
        if (coupled && (mode == 2 || current == EXTRA_LONG)) return current;
        return switch (mode) {
            case 0 -> LONG;
            case 1 -> SHORT;
            case 2 -> EXTRA_LONG;
            default -> current;
        };
    }
}

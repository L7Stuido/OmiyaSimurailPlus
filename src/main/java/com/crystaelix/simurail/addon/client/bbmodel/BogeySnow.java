package com.crystaelix.simurail.addon.client.bbmodel;

import java.lang.reflect.Method;
import java.util.regex.Pattern;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Opt-in snow on individual Blockbench elements. The workshop owns the live car state. */
record BogeySnow(float weight, float vertical) {
    private static final Pattern MARK = Pattern.compile("(?:[|]挂雪=([a-fA-F0-9]{2}))?[|]积灰雪=[a-fA-F0-9]{2}([a-fA-F0-9]{2})$");
    private static final Pattern DRY = Pattern.compile(
            "不积雪|无积雪|踏面|轮缘|热源|发热|加热|摩擦面|刹车盘|制动盘|玻璃|no[_ -]?snow|tread|flange|heater|hot[_ -]?surface|brake[_ -]?disc|glass",
            Pattern.CASE_INSENSITIVE);

    static BogeySnow parse(String name) {
        if (name == null || !name.contains("|积灰雪=")) return null;
        var match = MARK.matcher(name);
        if (!match.find() || DRY.matcher(name).find()) return null;
        float snow = Integer.parseInt(match.group(2), 16) / 255f;
        if (snow == 0) return null;
        float cling = match.group(1) == null ? 0 : Integer.parseInt(match.group(1), 16) / 255f;
        return new BogeySnow(snow, cling);
    }

    float coverage(float up, float edge) {
        if (up <= -.35f) return 0;
        float side = (.22f + .53f * vertical) * (.64f + .36f * edge);
        float exposure = up < 0 ? side * (1 + up / .35f) : side + (1 - side) * Math.min(1, up * 1.4f);
        return weight * exposure;
    }

    private static final class Workshop {
        static final Method SNOW = find();
        static Method find() {
            try {
                return Class.forName("jp.omiyalab.trainlighting.vehicle.BogeyWeather")
                        .getMethod("snow", BlockEntity.class);
            } catch (ReflectiveOperationException | LinkageError absent) {
                return null;
            }
        }
    }

    static float amount(BlockEntity bogey) {
        if (bogey == null || bogey.isRemoved() || bogey.getLevel() == null || !bogey.getLevel().isClientSide()
                || Workshop.SNOW == null) return 0;
        try {
            float value = (float) Workshop.SNOW.invoke(null, bogey);
            return Float.isFinite(value) ? Math.clamp(value, 0f, 1f) : 0;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            return 0;
        }
    }
}

package com.crystaelix.simurail.addon;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.joml.Vector3d;

import com.crystaelix.simurail.api.bogey.BogeyType;
import com.crystaelix.simurail.api.bogey.menu.BogeyDataNumericOption;
import com.crystaelix.simurail.api.bogey.menu.BogeyDataSelectionOption;
import com.crystaelix.simurail.api.bogey.menu.BogeyDataOptionValue;
import com.crystaelix.simurail.api.bogey.menu.BogeyEntry;
import com.crystaelix.simurail.api.bogey.menu.BogeyEntryCategory;
import com.crystaelix.simurail.api.bogey.menu.BogeyMenuManager;
import com.crystaelix.simurail.api.bogey.menu.BogeyMenuSelection;
import com.crystaelix.simurail.api.bogey.menu.BogeyParentCategory;
import com.simibubi.create.AllBogeyStyles;
import com.simibubi.create.content.trains.bogey.BogeySizes;
import com.simibubi.create.content.trains.bogey.BogeyStyle;
import com.simibubi.create.content.trains.track.TrackMaterial.TrackType;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/**
 * 注册自由标准/中型与完全自由转向架；外观参数写在 BogeySubtype.extra。
 * Register free standard/medium and fully-free bogies; appearance lives in BogeySubtype.extra.
 */
public final class FreeBogeyCompat {
    public static final String AXLE_COUNT = "free_axle_count";
    public static final String AXLE_SPACING = "free_axle_spacing";
    public static final String AXLE_OFFSET_X = "free_axle_offset_x";
    public static final String AXLE_OFFSET_Y = "free_axle_offset_y";
    public static final String AXLE_OFFSET_Z = "free_axle_offset_z";
    public static final String PIVOT_X = "free_pivot_x";
    public static final String PIVOT_Y = "free_pivot_y";
    public static final String PIVOT_Z = "free_pivot_z";
    public static final String MODEL_ID = "bbmodel_id";
    public static final String MODEL_X = "bbmodel_x";
    public static final String MODEL_Y = "bbmodel_y";
    public static final String MODEL_Z = "bbmodel_z";
    public static final String MODEL_RX = "bbmodel_rx";
    public static final String MODEL_RY = "bbmodel_ry";
    public static final String MODEL_RZ = "bbmodel_rz";
    public static final String SHOW_AXLES = "free_show_axles";
    public static final String HIDE_BASE = "free_hide_base";
    public static final String ANIMATED = "free_animated";
    public static final String GAUGE = "free_gauge";
    public static final String ANIM_RATE = "bbmodel_rate";
    public static final String ANIM_REVS = "bbmodel_wheel_rev";
    public static final String ANIM_NAME = "bbmodel_anim";
    public static final String ANIM_INVERT = "bbmodel_invert";
    public static final int GAUGE_STANDARD = 0;
    public static final int GAUGE_NARROW = 1;

    private static final int PIVOT_MIN = -256;
    private static final int PIVOT_MAX = 256;

    private static BogeyParentCategory freeCategory;
    private static BogeyEntryCategory standardCategory;
    private static BogeyEntryCategory mediumCategory;
    private static BogeyEntryCategory animatedCategory;
    private static BogeyEntry standardEntry;
    private static BogeyEntry mediumEntry;
    private static BogeyEntry animatedStandardEntry;
    private static BogeyEntry animatedNarrowEntry;

    private FreeBogeyCompat() {}

    public static void register() {
        if(freeCategory != null) {
            return;
        }
        BogeyStyle smallStyle = optionalRailwaysStyle("SINGLEAXLE", AllBogeyStyles.STANDARD);
        BogeyStyle mediumStyle = optionalRailwaysStyle("MEDIUM_SINGLE_WHEEL", AllBogeyStyles.STANDARD);
        BogeyStyle narrowStyle = optionalRailwaysStyle("NARROW_DEFAULT", smallStyle);
        BogeyType small = new BogeyType(smallStyle, BogeySizes.SMALL);
        BogeyType medium = new BogeyType(mediumStyle, BogeySizes.SMALL);
        BogeyType animatedStandard = new BogeyType(smallStyle, BogeySizes.SMALL);
        BogeyType animatedNarrow = new BogeyType(narrowStyle, BogeySizes.SMALL);
        BogeyDataNumericOption count = numeric("axle_count", 1, 5, 1, 2);
        BogeyDataNumericOption spacing = numeric("axle_spacing", 1, 256, 1, 16);
        List<com.crystaelix.simurail.api.bogey.menu.BogeyDataOption<?>> axles = List.of(
                count, spacing, axleOffsetX(), axleOffsetY(), axleOffsetZ());
        List<com.crystaelix.simurail.api.bogey.menu.BogeyDataOption<?>> shared = List.of(
                pivotX(), pivotY(), pivotZ(), modelX(), modelY(), modelZ(), modelRx(), modelRy(), modelRz());
        List<com.crystaelix.simurail.api.bogey.menu.BogeyDataOption<?>> stock = concat(axles, shared);
        List<com.crystaelix.simurail.api.bogey.menu.BogeyDataOption<?>> animatedStandardOptions = concat(
                concat(axles, shared), List.of(animRate(GAUGE_STANDARD), animRevs(), animInvert()));
        List<com.crystaelix.simurail.api.bogey.menu.BogeyDataOption<?>> animatedNarrowOptions = concat(
                concat(axles, shared), List.of(animRate(GAUGE_NARROW), animRevs(), animInvert()));
        BogeyEntry smallEntry = new BogeyEntry(SimurailBrakeWeakener.id("free/small"),
                Component.translatable("simurail_bogey_entry.simurail_brake_weakener.free_small"), small, stock);
        BogeyEntry mediumEntry = new BogeyEntry(SimurailBrakeWeakener.id("free/medium"),
                Component.translatable("simurail_bogey_entry.simurail_brake_weakener.free_medium"), medium, stock);
        BogeyEntry animatedStandardMenu = new BogeyEntry(SimurailBrakeWeakener.id("free/animated_standard"),
                Component.translatable("simurail_bogey_entry.simurail_brake_weakener.free_animated_standard"),
                animatedStandard, animatedStandardOptions);
        BogeyEntry animatedNarrowMenu = new BogeyEntry(SimurailBrakeWeakener.id("free/animated_narrow"),
                Component.translatable("simurail_bogey_entry.simurail_brake_weakener.free_animated_narrow"),
                animatedNarrow, animatedNarrowOptions);
        BogeyEntryCategory standard = new BogeyEntryCategory(
                Component.translatable("simurail_bogey_category.simurail_brake_weakener.standard"), List.of(smallEntry));
        BogeyEntryCategory mediumCategory = new BogeyEntryCategory(
                Component.translatable("simurail_bogey_category.simurail_brake_weakener.medium"), List.of(mediumEntry));
        BogeyEntryCategory animated = new BogeyEntryCategory(
                Component.translatable("simurail_bogey_category.simurail_brake_weakener.animated"),
                List.of(animatedStandardMenu, animatedNarrowMenu));
        BogeyParentCategory category = new BogeyParentCategory(
                Component.translatable("simurail_bogey_category.simurail_brake_weakener.free"),
                List.of(standard, mediumCategory, animated));
        FreeBogeyCompat.freeCategory = category;
        FreeBogeyCompat.standardCategory = standard;
        FreeBogeyCompat.mediumCategory = mediumCategory;
        FreeBogeyCompat.animatedCategory = animated;
        FreeBogeyCompat.standardEntry = smallEntry;
        FreeBogeyCompat.mediumEntry = mediumEntry;
        FreeBogeyCompat.animatedStandardEntry = animatedStandardMenu;
        FreeBogeyCompat.animatedNarrowEntry = animatedNarrowMenu;
        BogeyMenuManager.addBogeyCategory(category);
    }

    public static BogeyMenuSelection findSelection(BogeyType type, CompoundTag extra, boolean inverted) {
        if(type == null || extra == null || !isFree(extra)) return null;
        BogeyEntry entry;
        BogeyEntryCategory category;
        if(isAnimated(extra)) {
            if(gauge(extra) == GAUGE_NARROW && animatedNarrowEntry != null) {
                entry = animatedNarrowEntry;
                category = animatedCategory;
            }
            else if(animatedStandardEntry != null) {
                entry = animatedStandardEntry;
                category = animatedCategory;
            }
            else {
                return null;
            }
        }
        else if(standardEntry != null && standardEntry.type().equals(type)) {
            entry = standardEntry;
            category = standardCategory;
        }
        else if(mediumEntry != null && mediumEntry.type().equals(type)) {
            entry = mediumEntry;
            category = mediumCategory;
        }
        else {
            return null;
        }
		if(freeCategory == null || category == null || inverted && !entry.containsInvertible()) return null;
        List<BogeyDataOptionValue<?>> values = entry.options().stream()
                .<BogeyDataOptionValue<?>>map(option -> option.readToValue(extra)).toList();
        return new BogeyMenuSelection(List.of(freeCategory, category), Optional.of(entry), values);
    }

    private static BogeyStyle optionalRailwaysStyle(String fieldName, BogeyStyle fallback) {
        try {
            Class<?> styles = Class.forName("com.railwayteam.railways.registry.CRBogeyStyles");
            Object value = styles.getField(fieldName).get(null);
            return value instanceof BogeyStyle style ? style : fallback;
        }
        catch(ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return fallback;
        }
    }

    private static BogeyDataNumericOption axleOffsetX() { return numeric("axle_offset_x", PIVOT_MIN, PIVOT_MAX, 1, 0); }
    private static BogeyDataNumericOption axleOffsetY() { return numeric("axle_offset_y", PIVOT_MIN, PIVOT_MAX, 1, 0); }
    private static BogeyDataNumericOption axleOffsetZ() { return numeric("axle_offset_z", PIVOT_MIN, PIVOT_MAX, 1, 0); }
    private static BogeyDataNumericOption pivotX() { return numeric("pivot_x", PIVOT_MIN, PIVOT_MAX, 1, 0); }
    private static BogeyDataNumericOption pivotY() { return numeric("pivot_y", PIVOT_MIN, PIVOT_MAX, 1, 0); }
    private static BogeyDataNumericOption pivotZ() { return numeric("pivot_z", PIVOT_MIN, PIVOT_MAX, 1, 0); }
    private static BogeyDataNumericOption modelX() { return numeric("model_x", -256, 256, 1, 0); }
    private static BogeyDataNumericOption modelY() { return numeric("model_y", -256, 256, 1, 0); }
    private static BogeyDataNumericOption modelZ() { return numeric("model_z", -256, 256, 1, 0); }
    private static BogeyDataNumericOption modelRx() { return numeric("model_rx", -180, 180, 1, 0); }
    private static BogeyDataNumericOption modelRy() { return numeric("model_ry", -180, 180, 1, 0); }
    private static BogeyDataNumericOption modelRz() { return numeric("model_rz", -180, 180, 1, 0); }

    private static BogeyDataNumericOption animRate(int gauge) {
        BogeyDataNumericOption option = new BogeyDataNumericOption(
                Component.translatable("simurail_brake_weakener.gui.free.anim_rate"))
                .range(1, 400).step(1).shiftStep(4).defaultValue(100);
        option.codec((tag, value) -> {
            tag.putInt(ANIM_RATE, value);
            tag.putInt(ANIMATED, 1);
            tag.putInt(GAUGE, gauge);
        }, tag -> tag.contains(ANIM_RATE) ? Math.clamp(tag.getInt(ANIM_RATE), 1, 400) : 100);
        return option;
    }

    private static BogeyDataNumericOption animRevs() {
        return numeric("anim_revs", 1, 16, 1, 1);
    }

    private static BogeyDataSelectionOption animInvert() {
        BogeyDataSelectionOption option = new BogeyDataSelectionOption(
                Component.translatable("simurail_brake_weakener.gui.free.anim_invert"))
                .options(List.of(
                        Component.translatable("simurail_brake_weakener.gui.free.anim_invert.forward"),
                        Component.translatable("simurail_brake_weakener.gui.free.anim_invert.reverse")))
                .defaultValue(0);
        option.codec((tag, value) -> tag.putInt(ANIM_INVERT, value == null ? 0 : Math.clamp(value, 0, 1)),
                tag -> tag.contains(ANIM_INVERT) ? Math.clamp(tag.getInt(ANIM_INVERT), 0, 1) : 0);
        return option;
    }

    private static List<com.crystaelix.simurail.api.bogey.menu.BogeyDataOption<?>> concat(
            List<com.crystaelix.simurail.api.bogey.menu.BogeyDataOption<?>> a,
            List<com.crystaelix.simurail.api.bogey.menu.BogeyDataOption<?>> b) {
        return java.util.stream.Stream.concat(a.stream(), b.stream()).toList();
    }

    private static BogeyDataNumericOption numeric(String name, int min, int max, int step, int def) {
        String key = switch (name) {
            case "axle_count" -> AXLE_COUNT;
            case "axle_spacing" -> AXLE_SPACING;
            case "axle_offset_x" -> AXLE_OFFSET_X;
            case "axle_offset_y" -> AXLE_OFFSET_Y;
            case "axle_offset_z" -> AXLE_OFFSET_Z;
            case "pivot_x" -> PIVOT_X;
            case "pivot_y" -> PIVOT_Y;
            case "pivot_z" -> PIVOT_Z;
            case "model_x" -> MODEL_X;
            case "model_y" -> MODEL_Y;
            case "model_z" -> MODEL_Z;
            case "model_rx" -> MODEL_RX;
            case "model_ry" -> MODEL_RY;
            case "anim_revs" -> ANIM_REVS;
            default -> MODEL_RZ;
        };
		BogeyDataNumericOption option = new BogeyDataNumericOption(
				Component.translatable("simurail_brake_weakener.gui.free." + name))
				.range(min, max).step(step).shiftStep(step * 4).defaultValue(def);
		option.codec((tag, value) -> tag.putInt(key, value),
				tag -> tag.contains(key) ? Math.clamp(tag.getInt(key), min, max) : def);
        return option;
    }

    public static int axleCount(CompoundTag tag) {
        int count = tag == null ? 0 : tag.getInt(AXLE_COUNT);
        return count < 1 ? 2 : Math.min(count, 5);
    }

    public static float axleSpacing(CompoundTag tag, double fallback) {
        int raw = tag != null && tag.contains(AXLE_SPACING) ? tag.getInt(AXLE_SPACING)
                : Math.round((float) fallback * 16);
        return Math.clamp(raw, 1, 256) / 16f;
    }

    public static float axleOffset(CompoundTag tag, String key) {
        int raw = tag != null && tag.contains(key) ? tag.getInt(key) : 0;
        return Math.clamp(raw, PIVOT_MIN, PIVOT_MAX) / 16f;
    }

    public static float axleAlong(CompoundTag tag, int index) {
        int count = axleCount(tag);
        float spacing = axleSpacing(tag, 1);
        float center = (count - 1) * spacing * 0.5f;
        return axleOffset(tag, AXLE_OFFSET_Z) + index * spacing - center;
    }

    public static double[] axlePositions(CompoundTag tag) {
        int count = axleCount(tag);
        double[] positions = new double[count];
        for(int i = 0; i < count; i++) {
            positions[i] = axleAlong(tag, i);
        }
        return positions;
    }

    public static float pivotOffset(CompoundTag tag, String key) {
        int raw = tag != null && tag.contains(key) ? tag.getInt(key) : 0;
        return Math.clamp(raw, PIVOT_MIN, PIVOT_MAX) / 16f;
    }

    public static Vector3d rotationCenter(CompoundTag tag, Vector3d dest) {
        return dest.set(pivotOffset(tag, PIVOT_X), pivotOffset(tag, PIVOT_Y), pivotOffset(tag, PIVOT_Z));
    }

    public static boolean hasRotationCenter(CompoundTag tag) {
        return tag != null && (tag.contains(PIVOT_X) || tag.contains(PIVOT_Y) || tag.contains(PIVOT_Z))
                && (tag.getInt(PIVOT_X) != 0 || tag.getInt(PIVOT_Y) != 0 || tag.getInt(PIVOT_Z) != 0);
    }

    public static boolean isFree(CompoundTag tag) {
        return tag != null && (tag.contains(AXLE_COUNT) || tag.contains(ANIMATED));
    }

    public static boolean isAnimated(CompoundTag tag) {
        return tag != null && tag.getInt(ANIMATED) != 0;
    }

    public static boolean isAnimatedEntry(BogeyEntry entry) {
        return entry != null && SimurailBrakeWeakener.MOD_ID.equals(entry.id().getNamespace())
                && entry.id().getPath().startsWith("free/animated");
    }

    public static int gauge(CompoundTag tag) {
        return tag != null && tag.getInt(GAUGE) == GAUGE_NARROW ? GAUGE_NARROW : GAUGE_STANDARD;
    }

    public static int animationRate(CompoundTag tag) {
        if(tag == null || !tag.contains(ANIM_RATE)) return 100;
        return Math.clamp(tag.getInt(ANIM_RATE), 1, 400);
    }

    public static int animationRevs(CompoundTag tag) {
        int raw = tag != null && tag.contains(ANIM_REVS) ? tag.getInt(ANIM_REVS) : 1;
        return Math.clamp(raw, 1, 16);
    }

    public static String animationName(CompoundTag tag) {
        return tag == null ? "" : tag.getString(ANIM_NAME).trim();
    }

    public static boolean animationInverted(CompoundTag tag) {
        return tag != null && tag.getInt(ANIM_INVERT) != 0;
    }

    public static Set<TrackType> trackTypes(CompoundTag tag) {
        if(!isAnimated(tag)) return null;
        return gauge(tag) == GAUGE_NARROW ? narrowTracks() : Set.of(TrackType.STANDARD);
    }

    private static Set<TrackType> narrowTracks() {
        try {
            Class<?> types = Class.forName("com.railwayteam.railways.registry.CRTrackMaterials$CRTrackType");
            Object value = types.getField("NARROW_GAUGE").get(null);
            if(value instanceof TrackType track) return Set.of(track);
        }
        catch(ReflectiveOperationException | LinkageError | RuntimeException ignored) { }
        return Set.of(TrackType.STANDARD);
    }

    public static boolean hasImportedModel(CompoundTag tag) {
        return tag != null && tag.contains(MODEL_ID) && !tag.getString(MODEL_ID).isBlank();
    }

    public static boolean showAxles(CompoundTag tag) {
        return tag != null && tag.getBoolean(SHOW_AXLES);
    }

    public static boolean hideBase(CompoundTag tag) {
        return tag != null && tag.getBoolean(HIDE_BASE);
    }

    public static boolean isFreeEntry(BogeyEntry entry) {
        return entry != null
                && SimurailBrakeWeakener.MOD_ID.equals(entry.id().getNamespace())
                && entry.id().getPath().startsWith("free/");
    }
}

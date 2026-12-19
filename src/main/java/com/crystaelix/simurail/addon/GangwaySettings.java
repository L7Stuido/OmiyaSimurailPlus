package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.addon.bbmodel.BbModelPackages;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.phys.Vec3;

/** Offsets and the bound hook are relative to the floor block in the carriage frame. */
public record GangwaySettings(String model, Vec3 offset, BlockPos hook, boolean automatic) {
    public static final GangwaySettings DEFAULT = new GangwaySettings("", Vec3.ZERO, BlockPos.ZERO, true);
    public static final int SEARCH = 8;
    public static final String MODEL = "OmiyaGangwayModel";

    public GangwaySettings {
        if (!BbModelPackages.isId(model)) model = "";
        offset = new Vec3(GangwayFrameOffset.clamp(offset.x), GangwayFrameOffset.clamp(offset.y),
                GangwayFrameOffset.clamp(offset.z));
        hook = inRange(hook) ? hook.immutable() : BlockPos.ZERO;
    }

    public static boolean inRange(BlockPos delta) {
        return delta.distSqr(BlockPos.ZERO) <= SEARCH * SEARCH;
    }

    public GangwaySettings withHook(BlockPos delta) {
        return new GangwaySettings(model, offset, delta, automatic);
    }

    public void write(CompoundTag tag) {
        tag.putString(MODEL, model);
        tag.put("OmiyaGangwayHook", NbtUtils.writeBlockPos(hook));
        tag.putBoolean("OmiyaGangwayManual", !automatic);
        tag.putDouble("OmiyaGangwayX", offset.x);
        tag.putDouble("OmiyaGangwayY", offset.y);
        tag.putDouble("OmiyaGangwayZ", offset.z);
    }

    public static GangwaySettings read(CompoundTag tag) {
        return new GangwaySettings(tag.getString(MODEL), new Vec3(tag.getDouble("OmiyaGangwayX"),
                tag.getDouble("OmiyaGangwayY"), tag.getDouble("OmiyaGangwayZ")),
                NbtUtils.readBlockPos(tag, "OmiyaGangwayHook").orElse(BlockPos.ZERO),
                !tag.getBoolean("OmiyaGangwayManual"));
    }
}

package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.addon.bbmodel.BbModelPackages;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Per-coupler skin and contact equipment. Model translation uses block-local axes. */
public record CouplerEquipment(String model, String animation, double x, double y, double z, boolean electric) {
    public static final CouplerEquipment DEFAULT = new CouplerEquipment("", "", 0, 0, 0, false);
    public static final String TAG = "OmiyaCouplerEquipment";
    public static final StreamCodec<ByteBuf, CouplerEquipment> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(128), CouplerEquipment::model, ByteBufCodecs.stringUtf8(128), CouplerEquipment::animation,
            ByteBufCodecs.DOUBLE, CouplerEquipment::x, ByteBufCodecs.DOUBLE, CouplerEquipment::y,
            ByteBufCodecs.DOUBLE, CouplerEquipment::z, ByteBufCodecs.BOOL, CouplerEquipment::electric, CouplerEquipment::new);
    public CouplerEquipment {
        if (!BbModelPackages.isId(model)) model = "";
        if (animation.length() > 128 || model.isEmpty()) animation = "";
        x = AutomaticCouplerOffset.clamp(x);
        y = AutomaticCouplerOffset.clamp(y);
        z = AutomaticCouplerOffset.clamp(z);
    }
    public void write(CompoundTag tag) {
        var data = new CompoundTag();
        data.putString("model", model);
        data.putString("animation", animation);
        data.putDouble("x", x);
        data.putDouble("y", y);
        data.putDouble("z", z);
        data.putBoolean("electric", electric);
        tag.put(TAG, data);
    }
    public static CouplerEquipment read(CompoundTag tag) {
        var d = tag.getCompound(TAG);
        return new CouplerEquipment(d.getString("model"), d.getString("animation"), d.getDouble("x"),
                d.getDouble("y"), d.getDouble("z"), d.getBoolean("electric"));
    }
}

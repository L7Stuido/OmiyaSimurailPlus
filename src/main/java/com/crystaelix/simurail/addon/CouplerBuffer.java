package com.crystaelix.simurail.addon;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Per-end buffer settings, in mm, hundredths of a Hz and damping percent. */
public record CouplerBuffer(int travel, int frequency, int damping) {
    public static final CouplerBuffer NATIVE = new CouplerBuffer(0, 240, 70);
    private static final String KEY = "OmiyaBuffer";

    public CouplerBuffer {
        travel = travel <= 0 ? 0 : Math.clamp(travel, 20, 200);
        frequency = Math.clamp(frequency, 100, 600);
        damping = Math.clamp(damping, 20, 150);
    }

    public static CouplerBuffer read(CompoundTag tag) {
        CompoundTag buffer = tag.getCompound(KEY);
        if (buffer.getInt("travel") <= 0) return NATIVE;
        return new CouplerBuffer(buffer.getInt("travel"),
                buffer.contains("frequency", Tag.TAG_ANY_NUMERIC) ? buffer.getInt("frequency") : 240,
                buffer.contains("damping", Tag.TAG_ANY_NUMERIC) ? buffer.getInt("damping") : 70);
    }

    public void write(CompoundTag tag) {
        if (travel == 0) {
            tag.remove(KEY);
            return;
        }
        CompoundTag buffer = new CompoundTag();
        buffer.putInt("travel", travel);
        buffer.putInt("frequency", frequency);
        buffer.putInt("damping", damping);
        tag.put(KEY, buffer);
    }

    // The joint may be owned by either end after a reload.
    public CouplerBuffer paired(CouplerBuffer other) {
        if (travel == 0) return other;
        if (other.travel == 0 || equals(other)) return this;
        return new CouplerBuffer(Math.min(travel, other.travel), (frequency + other.frequency) / 2,
                (damping + other.damping) / 2);
    }
}

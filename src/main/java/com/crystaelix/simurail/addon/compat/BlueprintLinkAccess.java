package com.crystaelix.simurail.addon.compat;
import net.minecraft.nbt.CompoundTag;
/** Reapply only references after all pasted block entities have loaded. */
public interface BlueprintLinkAccess {
    void simurail$restoreBlueprintLinks(CompoundTag tag);
}

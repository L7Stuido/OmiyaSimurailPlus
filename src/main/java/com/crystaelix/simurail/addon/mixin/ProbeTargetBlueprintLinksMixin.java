package com.crystaelix.simurail.addon.mixin;

import java.util.UUID;
import com.crystaelix.simurail.addon.compat.*;
import com.crystaelix.simurail.content.probe_reader.ProbeReaderBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.*;

@Mixin(ProbeReaderBlockEntity.class)
public abstract class ProbeTargetBlueprintLinksMixin implements BlueprintLinkAccess {
    @Shadow private BlockPos targetPos;
    @Shadow private UUID targetSubLevelID;
    @Override public void simurail$restoreBlueprintLinks(CompoundTag tag) {
        targetPos = BlueprintLinkNbt.pos(tag, "target_pos");
        targetSubLevelID = BlueprintLinkNbt.id(tag, "target_id");
    }
}

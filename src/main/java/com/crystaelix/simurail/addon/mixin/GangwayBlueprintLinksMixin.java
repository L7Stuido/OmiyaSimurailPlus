package com.crystaelix.simurail.addon.mixin;
import java.util.UUID;
import com.crystaelix.simurail.addon.compat.*;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.*;
@Mixin(GangwayFrameBlockEntity.class)
public abstract class GangwayBlueprintLinksMixin implements BlueprintLinkAccess {
    @Shadow protected BlockPos gangwayPartnerPos;
    @Shadow protected UUID gangwayPartnerSubLevelID;
    @Override public void simurail$restoreBlueprintLinks(CompoundTag tag) {
        gangwayPartnerPos = BlueprintLinkNbt.pos(tag, "gangway_partner");
        gangwayPartnerSubLevelID = BlueprintLinkNbt.id(tag, "gangway_partner_id");
    }
}

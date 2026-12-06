package com.crystaelix.simurail.addon.mixin;

import java.util.UUID;
import com.crystaelix.simurail.addon.compat.*;
import com.crystaelix.simurail.content.automatic_coupler.copycat.CopycatAutomaticCouplerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.*;

// Copycat couplers have a different superclass; keep a separate Mixin so Loom
// resolves each shadow against one concrete owner.
@Mixin(CopycatAutomaticCouplerBlockEntity.class)
public abstract class CopycatCouplerBlueprintLinksMixin implements BlueprintLinkAccess {
    @Shadow protected BlockPos partnerPos;
    @Shadow protected UUID partnerSubLevelID;
    @Shadow protected BlockPos gangwayPartnerPos;
    @Shadow protected UUID gangwayPartnerSubLevelID;
    @Shadow protected BlockPos connectedPos;
    @Shadow protected boolean connectedFront;
    @Override public void simurail$restoreBlueprintLinks(CompoundTag tag) {
        partnerPos = BlueprintLinkNbt.pos(tag, "partner");
        partnerSubLevelID = BlueprintLinkNbt.id(tag, "partner_id");
        gangwayPartnerPos = BlueprintLinkNbt.pos(tag, "gangway_partner");
        gangwayPartnerSubLevelID = BlueprintLinkNbt.id(tag, "gangway_partner_id");
        BlockPos offset = BlueprintLinkNbt.pos(tag, "connected_offset");
        connectedPos = offset == null ? null : ((BlockEntity)(Object)this).getBlockPos().offset(offset);
        connectedFront = tag.getBoolean("connected_front");
    }
}

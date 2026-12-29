package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.content.SimurailCouplers;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCoupler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;

public interface KnuckleLatch {
    boolean simurail$validCouplerJoint();
    void simurail$clearDisconnectHold();
    java.util.UUID getCouplerPartnerSubLevelID();
    boolean simurail$tongueOpen();
    void simurail$tongueOpen(boolean open);
    float simurail$tonguePose(float partialTick);
    default BlockPos getPartner() {
        return ((AutomaticCoupler)this).getCouplerPartner();
    }

    static boolean ready(AutomaticCoupler end) {
        return end.getCouplerType()!=SimurailCouplers.KNUCKLE
                || end instanceof KnuckleLatch latch && latch.simurail$tongueOpen();
    }
    static void release(AutomaticCoupler end) {
        var latch=(KnuckleLatch)end;
        latch.simurail$tongueOpen(true);
        if (end instanceof AutomaticCouplerOffset o) o.simurail$inhibited(false);
        if (end.hasCouplerPartner()) end.removeCouplerPartner();
        end.removeCouplerJoint();
        var be=(BlockEntity)end;
        be.setChanged();
        be.getLevel().sendBlockUpdated(be.getBlockPos(),be.getBlockState(),be.getBlockState(),2);
    }
}

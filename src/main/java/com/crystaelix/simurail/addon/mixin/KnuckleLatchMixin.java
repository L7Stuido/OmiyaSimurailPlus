package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.KnuckleLatch;
import com.crystaelix.simurail.addon.CouplerLengths;
import com.crystaelix.simurail.content.SimurailCouplers;
import com.crystaelix.simurail.content.automatic_coupler.*;
import com.crystaelix.simurail.content.automatic_coupler.copycat.CopycatAutomaticCouplerBlockEntity;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({AutomaticCouplerBlockEntity.class, CopycatAutomaticCouplerBlockEntity.class})
public abstract class KnuckleLatchMixin implements KnuckleLatch {
    @Shadow(remap = false) protected dev.ryanhcode.sable.api.physics.constraint.GenericConstraintHandle joint;

    @Shadow(remap = false) protected boolean disconnectHold;

    @Override public void simurail$clearDisconnectHold() {
        disconnectHold = false;
    }

    @Override public boolean simurail$validCouplerJoint() {
        return joint != null && joint.isValid();
    }

    @Unique private boolean simurail$open;
    @Unique private long simurail$start = Long.MIN_VALUE;
    @Unique private float simurail$previous;
    public boolean simurail$tongueOpen() { return simurail$open; }
    public void simurail$tongueOpen(boolean value) {
        if (value==simurail$open) return;
        var be=(BlockEntity)(Object)this;
        if (be.getLevel()!=null && be.getLevel().isClientSide()) {
            simurail$previous=simurail$tonguePose(0);
            simurail$start=be.getLevel().getGameTime();
        }
        simurail$open=value;
    }
    public float simurail$tonguePose(float tick) {
        float goal=simurail$open?1:0;
        var level=((BlockEntity)(Object)this).getLevel();
        if (level==null || simurail$start==Long.MIN_VALUE) return goal;
        return Mth.lerp(Mth.clamp((level.getGameTime()-simurail$start+tick)/6f,0,1),simurail$previous,goal);
    }
    @Inject(method="findPartner",at=@At("HEAD"),cancellable=true)
    private void simurail$requireOpen(ServerSubLevel body, CallbackInfo ci) {
        if (!KnuckleLatch.ready((AutomaticCoupler)this)) ci.cancel();
    }
    @Inject(method="canCouplerConnect", at=@At("RETURN"), cancellable=true, require=1)
    private void simurail$requireOpenCandidate(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && !KnuckleLatch.ready((AutomaticCoupler)this)) cir.setReturnValue(false);
    }

    // The old extra-long preset measured 2 blocks to the outer face.
    @ModifyConstant(method={"read","readFromClipboard"}, constant=@Constant(floatValue=1.4375F), require=2, allow=2)
    private float simurail$legacyExtraLong(float upstreamLength) {
        return CouplerLengths.EXTRA_LONG;
    }

    @Inject(method="setCouplerPartner",at=@At("HEAD"),cancellable=true)
    private void simurail$checkBoth(BlockPos peer,CallbackInfo ci) {
        var self=(AutomaticCoupler)this;
        var be=(BlockEntity)(Object)this;
        // afterMove restores a saved connection whose jaws are already locked.
        if (peer==null) { ci.cancel(); return; }
        if (peer.equals(getPartner())) return;
        if (be.getLevel().getBlockEntity(peer) instanceof AutomaticCoupler other &&
                (!KnuckleLatch.ready(self) || !KnuckleLatch.ready(other) || self.isPowered() || other.isPowered())) ci.cancel();
    }
    @Inject(method="setCouplerPartnerReverse",at=@At("HEAD"),cancellable=true)
    private void simurail$checkReverse(BlockPos peer,CallbackInfo ci) {
        if (peer==null || peer.equals(getPartner())) return;
        var be=(BlockEntity)(Object)this;
        if (be.getLevel().getBlockEntity(peer) instanceof AutomaticCoupler other) {
            // The native initiator has already installed its forward half before calling us.
            if (other instanceof KnuckleLatch latch && be.getBlockPos().equals(latch.getPartner())) return;
            if (!KnuckleLatch.ready((AutomaticCoupler)this) || !KnuckleLatch.ready(other)) ci.cancel();
        }
    }
    @Inject(method={"setCouplerPartner","setCouplerPartnerReverse"},at=@At("RETURN"))
    private void simurail$lockJoined(BlockPos peer,CallbackInfo ci) {
        if (peer!=null && peer.equals(getPartner())) {
            simurail$tongueOpen(false);
            var be=(BlockEntity)(Object)this;
            be.setChanged();
            if (be.getLevel()!=null && !be.getLevel().isClientSide())
                be.getLevel().sendBlockUpdated(be.getBlockPos(),be.getBlockState(),be.getBlockState(),2);
        }
    }
    @Inject(method="setBlockState",at=@At("RETURN"))
    private void simurail$powerChanged(net.minecraft.world.level.block.state.BlockState state,CallbackInfo ci) {
        simurail$releaseIfPowered();
    }
    @Unique private void simurail$releaseIfPowered() {
        var be=(BlockEntity)(Object)this;
        var end=(AutomaticCoupler)this;
        if (be.getLevel()!=null && !be.getLevel().isClientSide() && end.getCouplerType()==SimurailCouplers.KNUCKLE
                && be.getBlockState().getOptionalValue(BlockStateProperties.POWERED).orElse(false)
                && (!simurail$open || end.hasCouplerPartner())) KnuckleLatch.release(end);
    }
    @Inject(method="tick",at=@At("HEAD"))
    private void simurail$poweredRelease(CallbackInfo ci) {
        var be=(BlockEntity)(Object)this;
        if (be instanceof CopycatAutomaticCouplerBlockEntity) com.crystaelix.simurail.addon.CouplerTargets.track(be);
        simurail$releaseIfPowered();
    }
    @Inject(method="read",at=@At("TAIL"))
    private void simurail$readJaw(CompoundTag tag, HolderLookup.Provider lookup,boolean packet,CallbackInfo ci) {
        simurail$tongueOpen(tag.getBoolean("OmiyaTongueOpen"));
    }
    @Inject(method="write",at=@At("TAIL"))
    private void simurail$writeJaw(CompoundTag tag,HolderLookup.Provider lookup,boolean packet,CallbackInfo ci) {
        tag.putBoolean("OmiyaTongueOpen",simurail$open);
    }
    @Inject(method="writeSafe",at=@At("TAIL"))
    private void simurail$safeJaw(CompoundTag tag,HolderLookup.Provider lookup,CallbackInfo ci) {
        tag.putBoolean("OmiyaTongueOpen",simurail$open);
    }
}

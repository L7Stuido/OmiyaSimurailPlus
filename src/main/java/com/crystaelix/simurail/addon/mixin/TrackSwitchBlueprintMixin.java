package com.crystaelix.simurail.addon.mixin;
import com.crystaelix.simurail.addon.compat.*;
import com.crystaelix.simurail.content.track_switch.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(TrackSwitchBlockEntity.class)
public abstract class TrackSwitchBlueprintMixin implements BlueprintSwitchState {
    @Unique private int simurail$pendingSwitchState = -1;
    @Override public int simurail$blueprintSwitchState() {
        if (simurail$pendingSwitchState >= 0) return simurail$pendingSwitchState;
        TrackSwitch sw = ((TrackSwitchBlockEntity)(Object)this).getTrackSwitch();
        return sw == null ? 0 : ((TrackSwitchStateAccessor)sw).simurail$getState().ordinal();
    }
    @Inject(method = "read", at = @At("TAIL"), require = 1)
    private void simurail$loadSwitchState(CompoundTag tag, HolderLookup.Provider registries, boolean packet, CallbackInfo ci) {
        if (!packet) simurail$pendingSwitchState = tag.contains(BlueprintLinkNbt.SWITCH_STATE, Tag.TAG_INT)
                ? Math.clamp(tag.getInt(BlueprintLinkNbt.SWITCH_STATE), 0, TrackSwitchState.values().length - 1) : -1;
    }
    @Inject(method = "write", at = @At("TAIL"), require = 1)
    private void simurail$savePendingState(CompoundTag tag, HolderLookup.Provider registries, boolean packet, CallbackInfo ci) {
        if (!packet && simurail$pendingSwitchState >= 0) tag.putInt(BlueprintLinkNbt.SWITCH_STATE, simurail$pendingSwitchState);
    }
    @Inject(method = "tick", at = @At("TAIL"), require = 1)
    private void simurail$restoreSwitchState(CallbackInfo ci) {
        TrackSwitchBlockEntity self = (TrackSwitchBlockEntity)(Object)this;
        if (self.getLevel() == null || self.getLevel().isClientSide() || simurail$pendingSwitchState < 0) return;
        TrackSwitch sw = self.getTrackSwitch();
        if (sw == null || !sw.isActive() || !((TrackSwitchStateAccessor)sw).simurail$isInitialized()) return;
        TrackSwitchState desired = TrackSwitchState.values()[simurail$pendingSwitchState];
        boolean exitReady = switch (desired) {
            case STRAIGHT -> self.hasStraightExit();
            case LEFT -> self.hasLeftExit();
            case RIGHT -> self.hasRightExit();
        };
        if (!exitReady) return;
        sw.trySetState(desired);
        if (((TrackSwitchStateAccessor)sw).simurail$getState() != desired) return;
        simurail$pendingSwitchState = -1;
        self.setChanged();
        self.sendData();
    }
}

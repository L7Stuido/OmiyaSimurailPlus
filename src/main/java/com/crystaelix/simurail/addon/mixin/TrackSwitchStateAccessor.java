package com.crystaelix.simurail.addon.mixin;
import com.crystaelix.simurail.content.track_switch.TrackSwitch;
import com.crystaelix.simurail.content.track_switch.TrackSwitchState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(TrackSwitch.class)
public interface TrackSwitchStateAccessor {
    @Accessor("initialized") boolean simurail$isInitialized();
    @Accessor("state") TrackSwitchState simurail$getState();
}

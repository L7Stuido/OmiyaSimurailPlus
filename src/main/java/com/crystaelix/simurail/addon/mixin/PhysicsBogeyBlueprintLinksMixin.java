package com.crystaelix.simurail.addon.mixin;

import java.util.UUID;
import com.crystaelix.simurail.addon.compat.*;
import com.crystaelix.simurail.content.bogey.*;
import com.simibubi.create.compat.computercraft.AbstractComputerBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PhysicsBogeyBlockEntity.class)
public abstract class PhysicsBogeyBlueprintLinksMixin implements BlueprintLinkAccess {
    @Shadow protected BlockPos connectionFront;
    @Shadow protected BlockPos connectionBack;
    @Shadow protected UUID connectionFrontSubLevelID;
    @Shadow protected UUID connectionBackSubLevelID;
    @Shadow protected boolean connectionFrontToFront;
    @Shadow protected boolean connectionBackToFront;
    @Shadow protected PhysicsBogeyGroup group;
    @Shadow protected AbstractComputerBehaviour computerBehaviour;
    @Unique private final PendingBlueprintControls simurail$blueprintControls = new PendingBlueprintControls();

    @Override public void simurail$restoreBlueprintLinks(CompoundTag tag) {
        connectionFront = BlueprintLinkNbt.pos(tag, "connection_front");
        connectionBack = BlueprintLinkNbt.pos(tag, "connection_back");
        connectionFrontSubLevelID = BlueprintLinkNbt.id(tag, "connection_front_id");
        connectionBackSubLevelID = BlueprintLinkNbt.id(tag, "connection_back_id");
        connectionFrontToFront = tag.getBoolean("connection_front_front");
        connectionBackToFront = tag.getBoolean("connection_back_front");
        if (group != null) group.invalidate();
    }
    @Inject(method = "read", at = @At("TAIL"), require = 1)
    private void simurail$holdBlueprintControls(CompoundTag tag, HolderLookup.Provider registries, boolean packet, CallbackInfo ci) {
        if (!packet && simurail$blueprintControls.read(tag))
            ((PhysicsBogeyBlockEntity)(Object)this).getComputerOverrides().reset();
    }
    @Inject(method = "write", at = @At("TAIL"), require = 1)
    private void simurail$saveBlueprintControls(CompoundTag tag, HolderLookup.Provider registries, boolean packet, CallbackInfo ci) {
        if (!packet) simurail$blueprintControls.write(tag);
    }
    @Inject(method = "tick", at = @At("HEAD"), require = 1)
    private void simurail$restoreBlueprintControls(CallbackInfo ci) {
        PhysicsBogeyBlockEntity self = (PhysicsBogeyBlockEntity)(Object)this;
        if (self.getLevel() == null || self.getLevel().isClientSide()) return;
        var controls = self.getComputerOverrides();
        if (simurail$blueprintControls.restore(computerBehaviour.hasAttachedComputer(), controls.hasOverrides(), tag -> {
            if (tag.contains("brake_strength")) controls.setBrakeStrength(tag.getFloat("brake_strength"));
            if (tag.contains("steer_value")) controls.setSteerValue(tag.getFloat("steer_value"));
            if (tag.contains("stress_multiplier")) controls.setStressMultiplier(tag.getFloat("stress_multiplier"));
        })) self.setChanged();
    }
}

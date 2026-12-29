package com.crystaelix.simurail.addon.mixin;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.UUID;
import jp.omiyalab.osp.api.PlacementRails;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only the DP placement object sees the new body before its first Sable physics step. */
@Pseudo
@Mixin(targets = "com.shanhaii.omiyadashpanels.consist.ConsistService$Placement", remap = false)
public abstract class ConsistPlacementMixin {
    @Shadow @Final ServerLevel level;
    @Shadow @Final List<UUID> bodies;
    @Shadow @Final JsonObject status;
    @Unique private PlacementRails omiya$rails;

    @Inject(method = "placeNext", at = @At("RETURN"), require = 1)
    private void omiya$beforeFirstStep(CallbackInfo ci) {
        if (omiya$rails == null) omiya$rails = new PlacementRails(level, status.getAsJsonObject("spec"));
        omiya$rails.register(bodies.getLast(), bodies.size());
    }

    @Inject(method = "advance", at = @At(value = "INVOKE",
            target = "Lcom/shanhaii/omiyadashpanels/consist/PlacementGuard;recheck()V", ordinal = 0), require = 1)
    private void omiya$beforeCommit(CallbackInfo ci) {
        omiya$rails.verify();
    }

    @Inject(method = "abort", at = @At("HEAD"), require = 1)
    private void omiya$discard(CallbackInfo ci) {
        if (omiya$rails != null) omiya$rails.clear();
    }
}

package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.SmokeEmitterBlockEntity;
import com.crystaelix.simurail.addon.SmokeEmitterTransform;
import com.crystaelix.simurail.addon.compat.DriveBySableSmokeInput;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GameRenderer.class, priority = 1200)
public abstract class SmokeEmitterCablePickingMixin {
    @Inject(method = "pick(F)V", at = @At("TAIL"))
    private void simurail$pickEmitterCableFace(float partialTick, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || mc.getCameraEntity() != player
                || !DriveBySableSmokeInput.isCableTool(player.getMainHandItem())) return;

        Vec3 eye = Sable.HELPER.getEyePositionInterpolated(player, partialTick);
        double reach = player.blockInteractionRange();
        Vec3 end = eye.add(player.getViewVector(partialTick).scale(reach));
        double nearest = reach * reach;
        if (mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS) {
            nearest = Math.min(nearest, Sable.HELPER.distanceSquaredWithSubLevels(player.level(), eye, mc.hitResult.getLocation()));
        }

        for (var emitter : SmokeEmitterBlockEntity.loadedEmitters()) {
            if (emitter.getLevel() != player.level() || emitter.isRemoved()
                    || emitter.transform().equals(SmokeEmitterTransform.ZERO)) continue;

            var pose = Sable.HELPER.getContainingClient(emitter) instanceof ClientSubLevel body
                    ? body.renderPose(partialTick) : null;
            Vec3 from = pose == null ? eye : pose.transformPositionInverse(eye);
            Vec3 to = pose == null ? end : pose.transformPositionInverse(end);
            var pos = emitter.getBlockPos();
            var hit = emitter.transform().clip(pos, from, to);
            if (hit == null) continue;

            // Compare in world space, then give the cable the corresponding face
            // on its permanent mount so subsequent edits don't move the endpoint.
            Vec3 location = hit.getLocation();
            double distance = eye.distanceToSqr(pose == null ? location : pose.transformPosition(location));
            if (distance >= nearest) continue;
            nearest = distance;
            Vec3 faceCenter = pos.getCenter().relative(hit.getDirection(), .5);
            mc.hitResult = new BlockHitResult(faceCenter, hit.getDirection(), pos, hit.isInside());
            mc.crosshairPickEntity = null;
        }
    }
}

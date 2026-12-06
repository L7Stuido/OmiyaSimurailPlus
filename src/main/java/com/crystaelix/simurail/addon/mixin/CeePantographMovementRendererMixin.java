package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.client.bbmodel.CeePantographSkin;
import com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographBlock;
import com.simibubi.create.content.contraptions.behaviour.MovementContext;
import com.simibubi.create.content.contraptions.render.ContraptionMatrices;
import com.simibubi.create.foundation.virtualWorld.VirtualRenderWorld;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import com.crystaelix.simurail.addon.client.bbmodel.PantographScene;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographMovementBehaviour", remap = false)
public abstract class CeePantographMovementRendererMixin {
    @Inject(method = "renderInContraption", at = @At("HEAD"), cancellable = true, require = 1)
    private void simurail$renderMovingPantograph(MovementContext context, VirtualRenderWorld level,
            ContraptionMatrices matrices, MultiBufferSource buffers, CallbackInfo ci) {
        if (!PantographScene.custom(context.state)) return;
        float extension = PantographScene.extension(context, AnimationTickHolder.getPartialTicks());
        int light = LevelRenderer.getLightColor(level, context.localPos);
        if (context.position != null) {
            int worldLight = LevelRenderer.getLightColor(context.world, BlockPos.containing(context.position));
            light = LightTexture.pack(Math.max(LightTexture.block(light), LightTexture.block(worldLight)),
                    Math.max(LightTexture.sky(light), LightTexture.sky(worldLight)));
        }
        var pose = matrices.getViewProjection();
        pose.pushPose();
        try {
            pose.mulPose(matrices.getModel().last().pose());
            CeePantographSkin.render(context.state.getValue(PantographBlock.FACING), extension,
                    pose, buffers, light, OverlayTexture.NO_OVERLAY);
        } finally {
            pose.popPose();
        }
        ci.cancel();
    }
}

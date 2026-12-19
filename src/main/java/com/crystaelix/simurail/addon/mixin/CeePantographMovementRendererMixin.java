package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.PantographAppearance;
import net.minecraft.client.Minecraft;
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
import com.crystaelix.simurail.addon.compat.PantographEditorCompat;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Pseudo
@Mixin(targets = "com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographMovementBehaviour", remap = false)
public abstract class CeePantographMovementRendererMixin {
    @WrapMethod(method = "renderInContraption", require = 1)
    private void simurail$renderMovingPantograph(MovementContext context, VirtualRenderWorld level,
            ContraptionMatrices matrices, MultiBufferSource buffers, Operation<Void> original) {
        if (!PantographScene.selected(context.state)) {
            original.call(context, level, matrices, buffers);
            return;
        }
        float extension = PantographScene.extension(context, AnimationTickHolder.getPartialTicks());
        int light = LevelRenderer.getLightColor(level, context.localPos);
        if (context.position != null) {
            int worldLight = LevelRenderer.getLightColor(context.world, BlockPos.containing(context.position));
            light = LightTexture.pack(Math.max(LightTexture.block(light), LightTexture.block(worldLight)),
                    Math.max(LightTexture.sky(light), LightTexture.sky(worldLight)));
        }
        // Create applies the current actor's local position to getModel() inside its actor loop.
        var pose = new com.mojang.blaze3d.vertex.PoseStack();
        pose.mulPose(matrices.getViewProjection().last().pose());
        pose.mulPose(matrices.getModel().last().pose());
        var skin = PantographScene.skin(context);
        if (skin != null && skin.render(context.state.getValue(PantographBlock.FACING), extension, PantographScene.offset(context),
                PantographScene.transform(context), pose, buffers, light, OverlayTexture.NO_OVERLAY)) return;
        if (!PantographEditorCompat.AVAILABLE) {
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(context.state.setValue(PantographAppearance.CUSTOM, false),
                    pose, buffers, light, OverlayTexture.NO_OVERLAY);
        }
        original.call(context, level, matrices, buffers);
    }
}

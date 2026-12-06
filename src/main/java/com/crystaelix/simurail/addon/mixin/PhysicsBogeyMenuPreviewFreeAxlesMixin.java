package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.FreeBogeyCompat;
import com.crystaelix.simurail.addon.FreeBogeyRenderer;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlock;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyMenuScreen;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyOptions;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.trains.bogey.BogeySizes.BogeySize;
import com.simibubi.create.content.trains.bogey.BogeyStyle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 菜单预览绘制多轴、导入 mesh，以及虚拟轴红线。
 * Menu preview draws extra axles, imported meshes, and axle guide lines.
 */
@Mixin(PhysicsBogeyMenuScreen.class)
public abstract class PhysicsBogeyMenuPreviewFreeAxlesMixin {
    @Shadow @Final PhysicsBogeyOptions options;

    @ModifyArg(method = "renderPreview", at = @At(value = "INVOKE", target =
            "Lnet/createmod/catnip/render/CachedBuffers;block(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/createmod/catnip/render/SuperByteBuffer;"),
            require = 0)
    private BlockState simurail$hidePreviewBase(BlockState state) {
        if(state.getBlock() instanceof PhysicsBogeyBlock
                && options.type != null
                && FreeBogeyCompat.hideBase(options.type.extra())) {
            return Blocks.AIR.defaultBlockState();
        }
        return state;
    }

    @Redirect(method = "renderPreview", at = @At(value = "INVOKE", target =
            "Lcom/simibubi/create/content/trains/bogey/BogeyStyle;render(Lcom/simibubi/create/content/trains/bogey/BogeySizes$BogeySize;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IIFLnet/minecraft/nbt/CompoundTag;Z)V"), require = 0)
    private void simurail$renderFree(BogeyStyle style, BogeySize size, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, float wheelAngle, CompoundTag data, boolean upsideDown) {
        FreeBogeyRenderer.render(style, size, partialTick, pose, buffers, light, overlay, wheelAngle, data, upsideDown);
    }

    @Inject(method = "renderPreview", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endBatch()V",
            shift = At.Shift.AFTER), require = 0)
    private void simurail$renderAxleGuides(GuiGraphics graphics, float partialTicks, CallbackInfo ci) {
        if(options.type == null || !FreeBogeyCompat.isFree(options.type.extra())) return;
        RenderSystem.disableDepthTest();
        RenderSystem.lineWidth(2.5f);
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        FreeBogeyRenderer.renderAxlePreview(graphics.pose(), buffers, options.type.extra());
        buffers.endBatch();
        RenderSystem.lineWidth(1f);
        RenderSystem.enableDepthTest();
    }
}

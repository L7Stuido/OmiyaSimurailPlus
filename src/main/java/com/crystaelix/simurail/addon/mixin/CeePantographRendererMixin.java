package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.client.bbmodel.CeePantographSkin;
import com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographBlock;
import com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import com.crystaelix.simurail.addon.client.bbmodel.PantographScene;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographRenderer", remap = false)
public abstract class CeePantographRendererMixin {
    @Inject(method = "renderSafe(Lcom/george_vi/electroenergetics/content/railway_electrification/pantograph/PantographBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void simurail$renderPantograph(PantographBlockEntity be, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, CallbackInfo ci) {
        var state = be.getBlockState();
        if (!PantographScene.custom(state)) return;
        float extension = PantographScene.extension(be, partialTick);
        CeePantographSkin.render(state.getValue(PantographBlock.FACING), extension, pose, buffers, light, overlay);
        ci.cancel();
    }
}

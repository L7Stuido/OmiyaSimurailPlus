package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.PantographAppearance;
import net.minecraft.client.Minecraft;
import com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographBlock;
import com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import com.crystaelix.simurail.addon.client.bbmodel.PantographScene;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import com.crystaelix.simurail.addon.compat.PantographEditorCompat;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Pseudo
@Mixin(targets = "com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographRenderer", remap = false)
public abstract class CeePantographRendererMixin {
    @WrapMethod(method = "renderSafe(Lcom/george_vi/electroenergetics/content/railway_electrification/pantograph/PantographBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V", require = 1)
    private void simurail$renderPantograph(PantographBlockEntity be, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, Operation<Void> original) {
        var state = be.getBlockState();
        if (PantographScene.selected(state)) {
            var skin = PantographScene.skin(be);
            if (skin != null && skin.render(state.getValue(PantographBlock.FACING), PantographScene.extension(be, partialTick),
                    PantographScene.offset(be), PantographScene.transform(be), pose, buffers, light, overlay)) return;
            if (!PantographEditorCompat.AVAILABLE) {
                Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state.setValue(PantographAppearance.CUSTOM, false),
                        pose, buffers, light, overlay);
            }
        }
        // Dashpanels owns both its matrix push/pop and its native base inside this call.
        original.call(be, partialTick, pose, buffers, light, overlay);
    }
}

package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.PantographAppearance;
import com.crystaelix.simurail.addon.client.PantographModelControls;
import com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographBlock;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.shanhaii.omiyadashpanels.pantograph.client.PantographPositionScreen", remap = false)
public abstract class DashPanelsPantographScreenMixin extends AbstractContainerScreen<AbstractContainerMenu> {
    @Shadow public abstract BlockEntity target();
    @Unique private PantographModelControls simurail$controls;

    protected DashPanelsPantographScreenMixin(AbstractContainerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Inject(method = "init", at = @At("TAIL"), require = 1)
    private void simurail$addModels(CallbackInfo ci) {
        var be = target();
        simurail$controls = null;
        if (!(be instanceof PantographAppearance) || be.getBlockState().getValue(PantographBlock.DOUBLE)) return;
        // Recenter the existing panel and its buttons, retaining the free space used by the world handles.
        int newTop = Math.max(2, (height - imageHeight - PantographModelControls.HEIGHT) / 2);
        for (var child : children()) {
            if (child instanceof AbstractWidget widget) widget.setY(widget.getY() + newTop - topPos);
        }
        topPos = newTop;
        simurail$controls = new PantographModelControls(be.getBlockPos(), menu.containerId);
        simurail$controls.attach(leftPos + 6, topPos + imageHeight + 4, imageWidth - 12, this::addRenderableWidget);
    }

    @Inject(method = "renderBg", at = @At("TAIL"), require = 1)
    private void simurail$drawPanel(GuiGraphics graphics, float partial, int mouseX, int mouseY, CallbackInfo ci) {
        if (simurail$controls != null) {
            simurail$controls.sync();
            int y = topPos + imageHeight;
            graphics.fill(leftPos, y, leftPos + imageWidth, y + PantographModelControls.HEIGHT, 0xee202328);
        }
    }

    @Inject(method = "sorr$gizmoOverGui", at = @At("RETURN"), cancellable = true, require = 1)
    private void simurail$includePanel(double x, double y, CallbackInfoReturnable<Boolean> cir) {
        if (simurail$controls != null && x >= leftPos && x < leftPos + imageWidth
                && y >= topPos + imageHeight && y < topPos + imageHeight + PantographModelControls.HEIGHT)
            cir.setReturnValue(true);
    }
}

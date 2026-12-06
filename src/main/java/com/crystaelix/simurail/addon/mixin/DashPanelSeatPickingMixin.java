package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.client.DashPanelSeatPicking;
import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GameRenderer.class, priority = 1200)
public abstract class DashPanelSeatPickingMixin {
    @Invoker("pick")
    protected abstract HitResult simurail$pickObstacles(Entity entity, double blockRange, double entityRange, float partial);

    @Inject(method = "pick(F)V", at = @At("TAIL"), require = 1)
    private void simurail$preferModule(float partial, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || mc.getCameraEntity() != player || !(mc.hitResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || !(player.level().getBlockState(hit.getBlockPos()).getBlock() instanceof SeatBlock)
                || !ModList.get().isLoaded("dashpanels")) return;
        var panel = DashPanelSeatPicking.pick(player, partial,
                () -> simurail$pickObstacles(player, player.blockInteractionRange(), player.entityInteractionRange(), partial));
        if (panel != null) {
            mc.hitResult = panel;
            mc.crosshairPickEntity = null;
        }
    }
}

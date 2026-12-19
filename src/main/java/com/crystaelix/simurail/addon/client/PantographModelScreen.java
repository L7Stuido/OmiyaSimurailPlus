package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.PantographAppearance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class PantographModelScreen extends Screen {
    private static final String PREFIX = "simurail_brake_weakener.gui.pantograph.";
    private final PantographModelControls controls;

    private PantographModelScreen(BlockPos pos) {
        super(Component.translatable(PREFIX + "title"));
        controls = new PantographModelControls(pos, -1);
    }

    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isLocalPlayer() || !PantographAppearance.isWrenchEdit(event)) return;
        Minecraft.getInstance().setScreen(new PantographModelScreen(event.getPos()));
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    @Override protected void init() {
        int x = width / 2 - 100, y = controlsTop();
        controls.attach(x, y, 200, this::addRenderableWidget);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(x, y + PantographModelControls.HEIGHT, 200, 20).build());
    }

    private int controlsTop() {
        return (height - PantographModelControls.HEIGHT) / 2;
    }

    @Override public void render(GuiGraphics g, int x, int y, float tick) {
        controls.sync();
        super.render(g, x, y, tick);
        g.drawCenteredString(font, title, width / 2, controlsTop() - 18, 0xffffff);
    }

    @Override public boolean isPauseScreen() { return false; }
}

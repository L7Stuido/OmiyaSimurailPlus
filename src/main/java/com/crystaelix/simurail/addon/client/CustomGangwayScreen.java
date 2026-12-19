package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.*;
import com.crystaelix.simurail.addon.client.bbmodel.BbModelClientSync;
import com.crystaelix.simurail.addon.client.bbmodel.BbModelLibrary;
import com.crystaelix.simurail.addon.network.CustomGangwayPacket;
import foundry.veil.api.network.VeilPacketManager;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

@EventBusSubscriber(modid = SimurailBrakeWeakener.MOD_ID, value = Dist.CLIENT)
public final class CustomGangwayScreen extends Screen {
    final CustomGangwayBlockEntity target;
    private final SeatDragHandles handles = new SeatDragHandles();
    private final List<BlockPos> hooks;
    private Vec3 offset;
    private BlockPos hook;
    private String model;
    private boolean automatic;
    private int top;
    private Component error;

    public CustomGangwayScreen(CustomGangwayBlockEntity target) {
        super(target.getBlockState().getBlock().getName());
        this.target = target;
        var settings = target.settings();
        hooks = target.hooks();
        hook = settings.hook();
        automatic = settings.automatic();
        offset = settings.offset();
        model = settings.model();
        BbModelLibrary.loadConfiguredModels();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void edit(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isLocalPlayer() || event.getEntity().isShiftKeyDown()
                || !CouplerSettings.editTool(event.getItemStack())
                || !(event.getLevel().getBlockEntity(event.getPos()) instanceof CustomGangwayBlockEntity be)) return;
        Minecraft.getInstance().setScreen(new CustomGangwayScreen(be));
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    @SubscribeEvent public static void capture(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL
                && Minecraft.getInstance().screen instanceof CustomGangwayScreen editor)
            editor.handles.capture(event, editor, editor.target, new Vec3(.5, GangwaySpan.HEIGHT, .5), editor.offset);
    }

    GangwaySettings draft() { return new GangwaySettings(model, offset, hook, automatic); }

    private static Component tr(String key, Object... args) { return Component.translatable("osp.gangway." + key, args); }

    @Override protected void init() {
        top = Math.max(2, (height - 218) / 2);
        button(10, 22, 154, hookLabel(), b -> {
            int index = hooks.indexOf(hook) + 1;
            hook = index < hooks.size() ? hooks.get(index) : BlockPos.ZERO;
            b.setMessage(hookLabel());
        });
        button(10, 42, 154, tr(automatic ? "active" : "manual"), b -> {
            automatic = !automatic;
            b.setMessage(tr(automatic ? "active" : "manual"));
        });
        Button modelButton = button(10, 65, 154, modelLabel(), b -> {
            var models = BbModelLibrary.getModelIds();
            int next = models.indexOf(model) + 1;
            model = next < models.size() ? models.get(next) : "";
            b.setMessage(modelLabel());
        });
        button(10, 85, 95, tr("import"), b -> {
            try {
                String id = importModel();
                if (id != null) model = id;
                modelButton.setMessage(modelLabel());
                error = null;
            } catch (Exception e) { error = Component.literal(e.toString()); }
        });
        button(107, 85, 57, tr("reload"), b -> BbModelLibrary.reloadConfiguredModels());
        for (Axis axis : Axis.values()) {
            int row = 108 + 20 * axis.ordinal();
            button(119, row, 21, Component.literal("−"), b -> step(axis, -1));
            button(143, row, 21, Component.literal("+"), b -> step(axis, 1));
        }
        button(10, 191, 74, tr("reset"), b -> offset = Vec3.ZERO);
        button(87, 191, 77, CommonComponents.GUI_DONE, b -> save());
    }

    private Button button(int x, int y, int w, Component text, Button.OnPress action) {
        return addRenderableWidget(Button.builder(text, action).bounds(x, top + y, w, 18).build());
    }

    public static String importModel() throws IOException {
        try (var stack = MemoryStack.stackPush()) {
            var filter = stack.mallocPointer(1);
            filter.put(stack.UTF8("*.bbmodel")).flip();
            String file = TinyFileDialogs.tinyfd_openFileDialog(tr("import").getString(),
                    BbModelLibrary.configuredDirectory().toString(), filter, "Blockbench (*.bbmodel)", false);
            if (file == null) return null;
            String id = BbModelLibrary.importPersistentFile(Path.of(file));
            if (!BbModelLibrary.isRenderable(id)) throw new IOException(tr("invalid").getString());
            return id;
        }
    }

    private Component hookLabel() {
        if (hooks.isEmpty()) return tr("no_hook");
        return hooks.contains(hook) ? tr("hook", hook.toShortString()) : tr("choose");
    }

    private Component modelLabel() {
        return model.isEmpty() ? tr("floor") : Component.literal(model.replaceFirst("-[0-9a-f]{16}$", ""));
    }

    private void step(Axis axis, int sign) {
        move(axis.ordinal(), offset.get(axis) + sign / (hasShiftDown() ? 64.0 : 16.0));
    }

    private void move(int index, double value) {
        offset = offset.with(Axis.values()[index], GangwayFrameOffset.clamp(value));
    }

    private void save() {
        try {
            if (!model.isEmpty() && BbModelLibrary.isRenderable(model)) {
                model = BbModelLibrary.ensureConfiguredPackage(model);
                BbModelClientSync.offer(model);
            }
            VeilPacketManager.server().sendPacket(new CustomGangwayPacket(target.getBlockPos(), model, offset, hook, automatic));
            onClose();
        } catch (IOException e) { error = Component.literal(e.toString()); }
    }

    @Override public void tick() { if (target.isRemoved()) onClose(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float partialTick) {}
    @Override public void render(GuiGraphics g, int x, int y, float partialTick) {
        handles.draw(g, x, y);
        g.fill(4, top, 170, top + 216, 0xee202328);
        g.drawString(font, title, 12, top + 7, 0xffffff, false);
        if (target.getGangwayPartner() != null) g.drawString(font, tr("joined"), 108, top + 7, 0x93ddad, false);
        for (int i = 0; i < 3; i++) {
            String value = String.format(Locale.ROOT, "%c   %+.4f m", "XYZ".charAt(i), offset.get(Axis.values()[i]));
            g.drawString(font, value, 14, top + 113 + i * 20, SeatDragHandles.COLORS[i], false);
        }
        g.drawString(font, tr("hint"), 12, top + 174, 0xe2e7ef, false);
        super.render(g, x, y, partialTick);
        if (error != null) g.drawWordWrap(font, error, 175, top + 80, width - 181, 0xffaaaa);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && x > 170 && handles.press(x, y)) return true;
        return super.mouseClicked(x, y, button);
    }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return button == 0 && handles.drag(this::move, x, y, hasShiftDown()) || super.mouseDragged(x, y, button, dx, dy);
    }
    @Override public boolean mouseReleased(double x, double y, int button) {
        return button == 0 && handles.release() || super.mouseReleased(x, y, button);
    }
}

package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.SimurailBrakeWeakenerMenus;
import com.crystaelix.simurail.addon.SmokeEmitterBlockEntity;
import com.crystaelix.simurail.addon.SmokeEmitterMenu;
import com.crystaelix.simurail.addon.SmokeEmitterTransform;
import com.crystaelix.simurail.addon.network.SmokeEmitterSettingsPacket;
import com.crystaelix.simurail.addon.network.SmokeEmitterTransformPacket;
import com.crystaelix.simurail.gui.SLabel;
import com.simibubi.create.foundation.gui.widget.ScrollInput;
import foundry.veil.api.network.VeilPacketManager;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class SmokeEmitterScreen extends AbstractContainerScreen<SmokeEmitterMenu> {
    private static final String PREFIX = "simurail_brake_weakener.gui.smoke_emitter.";
    final SeatDragHandles translation = new SeatDragHandles();
    final SmokeEmitterRings rings = new SmokeEmitterRings();
    private int maximumDistance, density, emissionSpeed, emissionAcceleration;
    private SmokeEmitterTransform draft;
    private final boolean[] dirty = new boolean[SmokeEmitterTransform.COMPONENTS];
    private boolean rotating;
    private boolean fourBeat;
    private boolean diesel;
    private Button moveButton, rotateButton;
    private int ticks;

    public SmokeEmitterScreen(SmokeEmitterMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 156;
        imageHeight = 226;
        maximumDistance = menu.maximumDistance;
        density = menu.density;
        emissionSpeed = menu.emissionSpeed;
        emissionAcceleration = menu.emissionAcceleration;
        draft = menu.initialTransform;
        fourBeat = menu.fourBeat;
        diesel = menu.diesel;
    }

    public static void register(RegisterMenuScreensEvent event) {
        event.register(SimurailBrakeWeakenerMenus.SMOKE_EMITTER.get(), SmokeEmitterScreen::new);
    }

    SmokeEmitterBlockEntity target() {
        if (minecraft == null || minecraft.level == null) return null;
        return minecraft.level.getBlockEntity(menu.pos) instanceof SmokeEmitterBlockEntity emitter ? emitter : null;
    }

    SmokeEmitterTransform draft() { return draft; }
    boolean rotating() { return rotating; }

    @Override protected void init() {
        super.init();
        leftPos = 4;
        topPos = Math.max(2, (height - imageHeight) / 2);
        addSetting("distance", 22, maximumDistance, SmokeEmitterBlockEntity.MIN_DISTANCE, SmokeEmitterBlockEntity.MAX_DISTANCE, 2,
                value -> maximumDistance = value);
        addSetting("density", 40, density, SmokeEmitterBlockEntity.MIN_DENSITY, SmokeEmitterBlockEntity.MAX_DENSITY, 2,
                value -> density = value);
        addSetting("speed", 58, emissionSpeed, SmokeEmitterBlockEntity.MIN_EMISSION_SPEED, SmokeEmitterBlockEntity.MAX_EMISSION_SPEED, 5,
                value -> emissionSpeed = value);
        addSetting("acceleration", 76, emissionAcceleration, SmokeEmitterBlockEntity.MIN_EMISSION_ACCELERATION,
                SmokeEmitterBlockEntity.MAX_EMISSION_ACCELERATION, 2, value -> emissionAcceleration = value);
        moveButton = button(Component.translatable(PREFIX + "move"), 6, 98, 70, () -> select(false));
        rotateButton = button(Component.translatable(PREFIX + "turn"), 80, 98, 70, () -> select(true));
        for (int axis = 0; axis < 3; axis++) {
            int index = axis;
            button(Component.literal("−"), 108, 120 + 20 * axis, 20, () -> step(index, -1));
            button(Component.literal("+"), 130, 120 + 20 * axis, 20, () -> step(index, 1));
        }
        moveButton.setTooltip(Tooltip.create(Component.translatable(PREFIX + "move_hint")));
        rotateButton.setTooltip(Tooltip.create(Component.translatable(PREFIX + "turn_hint")));
        addRenderableWidget(Button.builder(smokeLabel(), b -> {
            diesel = !diesel;
            b.setMessage(smokeLabel());
        }).bounds(leftPos + 6, topPos + 180, menu.automatic ? 70 : 144, 18).build());
        if (menu.automatic) {
            var pulse = Button.builder(pulseLabel(), b -> {
                fourBeat = !fourBeat;
                b.setMessage(pulseLabel());
            }).bounds(leftPos + 80, topPos + 180, 70, 18).build();
            addRenderableWidget(pulse);
        }
        button(Component.translatable(PREFIX + "reset"), 6, 201, 70, this::reset);
        button(CommonComponents.GUI_DONE, 80, 201, 70, this::confirm);
        select(rotating);
    }

    private Button button(Component label, int x, int y, int width, Runnable action) {
        return addRenderableWidget(Button.builder(label, b -> action.run()).bounds(leftPos + x, topPos + y, width, 18).build());
    }

    private void addSetting(String key, int y, int value, int min, int max, int step, Consumer<Integer> change) {
        var label = new SLabel(leftPos + 80, topPos + y, 70, 18);
        label.withMargin(3);
        label.withShadow();
        var input = new ScrollInput(leftPos + 6, topPos + y, 144, 18);
        input.withRange(min, max + 1);
        input.withShiftStep(step);
        input.titled(Component.translatable("simurail_brake_weakener.smoke_emitter." + key));
        input.format(v -> Component.translatable(PREFIX + key + "_value", v));
        input.writingTo(label);
        input.setState(value);
        input.calling(change::accept);
        addRenderableWidget(input);
        addRenderableWidget(label);
    }

    private void select(boolean rotation) {
        translation.release();
        rings.release();
        rotating = rotation;
        moveButton.active = rotation;
        rotateButton.active = !rotation;
    }

    private void step(int axis, int sign) {
        int index = rotating ? axis + 3 : axis;
        int amount = hasShiftDown() ? 1 : rotating ? 10 : 4;
        edit(index, draft.component(index) + sign * amount);
    }

    private void reset() {
        for (int i = 0; i < 3; i++) edit(rotating ? i + 3 : i, 0);
        flush();
    }

    void setAngle(int axis, double degrees) {
        edit(axis + 3, (int) Math.round(degrees * SmokeEmitterTransform.DEGREES));
    }

    private void move(int axis, double blocks) {
        edit(axis, (int) Math.round(Math.clamp(blocks, -3, 3) * SmokeEmitterTransform.UNITS));
    }

    private void edit(int index, int value) {
        var next = draft.with(index, value);
        if (next.equals(draft)) return;
        draft = next;
        dirty[index] = true;
    }

    private void flush() {
        if (minecraft.player == null || minecraft.player.containerMenu != menu) return;
        for (int i = 0; i < dirty.length; i++) {
            if (!dirty[i]) continue;
            VeilPacketManager.server().sendPacket(new SmokeEmitterTransformPacket(menu.containerId, i, draft.component(i)));
            dirty[i] = false;
        }
    }

    @Override protected void containerTick() {
        super.containerTick();
        if (target() == null) {
            onClose();
            return;
        }
        if (++ticks % 2 == 0) flush();
    }

    @Override public void onClose() {
        flush();
        super.onClose();
    }

    private Component smokeLabel() {
        return Component.translatable(PREFIX + (diesel ? "diesel" : "steam"));
    }

    private Component pulseLabel() {
        return Component.translatable(PREFIX + (fourBeat ? "four_beat" : "distance_mode"));
    }

    private void confirm() {
        VeilPacketManager.server().sendPacket(new SmokeEmitterSettingsPacket(menu.pos, maximumDistance, density,
                emissionSpeed, emissionAcceleration, fourBeat, diesel));
        onClose();
    }

    private boolean onPanel(double x, double y) {
        return x >= leftPos && x < leftPos + imageWidth && y >= topPos && y < topPos + imageHeight;
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && !onPanel(x, y) && (rotating ? rings.press(this, x, y) : translation.press(x, y))) return true;
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (button == 0 && (rotating ? rings.drag(this, x, y, hasShiftDown()) :
                translation.drag(this::move, x, y, hasShiftDown()))) return true;
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (button == 0 && (rotating ? rings.release() : translation.release())) {
            flush();
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float partialTick) {
        renderBg(g, partialTick, x, y);
    }
    @Override protected void renderLabels(GuiGraphics g, int x, int y) {}

    @Override protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        int cursor = onPanel(mx, my) ? -10000 : mx;
        if (rotating) rings.draw(g, cursor, my);
        else translation.draw(g, cursor, my);
        int x = leftPos, y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, 0xee202328);
        g.fill(x + 6, y + 22, x + 150, y + 94, 0xff30343b);
        g.drawString(font, title, x + 8, y + 7, 0xffffff, false);
        String[] keys = {"distance", "density", "speed", "acceleration"};
        for (int i = 0; i < keys.length; i++) {
            g.drawString(font, Component.translatable("simurail_brake_weakener.smoke_emitter." + keys[i]),
                    x + 9, y + 27 + 18 * i, 0xd7dde4, false);
        }
        for (int i = 0; i < 3; i++) {
            int row = y + 125 + 20 * i;
            g.drawString(font, "XYZ".substring(i, i + 1), x + 10, row, SeatDragHandles.COLORS[i], false);
            String value = rotating ? String.format(Locale.ROOT, "%+.1f°", draft.component(i + 3) / 10.0)
                    : String.format(Locale.ROOT, "%+.4f m", draft.component(i) / 64.0);
            g.drawString(font, value, x + 26, row, 0xffffff, false);
        }
    }
}

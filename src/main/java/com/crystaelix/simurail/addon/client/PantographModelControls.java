package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.PantographAppearance;
import com.crystaelix.simurail.addon.PantographModelTransform;
import com.crystaelix.simurail.addon.network.PantographTransformPacket;
import com.crystaelix.simurail.addon.client.bbmodel.BbModelClientSync;
import com.crystaelix.simurail.addon.client.bbmodel.BbModelLibrary;
import com.crystaelix.simurail.addon.client.bbmodel.CeePantographSkin;
import com.crystaelix.simurail.addon.network.PantographModelPacket;
import foundry.veil.api.network.VeilPacketManager;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

public final class PantographModelControls {
    private static final String PREFIX = "simurail_brake_weakener.gui.pantograph.";
    public static final int HEIGHT = 88;
    private final BlockPos pos;
    private final int menuId;
    private final List<String> choices = new ArrayList<>();
    private String selection = "";
    private PantographModelTransform transform = PantographModelTransform.IDENTITY;
    private final TransformRow offsetRow = new TransformRow(false);
    private final TransformRow rotationRow = new TransformRow(true);
    private Button selector;

    public PantographModelControls(BlockPos pos, int menuId) {
        this.pos = pos.immutable();
        this.menuId = menuId;
    }

    public void attach(int x, int y, int width, Consumer<Button> add) {
        selector = Button.builder(Component.empty(), button -> {
            String next = choices.get((choices.indexOf(selection) + 1) % choices.size());
            select(next);
        }).bounds(x, y, width, 18).build();
        add.accept(selector);
        int column = (width - 8) / 3;
        add.accept(button("import", x, y + 21, column, this::importModel));
        add.accept(button("folder", x + column + 4, y + 21, column,
                () -> Util.getPlatform().openPath(BbModelLibrary.configuredDirectory())));
        add.accept(button("refresh", x + 2 * column + 8, y + 21, width - 2 * column - 8, () -> refresh(true)));
        offsetRow.attach(x, y + 42, width, add);
        rotationRow.attach(x, y + 63, width, add);
        sync();
        refresh(false);
    }

    public void sync() {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getBlockEntity(pos) instanceof PantographAppearance appearance)) return;
        String current = appearance.simurail$modelId();
        var placement = appearance.simurail$modelTransform();
        if (!current.equals(selection) || !placement.equals(transform)) {
            boolean changedModel = !selection.equals(current);
            selection = current;
            transform = placement;
            if (changedModel) updateSelection();
            else updateRows();
        }
    }

    private void updateRows() {
        offsetRow.update();
        rotationRow.update();
    }

    private final class TransformRow {
        private final boolean rotation;
        private final String key;
        private int axis;
        private Button label, minus, plus, reset;

        TransformRow(boolean rotation) {
            this.rotation = rotation;
            key = rotation ? "rotation" : "offset";
        }

        void attach(int x, int y, int width, Consumer<Button> add) {
            int labelWidth = width - 84;
            label = Button.builder(Component.empty(), b -> {
                axis = (axis + 1) % 3;
                update();
            }).bounds(x, y, labelWidth, 18).build();
            label.setTooltip(Tooltip.create(Component.translatable(PREFIX + key + "_hint")));
            minus = stepButton("−", x + labelWidth + 2, y, -1);
            plus = stepButton("+", x + labelWidth + 24, y, 1);
            reset = button("reset", x + labelWidth + 46, y, 38, () -> send(0));
            reset.setTooltip(Tooltip.create(Component.translatable(PREFIX + key + "_reset")));
            add.accept(label);
            add.accept(minus);
            add.accept(plus);
            add.accept(reset);
        }

        Button stepButton(String sign, int x, int y, int direction) {
            return Button.builder(Component.literal(sign), b -> {
                int step = Screen.hasShiftDown() ? (rotation ? 15 : 16) : 1;
                send(direction * step);
            }).bounds(x, y, 20, 18).tooltip(Tooltip.create(Component.translatable(PREFIX + key + "_hint"))).build();
        }

        void send(int delta) {
            VeilPacketManager.server().sendPacket(new PantographTransformPacket(pos, menuId, rotation, axis, delta));
        }

        void update() {
            var axes = rotation ? transform.rotation() : transform.offset();
            int value = axes.value(axis);
            var axisName = String.valueOf("XYZ".charAt(axis));
            label.setMessage(Component.translatable(PREFIX + key, axisName, value));
            boolean enabled = !selection.isEmpty();
            int limit = rotation ? PantographModelTransform.ROTATION_LIMIT : PantographModelTransform.OFFSET_LIMIT;
            label.active = enabled;
            minus.active = enabled && value > -limit;
            plus.active = enabled && value < limit;
            reset.active = enabled && !axes.equals(PantographModelTransform.Axes.ZERO);
        }
    }

    private static Button button(String key, int x, int y, int width, Runnable action) {
        return Button.builder(Component.translatable(PREFIX + key), button -> action.run()).bounds(x, y, width, 18).build();
    }

    private void report(Component message) {
        Minecraft.getInstance().gui.getChat().addMessage(message);
        selector.setTooltip(Tooltip.create(message));
    }

    private void refresh(boolean reload) {
        choices.clear();
        choices.add("");
        var ids = reload ? BbModelLibrary.reloadConfiguredModels() : BbModelLibrary.loadConfiguredModels();
        for (String id : ids) {
            if (CeePantographSkin.validationError(id).isEmpty()) choices.add(id);
        }
        updateSelection();
    }

    private void updateSelection() {
        updateRows();
        boolean original = selection.isEmpty();
        Component name = original ? Component.translatable(PREFIX + "original") : Component.literal(selection);
        selector.setMessage(Component.translatable(PREFIX + "selection", name));
        selector.setTooltip(Tooltip.create(name));
        selector.active = choices.size() > 1 || !original;
        String problem = original ? "" : CeePantographSkin.validationError(selection);
        if (!problem.isEmpty()) report(Component.translatable(PREFIX + problem));
    }

    private void importModel() {
        try (var stack = MemoryStack.stackPush()) {
            var filter = stack.mallocPointer(1);
            filter.put(stack.UTF8("*.bbmodel")).flip();
            String path = TinyFileDialogs.tinyfd_openFileDialog(Component.translatable(PREFIX + "import").getString(),
                    BbModelLibrary.configuredDirectory().toString(), filter, "Blockbench Generic (*.bbmodel)", false);
            if (path == null) return;
            String id = BbModelLibrary.importPersistentFile(Path.of(path));
            String problem = CeePantographSkin.validationError(id);
            if (!problem.isEmpty()) {
                report(Component.translatable(PREFIX + problem));
                return;
            }
            if (select(id)) refresh(false);
        } catch (IOException | RuntimeException ex) {
            report(Component.translatable(PREFIX + "failed", ex.getMessage()));
        }
    }

    private boolean select(String id) {
        try {
            if (!id.isEmpty()) {
                id = BbModelLibrary.ensureConfiguredPackage(id);
                String problem = CeePantographSkin.validationError(id);
                if (!problem.isEmpty()) {
                    report(Component.translatable(PREFIX + problem));
                    return false;
                }
                BbModelClientSync.offer(id);
            }
            VeilPacketManager.server().sendPacket(new PantographModelPacket(pos, menuId, id));
            return true;
        } catch (IOException | RuntimeException ex) {
            report(Component.translatable(PREFIX + "failed", ex.getMessage()));
            return false;
        }
    }
}

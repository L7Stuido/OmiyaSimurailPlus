package com.crystaelix.simurail.addon.mixin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.crystaelix.simurail.addon.FreeBogeyCompat;
import com.crystaelix.simurail.addon.client.bbmodel.BbModelClientSync;
import com.crystaelix.simurail.addon.client.bbmodel.BbModelLibrary;
import com.crystaelix.simurail.api.bogey.BogeySubtype;
import com.crystaelix.simurail.api.bogey.menu.BogeyEntry;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyMenuScreen;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyOptions;
import com.crystaelix.simurail.gui.SLabel;
import com.crystaelix.simurail.gui.SafeSelectionScrollInput;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.widget.IconButton;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 转向架 GUI 的 BBModel 选择、导入与 extra 保留。
 * BBModel picker, import, and extra-NBT keep-alive in the bogey GUI.
 */
@Mixin(PhysicsBogeyMenuScreen.class)
public abstract class PhysicsBogeyMenuBbModelMixin {

    @Shadow @Final PhysicsBogeyOptions options;
    @Shadow @Final boolean inverted;
    @Shadow private Optional<BogeyEntry> selectedEntry;
    /** The vanilla preview caches type.data(); invalidate it after a change. */
    @Shadow private CompoundTag data;

    @Unique private SafeSelectionScrollInput simurail$bbmodelInput;
    @Unique private SLabel simurail$bbmodelLabel;
    @Unique private IconButton simurail$bbmodelImportButton;
    @Unique private IconButton simurail$bbmodelFolderButton;
    @Unique private IconButton simurail$bbmodelReloadButton;
    @Unique private List<String> simurail$modelIds = List.of("");
    @Unique private Set<String> simurail$loadedModelIds = Set.of();
    @Unique private CompoundTag simurail$extraBeforeTypeUpdate = new CompoundTag();
    @Unique private IconButton simurail$showAxlesButton;
    @Unique private IconButton simurail$hideBaseButton;

    @Inject(method = "init", at = @At("TAIL"), require = 0)
    private void simurail$addBbmodelControls(CallbackInfo ci) {
        AbstractSimiScreenAccessor screen = (AbstractSimiScreenAccessor)(Object)this;
        int x = screen.simurail$getGuiLeft();
        int y = screen.simurail$getGuiTop();

        simurail$bbmodelLabel = new SLabel(x + 31, y + 179, 121, 18);
        simurail$bbmodelLabel.withMargin(3);
        simurail$bbmodelLabel.withAlignCenter();
        simurail$bbmodelLabel.withShadow();
        simurail$bbmodelLabel.withOverflowTooltip();

        simurail$bbmodelInput = new SafeSelectionScrollInput(x + 31, y + 179, 121, 18);
        simurail$bbmodelInput.titled(Component.translatable(
                "simurail_brake_weakener.gui.free.model_selection"));
        simurail$bbmodelInput.writingTo(simurail$bbmodelLabel);
        simurail$bbmodelInput.calling(this::simurail$selectModel);

        simurail$bbmodelImportButton = new IconButton(x + 158, y + 179, AllIcons.I_CONFIG_OPEN);
        simurail$bbmodelImportButton.setToolTip(Component.translatable(
                "simurail_brake_weakener.gui.free.import_model"));
        simurail$bbmodelImportButton.withCallback(this::simurail$importBbmodel);

        simurail$bbmodelFolderButton = new IconButton(x + 182, y + 179, AllIcons.I_OPEN_FOLDER);
        simurail$bbmodelFolderButton.setToolTip(Component.translatable(
                "simurail_brake_weakener.gui.free.open_model_folder"));
        simurail$bbmodelFolderButton.withCallback(this::simurail$openModelFolder);

        simurail$bbmodelReloadButton = new IconButton(x + 206, y + 179, AllIcons.I_REFRESH);
        simurail$bbmodelReloadButton.setToolTip(Component.translatable(
                "simurail_brake_weakener.gui.free.reload_models"));
        simurail$bbmodelReloadButton.withCallback(() -> simurail$refreshModelChoices(true));

        simurail$showAxlesButton = new IconButton(x + 230, y + 179, AllIcons.I_DISABLE);
        simurail$showAxlesButton.withCallback(this::simurail$toggleShowAxles);

        simurail$hideBaseButton = new IconButton(x + 248, y + 179, AllIcons.I_PLACE);
        simurail$hideBaseButton.withCallback(this::simurail$toggleHideBase);

        ScreenAddRenderableWidgetInvoker widgets = (ScreenAddRenderableWidgetInvoker)(Object)this;
        widgets.simurail$invokeAddRenderableWidget(simurail$bbmodelInput);
        widgets.simurail$invokeAddRenderableWidget(simurail$bbmodelLabel);
        widgets.simurail$invokeAddRenderableWidget(simurail$bbmodelImportButton);
        widgets.simurail$invokeAddRenderableWidget(simurail$bbmodelFolderButton);
        widgets.simurail$invokeAddRenderableWidget(simurail$bbmodelReloadButton);
        widgets.simurail$invokeAddRenderableWidget(simurail$showAxlesButton);
        widgets.simurail$invokeAddRenderableWidget(simurail$hideBaseButton);

        simurail$refreshModelChoices(true);
        simurail$updateControlState();
    }

    @Inject(method = "updateSelectedEntryWidgets", at = @At("TAIL"), require = 0)
    private void simurail$refreshControlState(CallbackInfo ci) {
        if(simurail$bbmodelInput != null && simurail$isFreeSelection()) {
            simurail$refreshModelChoices(false);
        }
        simurail$updateControlState();
    }

    @Unique
    private Path simurail$modelDirectory() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config")
                .resolve(BbModelLibrary.CONFIG_DIRECTORY).toAbsolutePath().normalize();
    }

    @Unique
    private void simurail$importBbmodel() {
        if(options.type == null || !FreeBogeyCompat.isFree(options.type.extra())) return;

        try {
            Path directory = simurail$modelDirectory();
            Files.createDirectories(directory);
            String selected;
            try(MemoryStack stack = MemoryStack.stackPush()) {
                PointerBuffer filters = stack.mallocPointer(1);
                filters.put(stack.UTF8("*.bbmodel")).flip();
                selected = TinyFileDialogs.tinyfd_openFileDialog(
                        Component.translatable("simurail_brake_weakener.gui.free.import_model").getString(),
                        directory.toString(), filters, "Blockbench Generic (*.bbmodel)", false);
            }
            if(selected == null || selected.isBlank()) return;

            String id = BbModelLibrary.importPersistentFile(Path.of(selected));
            CompoundTag extra = options.type.extra().copy();
            extra.putString(FreeBogeyCompat.MODEL_ID, id);
            options.type = new BogeySubtype(options.type.type(), extra);
            data = null;
            BbModelClientSync.offer(id);
            simurail$refreshModelChoices(true);
        }
        catch(IOException | RuntimeException ignored) {
            // Cancellation or an invalid model leaves the current appearance unchanged.
        }
    }

    @Unique
    private void simurail$openModelFolder() {
        try {
            Path directory = simurail$modelDirectory();
            Files.createDirectories(directory);
            Util.getPlatform().openPath(directory);
        }
        catch(IOException | RuntimeException ignored) {
            // A failed desktop integration leaves the menu and selected model unchanged.
        }
    }

    @Unique
    private void simurail$refreshModelChoices(boolean reload) {
        if(simurail$bbmodelInput == null) return;

        List<String> loaded;
        try {
            loaded = reload ? BbModelLibrary.reloadConfiguredModels()
                    : BbModelLibrary.loadConfiguredModels();
        }
        catch(RuntimeException ignored) {
            loaded = List.of();
        }

        String selected = simurail$currentModelId();
        ArrayList<String> choices = new ArrayList<>(loaded.size() + 2);
        choices.add("");
        for(String id : loaded) {
            if(id != null && !id.isBlank() && !choices.contains(id)) choices.add(id);
        }
        if(!selected.isBlank() && !loaded.contains(selected)) {
            BbModelClientSync.request(selected);
        }
        if(!selected.isBlank() && !choices.contains(selected)) choices.add(selected);

        simurail$modelIds = List.copyOf(choices);
        simurail$loadedModelIds = Set.copyOf(new HashSet<>(loaded));
        simurail$bbmodelInput.forOptions(choices.stream()
                .map(this::simurail$modelDisplayName).toList());
        simurail$bbmodelInput.setState(Math.max(0, choices.indexOf(selected)));
    }

    @Unique
    private Component simurail$modelDisplayName(String id) {
        if(id.isBlank()) {
            return Component.translatable(simurail$isAnimatedSelection()
                    ? "simurail_brake_weakener.gui.free.model_none"
                    : "simurail_brake_weakener.gui.free.model_builtin");
        }
        String display = id;
        if(id.matches(".*-[0-9a-f]{16}$")) {
            int separator = id.length() - 17;
            display = id.substring(0, separator) + " ["
                    + id.substring(separator + 1, separator + 9) + "]";
        }
        if(!simurail$loadedModelIds.contains(id)) {
            return Component.translatable("simurail_brake_weakener.gui.free.model_missing", display);
        }
        return Component.literal(display);
    }

    @Unique
    private String simurail$currentModelId() {
        if(options.type == null || !FreeBogeyCompat.isFree(options.type.extra())) return "";
        return options.type.extra().getString(FreeBogeyCompat.MODEL_ID).trim();
    }

    @Unique
    private void simurail$selectModel(int index) {
        if(index < 0 || index >= simurail$modelIds.size() || options.type == null
                || !FreeBogeyCompat.isFree(options.type.extra())) return;

        String id = simurail$modelIds.get(index);
        CompoundTag extra = options.type.extra().copy();
        if(id.isBlank()) extra.remove(FreeBogeyCompat.MODEL_ID);
        else extra.putString(FreeBogeyCompat.MODEL_ID, id);
        options.type = new BogeySubtype(options.type.type(), extra);
        data = null;
        if(!id.isBlank()) BbModelClientSync.offer(id);
    }

     /* PhysicsBogeyMenuScreen rebuilds BogeySubtype.extra from its numeric
     * option values whenever the user changes a setting. The model id is
     * intentionally outside that list, so preserve it across the rebuild. */
    @Inject(method = "updateType", at = @At("HEAD"), require = 0)
    private void simurail$captureModelId(CallbackInfo ci) {
        simurail$extraBeforeTypeUpdate = options.type != null ? options.type.extra().copy() : new CompoundTag();
    }

    @Inject(method = "updateType", at = @At("TAIL"), require = 0)
    private void simurail$restoreModelId(CallbackInfo ci) {
        if(options.type != null) {
            CompoundTag extra = options.type.extra();
            boolean restored = false;
            boolean free = FreeBogeyCompat.isFree(extra);
            boolean animated = free && simurail$isAnimatedSelection();
            for(String key : simurail$extraBeforeTypeUpdate.getAllKeys()) {
                if(extra.contains(key)) continue;
                // Vehicle audio belongs to this mounting even on a standard bogey.
                if(!free && !key.startsWith("omiya_audio") && !key.startsWith("omiya_motor")
                        && !key.startsWith("omiya_diesel") && !key.startsWith("omiya_horn")
                        && !key.equals("omiya_bell")) continue;
                if(!animated && (key.equals(FreeBogeyCompat.ANIMATED)
                        || key.equals(FreeBogeyCompat.GAUGE)
                        || key.equals(FreeBogeyCompat.ANIM_RATE)
                        || key.equals(FreeBogeyCompat.ANIM_REVS)
                        || key.equals(FreeBogeyCompat.ANIM_NAME)
                        || key.equals(FreeBogeyCompat.ANIM_INVERT))) {
                    continue;
                }
                extra.put(key, simurail$extraBeforeTypeUpdate.get(key).copy());
                restored = true;
            }
            if(restored) data = null;
        }
        simurail$updateControlState();
    }

    @Inject(method = "renderPreview", at = @At("HEAD"), require = 0)
    private void simurail$livePreviewData(CallbackInfo ci) {
        if(options.type != null && FreeBogeyCompat.isFree(options.type.extra())) {
            data = options.type.data(inverted);
        }
    }

    @Unique
    private boolean simurail$currentShowAxles() {
        return options.type != null && FreeBogeyCompat.showAxles(options.type.extra());
    }

    @Unique
    private void simurail$toggleShowAxles() {
        if(options.type == null || !FreeBogeyCompat.isFree(options.type.extra())) return;
        CompoundTag extra = options.type.extra().copy();
        if(FreeBogeyCompat.showAxles(extra)) extra.remove(FreeBogeyCompat.SHOW_AXLES);
        else extra.putBoolean(FreeBogeyCompat.SHOW_AXLES, true);
        options.type = new BogeySubtype(options.type.type(), extra);
        data = null;
        simurail$refreshShowAxlesButton();
    }

    @Unique
    private void simurail$refreshShowAxlesButton() {
        if(simurail$showAxlesButton == null) return;
        boolean shown = simurail$currentShowAxles();
        simurail$showAxlesButton.setIcon(shown ? AllIcons.I_ACTIVE : AllIcons.I_DISABLE);
        simurail$showAxlesButton.green = shown;
        simurail$showAxlesButton.setToolTip(Component.translatable(shown
                ? "simurail_brake_weakener.gui.free.show_axles_on"
                : "simurail_brake_weakener.gui.free.show_axles_off"));
    }

    @Unique
    private boolean simurail$currentHideBase() {
        return options.type != null && FreeBogeyCompat.hideBase(options.type.extra());
    }

    @Unique
    private void simurail$toggleHideBase() {
        if(options.type == null || !FreeBogeyCompat.isFree(options.type.extra())) return;
        CompoundTag extra = options.type.extra().copy();
        if(FreeBogeyCompat.hideBase(extra)) extra.remove(FreeBogeyCompat.HIDE_BASE);
        else extra.putBoolean(FreeBogeyCompat.HIDE_BASE, true);
        options.type = new BogeySubtype(options.type.type(), extra);
        data = null;
        simurail$refreshHideBaseButton();
    }

    @Unique
    private void simurail$refreshHideBaseButton() {
        if(simurail$hideBaseButton == null) return;
        boolean hidden = simurail$currentHideBase();
        simurail$hideBaseButton.setIcon(hidden ? AllIcons.I_DISABLE : AllIcons.I_PLACE);
        simurail$hideBaseButton.green = hidden;
        simurail$hideBaseButton.setToolTip(Component.translatable(hidden
                ? "simurail_brake_weakener.gui.free.hide_base_on"
                : "simurail_brake_weakener.gui.free.hide_base_off"));
    }

    @Unique
    private boolean simurail$isFreeSelection() {
        return selectedEntry != null && selectedEntry.isPresent()
                && FreeBogeyCompat.isFreeEntry(selectedEntry.get());
    }

    @Unique
    private boolean simurail$isAnimatedSelection() {
        return selectedEntry != null && selectedEntry.isPresent()
                && FreeBogeyCompat.isAnimatedEntry(selectedEntry.get());
    }

    @Unique
    private void simurail$updateControlState() {
        if(simurail$bbmodelInput == null || simurail$showAxlesButton == null
                || simurail$hideBaseButton == null) return;
        boolean enabled = simurail$isFreeSelection();
        simurail$bbmodelInput.visible = enabled;
        simurail$bbmodelInput.active = enabled;
        simurail$bbmodelLabel.visible = enabled;
        simurail$bbmodelImportButton.visible = enabled;
        simurail$bbmodelImportButton.active = enabled;
        simurail$bbmodelFolderButton.visible = enabled;
        simurail$bbmodelFolderButton.active = enabled;
        simurail$bbmodelReloadButton.visible = enabled;
        simurail$bbmodelReloadButton.active = enabled;
        simurail$showAxlesButton.visible = enabled;
        simurail$showAxlesButton.active = enabled;
        simurail$hideBaseButton.visible = enabled;
        simurail$hideBaseButton.active = enabled;
        simurail$refreshShowAxlesButton();
        simurail$refreshHideBaseButton();
    }
}

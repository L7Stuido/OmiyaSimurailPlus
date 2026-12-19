package com.crystaelix.simurail.addon.compat;

import com.shanhaii.omiyadashpanels.pantograph.PantographPositionMenu;
import java.nio.file.Files;
import com.crystaelix.simurail.addon.CouplerSettings;
import com.crystaelix.simurail.addon.PantographAppearance;
import com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographBlock;
import com.simibubi.create.AllItems;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

public final class PantographEditorCompat {
    public static final boolean AVAILABLE = hasPositionMenu();

    private PantographEditorCompat() {}

    private static boolean hasPositionMenu() {
        var mod = ModList.get().getModFileById("reverser_addon");
        return mod != null && Files.isRegularFile(mod.getFile().findResource(
                "com/shanhaii/omiyadashpanels/pantograph/PantographPositionMenu.class"));
    }

    public static SmartBlockEntity editableTarget(ServerPlayer player, int menuId, BlockPos pos) {
        var level = player.serverLevel();
        if (!player.mayBuild() || player.isSpectator() || !player.isAlive()
                || !level.hasChunkAt(pos) || !level.mayInteract(player, pos)) return null;
        if (AVAILABLE) {
            if (!editing(player, menuId, pos)) return null;
        } else if (menuId != -1 || !AllItems.WRENCH.isIn(player.getMainHandItem()) || !CouplerSettings.mayEdit(player, pos)) {
            return null;
        }
        if (!(level.getBlockEntity(pos) instanceof SmartBlockEntity be) || !(be instanceof PantographAppearance)) return null;
        var state = be.getBlockState();
        return state.hasProperty(PantographAppearance.CUSTOM) && !state.getValue(PantographBlock.DOUBLE) ? be : null;
    }

    private static boolean editing(ServerPlayer player, int menuId, BlockPos pos) {
        return player.containerMenu instanceof PantographPositionMenu menu && menu.containerId == menuId
                && pos.equals(menu.blockPos()) && menu.stillValid(player);
    }
}

package com.crystaelix.simurail.addon.compat;

import edn.lakeopossmc.drivebysable.CableItems;
import edn.lakeopossmc.drivebysable.cable.CableNetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

/** A cable terminates on the installed block face, independent of the rendered nozzle. */
public final class DriveBySableSmokeInput {
    private static final boolean AVAILABLE = ModList.get().isLoaded("drivebysable");
    private static final Direction[] FACES = Direction.values();

    private DriveBySableSmokeInput() {}

    public static boolean isCableTool(ItemStack stack) {
        return AVAILABLE && (stack.is(CableItems.CABLE.get()) || stack.is(CableItems.CABLE_CUTTER.get()));
    }

    public static boolean isPowered(Level level, BlockPos pos) {
        if (!AVAILABLE) return false;
        var network = CableNetworkManager.get(level);
        for (Direction face : FACES) {
            if (network.getSignalAt(pos, face) > 0) return true;
        }
        return false;
    }
}

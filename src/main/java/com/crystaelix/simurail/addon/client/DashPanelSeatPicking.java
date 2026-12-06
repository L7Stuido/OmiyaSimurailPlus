package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.SeatOutlineRay;
import dev.ryanhcode.sable.Sable;
import java.util.function.Supplier;
import moth.boxxed.panels.api.module.Module;
import moth.boxxed.panels.api.module.PlacementManager;
import moth.boxxed.panels.api.panel.PanelModulesHitHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class DashPanelSeatPicking {
    private DashPanelSeatPicking() {}

    public static BlockHitResult pick(LocalPlayer player, float partial, Supplier<HitResult> pickObstacles) {
        Vec3 eye = Sable.HELPER.getEyePositionInterpolated(player, partial);
        Vec3 view = player.getViewVector(partial);
        double best = Double.POSITIVE_INFINITY;
        BlockPos owner = null;
        for (var panel : PanelModulesHitHandler.getNear()) {
            if (panel.isRemoved() || panel.getLevel() != player.level()) continue;
            for (Module module : panel.getModules().values()) {
                if (PlacementManager.isMovingModule(module)) continue;
                var pos = module.getPos();
                var hit = Module.clipModule(panel, module, new Vec3(pos.x / 16d, 0, pos.y / 16d), eye, view, partial);
                if (hit != null && hit.getA() < best) {
                    best = hit.getA();
                    owner = panel.getBlockPos();
                }
            }
        }
        if (owner == null) return null;
        HitResult obstacle = SeatOutlineRay.pickThroughSeats(owner, pickObstacles);
        if (obstacle.getType() != HitResult.Type.MISS &&
                Sable.HELPER.distanceSquaredWithSubLevels(player.level(), eye, obstacle.getLocation()) + 1e-7 < best)
            return null;
        return new BlockHitResult(owner.getCenter(), Direction.UP, owner, false);
    }
}

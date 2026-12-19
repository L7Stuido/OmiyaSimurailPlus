package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.SeatOffset;
import com.crystaelix.simurail.addon.CustomGangwayBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

/** Use vanilla's owner-relative hit coordinates in interactions and their packets. */
@Mixin(MultiPlayerGameMode.class)
public abstract class SeatUsePositionMixin {
    @ModifyVariable(method = "useItemOn", at = @At("HEAD"), argsOnly = true, require = 1)
    private BlockHitResult simurail$seatUsePoint(BlockHitResult hit) {
        var level = Minecraft.getInstance().level;
        if (level == null) return hit;
        var owner = level.getBlockEntity(hit.getBlockPos());
        if (owner instanceof CustomGangwayBlockEntity)
            return new BlockHitResult(hit.getBlockPos().getCenter(), hit.getDirection(), hit.getBlockPos(), hit.isInside());
        if (!(owner instanceof SeatOffset seat) || !seat.simurail$hasSeatOffset()) return hit;
        return new BlockHitResult(hit.getLocation().subtract(seat.simurail$getSeatOffsetX(), seat.simurail$getSeatOffsetY(),
                seat.simurail$getSeatOffsetZ()), hit.getDirection(), hit.getBlockPos(), hit.isInside());
    }
}

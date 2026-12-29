package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.TrainPlot;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerLevel.class)
public abstract class ServerLevelTrainSnowMixin {
    // This single condition precedes both the new snow layer and the increment
    // branch, including its entity displacement. Rain and ice use separate paths.
    @WrapOperation(method = "tickPrecipitation", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;shouldSnow(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"),
            require = 1)
    private boolean omiya$weatherSnow(Biome biome, LevelReader reader, BlockPos pos, Operation<Boolean> original) {
        if (!original.call(biome, reader, pos)) return false;
        var body = Sable.HELPER.getContaining((ServerLevel)(Object)this, pos);
        return !(body instanceof ServerSubLevel train && train.getPlot() instanceof TrainPlot plot && plot.omiya$hasBogeys());
    }
}

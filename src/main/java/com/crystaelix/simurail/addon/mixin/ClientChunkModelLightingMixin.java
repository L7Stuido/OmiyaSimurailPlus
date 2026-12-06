package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.client.bbmodel.TrainModelScene;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelChunk.class)
abstract class ClientChunkModelLightingMixin {
    @Inject(method = "setBlockEntity", at = @At("RETURN"), require = 1)
    private void simurail$trackLightingModel(BlockEntity be, CallbackInfo ci) {
        TrainModelScene.track(be);
    }
}

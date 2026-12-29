package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.TrainPlot;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlock;
import dev.ryanhcode.sable.sublevel.plot.ServerLevelPlot;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ServerLevelPlot.class, remap = false)
public abstract class ServerLevelPlotBogeysMixin implements TrainPlot {
    @Unique private Set<BlockPos> omiya$bogeys;

    // Sable also calls this while rebuilding a saved plot. Both powered and
    // unpowered bogeys share this block base class, before any axle is attached.
    @Inject(method = "onBlockChange", at = @At("HEAD"), require = 1)
    private void omiya$trackBogey(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (state.getBlock() instanceof PhysicsBogeyBlock) {
            if (omiya$bogeys == null) omiya$bogeys = new HashSet<>();
            omiya$bogeys.add(pos.immutable());
        } else if (omiya$bogeys != null) {
            omiya$bogeys.remove(pos);
        }
    }

    @Inject(method = "onRemoveChunkHolder", at = @At("HEAD"), require = 1)
    private void omiya$forgetChunk(LevelChunk chunk, CallbackInfo ci) {
        if (omiya$bogeys == null) return;
        long key = chunk.getPos().toLong();
        omiya$bogeys.removeIf(pos -> ChunkPos.asLong(pos) == key);
    }

    @Override
    public boolean omiya$hasBogeys() {
        return omiya$bogeys != null && !omiya$bogeys.isEmpty();
    }
}

package com.crystaelix.simurail.addon.mixin;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.core.BlockPos;
import java.util.Map;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Rebind the ordinary ticker without placing the block or rerunning onLoad. */
@Mixin(LevelChunk.class)
public interface LevelChunkBogeyTickerInvoker {

	@Invoker("updateBlockEntityTicker")
	void simurail$updateBogeyTicker(BlockEntity blockEntity);

	@Accessor("tickersInLevel")
	Map<BlockPos, TickingBlockEntity> simurail$getBogeyTickers();
}

package com.crystaelix.simurail.addon.mixin;

import java.util.List;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Level.class)
public interface LevelBogeyTickerAccessor {
	@Accessor("blockEntityTickers")
	List<TickingBlockEntity> simurail$getActiveBogeyTickers();

	@Accessor("pendingBlockEntityTickers")
	List<TickingBlockEntity> simurail$getPendingBogeyTickers();
}

package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.addon.mixin.LevelChunkBogeyTickerInvoker;
import com.crystaelix.simurail.addon.mixin.LevelBogeyTickerAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.Collection;
import java.util.function.Consumer;

/** The chunk map can retain a wrapper after Level has discarded its old BE. */
public final class BogeyTickerRegistration {
	private BogeyTickerRegistration() {}

    public static void ensureTicker(BlockEntity be) {
        var chunk = (LevelChunkBogeyTickerInvoker)be.getLevel().getChunkAt(be.getBlockPos());
        chunk.simurail$updateBogeyTicker(be);
        var ticker = chunk.simurail$getBogeyTickers().get(be.getBlockPos());
        var level = (LevelBogeyTickerAccessor)be.getLevel();
        if (ticker != null && !ticker.isRemoved()) BogeyTickerRegistration.ensureQueued(ticker,
                level.simurail$getActiveBogeyTickers(), level.simurail$getPendingBogeyTickers(), be.getLevel()::addBlockEntityTicker);
    }

	public static <T> boolean ensureQueued(T ticker, Collection<T> active,
			Collection<T> pending, Consumer<T> register) {
		if(ticker == null || active.contains(ticker) || pending.contains(ticker)) return false;
		register.accept(ticker);
		return true;
	}
}

package com.crystaelix.simurail.addon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;

import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.crystaelix.simurail.addon.mixin.LevelChunkBogeyTickerInvoker;
import com.crystaelix.simurail.addon.mixin.LevelBogeyTickerAccessor;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Rebind late/replaced blueprint BEs before Sable enumerates physics actors. */
public final class BogeyRecoveryScheduler {
	private static final Logger LOGGER = LoggerFactory.getLogger(SimurailBrakeWeakener.MOD_ID);
	// NBT may arrive without a level, including on the client. Do not retain worlds
	// or discarded temporary BEs through these requests.
	private static final Map<PhysicsBogeyBlockEntity, Boolean> INCOMING = new WeakHashMap<>();
	// Only the server thread accesses bound tasks. Unload/stop releases the owners.
	private static final Map<ServerSubLevel, Map<BlockPos, BogeyRecoveryWatch<PhysicsBogeyBlockEntity>>> TASKS = new IdentityHashMap<>();

	private BogeyRecoveryScheduler() {}

	public static void watch(PhysicsBogeyBlockEntity bogey, boolean pasted) {
		if(bogey.getLevel() != null && bogey.getLevel().isClientSide()) return;
		synchronized(INCOMING) { INCOMING.merge(bogey, pasted, (a, b) -> a || b); }
	}

	private static void bindRequests() {
		Map<PhysicsBogeyBlockEntity, Boolean> incoming;
		synchronized(INCOMING) {
			incoming = new IdentityHashMap<>(INCOMING);
			INCOMING.clear();
		}
		incoming.forEach((source, pasted) -> {
			if(source.getLevel() == null) {
				watch(source, pasted);
			} else if(source.getLevel() instanceof ServerLevel) {
				if(Sable.HELPER.getContaining(source) instanceof ServerSubLevel subLevel && !subLevel.isRemoved()) {
					var tasks = TASKS.computeIfAbsent(subLevel, ignored -> new HashMap<>());
					tasks.computeIfAbsent(source.getBlockPos().immutable(), ignored -> new BogeyRecoveryWatch<>(pasted)).request(pasted);
				} else if(!source.isRemoved()) {
					// A world bogey may be assembled later; the weak request is harmless.
					watch(source, pasted);
				}
			}
		});
	}

	public static void onServerTick(ServerTickEvent.Post event) {
		bindRequests();
		for(var owner : new ArrayList<>(TASKS.entrySet())) {
			ServerSubLevel subLevel = owner.getKey();
			if(subLevel.isRemoved()) { TASKS.remove(subLevel); continue; }
			for(var task : new ArrayList<>(owner.getValue().entrySet())) {
				PhysicsBogeyBlockEntity bogey = resolve(subLevel, task.getKey(), task.getValue());
				if(bogey == null) continue;
				var chunkTickers = (LevelChunkBogeyTickerInvoker)subLevel.getLevel().getChunkAt(task.getKey());
				if(task.getValue().bind(bogey)) {
					// Photomancy's loadStatic fallback calls setBlockEntity, which
					// inserts the BE without registering its ordinary game ticker.
					// Rebinding the Sable actor alone restores physics, but not visual
					// speed or render packets. Register in the game phase, once per BE.
					// Vanilla reuses the existing wrapper at this position, preventing
					// duplicate ticks when a deferred paste callback replaces the BE.
					chunkTickers.simurail$updateBogeyTicker(bogey);
				}
				// Rebinding an existing wrapper does NOT add it back to Level's list.
				// A removed temporary paste BE can have caused Level to prune it while
				// the chunk map retained it. Check active and pending lists to avoid
				// both permanently orphaned wrappers and double ticks.
				var ticker = chunkTickers.simurail$getBogeyTickers().get(task.getKey());
				var levelTickers = (LevelBogeyTickerAccessor)subLevel.getLevel();
				if(ticker != null && !ticker.isRemoved() && BogeyTickerRegistration.ensureQueued(ticker,
						levelTickers.simurail$getActiveBogeyTickers(), levelTickers.simurail$getPendingBogeyTickers(),
						subLevel.getLevel()::addBlockEntityTicker)) {
					LOGGER.info("Restored orphaned bogey game ticker at {} in {}", task.getKey(), subLevel.getUniqueId());
				}
				PhysicsBogeyPasteInit recovery = (PhysicsBogeyPasteInit)bogey;
				var phase = recovery.simurail$needsRecovery() || !recovery.simurail$hasValidPhysics()
						? BogeyRecoveryWatch.Phase.WAITING_PHYSICS
						: recovery.simurail$lastGameTick() < subLevel.getLevel().getGameTime() - 1
						? BogeyRecoveryWatch.Phase.WAITING_GAME_TICK
						: !bogey.getOptions().enabled ? BogeyRecoveryWatch.Phase.DISABLED
						: bogey.isDerailed() ? BogeyRecoveryWatch.Phase.WAITING_TRACK : BogeyRecoveryWatch.Phase.ATTACHED;
				report(subLevel, task.getKey(), task.getValue(), phase);
				if(task.getValue().settled(subLevel.getLevel().getGameTime())) owner.getValue().remove(task.getKey());
			}
			if(owner.getValue().isEmpty()) TASKS.remove(subLevel);
		}
	}

	/** Runs before the actor iterator is created, inside Sable's physics phase. */
	public static void beforePhysics(ServerSubLevel subLevel, RigidBodyHandle handle, double timeStep) {
		var tasks = TASKS.get(subLevel);
		if(tasks == null || subLevel.isRemoved()) return;
		Map<BlockPos, PhysicsBogeyBlockEntity> registered = new HashMap<>();
		for(var actor : subLevel.getPlot().getBlockEntityActors()) {
			if(actor instanceof PhysicsBogeyBlockEntity bogey && tasks.containsKey(bogey.getBlockPos())) {
				registered.put(bogey.getBlockPos(), bogey);
			}
		}
		for(var task : new ArrayList<>(tasks.entrySet())) {
			PhysicsBogeyBlockEntity bogey = resolve(subLevel, task.getKey(), task.getValue());
			if(bogey == null) continue;
			PhysicsBogeyBlockEntity old = registered.get(task.getKey());
			if(old != null && old != bogey && !((PhysicsBogeyPasteInit)old).simurail$discardStalePhysics(subLevel)) continue;
			// No actor iterator is active here, and no physics forces are applied twice.
			subLevel.getPlot().onBlockChange(task.getKey(), bogey.getBlockState());
			((PhysicsBogeyPasteInit)bogey).simurail$prepareRecovery(subLevel, handle, timeStep);
		}
	}

	private static PhysicsBogeyBlockEntity resolve(ServerSubLevel subLevel, BlockPos pos,
			BogeyRecoveryWatch<PhysicsBogeyBlockEntity> watch) {
		BlockEntity current = subLevel.getLevel().getBlockEntity(pos);
		if(current == null || current.isRemoved()) {
			// Drop destroyed bogeys, but keep a BE that has not been attached yet.
			if(!subLevel.getLevel().getBlockState(pos).hasBlockEntity()) {
				TASKS.get(subLevel).remove(pos);
			} else report(subLevel, pos, watch, BogeyRecoveryWatch.Phase.WAITING_ENTITY);
			return null;
		}
		if(!(current instanceof PhysicsBogeyBlockEntity bogey)
				|| (!watch.pasted() && !FreeBogeyCompat.isFree(bogey.getOptions().type.extra()))
				|| Sable.HELPER.getContaining(current) != subLevel) {
			TASKS.get(subLevel).remove(pos);
			return null;
		}
		((PhysicsBogeyPasteInit)bogey).simurail$ensureRecovery(watch.pasted());
		return bogey;
	}

	private static void report(ServerSubLevel subLevel, BlockPos pos,
			BogeyRecoveryWatch<PhysicsBogeyBlockEntity> watch, BogeyRecoveryWatch.Phase phase) {
		if(watch.observe(phase, subLevel.getLevel().getGameTime())) {
			LOGGER.info("Bogey load recovery: {} at {} in {} sublevel {}", phase, pos,
					subLevel.getLevel().dimension().location(), subLevel.getUniqueId());
		}
	}

	public static void onLevelUnload(LevelEvent.Unload event) {
		if(!(event.getLevel() instanceof ServerLevel level)) return;
		TASKS.keySet().removeIf(subLevel -> subLevel.getLevel() == level);
		synchronized(INCOMING) { INCOMING.keySet().removeIf(bogey -> bogey.getLevel() == level); }
	}

	public static void onServerStopped(ServerStoppedEvent event) {
		TASKS.clear();
		synchronized(INCOMING) { INCOMING.clear(); }
	}
}

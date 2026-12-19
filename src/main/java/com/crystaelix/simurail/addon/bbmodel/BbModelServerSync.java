package com.crystaelix.simurail.addon.bbmodel;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.crystaelix.simurail.addon.network.BbModelDownloadChunkPacket;
import com.crystaelix.simurail.addon.network.BbModelNeedPacket;

import foundry.veil.api.network.VeilPacketManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * 服务端 BBModel 同步：收 offer/分片，再推给缺模客户端。
 * Server BBModel sync: accept offers/chunks and push to waiting clients.
 */
public final class BbModelServerSync {

	private static final int CHUNKS_PER_TICK = 4;
	private static final Map<UUID, Incoming> incoming = new HashMap<>();
	private static final Map<UUID, ArrayDeque<BbModelDownloadChunkPacket>> outgoing = new HashMap<>();
	private static final Map<String, SharedDownload> active = new HashMap<>();
	private record SharedDownload(String digest, byte[][] parts) {}

	private static final Map<String, Set<UUID>> waiters = new HashMap<>();

	private BbModelServerSync() {}

	public static void modelAvailable(MinecraftServer server, String id) {
		fulfillWaiters(server, id);
	}

	/** 玩家声明本地有此 id：已有则发给等待者，否则回 Need 让其上传。
	 *  Player has this id locally: serve waiters, or reply Need so they upload. */
	public static void onOffer(ServerPlayer player, String id) {
		if(player == null || !BbModelPackages.isId(id)) return;
		if(BbModelServerStore.has(id)) {
			fulfillWaiters(player.getServer(), id);
			return;
		}
		VeilPacketManager.player(player).sendPacket(new BbModelNeedPacket(id));
	}

	/** 缺模请求：有则排队下载，无则登记等待。 / Missing-model request: queue download or wait. */
	public static void onRequest(ServerPlayer player, String id) {
		if(player == null || !BbModelPackages.isId(id)) return;
		if(BbModelServerStore.has(id)) {
			queueDownload(player, id);
			return;
		}
		waiters.computeIfAbsent(id, ignored -> new HashSet<>()).add(player.getUUID());
	}

	/** 拼上传分片，完成后写入 shared 并唤醒等待者。 / Assemble upload chunks, then save and notify waiters. */
	public static void onUploadChunk(ServerPlayer player, String id, int index, int total, byte[] data) {
		if(player == null || !BbModelPackages.isId(id) || data == null) return;
		if(total <= 0 || total > BbModelPackages.MAX_CHUNKS || index < 0 || index >= total) return;
		if(data.length == 0 || data.length > BbModelPackages.CHUNK_BYTES) return;
		if(BbModelServerStore.has(id)) {
			fulfillWaiters(player.getServer(), id);
			return;
		}
		Incoming session = incoming.get(player.getUUID());
		if(session == null || !id.equals(session.id) || session.total != total) {
			session = new Incoming(id, total);
			incoming.put(player.getUUID(), session);
		}
		if(session.parts[index] == null) {
			session.parts[index] = data;
			session.received++;
		}
		if(session.received < session.total) return;
		incoming.remove(player.getUUID());
		try {
			BbModelServerStore.save(id, BbModelPackages.join(session.parts));
			fulfillWaiters(player.getServer(), id);
		}
		catch(IOException | RuntimeException ignored) { }
	}

	public static void onServerTick(ServerTickEvent.Post event) {
		MinecraftServer server = event.getServer();
		if(server == null) return;
		Iterator<Map.Entry<UUID, ArrayDeque<BbModelDownloadChunkPacket>>> iterator = outgoing.entrySet().iterator();
		while(iterator.hasNext()) {
			Map.Entry<UUID, ArrayDeque<BbModelDownloadChunkPacket>> entry = iterator.next();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			ArrayDeque<BbModelDownloadChunkPacket> queue = entry.getValue();
			if(player == null || queue == null || queue.isEmpty()) {
				iterator.remove();
				continue;
			}
			for(int i = 0; i < CHUNKS_PER_TICK && !queue.isEmpty(); i++) {
				VeilPacketManager.player(player).sendPacket(queue.removeFirst());
			}
			if(queue.isEmpty()) iterator.remove();
		}
		if (!active.isEmpty()) {
			active.keySet().removeIf(id -> outgoing.values().stream().noneMatch(queue ->
					queue.stream().anyMatch(packet -> packet.id().equals(id))));
		}
	}

	public static void onStop(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
		incoming.clear();
		outgoing.clear();
		waiters.clear();
		active.clear();
	}

	public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
		if(event.getEntity() == null) return;
		UUID id = event.getEntity().getUUID();
		incoming.remove(id);
		outgoing.remove(id);
		for(Set<UUID> set : waiters.values()) set.remove(id);
	}

	private static void fulfillWaiters(MinecraftServer server, String id) {
		Set<UUID> ids = waiters.remove(id);
		if(server == null) return;
		if(ids != null) {
			for(UUID uuid : ids) {
				ServerPlayer player = server.getPlayerList().getPlayer(uuid);
				if(player != null) queueDownload(player, id);
			}
		}
	}

	private static void queueDownload(ServerPlayer player, String id) {
		try {
			var pending = outgoing.get(player.getUUID());
			if (pending != null && pending.stream().anyMatch(packet -> packet.id().equals(id))) return;
			var shared = active.get(id);
			if (shared == null) {
				byte[] bytes = BbModelServerStore.load(id);
				shared = new SharedDownload(BbModelPackages.sha256(bytes), BbModelPackages.chunks(bytes));
				active.put(id, shared);
			}
			byte[][] parts = shared.parts();
			String hash = shared.digest();
			ArrayDeque<BbModelDownloadChunkPacket> queue = outgoing.computeIfAbsent(player.getUUID(),
					ignored -> new ArrayDeque<>());
			for(int i = 0; i < parts.length; i++) {
				queue.addLast(new BbModelDownloadChunkPacket(id, hash, i, parts.length, parts[i]));
			}
		}
		catch(IOException | RuntimeException ignored) { }
	}

	private static final class Incoming {
		private final String id;
		private final int total;
		private final byte[][] parts;
		private int received;

		private Incoming(String id, int total) {
			this.id = id;
			this.total = total;
			this.parts = new byte[total][];
		}
	}
}

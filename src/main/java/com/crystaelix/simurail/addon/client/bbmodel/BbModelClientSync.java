package com.crystaelix.simurail.addon.client.bbmodel;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.crystaelix.simurail.addon.bbmodel.BbModelPackages;
import com.crystaelix.simurail.addon.network.BbModelOfferPacket;
import com.crystaelix.simurail.addon.network.BbModelRequestPacket;
import com.crystaelix.simurail.addon.network.BbModelUploadChunkPacket;

import foundry.veil.api.network.VeilPacketManager;
import net.minecraft.client.Minecraft;

/**
 * 客户端：把本地包 offer 给服务器，并把下载结果装进 models/。
 * Client: offer local packages and install downloads into models/.
 */
public final class BbModelClientSync {

	private static final int CHUNKS_PER_TICK = 4;
	private static final long REQUEST_COOLDOWN_MS = 8000;
	private static final Set<String> offered = ConcurrentHashMap.newKeySet();
	private static final Map<String, Long> requestedAt = new ConcurrentHashMap<>();
	private static final ArrayDeque<BbModelUploadChunkPacket> uploads = new ArrayDeque<>();
	private static final Map<String, Incoming> downloads = new HashMap<>();

	private BbModelClientSync() {}

	/** 会话内每个 id 只 offer 一次。 / Offer each id at most once per connection. */
	public static void offer(String id) {
		if(!connected() || !BbModelPackages.isId(id) || !offered.add(id)) return;
		if(!BbModelLibrary.hasConfiguredPackage(id)) return;
		VeilPacketManager.server().sendPacket(new BbModelOfferPacket(id));
	}

	/** 缺模时向服务器要包，8 秒冷却避免刷包。 / Request a missing id; 8s cooldown. */
	public static void request(String id) {
		if(!connected() || !BbModelPackages.isId(id) || BbModelLibrary.isRenderable(id)) return;
		long now = System.currentTimeMillis();
		Long last = requestedAt.get(id);
		if(last != null && now - last < REQUEST_COOLDOWN_MS) return;
		requestedAt.put(id, now);
		VeilPacketManager.server().sendPacket(new BbModelRequestPacket(id));
	}

	public static void onNeed(String id) {
		if(!connected() || !BbModelPackages.isId(id)) return;
		try {
			byte[][] parts = BbModelPackages.chunks(BbModelLibrary.exportConfiguredPackage(id));
			for(int i = 0; i < parts.length; i++) {
				uploads.addLast(new BbModelUploadChunkPacket(id, i, parts.length, parts[i]));
			}
		}
		catch(IOException | RuntimeException ignored) { }
	}

	public static void onDownloadChunk(String id, int index, int total, byte[] data) {
		if(!BbModelPackages.isId(id) || data == null) return;
		if(total <= 0 || total > 512 || index < 0 || index >= total) return;
		if(data.length == 0 || data.length > BbModelPackages.CHUNK_BYTES) return;
		Incoming session = downloads.get(id);
		if(session == null || session.total != total) {
			session = new Incoming(total);
			downloads.put(id, session);
		}
		if(session.parts[index] == null) {
			session.parts[index] = data;
			session.received++;
		}
		if(session.received < session.total) return;
		downloads.remove(id);
		try {
			BbModelLibrary.installConfiguredPackage(id, BbModelPackages.join(session.parts));
			requestedAt.remove(id);
		}
		catch(IOException | RuntimeException ignored) { }
	}

	public static void tick() {
		if(!connected()) {
			reset();
			return;
		}
		for(int i = 0; i < CHUNKS_PER_TICK && !uploads.isEmpty(); i++) {
			VeilPacketManager.server().sendPacket(uploads.removeFirst());
		}
	}

	public static void reset() {
		offered.clear();
		requestedAt.clear();
		uploads.clear();
		downloads.clear();
	}

	private static boolean connected() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft != null && minecraft.getConnection() != null;
	}

	private static final class Incoming {
		private final int total;
		private final byte[][] parts;
		private int received;

		private Incoming(int total) {
			this.total = total;
			this.parts = new byte[total][];
		}
	}
}

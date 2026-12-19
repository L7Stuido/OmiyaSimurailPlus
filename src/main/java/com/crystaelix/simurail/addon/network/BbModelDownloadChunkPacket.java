package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.SimurailBrakeWeakener;

import foundry.veil.api.network.handler.ClientPacketContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S→C：BBModel 包的一截 zip。
 * Server-to-client BBModel zip chunk.
 */
public record BbModelDownloadChunkPacket(String id, String hash, int index, int total, byte[] data)
		implements CustomPacketPayload {

	public static final Type<BbModelDownloadChunkPacket> TYPE = new Type<>(
			SimurailBrakeWeakener.id("bbmodel_download_chunk"));
	public static final StreamCodec<ByteBuf, BbModelDownloadChunkPacket> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, BbModelDownloadChunkPacket::id,
			ByteBufCodecs.stringUtf8(64), BbModelDownloadChunkPacket::hash,
			ByteBufCodecs.VAR_INT, BbModelDownloadChunkPacket::index,
			ByteBufCodecs.VAR_INT, BbModelDownloadChunkPacket::total,
			ByteBufCodecs.BYTE_ARRAY, BbModelDownloadChunkPacket::data,
			BbModelDownloadChunkPacket::new);

	@Override
	public Type<BbModelDownloadChunkPacket> type() {
		return TYPE;
	}

	public void handle(ClientPacketContext context) {
		try {
			Class.forName("com.crystaelix.simurail.addon.client.bbmodel.BbModelClientSync")
					.getMethod("onDownloadChunk", String.class, String.class, int.class, int.class, byte[].class)
					.invoke(null, id, hash, index, total, data);
		}
		catch(ReflectiveOperationException | LinkageError | RuntimeException ignored) { }
	}
}

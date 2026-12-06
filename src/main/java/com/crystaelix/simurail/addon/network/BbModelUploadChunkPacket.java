package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.addon.bbmodel.BbModelServerSync;

import foundry.veil.api.network.handler.ServerPacketContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * C→S：BBModel 包的一截 zip。
 * Client-to-server BBModel zip chunk.
 */
public record BbModelUploadChunkPacket(String id, int index, int total, byte[] data)
		implements CustomPacketPayload {

	public static final Type<BbModelUploadChunkPacket> TYPE = new Type<>(
			SimurailBrakeWeakener.id("bbmodel_upload_chunk"));
	public static final StreamCodec<ByteBuf, BbModelUploadChunkPacket> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, BbModelUploadChunkPacket::id,
			ByteBufCodecs.VAR_INT, BbModelUploadChunkPacket::index,
			ByteBufCodecs.VAR_INT, BbModelUploadChunkPacket::total,
			ByteBufCodecs.BYTE_ARRAY, BbModelUploadChunkPacket::data,
			BbModelUploadChunkPacket::new);

	@Override
	public Type<BbModelUploadChunkPacket> type() {
		return TYPE;
	}

	public void handle(ServerPacketContext context) {
		if(context.player() instanceof ServerPlayer player) {
			BbModelServerSync.onUploadChunk(player, id, index, total, data);
		}
	}
}

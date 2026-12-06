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
 * C→S：向服务器索取 BBModel 包。
 * Client-to-server request for a BBModel package.
 */
public record BbModelRequestPacket(String id) implements CustomPacketPayload {

	public static final Type<BbModelRequestPacket> TYPE = new Type<>(SimurailBrakeWeakener.id("bbmodel_request"));
	public static final StreamCodec<ByteBuf, BbModelRequestPacket> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, BbModelRequestPacket::id, BbModelRequestPacket::new);

	@Override
	public Type<BbModelRequestPacket> type() {
		return TYPE;
	}

	public void handle(ServerPacketContext context) {
		if(context.player() instanceof ServerPlayer player) {
			BbModelServerSync.onRequest(player, id);
		}
	}
}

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
 * C→S：客户端有此 BBModel 包。
 * Client-to-server: this client has the package.
 */
public record BbModelOfferPacket(String id) implements CustomPacketPayload {

	public static final Type<BbModelOfferPacket> TYPE = new Type<>(SimurailBrakeWeakener.id("bbmodel_offer"));
	public static final StreamCodec<ByteBuf, BbModelOfferPacket> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, BbModelOfferPacket::id, BbModelOfferPacket::new);

	@Override
	public Type<BbModelOfferPacket> type() {
		return TYPE;
	}

	public void handle(ServerPacketContext context) {
		if(context.player() instanceof ServerPlayer player) {
			BbModelServerSync.onOffer(player, id);
		}
	}
}

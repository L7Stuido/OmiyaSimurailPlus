package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.SimurailBrakeWeakener;

import foundry.veil.api.network.handler.ClientPacketContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S→C：服务器缺此包，请上传。
 * Server-to-client: please upload this package.
 */
public record BbModelNeedPacket(String id) implements CustomPacketPayload {

	public static final Type<BbModelNeedPacket> TYPE = new Type<>(SimurailBrakeWeakener.id("bbmodel_need"));
	public static final StreamCodec<ByteBuf, BbModelNeedPacket> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, BbModelNeedPacket::id, BbModelNeedPacket::new);

	@Override
	public Type<BbModelNeedPacket> type() {
		return TYPE;
	}

	public void handle(ClientPacketContext context) {
		try {
			Class.forName("com.crystaelix.simurail.addon.client.bbmodel.BbModelClientSync")
					.getMethod("onNeed", String.class).invoke(null, id);
		}
		catch(ReflectiveOperationException | LinkageError | RuntimeException ignored) { }
	}
}

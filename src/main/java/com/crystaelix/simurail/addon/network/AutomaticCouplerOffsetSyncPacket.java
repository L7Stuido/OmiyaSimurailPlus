package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.AutomaticCouplerOffset;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;

import foundry.veil.api.network.handler.ClientPacketContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.Level;

/**
 * S→C：把车钩偏移推给跟踪玩家。
 * Server-to-client coupler offset sync.
 */
public record AutomaticCouplerOffsetSyncPacket(BlockPos pos, double x, double y, double z)
		implements CustomPacketPayload {

	public static final Type<AutomaticCouplerOffsetSyncPacket> TYPE = new Type<>(
			SimurailBrakeWeakener.id("automatic_coupler_offset_sync"));
	public static final StreamCodec<ByteBuf, AutomaticCouplerOffsetSyncPacket> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, AutomaticCouplerOffsetSyncPacket::pos,
			ByteBufCodecs.DOUBLE, AutomaticCouplerOffsetSyncPacket::x,
			ByteBufCodecs.DOUBLE, AutomaticCouplerOffsetSyncPacket::y,
			ByteBufCodecs.DOUBLE, AutomaticCouplerOffsetSyncPacket::z,
			AutomaticCouplerOffsetSyncPacket::new);

	@Override
	public Type<AutomaticCouplerOffsetSyncPacket> type() {
		return TYPE;
	}

	public void handle(ClientPacketContext context) {
		Level level = context.level();
		if(level != null && level.hasChunkAt(pos)
				&& level.getBlockEntity(pos) instanceof AutomaticCouplerBlockEntity coupler
				&& coupler instanceof AutomaticCouplerOffset offset && !coupler.isRemoved()) {
			offset.simurail$setCouplerOffset(
					AutomaticCouplerOffset.clamp(x), AutomaticCouplerOffset.clamp(y),
					AutomaticCouplerOffset.clamp(z));
		}
	}
}

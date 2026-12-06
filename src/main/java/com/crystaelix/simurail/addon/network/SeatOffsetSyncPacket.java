package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.SeatOffset;
import com.crystaelix.simurail.addon.SeatOffsetBlockEntity;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;

import foundry.veil.api.network.handler.ClientPacketContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.Level;

/**
 * S→C：把坐垫偏移推给跟踪玩家。
 * Server-to-client seat offset sync.
 */
public record SeatOffsetSyncPacket(BlockPos pos, double x, double y, double z) implements CustomPacketPayload {

	public static final Type<SeatOffsetSyncPacket> TYPE = new Type<>(SimurailBrakeWeakener.id("seat_offset_sync"));
	public static final StreamCodec<ByteBuf, SeatOffsetSyncPacket> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, SeatOffsetSyncPacket::pos,
			ByteBufCodecs.DOUBLE, SeatOffsetSyncPacket::x,
			ByteBufCodecs.DOUBLE, SeatOffsetSyncPacket::y,
			ByteBufCodecs.DOUBLE, SeatOffsetSyncPacket::z,
			SeatOffsetSyncPacket::new);

	@Override
	public Type<SeatOffsetSyncPacket> type() {
		return TYPE;
	}

	public void handle(ClientPacketContext context) {
		if(!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
			return;
		}
		Level level = context.level();
		if(level != null && level.hasChunkAt(pos)
				&& level.getBlockEntity(pos) instanceof SeatOffsetBlockEntity seat && !seat.isRemoved()) {
			seat.simurail$setSeatOffset(SeatOffset.clamp(x), SeatOffset.clamp(y), SeatOffset.clamp(z));
		}
	}
}

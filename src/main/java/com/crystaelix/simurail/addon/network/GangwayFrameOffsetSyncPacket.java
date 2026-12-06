package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.GangwayFrameOffset;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockEntity;

import foundry.veil.api.network.handler.ClientPacketContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.Level;

/**
 * S→C：把风挡偏移推给跟踪玩家。
 * Server-to-client gangway offset sync.
 */
public record GangwayFrameOffsetSyncPacket(BlockPos pos, double x, double y, double z)
		implements CustomPacketPayload {

	public static final Type<GangwayFrameOffsetSyncPacket> TYPE = new Type<>(
			SimurailBrakeWeakener.id("gangway_frame_offset_sync"));
	public static final StreamCodec<ByteBuf, GangwayFrameOffsetSyncPacket> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, GangwayFrameOffsetSyncPacket::pos,
			ByteBufCodecs.DOUBLE, GangwayFrameOffsetSyncPacket::x,
			ByteBufCodecs.DOUBLE, GangwayFrameOffsetSyncPacket::y,
			ByteBufCodecs.DOUBLE, GangwayFrameOffsetSyncPacket::z,
			GangwayFrameOffsetSyncPacket::new);

	@Override
	public Type<GangwayFrameOffsetSyncPacket> type() {
		return TYPE;
	}

	public void handle(ClientPacketContext context) {
		if(!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
			return;
		}
		Level level = context.level();
		if(level != null && level.hasChunkAt(pos)
				&& level.getBlockEntity(pos) instanceof GangwayFrameBlockEntity frame
				&& frame instanceof GangwayFrameOffset offset && !frame.isRemoved()) {
			offset.simurail$setGangwayOffset(
					GangwayFrameOffset.clamp(x), GangwayFrameOffset.clamp(y), GangwayFrameOffset.clamp(z));
		}
	}
}

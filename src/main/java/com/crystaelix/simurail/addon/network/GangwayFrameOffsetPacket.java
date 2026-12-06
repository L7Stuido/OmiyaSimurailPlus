package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.GangwayFrameOffset;
import com.crystaelix.simurail.addon.GangwayFrameOffsetUtil;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrame;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockEntity;

import foundry.veil.api.network.handler.ServerPacketContext;
import foundry.veil.api.network.VeilPacketManager;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import com.crystaelix.simurail.addon.CouplerSettings;

/**
 * C→S：保存风挡偏移。
 * Client-to-server gangway offset save.
 */
public record GangwayFrameOffsetPacket(BlockPos pos, double x, double y, double z) implements CustomPacketPayload {

	public static final Type<GangwayFrameOffsetPacket> TYPE = new Type<>(
			SimurailBrakeWeakener.id("gangway_frame_offset"));
	public static final StreamCodec<ByteBuf, GangwayFrameOffsetPacket> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, GangwayFrameOffsetPacket::pos,
			ByteBufCodecs.DOUBLE, GangwayFrameOffsetPacket::x,
			ByteBufCodecs.DOUBLE, GangwayFrameOffsetPacket::y,
			ByteBufCodecs.DOUBLE, GangwayFrameOffsetPacket::z,
			GangwayFrameOffsetPacket::new);

	@Override
	public Type<GangwayFrameOffsetPacket> type() {
		return TYPE;
	}

	public void handle(ServerPacketContext context) {
		if(!(context.player() instanceof ServerPlayer player)
				|| !CouplerSettings.mayEdit(player, pos)
				|| !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
			return;
		}
		Level level = context.level();
		if(level instanceof ServerLevel serverLevel && level.hasChunkAt(pos)
				&& level.getBlockEntity(pos) instanceof GangwayFrameBlockEntity frame
				&& frame instanceof GangwayFrameOffset offset && !frame.isRemoved()) {
			var frames = GangwayFrameOffsetUtil.collect(frame, level);
			GangwayFrameOffsetUtil.setOffset(frame, level,
					GangwayFrameOffset.clamp(x), GangwayFrameOffset.clamp(y), GangwayFrameOffset.clamp(z));
			for(GangwayFrame gangway : frames) {
				if(gangway instanceof GangwayFrameOffset shifted && gangway.getBlockPos() != null) {
					GangwayFrameOffsetSyncPacket sync = new GangwayFrameOffsetSyncPacket(gangway.getBlockPos(),
							shifted.simurail$getGangwayOffsetX(), shifted.simurail$getGangwayOffsetY(),
							shifted.simurail$getGangwayOffsetZ());
					VeilPacketManager.tracking(serverLevel, gangway.getBlockPos()).sendPacket(sync);
					VeilPacketManager.player(player).sendPacket(sync);
				}
			}
		}
	}
}

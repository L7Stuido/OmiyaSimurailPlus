package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.SeatOffset;
import com.crystaelix.simurail.addon.SeatOffsetBlockEntity;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.simibubi.create.AllItems;

import foundry.veil.api.network.VeilPacketManager;
import foundry.veil.api.network.handler.ServerPacketContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * C→S：保存坐垫偏移。
 * Client-to-server seat offset save.
 */
public record SeatOffsetPacket(BlockPos pos, double x, double y, double z) implements CustomPacketPayload {

	public static final Type<SeatOffsetPacket> TYPE = new Type<>(SimurailBrakeWeakener.id("seat_offset"));
	public static final StreamCodec<ByteBuf, SeatOffsetPacket> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, SeatOffsetPacket::pos,
			ByteBufCodecs.DOUBLE, SeatOffsetPacket::x,
			ByteBufCodecs.DOUBLE, SeatOffsetPacket::y,
			ByteBufCodecs.DOUBLE, SeatOffsetPacket::z,
			SeatOffsetPacket::new);

	@Override
	public Type<SeatOffsetPacket> type() {
		return TYPE;
	}

	public void handle(ServerPacketContext context) {
		if(!(context.player() instanceof ServerPlayer player)
				|| (!AllItems.WRENCH.isIn(player.getMainHandItem()) && !AllItems.WRENCH.isIn(player.getOffhandItem()))
				|| !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
			return;
		}
		Level level = context.level();
		if(level instanceof ServerLevel serverLevel && level.hasChunkAt(pos)
				&& level.getBlockEntity(pos) instanceof SeatOffsetBlockEntity seat && !seat.isRemoved()
				&& dev.ryanhcode.sable.Sable.HELPER.distanceSquaredWithSubLevels(level, player.position(), seat.sittingOrigin()) <= 64) {
			seat.simurail$setSeatOffset(SeatOffset.clamp(x), SeatOffset.clamp(y), SeatOffset.clamp(z));
			SeatOffsetSyncPacket sync = new SeatOffsetSyncPacket(pos,
					seat.simurail$getSeatOffsetX(), seat.simurail$getSeatOffsetY(), seat.simurail$getSeatOffsetZ());
			VeilPacketManager.tracking(serverLevel, pos).sendPacket(sync);
			VeilPacketManager.player(player).sendPacket(sync);
		}
	}
}

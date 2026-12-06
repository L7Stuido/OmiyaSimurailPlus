package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.PhysicsBogeyVerticalSuspension;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.addon.mixin.PhysicsBogeyMenuAccessor;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyMenu;

import foundry.veil.api.network.handler.ServerPacketContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.Level;

/**
 * C→S：保存竖向悬挂百分比。
 * Client-to-server vertical suspension percent.
 */
public record VerticalSuspensionStrengthPacket(BlockPos pos, int strength) implements CustomPacketPayload {

	public static final Type<VerticalSuspensionStrengthPacket> TYPE = new Type<>(
			SimurailBrakeWeakener.id("vertical_suspension_strength"));
	public static final StreamCodec<ByteBuf, VerticalSuspensionStrengthPacket> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, VerticalSuspensionStrengthPacket::pos,
			ByteBufCodecs.VAR_INT, VerticalSuspensionStrengthPacket::strength,
			VerticalSuspensionStrengthPacket::new);

	@Override
	public Type<VerticalSuspensionStrengthPacket> type() {
		return TYPE;
	}

	public void handle(ServerPacketContext context) {
		if(!(context.player().containerMenu instanceof PhysicsBogeyMenu menu)
				|| !(menu instanceof PhysicsBogeyMenuAccessor accessor)
				|| !pos.equals(accessor.simurail$getPos())) {
			return;
		}

		Level level = context.server().getLevel(accessor.simurail$getDimension());
		if(level != null && level.hasChunkAt(pos)
				&& level.getBlockEntity(pos) instanceof PhysicsBogeyBlockEntity bogey && !bogey.isRemoved()
				&& bogey instanceof PhysicsBogeyVerticalSuspension suspension) {
			suspension.simurail$setVerticalSuspensionStrength(
					PhysicsBogeyVerticalSuspension.clampStrength(strength));
		}
	}
}

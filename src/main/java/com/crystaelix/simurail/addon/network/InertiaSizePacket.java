package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.PhysicsBogeyInertia;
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
 * C→S：保存惯性百分比。
 * Client-to-server inertia size save.
 */
public record InertiaSizePacket(BlockPos pos, int size) implements CustomPacketPayload {

	public static final Type<InertiaSizePacket> TYPE = new Type<>(
			SimurailBrakeWeakener.id("inertia_size"));
	public static final StreamCodec<ByteBuf, InertiaSizePacket> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, InertiaSizePacket::pos,
			ByteBufCodecs.VAR_INT, InertiaSizePacket::size,
			InertiaSizePacket::new);

	@Override
	public Type<InertiaSizePacket> type() {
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
				&& bogey instanceof PhysicsBogeyInertia inertia) {
			inertia.simurail$setInertiaSize(PhysicsBogeyInertia.clampSize(size));
		}
	}
}

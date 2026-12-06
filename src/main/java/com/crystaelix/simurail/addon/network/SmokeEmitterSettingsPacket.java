package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.addon.SmokeEmitterBlockEntity;
import com.crystaelix.simurail.addon.SmokeEmitterMenu;

import foundry.veil.api.network.handler.ServerPacketContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.Level;

/**
 * C→S：保存烟雾发生器参数。
 * Client-to-server smoke-emitter settings.
 */
public record SmokeEmitterSettingsPacket(BlockPos pos, int maximumDistance, int density, int emissionSpeed,
		int emissionAcceleration)
		implements CustomPacketPayload {

	public static final Type<SmokeEmitterSettingsPacket> TYPE = new Type<>(
			SimurailBrakeWeakener.id("smoke_emitter_settings"));
	public static final StreamCodec<ByteBuf, SmokeEmitterSettingsPacket> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, SmokeEmitterSettingsPacket::pos,
			ByteBufCodecs.VAR_INT, SmokeEmitterSettingsPacket::maximumDistance,
			ByteBufCodecs.VAR_INT, SmokeEmitterSettingsPacket::density,
			ByteBufCodecs.VAR_INT, SmokeEmitterSettingsPacket::emissionSpeed,
			ByteBufCodecs.VAR_INT, SmokeEmitterSettingsPacket::emissionAcceleration,
			SmokeEmitterSettingsPacket::new);

	@Override
	public Type<SmokeEmitterSettingsPacket> type() {
		return TYPE;
	}

	public void handle(ServerPacketContext context) {
		if (!(context.player().containerMenu instanceof SmokeEmitterMenu menu) || !pos.equals(menu.pos)) {
			return;
		}
		Level level = context.level();
		if (level != null && level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof SmokeEmitterBlockEntity emitter
				&& !emitter.isRemoved()) {
			emitter.setSettings(maximumDistance, density, emissionSpeed, emissionAcceleration);
		}
	}
}

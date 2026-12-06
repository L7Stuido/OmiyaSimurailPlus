package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.PhysicsBogeyRailJoint;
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
 * Saves rail-joint audio and roll sway. The legacy bump field remains in the
 * wire format so older packets can still be decoded, but it has no effect.
 */
public record RailJointSettingsPacket(BlockPos pos, int mode, int bump, int sway) implements CustomPacketPayload {

	public static final Type<RailJointSettingsPacket> TYPE = new Type<>(
			SimurailBrakeWeakener.id("rail_joint_settings"));
	public static final StreamCodec<ByteBuf, RailJointSettingsPacket> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, RailJointSettingsPacket::pos,
			ByteBufCodecs.VAR_INT, RailJointSettingsPacket::mode,
			ByteBufCodecs.VAR_INT, RailJointSettingsPacket::bump,
			ByteBufCodecs.VAR_INT, RailJointSettingsPacket::sway,
			RailJointSettingsPacket::new);

	@Override
	public Type<RailJointSettingsPacket> type() {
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
				&& bogey instanceof PhysicsBogeyRailJoint joint) {
			joint.simurail$setRailJointMode(PhysicsBogeyRailJoint.clampMode(mode));
			joint.simurail$setJointSwayStrength(PhysicsBogeyRailJoint.clampSway(sway));
		}
	}
}

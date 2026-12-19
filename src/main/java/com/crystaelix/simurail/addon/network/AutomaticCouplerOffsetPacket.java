package com.crystaelix.simurail.addon.network;

import com.crystaelix.simurail.addon.AutomaticCouplerOffset;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;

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
import com.crystaelix.simurail.addon.CouplerSettings;
import com.crystaelix.simurail.addon.CouplerBuffer;
import com.crystaelix.simurail.addon.CouplerEquipment;
import net.minecraft.resources.ResourceLocation;

/**
 * C→S：保存车钩偏移。
 * Client-to-server coupler offset save.
 */
public record AutomaticCouplerOffsetPacket(BlockPos pos, double x, double y, double z, ResourceLocation appearance, int length, CouplerEquipment equipment, CouplerBuffer buffer) implements CustomPacketPayload {

	public static final Type<AutomaticCouplerOffsetPacket> TYPE = new Type<>(
SimurailBrakeWeakener.id("automatic_coupler_settings_v3"));
	public static final StreamCodec<ByteBuf, AutomaticCouplerOffsetPacket> CODEC = StreamCodec.of((buf, p) -> {
		BlockPos.STREAM_CODEC.encode(buf,p.pos());
		buf.writeDouble(p.x()).writeDouble(p.y()).writeDouble(p.z());
		ResourceLocation.STREAM_CODEC.encode(buf,p.appearance());
		ByteBufCodecs.VAR_INT.encode(buf,p.length());
		CouplerEquipment.CODEC.encode(buf,p.equipment());
		buf.writeShort(p.buffer().travel()).writeShort(p.buffer().frequency()).writeShort(p.buffer().damping());
	}, buf -> new AutomaticCouplerOffsetPacket(BlockPos.STREAM_CODEC.decode(buf),buf.readDouble(),buf.readDouble(),buf.readDouble(),
			ResourceLocation.STREAM_CODEC.decode(buf),ByteBufCodecs.VAR_INT.decode(buf),CouplerEquipment.CODEC.decode(buf),
			new CouplerBuffer(buf.readShort(), buf.readShort(), buf.readShort())));

	@Override
	public Type<AutomaticCouplerOffsetPacket> type() {
		return TYPE;
	}

	public void handle(ServerPacketContext context) {
		if(!(context.player() instanceof ServerPlayer player)
				|| !CouplerSettings.mayEdit(player, pos)) {
			return;
		}
		Level level = context.level();
		if(level instanceof ServerLevel serverLevel && level.hasChunkAt(pos)
				&& level.getBlockEntity(pos) instanceof AutomaticCouplerBlockEntity coupler
				&& coupler instanceof AutomaticCouplerOffset offset && !coupler.isRemoved()
				&& Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)) {
			offset.simurail$equipment(equipment);
			offset.simurail$buffer(buffer);
			CouplerSettings.apply(coupler, appearance, length);
			offset.simurail$setCouplerOffset(
					AutomaticCouplerOffset.clamp(x), AutomaticCouplerOffset.clamp(y),
					AutomaticCouplerOffset.clamp(z));
			AutomaticCouplerOffsetSyncPacket sync = new AutomaticCouplerOffsetSyncPacket(pos,
					offset.simurail$getCouplerOffsetX(), offset.simurail$getCouplerOffsetY(),
					offset.simurail$getCouplerOffsetZ());
			VeilPacketManager.tracking(serverLevel, pos).sendPacket(sync);
			VeilPacketManager.player(player).sendPacket(sync);
		}
	}
}

package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.addon.network.CustomGangwayPacket;
import com.crystaelix.simurail.addon.network.SteamWheelPacket;
import com.crystaelix.simurail.addon.network.RunningJointPacket;
import com.crystaelix.simurail.addon.network.VerticalSuspensionStrengthPacket;
import com.crystaelix.simurail.addon.network.AutomaticCouplerOffsetPacket;
import com.crystaelix.simurail.addon.network.CouplerGangwayMenuPacket;
import com.crystaelix.simurail.addon.network.AutomaticCouplerOffsetSyncPacket;
import com.crystaelix.simurail.addon.network.InertiaSizePacket;
import com.crystaelix.simurail.addon.network.RailJointSettingsPacket;
import com.crystaelix.simurail.addon.network.SmokeEmitterSettingsPacket;
import com.crystaelix.simurail.addon.network.SmokeEmitterTransformPacket;
import com.crystaelix.simurail.addon.network.GangwayFrameOffsetPacket;
import com.crystaelix.simurail.addon.network.GangwayFrameOffsetSyncPacket;
import com.crystaelix.simurail.addon.network.BbModelOfferPacket;
import com.crystaelix.simurail.addon.network.BbModelNeedPacket;
import com.crystaelix.simurail.addon.network.BbModelRequestPacket;
import com.crystaelix.simurail.addon.network.BbModelUploadChunkPacket;
import com.crystaelix.simurail.addon.network.BbModelDownloadChunkPacket;
import com.crystaelix.simurail.addon.network.SeatOffsetPacket;
import com.crystaelix.simurail.addon.network.SeatOffsetSyncPacket;

import com.crystaelix.simurail.addon.network.PantographModelPacket;
import com.crystaelix.simurail.addon.network.PantographTransformPacket;
import foundry.veil.api.network.VeilPacketManager;

/**
 * Veil 通道上的偏移、悬挂、惯性与 BBModel 包。
 * Veil packets for offsets, suspension, inertia, and BBModel sync.
 */
public final class SimurailBrakeWeakenerPackets {

	private static final VeilPacketManager INSTANCE = VeilPacketManager.create(SimurailBrakeWeakener.MOD_ID, "1.0");

	private SimurailBrakeWeakenerPackets() {}

	public static void register() {
		INSTANCE.registerClientbound(RunningJointPacket.TYPE, RunningJointPacket.CODEC, RunningJointPacket::handle);
		INSTANCE.registerClientbound(SteamWheelPacket.TYPE, SteamWheelPacket.CODEC, SteamWheelPacket::handle);
		INSTANCE.registerClientbound(GangwayFrameOffsetSyncPacket.TYPE,
				GangwayFrameOffsetSyncPacket.CODEC, GangwayFrameOffsetSyncPacket::handle);
		INSTANCE.registerClientbound(AutomaticCouplerOffsetSyncPacket.TYPE,
				AutomaticCouplerOffsetSyncPacket.CODEC, AutomaticCouplerOffsetSyncPacket::handle);
		INSTANCE.registerClientbound(SeatOffsetSyncPacket.TYPE,
				SeatOffsetSyncPacket.CODEC, SeatOffsetSyncPacket::handle);
		INSTANCE.registerServerbound(CustomGangwayPacket.TYPE, CustomGangwayPacket.CODEC, CustomGangwayPacket::handle);
		INSTANCE.registerServerbound(GangwayFrameOffsetPacket.TYPE,
				GangwayFrameOffsetPacket.CODEC, GangwayFrameOffsetPacket::handle);
		INSTANCE.registerServerbound(com.crystaelix.simurail.addon.network.CouplerUsePacket.TYPE,
				com.crystaelix.simurail.addon.network.CouplerUsePacket.CODEC, com.crystaelix.simurail.addon.network.CouplerUsePacket::handle);
		INSTANCE.registerServerbound(CouplerGangwayMenuPacket.TYPE, CouplerGangwayMenuPacket.CODEC, CouplerGangwayMenuPacket::handle);
		if (net.neoforged.fml.ModList.get().isLoaded("electroenergetics")) {
			INSTANCE.registerServerbound(PantographModelPacket.TYPE, PantographModelPacket.CODEC, PantographModelPacket::handle);
			INSTANCE.registerServerbound(PantographTransformPacket.TYPE, PantographTransformPacket.CODEC, PantographTransformPacket::handle);
		}
		INSTANCE.registerServerbound(AutomaticCouplerOffsetPacket.TYPE,
				AutomaticCouplerOffsetPacket.CODEC, AutomaticCouplerOffsetPacket::handle);
		INSTANCE.registerServerbound(SeatOffsetPacket.TYPE,
				SeatOffsetPacket.CODEC, SeatOffsetPacket::handle);
		INSTANCE.registerServerbound(VerticalSuspensionStrengthPacket.TYPE,
				VerticalSuspensionStrengthPacket.CODEC, VerticalSuspensionStrengthPacket::handle);
		INSTANCE.registerServerbound(InertiaSizePacket.TYPE,
				InertiaSizePacket.CODEC, InertiaSizePacket::handle);
		INSTANCE.registerServerbound(RailJointSettingsPacket.TYPE,
				RailJointSettingsPacket.CODEC, RailJointSettingsPacket::handle);
		INSTANCE.registerServerbound(SmokeEmitterSettingsPacket.TYPE,
				SmokeEmitterSettingsPacket.CODEC, SmokeEmitterSettingsPacket::handle);
		INSTANCE.registerServerbound(SmokeEmitterTransformPacket.TYPE,
				SmokeEmitterTransformPacket.CODEC, SmokeEmitterTransformPacket::handle);
		INSTANCE.registerServerbound(BbModelOfferPacket.TYPE,
				BbModelOfferPacket.CODEC, BbModelOfferPacket::handle);
		INSTANCE.registerServerbound(BbModelRequestPacket.TYPE,
				BbModelRequestPacket.CODEC, BbModelRequestPacket::handle);
		INSTANCE.registerServerbound(BbModelUploadChunkPacket.TYPE,
				BbModelUploadChunkPacket.CODEC, BbModelUploadChunkPacket::handle);
		INSTANCE.registerClientbound(BbModelNeedPacket.TYPE,
				BbModelNeedPacket.CODEC, BbModelNeedPacket::handle);
		INSTANCE.registerClientbound(BbModelDownloadChunkPacket.TYPE,
				BbModelDownloadChunkPacket.CODEC, BbModelDownloadChunkPacket::handle);
	}
}

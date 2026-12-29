package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.addon.compat.PhotomancyCompat;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.ModList;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;

import com.crystaelix.simurail.addon.bbmodel.BbModelServerSync;

/**
 * Simurail 附属入口：注册自由转向架、方块、包与服务端配置。
 * Addon entry: free bogies, blocks, packets, and server config.
 */
@Mod(SimurailBrakeWeakener.MOD_ID)
public final class SimurailBrakeWeakener {

	public static final String MOD_ID = "simurail_brake_weakener";

	public SimurailBrakeWeakener(IEventBus modEventBus, ModContainer modContainer) {
		// This category is part of the addon and does not depend on optional mods.
		modEventBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
			FreeBogeyCompat.register();
			PhotomancyCompat.tryRegister();
		}));
		if(ModList.get().isLoaded("create_bb")) {
			SimurailOmiyaCompat.register(modEventBus);
		}
		SimurailBrakeWeakenerBlocks.register(modEventBus);
		SimurailBrakeWeakenerMenus.register(modEventBus);
		SimurailBrakeWeakenerParticles.register(modEventBus);
		SimurailBrakeWeakenerSounds.register(modEventBus);
		SimurailBrakeWeakenerPackets.register();
		if (ModList.get().isLoaded("electroenergetics") && !com.crystaelix.simurail.addon.compat.PantographEditorCompat.AVAILABLE)
			NeoForge.EVENT_BUS.addListener(PantographAppearance::keepWrenchTarget);
		if (modContainer.getModInfo().getVersion().toString().endsWith("-coupler-diag")) {
			CouplerTrace.enable();
			NeoForge.EVENT_BUS.addListener(CouplerTrace::tick);
			NeoForge.EVENT_BUS.addListener(CouplerTrace::stop);
		}
		NeoForge.EVENT_BUS.addListener(CouplerSettings::interact);
		NeoForge.EVENT_BUS.addListener(BbModelServerSync::onServerTick);
		NeoForge.EVENT_BUS.addListener(BbModelServerSync::onLogout);
		NeoForge.EVENT_BUS.addListener(BbModelServerSync::onStop);
		NeoForge.EVENT_BUS.addListener(BogeyRecoveryScheduler::onServerTick);
		NeoForge.EVENT_BUS.addListener(CarEndRecovery::onServerTick);
		NeoForge.EVENT_BUS.addListener(BogeyRecoveryScheduler::onLevelUnload);
		NeoForge.EVENT_BUS.addListener(BogeyRecoveryScheduler::onServerStopped);
		modContainer.registerConfig(ModConfig.Type.SERVER, SimurailBrakeWeakenerConfig.SPEC);
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}

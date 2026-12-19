package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.addon.SimurailBrakeWeakenerBlocks;
import com.crystaelix.simurail.addon.client.bbmodel.BbModelClientSync;
import com.crystaelix.simurail.addon.client.bbmodel.BbModelLibrary;
import com.crystaelix.simurail.addon.client.bbmodel.BogeyVertexBuffer;
import com.crystaelix.simurail.addon.client.bbmodel.TrainModelScene;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;
import com.crystaelix.simurail.addon.client.bbmodel.ModelTexturePack;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.fml.ModList;
import com.crystaelix.simurail.addon.compat.PantographEditorCompat;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/**
 * 客户端入口：粒子、烟雾 GUI、BBModel 上传节拍。
 * Client entry: particles, smoke GUI, and BBModel upload ticks.
 */
@Mod(value = SimurailBrakeWeakener.MOD_ID, dist = Dist.CLIENT)
public final class SimurailBrakeWeakenerClient {

	public SimurailBrakeWeakenerClient(IEventBus modEventBus, net.neoforged.fml.ModContainer container) {
		container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, TrainPassShake.CONFIG);
		NeoForge.EVENT_BUS.addListener(TrainPassShake::angles);
		modEventBus.addListener(DirectionalPuffSmokeParticle::registerParticleProvider);
		modEventBus.addListener(DirectionalPuffSmokeParticle::registerShader);
		NeoForge.EVENT_BUS.addListener(DirectionalPuffSmokeParticle::renderAfterLevel);
		modEventBus.addListener(SmokeEmitterScreen::register);
		modEventBus.addListener(SimurailBrakeWeakenerClient::registerRenderers);
		CouplerHeadModels.register();
		modEventBus.addListener(ModelTexturePack::addPack);
		modEventBus.addListener(BogeyVertexBuffer::registerShader);
		modEventBus.addListener((RegisterClientReloadListenersEvent event) ->
				event.registerReloadListener((ResourceManagerReloadListener) resources -> BbModelLibrary.clear()));
		NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
			BbModelLibrary.clear();
			BbModelClientSync.reset();
			TrainModelScene.clear();
			BbModelLibrary.tickClient();
		});
		if (ModList.get().isLoaded("electroenergetics") && !PantographEditorCompat.AVAILABLE) {
			NeoForge.EVENT_BUS.addListener(PantographModelScreen::interact);
		}
		NeoForge.EVENT_BUS.addListener(TrainModelScene::beginFrame);
		NeoForge.EVENT_BUS.addListener(SimurailBrakeWeakenerClient::onClientTick);
	}

	private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
		event.registerBlockEntityRenderer(SimurailBrakeWeakenerBlocks.SEAT_OFFSET.get(), SeatOffsetRenderer::new);
		event.registerBlockEntityRenderer(SimurailBrakeWeakenerBlocks.CUSTOM_GANGWAY_ENTITY.get(), context -> new CustomGangwayRenderer());
		event.registerBlockEntityRenderer(SimurailBrakeWeakenerBlocks.SMOKE_EMITTER.get(), context -> new SmokeEmitterRenderer());
	}

	private static void onClientTick(ClientTickEvent.Post event) {
		BbModelLibrary.tickClient();
		BbModelClientSync.tick();
		TrainPassShake.tick();
	}
}

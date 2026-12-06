package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import com.crystaelix.simurail.addon.CouplerSettings;

/**
 * 铁镐打开风挡偏移 GUI。
 * Wrench opens the gangway offset screen.
 */
@EventBusSubscriber(modid = SimurailBrakeWeakener.MOD_ID, value = Dist.CLIENT)
public final class GangwayFrameOffsetInteractions {

	private GangwayFrameOffsetInteractions() {}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
		if(!event.getEntity().isLocalPlayer() || (!CouplerSettings.editTool(event.getItemStack()) || event.getEntity().isShiftKeyDown())
				|| !(event.getLevel().getBlockEntity(event.getPos()) instanceof GangwayFrameBlockEntity frame)) {
			return;
		}

		Minecraft.getInstance().setScreen(new GangwayFrameOffsetScreen(event.getPos(), frame));
		event.getEntity().swing(event.getHand());
		event.setCancellationResult(InteractionResult.SUCCESS);
		event.setCanceled(true);
	}
}

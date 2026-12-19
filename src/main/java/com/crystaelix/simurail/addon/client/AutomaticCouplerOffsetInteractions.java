package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.AutomaticCouplerOffset;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import com.crystaelix.simurail.addon.CouplerSettings;

/**
 * 铁镐右键打开车钩偏移 GUI。
 * Right-clicking a coupler with an iron pickaxe opens its offset screen.
 */
@EventBusSubscriber(modid = SimurailBrakeWeakener.MOD_ID, value = Dist.CLIENT)
public final class AutomaticCouplerOffsetInteractions {

	private AutomaticCouplerOffsetInteractions() {}

	// Minecraft repeats use every four ticks. A held press must not re-arm
	// the coupler it just released. The next physical press sets keyUse again.
	public static void consumeBasePress() {
		Minecraft.getInstance().options.keyUse.setDown(false);
	}

	@SubscribeEvent
	public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
		if(!event.getEntity().isLocalPlayer()
				|| (!CouplerSettings.editTool(event.getItemStack()) || event.getEntity().isShiftKeyDown())
				|| !(event.getLevel().getBlockEntity(event.getPos()) instanceof AutomaticCouplerBlockEntity coupler)
				|| !(coupler instanceof AutomaticCouplerOffset offset)) {
			return;
		}

		Minecraft.getInstance().setScreen(new AutomaticCouplerOffsetScreen(event.getPos(), offset));
		event.getEntity().swing(event.getHand());
		event.setCancellationResult(InteractionResult.SUCCESS);
		event.setCanceled(true);
	}
}

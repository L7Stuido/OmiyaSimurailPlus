package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.SeatOffsetBlockEntity;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 扳手右键打开坐垫偏移 GUI，包含潜行状态。
 * Wrench right-click opens the seat offset screen, including while sneaking.
 */
@EventBusSubscriber(modid = SimurailBrakeWeakener.MOD_ID, value = Dist.CLIENT)
public final class SeatOffsetInteractions {

	private SeatOffsetInteractions() {}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
		if(!event.getEntity().isLocalPlayer() || !AllItems.WRENCH.isIn(event.getItemStack())
				|| !(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof SeatBlock)
				|| !(event.getLevel().getBlockEntity(event.getPos()) instanceof SeatOffsetBlockEntity seat)) {
			return;
		}
		Minecraft.getInstance().setScreen(new SeatOffsetScreen(seat));
		event.getEntity().swing(event.getHand());
		event.setCancellationResult(InteractionResult.SUCCESS);
		event.setCanceled(true);
	}
}

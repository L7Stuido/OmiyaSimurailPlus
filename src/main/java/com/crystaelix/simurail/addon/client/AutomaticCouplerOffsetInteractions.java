package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.AutomaticCouplerOffset;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;

import com.crystaelix.simurail.addon.CouplerTrace;
import com.crystaelix.simurail.addon.network.CouplerUsePacket;
import com.crystaelix.simurail.content.SimurailCouplers;
import foundry.veil.api.network.VeilPacketManager;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.InputEvent;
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

	@SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
	public static void observeUse(InputEvent.InteractionKeyMappingTriggered event) {
		if (!event.isUseItem()) return;
		var mc = Minecraft.getInstance();
		var player = mc.player;
		if (player == null || mc.level == null) return;
		if (CouplerTrace.enabled()) CouplerTrace.interaction(player,
				"INPUT hand=" + event.getHand() + " canceled=" + event.isCanceled()
						+ " down=" + mc.options.keyUse.isDown(), mc.hitResult);

		// On SS43 the base hit may never reach RightClickBlock. Only consume
		// a confirmed empty-hand Shibata base press. The server still re-picks.
		if (event.isCanceled() || event.getHand() != InteractionHand.MAIN_HAND
				|| !player.getMainHandItem().isEmpty() || player.isSpectator() || !player.mayBuild()
				|| mc.screen != null || mc.getCameraEntity() != player
				|| !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
				|| !mc.level.hasChunkAt(hit.getBlockPos())
				|| !(mc.level.getBlockEntity(hit.getBlockPos()) instanceof AutomaticCouplerBlockEntity end)
				|| end.isRemoved() || end.getCouplerType() != SimurailCouplers.SHIBATA
				|| !(end instanceof AutomaticCouplerOffset offset) || offset.simurail$dual()
				|| CouplerSettings.actionAt(end, hit.getLocation()) != CouplerSettings.Action.RELEASE_BASE) return;
		event.setCanceled(true);
		event.setSwingHand(true);
		consumeBasePress();
		VeilPacketManager.server().sendPacket(new CouplerUsePacket(hit.getBlockPos(), CouplerSettings.Action.RELEASE_BASE));
		if (CouplerTrace.enabled()) CouplerTrace.interaction(player, "DIRECT sent=RELEASE_BASE", hit);
	}

	@SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
	public static void observeMouse(InputEvent.MouseButton.Pre event) {
		if (!CouplerTrace.enabled()) return;
		var mc = Minecraft.getInstance();
		if (mc.player != null && mc.screen == null && mc.options.keyUse.matchesMouse(event.getButton()))
			CouplerTrace.interaction(mc.player, "MOUSE action=" + event.getAction()
					+ " canceled=" + event.isCanceled(), mc.hitResult);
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

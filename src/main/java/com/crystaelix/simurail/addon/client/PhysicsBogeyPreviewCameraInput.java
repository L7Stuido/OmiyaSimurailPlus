package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.addon.mixin.AbstractSimiScreenAccessor;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyMenuScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

/** Routes viewport gestures to the imported bogey preview. */
@EventBusSubscriber(modid = SimurailBrakeWeakener.MOD_ID, value = Dist.CLIENT)
public final class PhysicsBogeyPreviewCameraInput {
	private PhysicsBogeyPreviewCameraInput() {}

	@SubscribeEvent
	public static void keyPressed(ScreenEvent.KeyPressed.Pre event) {
		if(!(event.getScreen() instanceof PhysicsBogeyMenuScreen)
				|| !(event.getScreen() instanceof PhysicsBogeyPreviewCamera camera)
				|| !camera.simurail$cameraActive() || !camera.simurail$cameraFocused()) return;
		switch(event.getKeyCode()) {
			case GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_D,
					GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT -> event.setCanceled(true);
			case GLFW.GLFW_KEY_R -> {
				camera.simurail$cameraReset();
				event.setCanceled(true);
			}
			default -> { }
		}
	}

	@SubscribeEvent
	public static void mousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
		if(!(event.getScreen() instanceof PhysicsBogeyMenuScreen)
				|| !(event.getScreen() instanceof PhysicsBogeyPreviewCamera camera)
				|| !camera.simurail$cameraActive()) return;
		if(!insidePreview(event.getScreen(), event.getMouseX(), event.getMouseY())) {
			camera.simurail$cameraFocus(false);
			return;
		}
		camera.simurail$cameraFocus(true);
		if(event.getButton() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			camera.simurail$cameraBeginDrag(event.getMouseX(), event.getMouseY());
			event.setCanceled(true);
		}
	}

	@SubscribeEvent
	public static void mouseDragged(ScreenEvent.MouseDragged.Pre event) {
		if(event.getMouseButton() != GLFW.GLFW_MOUSE_BUTTON_LEFT
				|| !(event.getScreen() instanceof PhysicsBogeyPreviewCamera camera)
				|| !camera.simurail$cameraActive() || !camera.simurail$cameraDragging()) return;
		camera.simurail$cameraDrag(event.getMouseX(), event.getMouseY());
		event.setCanceled(true);
	}

	@SubscribeEvent
	public static void mouseReleased(ScreenEvent.MouseButtonReleased.Pre event) {
		if(event.getButton() == GLFW.GLFW_MOUSE_BUTTON_LEFT
				&& event.getScreen() instanceof PhysicsBogeyPreviewCamera camera
				&& camera.simurail$cameraDragging()) {
			camera.simurail$cameraEndDrag();
			event.setCanceled(true);
		}
	}

	private static boolean insidePreview(net.minecraft.client.gui.screens.Screen screen, double x, double y) {
		var layout = (AbstractSimiScreenAccessor)screen;
		int left = layout.simurail$getGuiLeft() + 139;
		int top = layout.simurail$getGuiTop() + 67;
		return x >= left && x < left + 148 && y >= top && y < top + 72;
	}
}

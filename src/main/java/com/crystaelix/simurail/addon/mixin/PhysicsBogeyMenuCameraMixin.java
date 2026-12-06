package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.FreeBogeyCompat;
import com.crystaelix.simurail.addon.client.PhysicsBogeyPreviewCamera;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyMenuScreen;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyOptions;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.Util;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keyboard-panned local view for the imported-model bogey viewport. */
@Mixin(PhysicsBogeyMenuScreen.class)
public abstract class PhysicsBogeyMenuCameraMixin implements PhysicsBogeyPreviewCamera {
	@Shadow @Final PhysicsBogeyOptions options;

	@Unique private String simurail$cameraModel = "";
	@Unique private long simurail$cameraSample = Long.MIN_VALUE;
	@Unique private float simurail$cameraX;
	@Unique private float simurail$cameraY;
	@Unique private float simurail$cameraZ;
	@Unique private float simurail$cameraYaw;
	@Unique private float simurail$cameraPitch;
	@Unique private boolean simurail$cameraFocused;
	@Unique private boolean simurail$cameraDragging;
	@Unique private double simurail$lastMouseX;
	@Unique private double simurail$lastMouseY;

	@Inject(method = "renderPreview", at = @At("HEAD"), require = 0)
	private void simurail$advanceCamera(GuiGraphics graphics, float partialTick, CallbackInfo callback) {
		long now = Util.getMillis();
		CompoundTag extra = options.type == null ? null : options.type.extra();
		String model = extra == null || !FreeBogeyCompat.isFree(extra) ? "" : extra.getString(FreeBogeyCompat.MODEL_ID);
		if(model.isBlank()) {
			simurail$cameraModel = "";
			simurail$cameraSample = now;
			return;
		}
		if(!model.equals(simurail$cameraModel)) {
			simurail$cameraModel = model;
			simurail$cameraX = simurail$cameraY = simurail$cameraZ = 0;
			simurail$cameraYaw = simurail$cameraPitch = 0;
			simurail$cameraSample = now;
			return;
		}

		float elapsed = simurail$cameraSample == Long.MIN_VALUE ? 0
				: Math.min(.05f, Math.max(0, (now - simurail$cameraSample) / 1000f));
		simurail$cameraSample = now;
		if(!simurail$cameraFocused) return;
		long window = Minecraft.getInstance().getWindow().getWindow();
		float right = pressed(window, GLFW.GLFW_KEY_D) ? 1 : 0;
		float left = pressed(window, GLFW.GLFW_KEY_A) ? 1 : 0;
		float up = pressed(window, GLFW.GLFW_KEY_SPACE) ? 1 : 0;
		float down = pressed(window, GLFW.GLFW_KEY_LEFT_SHIFT) || pressed(window, GLFW.GLFW_KEY_RIGHT_SHIFT) ? 1 : 0;
		float back = pressed(window, GLFW.GLFW_KEY_S) ? 1 : 0;
		float forward = pressed(window, GLFW.GLFW_KEY_W) ? 1 : 0;

		float dx = right - left;
		float dy = up - down;
		float dz = back - forward;
		float distance = (float)Math.sqrt(dx * dx + dy * dy + dz * dz);
		if(distance == 0) return;
		float step = 1.5f * elapsed / distance;
		float yaw = (float)Math.toRadians(simurail$cameraYaw);
		float pitch = (float)Math.toRadians(simurail$cameraPitch);
		float sinYaw = (float)Math.sin(yaw), cosYaw = (float)Math.cos(yaw);
		float sinPitch = (float)Math.sin(pitch), cosPitch = (float)Math.cos(pitch);
		simurail$cameraX += (dx * cosYaw - dz * sinYaw * cosPitch) * step;
		simurail$cameraY += (dy + dz * sinPitch) * step;
		simurail$cameraZ += (-dx * sinYaw - dz * cosYaw * cosPitch) * step;
	}

	@Inject(method = "renderPreview", at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", ordinal = 2,
			shift = At.Shift.AFTER), require = 0)
	private void simurail$movePreviewCamera(GuiGraphics graphics, float partialTick, CallbackInfo callback) {
		if(simurail$cameraModel.isBlank()) return;
		PoseStack pose = graphics.pose();
		pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-simurail$cameraYaw));
		pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-simurail$cameraPitch));
		pose.translate(-simurail$cameraX, -simurail$cameraY, -simurail$cameraZ);
	}

	@Inject(method = "renderPreview", at = @At("TAIL"), require = 0)
	private void simurail$cameraHint(GuiGraphics graphics, float partialTick, CallbackInfo callback) {
		if(simurail$cameraModel.isBlank()) return;
		var screen = (AbstractSimiScreenAccessor)(Object)this;
		graphics.drawString(Minecraft.getInstance().font,
				Component.translatable("simurail_brake_weakener.gui.free.preview_camera"),
				screen.simurail$getGuiLeft() + 140, screen.simurail$getGuiTop() + 130, 0xC0C0C0, true);
	}

	@Unique
	private static boolean pressed(long window, int key) {
		return GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS;
	}

	@Unique public boolean simurail$cameraActive() { return !simurail$cameraModel.isBlank(); }
	@Unique public boolean simurail$cameraFocused() { return simurail$cameraFocused; }
	@Unique public boolean simurail$cameraDragging() { return simurail$cameraDragging; }
	@Unique public void simurail$cameraFocus(boolean focused) {
		simurail$cameraFocused = focused;
		if(!focused) simurail$cameraDragging = false;
	}
	@Unique public void simurail$cameraBeginDrag(double x, double y) {
		simurail$cameraDragging = true;
		simurail$lastMouseX = x;
		simurail$lastMouseY = y;
	}
	@Unique public void simurail$cameraDrag(double x, double y) {
		simurail$cameraYaw += (float)((x - simurail$lastMouseX) * .45);
		simurail$cameraPitch = Math.max(-85, Math.min(85,
				simurail$cameraPitch + (float)((y - simurail$lastMouseY) * .45)));
		simurail$lastMouseX = x;
		simurail$lastMouseY = y;
	}
	@Unique public void simurail$cameraEndDrag() { simurail$cameraDragging = false; }
	@Unique public void simurail$cameraReset() {
		simurail$cameraX = simurail$cameraY = simurail$cameraZ = 0;
		simurail$cameraYaw = simurail$cameraPitch = 0;
	}
}

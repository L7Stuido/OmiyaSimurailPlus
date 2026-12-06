package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.FreeBogeyRenderer;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.trains.bogey.BogeySizes.BogeySize;
import com.simibubi.create.content.trains.bogey.BogeyStyle;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 方块渲染器画多轴外观，Flywheel 开启时仍补 BBModel。
 * Block renderer draws extra axles; still overlay BBModel when Flywheel is on.
 */
@Mixin(PhysicsBogeyRenderer.class)
public abstract class PhysicsBogeyRendererFreeAxlesMixin {

	/* Flywheel owns shaft and connector instances and then returns before
	 * style.render. Imported meshes must still be drawn here with the BER
	 * camera-relative pose, including when visualization is enabled. */
	@Inject(method = "renderSafe", at = @At("HEAD"), require = 0)
	private void simurail$bindAnimationClock(PhysicsBogeyBlockEntity be, float partialTick, PoseStack pose,
			MultiBufferSource buffers, int light, int overlay, CallbackInfo callbackInfo) {
		com.crystaelix.simurail.addon.FreeBogeyAnimationClock.bind(be, partialTick);
	}

	@Inject(method = "renderSafe", at = @At("RETURN"), require = 0)
	private void simurail$unbindAnimationClock(PhysicsBogeyBlockEntity be, float partialTick, PoseStack pose,
			MultiBufferSource buffers, int light, int overlay, CallbackInfo callbackInfo) {
		com.crystaelix.simurail.addon.FreeBogeyAnimationClock.unbind();
	}

	@Inject(method = "renderSafe", at = @At(value = "INVOKE", target =
			"Ldev/engine_room/flywheel/api/visualization/VisualizationManager;supportsVisualization(Lnet/minecraft/world/level/LevelAccessor;)Z",
			shift = At.Shift.BEFORE), require = 0)
	private void simurail$renderImported(PhysicsBogeyBlockEntity be, float partialTick, PoseStack pose,
			MultiBufferSource buffers, int light, int overlay, CallbackInfo callbackInfo) {
		CompoundTag data = be.getBogeyData();
		if(!FreeBogeyRenderer.hasRenderableImportedModel(data)
				|| !simurail$supportsVisualization(be.getLevel())) {
			return;
		}

		pose.pushPose();
		try {
			FreeBogeyRenderer.applyPivotTransform(be, partialTick, pose);
			var type = be.getOptions().type;
			FreeBogeyRenderer.render(type.style(), type.size(), partialTick, pose, buffers, light, overlay,
					be.getWheelAngle(partialTick), data, false, be);
		}
		finally {
			pose.popPose();
		}
	}

	@Redirect(method = "renderSafe", at = @At(value = "INVOKE", target =
			"Lcom/simibubi/create/content/trains/bogey/BogeyStyle;render(Lcom/simibubi/create/content/trains/bogey/BogeySizes$BogeySize;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IIFLnet/minecraft/nbt/CompoundTag;Z)V"), require = 0)
	private void simurail$renderFree(BogeyStyle style, BogeySize size, float partialTick, PoseStack pose,
			MultiBufferSource buffers, int light, int overlay, float wheelAngle, CompoundTag data,
			boolean upsideDown, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) PhysicsBogeyBlockEntity be) {
		FreeBogeyRenderer.render(style, size, partialTick, pose, buffers, light, overlay, wheelAngle, data,
				upsideDown, be);
	}

	@Unique
	private static boolean simurail$supportsVisualization(Level level) {
		try {
			Class<?> type = Class.forName("dev.engine_room.flywheel.api.visualization.VisualizationManager");
			Object result = type.getMethod("supportsVisualization",
					Class.forName("net.minecraft.world.level.LevelAccessor")).invoke(null, level);
			return result instanceof Boolean enabled && enabled;
		}
		catch(ReflectiveOperationException | LinkageError | RuntimeException ignored) {
			return false;
		}
	}
}

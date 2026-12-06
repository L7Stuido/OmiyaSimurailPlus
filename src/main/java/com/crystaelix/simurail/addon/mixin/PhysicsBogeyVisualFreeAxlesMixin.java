package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.FreeBogeyCompat;
import com.crystaelix.simurail.addon.FreeBogeyRenderer;
import com.crystaelix.simurail.api.bogey.BogeySubtype;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyVisual;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.trains.bogey.BogeySizes.BogeySize;
import com.simibubi.create.content.trains.bogey.BogeyStyle;
import com.simibubi.create.content.trains.bogey.BogeyVisual;
import net.minecraft.nbt.CompoundTag;
import java.util.function.Consumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Flywheel 多轴实例；有 BBModel 时隐藏原轴。
 * Flywheel extra-axle instances; hide stock axles when a BBModel is present.
 */
@Mixin(PhysicsBogeyVisual.class)
public abstract class PhysicsBogeyVisualFreeAxlesMixin {
	/*
	 * PhysicsBogeyVisual uses Create's Flywheel API directly.  There is no
	 * BogeyStyle#render call in beginFrame (the old redirect therefore never
	 * matched); the only render operation is BogeyVisual#update.  Redirect that
	 * call and update one additional BogeyVisual per configured axle.  Keeping
	 * each axle as a normal Create visual preserves Sable/Flywheel lighting,
	 * crumbling and deletion semantics.
	 */
	@Shadow private BogeySubtype type;
	@Shadow private BogeyVisual pivot;
	@Unique private BogeySubtype simurail$extraType;
	@Unique private BogeyVisual[] simurail$extraPivots = new BogeyVisual[0];
	@Unique private boolean simurail$bbmodelActive;
	/* Keep the light value supplied by PhysicsBogeyVisual itself.  The helper
	 * used by Simurail's current ShaftVisual base class is not declared on the
	 * mixin target, so shadowing it is rejected by Mixin at runtime.  Redirecting
	 * the existing BogeyVisual.updateLight calls is both version-safe and avoids
	 * reaching into Flywheel's inherited implementation details. */
	@Unique private int simurail$packedLight;
	@Unique private boolean simurail$hasPackedLight;

	@Redirect(method = "beginFrame", at = @At(value = "INVOKE", target =
			"Lcom/simibubi/create/content/trains/bogey/BogeyVisual;updateLight(I)V"), require = 0)
	private void simurail$captureBeginLight(BogeyVisual visual, int light) {
		simurail$packedLight = light;
		simurail$hasPackedLight = true;
		if(visual != null) visual.updateLight(light);
		for(BogeyVisual extra : simurail$extraPivots) {
			if(extra != null) extra.updateLight(light);
		}
	}

	@Redirect(method = "updateLight", at = @At(value = "INVOKE", target =
			"Lcom/simibubi/create/content/trains/bogey/BogeyVisual;updateLight(I)V"), require = 0)
	private void simurail$captureUpdateLight(BogeyVisual visual, int light) {
		simurail$packedLight = light;
		simurail$hasPackedLight = true;
		if(visual != null) visual.updateLight(light);
		for(BogeyVisual extra : simurail$extraPivots) {
			if(extra != null) extra.updateLight(light);
		}
	}

	@Redirect(method = "beginFrame", at = @At(value = "INVOKE", target =
			"Lcom/simibubi/create/content/trains/bogey/BogeyVisual;update(Lnet/minecraft/nbt/CompoundTag;FLcom/mojang/blaze3d/vertex/PoseStack;)V"), require = 0)
	private void simurail$updateFree(BogeyVisual visual, CompoundTag data, float wheelAngle, PoseStack pose) {
		/* Imported meshes are drawn by the BER. Hide every Flywheel bogey
		 * instance while a model is selected so stock axles can be toggled from
		 * the same buffer path the GUI preview uses. Shafts and connectors stay
		 * on this visual. */
		if(FreeBogeyRenderer.hasRenderableImportedModel(data)
				|| FreeBogeyCompat.isAnimated(data) && !FreeBogeyCompat.showAxles(data)) {
			if(visual != null) visual.hide();
			simurail$clearExtraPivots();
			simurail$bbmodelActive = true;
			return;
		}
		if(simurail$bbmodelActive) {
			simurail$bbmodelActive = false;
			simurail$clearExtraPivots();
			// The target has already recreated a live pivot for the changed type.
			// Fall through so the current frame updates the native free-bogey
			// appearance immediately instead of waiting for another type change.
		}
		if(visual == null) {
			// The target recreates its pivot after a visual type change. Avoid
			// dereferencing a transiently absent pivot in the meantime.
			return;
		}
		if(!FreeBogeyCompat.isFree(data) || visual != pivot || type == null) {
			// Preserve the original call for all existing bogey types.
			visual.update(data, wheelAngle, pose);
			simurail$clearExtraPivots();
			return;
		}

		int count = FreeBogeyCompat.axleCount(data);
		simurail$ensureExtraPivots(count);
		for(int i = 0; i < count; ++i) {
			BogeyVisual axle = i == 0 ? visual : simurail$extraPivots[i - 1];
			if(axle == null) {
				continue;
			}
			pose.pushPose();
			FreeBogeyRenderer.applyAxleTransform(data, pose, i);
			axle.update(data, wheelAngle, pose);
			pose.popPose();
		}
	}

	@Unique
	private void simurail$ensureExtraPivots(int count) {
		int extraCount = Math.max(0, count - 1);
		if(simurail$extraType == type && simurail$extraPivots.length == extraCount) {
			return;
		}
		simurail$clearExtraPivots();
		simurail$extraType = type;
		if(extraCount == 0 || type == null) {
			simurail$extraPivots = new BogeyVisual[0];
			return;
		}
		BogeyStyle style = type.style();
		BogeySize size = type.size();
		BogeyVisual[] created = new BogeyVisual[extraCount];
		for(int i = 0; i < extraCount; ++i) {
			try {
				created[i] = simurail$createVisual(style, size);
				if(created[i] != null && simurail$hasPackedLight) {
					created[i].updateLight(simurail$packedLight);
				}
			}
			catch(RuntimeException ignored) {
				// A style may not provide a Flywheel visual for this size.  Keep the
				// original pivot alive and simply omit that extra axle.
				created[i] = null;
			}
		}
		simurail$extraPivots = created;
	}

	@Unique
	private void simurail$clearExtraPivots() {
		for(BogeyVisual extra : simurail$extraPivots) {
			if(extra != null) {
				extra.delete();
			}
		}
		simurail$extraPivots = new BogeyVisual[0];
		simurail$extraType = null;
	}

	/**
	 * Flywheel's API is bundled inside Create's jar-in-jar and is not exposed to
	 * the addon's common compile classpath. Resolve the inherited context and
	 * invoke createVisual reflectively; this also keeps the mixin loadable when
	 * another Create version does not expose the same visual API.
	 */
	@Unique
	private BogeyVisual simurail$createVisual(BogeyStyle style, BogeySize size) {
		try {
			Class<?> owner = PhysicsBogeyVisual.class;
			Object context = null;
			while(owner != null && context == null) {
				try {
					var field = owner.getDeclaredField("visualizationContext");
					field.setAccessible(true);
					context = field.get(this);
				}
				catch(NoSuchFieldException ignored) {
					owner = owner.getSuperclass();
				}
			}
			if(context == null) {
				return null;
			}
			Class<?> contextType = Class.forName("dev.engine_room.flywheel.api.visualization.VisualizationContext");
			var method = BogeyStyle.class.getMethod("createVisual", BogeySize.class, contextType, float.class,
				boolean.class);
			return (BogeyVisual)method.invoke(style, size, context, 0.0f, false);
		}
		catch(ReflectiveOperationException | LinkageError | RuntimeException ignored) {
			return null;
		}
	}

	@Inject(method = "collectCrumblingInstances", at = @At("TAIL"), require = 0)
	@SuppressWarnings({ "rawtypes", "unchecked" })
	private void simurail$collectExtraCrumbling(Consumer consumer, CallbackInfo callbackInfo) {
		for(BogeyVisual extra : simurail$extraPivots) {
			if(extra != null) {
				extra.collectCrumblingInstances(consumer);
			}
		}
	}

	@Inject(method = "_delete", at = @At("HEAD"), require = 0)
	private void simurail$deleteExtraPivots(CallbackInfo callbackInfo) {
		simurail$bbmodelActive = false;
		simurail$clearExtraPivots();
	}
}

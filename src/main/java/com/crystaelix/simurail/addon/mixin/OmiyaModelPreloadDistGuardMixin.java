package com.crystaelix.simurail.addon.mixin;

import java.lang.reflect.InvocationTargetException;

import com.mojang.logging.LogUtils;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;

import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 专用服务端跳过 Omiya 模型预加载。
 * Skip Omiya model preload on a dedicated server.
 */
@Mixin(targets = "com.weido.create_bb.BlocksBogies")
@Pseudo
public abstract class OmiyaModelPreloadDistGuardMixin {

	@Unique private static final Logger LOGGER = LogUtils.getLogger();

	@Redirect(
			method = "onCtor",
			at = @At(value = "INVOKE",
					target = "Lcom/weido/create_bb/renderers/OmiyaModelContext;preload()V"),
			require = 0)
	private static void simurail$preloadModelsOnSupportedDist() {
		if(FMLEnvironment.dist == Dist.DEDICATED_SERVER) {
			LOGGER.warn("Skipping Omiya B&B client model preload on the dedicated server");
			return;
		}

		try {
			Class<?> context = Class.forName("com.weido.create_bb.renderers.OmiyaModelContext");
			context.getMethod("preload").invoke(null);
		}
		catch (ReflectiveOperationException | LinkageError exception) {
			Throwable cause = exception instanceof InvocationTargetException invocation
					? invocation.getCause() : exception;
			LOGGER.warn("Skipping Omiya B&B model preload because its optional client hook is unavailable",
					cause);
		}
	}
}

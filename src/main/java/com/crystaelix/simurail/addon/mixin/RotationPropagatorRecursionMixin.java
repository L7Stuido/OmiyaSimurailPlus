package com.crystaelix.simurail.addon.mixin;

import com.simibubi.create.content.kinetics.RotationPropagator;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 旧回生网络会让 propagateNewSource 在两个转速之间来回覆盖，递归爆栈。
 * Cap leftover regen graphs so Create cannot recurse forever.
 */
@Mixin(RotationPropagator.class)
public abstract class RotationPropagatorRecursionMixin {

	@Unique
	private static final ThreadLocal<Integer> simurail$depth = ThreadLocal.withInitial(() -> 0);

	@Inject(method = "propagateNewSource", at = @At("HEAD"), cancellable = true, require = 0)
	private static void simurail$enter(KineticBlockEntity currentTE, CallbackInfo callbackInfo) {
		int depth = simurail$depth.get() + 1;
		simurail$depth.set(depth);
		if(depth > 64) {
			callbackInfo.cancel();
		}
	}

	@Inject(method = "propagateNewSource", at = @At("RETURN"), require = 0)
	private static void simurail$leave(KineticBlockEntity currentTE, CallbackInfo callbackInfo) {
		int depth = simurail$depth.get() - 1;
		if(depth <= 0) {
			simurail$depth.remove();
		}
		else {
			simurail$depth.set(depth);
		}
	}
}

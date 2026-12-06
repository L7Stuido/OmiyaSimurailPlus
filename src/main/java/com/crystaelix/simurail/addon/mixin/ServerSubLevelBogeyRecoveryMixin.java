package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.BogeyRecoveryScheduler;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ServerSubLevel.class, remap = false)
public abstract class ServerSubLevelBogeyRecoveryMixin {
	@Inject(method = "prePhysicsTick", at = @At("HEAD"), require = 1)
	private void simurail$restoreUnregisteredBogeys(SubLevelPhysicsSystem system, RigidBodyHandle handle,
			double timeStep, CallbackInfo callbackInfo) {
		BogeyRecoveryScheduler.beforePhysics((ServerSubLevel)(Object)this, handle, timeStep);
	}
}

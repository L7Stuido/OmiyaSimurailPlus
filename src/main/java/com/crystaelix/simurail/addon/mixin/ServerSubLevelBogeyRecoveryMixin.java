package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.BogeyPhysicsStep;
import com.crystaelix.simurail.addon.BogeyRecoveryScheduler;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Unique;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ServerSubLevel.class, remap = false)
public abstract class ServerSubLevelBogeyRecoveryMixin implements BogeyPhysicsStep {
	// A game tick can have several physics steps. Keep this local to this body
	// and sample lazily so sublevels without bogeys do no extra physics reads.
	@Unique private boolean simurail$inPhysicsStep;
	@Unique private double simurail$stepMass;
	@Unique private Vector3dc simurail$stepGravity;

	@Inject(method = "prePhysicsTick", at = @At("HEAD"), require = 1)
	private void simurail$restoreUnregisteredBogeys(SubLevelPhysicsSystem system, RigidBodyHandle handle,
			double timeStep, CallbackInfo callbackInfo) {
		simurail$stepMass = Double.NaN;
		simurail$stepGravity = null;
		simurail$inPhysicsStep = true;
		BogeyRecoveryScheduler.beforePhysics((ServerSubLevel)(Object)this, handle, timeStep);
	}

	@Inject(method = "prePhysicsTick", at = @At("RETURN"), require = 1)
	private void simurail$endPhysicsStep(SubLevelPhysicsSystem system, RigidBodyHandle handle,
			double timeStep, CallbackInfo callbackInfo) {
		simurail$inPhysicsStep = false;
	}

	@Override
	public double simurail$bodyMass() {
		if(simurail$inPhysicsStep && Double.isFinite(simurail$stepMass)) return simurail$stepMass;
		var tracker = ((ServerSubLevel)(Object)this).getMassTracker();
		double mass = tracker == null ? Double.NaN : tracker.getMass();
		if(simurail$inPhysicsStep && mass > 0) simurail$stepMass = mass;
		return mass;
	}

	@Override
	public Vector3dc simurail$bodyGravity() {
		if(simurail$inPhysicsStep && simurail$stepGravity != null) return simurail$stepGravity;
		var gravity = DimensionPhysicsData.getGravity(((ServerSubLevel)(Object)this).getLevel());
		if(simurail$inPhysicsStep) simurail$stepGravity = gravity;
		return gravity;
	}
}

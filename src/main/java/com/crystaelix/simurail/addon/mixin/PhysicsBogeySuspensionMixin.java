package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.BogeyPhysicsStep;
import com.crystaelix.simurail.addon.PhysicsBogeyVerticalSuspension;
import com.crystaelix.simurail.addon.SimurailBrakeWeakenerConfig;
import com.crystaelix.simurail.addon.VerticalSuspensionSupport;
import com.crystaelix.simurail.config.SimurailConfig;
import com.crystaelix.simurail.config.SimurailPhysicsConfig;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyOptions;

import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintHandle;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.HolderLookup;
import org.joml.Vector3d;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 可选覆盖 Simurail 竖向弹簧刚度。
 * Optionally override Simurail's LINEAR_Y spring stiffness.
 */
@Mixin(targets = "com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity")
public abstract class PhysicsBogeySuspensionMixin implements PhysicsBogeyVerticalSuspension {

	@Unique private static final String simurail$SUSPENSION_KEY = "simurail_vertical_suspension_strength";
	@Unique private static final Logger simurail$SUSPENSION_LOG = LoggerFactory.getLogger("simurail_brake_weakener.suspension");

	@Shadow @Final protected PhysicsBogeyOptions options;
	@Shadow protected GenericConstraintHandle motorJoint;
	@Shadow protected abstract boolean isActive();

	@Unique private volatile int simurail$verticalSuspensionStrength = DEFAULT_STRENGTH;
	@Unique private final VerticalSuspensionSupport simurail$suspensionSupport = new VerticalSuspensionSupport();
	@Unique private GenericConstraintHandle simurail$lastSuspensionMotor;
	@Unique private boolean simurail$bridgingContact;
	@Unique private volatile int simurail$pitchMM;
	@Unique private final Vector3d simurail$localVelocity = new Vector3d();
	@Unique private double simurail$previousSpeed = Double.NaN;
	@Unique private double simurail$filteredAcceleration;

	@Override
	public int simurail$getVerticalSuspensionStrength() {
		return simurail$verticalSuspensionStrength;
	}

	@Override
	public void simurail$setVerticalSuspensionStrength(int strength) {
		int sanitized = PhysicsBogeyVerticalSuspension.clampStrength(strength);
		if(simurail$verticalSuspensionStrength == sanitized) {
			return;
		}
		simurail$verticalSuspensionStrength = sanitized;

		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		Level level = bogey.getLevel();
		if(level != null && !level.isClientSide() && !bogey.isRemoved()) {
			bogey.setChanged();
			try {
				bogey.sendData();
			}
			catch(RuntimeException ignored) {
				// A chunk can unload after the server accepted an options packet.
			}
		}
	}

	@Inject(method = "write", at = @At("TAIL"), require = 0)
	private void simurail$writeVerticalSuspension(CompoundTag tag, HolderLookup.Provider registries,
			boolean clientPacket, CallbackInfo callbackInfo) {
		tag.putInt(simurail$SUSPENSION_KEY, simurail$verticalSuspensionStrength);
		if (simurail$pitchMM > 0) tag.putInt("OmiyaPitchMM", simurail$pitchMM);
	}

	@Inject(method = "writeSafe", at = @At("TAIL"), require = 0)
	private void simurail$writeSafeVerticalSuspension(CompoundTag tag, HolderLookup.Provider registries,
			CallbackInfo callbackInfo) {
		tag.putInt(simurail$SUSPENSION_KEY, simurail$verticalSuspensionStrength);
		if (simurail$pitchMM > 0) tag.putInt("OmiyaPitchMM", simurail$pitchMM);
	}

	@Inject(method = "read", at = @At("TAIL"), require = 0)
	private void simurail$readVerticalSuspension(CompoundTag tag, HolderLookup.Provider registries,
			boolean clientPacket, CallbackInfo callbackInfo) {
		simurail$pitchMM = Math.clamp(tag.getInt("OmiyaPitchMM"), 0, 50);
		if(tag.contains(simurail$SUSPENSION_KEY, Tag.TAG_INT)) {
			simurail$verticalSuspensionStrength = PhysicsBogeyVerticalSuspension.clampStrength(
					tag.getInt(simurail$SUSPENSION_KEY));
		}
	}

	@Unique private void simurail$resetPitch() {
		simurail$previousSpeed = Double.NaN;
		simurail$filteredAcceleration = 0;
	}

	// Work in the car frame so opposite-facing bogies and reversed vehicles
	// agree. The wheel pivot remains constrained to the rails by Simurail.
	@Unique private double simurail$pitchTarget(PhysicsBogeyBlockEntity bogey, ServerSubLevel body,
			RigidBodyHandle handle, double dt) {
		if (dt > 0.1) {
			simurail$resetPitch();
			return 0;
		}
		var pose = body.logicalPose();
		handle.getLinearVelocity(simurail$localVelocity);
		pose.orientation().transformInverse(simurail$localVelocity);
		var axis = bogey.getFacing().getAxis();
		double speed = axis.choose(simurail$localVelocity.x, 0.0, simurail$localVelocity.z);
		var center = pose.rotationPoint();
		var pos = bogey.getBlockPos();
		double arm = axis.choose(pos.getX() + 0.5 - center.x(), 0.0, pos.getZ() + 0.5 - center.z());
		if (!Double.isFinite(speed) || Math.abs(arm) < 0.5) {
			simurail$resetPitch();
			return 0;
		}
		double previous = simurail$previousSpeed;
		simurail$previousSpeed = speed;
		if (!Double.isFinite(previous)) return 0;
		// DP applies impulses once per game tick. Filter the full change
		// before limiting it so physics substeps do not change the gain.
		double acceleration = (speed - previous) / dt;
		if (Math.abs(speed) < 0.015 && Math.abs(previous) < 0.015) acceleration = 0;
		simurail$filteredAcceleration += (acceleration - simurail$filteredAcceleration) * dt / (0.18 + dt);
		simurail$filteredAcceleration = Math.clamp(simurail$filteredAcceleration, -2.0, 2.0);
		double travel = Math.clamp(simurail$filteredAcceleration * simurail$pitchMM / 1000.0, -0.055, 0.055);
		return -Math.signum(arm) * travel;
	}

	// RETURN also covers the early return when one axle temporarily loses track.
	// TAIL only visits the final return and cannot restore that disabled motor.
	@Inject(method = "updateForces", at = @At("RETURN"), require = 1)
	private void simurail$applyVerticalSuspension(ServerSubLevel subLevel, RigidBodyHandle handle,
			double timeStep, CallbackInfo callbackInfo) {
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		if(simurail$lastSuspensionMotor != motorJoint) {
			simurail$suspensionSupport.reset();
			simurail$lastSuspensionMotor = motorJoint;
			simurail$resetPitch();
		}
		boolean enabled = SimurailBrakeWeakenerConfig.ADDON_SUSPENSION_OVERRIDE_ENABLED.get()
				&& options.enabled && options.allowVerticalOffset && motorJoint != null && motorJoint.isValid();
		boolean active = isActive();
		boolean hasTrack = bogey.hasTrack();
		boolean support = simurail$suspensionSupport.update(enabled, active, hasTrack, timeStep);
		boolean bridging = support && !active;
		if(bridging != simurail$bridgingContact) {
			simurail$SUSPENSION_LOG.debug("Vertical contact bridge {} at {}: bothOnTrack={}, anyOnTrack={}",
					bridging ? "started" : "ended", bogey.getBlockPos(), active, hasTrack);
			simurail$bridgingContact = bridging;
		}
		if(!support) {
			simurail$resetPitch();
			return;
		}

		try {
			SimurailPhysicsConfig config = SimurailConfig.server().physics;
			double frequency = config.bogeyVerticalSpringFrequency.get();
			double dampingRate = config.bogeyVerticalSpringDampingRate.get();
			double maxForce = config.bogeyVerticalSpringMaxForce.get();
			double strength = simurail$verticalSuspensionStrength / 100.0D;
			if(!Double.isFinite(frequency) || frequency <= 0 || !Double.isFinite(dampingRate)
					|| dampingRate < 0 || !Double.isFinite(maxForce) || maxForce <= 0
					|| !Double.isFinite(strength) || strength <= 0) {
				return;
			}

			double stiffness = VerticalSuspensionSupport.stiffness(frequency, strength);
			double damping = VerticalSuspensionSupport.damping(frequency, dampingRate, strength);
			// Upstream disables all motors when either axle loses contact, even
			// though the remaining contact still permits +/-0.5 block suspension
			// travel. Restore only vertical support during the bounded gap; do not
			// change isActive(), rail contacts, lateral motors, or derailment limits.
			if(Double.isFinite(stiffness) && Double.isFinite(damping)) {
				double target = 0;
				if (simurail$pitchMM > 0) {
					// Loaded BP101 pivots deflect 0.24 m at k=55 and g=11.
					// Scale the measured preload with weight and spring rate.
					double gravity = Math.abs(((BogeyPhysicsStep)subLevel).simurail$bodyGravity().y());
					double preload = Math.min(0.4, 0.24 * (gravity / 11) * (55 / stiffness));
					target = simurail$pitchTarget(bogey, subLevel, handle, timeStep) - preload;
				}
				motorJoint.setMotor(ConstraintJointAxis.LINEAR_Y, target, stiffness, damping, true, maxForce);
			}
		}
		catch(RuntimeException ignored) {
			// Sable can invalidate a joint while its sub-level is unloading.
			simurail$suspensionSupport.reset();
		}
	}
}

package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.BogeyPhysicsStep;
import com.crystaelix.simurail.addon.PhysicsBogeyRailJoint;
import com.crystaelix.simurail.addon.RailJointKeys;
import com.crystaelix.simurail.addon.SimurailBrakeWeakenerConfig;
import com.crystaelix.simurail.addon.PhysicsBogeyTelemetry;
import com.crystaelix.simurail.api.math.Frame3d;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyAxle;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.crystaelix.simurail.api.track.TrackSegment;

import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.ryanhcode.sable.api.physics.mass.MassData;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;

/**
 * 可选的附属黏着限幅、滚动阻力、空转视觉与遥测。
 * Optional addon adhesion clamp, rolling resistance, spin visuals, and telemetry.
 */
@Mixin(PhysicsBogeyAxle.class)
public abstract class PhysicsBogeyAxleAdhesionMixin {

	@Unique private static final double simurail$MAX_SAFE_TIME_STEP = 0.25D;

	@Shadow @Final protected PhysicsBogeyBlockEntity bogey;
	@Shadow @Final protected boolean logicalFront;
	@Shadow protected double speed;
	@Shadow protected double targetSpeed;
	@Shadow protected double visualSpeed;
	@Shadow @Final protected Frame3d bogeyForceFrame;
	@Shadow @Final protected Frame3d globalAxleFrame;
	@Shadow @Final protected Vector3d globalAxleVel;
	@Shadow @Final protected Vector3d globalTrackVel;
	@Shadow protected TrackSegment trackSegment;
	@Shadow @Final protected Vector3d queuedTractionForce;
	@Shadow @Final protected Vector3d queuedBrakeForce;

	@Unique private ServerSubLevel simurail$adhesionSubLevel;
	@Unique private double simurail$adhesionTimeStep;
	@Unique private double simurail$tractionRequestImpulse;
	@Unique private double simurail$tractionRequestDirection;
	// Local to one limitBrakeAndTraction invocation. DP hooks both the
	// coefficient and resistance helpers by descriptor.
	@Unique private double simurail$loadMass;
	@Unique private double simurail$normalGravity;
	@Unique private int simurail$loadAxles;
	@Unique private double simurail$loadPerAxle;
	@Unique private final Vector3d simurail$bodyPointVelocity = new Vector3d();
	@Unique private final Vector3d simurail$bodyPointOffset = new Vector3d();
	@Unique private final Vector3d simurail$bodyAngularVelocity = new Vector3d();
	@Unique private final Vector3d simurail$bodyPointAngularVelocity = new Vector3d();
	@Unique private final Vector3d simurail$localRelativeVelocity = new Vector3d();
	@Unique private final Vector3d simurail$localTrackVelocity = new Vector3d();
	@Unique private double simurail$axleSampledSpeed;
	@Unique private double simurail$authoritativeSpeed;
	@Unique private double simurail$trackPointSpeed;
	@Unique private TrackSegment simurail$jointPreviousSegment;

	@Inject(method = "updateTrack", at = @At("HEAD"), require = 0)
	private void simurail$captureTrackSegment(ServerSubLevel subLevel, double timeStep,
			CallbackInfo callbackInfo) {
		simurail$jointPreviousSegment = trackSegment;
	}

	@Inject(method = "updateTrackForces", at = @At("HEAD"), require = 0)
	private void simurail$beginAdhesionStep(ServerSubLevel subLevel, double timeStep, CallbackInfo callbackInfo) {
		simurail$adhesionSubLevel = subLevel;
		simurail$adhesionTimeStep = simurail$sanitizeTimeStep(timeStep);
		simurail$tractionRequestImpulse = 0;
		simurail$tractionRequestDirection = 0;
	}

	/**
	 * Simurail samples the pivot rigid body before Rapier resolves the current
	 * tick. At a crawl this can leave a stale non-zero axle speed after the
	 * sub-level has already stopped. Sable's pose-derived velocity is therefore
	 * retained as a low-speed physics fallback. It is also the correct rolling
	 * speed for a visual wheel: it includes the axle point's angular velocity and
	 * removes the velocity of a moving rail.
	 */
	@Inject(method = "updateTrack", at = @At("TAIL"), require = 0)
	private void simurail$syncAuthoritativeTrackSpeed(ServerSubLevel subLevel, double timeStep,
			CallbackInfo callbackInfo) {
		double axleSampledSpeed = speed;
		double bodyPointSpeed = simurail$sampleBodyPointSpeed(subLevel);
		// latestLinearVelocity belongs to the containing train body, not the
		// Simurail bogey pivot. Keep Simurail's axle sample while moving; only use
		// the body sample to clear a stale crawl speed after the train stops.
		double authoritativeSpeed = axleSampledSpeed;
		if(Double.isFinite(bodyPointSpeed)
				&& (!Double.isFinite(axleSampledSpeed)
						|| Math.abs(axleSampledSpeed) < 0.05D && Math.abs(bodyPointSpeed) >= 0.05D)) {
			authoritativeSpeed = bodyPointSpeed;
		}
		if(Double.isFinite(authoritativeSpeed)) {
			speed = Math.abs(authoritativeSpeed) < 1E-3 ? 0 : authoritativeSpeed;
		}

		simurail$axleSampledSpeed = axleSampledSpeed;
		simurail$authoritativeSpeed = speed;
		if(bogey instanceof PhysicsBogeyTelemetry telemetry) {
			telemetry.simurail$recordKinematicTelemetry(speed, axleSampledSpeed,
					bodyPointSpeed, simurail$trackPointSpeed);
		}
		if(simurail$jointPreviousSegment != trackSegment
				&& bogey instanceof PhysicsBogeyRailJoint joint) {
			joint.simurail$onAxleTrackChanged(logicalFront, RailJointKeys.of(simurail$jointPreviousSegment),
					RailJointKeys.of(trackSegment), speed);
		}
	}

	@Unique
	private double simurail$sampleBodyPointSpeed(ServerSubLevel subLevel) {
		if(subLevel == null || trackSegment == null || bogeyForceFrame == null
				|| globalAxleFrame == null || !simurail$isFiniteVector(subLevel.latestLinearVelocity)
				|| !simurail$isFiniteVector(globalAxleFrame.position)
				|| !simurail$isFiniteVector(bogeyForceFrame.direction)
				|| !simurail$isFiniteVector(globalTrackVel)) {
			simurail$trackPointSpeed = 0;
			return Double.NaN;
		}

		try {
			// Only exact zero is invariant under rotation. Keep sampling even
			// the slowest roll, moving rails and rotation around a fixed center.
			boolean fixedTrack = simurail$isZero(globalTrackVel);
			boolean rotating = simurail$isFiniteVector(subLevel.latestAngularVelocity)
					&& !simurail$isZero(subLevel.latestAngularVelocity);
			simurail$trackPointSpeed = 0;
			if(fixedTrack && !rotating && simurail$isZero(subLevel.latestLinearVelocity)) return 0;

			simurail$bodyPointVelocity.set(subLevel.latestLinearVelocity);
			if(rotating
					&& simurail$isFiniteVector(subLevel.logicalPose().position())) {
				simurail$bodyPointOffset.set(globalAxleFrame.position).sub(subLevel.logicalPose().position());
				simurail$bodyAngularVelocity.set(subLevel.latestAngularVelocity);
				simurail$bodyAngularVelocity.cross(simurail$bodyPointOffset, simurail$bodyPointAngularVelocity);
				if(simurail$isFiniteVector(simurail$bodyPointAngularVelocity)) {
					simurail$bodyPointVelocity.add(simurail$bodyPointAngularVelocity);
				}
			}

			if(!fixedTrack) {
				simurail$localTrackVelocity.set(globalTrackVel);
				subLevel.logicalPose().transformNormalInverse(simurail$localTrackVelocity);
				simurail$trackPointSpeed = simurail$localTrackVelocity.dot(bogeyForceFrame.direction);
				simurail$bodyPointVelocity.sub(globalTrackVel);
			}
			subLevel.logicalPose().transformNormalInverse(simurail$bodyPointVelocity,
					simurail$localRelativeVelocity);
			double pointSpeed = simurail$localRelativeVelocity.dot(bogeyForceFrame.direction);
			return Double.isFinite(pointSpeed) ? pointSpeed : Double.NaN;
		}
		catch(RuntimeException ignored) {
			simurail$trackPointSpeed = 0;
			return Double.NaN;
		}
	}

	@ModifyArg(
			method = "updateTrackForces",
			at = @At(
					value = "INVOKE",
					target = "Ldev/ryanhcode/sable/api/physics/force/QueuedForceGroup;applyAndRecordPointForce(Lorg/joml/Vector3dc;Lorg/joml/Vector3dc;)V",
					ordinal = 0
			),
			index = 1,
			require = 0
	)
	private Vector3dc simurail$captureTractionRequest(Vector3dc requested) {
		if(!simurail$isFiniteVector(requested) || bogeyForceFrame == null
				|| !simurail$isFiniteVector(bogeyForceFrame.direction)) {
			simurail$tractionRequestImpulse = 0;
			simurail$tractionRequestDirection = 0;
			return requested;
		}

		double length = requested.length();
		double direction = requested.dot(bogeyForceFrame.direction);
		if(Double.isFinite(length) && length >= 0 && Double.isFinite(direction)) {
			simurail$tractionRequestImpulse = length;
			simurail$tractionRequestDirection = direction;
		}
		else {
			simurail$tractionRequestImpulse = 0;
			simurail$tractionRequestDirection = 0;
		}
		return requested;
	}

	@ModifyArg(
			method = "updateTrackForces",
			at = @At(
					value = "INVOKE",
					target = "Ldev/ryanhcode/sable/api/physics/force/QueuedForceGroup;applyAndRecordPointForce(Lorg/joml/Vector3dc;Lorg/joml/Vector3dc;)V",
					ordinal = 1
			),
			index = 1,
			require = 0
	)
	private Vector3dc simurail$limitBrakeAndTraction(Vector3dc requestedBrake) {
		if(!(requestedBrake instanceof Vector3d brakeForce) || simurail$adhesionSubLevel == null
				|| simurail$adhesionTimeStep <= 0 || !Double.isFinite(simurail$tractionRequestImpulse)
				|| queuedTractionForce == null || queuedBrakeForce == null) {
			return requestedBrake;
		}

		boolean limit = SimurailBrakeWeakenerConfig.ADDON_ADHESION_LIMITER_ENABLED.get();
		if(limit || speed != 0) simurail$prepareAxleLoad();
		if(!limit) {
			simurail$addRunningResistance(queuedTractionForce);
			if(bogey instanceof PhysicsBogeyTelemetry telemetry) {
				telemetry.simurail$recordAdhesionTelemetry(simurail$tractionRequestImpulse,
						queuedTractionForce.length(), brakeForce.length(), 0, 0, false, false, false, visualSpeed);
			}
			return requestedBrake;
		}
		double peakImpulse = simurail$adhesionImpulse(SimurailBrakeWeakenerConfig.RAIL_ADHESION_PEAK.get());
		double requestedBrakeImpulse = brakeForce.length();
		if(!Double.isFinite(requestedBrakeImpulse) || requestedBrakeImpulse < 0 || !Double.isFinite(peakImpulse)
				|| peakImpulse <= 0) {
			return requestedBrake;
		}

		double requestedTotal = simurail$tractionRequestImpulse + requestedBrakeImpulse;
		if(!Double.isFinite(requestedTotal)) {
			return requestedBrake;
		}
		double adhesionLimit = peakImpulse;
		if(requestedTotal > peakImpulse) {
			double slidingImpulse = simurail$adhesionImpulse(SimurailBrakeWeakenerConfig.RAIL_ADHESION_SLIDING.get());
			if(Double.isFinite(slidingImpulse) && slidingImpulse > 0) {
				adhesionLimit = Math.min(peakImpulse, slidingImpulse);
			}
		}

		double tractionImpulse = Math.min(simurail$tractionRequestImpulse, adhesionLimit);
		double brakeImpulse = Math.min(requestedBrakeImpulse, Math.max(0, adhesionLimit - tractionImpulse));
		brakeImpulse = simurail$limitLowSpeedBrakeImpulse(brakeImpulse);
		simurail$setMagnitude(queuedTractionForce, tractionImpulse);
		simurail$setMagnitude(queuedBrakeForce, brakeImpulse);
		simurail$addRunningResistance(queuedTractionForce);
		boolean wheelSpin = simurail$applyWheelSpin(peakImpulse, requestedBrakeImpulse);
		boolean wheelLock = !wheelSpin && simurail$applyWheelLock(peakImpulse, requestedBrakeImpulse);
		if(bogey instanceof PhysicsBogeyTelemetry telemetry) {
			telemetry.simurail$recordAdhesionTelemetry(simurail$tractionRequestImpulse,
					queuedTractionForce.length(), queuedBrakeForce.length(), adhesionLimit,
					simurail$loadPerAxle, requestedTotal > peakImpulse, wheelSpin, wheelLock, visualSpeed);
		}
		return queuedBrakeForce;
	}

	/**
	 * Simurail renders a wheel from an axle's visual speed. The body still only
	 * receives the sliding-adhesion force above, while this over-speed makes a
	 * loss of traction visible at the wheel.
	 */
	@Unique
	private boolean simurail$applyWheelSpin(double peakImpulse, double requestedBrakeImpulse) {
		if(!SimurailBrakeWeakenerConfig.WHEEL_SPIN_ENABLED.get() || !Double.isFinite(peakImpulse)
				|| peakImpulse <= 1E-9 || simurail$tractionRequestImpulse <= requestedBrakeImpulse
				|| !Double.isFinite(speed) || !Double.isFinite(targetSpeed)
				|| Math.abs(targetSpeed) <= Math.abs(speed) * 1.02) {
			return false;
		}

		double demandRatio = simurail$tractionRequestImpulse / peakImpulse;
		double activationRatio = SimurailBrakeWeakenerConfig.WHEEL_SPIN_ACTIVATION_RATIO.get();
		double maximumMultiplier = SimurailBrakeWeakenerConfig.WHEEL_SPIN_MAX_SPEED_MULTIPLIER.get();
		if(!Double.isFinite(demandRatio) || !Double.isFinite(activationRatio) || !Double.isFinite(maximumMultiplier)
				|| activationRatio < 1 || maximumMultiplier < 1 || demandRatio < activationRatio) {
			return false;
		}

		double fullRatio = Math.max(activationRatio + 1E-3,
				SimurailBrakeWeakenerConfig.WHEEL_SPIN_FULL_RATIO.get());
		if(!Double.isFinite(fullRatio) || fullRatio <= activationRatio) {
			return false;
		}
		double spinProgress = Math.clamp((demandRatio - activationRatio) / (fullRatio - activationRatio), 0, 1);
		double speedMultiplier = 1 + (maximumMultiplier - 1) * spinProgress;
		double minimumSurfaceSpeed = SimurailBrakeWeakenerConfig.WHEEL_SPIN_MIN_SURFACE_SPEED.get();
		if(!Double.isFinite(minimumSurfaceSpeed) || minimumSurfaceSpeed < 0) {
			minimumSurfaceSpeed = 0;
		}
		double surfaceSpeed = Math.max(Math.abs(speed), minimumSurfaceSpeed) * speedMultiplier;
		double tractionSign = Math.signum(simurail$tractionRequestDirection);
		if(tractionSign == 0 || !Double.isFinite(surfaceSpeed)) {
			return false;
		}

		visualSpeed = tractionSign * surfaceSpeed;
		return true;
	}

	/**
	 * A brake can lock a rolling wheel after its demand exceeds peak adhesion.
	 * The body receives the lower sliding-adhesion force above; this method only
	 * supplies the corresponding reduced wheel rotation for rendering.
	 */
	@Unique
	private boolean simurail$applyWheelLock(double peakImpulse, double requestedBrakeImpulse) {
		if(!SimurailBrakeWeakenerConfig.WHEEL_LOCK_ENABLED.get() || !Double.isFinite(peakImpulse)
				|| peakImpulse <= 1E-9 || !Double.isFinite(requestedBrakeImpulse)
				|| requestedBrakeImpulse <= 0 || simurail$tractionRequestImpulse > requestedBrakeImpulse * 0.25D
				|| !Double.isFinite(speed)) {
			return false;
		}

		double minimumTrainSpeed = SimurailBrakeWeakenerConfig.WHEEL_LOCK_MIN_SPEED.get();
		if(!Double.isFinite(minimumTrainSpeed) || minimumTrainSpeed <= 0 || Math.abs(speed) < minimumTrainSpeed) {
			return false;
		}

		double demandRatio = requestedBrakeImpulse / peakImpulse;
		double activationRatio = SimurailBrakeWeakenerConfig.WHEEL_LOCK_ACTIVATION_RATIO.get();
		double fullRatio = SimurailBrakeWeakenerConfig.WHEEL_LOCK_FULL_RATIO.get();
		double minimumSpeedMultiplier = SimurailBrakeWeakenerConfig.WHEEL_LOCK_MIN_SPEED_MULTIPLIER.get();
		if(!Double.isFinite(demandRatio) || !Double.isFinite(activationRatio) || !Double.isFinite(fullRatio)
				|| !Double.isFinite(minimumSpeedMultiplier) || activationRatio < 1 || fullRatio <= activationRatio
				|| minimumSpeedMultiplier < 0 || minimumSpeedMultiplier > 1 || demandRatio < activationRatio) {
			return false;
		}

		double lockProgress = Math.clamp((demandRatio - activationRatio) / (fullRatio - activationRatio), 0, 1);
		double speedMultiplier = 1 - (1 - minimumSpeedMultiplier) * lockProgress;
		double lockedWheelSpeed = Math.abs(speed) * speedMultiplier;
		if(!Double.isFinite(lockedWheelSpeed)) {
			return false;
		}

		visualSpeed = Math.copySign(lockedWheelSpeed, speed);
		return true;
	}

	@Unique
	private void simurail$prepareAxleLoad() {
		simurail$loadMass = 0;
		simurail$loadPerAxle = 0;
		try {
			var body = (BogeyPhysicsStep)simurail$adhesionSubLevel;
			double mass = body.simurail$bodyMass();
			if(!Double.isFinite(mass) || mass <= 0 || bogeyForceFrame == null
					|| !simurail$isFiniteVector(bogeyForceFrame.vertical)) return;
			Vector3dc gravity = body.simurail$bodyGravity();
			if(!simurail$isFiniteVector(gravity)) return;

			// Contacts in the same body need not share a normal or bogey group.
			simurail$normalGravity = Math.abs(gravity.dot(bogeyForceFrame.vertical));
			simurail$loadAxles = simurail$axleCount();
			simurail$loadMass = mass;
			double load = mass * simurail$normalGravity / simurail$loadAxles;
			if(Double.isFinite(load) && load > 0) simurail$loadPerAxle = load;
		}
		catch(RuntimeException ignored) {
			// Sable can briefly invalidate a sub-level while a train is unloaded.
		}
	}

	@Unique
	private double simurail$adhesionImpulse(double coefficient) {
		if(simurail$adhesionTimeStep <= 0) {
			return 0;
		}

		double normalLoadPerAxle = simurail$loadPerAxle;
		double conditionMultiplier = SimurailBrakeWeakenerConfig.RAIL_CONDITION_MULTIPLIER.get();
		if(normalLoadPerAxle <= 0 || !Double.isFinite(coefficient) || coefficient < 0
				|| !Double.isFinite(conditionMultiplier) || conditionMultiplier < 0) {
			return 0;
		}
		double effectiveCoefficient = Math.max(0, coefficient * conditionMultiplier);
		double impulse = normalLoadPerAxle * effectiveCoefficient * simurail$adhesionTimeStep;
		return Double.isFinite(impulse) && impulse > 0 ? impulse : 0;
	}

	@Unique
	private void simurail$addRunningResistance(Vector3d tractionForce) {
		try {
			if(speed == 0 || !Double.isFinite(speed) || simurail$loadMass <= 0
					|| !simurail$isFiniteVector(bogeyForceFrame.direction)) return;
			int axleCount = simurail$loadAxles;
			double massPerAxle = simurail$loadMass / axleCount;
			double normalGravity = simurail$normalGravity;
			double rollingCoefficient = SimurailBrakeWeakenerConfig.ROLLING_RESISTANCE.get();
			double aerodynamicCoefficient = SimurailBrakeWeakenerConfig.AERODYNAMIC_DRAG.get();
			double fadeSpeed = SimurailBrakeWeakenerConfig.LOW_SPEED_RESISTANCE_FADE_SPEED.get();
			if(!Double.isFinite(normalGravity) || !Double.isFinite(rollingCoefficient)
					|| !Double.isFinite(aerodynamicCoefficient) || !Double.isFinite(fadeSpeed)
					|| rollingCoefficient < 0 || aerodynamicCoefficient < 0 || fadeSpeed <= 0) {
				return;
			}
			// A constant rolling force can cross zero in one physics step and become a static brake.
			double rollingFade = Math.clamp(Math.abs(speed) / fadeSpeed, 0, 1);
			double rolling = rollingCoefficient * massPerAxle * normalGravity * rollingFade;
			double aerodynamic = aerodynamicCoefficient * speed * Math.abs(speed) / axleCount;
			double resistanceImpulse = (rolling * Math.signum(speed) + aerodynamic) * simurail$adhesionTimeStep;
			if(Double.isFinite(resistanceImpulse)) {
				tractionForce.fma(-resistanceImpulse, bogeyForceFrame.direction);
			}
		}
		catch(RuntimeException ignored) {
			// A train can be removed between the physics and server ticks.
		}
	}

	/**
	 * The stock axle computes braking as an impulse and can remove more velocity
	 * than the train has left in one server physics step. Share the remaining
	 * stopping budget across the train's axles while it is creeping, so velocity
	 * approaches zero instead of crossing it and appearing locked.
	 */
	@Unique
	private double simurail$limitLowSpeedBrakeImpulse(double brakeImpulse) {
		if(!Double.isFinite(brakeImpulse) || brakeImpulse <= 0 || !Double.isFinite(speed)
				|| speed == 0 || simurail$adhesionSubLevel == null || bogeyForceFrame == null
				|| simurail$adhesionTimeStep <= 0) {
			return brakeImpulse;
		}

		double fadeSpeed = SimurailBrakeWeakenerConfig.LOW_SPEED_BRAKE_FADE_SPEED.get();
		double stopFactor = SimurailBrakeWeakenerConfig.LOW_SPEED_BRAKE_STOP_FACTOR.get();
		if(!Double.isFinite(fadeSpeed) || fadeSpeed <= 0 || !Double.isFinite(stopFactor)
				|| stopFactor <= 0 || Math.abs(speed) >= fadeSpeed) {
			return brakeImpulse;
		}

		try {
			MassData massData = simurail$adhesionSubLevel.getMassTracker();
			if(massData == null) {
				return brakeImpulse;
			}
			double inverseMass = massData.getInverseNormalMass(bogeyForceFrame.position,
					bogeyForceFrame.direction);
			if(!Double.isFinite(inverseMass) || inverseMass <= 1E-12) {
				return brakeImpulse;
			}

			double speedShare = Math.abs(speed) * stopFactor / simurail$loadAxles;
			double safeImpulse = speedShare / inverseMass;
			if(!Double.isFinite(safeImpulse) || safeImpulse < 0) {
				return brakeImpulse;
			}

			// Fade smoothly into the cap instead of introducing a new force step at
			// the configured speed boundary.
			double fade = Math.clamp(Math.abs(speed) / fadeSpeed, 0, 1);
			return Math.min(brakeImpulse * fade, safeImpulse);
		}
		catch(RuntimeException ignored) {
			return brakeImpulse;
		}
	}

	@Unique
	private static void simurail$setMagnitude(Vector3d force, double magnitude) {
		if(force == null || !Double.isFinite(magnitude) || magnitude < 0) {
			return;
		}
		double length = force.length();
		if(Double.isFinite(length) && length > 1E-9) {
			force.mul(magnitude / length);
		}
		else if(magnitude == 0 || !Double.isFinite(length)) {
			force.zero();
		}
	}

	@Unique
	private static boolean simurail$isZero(Vector3dc vector) {
		return vector.x() == 0 && vector.y() == 0 && vector.z() == 0;
	}

	@Unique
	private static boolean simurail$isFiniteVector(Vector3dc vector) {
		return vector != null && Double.isFinite(vector.x()) && Double.isFinite(vector.y())
				&& Double.isFinite(vector.z());
	}

	@Unique
	private int simurail$axleCount() {
		try {
			var group = bogey == null ? null : bogey.getGroup();
			if(group == null || group.bogeys == null) return 1;
			return Math.max(1, group.bogeys.size() * 2);
		}
		catch(RuntimeException ignored) {
			return 1;
		}
	}

	@Unique
	private static double simurail$sanitizeTimeStep(double timeStep) {
		if(!Double.isFinite(timeStep) || timeStep <= 0) {
			return 0;
		}
		return Math.min(timeStep, simurail$MAX_SAFE_TIME_STEP);
	}
}

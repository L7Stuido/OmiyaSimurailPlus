package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.FreeBogeyCompat;
import com.crystaelix.simurail.addon.PhysicsBogeyRailJoint;
import com.crystaelix.simurail.addon.RailJointKeys;
import com.crystaelix.simurail.addon.network.RunningJointPacket;
import com.crystaelix.simurail.addon.RailJointSchedule;
import com.crystaelix.simurail.addon.SimurailBrakeWeakenerSounds;
import com.crystaelix.simurail.api.bogey.BogeySubtype;
import com.crystaelix.simurail.config.SimurailConfig;
import com.crystaelix.simurail.config.SimurailPhysicsConfig;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyOptions;

import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintHandle;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.createmod.catnip.animation.LerpedFloat;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 过轨声按视觉轴数错开；摇晃叠在摆式倾斜上，不施加垂向颠簸。
 * Visual-axle clicks and roll sway on ANGULAR_X, without vertical impulses.
 */
@Mixin(targets = "com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity", priority = 1200)
public abstract class PhysicsBogeyRailJointMixin implements PhysicsBogeyRailJoint {

	@Unique private static final String simurail$MODE_KEY = "simurail_rail_joint_mode";
	@Unique private static final String simurail$BUMP_KEY = "simurail_joint_bump_strength";
	@Unique private static final String simurail$SWAY_KEY = "simurail_joint_sway_strength";
	@Unique private static final double simurail$MIN_CLICK_SPEED = RailJointSchedule.MIN_SPEED;

	@Shadow @Final protected PhysicsBogeyOptions options;
	@Shadow @Final protected LerpedFloat lerpedCurvature;
	@Shadow protected GenericConstraintHandle motorJoint;
	@Shadow protected abstract boolean isActive();

	@Unique private volatile int simurail$railJointMode = DEFAULT_MODE;
	@Unique private volatile int simurail$jointSwayStrength = DEFAULT_SWAY;
	@Unique private final RailJointSchedule<Object> simurail$jointSchedule = new RailJointSchedule<>();
	@Unique private String simurail$jointProfile = "";
	@Unique private boolean simurail$customJoint;
	@Unique private double simurail$swayPos;
	@Unique private double simurail$swayVel;

	@Override
	public int simurail$getRailJointMode() {
		return simurail$railJointMode;
	}

	@Override
	public void simurail$setRailJointMode(int mode) {
		int sanitized = PhysicsBogeyRailJoint.clampMode(mode);
		if(simurail$railJointMode == sanitized) {
			return;
		}
		simurail$railJointMode = sanitized;
		simurail$jointSchedule.setMode(sanitized);
		simurail$markJointChanged();
	}

	@Override
	public int simurail$getJointSwayStrength() {
		return simurail$jointSwayStrength;
	}

	@Override
	public void simurail$setJointSwayStrength(int strength) {
		int sanitized = PhysicsBogeyRailJoint.clampSway(strength);
		if(simurail$jointSwayStrength == sanitized) {
			return;
		}
		simurail$jointSwayStrength = sanitized;
		simurail$markJointChanged();
	}

	@Override
	public void simurail$onAxleTrackChanged(boolean logicalFront, Object previousEdge, Object currentEdge,
			double speed) {
		if(!options.enabled || !isActive() || simurail$railJointMode != MODE_SEAMED
				|| previousEdge == null || currentEdge == null
				|| previousEdge.equals(currentEdge) || !Double.isFinite(speed)
				|| Math.abs(speed) < simurail$MIN_CLICK_SPEED) {
			return;
		}
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		Level level = bogey.getLevel();
		if(level == null || level.isClientSide() || bogey.isRemoved()) {
			return;
		}
		Object joint = RailJointKeys.jointNode(previousEdge, currentEdge);
		if(joint == null) {
			return;
		}
		simurail$jointSchedule.setMode(simurail$railJointMode);
		simurail$jointSchedule.cross(joint, logicalFront, speed, simurail$visualAxlePositions());
	}

	@Inject(method = "write", at = @At("TAIL"), require = 0)
	private void simurail$writeRailJoint(CompoundTag tag, HolderLookup.Provider registries,
			boolean clientPacket, CallbackInfo callbackInfo) {
		tag.putInt(simurail$MODE_KEY, simurail$railJointMode);
		tag.remove(simurail$BUMP_KEY);
		tag.putInt(simurail$SWAY_KEY, simurail$jointSwayStrength);
	}

	@Inject(method = "writeSafe", at = @At("TAIL"), require = 0)
	private void simurail$writeSafeRailJoint(CompoundTag tag, HolderLookup.Provider registries,
			CallbackInfo callbackInfo) {
		tag.putInt(simurail$MODE_KEY, simurail$railJointMode);
		tag.remove(simurail$BUMP_KEY);
		tag.putInt(simurail$SWAY_KEY, simurail$jointSwayStrength);
	}

	@Inject(method = "read", at = @At("TAIL"), require = 0)
	private void simurail$readRailJoint(CompoundTag tag, HolderLookup.Provider registries,
			boolean clientPacket, CallbackInfo callbackInfo) {
		if(tag.contains(simurail$MODE_KEY, Tag.TAG_INT)) {
			int mode = PhysicsBogeyRailJoint.clampMode(tag.getInt(simurail$MODE_KEY));
			simurail$railJointMode = mode;
			simurail$jointSchedule.setMode(mode);
		}
		// Legacy bump values are deliberately ignored, including pasted blueprints.
		if(tag.contains(simurail$SWAY_KEY, Tag.TAG_INT)) {
			simurail$jointSwayStrength = PhysicsBogeyRailJoint.clampSway(tag.getInt(simurail$SWAY_KEY));
		}
	}

	@Inject(method = "tick", at = @At("TAIL"), require = 0)
	private void simurail$playRailJointClicks(CallbackInfo callbackInfo) {
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		Level level = bogey.getLevel();
		if(level == null || level.isClientSide()) {
			return;
		}
		simurail$jointSchedule.setMode(simurail$railJointMode);
		if(bogey.isRemoved() || !options.enabled || !isActive()) {
			simurail$jointSchedule.reset();
			return;
		}
		int clicks = simurail$jointSchedule.drainReady(bogey.getMovementSpeed());
		for(int i = 0; i < clicks; i++) {
			simurail$playClick(level, bogey);
		}
	}

	@Inject(method = "updateAxles", at = @At("HEAD"), require = 1)
	private void simurail$advanceJointDistance(ServerSubLevel subLevel, RigidBodyHandle handle,
			double timeStep, CallbackInfo callbackInfo) {
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		Level level = bogey.getLevel();
		simurail$jointSchedule.setMode(simurail$railJointMode);
		if(level == null || level.isClientSide() || !options.enabled || !isActive()) {
			simurail$jointSchedule.reset();
			return;
		}
		double step = Double.isFinite(timeStep) && timeStep > 0 ? Math.min(timeStep, 0.25D) : 0;
		simurail$jointSchedule.advance(bogey.getMovementSpeed(), step,
				simurail$visualAxleSpacing(), level.getRandom()::nextDouble);
	}

	@Inject(method = "updateForces", at = @At("TAIL"), require = 0)
	private void simurail$applyRailJointShake(ServerSubLevel subLevel, RigidBodyHandle handle,
			double timeStep, CallbackInfo callbackInfo) {
		if(!options.enabled || !isActive() || motorJoint == null || !motorJoint.isValid()) {
			simurail$swayPos = 0;
			simurail$swayVel = 0;
			return;
		}
		double step = Double.isFinite(timeStep) && timeStep > 0 ? Math.min(timeStep, 0.25D) : 0;
		double extraRoll = step > 0 ? simurail$tickSway(step) : 0;
		if(extraRoll == 0) {
			return;
		}
		try {
			simurail$overlayRollMotor(extraRoll);
		}
		catch(RuntimeException ignored) {
		}
	}

	@Unique
	private double simurail$tickSway(double timeStep) {
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		double speed = Math.abs(bogey.getMovementSpeed());
		double strength = simurail$jointSwayStrength / 100.0D;
		if(!Double.isFinite(speed) || !Double.isFinite(strength) || strength <= 0
				|| speed < simurail$MIN_CLICK_SPEED) {
			simurail$swayVel *= Math.exp(-timeStep * 8);
			simurail$swayPos *= Math.exp(-timeStep * 8);
			if(Math.abs(simurail$swayPos) < 1E-4) {
				simurail$swayPos = 0;
				simurail$swayVel = 0;
			}
			return 0;
		}
		Level level = bogey.getLevel();
		double noise = level == null ? 0 : (level.getRandom().nextDouble() * 2 - 1);
		simurail$swayVel += (noise * 18 - simurail$swayPos * 10 - simurail$swayVel * 2.2) * timeStep;
		simurail$swayPos = Math.clamp(simurail$swayPos + simurail$swayVel * timeStep, -1, 1);
		double speedFactor = Math.min(speed / 8.0D, 1.5D);
		double amplitude = Math.min(PhysicsBogeyBlockEntity.ANGULAR_X_LIMIT * 0.95D,
				PhysicsBogeyBlockEntity.ANGULAR_X_LIMIT * 0.6D * strength * speedFactor);
		return amplitude * simurail$swayPos;
	}

	@Unique
	private void simurail$overlayRollMotor(double extraRoll) {
		SimurailPhysicsConfig config = SimurailConfig.server().physics;
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		double kLateral = lerpedCurvature.getValue();
		double speed = bogey.getMovementSpeed();
		double centAcc = speed * speed * kLateral;
		double tilt = Math.clamp(Math.atan(centAcc * options.getTiltStrength() * 0.1D),
				-PhysicsBogeyBlockEntity.TILT_LIMIT, PhysicsBogeyBlockEntity.TILT_LIMIT);
		double roll = Math.clamp(-tilt + extraRoll,
				-PhysicsBogeyBlockEntity.ANGULAR_X_LIMIT, PhysicsBogeyBlockEntity.ANGULAR_X_LIMIT);
		double multiplier = config.bogeyRollSpringMomentMultiplier.get();
		double frequency = config.bogeyRollSpringFrequency.get();
		double dampingRate = config.bogeyRollSpringDampingRate.get();
		double stiffness = multiplier * frequency * frequency;
		double damping = multiplier * frequency * dampingRate * 2;
		double maxTorque = config.bogeyRollSpringMaxTorque.get();
		if(Double.isFinite(stiffness) && Double.isFinite(damping) && Double.isFinite(maxTorque)
				&& maxTorque > 0) {
			motorJoint.setMotor(ConstraintJointAxis.ANGULAR_X, roll, stiffness, damping, true, maxTorque);
		}
	}

	@Unique
	private void simurail$playClick(Level level, PhysicsBogeyBlockEntity bogey) {
		try {
			float speed = (float)Math.abs(bogey.getMovementSpeed());
			float volume = Mth.clamp(speed * 0.08F, 0.15F, 0.55F);
			float pitch = 0.92F + level.getRandom().nextFloat() * 0.16F;
			CompoundTag extra = options.type == null ? null : options.type.extra();
			String profile = extra == null ? "" : extra.getString("omiya_audio_profile");
			if (!profile.equals(simurail$jointProfile)) {
				simurail$jointProfile = profile;
				simurail$customJoint = RunningJointPacket.hasJoint(profile);
			}
			if (simurail$customJoint && RunningJointPacket.send(bogey, volume, pitch)) return;
			level.playSound(null, bogey.getBlockPos(), SimurailBrakeWeakenerSounds.RAIL_JOINT.get(),
					SoundSource.NEUTRAL, volume, pitch);
		}
		catch(RuntimeException ignored) {
		}
	}

	@Unique
	private int simurail$visualAxleCount() {
		BogeySubtype type = options.type;
		if(type == null) {
			return 2;
		}
		CompoundTag extra = type.extra();
		if(FreeBogeyCompat.isFree(extra)) {
			return FreeBogeyCompat.axleCount(extra);
		}
		return Math.max(1, type.axleCount());
	}

	@Unique
	private double simurail$visualAxleSpacing() {
		BogeySubtype type = options.type;
		if(type == null) {
			return 1;
		}
		CompoundTag extra = type.extra();
		if(FreeBogeyCompat.isFree(extra)) {
			return FreeBogeyCompat.axleSpacing(extra, type.visualAxleSpacing());
		}
		double spacing = type.visualAxleSpacing();
		return Double.isFinite(spacing) && spacing > 1E-3 ? spacing : 1;
	}

	@Unique
	private double[] simurail$visualAxlePositions() {
		BogeySubtype type = options.type;
		if(type != null) {
			if(FreeBogeyCompat.isFree(type.extra())) {
				return FreeBogeyCompat.axlePositions(type.extra());
			}
			double[] positions = type.axlePositions();
			if(positions != null && positions.length > 0) {
				return positions;
			}
		}
		int count = simurail$visualAxleCount();
		double spacing = simurail$visualAxleSpacing();
		double[] positions = new double[count];
		for(int i = 0; i < count; i++) {
			positions[i] = i * spacing;
		}
		return positions;
	}

	@Unique
	private void simurail$markJointChanged() {
		PhysicsBogeyBlockEntity bogey = (PhysicsBogeyBlockEntity)(Object)this;
		Level level = bogey.getLevel();
		if(level != null && !level.isClientSide() && !bogey.isRemoved()) {
			bogey.setChanged();
			try {
				bogey.sendData();
			}
			catch(RuntimeException ignored) {
			}
		}
	}
}

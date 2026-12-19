package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.AutomaticCouplerOffset;
import com.crystaelix.simurail.addon.CouplerEquipment;
import com.crystaelix.simurail.addon.CouplerBuffer;
import com.crystaelix.simurail.config.SimurailConfig;
import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintHandle;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import com.crystaelix.simurail.addon.CarEndRecovery;
import com.crystaelix.simurail.addon.CouplerLengths;
import com.crystaelix.simurail.addon.CouplerTargets;
import com.crystaelix.simurail.addon.OffsetRenderState;
import com.crystaelix.simurail.addon.OffsetRenderUtil;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import com.crystaelix.simurail.addon.OffsetGangwayCollisions;
import com.crystaelix.simurail.addon.GangwayCollisionOwners;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.Pose3d;

import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.crystaelix.simurail.api.coupler.CouplerType;
import com.crystaelix.simurail.content.SimurailCouplers;
import net.minecraft.util.Mth;

/**
 * 把持久偏移叠到车钩外形、端点与 NBT。
 * Apply persistent offset to coupler shape, endpoints, and NBT.
 */
@Mixin(AutomaticCouplerBlockEntity.class)
public abstract class AutomaticCouplerOffsetMixin implements AutomaticCouplerOffset {

	@Shadow protected GenericConstraintHandle joint;
	@Shadow protected double lastJointLength;
	@Shadow @Final protected Vector3d localJointPos;
	@Shadow @Final protected Vector3d localPartnerJointPos;
	@Unique private double simurail$captureGap;
	@Unique private double simurail$initialCompression;
	@Unique private volatile CouplerBuffer simurail$buffer = CouplerBuffer.NATIVE;
	@Unique private GenericConstraintHandle simurail$bufferJoint;
	@Unique private CouplerBuffer simurail$lastLocal, simurail$lastRemote;
	@Unique private double simurail$restLength;

	public CouplerBuffer simurail$buffer() { return simurail$buffer; }
	public void simurail$buffer(CouplerBuffer value) { simurail$buffer = value; }

	// Simurail creates the joint and refreshes its two local frames. Only the
	// joint owner sets the longitudinal motor during capture and on edits.
	@Inject(method = "sable$physicsTick", at = @At("TAIL"), require = 1)
	private void simurail$applyBuffer(ServerSubLevel body, RigidBodyHandle handle, double dt, CallbackInfo ci) {
		if (joint == null || !joint.isValid()) {
			simurail$bufferJoint = null;
			return;
		}
		var end = (AutomaticCouplerBlockEntity)(Object)this;
		var peer = end.getCouplerPartner();
		if (peer == null) return;
		var remote = end.getLevel().getBlockEntity(peer) instanceof AutomaticCouplerOffset offset
				? offset.simurail$buffer() : CouplerBuffer.NATIVE;
		var local = simurail$buffer;
		boolean current = simurail$bufferJoint == joint && simurail$restLength == lastJointLength;
		boolean changed = !current || simurail$lastLocal != local || simurail$lastRemote != remote;
		if (!changed && simurail$captureGap == 0 && simurail$initialCompression == 0) return;
		simurail$bufferJoint = joint;
		simurail$restLength = lastJointLength;
		simurail$lastLocal = local;
		simurail$lastRemote = remote;
		var buffer = local.paired(remote);
		double travel, omega, ratio;
		if (buffer.travel() == 0) {
			simurail$captureGap = 0;
			simurail$initialCompression = 0;
			if (!current) return;
			var config = SimurailConfig.server().physics;
			travel = 0.5;
			omega = config.couplerSpringFrequency.get();
			ratio = config.couplerSpringDampingRate.get();
		} else {
			travel = buffer.travel() / 1000.0;
			omega = 2 * Math.PI * buffer.frequency() / 100.0;
			ratio = buffer.damping() / 100.0;
			// Native search can latch up to 187.5 mm before contact. Starting
			// a short hard limit there would pull both cars together instantly.
			double scale = end.getFacing().getAxis() == Direction.Axis.Z
					? body.logicalPose().scale().z() : body.logicalPose().scale().x();
			double gap = localJointPos.distance(localPartnerJointPos) * scale - lastJointLength;
			if (changed) {
				simurail$captureGap = Math.max(0, gap);
				simurail$initialCompression = Math.max(0, -gap - travel);
			}
			// A loaded save or a shorter setting can already be past the stop.
			simurail$initialCompression = Math.max(0, Math.min(-gap - travel, simurail$initialCompression));
			simurail$captureGap = Math.max(0, Math.min(gap, simurail$captureGap - dt * 0.35));
			if (simurail$captureGap > 0) ratio *= 0.15;
		}
		var axis = ConstraintJointAxis.LINEAR_X;
		joint.setLimit(axis, lastJointLength - travel - simurail$initialCompression,
				lastJointLength + Math.max(travel, simurail$captureGap));
		joint.setMotor(axis, lastJointLength + simurail$captureGap, omega * omega, 2 * omega * ratio, false, 0);
	}

	@Unique private boolean simurail$collisionIndexed;
	@Unique private static final String simurail$OFFSET_X_KEY = "simurail_brake_weakener_coupler_offset_x";
	@Unique private static final String simurail$OFFSET_Y_KEY = "simurail_brake_weakener_coupler_offset_y";
	@Unique private static final String simurail$OFFSET_Z_KEY = "simurail_brake_weakener_coupler_offset_z";

	@Shadow public abstract double getCouplerLength();
	@Shadow protected int color;
	@Shadow protected CouplerType type;
	@Unique private boolean simurail$dual;
	@Unique private CouplerEquipment simurail$equipment = CouplerEquipment.DEFAULT;
	@Unique private boolean simurail$inhibited;
	@Unique private float simurail$contact, simurail$previousContact;
	@Unique private boolean simurail$contactInitialized;
	public float simurail$contactPose(float tick) {
		return Mth.lerp(tick,simurail$previousContact,simurail$contact);
	}
	public CouplerEquipment simurail$equipment() { return simurail$equipment; }
	public void simurail$equipment(CouplerEquipment value) { simurail$equipment = value; }
	public boolean simurail$inhibited() { return simurail$inhibited; }
	public void simurail$inhibited(boolean value) { simurail$inhibited = value; }
	@Unique private float simurail$fromAngle;
	@Unique private long simurail$turnStart = Long.MIN_VALUE;

	public boolean simurail$dual() { return simurail$dual; }
	public void simurail$dual(boolean dual) { simurail$dual = dual; }
	public int simurail$lengthMode() { return CouplerLengths.mode(getCouplerLength()); }
	public int simurail$color() { return color; }
	public float simurail$headAngle(float partialTick) {
		float goal = type == SimurailCouplers.SHIBATA ? -90 : 0;
		var level = ((AutomaticCouplerBlockEntity)(Object)this).getLevel();
		if(level == null || simurail$turnStart == Long.MIN_VALUE) return goal;
		float t = Mth.clamp((level.getGameTime() - simurail$turnStart + partialTick) / 8f, 0, 1);
		return Mth.lerp(t*t*(3-2*t), simurail$fromAngle, goal);
	}

	@Inject(method = "read", at = @At("HEAD"))
	private void simurail$captureHead(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
		if(clientPacket && simurail$dual) {
			var next = tag.getString("type");
			if(!next.isEmpty() && !next.equals(type.id().toString())) {
				var be = (AutomaticCouplerBlockEntity)(Object)this;
				if(be.getLevel() != null) {
					simurail$fromAngle = simurail$headAngle(0);
					simurail$turnStart = be.getLevel().getGameTime();
				}
			}
		}
	}

	@Inject(method = "setCouplerType", at = @At("HEAD"))
	private void simurail$syncPartnerType(CouplerType next, CallbackInfo ci) {
		if(next != SimurailCouplers.KNUCKLE
				&& next != SimurailCouplers.SHIBATA) simurail$dual = false;
	}

	@Inject(method="isPowered", at=@At("HEAD"), cancellable=true)
	private void simurail$holdReleased(CallbackInfoReturnable<Boolean> ci) {
		if (simurail$inhibited) ci.setReturnValue(true);
	}
	@Shadow protected Pose3d gangwayEndPose;
	@Shadow protected boolean hasGangwayPartner;
	@Shadow @Final protected Vector3d gangwayCenterOffset;

	@Unique private double simurail$couplerOffsetX;
	@Unique private double simurail$couplerOffsetY;
	@Unique private double simurail$couplerOffsetZ;

	@Override
	public double simurail$getCouplerOffsetX() {
		return simurail$couplerOffsetX;
	}

	@Override
	public double simurail$getCouplerOffsetY() {
		return simurail$couplerOffsetY;
	}

	@Override
	public double simurail$getCouplerOffsetZ() {
		return simurail$couplerOffsetZ;
	}

	@Override
	public void simurail$setCouplerOffset(double x, double y, double z) {
		double nextX = AutomaticCouplerOffset.clamp(x);
		double nextY = AutomaticCouplerOffset.clamp(y);
		double nextZ = AutomaticCouplerOffset.clamp(z);
		double deltaX = nextX - simurail$couplerOffsetX;
		double deltaY = nextY - simurail$couplerOffsetY;
		double deltaZ = nextZ - simurail$couplerOffsetZ;
		if(deltaX == 0 && deltaY == 0 && deltaZ == 0) {
			return;
		}

		simurail$couplerOffsetX = nextX;
		simurail$couplerOffsetY = nextY;
		simurail$couplerOffsetZ = nextZ;

		AutomaticCouplerBlockEntity coupler = (AutomaticCouplerBlockEntity)(Object)this;
		Level level = coupler.getLevel();
		if(level == null || coupler.isRemoved()) {
			return;
		}
		if(level.isClientSide()) {
			simurail$markClientRenderDirty(coupler);
			return;
		}
		coupler.setChanged();
		coupler.sendData();
		if(Sable.HELPER.getContaining(coupler) instanceof ServerSubLevel subLevel) {
			if(!subLevel.isRemoved() && subLevel.getLevel() != null) {
				var container = SubLevelContainer.getContainer(subLevel.getLevel());
				if(container != null) {
					SubLevelPhysicsSystem physics = container.physicsSystem();
					if(physics != null) {
						physics.getPipeline().wakeUp(subLevel);
					}
				}
			}
		}
	}

	@Inject(method = "getGangwayAnchor", at = @At("RETURN"), require = 1)
	private void simurail$moveGangwayAnchor(Vector3d destination, CallbackInfoReturnable<Vector3d> callbackInfo) {
		callbackInfo.getReturnValue().add(simurail$couplerOffsetX, simurail$couplerOffsetY, simurail$couplerOffsetZ);
	}

	@Inject(method = "tick",
			at = @At(value = "INVOKE", target = "Lcom/crystaelix/simurail/content/gangway_frame/GangwayFrameBlockShape;anchor(Lnet/minecraft/core/Direction;Lorg/joml/Vector3d;)Lorg/joml/Vector3d;",
					ordinal = 0, shift = At.Shift.AFTER), require = 1)
	private void simurail$moveLengthReference(CallbackInfo callbackInfo) {
		gangwayCenterOffset.add(simurail$couplerOffsetX, simurail$couplerOffsetY, simurail$couplerOffsetZ);
	}

	@Inject(method = "tick", at = @At("HEAD"), require = 0)
	private void simurail$syncOffsetCache(CallbackInfo callbackInfo) {
		AutomaticCouplerBlockEntity coupler = (AutomaticCouplerBlockEntity)(Object)this;
		CouplerTargets.track(coupler);
		if (simurail$collisionIndexed != simurail$hasOffset()) {
			simurail$collisionIndexed = GangwayCollisionOwners.update(coupler, simurail$hasOffset());
		}
		if(coupler.getLevel() != null && coupler.getLevel().isClientSide() && !coupler.isRemoved()) {
			float goal = coupler.hasCouplerPartner() ? 1 : 0;
			simurail$previousContact = simurail$contactInitialized ? simurail$contact : goal;
			simurail$contact = Mth.approach(simurail$previousContact,goal,1f/6);
			simurail$contactInitialized = true;
			OffsetRenderState.update(coupler.getBlockPos(), simurail$hasOffset());
		}
	}

	@Inject(method = "getGangwayCollisions", at = @At("HEAD"), cancellable = true, require = 1)
	private void simurail$offsetWalkway(CallbackInfoReturnable<Iterable<BoundingBox3dc>> ci) {
		if (!simurail$hasOffset()) return;
		var owner = (AutomaticCouplerBlockEntity)(Object)this;
		ci.setReturnValue(OffsetGangwayCollisions.at(owner.getGangwayShape(), owner.getFacing(),
				owner.gangwayRestLength, hasGangwayPartner, gangwayEndPose,
				simurail$couplerOffsetX, simurail$couplerOffsetY, simurail$couplerOffsetZ));
	}

	@Inject(method = "createRenderBoundingBox", at = @At("RETURN"), cancellable = true, require = 0)
	private void simurail$extendRenderBounds(CallbackInfoReturnable<AABB> callbackInfo) {
		callbackInfo.setReturnValue(callbackInfo.getReturnValue().inflate(10));
	}

	@Inject(method = "init", at = @At("TAIL"), require = 1)
	private void simurail$onLoadOffset(CallbackInfo callbackInfo) {
		AutomaticCouplerBlockEntity coupler = (AutomaticCouplerBlockEntity)(Object)this;
		if(coupler.getLevel() != null && coupler.getLevel().isClientSide() && !coupler.isRemoved()) {
			simurail$markClientRenderDirty(coupler);
		}
	}

	@Inject(method = "write", at = @At("TAIL"), require = 0)
	private void simurail$writeOffset(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket,
			CallbackInfo callbackInfo) {
		simurail$writeOffset(tag);
	}

	@Inject(method = "writeSafe", at = @At("TAIL"), require = 0)
	private void simurail$writeSafeOffset(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo callbackInfo) {
		simurail$writeOffset(tag);
	}

	@Inject(method = "read", at = @At("TAIL"), require = 0)
	private void simurail$readOffset(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket,
			CallbackInfo callbackInfo) {
		simurail$readOffset(tag);
		if (!clientPacket && (simurail$equipment.electric() || !simurail$equipment.model().isEmpty()))
			CarEndRecovery.watch((AutomaticCouplerBlockEntity)(Object)this);
	}

	@Inject(method = "writeToClipboard", at = @At("RETURN"), require = 0)
	private void simurail$writeClipboardOffset(HolderLookup.Provider registries, CompoundTag tag, Direction side,
			CallbackInfoReturnable<Boolean> callbackInfo) {
		if(callbackInfo.getReturnValue()) {
			simurail$writeOffset(tag);
		}
	}

	@Inject(method = "readFromClipboard", at = @At("TAIL"), require = 0)
	private void simurail$readClipboardOffset(HolderLookup.Provider registries, CompoundTag tag, Player player,
			Direction side, boolean simulate, CallbackInfoReturnable<Boolean> callbackInfo) {
		if(!simulate && callbackInfo.getReturnValue()) {
			simurail$readOffset(tag);
		}
	}

	@Unique
	private void simurail$writeOffset(CompoundTag tag) {
		simurail$equipment.write(tag);
		simurail$buffer.write(tag);
		tag.putBoolean("OmiyaTongueOpen", simurail$tongueOpen());
		tag.putBoolean("OmiyaCouplerHeld", simurail$inhibited);
		tag.putBoolean("OmiyaDualHead", simurail$dual);
		tag.putDouble(simurail$OFFSET_X_KEY, simurail$couplerOffsetX);
		tag.putDouble(simurail$OFFSET_Y_KEY, simurail$couplerOffsetY);
		tag.putDouble(simurail$OFFSET_Z_KEY, simurail$couplerOffsetZ);
	}

	@Unique
	private void simurail$readOffset(CompoundTag tag) {
		boolean wasCustom = simurail$customHead();
		simurail$equipment = CouplerEquipment.read(tag);
		simurail$buffer = CouplerBuffer.read(tag);
		simurail$tongueOpen(tag.getBoolean("OmiyaTongueOpen"));
		simurail$inhibited = tag.getBoolean("OmiyaCouplerHeld");
		boolean wasDual = simurail$dual;
		simurail$dual = tag.getBoolean("OmiyaDualHead") && (type == SimurailCouplers.KNUCKLE
				|| type == SimurailCouplers.SHIBATA);
		if(!simurail$dual) simurail$turnStart = Long.MIN_VALUE;
		boolean changed = wasDual != simurail$dual || wasCustom != simurail$customHead();
		if(tag.contains(simurail$OFFSET_X_KEY) || tag.contains(simurail$OFFSET_Y_KEY) || tag.contains(simurail$OFFSET_Z_KEY)) {
			double nextX = AutomaticCouplerOffset.clamp(tag.getDouble(simurail$OFFSET_X_KEY));
			double nextY = AutomaticCouplerOffset.clamp(tag.getDouble(simurail$OFFSET_Y_KEY));
			double nextZ = AutomaticCouplerOffset.clamp(tag.getDouble(simurail$OFFSET_Z_KEY));
			changed |= nextX != simurail$couplerOffsetX || nextY != simurail$couplerOffsetY
					|| nextZ != simurail$couplerOffsetZ;
			simurail$couplerOffsetX = nextX;
			simurail$couplerOffsetY = nextY;
			simurail$couplerOffsetZ = nextZ;
		}
		if(changed) {
			AutomaticCouplerBlockEntity coupler = (AutomaticCouplerBlockEntity)(Object)this;
			if(coupler.getLevel() != null && coupler.getLevel().isClientSide() && !coupler.isRemoved()) {
				simurail$markClientRenderDirty(coupler);
			}
		}
	}

	@Unique
	private boolean simurail$hasOffset() {
		return simurail$couplerOffsetX != 0 || simurail$couplerOffsetY != 0 || simurail$couplerOffsetZ != 0;
	}

	@Unique
	private void simurail$markClientRenderDirty(AutomaticCouplerBlockEntity coupler) {
		OffsetRenderUtil.markClientRenderDirty(coupler, simurail$hasOffset());
	}
}

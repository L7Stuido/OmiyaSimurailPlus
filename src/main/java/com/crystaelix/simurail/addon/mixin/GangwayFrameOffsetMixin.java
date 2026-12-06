package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.GangwayFrameOffset;
import com.crystaelix.simurail.addon.OffsetRenderState;
import com.crystaelix.simurail.addon.OffsetRenderUtil;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockEntity;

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
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 把持久偏移叠到风挡中心、tick 与 NBT。
 * Apply persistent offset to gangway center, tick, and NBT.
 */
@Mixin(GangwayFrameBlockEntity.class)
public abstract class GangwayFrameOffsetMixin implements GangwayFrameOffset {

	@Unique private boolean simurail$collisionIndexed;
	@Unique private static final String simurail$OFFSET_X_KEY = "simurail_brake_weakener_gangway_offset_x";
	@Unique private static final String simurail$OFFSET_Y_KEY = "simurail_brake_weakener_gangway_offset_y";
	@Unique private static final String simurail$OFFSET_Z_KEY = "simurail_brake_weakener_gangway_offset_z";

	@Shadow protected Pose3d endPose;
	@Shadow protected boolean hasPartner;
	@Shadow @Final protected Vector3d centerOffset;

	@Unique private double simurail$gangwayOffsetX;
	@Unique private double simurail$gangwayOffsetY;
	@Unique private double simurail$gangwayOffsetZ;

	@Override
	public double simurail$getGangwayOffsetX() {
		return simurail$gangwayOffsetX;
	}

	@Override
	public double simurail$getGangwayOffsetY() {
		return simurail$gangwayOffsetY;
	}

	@Override
	public double simurail$getGangwayOffsetZ() {
		return simurail$gangwayOffsetZ;
	}

	@Override
	public void simurail$setGangwayOffset(double x, double y, double z) {
		double nextX = GangwayFrameOffset.clamp(x);
		double nextY = GangwayFrameOffset.clamp(y);
		double nextZ = GangwayFrameOffset.clamp(z);
		double deltaX = nextX - simurail$gangwayOffsetX;
		double deltaY = nextY - simurail$gangwayOffsetY;
		double deltaZ = nextZ - simurail$gangwayOffsetZ;
		if(deltaX == 0 && deltaY == 0 && deltaZ == 0) {
			return;
		}

		simurail$gangwayOffsetX = nextX;
		simurail$gangwayOffsetY = nextY;
		simurail$gangwayOffsetZ = nextZ;

		GangwayFrameBlockEntity frame = (GangwayFrameBlockEntity)(Object)this;
		Level level = frame.getLevel();
		if(level == null || frame.isRemoved()) {
			return;
		}
		if(level.isClientSide()) {
			simurail$markClientRenderDirty(frame);
			return;
		}
		frame.setChanged();
		frame.sendData();
		if(Sable.HELPER.getContaining(frame) instanceof ServerSubLevel subLevel) {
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
		callbackInfo.getReturnValue().add(simurail$gangwayOffsetX, simurail$gangwayOffsetY, simurail$gangwayOffsetZ);
	}

	@Inject(method = "tick", at = @At("HEAD"), require = 0)
	private void simurail$syncOffsetCache(CallbackInfo callbackInfo) {
		GangwayFrameBlockEntity frame = (GangwayFrameBlockEntity)(Object)this;
		if (simurail$collisionIndexed != simurail$hasOffset()) {
			simurail$collisionIndexed = GangwayCollisionOwners.update(frame, simurail$hasOffset());
		}
		if(frame.getLevel() != null && frame.getLevel().isClientSide() && !frame.isRemoved()) {
			OffsetRenderState.update(frame.getBlockPos(), simurail$hasOffset());
		}
	}

	@Inject(method = "getGangwayCollisions", at = @At("HEAD"), cancellable = true, require = 1)
	private void simurail$offsetWalkway(CallbackInfoReturnable<Iterable<BoundingBox3dc>> ci) {
		if (!simurail$hasOffset()) return;
		var owner = (GangwayFrameBlockEntity)(Object)this;
		ci.setReturnValue(OffsetGangwayCollisions.at(owner.getGangwayShape(), owner.getFacing(),
				owner.restLength, hasPartner, endPose,
				simurail$gangwayOffsetX, simurail$gangwayOffsetY, simurail$gangwayOffsetZ));
	}

	@Inject(
			method = "tick",
			at = @At(value = "INVOKE", target = "Lcom/crystaelix/simurail/content/gangway_frame/GangwayFrameBlockShape;anchor(Lnet/minecraft/core/Direction;Lorg/joml/Vector3d;)Lorg/joml/Vector3d;", ordinal = 0, shift = At.Shift.AFTER),
			require = 1)
	private void simurail$moveLengthReference(CallbackInfo callbackInfo) {
		centerOffset.add(simurail$gangwayOffsetX, simurail$gangwayOffsetY, simurail$gangwayOffsetZ);
	}

	@Inject(method = "createRenderBoundingBox", at = @At("RETURN"), cancellable = true, require = 0)
	private void simurail$extendRenderBounds(CallbackInfoReturnable<AABB> callbackInfo) {
		callbackInfo.setReturnValue(callbackInfo.getReturnValue().inflate(GangwayFrameOffset.MAX_OFFSET));
	}

	@Inject(method = "initialize", at = @At("TAIL"), require = 1)
	private void simurail$onLoadOffset(CallbackInfo callbackInfo) {
		GangwayFrameBlockEntity frame = (GangwayFrameBlockEntity)(Object)this;
		if(frame.getLevel() != null && frame.getLevel().isClientSide() && !frame.isRemoved()) {
			simurail$markClientRenderDirty(frame);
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
		tag.putDouble(simurail$OFFSET_X_KEY, simurail$gangwayOffsetX);
		tag.putDouble(simurail$OFFSET_Y_KEY, simurail$gangwayOffsetY);
		tag.putDouble(simurail$OFFSET_Z_KEY, simurail$gangwayOffsetZ);
	}

	@Unique
	private void simurail$readOffset(CompoundTag tag) {
		if(tag.contains(simurail$OFFSET_X_KEY) || tag.contains(simurail$OFFSET_Y_KEY) || tag.contains(simurail$OFFSET_Z_KEY)) {
			double nextX = GangwayFrameOffset.clamp(tag.getDouble(simurail$OFFSET_X_KEY));
			double nextY = GangwayFrameOffset.clamp(tag.getDouble(simurail$OFFSET_Y_KEY));
			double nextZ = GangwayFrameOffset.clamp(tag.getDouble(simurail$OFFSET_Z_KEY));
			boolean changed = nextX != simurail$gangwayOffsetX || nextY != simurail$gangwayOffsetY
					|| nextZ != simurail$gangwayOffsetZ;
			simurail$gangwayOffsetX = nextX;
			simurail$gangwayOffsetY = nextY;
			simurail$gangwayOffsetZ = nextZ;
			if(changed) {
				GangwayFrameBlockEntity frame = (GangwayFrameBlockEntity)(Object)this;
				if(frame.getLevel() != null && frame.getLevel().isClientSide() && !frame.isRemoved()) {
					simurail$markClientRenderDirty(frame);
				}
			}
		}
	}

	@Unique
	private boolean simurail$hasOffset() {
		return simurail$gangwayOffsetX != 0 || simurail$gangwayOffsetY != 0 || simurail$gangwayOffsetZ != 0;
	}

	@Unique
	private void simurail$markClientRenderDirty(GangwayFrameBlockEntity frame) {
		OffsetRenderUtil.markClientRenderDirty(frame, simurail$hasOffset());
	}
}

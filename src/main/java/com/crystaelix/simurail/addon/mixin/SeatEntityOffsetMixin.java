package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.SeatOffsetAnchor;
import com.crystaelix.simurail.addon.SeatOffsetUtil;
import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;
import com.simibubi.create.content.contraptions.actors.seat.SeatEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 偏移后 SeatEntity 仍绑定原坐垫格，并每 tick 跟到偏移落点。
 * Keep SeatEntity bound to the owning seat and follow its offset each tick.
 */
@Mixin(SeatEntity.class)
public abstract class SeatEntityOffsetMixin implements SeatOffsetAnchor {

	@Unique private BlockPos simurail$seatPos;

	@Override
	public BlockPos simurail$getSeatBlockPos() {
		return simurail$seatPos;
	}

	@Override
	public void simurail$setSeatBlockPos(BlockPos pos) {
		simurail$seatPos = pos == null ? null : pos.immutable();
	}

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 0)
	private void simurail$followSeatOffset(CallbackInfo callbackInfo) {
		SeatEntity seat = (SeatEntity)(Object)this;
		if(seat.level().isClientSide()) {
			return;
		}
		BlockPos owner = simurail$seatPos != null ? simurail$seatPos : seat.blockPosition();
		if(seat.isVehicle() && SeatOffsetUtil.isSeatBlock(seat.level(), owner)) {
			Vec3 origin = SeatOffsetUtil.sittingOrigin(seat.level(), owner);
			if(seat.position().distanceToSqr(origin) > 1.0E-6) {
				seat.setPos(origin.x, origin.y, origin.z);
			}
			callbackInfo.cancel();
		}
	}

	@Inject(method = "addAdditionalSaveData", at = @At("TAIL"), require = 0)
	private void simurail$writeOwner(CompoundTag tag, CallbackInfo callbackInfo) {
		if(simurail$seatPos != null) {
			tag.put("simurail_seat_pos", NbtUtils.writeBlockPos(simurail$seatPos));
		}
	}

	@Inject(method = "readAdditionalSaveData", at = @At("TAIL"), require = 0)
	private void simurail$readOwner(CompoundTag tag, CallbackInfo callbackInfo) {
		NbtUtils.readBlockPos(tag, "simurail_seat_pos").ifPresent(this::simurail$setSeatBlockPos);
	}
}

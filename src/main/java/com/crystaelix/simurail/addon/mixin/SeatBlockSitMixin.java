package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.SeatOffsetAnchor;
import com.crystaelix.simurail.addon.SeatOffsetUtil;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;
import com.simibubi.create.content.contraptions.actors.seat.SeatEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 坐下时把 SeatEntity 放到偏移原点，占用检测覆盖偏移范围。
 * Spawn/move SeatEntity to the offset origin; occupancy uses the inflated box.
 */
@Mixin(SeatBlock.class)
public abstract class SeatBlockSitMixin {

	@WrapOperation(method = "useItemOn", at = @At(value = "INVOKE", target =
			"Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"),
			require = 1)
	private List<SeatEntity> simurail$searchOffsetSeats(Level level, Class<SeatEntity> type, AABB box, Operation<List<SeatEntity>> original) {
		BlockPos owner = BlockPos.containing(box.getCenter());
		return original.call(level, type, SeatOffsetUtil.occupancyBox(owner)).stream()
				.filter(seat -> SeatOffsetUtil.belongsTo(seat, owner)).toList();
	}

	@Inject(method = "sitDown", at = @At("TAIL"), require = 0)
	private static void simurail$applySitOffset(Level level, BlockPos pos, Entity entity, CallbackInfo callbackInfo) {
		Entity vehicle = entity.getVehicle();
		if(!(vehicle instanceof SeatEntity seat)) {
			return;
		}
		if(seat instanceof SeatOffsetAnchor anchor) {
			anchor.simurail$setSeatBlockPos(pos);
		}
		Vec3 origin = SeatOffsetUtil.sittingOrigin(level, pos);
		seat.setPos(origin.x, origin.y, origin.z);
	}

	@Inject(method = "isSeatOccupied", at = @At("HEAD"), cancellable = true, require = 0)
	private static void simurail$occupiedWithOffset(Level world, BlockPos pos, CallbackInfoReturnable<Boolean> callback) {
		callback.setReturnValue(!world.getEntitiesOfClass(SeatEntity.class, SeatOffsetUtil.occupancyBox(pos),
				seat -> SeatOffsetUtil.belongsTo(seat, pos)).isEmpty());
	}
}

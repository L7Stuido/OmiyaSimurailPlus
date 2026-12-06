package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.SeatSpatialIndex;
import com.crystaelix.simurail.addon.SeatOffsetBlockEntity;
import java.util.*;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Include displaced geometry that vanilla's one-cell cursor cannot discover. */
@Mixin(BlockCollisions.class)
public abstract class DisplacedSeatCollisionsMixin<T> {
    @Shadow @Final private CollisionGetter collisionGetter;
    @Shadow @Final private AABB box;
    @Shadow @Final private CollisionContext context;
    @Shadow @Final private VoxelShape entityShape;
    @Shadow @Final private boolean onlySuffocatingBlocks;
    @Shadow @Final private BiFunction<BlockPos.MutableBlockPos, VoxelShape, T> resultProvider;
    @Unique private Iterator<BlockPos> simurail$seats;
    @Unique private Set<BlockPos> simurail$emitted;

    @Inject(method = "computeNext", at = @At("HEAD"), cancellable = true, require = 1)
    private void simurail$extraSeats(CallbackInfoReturnable<T> ci) {
        if (!(collisionGetter instanceof Level level)
                || context instanceof EntityCollisionContext entityContext && entityContext.getEntity() instanceof Player) return;
        if (simurail$seats == null) {
            var index = SeatSpatialIndex.get(level);
            simurail$seats = index == null ? Collections.emptyIterator() : index.candidates(box).iterator();
        }
        while (simurail$seats.hasNext()) {
            BlockPos owner = simurail$seats.next();
            if (!level.hasChunkAt(owner) || !(level.getBlockEntity(owner) instanceof SeatOffsetBlockEntity seat)
                    || !seat.simurail$hasSeatOffset()) continue;
            BlockState state = seat.getBlockState();
            if (onlySuffocatingBlocks && !state.isSuffocating(level, owner)) continue;
            VoxelShape shape = state.getCollisionShape(level, owner, context).move(owner.getX(),owner.getY(),owner.getZ());
            if (!Shapes.joinIsNotEmpty(shape,entityShape,BooleanOp.AND)) continue;
            if (simurail$emitted == null) simurail$emitted = new HashSet<>();
            simurail$emitted.add(owner);
            ci.setReturnValue(resultProvider.apply(owner.mutable(), shape));
            return;
        }
    }

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "computeNext",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;"), require = 1)
    private VoxelShape simurail$skipEmitted(BlockState state, BlockGetter level, BlockPos owner, CollisionContext context,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<VoxelShape> original) {
        return simurail$emitted != null && simurail$emitted.contains(owner) ? Shapes.empty() : original.call(state, level, owner, context);
    }
}

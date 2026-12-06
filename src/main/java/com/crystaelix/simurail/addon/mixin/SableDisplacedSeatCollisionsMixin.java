package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.SeatSpatialIndex;
import com.google.common.collect.Iterables;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.ryanhcode.sable.api.math.LevelReusedVectors;
import dev.ryanhcode.sable.sublevel.entity_collision.SubLevelEntityCollision;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.util.LevelAccelerator;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SubLevelEntityCollision.class)
public class SableDisplacedSeatCollisionsMixin {
    // Sable can request a context-free shape, including at a neighboring block outside its scan.
    @Inject(method = "getSubLevelEntityCollisionShape", at = @At("HEAD"), cancellable = true, require = 1)
    private static void simurail$playerPassesSeat(Entity entity, Vector3dc center, Pose3dc pose, BlockState state,
            LevelAccelerator level, BlockPos pos, LevelReusedVectors sink, CallbackInfoReturnable<VoxelShape> ci) {
        if (entity instanceof Player && state.getBlock() instanceof SeatBlock) ci.setReturnValue(Shapes.empty());
    }

    // Only step-up clearance scans the iterable without an entity-aware shape query.
    @ModifyVariable(method = "tryStepUp", at = @At("HEAD"), argsOnly = true, require = 1)
    private static Iterable<BlockPos> simurail$playerStepClearance(Iterable<BlockPos> blocks,
            @Local(argsOnly = true) Entity entity, @Local(argsOnly = true) LevelAccelerator level) {
        if (!(entity instanceof Player)) return blocks;
        return Iterables.filter(blocks, pos -> !(level.getBlockState(pos).getBlock() instanceof SeatBlock));
    }

    @WrapOperation(method = "collide", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;betweenClosed(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)Ljava/lang/Iterable;"), require = 1)
    private static Iterable<BlockPos> simurail$includeDisplaced(BlockPos min, BlockPos max, Operation<Iterable<BlockPos>> original,
            Entity entity, Vec3 movement, Vec3 velocity, LevelReusedVectors sink) {
        Iterable<BlockPos> blocks = original.call(min, max);
        AABB scanned = AABB.encapsulatingFullBlocks(min, max);
        var gangways = com.crystaelix.simurail.addon.GangwayCollisionOwners.outside(entity.level(), scanned);
        if (!gangways.isEmpty()) blocks = Iterables.concat(blocks, gangways);
        if (entity instanceof Player) return blocks;
        var index = SeatSpatialIndex.get(entity.level());
        if (index == null) return blocks;
        var outside = index.candidates(scanned);
        outside.removeIf(owner -> {
            if (scanned.contains(owner.getCenter()) || !entity.level().hasChunkAt(owner)) return true;
            var shape = entity.level().getBlockState(owner).getCollisionShape(entity.level(), owner);
            return shape.isEmpty() || !shape.bounds().move(owner).intersects(scanned);
        });
        return outside.isEmpty() ? blocks : Iterables.concat(blocks, outside);
    }
}

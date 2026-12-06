package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.SeatOffset;
import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Translate once after virtual dispatch, including Interiors' own chair shapes. */
@Mixin(BlockStateBase.class)
public abstract class SeatBlockShapeMixin {
    @Shadow public abstract Block getBlock();

    @Inject(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void simurail$playerPassesSeat(BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> ci) {
        if (getBlock() instanceof SeatBlock && context instanceof EntityCollisionContext entityContext
                && entityContext.getEntity() instanceof Player) ci.setReturnValue(Shapes.empty());
    }

    @Inject(method = {
        "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
        "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;"
    }, at = @At("RETURN"), cancellable = true, require = 2)
    private void simurail$moveSeat(BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> ci) {
        if (getBlock() instanceof SeatBlock && level.getBlockEntity(pos) instanceof SeatOffset seat && seat.simurail$hasSeatOffset()) {
            ci.setReturnValue(ci.getReturnValue().move(seat.simurail$getSeatOffsetX(),
                    seat.simurail$getSeatOffsetY(), seat.simurail$getSeatOffsetZ()));
        }
    }
}

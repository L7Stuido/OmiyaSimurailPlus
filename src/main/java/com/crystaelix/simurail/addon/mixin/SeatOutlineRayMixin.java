package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.*;
import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClipContext.class)
public abstract class SeatOutlineRayMixin implements SeatOutlineRay {
    @Shadow @Final private ClipContext.Block block;
    @Shadow @Final private CollisionContext collisionContext;
    @Shadow public abstract Vec3 getFrom();
    @Shadow public abstract Vec3 getTo();
    @Unique private boolean simurail$tracingOutline;
    @Unique private Level simurail$rayLevel;

    @Override public void simurail$beginSeatRay() {
        simurail$tracingOutline = block == ClipContext.Block.OUTLINE;
        simurail$rayLevel = null;
    }
    @Inject(method = "getBlockShape", at = @At("HEAD"), cancellable = true, require = 1)
    private void simurail$deferOffsetSeat(BlockState state, BlockGetter getter, BlockPos pos, CallbackInfoReturnable<VoxelShape> ci) {
        if (!simurail$tracingOutline || !(getter instanceof Level level)) return;
        simurail$rayLevel = level;
        if (state.getBlock() instanceof com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlock
                && getFrom().distanceToSqr(getTo()) <= 64*64)
            ci.setReturnValue(Shapes.empty());
        // A shifted seat hit can be beyond a wall in a later DDA cell. Compare it
        // with the nearest ordinary hit after traversal, in the same coordinate frame.
        if (SeatOutlineRay.ignoresPanel(pos) || state.getBlock() instanceof SeatBlock &&
                (SeatOutlineRay.ignoresSeats() || level.getBlockEntity(pos) instanceof SeatOffset offset && offset.simurail$hasSeatOffset()))
            ci.setReturnValue(Shapes.empty());
    }

    @Override public BlockHitResult simurail$finishSeatRay(BlockHitResult hit) {
        Level level = simurail$rayLevel;
        simurail$tracingOutline = false;
        simurail$rayLevel = null;
        if (level == null || hit == null) return hit;
        hit = CouplerTargets.clip(level, getFrom(), getTo(), hit);
        if (SeatOutlineRay.ignoresSeats()) return hit;
        var index = SeatSpatialIndex.get(level);
        if (index == null) return hit;
        Vec3 from = getFrom(), to = getTo();
        double nearest = from.distanceToSqr(hit.getType() == HitResult.Type.MISS ? to : hit.getLocation());
        for (BlockPos owner : index.candidates(new AABB(from, to))) {
            if (!level.hasChunkAt(owner) || !(level.getBlockEntity(owner) instanceof SeatOffsetBlockEntity seat) || !seat.simurail$hasSeatOffset()) continue;
            BlockHitResult candidate = seat.getBlockState().getShape(level, owner, collisionContext).clip(from, to, owner);
            if (candidate == null) continue;
            double distance = from.distanceToSqr(candidate.getLocation());
            if (distance < nearest) {
                nearest = distance;
                hit = candidate;
            }
        }
        return hit;
    }
}

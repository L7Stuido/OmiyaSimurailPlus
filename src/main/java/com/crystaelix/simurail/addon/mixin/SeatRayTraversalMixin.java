package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.SeatOutlineRay;
import java.util.function.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vanilla and Sable both traverse each ray in the target level's local coordinates. */
@Mixin(BlockGetter.class)
public interface SeatRayTraversalMixin {
    @Inject(method = "traverseBlocks", at = @At("HEAD"), require = 1)
    private static <T,C> void simurail$beginRay(Vec3 from, Vec3 to, C context, BiFunction<C,BlockPos,T> visitor, Function<C,T> miss, CallbackInfoReturnable<T> ci) {
        if (context instanceof SeatOutlineRay ray) ray.simurail$beginSeatRay();
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "traverseBlocks", at = @At("RETURN"), cancellable = true, require = 1)
    private static <T,C> void simurail$finishRay(Vec3 from, Vec3 to, C context, BiFunction<C,BlockPos,T> visitor, Function<C,T> miss, CallbackInfoReturnable<T> ci) {
        if (context instanceof SeatOutlineRay ray) {
            if (ci.getReturnValue() instanceof BlockHitResult hit) ci.setReturnValue((T) ray.simurail$finishSeatRay(hit));
            else ray.simurail$finishSeatRay(null);
        }
    }
}

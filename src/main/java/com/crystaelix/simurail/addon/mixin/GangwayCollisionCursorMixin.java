package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.GangwayCollisionOwners;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameCollisions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(GangwayFrameCollisions.class)
public abstract class GangwayCollisionCursorMixin {
    @ModifyArgs(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/Cursor3D;<init>(IIIIII)V"), require = 1)
    private void simurail$includeDisplaced(Args args, CollisionGetter level, AABB box) {
        if (!GangwayCollisionOwners.active()) return;
        BlockPos min = new BlockPos(args.<Integer>get(0), args.<Integer>get(1), args.<Integer>get(2));
        BlockPos max = new BlockPos(args.<Integer>get(3), args.<Integer>get(4), args.<Integer>get(5));
        for (BlockPos pos : GangwayCollisionOwners.outside(level, AABB.encapsulatingFullBlocks(min, max))) {
            args.set(0, Math.min(args.<Integer>get(0), pos.getX()));
            args.set(1, Math.min(args.<Integer>get(1), pos.getY()));
            args.set(2, Math.min(args.<Integer>get(2), pos.getZ()));
            args.set(3, Math.max(args.<Integer>get(3), pos.getX()));
            args.set(4, Math.max(args.<Integer>get(4), pos.getY()));
            args.set(5, Math.max(args.<Integer>get(5), pos.getZ()));
        }
    }
}

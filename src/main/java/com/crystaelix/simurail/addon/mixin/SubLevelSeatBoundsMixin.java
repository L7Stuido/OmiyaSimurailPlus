package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.SeatOffsetBlockEntity;
import com.crystaelix.simurail.addon.SeatSpatialIndex;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Include shifted seats in the world-space broad phase, before Sable rotates the plot bounds. */
@Mixin(SubLevel.class)
public abstract class SubLevelSeatBoundsMixin {
    @Unique private SeatSpatialIndex simurail$lastIndex;
    @Unique private long simurail$revision;
    @Unique private BoundingBox3ic simurail$plotBounds;
    @Unique private BoundingBox3ic simurail$seatBounds;

    @ModifyExpressionValue(method = "updateBoundingBox", at = @At(value = "INVOKE", target =
            "Ldev/ryanhcode/sable/sublevel/plot/LevelPlot;getBoundingBox()Ldev/ryanhcode/sable/companion/math/BoundingBox3ic;"), require = 1)
    private BoundingBox3ic simurail$includeSeatBounds(BoundingBox3ic plot) {
        SubLevel body = (SubLevel)(Object)this;
        Level level = body.getLevel();
        plot = com.crystaelix.simurail.addon.CouplerTargets.includeHeads(body, plot);
        SeatSpatialIndex index = SeatSpatialIndex.get(level);
        if (index == null || plot == BoundingBox3i.EMPTY) {
            simurail$lastIndex = null;
            return plot;
        }
        long revision = index.revision();
        if (index == simurail$lastIndex && revision == simurail$revision && plot.equals(simurail$plotBounds)) {
            return simurail$seatBounds;
        }

        BoundingBox3i result = new BoundingBox3i(plot);
        AABB blocks = new AABB(plot.minX(), plot.minY(), plot.minZ(), plot.maxX() + 1., plot.maxY() + 1., plot.maxZ() + 1.);
        for (BlockPos owner : index.candidates(blocks)) {
            if (Sable.HELPER.getContaining(level, owner) != body || !level.hasChunkAt(owner)
                    || !(level.getBlockEntity(owner) instanceof SeatOffsetBlockEntity seat) || !seat.simurail$hasSeatOffset()) continue;
            simurail$include(result, owner, seat.getBlockState().getShape(level, owner));
            simurail$include(result, owner, seat.getBlockState().getCollisionShape(level, owner));
        }
        simurail$lastIndex = index;
        simurail$revision = revision;
        simurail$plotBounds = new BoundingBox3i(plot);
        simurail$seatBounds = result;
        return result;
    }

    @Unique
    private static void simurail$include(BoundingBox3i bounds, BlockPos pos, VoxelShape shape) {
        if (shape.isEmpty()) return;
        AABB box = shape.bounds().move(pos);
        bounds.expandTo(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ));
        bounds.expandTo(Mth.ceil(box.maxX) - 1, Mth.ceil(box.maxY) - 1, Mth.ceil(box.maxZ) - 1);
    }
}

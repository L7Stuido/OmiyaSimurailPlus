package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCoupler;
import net.minecraft.world.level.block.entity.BlockEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.LevelChunk;
import java.util.Map;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.Shapes;
import org.joml.Vector3d;

/** All hit tests use plot coordinates, including rays already transformed by Sable. */
public final class CouplerTargets {
    private CouplerTargets() {}
    private static final Map<SubLevel,Set<BlockEntity>> BODIES = new WeakHashMap<>();
    public static void track(BlockEntity be) {
        var owner = Sable.HELPER.getContaining(be);
        if (owner != null) synchronized (BODIES) {
            BODIES.computeIfAbsent(owner, ignored -> Collections.newSetFromMap(new WeakHashMap<>())).add(be);
        }
        if (be instanceof AutomaticCouplerBlockEntity regular && be.getLevel() instanceof net.minecraft.server.level.ServerLevel)
            ElectricCouplerLinks.track(regular);
    }
    public static BoundingBox3ic includeHeads(SubLevel body, BoundingBox3ic plot) {
        if (plot == BoundingBox3i.EMPTY) return plot;
        synchronized (BODIES) {
            var couplers = BODIES.get(body);
            if (couplers == null) return plot;
            var bounds = new BoundingBox3i(plot);
            for (var be : couplers) {
                if (be.isRemoved() || Sable.HELPER.getContaining(be) != body) continue;
                var box = be.getBlockState().getShape(be.getLevel(), be.getBlockPos()).bounds().move(be.getBlockPos());
                if (be instanceof AutomaticCoupler end) box = box.move(offset(be)).minmax(head(end));
                bounds.expandTo(net.minecraft.util.Mth.floor(box.minX),net.minecraft.util.Mth.floor(box.minY),net.minecraft.util.Mth.floor(box.minZ));
                bounds.expandTo(net.minecraft.util.Mth.ceil(box.maxX)-1,net.minecraft.util.Mth.ceil(box.maxY)-1,net.minecraft.util.Mth.ceil(box.maxZ)-1);
            }
            return bounds;
        }
    }
    private static Vec3 offset(BlockEntity be) {
        return be instanceof AutomaticCouplerOffset o ? new Vec3(o.simurail$getCouplerOffsetX(),o.simurail$getCouplerOffsetY(),o.simurail$getCouplerOffsetZ()) : Vec3.ZERO;
    }
    public static AABB head(AutomaticCouplerBlockEntity be) {return head((AutomaticCoupler)be);}
    public static AABB head(AutomaticCoupler end) {
        var be=(BlockEntity)end;
        var peer=((KnuckleLatch)end).getPartner();
        var anchor=end.getCouplerJointPos(new Vector3d());
        var direction=new Vector3d(end.getDirection());
        if (peer!=null && be.getLevel().getBlockEntity(peer) instanceof com.crystaelix.simurail.content.automatic_coupler.AutomaticCoupler other) {
            var otherAnchor=other.getCouplerJointPos(new Vector3d());
            var theirBody=Sable.HELPER.getContaining(be.getLevel(),other.getBlockPos());
            if (theirBody!=null) theirBody.logicalPose().transformPosition(otherAnchor);
            var body=Sable.HELPER.getContaining(be);
            if (body!=null) body.logicalPose().transformPositionInverse(otherAnchor);
            otherAnchor.sub(anchor);
            if (otherAnchor.lengthSquared()>1e-8) direction.set(otherAnchor).normalize();
        }
        var tip=anchor.fma(end.getCouplerLength()-.10,direction);
        var e = be instanceof AutomaticCouplerOffset o ? o.simurail$equipment() : CouplerEquipment.DEFAULT;
        if (!e.model().isEmpty()) tip.add(e.x(), e.y(), e.z());
        return AABB.ofSize(new Vec3(tip.x, tip.y, tip.z), .55,.36,.55);
    }
    public static boolean base(AutomaticCoupler end, Vec3 hit) {
        var be=(BlockEntity)end;
        var local = hit.subtract(Vec3.atLowerCornerOf(be.getBlockPos())).subtract(offset(be));
        return com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlock.SHAPES.get(end.getFacing())
                .bounds().inflate(.003).contains(local);
    }
    public static BlockHitResult clip(Level level, Vec3 start, Vec3 end, BlockHitResult original) {
        if (start.distanceToSqr(end) > 64 * 64) return original;
        // Sable calls traverseBlocks once in world coordinates and once per intersected plot.
        // Plot BEs may be absent from the ordinary client chunk cache.
        var owner = Sable.HELPER.getContaining(level, start);
        if (owner != null) {
            synchronized (BODIES) {
                var couplers = BODIES.get(owner);
                return couplers == null ? original : nearest(level, start, end, original, couplers);
            }
        }
        var search = new AABB(start, end).inflate(11);
        for (int x = Mth.floor(search.minX) >> 4; x <= Mth.floor(search.maxX) >> 4; x++) {
            for (int z = Mth.floor(search.minZ) >> 4; z <= Mth.floor(search.maxZ) >> 4; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk != null) original = nearest(level, start, end, original, chunk.getBlockEntities().values());
            }
        }
        return original;
    }

    private static BlockHitResult nearest(Level level, Vec3 from, Vec3 to, BlockHitResult best,
            Iterable<? extends BlockEntity> candidates) {
        double distance = from.distanceToSqr(best.getType() == HitResult.Type.MISS ? to : best.getLocation());
        for (var be : candidates) {
            if (be.isRemoved()) continue;
            var pos = be.getBlockPos();
            BlockHitResult hit;
            if (be instanceof CustomGangwayBlockEntity gangway) {
                hit = Shapes.create(gangway.floorBounds()).clip(from, to, pos);
            } else if (be instanceof AutomaticCoupler coupler && be instanceof KnuckleLatch) {
                var delta = offset(be);
                var base = be.getBlockState().getShape(level, pos).move(delta.x, delta.y, delta.z);
                var bounds = head(coupler).move(-pos.getX(), -pos.getY(), -pos.getZ());
                hit = Shapes.or(base, Shapes.create(bounds)).clip(from, to, pos);
            } else continue;
            if (hit == null) continue;
            double hitDistance = from.distanceToSqr(hit.getLocation());
            if (hitDistance < distance) {
                distance = hitDistance;
                best = hit;
            }
        }
        return best;
    }
}

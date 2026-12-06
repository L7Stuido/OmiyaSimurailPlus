package com.crystaelix.simurail.addon;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

/** The native collision cursor only visits a one-block margin around the moving entity. */
public final class GangwayCollisionOwners {
    // Chunk unload releases the bucket. Weak BE keys also handle replacement at the same position.
    private static final Map<BlockGetter, Map<BlockEntity, Boolean>> CHUNKS = new WeakHashMap<>();
    private static final double REACH = GangwayFrameOffset.MAX_OFFSET + 3;

    private GangwayCollisionOwners() {}

    public static boolean active() {
        synchronized (CHUNKS) {
            return !CHUNKS.isEmpty();
        }
    }

    public static boolean update(BlockEntity owner, boolean displaced) {
        var level = owner.getLevel();
        if (level == null) return false;
        var pos = owner.getBlockPos();
        var chunk = level.getChunkForCollisions(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return false;
        synchronized (CHUNKS) {
            if (displaced) {
                CHUNKS.computeIfAbsent(chunk, key -> new WeakHashMap<>()).put(owner, true);
            } else {
                var owners = CHUNKS.get(chunk);
                if (owners != null) {
                    owners.remove(owner);
                    if (owners.isEmpty()) CHUNKS.remove(chunk);
                }
            }
        }
        return displaced;
    }

    public static List<BlockPos> outside(CollisionGetter level, AABB scan) {
        if (!active()) return List.of();
        AABB near = scan.inflate(REACH);
        List<BlockPos> result = null;
        for (int x = Mth.floor(near.minX) >> 4; x <= Mth.floor(near.maxX) >> 4; x++) {
            for (int z = Mth.floor(near.minZ) >> 4; z <= Mth.floor(near.maxZ) >> 4; z++) {
                BlockGetter chunk = level.getChunkForCollisions(x, z);
                synchronized (CHUNKS) {
                    var owners = CHUNKS.get(chunk);
                    if (owners == null) continue;
                    for (BlockEntity owner : owners.keySet()) {
                        if (owner.isRemoved()) continue;
                        BlockPos pos = owner.getBlockPos();
                        if (!near.contains(pos.getCenter()) || scan.contains(pos.getCenter())) continue;
                        if (result == null) result = new ArrayList<>();
                        result.add(pos);
                    }
                }
            }
        }
        return result == null ? List.of() : result;
    }
}

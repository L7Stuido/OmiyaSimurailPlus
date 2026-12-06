package com.crystaelix.simurail.addon;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** Find owners of displaced seat shapes even when a query only touches the destination cell. */
public final class SeatSpatialIndex {
    // Weak owner identity prevents an unloading seat from clearing its replacement.
    private static final Map<Level, SeatSpatialIndex> LEVELS = Collections.synchronizedMap(new WeakHashMap<>());
    private final Map<Long, Map<BlockPos, WeakReference<SeatOffsetBlockEntity>>> sections = new HashMap<>();
    private volatile long revision;

    public static void update(SeatOffsetBlockEntity seat, boolean moved) {
        Level level = seat.getLevel();
        if (level == null) return;
        synchronized (LEVELS) {
            SeatSpatialIndex index = moved ? LEVELS.computeIfAbsent(level, ignored -> new SeatSpatialIndex()) : LEVELS.get(level);
            if (index != null) {
                index.set(seat, moved);
                if (index.sections.isEmpty()) LEVELS.remove(level);
            }
        }
    }

    public static SeatSpatialIndex get(Level level) { return LEVELS.get(level); }

    public long revision() {
        return revision;
    }

    private synchronized void set(SeatOffsetBlockEntity seat, boolean moved) {
        BlockPos owner = seat.getBlockPos();
        long key = SectionPos.asLong(owner);
        if (moved) {
            sections.computeIfAbsent(key, ignored -> new HashMap<>()).put(owner, new WeakReference<>(seat));
        } else {
            var bucket = sections.get(key);
            if (bucket == null) return;
            var registered = bucket.get(owner);
            if (registered == null || registered.get() != seat) return;
            bucket.remove(owner);
            if (bucket.isEmpty()) sections.remove(key);
        }
        revision++;
    }

    public synchronized List<BlockPos> candidates(AABB bounds) {
        // Include the +/-2 offset and the local outline of tall Interiors chairs.
        AABB search = bounds.inflate(SeatOffset.MAX_OFFSET + 2);
        BlockPos start = BlockPos.containing(search.minX, search.minY, search.minZ);
        BlockPos end = BlockPos.containing(search.maxX, search.maxY, search.maxZ);
        List<BlockPos> result = new ArrayList<>();
        int x1 = start.getX() >> 4, x2 = end.getX() >> 4;
        int y1 = start.getY() >> 4, y2 = end.getY() >> 4;
        int z1 = start.getZ() >> 4, z2 = end.getZ() >> 4;
        if ((long)(x2-x1+1)*(y2-y1+1)*(z2-z1+1) > sections.size()) {
            for (var bucket : sections.values()) collect(bucket, search, result);
        } else {
            for (int x=x1; x<=x2; x++) for (int y=y1; y<=y2; y++) for (int z=z1; z<=z2; z++)
                collect(sections.get(SectionPos.asLong(x,y,z)), search, result);
        }
        return result;
    }

    private static void collect(Map<BlockPos, WeakReference<SeatOffsetBlockEntity>> bucket, AABB search, List<BlockPos> result) {
        if (bucket == null) return;
        for (BlockPos owner : bucket.keySet())
            if (search.contains(owner.getX(), owner.getY(), owner.getZ())) result.add(owner);
    }
}

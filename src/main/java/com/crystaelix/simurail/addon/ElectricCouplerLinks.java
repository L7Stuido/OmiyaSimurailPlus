package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;
import dev.ryanhcode.sable.Sable;
import java.util.*;
import net.minecraft.server.level.ServerLevel;

/** Optional DashPanels bridge. Call on the owning level's server thread before graph traversal. */
public final class ElectricCouplerLinks {
    private ElectricCouplerLinks() {}
    private static final Set<AutomaticCouplerBlockEntity> CONTACTS = Collections.newSetFromMap(new WeakHashMap<>());
    static void track(AutomaticCouplerBlockEntity be) {
        if (((AutomaticCouplerOffset)be).simurail$equipment().electric()) CONTACTS.add(be);
        else CONTACTS.remove(be);
    }
    public static boolean connected(AutomaticCouplerBlockEntity a, AutomaticCouplerBlockEntity b) {
        return a != b && !a.isRemoved() && !b.isRemoved() && a.getLevel() == b.getLevel()
                && ((AutomaticCouplerOffset)a).simurail$equipment().electric()
                && ((AutomaticCouplerOffset)b).simurail$equipment().electric()
                && b.getBlockPos().equals(a.getCouplerPartner()) && a.getBlockPos().equals(b.getCouplerPartner())
                && (a.hasCouplerJoint() || b.hasCouplerJoint());
    }
    public static void addToGraph(ServerLevel level, Map<String, Set<String>> graph) {
        for (var a : CONTACTS) {
            var pos = a.getCouplerPartner();
            if (a.getLevel()!=level || a.isRemoved() || pos==null || !level.hasChunkAt(pos)
                    || !level.hasChunkAt(a.getBlockPos()) || level.getBlockEntity(a.getBlockPos()) != a
                    || !(level.getBlockEntity(pos) instanceof AutomaticCouplerBlockEntity b) || !connected(a,b)) continue;
            var first = Sable.HELPER.getContaining(a);
            var second = Sable.HELPER.getContaining(b);
            if (first==null || second==null || first==second) continue;
            String av="body:"+first.getUniqueId(), bv="body:"+second.getUniqueId();
            graph.computeIfAbsent(av, ignored -> new LinkedHashSet<>()).add(bv);
            graph.computeIfAbsent(bv, ignored -> new LinkedHashSet<>()).add(av);
        }
    }
}

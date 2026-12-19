package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Rebind the current plot occupant even when an NBT paste bypasses onLoad. */
public final class CarEndRecovery {
    private static final Pattern DT21 = Pattern.compile("[abc]__10[01]-[0-9]+_dt21t?__-[a-f0-9]{16}");
    private static final Map<BlockEntity, Integer> PENDING = new WeakHashMap<>();

    private CarEndRecovery() {}

    public static synchronized void watch(BlockEntity be) {
        if (be.getLevel() == null || !be.getLevel().isClientSide()) PENDING.put(be, 0);
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        Map<BlockEntity, Integer> tasks;
        synchronized (CarEndRecovery.class) {
            if (PENDING.isEmpty()) return;
            tasks = new IdentityHashMap<>(PENDING);
            PENDING.clear();
        }
        tasks.forEach((be, age) -> {
            if (be.isRemoved() || be.getLevel() != null && be.getLevel().isClientSide()) return;
            if (be.getLevel() instanceof ServerLevel level && level.hasChunkAt(be.getBlockPos())
                    && level.getBlockEntity(be.getBlockPos()) == be) {
                if (age == 0 || age == 5 || age == 40) {
                    BogeyTickerRegistration.ensureTicker(be);
                    if (be instanceof CustomGangwayBlockEntity gangway) gangway.registerMount();
                    if (be instanceof AutomaticCouplerBlockEntity hook) ElectricCouplerLinks.track(hook);
                }
                if ((age == 5 || age == 40) && be instanceof AutomaticCouplerBlockEntity hook) {
                    restoreLegacyCar(hook, level);
                    resumeBogey(hook, level);
                }
            }
            if (age < 40) {
                synchronized (CarEndRecovery.class) {
                    PENDING.putIfAbsent(be, age + 1);
                }
            }
        });
    }

    public static boolean isDt21(PhysicsBogeyBlockEntity bogey) {
        return DT21.matcher(model(bogey)).matches();
    }

    // An immediate paste into a recycled plot can lose the first scheduler request
    // while the old owner is still registered. Only retry a pending, uninitialized bogey.
    private static void resumeBogey(AutomaticCouplerBlockEntity hook, ServerLevel level) {
        if (!(Sable.HELPER.getContaining(hook) instanceof ServerSubLevel body) || body.isRemoved()) return;
        var linked = hook.getConnectedBogeyPos();
        var pos = linked != null ? linked : hook.getBlockPos().relative(hook.getFacing(), -3);
        if (!(member(level, body, pos) instanceof PhysicsBogeyBlockEntity bogey)) return;
        if (linked == null && !isDt21(bogey)) return;
        var recovery = (PhysicsBogeyPasteInit) bogey;
        if (recovery.simurail$needsRecovery() && !recovery.simurail$hasValidPhysics()
                && recovery.simurail$lastGameTick() == Long.MIN_VALUE) {
            BogeyRecoveryScheduler.watch(bogey, true);
        }
    }

    // Legacy BP101 plots lost BOTH endpoint offsets and the back-to-back reference
    // together. Match the complete assembly, never choose a bogey by proximity.
    private static void restoreLegacyCar(AutomaticCouplerBlockEntity hook, ServerLevel level) {
        if (hook.getConnectedBogeyPos() != null || !(Sable.HELPER.getContaining(hook) instanceof ServerSubLevel body)
                || body.isRemoved()) return;
        var facing = hook.getFacing();
        var origin = hook.getBlockPos();
        var opposite = origin.relative(facing, -22);
        if (!(member(level, body, opposite) instanceof AutomaticCouplerBlockEntity tail)
                || tail.getFacing() != facing.getOpposite() || tail.getConnectedBogeyPos() != null) return;
        if (!(member(level, body, origin.relative(facing, -3)) instanceof PhysicsBogeyBlockEntity a)
                || !(member(level, body, opposite.relative(facing, 3)) instanceof PhysicsBogeyBlockEntity b)
                || a.getFacing() != facing || b.getFacing() != tail.getFacing()
                || a.getConnected(false) != null || b.getConnected(false) != null) return;
        var type = model(a);
        if (!DT21.matcher(type).matches() || !type.equals(model(b))) return;
        if (!profile(hook, tail, type.charAt(0))) return;
        if (hook.getPersistentData().getBoolean("OmiyaDT21Recovered")
                || tail.getPersistentData().getBoolean("OmiyaDT21Recovered")) return;
        a.connect(false, b, false);
        bind(hook, a);
        bind(tail, b);
    }

    private static String model(PhysicsBogeyBlockEntity bogey) {
        var options = bogey.getOptions();
        if (options == null || options.type == null || options.type.extra() == null) return "";
        return options.type.extra().getString(FreeBogeyCompat.MODEL_ID);
    }

    private static boolean profile(AutomaticCouplerBlockEntity first, AutomaticCouplerBlockEntity second, char type) {
        var a = ((AutomaticCouplerOffset)first).simurail$equipment().model();
        var b = ((AutomaticCouplerOffset)second).simurail$equipment().model();
        return a.startsWith(type + "_front-") && b.startsWith(type + "_rear-")
                || a.startsWith(type + "_rear-") && b.startsWith(type + "_front-");
    }

    private static BlockEntity member(ServerLevel level, ServerSubLevel body, BlockPos pos) {
        if (!level.hasChunkAt(pos) || Sable.HELPER.getContaining(level, pos) != body) return null;
        var be = level.getBlockEntity(pos);
        return be == null || be.isRemoved() ? null : be;
    }

    private static void bind(AutomaticCouplerBlockEntity hook, PhysicsBogeyBlockEntity bogey) {
        hook.connect(false, bogey, true);
        hook.getPersistentData().putBoolean("OmiyaDT21Recovered", true);
        hook.setChanged();
        hook.sendData();
    }
}

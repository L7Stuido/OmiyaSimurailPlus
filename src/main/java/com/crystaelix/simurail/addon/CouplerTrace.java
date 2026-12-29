package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.content.automatic_coupler.AutomaticCoupler;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlock;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Optional diagnostic build. Observe normal interactions without changing the wire format. */
public final class CouplerTrace {
    private CouplerTrace() {}

    private static volatile Path log;
    private static final List<Watch> pending = new ArrayList<>();
    private record Watch(ServerLevel level, long tick, int player, BlockEntity end, BlockEntity peer) {}

    public static boolean enabled() { return log != null; }

    static void enable() {
        log = FMLPaths.GAMEDIR.get().resolve("logs/osp-coupler.log");
        try {
            Files.createDirectories(log.getParent());
            write("SESSION OSP coupler diagnostic");
        } catch (IOException ex) {
            disable(ex);
        }
    }

    private static void disable(IOException ex) {
        log = null;
        com.mojang.logging.LogUtils.getLogger().warn("Cannot write OSP coupler diagnostics", ex);
    }

    private static synchronized void write(String text) {
        if (log == null) return;
        try {
            if (Files.exists(log) && Files.size(log) > 2_097_152) {
                Files.move(log, log.resolveSibling("osp-coupler.previous.log"), StandardCopyOption.REPLACE_EXISTING);
            }
            Files.writeString(log, LocalDateTime.now() + " " + text + System.lineSeparator(),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ex) {
            disable(ex);
        }
    }

    private static String hit(Level level, HitResult ray) {
        if (ray == null) return "none";
        if (!(ray instanceof BlockHitResult block) || ray.getType() != HitResult.Type.BLOCK)
            return ray.getType().name();
        var pos = block.getBlockPos();
        if (!level.hasChunkAt(pos)) return "unloaded@" + pos.toShortString();
        var be = level.getBlockEntity(pos);
        String id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
        String target = id + " pos=" + pos.toShortString() + " face=" + block.getDirection()
                + " local=" + ray.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
        if (be instanceof AutomaticCoupler end) {
            target += " part=" + CouplerSettings.actionAt(end, block.getLocation());
            if (end instanceof AutomaticCouplerOffset offset) target += " model=" + offset.simurail$equipment().model();
        }
        return target;
    }

    public static void interaction(Player player, String stage, HitResult ray) {
        if (!enabled()) return;
        try {
            Level level = player.level();
            write((level.isClientSide() ? "C" : "S") + " tick=" + level.getGameTime() + " p=" + player.getId()
                    + " " + stage + " shift=" + player.isShiftKeyDown() + " spectator=" + player.isSpectator()
                    + " build=" + player.mayBuild() + " main=" + BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem())
                    + " off=" + BuiltInRegistries.ITEM.getKey(player.getOffhandItem().getItem()) + " hit=" + hit(level, ray));
        } catch (RuntimeException | LinkageError ex) {
            write("Unable to inspect hit " + ex.getClass().getSimpleName());
        }
    }

    private static String hose(ServerSubLevel body, BlockPos pos) {
        // Look up optional RailBrakes only for an actual, loaded endpoint in this plot.
        for (var holder : body.getPlot().getLoadedChunks()) {
            for (var be : holder.getChunk().getBlockEntities().values()) {
                if (!be.getClass().getName().equals("cn.wanggong.railbrakes.blockentity.BpConnectorBlockEntity")) continue;
                try {
                    var type = be.getClass();
                    var ref = type.getMethod("simurailCouplerReference").invoke(be);
                    if (ref == null || !pos.equals(ref.getClass().getMethod("pos").invoke(ref))) continue;
                    return "joined=" + type.getMethod("hoseJoined").invoke(be)
                            + ",auto=" + type.getMethod("automaticCouplingLinked").invoke(be);
                } catch (ReflectiveOperationException | LinkageError ex) {
                    return "unavailable";
                }
            }
        }
        return "unbound";
    }

    private static String state(ServerLevel level, BlockEntity be) {
        if (!(be instanceof AutomaticCoupler end) || !(be instanceof KnuckleLatch latch)) return "none";
        var pos = be.getBlockPos();
        if (be.isRemoved() || !level.hasChunkAt(pos) || level.getBlockEntity(pos) != be) return "removed";
        var body = Sable.HELPER.getContaining(be);
        var state = be.getBlockState();
        var peer = end.getCouplerPartner();
        return "pos=" + pos.toShortString() + " body=" + (body == null ? "world" : body.getUniqueId())
                + " partner=" + (peer == null ? "none" : peer.toShortString())
                + " peerBody=" + latch.getCouplerPartnerSubLevelID()
                + " joint=" + latch.simurail$validCouplerJoint()
                + " held=" + (end instanceof AutomaticCouplerOffset offset && offset.simurail$inhibited())
                + " powered=" + state.getOptionalValue(AutomaticCouplerBlock.POWERED).orElse(false)
                + " triggered=" + state.getOptionalValue(AutomaticCouplerBlock.TRIGGERED).orElse(false)
                + " canConnect=" + end.canCouplerConnect()
                + " BP=" + (body instanceof ServerSubLevel server ? hose(server, pos) : "none");
    }

    private static void snapshot(Watch watch, String stage) {
        try {
            write("S tick=" + watch.level.getGameTime() + " p=" + watch.player + " " + stage
                    + " A[" + state(watch.level, watch.end) + "] B[" + state(watch.level, watch.peer) + "]");
        } catch (RuntimeException | LinkageError ex) {
            write("Unable to inspect coupler " + ex.getClass().getSimpleName());
        }
    }

    public static void before(ServerPlayer player, AutomaticCoupler end) {
        if (!enabled()) return;
        var level = player.serverLevel();
        var peer = end.getCouplerPartner();
        var partner = peer != null && level.hasChunkAt(peer) ? level.getBlockEntity(peer) : null;
        var watch = new Watch(level, level.getGameTime(), player.getId(), (BlockEntity) end, partner);
        snapshot(watch, "BEFORE");
        if (pending.size() < 128) pending.add(watch);
    }

    static void tick(ServerTickEvent.Post event) {
        pending.removeIf(watch -> {
            long age = watch.level.getGameTime() - watch.tick;
            if (age == 0 || age == 1 || age == 5 || age == 20 || age == 40) snapshot(watch, "AFTER+" + age);
            return age >= 40 || age < 0;
        });
    }

    static void stop(ServerStoppedEvent event) { pending.clear(); }
}

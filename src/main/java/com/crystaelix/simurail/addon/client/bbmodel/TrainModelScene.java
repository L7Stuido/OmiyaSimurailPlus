package com.crystaelix.simurail.addon.client.bbmodel;

import com.crystaelix.simurail.addon.CarEndRecovery;
import com.crystaelix.simurail.addon.SteamWheel;
import com.crystaelix.simurail.addon.FreeBogeyAnimationClock;
import com.crystaelix.simurail.addon.FreeBogeyCompat;
import com.crystaelix.simurail.addon.FreeBogeyRenderer;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4d;
import org.joml.Vector3d;

/** Tracks actual chunk BEs, including offscreen Sable plots. BER, Flywheel, shadow passes
 * and menu previews do not register geometry. Create actors belong to their carrier entity. */
public final class TrainModelScene {
    private static final Set<BlockEntity> LOADED = Collections.newSetFromMap(new WeakHashMap<>());
    private static final WeakHashMap<PhysicsBogeyBlockEntity, Long> PENDING = new WeakHashMap<>();
    private static final boolean CEE = ModList.get().isLoaded("electroenergetics");

    private TrainModelScene() {}

    public static void track(BlockEntity be) {
        if (be.getLevel() instanceof ClientLevel && (be instanceof PhysicsBogeyBlockEntity
                || CEE && PantographScene.isPantograph(be))) {
            synchronized (LOADED) {
                if (LOADED.add(be) && be instanceof PhysicsBogeyBlockEntity bogey) {
                    PENDING.put(bogey, be.getLevel().getGameTime() + 80);
                }
            }
        }
    }

    public static void clear() {
        synchronized (LOADED) {
            LOADED.clear();
            PENDING.clear();
        }
        FreeBogeyAnimationClock.clearWorld();
        NeoForge.EVENT_BUS.post(new TrainModelFrame(List::of));
    }

    /** A recycled Sable plot may retain uncompiled sections despite the BEs being ready. */
    private static void recoverSections(ClientLevel level) {
        synchronized (LOADED) {
            var pending = PENDING.entrySet().iterator();
            while (pending.hasNext()) {
                var entry = pending.next();
                var bogey = entry.getKey();
                if (bogey.getLevel() == level && !bogey.isRemoved() && entry.getValue() > level.getGameTime()) continue;
                pending.remove();
                var pos = bogey.getBlockPos();
                if (bogey.getLevel() != level || bogey.isRemoved() || !level.hasChunkAt(pos)
                        || level.getBlockEntity(pos) != bogey || !CarEndRecovery.isDt21(bogey)
                        || !(Sable.HELPER.getContainingClient(bogey) instanceof ClientSubLevel body)
                        || body.isRemoved() || !body.isFinalized()) continue;
                var render = body.getRenderData();
                if (render == null) continue;
                boolean retry = false;
                // Cover the cab, bogey and gangway sections, including the roof.
                for (int offset : new int[]{-8, 3}) {
                    var section = pos.relative(bogey.getFacing(), offset);
                    for (int y = pos.getY() >> 4; y <= (pos.getY() + 5) >> 4; y++) {
                        int x = section.getX() >> 4;
                        int z = section.getZ() >> 4;
                        if (!render.isSectionCompiled(x, y, z)) {
                            render.setDirty(x, y, z, true);
                            retry = true;
                        }
                    }
                }
                if (retry) {
                    render.compileSections(net.minecraft.client.PrioritizeChunkUpdates.NEARBY,
                            new net.minecraft.client.renderer.chunk.RenderRegionCache(),
                            Minecraft.getInstance().gameRenderer.getMainCamera());
                    return;
                }
            }
        }
    }

    public static void beginFrame(RenderFrameEvent.Pre frame) {
        SteamWheel.beginFrame(System.nanoTime(), Minecraft.getInstance().isPaused(),
                Minecraft.getInstance().level == null ? 20 : Minecraft.getInstance().level.tickRateManager().tickrate());
        FreeBogeyAnimationClock.beginFrame();
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        recoverSections(level);
        float tick = frame.getPartialTick().getGameTimeDeltaPartialTick(false);
        NeoForge.EVENT_BUS.post(new TrainModelFrame(() -> collect(level, tick)));
    }

    private static List<TrainModelFrame.Instance> collect(ClientLevel level, float tick) {
        List<BlockEntity> loaded;
        synchronized (LOADED) {
            LOADED.removeIf(be -> be.isRemoved() || be.getLevel() != level);
            loaded = List.copyOf(LOADED);
        }
        List<TrainModelFrame.Instance> instances = new ArrayList<>();
        for (var be : loaded) {
            var pos = be.getBlockPos();
            if (!level.hasChunkAt(pos) || level.getBlockEntity(pos) != be) continue;
            var owner = Sable.HELPER.getContainingClient(be);
            var origin = new Vector3d(pos.getX(), pos.getY(), pos.getZ());
            var key = new TrainModelFrame.Key(level.dimension().location(), owner == null ? null : owner.getUniqueId(), pos);
            if (be instanceof PhysicsBogeyBlockEntity bogey) {
                var data = bogey.getBogeyData();
                if (!FreeBogeyCompat.isFree(data) || data.getString(FreeBogeyCompat.MODEL_ID).isBlank()) continue;
                String id = FreeBogeyRenderer.resolveImportedModelId(data);
                var model = id == null ? null : BbModelLibrary.model(id);
                if (model == null || bogey.getOptions().type == null) continue;
                var mount = new PoseStack();
                FreeBogeyRenderer.applyPivotTransform(bogey, tick, mount);
                FreeBogeyRenderer.applyModelTransform(data, mount);
                var clip = model.animation(FreeBogeyCompat.animationName(data));
                double time;
                if (SteamWheel.enabled(data)) {
                    var frame = ((SteamWheel.Carrier)bogey).simurail$steamWheel().mounted(bogey, tick);
                    time = BbModelLibrary.steamTime(clip, frame);
                    if (clip != null) clip = clip.steam(frame);
                } else {
                    time = FreeBogeyAnimationClock.sample(bogey, id, data, bogey.getWheelAngle(tick), .5);
                }
                instances.add(model.instance(key, worldAt(owner, origin, tick).mul(new Matrix4d(mount.last().pose())),
                        clip, time,
                        model.hasLinks() ? BogeyLinkPose.bodyInBogey(bogey, tick) : null));
            } else if (CEE) {
                PantographScene.stationary(instances, be, key, worldAt(owner, origin, tick), tick);
            }
        }
        if (CEE) PantographScene.actors(instances, level);
        return instances;
    }

    static Matrix4d worldAt(ClientSubLevel owner, Vector3d origin, float tick) {
        if (owner == null) return new Matrix4d().translation(origin);
        var pose = owner.renderPose(tick);
        return new Matrix4d().translation(pose.transformPosition(origin)).rotate(pose.orientation());
    }
}

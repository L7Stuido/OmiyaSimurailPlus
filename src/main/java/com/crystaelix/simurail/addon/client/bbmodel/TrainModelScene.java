package com.crystaelix.simurail.addon.client.bbmodel;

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
    private static final boolean CEE = ModList.get().isLoaded("electroenergetics");

    private TrainModelScene() {}

    public static void track(BlockEntity be) {
        if (be.getLevel() instanceof ClientLevel && (be instanceof PhysicsBogeyBlockEntity
                || CEE && PantographScene.isPantograph(be))) {
            synchronized (LOADED) { LOADED.add(be); }
        }
    }

    public static void clear() {
        synchronized (LOADED) { LOADED.clear(); }
        FreeBogeyAnimationClock.clearWorld();
        NeoForge.EVENT_BUS.post(new TrainModelFrame(List::of));
    }

    public static void beginFrame(RenderFrameEvent.Pre frame) {
        FreeBogeyAnimationClock.beginFrame();
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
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
                double time = FreeBogeyAnimationClock.sample(bogey, id, data, bogey.getWheelAngle(tick), .5);
                instances.add(model.instance(key, worldAt(owner, origin, tick).mul(new Matrix4d(mount.last().pose())),
                        model.animation(FreeBogeyCompat.animationName(data)), time,
                        model.hasLinks() ? BogeyLinkPose.bodyInBogey(bogey, tick) : null));
            } else if (CEE && CeePantographSkin.isActive()) {
                PantographScene.stationary(instances, be, key, worldAt(owner, origin, tick), tick);
            }
        }
        if (CEE && CeePantographSkin.isActive()) PantographScene.actors(instances, level);
        return instances;
    }

    static Matrix4d worldAt(ClientSubLevel owner, Vector3d origin, float tick) {
        if (owner == null) return new Matrix4d().translation(origin);
        var pose = owner.renderPose(tick);
        return new Matrix4d().translation(pose.transformPosition(origin)).rotate(pose.orientation());
    }
}

package com.crystaelix.simurail.addon.client.bbmodel;

import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import org.joml.Vector3f;

public final class CeePantographSkin {
    private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath(
            SimurailBrakeWeakener.MOD_ID, "pantograph/cee-single-arm.bbmodel");
    private static final int INTERVALS = 256;
    private static Skin active;
    private static long generation;
    private static boolean disconnected;

    private CeePantographSkin() {}

    public static void addPack(AddPackFindersEvent event) {
        event.addPackFinders(ResourceLocation.fromNamespaceAndPath(SimurailBrakeWeakener.MOD_ID, "resourcepacks/cee_single_arm"),
                PackType.CLIENT_RESOURCES, Component.literal("CEE 单臂受电弓"), PackSource.BUILT_IN, false, Pack.Position.TOP);
    }

    public static void registerReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) CeePantographSkin::reload);
    }

    private static void reload(ResourceManager resources) {
        release();
        disconnected = false;
        var file = resources.getResource(FILE);
        if (file.isEmpty()) return;
        BbModelLibrary.Model model = null;
        try (var stream = file.get().open()) {
            byte[] bytes = stream.readNBytes((int) BbModelLibrary.MAX_MODEL_BYTES + 1);
            if (bytes.length > BbModelLibrary.MAX_MODEL_BYTES) throw new IOException("Model too large");
            var json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            model = BbModelLibrary.Model.parseWithSource("pantograph/single_arm", name -> {
                var path = MaterialImages.safePath(name);
                if (path == null) return null;
                var id = ResourceLocation.tryBuild(FILE.getNamespace(), "pantograph/" + path.toString().replace('\\', '/'));
                var resource = id == null ? java.util.Optional.<net.minecraft.server.packs.resources.Resource>empty() : resources.getResource(id);
                return resource.isPresent() ? resource.get().open() : null;
            }, json, ++generation);
            active = Skin.bind(model);
            LogUtils.getLogger().info("Loaded CEE pantograph skin from {}", file.get().sourcePackId());
        } catch (IOException | RuntimeException ex) {
            if (model != null) model.close();
            LogUtils.getLogger().warn("Could not load CEE pantograph skin {}", FILE, ex);
        }
    }

    private static void release() {
        if (active != null) active.model.close();
        active = null;
    }

    public static void logout() { release(); disconnected = true; }
    public static void login() {
        if (disconnected) reload(net.minecraft.client.Minecraft.getInstance().getResourceManager());
    }

    public static boolean isActive() { return active != null; }

    public static void render(Direction facing, float extension, PoseStack pose,
                              MultiBufferSource buffers, int light, int overlay) {
        Skin skin = active;
        pose.pushPose();
        try {
            applyMount(skin, facing, pose);
            skin.model.render(pose, buffers, light, overlay, skin.clip, animationTime(skin, extension), null);
        } finally {
            pose.popPose();
        }
    }

    static TrainModelFrame.Instance instance(TrainModelFrame.Key key, org.joml.Matrix4d world,
                                              Direction facing, float extension) {
        Skin skin = active;
        PoseStack mount = new PoseStack();
        applyMount(skin, facing, mount);
        return skin.model.instance(key, world.mul(new org.joml.Matrix4d(mount.last().pose())), skin.clip,
                animationTime(skin, extension), null);
    }

    private static void applyMount(Skin skin, Direction facing, PoseStack pose) {
        pose.translate(.5 - facing.getStepX() * .25, 0, .5 - facing.getStepZ() * .25);
        pose.mulPose(Axis.YP.rotationDegrees(-90 - facing.toYRot()));
        pose.translate(-skin.folded.x / 16, 0, -skin.folded.z / 16);
    }

    private static double animationTime(Skin skin, float extension) {
        double height = .5 + 1.875 * Mth.cos((-75 + extension * 30) * Mth.DEG_TO_RAD)
                + 1.9 * Mth.cos((89 - extension * 50) * Mth.DEG_TO_RAD);
        return skin.timeAt(height * 16);
    }

    private record Skin(BbModelLibrary.Model model, BbModelAnimation clip, Vector3f folded, double[] heights) {
        static Skin bind(BbModelLibrary.Model model) throws IOException {
            var clip = model.clip("raise");
            if (!model.isRenderable() || clip == null || clip.loop()) throw new IOException("Expected geometry and a non-looping raise clip");
            double[] heights = new double[INTERVALS + 1];
            var folded = model.marker("contact", clip, 0);
            if (folded == null) throw new IOException("Missing contact group");
            for (int i = 0; i <= INTERVALS; i++) {
                var p = model.marker("contact", clip, clip.length() * i / INTERVALS);
                if (!p.isFinite() || (i > 0 && p.y <= heights[i - 1])) throw new IOException("Contact must rise continuously");
                heights[i] = p.y;
            }
            return new Skin(model, clip, folded, heights);
        }

        double timeAt(double height) {
            if (height <= heights[0]) return 0;
            if (height >= heights[INTERVALS]) return clip.length();
            int index = Arrays.binarySearch(heights, height);
            if (index >= 0) return index * clip.length() / INTERVALS;
            int high = -index - 1;
            int low = high - 1;
            double sub = (height - heights[low]) / (heights[high] - heights[low]);
            return (low + sub) * clip.length() / INTERVALS;
        }
    }
}

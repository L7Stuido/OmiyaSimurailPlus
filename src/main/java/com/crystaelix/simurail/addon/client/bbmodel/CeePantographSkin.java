package com.crystaelix.simurail.addon.client.bbmodel;

import com.crystaelix.simurail.addon.PantographModelTransform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.io.IOException;
import java.util.Arrays;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Vector3f;

public final class CeePantographSkin {
    private static final int INTERVALS = 256;
    private final BbModelLibrary.Model model;
    private final BbModelAnimation clip;
    private final Vector3f folded;
    private final double[] heights;

    private CeePantographSkin(BbModelLibrary.Model model, BbModelAnimation clip, Vector3f folded, double[] heights) {
        this.model = model;
        this.clip = clip;
        this.folded = folded;
        this.heights = heights;
    }

    record Binding(CeePantographSkin skin, String error) {}

    static Binding inspect(BbModelLibrary.Model model) {
        try {
            return new Binding(bind(model), "");
        } catch (IOException e) {
            return new Binding(null, e.getMessage());
        }
    }

    public static String validationError(String id) {
        var model = BbModelLibrary.model(id);
        return model == null ? "missing" : model.pantograph().error();
    }

    static CeePantographSkin resolve(String id) {
        if (id.isEmpty()) return null;
        var model = BbModelLibrary.model(id);
        if (model == null) {
            BbModelLibrary.loadRequested(id);
            model = BbModelLibrary.model(id);
        }
        if (model == null) {
            BbModelClientSync.request(id);
            return null;
        }
        var skin = model.pantograph().skin();
        if (skin != null) BbModelClientSync.offer(id);
        return skin;
    }

    public boolean render(Direction facing, float extension, Vec3 offset, PantographModelTransform transform,
            PoseStack parent, MultiBufferSource buffers, int light, int overlay) {
        // Sable and Create own the parent stack. Model traversal only touches this local stack.
        var pose = new PoseStack();
        pose.mulPose(parent.last().pose());
        pose.translate(offset.x, offset.y, offset.z);
        applyMount(facing, transform, pose);
        try {
            model.render(pose, buffers, light, overlay, clip, animationTime(extension), null);
            return true;
        } catch (RuntimeException ex) {
            model.disablePantograph(ex);
            return false;
        }
    }

    TrainModelFrame.Instance instance(TrainModelFrame.Key key, Matrix4d world, Direction facing, float extension,
            PantographModelTransform transform) {
        var mount = new PoseStack();
        applyMount(facing, transform, mount);
        try {
            return model.instance(key, world.mul(new Matrix4d(mount.last().pose())), clip, animationTime(extension), null);
        } catch (RuntimeException ex) {
            model.disablePantograph(ex);
            return null;
        }
    }

    void applyMount(Direction facing, PantographModelTransform transform, PoseStack pose) {
        pose.translate(.5 - facing.getStepX() * .25, 0, .5 - facing.getStepZ() * .25);
        pose.mulPose(Axis.YP.rotationDegrees(-90 - facing.toYRot()));
        pose.translate(-folded.x / 16, 0, -folded.z / 16);
        if (transform.equals(PantographModelTransform.IDENTITY)) return;
        var offset = transform.offset();
        var rotation = transform.rotation();
        pose.translate(offset.x() / 16.0, offset.y() / 16.0, offset.z() / 16.0);
        pose.mulPose(new org.joml.Quaternionf().rotationXYZ(rotation.x() * Mth.DEG_TO_RAD,
                rotation.y() * Mth.DEG_TO_RAD, rotation.z() * Mth.DEG_TO_RAD));
    }

    private double animationTime(float extension) {
        double height = .5 + 1.875 * Mth.cos((-75 + extension * 30) * Mth.DEG_TO_RAD)
                + 1.9 * Mth.cos((89 - extension * 50) * Mth.DEG_TO_RAD);
        return timeAt(height * 16);
    }

    private static CeePantographSkin bind(BbModelLibrary.Model model) throws IOException {
        var clip = model.clip("raise");
        if (!model.isRenderable() || clip == null || clip.loop()) throw new IOException("raise");
        double[] heights = new double[INTERVALS + 1];
        var folded = model.marker("contact", clip, 0);
        if (folded == null) throw new IOException("contact");
        for (int i = 0; i <= INTERVALS; i++) {
            var p = model.marker("contact", clip, clip.length() * i / INTERVALS);
            if (!p.isFinite() || (i > 0 && p.y <= heights[i - 1])) throw new IOException("height");
            heights[i] = p.y;
        }
        return new CeePantographSkin(model, clip, folded, heights);
    }

    double timeAt(double height) {
        if (Double.isNaN(height) || height <= heights[0]) return 0;
        if (height >= heights[INTERVALS]) return clip.length();
        int index = Arrays.binarySearch(heights, height);
        if (index >= 0) return index * clip.length() / INTERVALS;
        int high = -index - 1;
        int low = high - 1;
        double sub = (height - heights[low]) / (heights[high] - heights[low]);
        return (low + sub) * clip.length() / INTERVALS;
    }
}

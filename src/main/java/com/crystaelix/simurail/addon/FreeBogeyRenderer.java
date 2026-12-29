package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.addon.client.bbmodel.BogeyLinkPose;
import java.util.function.Supplier;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.content.trains.bogey.BogeySizes.BogeySize;
import com.simibubi.create.content.trains.bogey.BogeyStyle;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import com.crystaelix.simurail.api.math.SimurailMathf;
import org.joml.Vector3f;

/**
 * 自由转向架外观：多轴实例化气鸣轮轴，并绘制导入的 BBModel。
 * Free-bogie appearance: instance Railways axles and draw imported BBModels.
 */
public final class FreeBogeyRenderer {
    private FreeBogeyRenderer() {}

    /**
     * Resolves the model that should be used for a free bogey.  An explicit
     * model id is authoritative: if that id is not loaded, the stock axle
     * appearance is used instead of silently selecting another configured file.
     * An empty id always selects the generated axle appearance. Models are
     * selected explicitly in the menu, so adding a file to the model directory
     * cannot unexpectedly change an existing bogey.
     *
     * This method intentionally keeps the BBModel library behind reflection.
     * FreeBogeyRenderer is referenced by client mixins, but the common addon
     * must remain loadable on a dedicated server.
     */
    public static String resolveImportedModelId(CompoundTag data) {
        if(!FreeBogeyCompat.isFree(data)) return null;
        String requested = data.contains(FreeBogeyCompat.MODEL_ID)
                ? data.getString(FreeBogeyCompat.MODEL_ID).trim() : "";
        try {
            Class<?> loader = Class.forName("com.crystaelix.simurail.addon.client.bbmodel.BbModelLibrary");
            var isRenderable = loader.getMethod("isRenderable", String.class);
            var loadConfigured = loader.getMethod("loadRequested", String.class);
            if(requested.isBlank()) return null;
            if((Boolean)isRenderable.invoke(null, requested)) {
                offerShared(requested);
                return requested;
            }
            // A saved bogey can outlive the client session that imported its
            // model.  Load config-backed models lazily before giving up.
            loadConfigured.invoke(null, requested);
            if((Boolean)isRenderable.invoke(null, requested)) {
                offerShared(requested);
                return requested;
            }
            requestShared(requested);
            return null;
        }
        catch(ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return null;
        }
    }

    /** 本地能渲染时把包登记到服务器。 / Offer a locally renderable package to the server. */
    private static void offerShared(String id) {
        try {
            Class.forName("com.crystaelix.simurail.addon.client.bbmodel.BbModelClientSync")
                    .getMethod("offer", String.class).invoke(null, id);
        }
        catch(ReflectiveOperationException | LinkageError | RuntimeException ignored) { }
    }

    /** 本地没有此 id 时向服务器请求。 / Request a missing id from the server. */
    private static void requestShared(String id) {
        try {
            Class.forName("com.crystaelix.simurail.addon.client.bbmodel.BbModelClientSync")
                    .getMethod("request", String.class).invoke(null, id);
        }
        catch(ReflectiveOperationException | LinkageError | RuntimeException ignored) { }
    }

    /** Returns true only when the selected free bogey has a model that can render. */
    public static boolean hasRenderableImportedModel(CompoundTag data) {
        return resolveImportedModelId(data) != null;
    }

    public static void render(BogeyStyle style, BogeySize size, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, float wheelAngle, CompoundTag data,
            boolean upsideDown) {
        render(style, size, partialTick, pose, buffers, light, overlay, wheelAngle, data, upsideDown, null);
    }

    public static void render(BogeyStyle style, BogeySize size, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, float wheelAngle, CompoundTag data,
            boolean upsideDown, PhysicsBogeyBlockEntity bogey) {
        if(!FreeBogeyCompat.isFree(data)) {
            style.render(size, partialTick, pose, buffers, light, overlay, wheelAngle, data, upsideDown);
            return;
        }
        boolean imported = renderImportedModel(data, pose, buffers, light, overlay, wheelAngle, bogey, partialTick);
        if(FreeBogeyCompat.isAnimated(data) && !imported && !FreeBogeyCompat.showAxles(data)) return;
        if(imported && !FreeBogeyCompat.showAxles(data)) return;
        int count = FreeBogeyCompat.axleCount(data);
        for(int i = 0; i < count; i++) {
            pose.pushPose();
            applyAxleTransform(data, pose, i);
            style.render(size, partialTick, pose, buffers, light, overlay, wheelAngle, data, upsideDown);
            pose.popPose();
        }
    }

    public static void applyAxleTransform(CompoundTag data, PoseStack pose, int index) {
        pose.translate(
                FreeBogeyCompat.axleOffset(data, FreeBogeyCompat.AXLE_OFFSET_X),
                FreeBogeyCompat.axleOffset(data, FreeBogeyCompat.AXLE_OFFSET_Y),
                FreeBogeyCompat.axleAlong(data, index));
    }

    public static void renderAxlePreview(PoseStack pose, MultiBufferSource buffers, CompoundTag data) {
        if(!FreeBogeyCompat.isFree(data)) return;
        VertexConsumer consumer = buffers.getBuffer(RenderType.lines());
        PoseStack.Pose last = pose.last();
        int count = FreeBogeyCompat.axleCount(data);
        float x = FreeBogeyCompat.axleOffset(data, FreeBogeyCompat.AXLE_OFFSET_X);
        float y = FreeBogeyCompat.axleOffset(data, FreeBogeyCompat.AXLE_OFFSET_Y);
        float halfGauge = 0.9f;
        float tick = 0.28f;
        for(int i = 0; i < count; i++) {
            float z = FreeBogeyCompat.axleAlong(data, i);
            line(consumer, last, x - halfGauge, y, z, x + halfGauge, y, z);
            line(consumer, last, x, y - tick, z, x, y + tick, z);
        }
    }

    private static void line(VertexConsumer consumer, PoseStack.Pose pose,
            float x0, float y0, float z0, float x1, float y1, float z1) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float dz = z1 - z0;
        float len = (float)Math.sqrt(dx * dx + dy * dy + dz * dz);
        if(len < 1e-4f) return;
        float nx = dx / len;
        float ny = dy / len;
        float nz = dz / len;
        consumer.addVertex(pose, x0, y0, z0).setColor(255, 36, 36, 255).setNormal(pose, nx, ny, nz);
        consumer.addVertex(pose, x1, y1, z1).setColor(255, 36, 36, 255).setNormal(pose, nx, ny, nz);
    }

    /** Draws only the imported mesh. Flywheel keeps stock axles when they are enabled. */
    public static boolean renderImportedOnly(CompoundTag data, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay) {
        return renderImportedModel(data, pose, buffers, light, overlay, 0, null, 0);
    }

    private static boolean renderImportedModel(CompoundTag data, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay, float wheelAngle, PhysicsBogeyBlockEntity bogey, float partialTick) {
        String id = resolveImportedModelId(data);
        if(id == null) return false;
        try {
            Class<?> loader = Class.forName("com.crystaelix.simurail.addon.client.bbmodel.BbModelLibrary");
            pose.pushPose();
            try {
                applyModelTransform(data, pose);
                String animation = FreeBogeyCompat.animationName(data);
                Supplier<Matrix4f> bodyPose = bogey == null ? null : () -> BogeyLinkPose.bodyInBogey(bogey, partialTick);
                if (bogey != null && bogey.getLevel() != null && SteamWheel.enabled(data)) {
                    var frame = ((SteamWheel.Carrier)bogey).simurail$steamWheel().mounted(bogey, partialTick);
                    var steam = loader.getMethod("renderSteamBogey", String.class, PoseStack.class, MultiBufferSource.class,
                            int.class, int.class, String.class, SteamWheel.Frame.class, Supplier.class, net.minecraft.world.level.block.entity.BlockEntity.class);
                    return (boolean)steam.invoke(null, id, pose, buffers, light, overlay, animation, frame, bodyPose, bogey);
                }
                double time = FreeBogeyAnimationClock.sample(id, data, wheelAngle, 0.5);
                var method = loader.getMethod("renderMountedBogey", String.class, PoseStack.class, MultiBufferSource.class,
                        int.class, int.class, String.class, double.class, Supplier.class, net.minecraft.world.level.block.entity.BlockEntity.class);
                Object rendered = method.invoke(null, id, pose, buffers, light, overlay, animation, time, bodyPose, bogey);
                return !(rendered instanceof Boolean b) || b;
            }
            finally {
                pose.popPose();
            }
        }
        catch(ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            // Client-only model support must never break a dedicated server.
            return false;
        }
    }

    public static void applyPivotTransform(PhysicsBogeyBlockEntity be, float partialTick, PoseStack pose) {
        var offset = be.getRenderPivotOffset(partialTick, new Vector3f());
        pose.translate(0.5f, 0.5f, 0.5f);
        pose.translate(offset.x, offset.y, offset.z);
        pose.mulPose(be.getRenderPivotRot(partialTick, new Quaternionf()));
        pose.translate(0, (be.isInverted() ? 1 : -1) * be.getOptions().getAxleOffset(), 0);
        pose.mulPose(new Quaternionf(SimurailMathf.ROT_ZNYPXP));
    }

    public static void applyModelTransform(CompoundTag data, PoseStack pose) {
        if(!FreeBogeyCompat.isFree(data)) return;
        pose.translate(data.getInt(FreeBogeyCompat.MODEL_X) / 16f,
                data.getInt(FreeBogeyCompat.MODEL_Y) / 16f,
                data.getInt(FreeBogeyCompat.MODEL_Z) / 16f);
        Quaternionf q = new Quaternionf().rotateX((float)Math.toRadians(data.getInt(FreeBogeyCompat.MODEL_RX)))
                .rotateY((float)Math.toRadians(data.getInt(FreeBogeyCompat.MODEL_RY)))
                .rotateZ((float)Math.toRadians(data.getInt(FreeBogeyCompat.MODEL_RZ)));
        pose.mulPose(q);
    }
}

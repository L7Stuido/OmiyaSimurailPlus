package com.crystaelix.simurail.addon.client.bbmodel;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;
import org.joml.Matrix4dc;
import org.joml.Matrix4fc;

/** Client game-bus event before world rendering. A backend consumes a complete replacement
 * snapshot, including the empty frame on logout. Unobserved frames never evaluate models. */
public final class TrainModelFrame extends Event {
    private final Supplier<List<Instance>> collect;
    private List<Instance> instances;

    TrainModelFrame(Supplier<List<Instance>> collect) { this.collect = collect; }

    /** Call synchronously on the render thread. Topology and material objects are shared across frames. */
    public List<Instance> instances() {
        if (instances == null) instances = List.copyOf(collect.get());
        return instances;
    }

    record LightRay(org.joml.Vector3dc source, org.joml.Vector3dc surface, int rgb) {}
    final java.util.List<LightRay> receivedLights = new java.util.ArrayList<>();

    /** Backends may report actual accepted source/surface pairs for the lights debug view. */
    public boolean wantsReceivedLights() { return ModelLightingDebug.wantsLights(); }
    public void receivedLight(org.joml.Vector3dc worldSource, org.joml.Vector3dc worldSurface, int rgb) {
        if (wantsReceivedLights() && receivedLights.size() < 8192)
            receivedLights.add(new LightRay(new org.joml.Vector3d(worldSource), new org.joml.Vector3d(worldSurface), rgb));
    }

    public record Key(ResourceLocation dimension, UUID vehicle, BlockPos localPosition) {}
    public record Instance(Key key, String modelGeneration, Matrix4dc modelToWorld, List<NodePose> nodes) {}
    public record NodePose(NodeMesh mesh, Matrix4fc nodeToModel) {}
    public record NodeMesh(int elementIndex, String uuid, List<Triangle> triangles) {}
    /** Vertices use blocks and normalized base UV. Intersect two-sided, once per surface hit.
     * The two triangles of a cube face share surfaceId. Coincident reverse faces at the
     * same ray distance represent one sheet and must not attenuate twice. */
    public record Vertex(float x, float y, float z, float u, float v) {}
    public record Triangle(int surfaceId, Material material, Vertex a, Vertex b, Vertex c,
                           float nx, float ny, float nz) {}

    public static final class Material {
        public final int sourceIndex;
        public final ResourceLocation albedo, normal, specular;
        public final int width, height;
        public final boolean translucent;
        private final byte[] alpha;

        Material(int index, ResourceLocation id, MaterialImages.Image base, boolean normal, boolean specular) {
            sourceIndex = index;
            albedo = id;
            this.normal = normal ? ModelTexturePack.companion(id, "_n") : null;
            this.specular = specular ? ModelTexturePack.companion(id, "_s") : null;
            width = base.width();
            height = base.height();
            alpha = base.alpha();
            translucent = base.translucent();
        }

        public int alphaAt(float u, float v) {
            if (alpha == null) return 255;
            int x = Math.min(width - 1, (int)((u - Math.floor(u)) * width));
            int y = Math.min(height - 1, (int)((v - Math.floor(v)) * height));
            return alpha[y * width + x] & 255;
        }
    }
}

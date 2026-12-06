package com.crystaelix.simurail.addon.client.bbmodel;

import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix3d;
import org.joml.Matrix4d;
import org.joml.Vector3d;

@EventBusSubscriber(modid = SimurailBrakeWeakener.MOD_ID, value = Dist.CLIENT)
public final class ModelLightingDebug {
    private enum Mode { OFF, NORMALS, MESH, LIGHTS }
    private static Mode mode = Mode.OFF;
    private static TrainModelFrame frame;
    private ModelLightingDebug() {}

    @SubscribeEvent public static void command(RegisterClientCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal("simurailmodeldebug");
        for (Mode value : Mode.values()) cmd.then(Commands.literal(value.name().toLowerCase(Locale.ROOT)).executes(ctx -> {
            mode = value;
            frame = null;
            return 1;
        }));
        event.getDispatcher().register(cmd);
    }

    @SubscribeEvent public static void capture(TrainModelFrame current) {
        if (mode == Mode.OFF) return;
        current.instances();
        frame = current;
    }

    static boolean wantsLights() { return mode == Mode.LIGHTS; }

    @SubscribeEvent public static void draw(RenderLevelStageEvent event) {
        if (frame == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
        var eye = event.getCamera().getPosition();
        var camera = new Vector3d(eye.x, eye.y, eye.z);
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var buffer = buffers.getBuffer(RenderType.lines());
        var pose = event.getPoseStack().last();
        if (mode == Mode.LIGHTS) {
            for (var ray : frame.receivedLights) {
                line(buffer, pose, new Vector3d(ray.source()).sub(camera), new Vector3d(ray.surface()).sub(camera), ray.rgb() | 0xff000000);
            }
        } else for (var instance : frame.instances()) {
            var relative = new Matrix4d().translation(-eye.x,-eye.y,-eye.z).mul(instance.modelToWorld());
            if (relative.getTranslation(new Vector3d()).lengthSquared() > 64*64) continue;
            for (var node : instance.nodes()) {
                var matrix = new Matrix4d(relative).mul(new Matrix4d(node.nodeToModel()));
                var normals = matrix.normal(new Matrix3d());
                for (var t : node.mesh().triangles()) {
                    var a = point(matrix,t.a()); var b = point(matrix,t.b()); var c = point(matrix,t.c());
                    if (mode == Mode.NORMALS) {
                        var center = a.add(b).add(c).div(3);
                        var end = normals.transform(new Vector3d(t.nx(), t.ny(), t.nz())).normalize(.12).add(center);
                        line(buffer,pose,center,end,0xff54eeb2);
                    } else {
                        line(buffer,pose,a,b,0xffffb654);
                        line(buffer,pose,b,c,0xffffb654);
                        line(buffer,pose,c,a,0xffffb654);
                    }
                }
            }
        }
        buffers.endBatch(RenderType.lines());
    }

    private static Vector3d point(Matrix4d m, TrainModelFrame.Vertex v) {
        return m.transformPosition(new Vector3d(v.x(),v.y(),v.z()));
    }
    private static void line(VertexConsumer buffer, PoseStack.Pose pose, Vector3d a, Vector3d b, int color) {
        var d = b.sub(a,new Vector3d());
        if (!d.isFinite() || d.lengthSquared() < 1e-12) return;
        d.normalize();
        buffer.addVertex(pose,(float)a.x,(float)a.y,(float)a.z).setColor(color).setNormal(pose,(float)d.x,(float)d.y,(float)d.z);
        buffer.addVertex(pose,(float)b.x,(float)b.y,(float)b.z).setColor(color).setNormal(pose,(float)d.x,(float)d.y,(float)d.z);
    }
}

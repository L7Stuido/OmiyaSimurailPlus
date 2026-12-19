package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.CustomGangwayBlockEntity;
import com.crystaelix.simurail.addon.GangwaySpan;
import com.crystaelix.simurail.addon.GangwaySettings;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.addon.client.bbmodel.BbModelClientSync;
import com.crystaelix.simurail.addon.client.bbmodel.BbModelLibrary;
import com.crystaelix.simurail.api.math.SimurailMath;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.phys.Vec3;

public final class CustomGangwayRenderer implements BlockEntityRenderer<CustomGangwayBlockEntity> {
    private static final RenderType FLOOR = RenderType.entitySolid(
            SimurailBrakeWeakener.id("textures/block/custom_gangway.png"));
    private static final int[][] FACES = {{0,3,2,1},{4,5,6,7},{0,1,5,4},{1,2,6,5},{2,3,7,6},{3,0,4,7}};

    private static Pose3dc pose(CustomGangwayBlockEntity be, float tick) {
        return Sable.HELPER.getContainingClient(be) instanceof ClientSubLevel body
                ? body.renderPose(tick) : SimurailMath.POSE_I;
    }

    private static GangwaySettings settings(CustomGangwayBlockEntity be) {
        return Minecraft.getInstance().screen instanceof CustomGangwayScreen editor && editor.target == be
                ? editor.draft() : be.settings();
    }

    @Override public void render(CustomGangwayBlockEntity be, float tick, PoseStack stack, MultiBufferSource buffers,
            int light, int overlay) {
        var settings = settings(be);
        var span = GangwaySpan.rest(be.getFacing(), settings.offset());
        var other = be.getGangwayPartner();
        if (other != null) {
            var opposite = GangwaySpan.rest(other.getFacing(), settings(other).offset());
            span = span.join(be.getBlockPos(), pose(be, tick), opposite, other.getBlockPos(), pose(other, tick));
        }
        drawFloor(span, stack.last(), buffers, light, overlay);
        if (!settings.model().isEmpty()) {
            BbModelLibrary.loadRequested(settings.model());
            if (!BbModelLibrary.renderGangway(settings.model(), span, stack, buffers, light, overlay))
                BbModelClientSync.request(settings.model());
        }
    }

    private static void drawFloor(GangwaySpan span, PoseStack.Pose pose, MultiBufferSource buffers, int light, int overlay) {
        var buffer = buffers.getBuffer(FLOOR);
        Vec3[] corners = new Vec3[8];
        for (int i = 0; i < 8; i++) {
            boolean right = i % 4 == 1 || i % 4 == 2;
            corners[i] = span.point(right ? .5 : -.5, i < 4 ? 0 : -GangwaySpan.HEIGHT, (i % 4) / 2);
        }
        for (int[] face : FACES) {
            Vec3 a = corners[face[0]];
            Vec3 normal = corners[face[1]].subtract(a).cross(corners[face[2]].subtract(a)).normalize();
            for (int i = 0; i < 4; i++) {
                Vec3 p = corners[face[i]];
                buffer.addVertex(pose, (float)p.x, (float)p.y, (float)p.z).setColor(0xffffffff)
                        .setUv(i >= 2 ? 1 : 0, i == 1 || i == 2 ? 1 : 0).setOverlay(overlay).setLight(light)
                        .setNormal(pose, (float)normal.x, (float)normal.y, (float)normal.z);
            }
        }
    }

    @Override public int getViewDistance() { return 128; }
}

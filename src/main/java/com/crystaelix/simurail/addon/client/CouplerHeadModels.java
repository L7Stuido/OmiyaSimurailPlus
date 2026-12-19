package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.*;
import com.crystaelix.simurail.addon.client.bbmodel.*;
import com.crystaelix.simurail.content.SimurailCouplers;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;
import com.crystaelix.simurail.content.automatic_coupler.copycat.CopycatAutomaticCouplerBlockEntity;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.block.Blocks;

public final class CouplerHeadModels {
    public static final com.crystaelix.simurail.api.coupler.CouplerType COPYCAT_OPEN = new com.crystaelix.simurail.api.coupler.CouplerType(
            SimurailBrakeWeakener.id("open_knuckle"), SimurailBrakeWeakener.id("block/coupler/knuckle_open"));
    private static PartialModel body, shank, tongue, contacts;
    private CouplerHeadModels() {}
    public static void register() {
        PartialModel.of(COPYCAT_OPEN.modelId());
        body = part("knuckle_body");
        shank = part("knuckle_shank");
        tongue = part("knuckle_tongue");
        contacts = part("electric_contacts");
    }
    public static com.crystaelix.simurail.api.coupler.CouplerType copycatType(CopycatAutomaticCouplerBlockEntity be) {
        return be.getCouplerType() == SimurailCouplers.KNUCKLE && ((KnuckleLatch)be).simurail$tongueOpen()
                ? COPYCAT_OPEN : be.getCouplerType();
    }
    private static PartialModel part(String name) {
        return PartialModel.of(SimurailBrakeWeakener.id("block/coupler/"+name));
    }
    private static void draw(PartialModel part, PoseStack pose, VertexConsumer vertices, int color, int light, int overlay) {
        if (part == null || part.get() == null) return;
        CachedBuffers.partial(part, Blocks.AIR.defaultBlockState()).color(color).light(light).overlay(overlay).renderInto(pose,vertices);
    }
    /** Pose origin is the active mating plane. +X points away from the vehicle. */
    public static void render(AutomaticCouplerBlockEntity be, float tick, PoseStack pose, MultiBufferSource buffers,
            VertexConsumer vertices, int light, int overlay) {
        var settings = (AutomaticCouplerOffset)be;
        var skin = settings.simurail$equipment();
        int color = settings.simurail$color();
        if (!skin.model().isEmpty()) {
            BbModelLibrary.loadRequested(skin.model());
            if (!BbModelLibrary.isRenderable(skin.model())) {
                BbModelClientSync.request(skin.model());
                return;
            }
            double length = BbModelLibrary.animationLength(skin.model(),skin.animation());
            double t = be.getCouplerType()==SimurailCouplers.KNUCKLE ? settings.simurail$tonguePose(tick)
                    : settings.simurail$contactPose(tick);
            if (net.minecraft.client.Minecraft.getInstance().screen instanceof AutomaticCouplerOffsetScreen editor)
                t = editor.previewPose(be,length,t,tick);
            pose.mulPose(Axis.YP.rotationDegrees(settings.simurail$dual()?settings.simurail$headAngle(tick):0));
            BbModelLibrary.render(skin.model(),pose,buffers,light,overlay,skin.animation(), Math.max(0,Math.nextDown(length))*t);
            return;
        }
        // An imported skin represents the physical appearance. The electric
        // flag remains connection metadata and does not add a second contact mesh.
        if (skin.electric()) draw(contacts,pose,vertices,0xffffff,light,overlay);
        if (settings.simurail$dual()) {
            pose.translate(-4/16.,0,2/16.);
            pose.mulPose(Axis.YP.rotationDegrees(90 + settings.simurail$headAngle(tick)));
            pose.translate(4/16.,0,-2/16.);
            draw(PartialModel.of(SimurailCouplers.SHIBATA.modelId()),pose,vertices,color,light,overlay);
            // Shortened rear meets the side wall at Z=3px. Both mating planes rotate onto the bar axis.
            pose.translate(-2/16.,0,6/16.);
            pose.mulPose(Axis.YP.rotationDegrees(-90));
        } else if (be.getCouplerType()!=SimurailCouplers.KNUCKLE) {
            draw(PartialModel.of(be.getCouplerType().modelId()),pose,vertices,color,light,overlay);
            return;
        }
        if (!settings.simurail$dual()) draw(shank,pose,vertices,color,light,overlay);
        draw(body,pose,vertices,color,light,overlay);
        pose.translate(.5/16.,0,1.85/16.);
        pose.mulPose(Axis.YP.rotationDegrees(-58*settings.simurail$tonguePose(tick)));
        pose.translate(-.5/16.,0,-1.85/16.);
        draw(tongue,pose,vertices,color,light,overlay);
    }
}

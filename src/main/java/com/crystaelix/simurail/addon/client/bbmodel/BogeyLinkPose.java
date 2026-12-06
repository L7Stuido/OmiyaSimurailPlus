package com.crystaelix.simurail.addon.client.bbmodel;

import com.crystaelix.simurail.addon.FreeBogeyRenderer;
import com.crystaelix.simurail.api.math.SimurailMathf;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Operates in model pixels, before the shared car body / sublevel / camera transform. */
public final class BogeyLinkPose {
    private BogeyLinkPose() {}

    public static Matrix4f bodyInBogey(PhysicsBogeyBlockEntity be, float partialTick) {
        PoseStack mount = new PoseStack();
        mount.translate(0, (be.isInverted() ? 1 : -1) * be.getOptions().getAxleOffset(), 0);
        mount.mulPose(new Quaternionf(SimurailMathf.ROT_ZNYPXP));
        FreeBogeyRenderer.applyModelTransform(be.getBogeyData(), mount);
        mount.scale(1f / 16, 1f / 16, 1f / 16);
        return bodyInBogey(mount.last().pose(), new Quaternionf(be.getJointOrientation()),
                be.getRenderPivotOffset(partialTick, new Vector3f()),
                be.getRenderPivotRot(partialTick, new Quaternionf()));
    }

    static Matrix4f bodyInBogey(Matrix4f mount, Quaternionf restRotation, Vector3f offset, Quaternionf rotation) {
        Matrix4f live = new Matrix4f().translation(offset).rotate(rotation).mul(mount);
        return live.invertAffine().rotate(restRotation).mul(mount);
    }

    /** Align the authored rod with both live pins, stretching only its longitudinal axis. */
    static Matrix4f rod(Vector3f lower, Vector3f upper, Vector3f liveLower, Vector3f liveUpper) {
        Vector3f rest = new Vector3f(upper).sub(lower);
        Vector3f live = new Vector3f(liveUpper).sub(liveLower);
        float restLength = rest.length();
        float liveLength = live.length();
        if (restLength < 1e-4f || liveLength < 1e-4f) return null;
        rest.div(restLength);
        live.div(liveLength);
        Quaternionf fromY = new Quaternionf().rotationTo(0, 1, 0, rest.x, rest.y, rest.z);
        return new Matrix4f().translation(liveLower).rotate(new Quaternionf().rotationTo(rest, live))
                .rotate(fromY).scale(1, liveLength / restLength, 1).rotate(fromY.conjugate())
                .translate(-lower.x, -lower.y, -lower.z);
    }
}

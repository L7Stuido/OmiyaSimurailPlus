package com.crystaelix.simurail.addon.client.bbmodel;

import org.joml.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BogeyLinkPoseTest {
    @Test void bothPinsStayAttachedForAllFacingsAndCompoundMotion() {
        Vector3f lower = new Vector3f(13, -3, 4);
        Vector3f upper = new Vector3f(11, 9, 6);
        Matrix4f mount = new Matrix4f().translation(0, .25f, 0).rotateY(1.57f)
                .translate(.25f, -.125f, 1).rotateXYZ(.1f, .3f, -.4f).scale(1f / 16);
        for (int facing = 0; facing < 4; facing++) {
            Quaternionf rest = new Quaternionf().rotateY((float)(facing * java.lang.Math.PI / 2));
            Quaternionf rotation = new Quaternionf(rest).rotateXYZ(.4f, -.5f, .2f);
            Vector3f offset = new Vector3f(.4f, -.2f, .1f);
            Matrix4f relative = BogeyLinkPose.bodyInBogey(mount, rest, offset, rotation);
            Matrix4f live = new Matrix4f().translation(offset).rotate(rotation).mul(mount);
            Matrix4f neutral = new Matrix4f().rotation(rest).mul(mount);
            Matrix4f rod = BogeyLinkPose.rod(lower, upper, lower, relative.transformPosition(new Vector3f(upper)));
            Matrix4f drawn = new Matrix4f(live).mul(rod);
            assertTrue(drawn.transformPosition(new Vector3f(upper)).equals(neutral.transformPosition(new Vector3f(upper)), 1e-5f));
            assertTrue(drawn.transformPosition(new Vector3f(lower)).equals(live.transformPosition(new Vector3f(lower)), 1e-5f));
        }
    }

    @Test void rodKeepsWidthWhenExtendedAndSkipsCollapsedLinks() {
        Vector3f a = new Vector3f(), b = new Vector3f(0, 4, 0), c = new Vector3f(-8, 0, 0);
        Matrix4f aligned = BogeyLinkPose.rod(a, b, a, c);
        assertEquals(1f, aligned.transformDirection(new Vector3f(1, 0, 0)).length(), 1e-5f);
        assertTrue(aligned.transformPosition(new Vector3f(b)).equals(c, 1e-5f));
        assertNull(BogeyLinkPose.rod(a, b, a, a));
        assertNull(BogeyLinkPose.rod(a, a, a, c));
    }
}

package com.crystaelix.simurail.addon;

import dev.ryanhcode.sable.companion.math.Pose3d;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CustomGangwayTest {
    @Test void writesRelativeBindingAndManualMode() {
        var settings = new GangwaySettings("ring-0123456789abcdef", new Vec3(1, -.5, .25),
                new BlockPos(-1, -2, 3), false);
        var tag = new CompoundTag();
        assertEquals(GangwaySettings.DEFAULT, GangwaySettings.read(tag));
        settings.write(tag);
        assertEquals(settings, GangwaySettings.read(tag));
        assertFalse(tag.contains("OmiyaGangwayPeer"));
    }

    @Test void rejectsInvalidOffsetsAndBindings() {
        var settings = new GangwaySettings("invalid", new Vec3(42, -5, Double.NaN),
                new BlockPos(8, 1, 0), true);
        assertEquals(BlockPos.ZERO, settings.hook());
        assertEquals("", settings.model());
        assertEquals(new Vec3(4, -4, 0), settings.offset());
        assertTrue(GangwaySettings.inRange(new BlockPos(0, 8, 0)));
    }

    @Test void projectingBp101TreadDoesNotShortenCurtains() {
        float floor = 5.751429f / 16;
        float curtain = 5.694857f / 16;
        assertEquals(curtain, GangwaySpan.contactDepth(0, floor, curtain));
        assertEquals(floor, GangwaySpan.contactDepth(0, floor, Float.NEGATIVE_INFINITY));
        assertEquals(floor, GangwaySpan.contactDepth(0, floor, .10f));
        assertEquals(floor, GangwaySpan.contactDepth(0, floor, floor));
    }

    @Test void restFloorFollowsOffsetInEveryDirection() {
        var offset = new Vec3(-1.25, .75, 2);
        for (var direction : Direction.Plane.HORIZONTAL) {
            var span = GangwaySpan.rest(direction, offset);
            var anchor = offset.add(.5, .125, .5).relative(direction, -.5);
            assertEquals(anchor, span.root());
            assertEquals(.625, span.root().distanceTo(span.seam()), 1e-8);
            assertEquals(.75, span.bounds().minY);
            assertEquals(.875, span.bounds().maxY);
            assertFloor(span);
        }
    }

    @Test void rotatedPlotsMeetAlongTheWholeSeam() {
        var left = new Pose3d();
        var right = new Pose3d();
        var a = new BlockPos(20481032, 129, 20481033);
        var b = new BlockPos(20481032, 129, 20483079);
        left.rotationPoint().set(a.getX(), a.getY(), a.getZ());
        right.rotationPoint().set(b.getX(), b.getY(), b.getZ());
        left.position().set(10, 82, 15);
        right.position().set(10.3, 82.1, 18);
        left.orientation().rotateXYZ(.06, .15, -.05);
        right.orientation().rotateXYZ(-.02, -.2, .04);
        var first = GangwaySpan.rest(Direction.SOUTH, new Vec3(.1, 0, .5));
        var second = GangwaySpan.rest(Direction.NORTH, new Vec3(-.15, .1, 0));
        var one = first.join(a, left, second, b, right);
        var two = second.join(b, right, first, a, left);
        assertEquals(first.root(), one.root());
        for (double x : new double[]{-.65, 0, .65}) {
            for (double y : new double[]{0, 1.2, 2.3}) {
                var p = left.transformPosition(one.point(x, y, 1).add(Vec3.atLowerCornerOf(a)));
                var q = right.transformPosition(two.point(-x, y, 1).add(Vec3.atLowerCornerOf(b)));
                assertEquals(0, p.distanceTo(q), 1e-6);
            }
        }
        assertFloor(one);
        assertFloor(two);
    }

    private static void assertFloor(GangwaySpan span) {
        var boxes = span.floor();
        for (int i = 0; i <= 30; i++) {
            var point = span.point(.12, 0, i / 30.);
            assertTrue(boxes.stream().anyMatch(box -> box.intersects(point.x - .001, point.y - .001, point.z - .001,
                    point.x + .001, point.y + .001, point.z + .001)));
        }
    }

    @org.junit.jupiter.api.Test
    void renderCornersMatchJoinedAndTwistedSpan() {
        var random = new java.util.Random(101);
        var corner = new org.joml.Vector3f();
        for (int i = 0; i < 2048; i++) {
            var span = new GangwaySpan(
                new net.minecraft.world.phys.Vec3(.01, .2, -.1),
                new net.minecraft.world.phys.Vec3(.9, 0, .15),
                new net.minecraft.world.phys.Vec3(0, 1, 0),
                new net.minecraft.world.phys.Vec3(.4, -.4, .85),
                new net.minecraft.world.phys.Vec3(.71, .11, .63),
                new net.minecraft.world.phys.Vec3(.04, .91, .07));
            double x = random.nextDouble() * 2 - 1;
            double y = random.nextDouble() * 4 - .125;
            double t = i < 2 ? i : random.nextDouble();
            var point = span.point(x, y, t);
            span.pointInto(x, y, t, corner);
            org.junit.jupiter.api.Assertions.assertEquals((float) point.x, corner.x);
            org.junit.jupiter.api.Assertions.assertEquals((float) point.y, corner.y);
            org.junit.jupiter.api.Assertions.assertEquals((float) point.z, corner.z);
        }
    }
}

package com.crystaelix.simurail.addon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SmokeEmitterTransformTest {
    @Test
    void oldEmittersKeepTheirFaceAndOrigin() {
        var mount = SmokeEmitterTransform.read(new CompoundTag());
        var pos = new BlockPos(10, 17, -3);
        for (Direction face : Direction.values()) {
            var axis = new Vector3d(face.getStepX(), face.getStepY(), face.getStepZ());
            assertTrue(axis.equals(mount.direction(face), 1e-8));
            assertTrue(new Vector3d(10.5, 17.5, -2.5).fma(.55, axis).equals(mount.nozzle(pos, axis), 1e-8));
        }
    }

    @Test
    void nozzleTurnsWithTheCasingAroundItsTranslatedCenter() {
        var mount = new SmokeEmitterTransform(64, 32, -16, 900, 0, 900);
        var axis = mount.direction(Direction.EAST);
        assertTrue(axis.equals(new Vector3d(0, 0, 1), 1e-8));
        assertTrue(mount.nozzle(BlockPos.ZERO, axis).equals(new Vector3d(1.5, 1, .8), 1e-8));
        var south = mount.with(3, 0).with(4, 900).with(5, 0);
        assertTrue(south.direction(Direction.SOUTH).equals(new Vector3d(1, 0, 0), 1e-8));
    }

    @Test
    void cableHitMapsRotatedNozzleToOriginalMountFace() {
        var pos = new BlockPos(12, 4, -3);
        var mount = new SmokeEmitterTransform(128, 0, 0, 0, 0, 900);
        var center = pos.getCenter().add(mount.offset());
        Vec3 start = center.add(-2, 0, 0);
        var hit = mount.clip(pos, start, center);
        assertNotNull(hit);
        assertEquals(pos, hit.getBlockPos());
        assertEquals(Direction.UP, hit.getDirection());
        assertEquals(1.5, hit.getLocation().distanceTo(start), 1e-8);
        assertNull(mount.clip(pos, start, center.add(-1, 0, 0)));
        assertNull(mount.clip(pos, start.add(0, 1, 0), center.add(0, 1, 0)));
    }

    @Test
    void preservesFineAdjustmentsAndResetsOnlyTheRequestedAxis() {
        var mount = new SmokeEmitterTransform(1, 999, -999, -1, 3605, -3610);
        assertEquals(new SmokeEmitterTransform(1, 192, -192, -1, 5, -10), mount);
        var tag = new CompoundTag();
        mount.write(tag);
        assertEquals(mount, SmokeEmitterTransform.read(tag));
        assertEquals(new SmokeEmitterTransform(1, 192, -192, -1, 0, -10), mount.with(4, 0));
        SmokeEmitterTransform.ZERO.write(tag);
        assertTrue(tag.isEmpty());
        tag.putIntArray("OmiyaSmokeTransform", new int[]{1, 2});
        assertEquals(SmokeEmitterTransform.ZERO, SmokeEmitterTransform.read(tag));
    }
}

package com.crystaelix.simurail.addon.compat;

import static org.junit.jupiter.api.Assertions.*;
import com.crystaelix.simurail.addon.BogeyBlueprintNbt;
import com.crystaelix.simurail.addon.compat.BlueprintLinkNbt.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import org.junit.jupiter.api.Test;

final class BlueprintLinkNbtTest {
    private static final BlockPos SOURCE_A = new BlockPos(20000000, 80, 20000000);
    private static final BlockPos SOURCE_B = new BlockPos(20001000, 80, 20001000);
    private static final UUID SOURCE_ID = new UUID(11, 12);
    private static final UUID COPY_A = new UUID(31, 32);
    private static final UUID COPY_B = new UUID(41, 42);
    private static void pos(CompoundTag tag, String key, BlockPos pos) { tag.put(key, NbtUtils.writeBlockPos(pos)); }
    private static CompoundTag source(String position, String id, BlockPos target) {
        CompoundTag tag = new CompoundTag(); pos(tag, position, target); tag.putUUID(id, SOURCE_ID); return tag;
    }
    private static CompoundTag paste(Kind kind, CompoundTag blueprint, int ownerBody, BlockPos origin, Resolver resolver) {
        CompoundTag copy = blueprint.copy();
        BlueprintLinkNbt.load(kind, copy, ownerBody, BlockPos.ZERO, origin, resolver);
        return copy;
    }

    @Test void twoCarConnectorRoundTripAndRepeatedPastesNeverPointAtSourceOrEachOther() {
        CompoundTag a = source("connection_front", "connection_front_id", SOURCE_B);
        a.putBoolean("connection_front_front", false);
        CompoundTag b = source("connection_back", "connection_back_id", SOURCE_A);
        b.putBoolean("connection_back_front", true);
        CompoundTag aOriginal = a.copy(), bOriginal = b.copy();
        var blueprintA = BlueprintLinkNbt.save(Kind.BOGEY, a, SOURCE_A, p -> p.equals(SOURCE_B) ? new Ref(1, BlockPos.ZERO) : null);
        var blueprintB = BlueprintLinkNbt.save(Kind.BOGEY, b, SOURCE_B, p -> p.equals(SOURCE_A) ? new Ref(0, BlockPos.ZERO) : null);
        assertEquals(aOriginal, a); assertEquals(bOriginal, b);
        for (int copy = 0; copy < 2; copy++) {
            BlockPos origin = new BlockPos(-3000 + copy * 500, 40, 9000);
            Resolver resolver = (ref, link) -> new Destination(origin.offset(ref.body() * 100, 0, 0).offset(ref.local()), ref.body() == 0 ? COPY_A : COPY_B);
            var placedA = paste(Kind.BOGEY, blueprintA, 0, origin, resolver);
            var placedB = paste(Kind.BOGEY, blueprintB, 1, origin.offset(100, 0, 0), resolver);
            assertEquals(origin.offset(100, 0, 0), BlueprintLinkNbt.pos(placedA, "connection_front"));
            assertEquals(origin, BlueprintLinkNbt.pos(placedB, "connection_back"));
            assertEquals(COPY_B, placedA.getUUID("connection_front_id"));
            assertEquals(COPY_A, placedB.getUUID("connection_back_id"));
            assertFalse(placedA.getBoolean("connection_front_front"));
            assertTrue(placedB.getBoolean("connection_back_front"));
        }
        assertFalse(blueprintA.contains("connection_front"));
    }
    @Test void unselectedEndAndFailedPlacementAreDisconnected() {
        CompoundTag original = source("connection_front", "connection_front_id", SOURCE_B);
        var excluded = BlueprintLinkNbt.save(Kind.BOGEY, original, SOURCE_A, p -> null);
        var included = BlueprintLinkNbt.save(Kind.BOGEY, original, SOURCE_A, p -> new Ref(1, BlockPos.ZERO));
        for (CompoundTag tag : List.of(excluded, included)) {
            var result = paste(Kind.BOGEY, tag, 0, BlockPos.ZERO, (ref, link) -> null);
            assertFalse(result.contains("connection_front")); assertFalse(result.hasUUID("connection_front_id"));
        }
    }
    @Test void couplerKeepsAllThreeIndependentLinksAndAppearance() {
        CompoundTag original = source("partner", "partner_id", SOURCE_B);
        pos(original, "gangway_partner", SOURCE_B.above()); original.putUUID("gangway_partner_id", SOURCE_ID);
        pos(original, "connected_offset", new BlockPos(3, 0, 0)); original.putBoolean("connected_front", true);
        original.putInt("color", 123); original.putDouble("simurail_brake_weakener_coupler_offset_x", 2.5);
        var encoded = BlueprintLinkNbt.save(Kind.COUPLER, original, SOURCE_A,
                p -> p.equals(SOURCE_A.offset(3, 0, 0)) ? new Ref(0, new BlockPos(3, 0, 0)) : new Ref(1, p.subtract(SOURCE_B)));
        var result = paste(Kind.COUPLER, encoded, 0, BlockPos.ZERO,
                (ref, link) -> new Destination(new BlockPos(ref.body() * 100, 0, 0).offset(ref.local()), COPY_B));
        assertEquals(new BlockPos(100, 0, 0), BlueprintLinkNbt.pos(result, "partner"));
        assertEquals(new BlockPos(100, 1, 0), BlueprintLinkNbt.pos(result, "gangway_partner"));
        assertEquals(new BlockPos(3, 0, 0), BlueprintLinkNbt.pos(result, "connected_offset"));
        assertEquals(123, result.getInt("color"));
        assertEquals(2.5, result.getDouble("simurail_brake_weakener_coupler_offset_x"));
        assertTrue(result.getBoolean("connected_front"));
    }
    @Test void controllerAndProbeTargetsRemapWithoutChangingSettings() {
        for (Kind kind : List.of(Kind.REMOTE, Kind.PROBE)) {
            var original = source("target_pos", "target_id", SOURCE_B);
            original.putByte("mode", (byte)3); original.putInt("power", 12); original.putBoolean("target_front", true);
            CompoundTag settings = new CompoundTag(); settings.putString("station_filter", "North*"); original.put("options", settings);
            var encoded = BlueprintLinkNbt.save(kind, original, SOURCE_A, p -> new Ref(4, new BlockPos(2, 3, 4)));
            var result = paste(kind, encoded, 0, BlockPos.ZERO, (ref, link) -> new Destination(new BlockPos(92, 93, 94), COPY_B));
            assertEquals(new BlockPos(92, 93, 94), BlueprintLinkNbt.pos(result, "target_pos"));
            assertEquals(COPY_B, result.getUUID("target_id"));
            assertEquals(12, result.getInt("power")); assertEquals(settings, result.getCompound("options"));
            assertTrue(result.getBoolean("target_front"));
        }
    }
    @Test void gangwayAndSeatOwnersBecomeNewReferences() {
        for (Kind kind : List.of(Kind.GANGWAY, Kind.SEAT)) {
            String position = kind == Kind.GANGWAY ? "gangway_partner" : "simurail_seat_pos";
            CompoundTag source = source(position, "gangway_partner_id", SOURCE_B);
            var encoded = BlueprintLinkNbt.save(kind, source, SOURCE_A, p -> new Ref(1, BlockPos.ZERO));
            var result = paste(kind, encoded, 0, BlockPos.ZERO, (ref, link) -> new Destination(new BlockPos(7, 8, 9), COPY_B));
            assertEquals(new BlockPos(7, 8, 9), BlueprintLinkNbt.pos(result, position));
        }
    }
    @Test void auxiliaryPivotAndParentBothRemapWhileSourceContactsAreDiscarded() {
        CompoundTag bogey = new CompoundTag();
        bogey.put("pivot", source("anchor_pos", "sublevel_id", SOURCE_B));
        bogey.put("axle_front", source("old_track", "old_body", SOURCE_A));
        var encoded = BlueprintLinkNbt.save(Kind.BOGEY, bogey, SOURCE_A, p -> new Ref(1, BlockPos.ZERO));
        var result = paste(Kind.BOGEY, encoded, 0, BlockPos.ZERO, (ref, link) -> new Destination(new BlockPos(20, 0, 0), COPY_B));
        assertEquals(new BlockPos(20, 0, 0), BlueprintLinkNbt.pos(result.getCompound("pivot"), "anchor_pos"));
        assertEquals(result.getCompound("pivot"), result.getCompound(BogeyBlueprintNbt.MAPPED_PIVOT));
        assertFalse(result.contains("axle_front")); assertTrue(result.getBoolean(BogeyBlueprintNbt.PASTED));
        var pivot = BlueprintLinkNbt.save(Kind.PIVOT, source("parent", "parent_id", SOURCE_A), SOURCE_B, p -> new Ref(0, BlockPos.ZERO));
        var mappedPivot = paste(Kind.PIVOT, pivot, 1, new BlockPos(20, 0, 0), (ref, link) -> new Destination(BlockPos.ZERO, COPY_A));
        assertEquals(BlockPos.ZERO, BlueprintLinkNbt.pos(mappedPivot, "parent")); assertEquals(COPY_A, mappedPivot.getUUID("parent_id"));
    }
    @Test void oldBlueprintCannotReachOriginalCarButRelativeLocalBindingSurvives() {
        var original = source("partner", "partner_id", SOURCE_B);
        pos(original, "connected_offset", new BlockPos(4, 0, 0));
        var result = paste(Kind.COUPLER, original, 2, new BlockPos(30, 0, 0),
                (ref, link) -> new Destination(new BlockPos(30, 0, 0).offset(ref.local()), COPY_A));
        assertFalse(result.contains("partner")); assertFalse(result.contains("partner_id"));
        assertEquals(new BlockPos(4, 0, 0), BlueprintLinkNbt.pos(result, "connected_offset"));
    }
    @Test void pivotMissingDuringInitialLoadCanResolveAfterAllBlocksExist() {
        CompoundTag bogey = new CompoundTag();
        bogey.put("pivot", source("anchor_pos", "sublevel_id", SOURCE_B));
        var blueprint = BlueprintLinkNbt.save(Kind.BOGEY, bogey, SOURCE_A, p -> new Ref(1, BlockPos.ZERO));
        var initial = paste(Kind.BOGEY, blueprint, 0, BlockPos.ZERO, (ref, link) -> null);
        assertFalse(initial.contains(BogeyBlueprintNbt.MAPPED_PIVOT));
        var deferred = paste(Kind.BOGEY, initial, 0, BlockPos.ZERO,
                (ref, link) -> new Destination(new BlockPos(20, 0, 0), COPY_B));
        assertEquals(COPY_B, deferred.getCompound(BogeyBlueprintNbt.MAPPED_PIVOT).getUUID("sublevel_id"));
        assertEquals(new BlockPos(20, 0, 0), BlueprintLinkNbt.pos(deferred.getCompound("pivot"), "anchor_pos"));
    }
    @Test void oldRelativeBindingSurvivesTargetLoadingAfterOwner() {
        var original = source("partner", "partner_id", SOURCE_B);
        pos(original, "connected_offset", new BlockPos(4, 0, 0));
        var initial = paste(Kind.COUPLER, original, 0, BlockPos.ZERO, (ref, link) -> null);
        assertFalse(initial.contains("connected_offset"));
        var deferred = paste(Kind.COUPLER, initial, 0, BlockPos.ZERO,
                (ref, link) -> new Destination(ref.local(), COPY_A));
        assertEquals(new BlockPos(4, 0, 0), BlueprintLinkNbt.pos(deferred, "connected_offset"));
        assertFalse(deferred.contains("partner"));
    }
    @Test void exportingImmediatelyAfterPasteKeepsPendingPivotAcrossAnotherCopy() {
        CompoundTag pending = new CompoundTag();
        pending.put(BogeyBlueprintNbt.MAPPED_PIVOT, source("anchor_pos", "sublevel_id", SOURCE_B));
        pending.putBoolean(BogeyBlueprintNbt.PASTED, true);
        CompoundTag original = pending.copy();
        var blueprint = BlueprintLinkNbt.save(Kind.BOGEY, pending, SOURCE_A, p -> new Ref(1, BlockPos.ZERO));
        assertEquals(original, pending);
        assertFalse(blueprint.contains(BogeyBlueprintNbt.MAPPED_PIVOT));
        var result = paste(Kind.BOGEY, blueprint, 0, BlockPos.ZERO,
                (ref, link) -> new Destination(new BlockPos(20, 0, 0), COPY_B));
        assertEquals(COPY_B, result.getCompound(BogeyBlueprintNbt.MAPPED_PIVOT).getUUID("sublevel_id"));
    }
    @Test void relativeConnectionsCannotJumpAcrossBodiesAndMalformedReferencesFailClosed() {
        CompoundTag original = new CompoundTag(); pos(original, "bogey_offset", new BlockPos(3, 0, 0));
        var encoded = BlueprintLinkNbt.save(Kind.ROLLER, original, SOURCE_A, p -> new Ref(9, BlockPos.ZERO));
        var result = paste(Kind.ROLLER, encoded, 0, BlockPos.ZERO, (ref, link) -> { fail("cross-body relative link must be rejected"); return null; });
        assertFalse(result.contains("bogey_offset"));
        encoded.getCompound(BlueprintLinkNbt.KEY).putInt("version", 88);
        assertFalse(paste(Kind.ROLLER, encoded, 0, BlockPos.ZERO, (ref, link) -> null).contains("bogey_offset"));
        assertNull(BlueprintLinkNbt.decode(new CompoundTag()));
    }
    @Test void switchGetsFreshGraphIdentityAndKeepsCurveBindingAndDesiredState() {
        CompoundTag original = new CompoundTag(); original.putUUID("Id", SOURCE_ID);
        pos(original, "TargetTrack", new BlockPos(0, -1, 0));
        CompoundTag curve = new CompoundTag(); pos(curve, "Key", new BlockPos(4, -1, 0)); curve.putInt("Segment", 6); original.put("Bezier", curve);
        original.putInt(BlueprintLinkNbt.SWITCH_STATE, 2); original.put("Migrate", new CompoundTag());
        var encoded = BlueprintLinkNbt.save(Kind.SWITCH, original, SOURCE_A, p -> new Ref(0, p.subtract(SOURCE_A)));
        var first = paste(Kind.SWITCH, encoded, 0, BlockPos.ZERO, (ref, link) -> new Destination(ref.local(), COPY_A));
        var second = paste(Kind.SWITCH, encoded, 0, BlockPos.ZERO, (ref, link) -> new Destination(ref.local(), COPY_B));
        assertNotEquals(SOURCE_ID, first.getUUID("Id")); assertNotEquals(first.getUUID("Id"), second.getUUID("Id"));
        assertEquals(new BlockPos(0, -1, 0), BlueprintLinkNbt.pos(first, "TargetTrack"));
        assertEquals(6, first.getCompound("Bezier").getInt("Segment")); assertEquals(2, first.getInt(BlueprintLinkNbt.SWITCH_STATE));
        assertFalse(first.contains("Migrate"));
    }
    @Test void repeatPreparationIsStableForBindingsAndDoesNotMutateBlueprint() {
        var blueprint = BlueprintLinkNbt.save(Kind.REMOTE, source("target_pos", "target_id", SOURCE_B), SOURCE_A, p -> new Ref(1, BlockPos.ZERO));
        var before = blueprint.copy();
        Resolver resolver = (ref, link) -> new Destination(new BlockPos(10, 20, 30), COPY_B);
        var first = paste(Kind.REMOTE, blueprint, 0, BlockPos.ZERO, resolver);
        assertEquals(first, paste(Kind.REMOTE, first, 0, BlockPos.ZERO, resolver));
        assertEquals(before, blueprint);
    }
}

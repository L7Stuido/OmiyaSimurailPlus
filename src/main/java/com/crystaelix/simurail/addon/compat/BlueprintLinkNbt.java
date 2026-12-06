package com.crystaelix.simurail.addon.compat;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import com.crystaelix.simurail.addon.BogeyBlueprintNbt;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;

/** Portable references, independent of Photomancy classes and live Minecraft worlds. */
public final class BlueprintLinkNbt {
    public static final String KEY = "omiya_simurail_blueprint";
    public static final String PENDING_CONTROL = "omiya_blueprint_pending_control";
    public static final String SWITCH_STATE = "omiya_blueprint_switch_state";
    public enum Target { BOGEY, COUPLER, GANGWAY, PIVOT, TRACK, SEAT }
    public record Ref(int body, BlockPos local) {}
    public record Destination(BlockPos pos, UUID bodyId) {}
    public record Link(String key, String container, String position, String uuid,
                       String legacy, boolean relative, boolean sameBody, Target target) {
        CompoundTag data(CompoundTag tag) { return container.isEmpty() ? tag : tag.getCompound(container); }
        BlockPos read(CompoundTag tag, BlockPos owner) {
            CompoundTag data = data(tag);
            BlockPos pos = NbtUtils.readBlockPos(data, position).orElse(null);
            if (pos != null) return relative ? owner.offset(pos) : pos;
            return legacy.isEmpty() ? null : NbtUtils.readBlockPos(data, legacy).orElse(null);
        }
        void clear(CompoundTag tag) {
            CompoundTag data = data(tag);
            data.remove(position);
            if (!uuid.isEmpty()) data.remove(uuid);
            if (!legacy.isEmpty()) data.remove(legacy);
        }
        void write(CompoundTag tag, BlockPos owner, Destination destination) {
            CompoundTag data = data(tag);
            data.put(position, NbtUtils.writeBlockPos(relative ? destination.pos.subtract(owner) : destination.pos));
            if (!uuid.isEmpty()) data.putUUID(uuid, destination.bodyId);
            if (!container.isEmpty()) tag.put(container, data);
        }
    }
    private static Link absolute(String key, String pos, String uuid, Target target) {
        return new Link(key, "", pos, uuid, "", false, false, target);
    }
    private static Link relative(String key, String pos, String legacy, Target target) {
        return new Link(key, "", pos, "", legacy, true, true, target);
    }
    private static final Link FRONT = absolute("front", "connection_front", "connection_front_id", Target.BOGEY);
    private static final Link BACK = absolute("back", "connection_back", "connection_back_id", Target.BOGEY);
    private static final Link PIVOT = new Link("pivot", "pivot", "anchor_pos", "sublevel_id", "", false, false, Target.PIVOT);
    private static final Link PARTNER = absolute("partner", "partner", "partner_id", Target.COUPLER);
    private static final Link GANGWAY = absolute("gangway", "gangway_partner", "gangway_partner_id", Target.GANGWAY);
    private static final Link TARGET = absolute("target", "target_pos", "target_id", Target.BOGEY);
    public enum Kind {
        BOGEY(List.of(FRONT, BACK, BlueprintLinkNbt.PIVOT)),
        COUPLER(List.of(PARTNER, BlueprintLinkNbt.GANGWAY, relative("connected", "connected_offset", "connected", Target.BOGEY))),
        GANGWAY(List.of(BlueprintLinkNbt.GANGWAY)),
        REMOTE(List.of(TARGET)), PROBE(List.of(TARGET)),
        PIVOT(List.of(absolute("parent", "parent", "parent_id", Target.BOGEY))),
        ROLLER(List.of(relative("bogey", "bogey_offset", "bogey", Target.BOGEY))),
        SWITCH(List.of(relative("track", "TargetTrack", "", Target.TRACK),
                new Link("curve", "Bezier", "Key", "", "", true, true, Target.TRACK))),
        SEAT(List.of(absolute("seat", "simurail_seat_pos", "", Target.SEAT)));
        public final List<Link> links;
        Kind(List<Link> links) { this.links = links; }
    }
    @FunctionalInterface public interface Resolver { Destination resolve(Ref ref, Link link); }
    private BlueprintLinkNbt() {}

    public static CompoundTag save(Kind kind, CompoundTag original, BlockPos owner,
                                   Function<BlockPos, Ref> references) {
        if (original == null) return null;
        CompoundTag tag = original.copy();
        // A second export can happen before the first paste has built its physics.
        // In that interval the validated reference exists only in the pending marker.
        if (kind == Kind.BOGEY && !tag.getCompound("pivot").hasUUID("sublevel_id")
                && tag.getCompound(BogeyBlueprintNbt.MAPPED_PIVOT).hasUUID("sublevel_id"))
            tag.put("pivot", tag.getCompound(BogeyBlueprintNbt.MAPPED_PIVOT).copy());
        CompoundTag refs = new CompoundTag();
        for (Link link : kind.links) {
            BlockPos pos = link.read(tag, owner);
            Ref ref = pos == null ? null : references.apply(pos);
            if (ref != null) refs.put(link.key, encode(ref));
            link.clear(tag);
        }
        if (kind == Kind.BOGEY) BogeyBlueprintNbt.preparePaste(tag);
        CompoundTag metadata = new CompoundTag();
        metadata.putInt("version", 1);
        metadata.putString("kind", kind.name());
        metadata.put("refs", refs);
        tag.put(KEY, metadata);
        return tag;
    }

    /** Strip every source reference, even for old/malformed blueprints, before resolving new ones. */
    public static void load(Kind kind, CompoundTag tag, int ownerBody, BlockPos ownerLocal,
                            BlockPos ownerStorage, Resolver resolver) {
        CompoundTag before = tag.copy();
        CompoundTag metadata = before.getCompound(KEY);
        boolean supported = metadata.getInt("version") == 1 && metadata.getString("kind").equals(kind.name());
        boolean legacy = !before.contains(KEY);
        CompoundTag legacyRefs = new CompoundTag();
        if (kind == Kind.BOGEY) BogeyBlueprintNbt.preparePaste(tag);
        for (Link link : kind.links) {
            link.clear(tag);
            Ref ref = supported ? decode(metadata.getCompound("refs").getCompound(link.key)) : null;
            // Only relative references can be recovered without a source coordinate frame.
            if (legacy && link.relative) {
                BlockPos offset = NbtUtils.readBlockPos(link.data(before), link.position).orElse(null);
                if (offset != null) {
                    ref = new Ref(ownerBody, ownerLocal.offset(offset));
                    legacyRefs.put(link.key, encode(ref));
                }
            }
            if (ref == null || link.sameBody && ref.body != ownerBody) continue;
            Destination mapped = resolver.resolve(ref, link);
            if (mapped != null && mapped.pos != null && mapped.bodyId != null) link.write(tag, ownerStorage, mapped);
        }
        // Retain recoverable old relative links until deferred target BEs exist.
        // Old absolute coordinates are never promoted into portable references.
        if (legacy) {
            CompoundTag upgraded = new CompoundTag();
            upgraded.putInt("version", 1);
            upgraded.putString("kind", kind.name());
            upgraded.put("refs", legacyRefs);
            tag.put(KEY, upgraded);
        }
        if (kind == Kind.BOGEY) {
            if (tag.getCompound("pivot").hasUUID("sublevel_id"))
                tag.put(BogeyBlueprintNbt.MAPPED_PIVOT, tag.getCompound("pivot").copy());
            if (!tag.getCompound("computer_overrides").isEmpty()) tag.putBoolean(PENDING_CONTROL, true);
        }
        if (kind == Kind.SWITCH) {
            tag.putUUID("Id", UUID.randomUUID());
            tag.remove("Migrate");
            tag.remove("PrevAxis");
            tag.remove("RotatedAxis");
            if (!tag.contains("TargetTrack")) tag.put("TargetTrack", NbtUtils.writeBlockPos(BlockPos.ZERO));
            if (!tag.getCompound("Bezier").contains("Key")) tag.remove("Bezier");
        }
    }

    public static CompoundTag encode(Ref ref) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("body", ref.body);
        tag.put("pos", NbtUtils.writeBlockPos(ref.local));
        return tag;
    }
    public static Ref decode(CompoundTag tag) {
        if (!tag.contains("body", Tag.TAG_INT) || tag.getInt("body") < 0) return null;
        return NbtUtils.readBlockPos(tag, "pos").map(pos -> new Ref(tag.getInt("body"), pos)).orElse(null);
    }
    public static BlockPos pos(CompoundTag tag, String key) { return NbtUtils.readBlockPos(tag, key).orElse(null); }
    public static UUID id(CompoundTag tag, String key) { return tag.hasUUID(key) ? tag.getUUID(key) : null; }
}

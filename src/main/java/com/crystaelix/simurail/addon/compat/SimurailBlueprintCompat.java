package com.crystaelix.simurail.addon.compat;

import java.io.IOException;
import java.util.HashSet;
import com.crystaelix.simurail.addon.*;
import com.crystaelix.simurail.addon.bbmodel.*;
import com.crystaelix.simurail.addon.compat.BlueprintLinkNbt.*;
import com.crystaelix.simurail.addon.mixin.ServerChunkCacheInvoker;
import com.crystaelix.simurail.content.SimurailBlockEntities;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCoupler;
import com.crystaelix.simurail.content.bogey.*;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrame;
import com.simibubi.create.AllEntityTypes;
import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import dev.rew1nd.sableschematicapi.api.blueprint.*;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Compiled against the installed Photomancy 1.0.27 API. */
public final class SimurailBlueprintCompat implements SableBlueprintEvent {
    private static final Logger LOGGER = LoggerFactory.getLogger(SimurailBrakeWeakener.MOD_ID);
    private static boolean registered;
    private SimurailBlueprintCompat() {}
    public static void register() {
        if (registered) return;
        register(SimurailBlockEntities.PHYSICS_BOGEY.get(), Kind.BOGEY);
        register(SimurailBlockEntities.COUPLER.get(), Kind.COUPLER);
        register(SimurailBlockEntities.COPYCAT_COUPLER.get(), Kind.COUPLER);
        register(SimurailBlockEntities.GANGWAY_FRAME.get(), Kind.GANGWAY);
        register(SimurailBlockEntities.REMOTE_CONTROLLER.get(), Kind.REMOTE);
        register(SimurailBlockEntities.PROBE_READER.get(), Kind.PROBE);
        register(SimurailBlockEntities.PHYSICS_BOGEY_PIVOT.get(), Kind.PIVOT);
        register(SimurailBlockEntities.PHYSICS_ROLLER.get(), Kind.ROLLER);
        register(SimurailBlockEntities.TRACK_SWITCH.get(), Kind.SWITCH);
        SableBlueprintMapperRegistry.register(AllEntityTypes.SEAT.get(), new SeatMapper(
                SableBlueprintMapperRegistry.get(AllEntityTypes.SEAT.get())));
        SableBlueprintEventRegistry.register(new SimurailBlueprintCompat());
        registered = true;
        LOGGER.info("Registered Photomancy compatibility for 9 Simurail block entity types, seats and model archives");
    }
    private static void register(BlockEntityType<?> type, Kind kind) {
        SableBlueprintMapperRegistry.register(type, new BlockMapper(kind, SableBlueprintMapperRegistry.get(type)));
    }
    @Override public ResourceLocation id() { return SimurailBrakeWeakener.id("blueprint"); }
    @Override public void onSaveAfterBlocks(BlueprintSaveSession session, CompoundTag data) {
        var ids = new HashSet<String>();
        for (var block : session.savedBlocks().blockEntitiesOf(SimurailBlockEntities.PHYSICS_BOGEY.get())) {
            CompoundTag tag = block.blockEntityTag();
            if (tag != null) ids.add(tag.getCompound("options").getCompound("type").getCompound("extra").getString("bbmodel_id"));
        }
        try {
            var gangways = com.crystaelix.simurail.addon.SimurailBrakeWeakenerBlocks.CUSTOM_GANGWAY_ENTITY.get();
            for (var block : session.savedBlocks().blockEntitiesOf(gangways)) {
                var tag = block.blockEntityTag();
                if (tag != null) ids.add(tag.getString(com.crystaelix.simurail.addon.GangwaySettings.MODEL));
            }
            for (var block : session.savedBlocks().blockEntitiesOf(SimurailBlockEntities.COUPLER.get())) {
                var tag = block.blockEntityTag();
                if (tag != null) ids.add(com.crystaelix.simurail.addon.CouplerEquipment.read(tag).model());
            }
            net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE
                    .getOptional(ResourceLocation.fromNamespaceAndPath("electroenergetics", "pantograph"))
                    .ifPresent(type -> {
                        for (var block : session.savedBlocks().blockEntitiesOf(type))
                            ids.add(com.crystaelix.simurail.addon.PantographAppearance.read(block.blockEntityTag()));
                    });
            data.put("models", BlueprintModelArchive.exportModels(ids, BbModelServerStore.directory(),
                    FMLPaths.CONFIGDIR.get().resolve("omiya_simurail/models")));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot save complete Simurail blueprint model resources: " + e.getMessage(), e);
        }
    }
    @Override public void onPlaceBeforeBlocks(BlueprintPlaceSession session, CompoundTag data) {
        try {
            BlueprintModelArchive.installModels(data.getCompound("models"), BbModelServerStore.directory());
            for (String id : data.getCompound("models").getAllKeys())
                BbModelServerSync.modelAvailable(session.level().getServer(), id);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot restore Simurail blueprint model resources: " + e.getMessage(), e);
        }
    }
    private static Ref ref(BlueprintBlockRef ref) { return new Ref(ref.subLevelId(), ref.localPos()); }
    private static Destination resolve(BlueprintPlaceSession session, Ref ref, Link link) {
        BlockPos pos = session.mapPlacedBlock(new BlueprintBlockRef(ref.body(), ref.local()));
        var body = session.placedSubLevel(ref.body());
        if (pos == null || body == null || body.isRemoved() || Sable.HELPER.getContaining(session.level(), pos) != body) return null;
        var state = session.level().getBlockState(pos);
        BlockEntity be = session.level().getBlockEntity(pos);
        boolean correctType = switch (link.target()) {
            case BOGEY -> be instanceof PhysicsBogeyBlockEntity;
            case COUPLER -> be instanceof AutomaticCoupler;
            case GANGWAY -> be instanceof GangwayFrame;
            case PIVOT -> be instanceof PhysicsBogeyPivotBlockEntity;
            case TRACK -> state.getBlock() instanceof ITrackBlock;
            case SEAT -> state.getBlock() instanceof SeatBlock;
        };
        return correctType ? new Destination(pos, body.getUniqueId()) : null;
    }
    private record BlockMapper(Kind kind, SableBlueprintBlockMapper previous) implements SableBlueprintBlockMapper {
        @Override public CompoundTag save(BlueprintBlockSaveContext context, CompoundTag original) {
            if (previous != null) original = previous.save(context, original);
            CompoundTag tag = BlueprintLinkNbt.save(kind, original, context.storagePos(),
                    pos -> context.blockRef(pos).map(SimurailBlueprintCompat::ref).orElse(null));
            if (tag != null && context.blockEntity() instanceof BlueprintSwitchState sw)
                tag.putInt(BlueprintLinkNbt.SWITCH_STATE, sw.simurail$blueprintSwitchState());
            return tag;
        }
        @Override public void beforeLoadBlockEntity(BlueprintBlockPlaceContext context, CompoundTag tag) {
            // Sable's getChunkNow reads the live plot. Vanilla getChunk can still return
            // the old empty chunk until the end of the tick when a plot is recycled.
            // Resolve links against the new owner before the first physics/split pass.
            var level = context.level();
            var pos = context.storagePos();
            var source = level.getChunkSource();
            var live = source.getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (live != null && Sable.HELPER.getContaining(level, pos) == context.subLevel()
                    && level.getChunkAt(pos) != live) {
                ((ServerChunkCacheInvoker)source).simurail$clearRecentChunks();
            }
            if (previous != null) previous.beforeLoadBlockEntity(context, tag);
            BlueprintLinkNbt.load(kind, tag, context.blueprintSubLevelId(), context.localPos(), context.storagePos(),
                    (ref, link) -> resolve(context.session(), ref, link));
        }
        @Override public void afterLoadBlockEntity(BlueprintBlockPlaceContext context, BlockEntity loaded, CompoundTag tag) {
            if (previous != null) previous.afterLoadBlockEntity(context, loaded, tag);
            BlockEntity current = context.level().getBlockEntity(context.storagePos());
            if (current == null || current.isRemoved() || current.getType() != loaded.getType()) return;
            CompoundTag resolved = tag.copy();
            BlueprintLinkNbt.load(kind, resolved, context.blueprintSubLevelId(), context.localPos(), context.storagePos(),
                    (ref, link) -> resolve(context.session(), ref, link));
            if (current instanceof BlueprintLinkAccess links) {
                links.simurail$restoreBlueprintLinks(resolved);
            }
            if (current instanceof PhysicsBogeyPasteInit paste) {
                paste.simurail$restoreBlueprintPivot(resolved.contains(BogeyBlueprintNbt.MAPPED_PIVOT)
                        ? resolved.getCompound(BogeyBlueprintNbt.MAPPED_PIVOT) : null);
                paste.simurail$reinitializeFromNbt();
            }
            BogeyTickerRegistration.ensureTicker(current);
            current.setChanged();
            if (current instanceof SmartBlockEntity smart) smart.sendData();
        }
    }
    private record SeatMapper(SableBlueprintEntityMapper previous) implements SableBlueprintEntityMapper {
        @Override public CompoundTag save(BlueprintEntitySaveContext context, CompoundTag tag) {
            if (previous != null) tag = previous.save(context, tag);
            if (tag == null) return null;
            tag = tag.copy();
            BlockPos owner = context.entity() instanceof SeatOffsetAnchor anchor ? anchor.simurail$getSeatBlockPos() : null;
            if (owner == null) owner = context.entity().blockPosition();
            tag.put("simurail_seat_pos", net.minecraft.nbt.NbtUtils.writeBlockPos(owner));
            return BlueprintLinkNbt.save(Kind.SEAT, tag, owner,
                    pos -> context.blockRef(pos).map(SimurailBlueprintCompat::ref).orElse(null));
        }
        @Override public CompoundTag beforeCreateEntity(BlueprintEntityPlaceContext context, CompoundTag tag) {
            if (previous != null) tag = previous.beforeCreateEntity(context, tag);
            if (tag == null) return null;
            tag = tag.copy();
            BlueprintLinkNbt.load(Kind.SEAT, tag, context.blueprintSubLevelId(), BlockPos.ZERO, BlockPos.ZERO,
                    (ref, link) -> resolve(context.session(), ref, link));
            return tag.contains("simurail_seat_pos") ? tag : null;
        }
        @Override public void afterCreateEntity(BlueprintEntityPlaceContext context, Entity entity, CompoundTag tag) {
            if (previous != null) previous.afterCreateEntity(context, entity, tag);
            BlockPos owner = BlueprintLinkNbt.pos(tag, "simurail_seat_pos");
            if (owner != null && entity instanceof SeatOffsetAnchor anchor) {
                anchor.simurail$setSeatBlockPos(owner);
                var position = SeatOffsetUtil.sittingOrigin(context.level(), owner);
                entity.setPos(position.x, position.y, position.z);
            }
        }
    }
}

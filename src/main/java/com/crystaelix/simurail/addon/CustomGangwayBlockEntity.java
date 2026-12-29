package com.crystaelix.simurail.addon;

import com.crystaelix.simurail.api.math.SimurailMath;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCoupler;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrame;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockShape;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

public final class CustomGangwayBlockEntity extends SmartBlockEntity implements GangwayFrame {
    // Only the server thread maintains the live pairs. Never archive plot coordinates.
    private static final Set<CustomGangwayBlockEntity> LOADED = Collections.newSetFromMap(new WeakHashMap<>());
    private GangwaySettings settings = GangwaySettings.DEFAULT;
    private BlockPos partner;
    private boolean indexed;
    private long spanTick = Long.MIN_VALUE;
    private GangwaySpan cachedSpan;
    private AABB bounds;
    private List<BoundingBox3dc> floor;
    private boolean registered;
    private boolean outside;

    /** One independent mount of each layer can share the same mechanical coupler. */
    public boolean outside() { return outside; }

    public CustomGangwayBlockEntity(BlockPos pos, BlockState state) {
        super(SimurailBrakeWeakenerBlocks.CUSTOM_GANGWAY_ENTITY.get(), pos, state);
    }

    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}
    @Override public Direction getFacing() { return getBlockState().getValue(CustomGangwayBlock.FACING); }
    public GangwaySettings settings() { return settings; }

    public boolean accepts(BlockPos delta) {
        if (delta.equals(BlockPos.ZERO) || !GangwaySettings.inRange(delta)) return false;
        BlockPos pos = worldPosition.offset(delta);
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof AutomaticCoupler hook
                && hook.getFacing() == getFacing()
                && Sable.HELPER.getContaining(this) == Sable.HELPER.getContaining(level, pos);
    }

    public List<BlockPos> hooks() {
        int r = GangwaySettings.SEARCH;
        List<BlockPos> options = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(-r, -r, -r, r, r, r)) {
            if (accepts(p)) options.add(p.immutable());
        }
        options.sort(Comparator.comparingDouble(p -> p.distSqr(BlockPos.ZERO)));
        return options;
    }

    public void configure(GangwaySettings value) {
        if (settings.equals(value)) return;
        if (!value.hook().equals(settings.hook()) || settings.automatic() && !value.automatic()) removeGangwayPartner();
        spanTick = Long.MIN_VALUE;
        settings = value;
        setChanged();
        sendData();
    }

    private BlockPos hookPos() { return worldPosition.offset(settings.hook()); }

    private BlockPos coupledTo() {
        if (!accepts(settings.hook())) return null;
        var hook = (AutomaticCoupler)level.getBlockEntity(hookPos());
        BlockPos other = hook.getCouplerPartner();
        if (other == null || other.equals(hookPos()) || !level.hasChunkAt(other)
                || !(level.getBlockEntity(other) instanceof AutomaticCoupler peer)
                || !hookPos().equals(peer.getCouplerPartner())
                || !(hook.hasCouplerJoint() || peer.hasCouplerJoint())) return null;
        return other;
    }

    // A hook with conflicting mounts has no unique endpoint. Never select by iteration order.
    private CustomGangwayBlockEntity boundTo(BlockPos hook) {
        CustomGangwayBlockEntity found = null;
        for (var be : LOADED) {
            if (be.level != level || be.isRemoved() || be.outside != outside || !be.hookPos().equals(hook)
                    || !be.accepts(be.settings.hook()) || level.getBlockEntity(be.worldPosition) != be) continue;
            if (found != null) return null;
            found = be;
        }
        return found;
    }

    public boolean connect(boolean byHand) {
        if (level.isClientSide || partner != null || (!byHand && !settings.automatic())) return false;
        BlockPos otherHook = coupledTo();
        if (otherHook == null || boundTo(hookPos()) != this) return false;
        var other = boundTo(otherHook);
        if (other == null || other.partner != null || (!byHand && !other.settings.automatic())) return false;
        partner = other.worldPosition;
        other.partner = worldPosition;
        spanTick = other.spanTick = Long.MIN_VALUE;
        sendData();
        other.sendData();
        return true;
    }

    @Override public void onLoad() {
        super.onLoad();
        if (!level.isClientSide) registerMount();
    }

    // Sable can replace a BE via setBlockEntity without invoking NeoForge onLoad.
    public void registerMount() {
        if (registered || isRemoved() || level.getBlockEntity(worldPosition) != this) return;
        LOADED.add(this);
        registered = true;
    }

    @Override public void invalidate() {
        if (level != null && !level.isClientSide) {
            LOADED.remove(this);
            registered = false;
            removeGangwayPartner();
        }
        if (indexed) GangwayCollisionOwners.update(this, false);
        indexed = false;
        super.invalidate();
    }

    @Override public void tick() {
        super.tick();
        if (!indexed) {
            indexed = GangwayCollisionOwners.update(this, true);
            CouplerTargets.track(this);
        }
        if (level.isClientSide) return;
        registerMount();
        if (partner != null) {
            var other = getGangwayPartner();
            if (other == null || other.outside != outside || !worldPosition.equals(other.partner) || !other.hookPos().equals(coupledTo())
                    || !other.accepts(other.settings.hook())) removeGangwayPartner();
        } else if ((level.getGameTime() + worldPosition.asLong()) % 5 == 0) {
            connect(false);
        }
    }

    @Override public CustomGangwayBlockEntity getGangwayPartner() {
        return partner != null && level != null && level.hasChunkAt(partner)
                && level.getBlockEntity(partner) instanceof CustomGangwayBlockEntity be && !be.isRemoved() ? be : null;
    }

    @Override public void removeGangwayPartner() {
        if (partner == null || level == null || level.isClientSide) return;
        var other = getGangwayPartner();
        partner = null;
        spanTick = Long.MIN_VALUE;
        if (!isRemoved()) sendData();
        if (other != null && worldPosition.equals(other.partner)) {
            other.partner = null;
            other.spanTick = Long.MIN_VALUE;
            other.sendData();
        }
    }

    private Pose3dc pose() {
        var body = Sable.HELPER.getContaining(this);
        return body == null ? SimurailMath.POSE_I : body.logicalPose();
    }

    private GangwaySpan rest() { return GangwaySpan.rest(getFacing(), settings.offset()); }

    private void updateSpan() {
        long tick = level.getGameTime();
        if (spanTick == tick) return;
        spanTick = tick;
        var other = getGangwayPartner();
        GangwaySpan span = rest();
        if (other != null) span = span.join(worldPosition, pose(), other.rest(), other.worldPosition, other.pose());
        if (!span.equals(cachedSpan)) {
            cachedSpan = span;
            floor = null;
            bounds = span.bounds();
        }
    }

    public AABB floorBounds() {
        updateSpan();
        return bounds;
    }

    @Override public Iterable<BoundingBox3dc> getGangwayCollisions() {
        updateSpan();
        if (floor == null) floor = cachedSpan.floor();
        return floor;
    }

    // Participate in Simurail's walkable collision query, never its frame matching.
    @Override public GangwayFrameBlockShape getGangwayShape() { return GangwayFrameBlockShape.NONE; }
    @Override public boolean isPowered() { return false; }
    @Override public boolean isGangwayPowered() { return true; }
    @Override public void setGangwayPartner(BlockPos pos) {}
    @Override public void setGangwayPartnerReverse(BlockPos pos) {}
    @Override public Vector3d getGangwayAnchor(Vector3d dest) {
        Vec3 root = rest().root().add(Vec3.atLowerCornerOf(worldPosition));
        return dest.set(root.x, root.y, root.z);
    }

    @Override protected AABB createRenderBoundingBox() { return new AABB(worldPosition).inflate(10); }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        settings.write(tag);
        if (outside) tag.putBoolean("OmiyaGangwayOutside", true);
        if (clientPacket && partner != null) tag.put("OmiyaGangwayPeer", NbtUtils.writeBlockPos(partner));
    }

    @Override protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        spanTick = Long.MIN_VALUE;
        settings = GangwaySettings.read(tag);
        outside = tag.getBoolean("OmiyaGangwayOutside");
        if (clientPacket || level != null && level.isClientSide && tag.contains("OmiyaGangwayPeer")) {
            partner = NbtUtils.readBlockPos(tag, "OmiyaGangwayPeer").orElse(null);
        } else {
            CarEndRecovery.watch(this);
        }
    }
}

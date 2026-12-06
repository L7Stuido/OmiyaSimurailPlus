package com.crystaelix.simurail.addon;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 给 Create/Interiors 坐垫存偏移，并同步 SeatEntity。
 * Stores seat offset and keeps Create SeatEntity in sync.
 */
public final class SeatOffsetBlockEntity extends BlockEntity implements SeatOffset {

	private static final String OFFSET_X_KEY = "simurail_seat_offset_x";
	private static final String OFFSET_Y_KEY = "simurail_seat_offset_y";
	private static final String OFFSET_Z_KEY = "simurail_seat_offset_z";

	private double offsetX;
	private double offsetY;
	private double offsetZ;

	public SeatOffsetBlockEntity(BlockPos pos, BlockState state) {
		super(SimurailBrakeWeakenerBlocks.SEAT_OFFSET.get(), pos, state);
	}

	@Override
	public double simurail$getSeatOffsetX() {
		return offsetX;
	}

	@Override
	public double simurail$getSeatOffsetY() {
		return offsetY;
	}

	@Override
	public double simurail$getSeatOffsetZ() {
		return offsetZ;
	}

	@Override
	public void simurail$setSeatOffset(double x, double y, double z) {
		double nextX = SeatOffset.clamp(x);
		double nextY = SeatOffset.clamp(y);
		double nextZ = SeatOffset.clamp(z);
		if(nextX == offsetX && nextY == offsetY && nextZ == offsetZ) {
			return;
		}
		offsetX = nextX;
		offsetY = nextY;
		offsetZ = nextZ;
		if(level == null || isRemoved()) {
			return;
		}
		SeatSpatialIndex.update(this, simurail$hasSeatOffset());
		if(level.isClientSide()) {
			OffsetRenderUtil.markClientRenderDirty(this, simurail$hasSeatOffset());
			return;
		}
		setChanged();
		syncPhysicsBlockState();
		level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2 | 8);
		SeatOffsetUtil.moveSeatEntities(level, worldPosition, this);
		wakePhysics();
	}

	public Vec3 sittingOrigin() {
		return new Vec3(worldPosition.getX() + 0.5D + offsetX,
				worldPosition.getY() + offsetY,
				worldPosition.getZ() + 0.5D + offsetZ);
	}

	private void wakePhysics() {
		if(Sable.HELPER.getContaining(this) instanceof ServerSubLevel subLevel
				&& !subLevel.isRemoved() && subLevel.getLevel() != null) {
			var container = SubLevelContainer.getContainer(subLevel.getLevel());
			if(container != null) {
				SubLevelPhysicsSystem physics = container.physicsSystem();
				if(physics != null) {
					physics.getPipeline().wakeUp(subLevel);
				}
			}
		}
	}

	private void syncPhysicsBlockState() {
		if (!(level instanceof ServerLevel) || isRemoved() || !level.hasChunkAt(worldPosition)
				|| level.getBlockEntity(worldPosition) != this) return;
		BlockState current = level.getBlockState(worldPosition);
		if (current.hasProperty(SeatOffset.MOVED) && current.getValue(SeatOffset.MOVED) != simurail$hasSeatOffset())
			level.setBlock(worldPosition, current.setValue(SeatOffset.MOVED, simurail$hasSeatOffset()), 2 | 16);
	}

	private void queuePhysicsStateSync() {
		BlockState state = getBlockState();
		if (level instanceof ServerLevel serverLevel && !isRemoved() && state.hasProperty(SeatOffset.MOVED)
				&& state.getValue(SeatOffset.MOVED) != simurail$hasSeatOffset()) {
			// A blueprint or chunk may load the NBT before attaching the block entity.
			var server = serverLevel.getServer();
			server.tell(new TickTask(server.getTickCount(), this::syncPhysicsBlockState));
		}
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		tag.putDouble(OFFSET_X_KEY, offsetX);
		tag.putDouble(OFFSET_Y_KEY, offsetY);
		tag.putDouble(OFFSET_Z_KEY, offsetZ);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		offsetX = SeatOffset.clamp(tag.getDouble(OFFSET_X_KEY));
		offsetY = SeatOffset.clamp(tag.getDouble(OFFSET_Y_KEY));
		offsetZ = SeatOffset.clamp(tag.getDouble(OFFSET_Z_KEY));
		if(level != null && !isRemoved()) {
			SeatSpatialIndex.update(this, simurail$hasSeatOffset());
			queuePhysicsStateSync();
		}
		if(level != null && level.isClientSide() && !isRemoved()) {
			OffsetRenderUtil.markClientRenderDirty(this, simurail$hasSeatOffset());
		}
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = super.getUpdateTag(registries);
		saveAdditional(tag, registries);
		return tag;
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	public AABB getRenderBoundingBox() {
		return new AABB(worldPosition).inflate(SeatOffset.MAX_OFFSET);
	}

	@Override
	public void onLoad() {
		super.onLoad();
		SeatSpatialIndex.update(this, simurail$hasSeatOffset());
		if(level != null && level.isClientSide() && !isRemoved()) {
			OffsetRenderUtil.markClientRenderDirty(this, simurail$hasSeatOffset());
		}
		queuePhysicsStateSync();
	}

	@Override
	public void setRemoved() {
		SeatSpatialIndex.update(this, false);
		if(level != null && level.isClientSide()) {
			OffsetRenderUtil.markClientRenderDirty(this, false);
		}
		super.setRemoved();
	}

	public static SeatOffsetBlockEntity of(Level level, BlockPos pos) {
		return level != null && level.getBlockEntity(pos) instanceof SeatOffsetBlockEntity seat ? seat : null;
	}
}

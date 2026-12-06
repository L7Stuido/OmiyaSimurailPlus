package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.OffsetRenderState;
import com.crystaelix.simurail.addon.SeatOffsetBlockEntity;
import com.crystaelix.simurail.addon.SimurailBrakeWeakenerBlocks;
import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import com.crystaelix.simurail.addon.SeatOffset;
import dev.ryanhcode.sable.api.block.BlockSubLevelCollisionShape;
import dev.ryanhcode.sable.api.physics.collider.SableCollisionContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 给 Create/Interiors 坐垫挂上偏移方块实体。
 * Attach the offset block entity to Create and Interiors seats.
 */
@Mixin(SeatBlock.class)
public abstract class SeatBlockEntityMixin extends Block implements EntityBlock, BlockSubLevelCollisionShape {
	private SeatBlockEntityMixin(Properties properties) { super(properties); }

	@Inject(method="createBlockStateDefinition", at=@At("TAIL"), require=1)
	private void simurail$seatState(StateDefinition.Builder<Block, BlockState> builder,
			CallbackInfo ci) {
		builder.add(SeatOffset.MOVED);
	}

	@Inject(method="<init>", at=@At("RETURN"), require=1)
	private void simurail$defaultSeatState(CallbackInfo ci) {
		registerDefaultState(defaultBlockState().setValue(SeatOffset.MOVED, false));
	}

	@Override
	public VoxelShape getSubLevelCollisionShape(BlockGetter getter, BlockState state) {
		return state.getValue(SeatOffset.MOVED) ? Shapes.empty()
				: state.getCollisionShape(getter, BlockPos.ZERO, SableCollisionContext.get());
	}

	// Sable calls the no-context BlockState getter. Dynamic seats must bypass
	// the state-wide collision cache built once at BlockPos.ZERO.
	@Override public boolean hasDynamicShape() {
		return true;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return SimurailBrakeWeakenerBlocks.SEAT_OFFSET.get().create(pos, state);
	}

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if(!level.isClientSide()) {
			return null;
		}
		return (world, pos, blockState, blockEntity) -> {
			if(blockEntity instanceof SeatOffsetBlockEntity seat) {
				OffsetRenderState.update(pos, seat.simurail$hasSeatOffset());
			}
		};
	}
}

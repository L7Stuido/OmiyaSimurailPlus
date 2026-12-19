package com.crystaelix.simurail.addon;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.AllItems;
import com.simibubi.create.foundation.block.IBE;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 手动/自动白烟方块，喷嘴朝向放置面。
 * Manual/automatic white-smoke block; nozzle faces the clicked side.
 */
public final class SmokeEmitterBlock extends DirectionalBlock implements IBE<SmokeEmitterBlockEntity> {

	public static final DirectionProperty FACING = DirectionalBlock.FACING;
	private final boolean automatic;

	public SmokeEmitterBlock(Properties properties, boolean automatic) {
		super(properties.noOcclusion());
		this.automatic = automatic;
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.ENTITYBLOCK_ANIMATED;
	}

	@Override
	protected MapCodec<SmokeEmitterBlock> codec() {
		return simpleCodec(properties -> new SmokeEmitterBlock(properties, automatic));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getClickedFace());
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos,
			boolean movedByPiston) {
		super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
		if (!level.isClientSide()) {
			withBlockEntityDo(level, pos, SmokeEmitterBlockEntity::onRedstoneChanged);
		}
	}

	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
			InteractionHand hand, BlockHitResult hitResult) {
		if (AllItems.WRENCH.isIn(stack)) {
			if (!level.isClientSide()) {
				withBlockEntityDo(level, pos, emitter -> player.openMenu(emitter,
						buffer -> SmokeEmitterMenu.prepare(buffer, emitter)));
			}
			return ItemInteractionResult.SUCCESS;
		}
		return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
	}

	public boolean isAutomatic() {
		return automatic;
	}

	@Override
	public Class<SmokeEmitterBlockEntity> getBlockEntityClass() {
		return SmokeEmitterBlockEntity.class;
	}

	@Override
	public BlockEntityType<SmokeEmitterBlockEntity> getBlockEntityType() {
		return SimurailBrakeWeakenerBlocks.SMOKE_EMITTER.get();
	}
}

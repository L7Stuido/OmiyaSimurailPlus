package com.crystaelix.simurail.addon;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.foundation.block.IBE;
import dev.ryanhcode.sable.api.block.BlockSubLevelCollisionShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class CustomGangwayBlock extends HorizontalDirectionalBlock
        implements IBE<CustomGangwayBlockEntity>, BlockSubLevelCollisionShape {
    private static final VoxelShape PLATE = Block.box(0, 0, 0, 16, 2, 16);

    public CustomGangwayBlock(Properties properties) {
        super(properties.noOcclusion().dynamicShape());
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override protected MapCodec<CustomGangwayBlock> codec() { return simpleCodec(CustomGangwayBlock::new); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction side = context.getClickedFace();
        if (side.getAxis().isVertical()) side = context.getHorizontalDirection().getOpposite();
        return defaultBlockState().setValue(FACING, side);
    }

    @Override public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!level.isClientSide && !old.is(this)) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override protected void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos,
            net.minecraft.util.RandomSource random) {
        if (level.getBlockEntity(pos) instanceof CustomGangwayBlockEntity be && be.settings().equals(GangwaySettings.DEFAULT)) {
            var hooks = be.hooks();
            if (hooks.size() == 1) be.configure(be.settings().withHook(hooks.getFirst()));
        }
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof CustomGangwayBlockEntity be) {
            String key = be.getGangwayPartner() != null || be.connect(true) ? "connected"
                    : !be.accepts(be.settings().hook()) ? "unbound" : "uncoupled";
            player.displayClientMessage(Component.translatable("osp.gangway." + key), true);
        }
        return InteractionResult.SUCCESS;
    }

    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (level.getBlockEntity(pos) instanceof CustomGangwayBlockEntity be && be.hasLevel())
            return Shapes.create(be.floorBounds());
        return PLATE;
    }
    @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return Shapes.empty(); // Dynamic floor supplied by GangwayFrameCollisions.
    }
    @Override public VoxelShape getSubLevelCollisionShape(BlockGetter level, BlockState state) { return Shapes.empty(); }
    @Override public Class<CustomGangwayBlockEntity> getBlockEntityClass() { return CustomGangwayBlockEntity.class; }
    @Override public BlockEntityType<CustomGangwayBlockEntity> getBlockEntityType() {
        return SimurailBrakeWeakenerBlocks.CUSTOM_GANGWAY_ENTITY.get();
    }
}

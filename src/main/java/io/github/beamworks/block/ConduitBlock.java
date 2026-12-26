package io.github.beamworks.block;

import io.github.beamworks.Beamworks;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;

/** Carries FE between generators and parts. Joins up by itself with anything that uses FE. */
public class ConduitBlock extends Block implements EntityBlock {
    public static final Map<Direction, BooleanProperty> SIDES = new EnumMap<>(Map.of(
            Direction.NORTH, BlockStateProperties.NORTH, Direction.SOUTH, BlockStateProperties.SOUTH,
            Direction.WEST, BlockStateProperties.WEST, Direction.EAST, BlockStateProperties.EAST,
            Direction.UP, BlockStateProperties.UP, Direction.DOWN, BlockStateProperties.DOWN));

    private static final VoxelShape CORE = Block.box(5, 5, 5, 11, 11, 11);
    private static final Map<Direction, VoxelShape> ARMS = new EnumMap<>(Map.of(
            Direction.NORTH, Block.box(6, 6, 0, 10, 10, 5), Direction.SOUTH, Block.box(6, 6, 11, 10, 10, 16),
            Direction.WEST, Block.box(0, 6, 6, 5, 10, 10), Direction.EAST, Block.box(11, 6, 6, 16, 10, 10),
            Direction.UP, Block.box(6, 11, 6, 10, 16, 10), Direction.DOWN, Block.box(6, 0, 6, 10, 5, 10)));

    public ConduitBlock(Properties properties) {
        super(properties);
        BlockState state = defaultBlockState();
        for (BooleanProperty side : SIDES.values()) state = state.setValue(side, false);
        registerDefaultState(state.setValue(PartBlock.GLOW, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.NORTH, BlockStateProperties.SOUTH, BlockStateProperties.WEST,
                BlockStateProperties.EAST, BlockStateProperties.UP, BlockStateProperties.DOWN, PartBlock.GLOW);
    }

    private static boolean connects(LevelAccessor level, BlockPos pos, Direction dir) {
        BlockPos next = pos.relative(dir);
        Block block = level.getBlockState(next).getBlock();
        if (block instanceof ConduitBlock) return true;
        if (block instanceof PartBlock part) return part.kind.energyCapacity > 0;
        return level instanceof Level real && real.getCapability(Capabilities.EnergyStorage.BLOCK, next, dir.getOpposite()) != null;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        for (Direction dir : Direction.values()) {
            state = state.setValue(SIDES.get(dir), connects(context.getLevel(), context.getClickedPos(), dir));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        if (level.getBlockEntity(pos) instanceof ConduitBlockEntity conduit) conduit.forgetRoute();
        return state.setValue(SIDES.get(dir), connects(level, pos, dir));
    }

    /** Conduits also carry the trigger: a signal anywhere on the line fires every emitter touching it. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        if (level.getBlockEntity(pos) instanceof ConduitBlockEntity conduit) conduit.readSignal();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape shape = CORE;
        for (Direction dir : Direction.values()) {
            if (state.getValue(SIDES.get(dir))) shape = Shapes.or(shape, ARMS.get(dir));
        }
        return shape;
    }

    /** Empty hand: read the temperature. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ConduitBlockEntity conduit) {
            player.displayClientMessage(conduit.describe(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != Beamworks.CONDUIT_ENTITY.get()) return null;
        return (lvl, pos, st, be) -> ((ConduitBlockEntity) be).serverTick((ServerLevel) lvl);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ConduitBlockEntity(pos, state);
    }
}

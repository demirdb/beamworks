package io.github.beamworks.block;

import io.github.beamworks.core.PartKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/** Parts with one output side: emitters, capacitors and the splitter prism. */
public class FacingPartBlock extends PartBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    public FacingPartBlock(PartKind kind, Properties properties) {
        super(kind, properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getNearestLookingDirection();
        if (kind == PartKind.CAPACITOR && !context.isSecondaryUseActive()) {
            facing = capacitorFacing(context.getLevel(), context.getClickedPos(), context.getClickedFace().getOpposite(), facing);
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    /**
     * Capacitors aim themselves: at the emitter they are placed on or beside, or the same way as the capacitor
     * they are placed on. Sneak while placing to use the looking direction instead.
     */
    static Direction capacitorFacing(Level level, BlockPos pos, Direction clicked, Direction looking) {
        if (takesCapacitors(level.getBlockState(pos.relative(clicked)))) return clicked;
        for (Direction dir : Direction.values()) {
            if (takesCapacitors(level.getBlockState(pos.relative(dir)))) return dir;
        }
        BlockState against = level.getBlockState(pos.relative(clicked));
        if (against.getBlock() instanceof PartBlock part && part.kind == PartKind.CAPACITOR) return against.getValue(FACING);
        return looking;
    }

    private static boolean takesCapacitors(BlockState state) {
        return state.getBlock() instanceof PartBlock part && part.kind.isEmitter() && part.kind.energyCapacity > 0;
    }

    @Override
    public BlockState turned(BlockState state) {
        return state.cycle(FACING);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }
}

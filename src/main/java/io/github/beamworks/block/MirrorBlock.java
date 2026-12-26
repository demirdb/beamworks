package io.github.beamworks.block;

import io.github.beamworks.core.PartKind;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * A two-sided 45 degree mirror. AXIS is the direction the mirror's edge runs along, so beams turn within
 * the plane across it. FLIPPED picks which of the two diagonals is used.
 * The gate mirror is the same block, but a redstone signal swings it out of the way.
 */
public class MirrorBlock extends PartBlock {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;
    public static final BooleanProperty FLIPPED = BooleanProperty.create("flipped");

    public MirrorBlock(PartKind kind, Properties properties) {
        super(kind, properties);
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Y).setValue(FLIPPED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(AXIS, FLIPPED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState();
    }

    /** Where a beam travelling in this direction goes, or null if it hits the edge. */
    public static Direction reflect(BlockState state, Direction in) {
        Direction.Axis edge = state.getValue(AXIS);
        if (in.getAxis() == edge) return null;
        Direction.Axis out = null;
        for (Direction.Axis a : Direction.Axis.values()) {
            if (a != edge && a != in.getAxis()) out = a;
        }
        boolean positive = (in.getAxisDirection() == Direction.AxisDirection.POSITIVE) != state.getValue(FLIPPED);
        return Direction.fromAxisAndDirection(out, positive ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
    }

    @Override
    public BlockState turned(BlockState state) {
        BlockState next = state.cycle(FLIPPED);
        return next.getValue(FLIPPED) ? next : next.cycle(AXIS);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        if (rotation != Rotation.CLOCKWISE_90 && rotation != Rotation.COUNTERCLOCKWISE_90) {
            boolean flips = rotation == Rotation.CLOCKWISE_180 && state.getValue(AXIS) != Direction.Axis.Y;
            return flips ? state.cycle(FLIPPED) : state;
        }
        boolean clockwise = rotation == Rotation.CLOCKWISE_90;
        return switch (state.getValue(AXIS)) {
            case Y -> state.cycle(FLIPPED);
            // Clockwise turns +X into +Z and +Z into -X.
            case X -> clockwise ? state.setValue(AXIS, Direction.Axis.Z).cycle(FLIPPED) : state.setValue(AXIS, Direction.Axis.Z);
            case Z -> clockwise ? state.setValue(AXIS, Direction.Axis.X) : state.setValue(AXIS, Direction.Axis.X).cycle(FLIPPED);
        };
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        boolean flips = switch (mirror) {
            case NONE -> false;
            case LEFT_RIGHT -> state.getValue(AXIS) != Direction.Axis.Z;
            case FRONT_BACK -> state.getValue(AXIS) != Direction.Axis.X;
        };
        return flips ? state.cycle(FLIPPED) : state;
    }
}

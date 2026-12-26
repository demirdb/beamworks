package io.github.beamworks.block;

import com.simibubi.create.content.kinetics.base.IRotate;
import io.github.beamworks.core.PartKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Chops a beam into pulses. Spun by a shaft from the side, because the beam goes through the middle:
 * top and bottom for a flat beam, north and south for a vertical one.
 */
public class ShutterBlock extends AxisPartBlock implements IRotate {
    public ShutterBlock(Properties properties) {
        super(PartKind.SHUTTER, properties);
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(AXIS) == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y;
    }

    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == getRotationAxis(state);
    }

    @Override
    protected void updateIndirectNeighbourShapes(BlockState state, LevelAccessor level, BlockPos pos, int flags, int count) {
        KineticHelper.refresh(level, pos);
    }
}

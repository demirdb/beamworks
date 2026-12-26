package io.github.beamworks.block;

import com.simibubi.create.content.kinetics.base.IRotate;
import io.github.beamworks.core.PartKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

/** Parts with a shaft in the back: the cooling fan and the sonic emitter. */
public class KineticFacingBlock extends FacingPartBlock implements IRotate {
    public KineticFacingBlock(PartKind kind, Properties properties) {
        super(kind, properties);
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face == state.getValue(FACING).getOpposite();
    }

    @Override
    protected void updateIndirectNeighbourShapes(BlockState state, LevelAccessor level, BlockPos pos, int flags, int count) {
        KineticHelper.refresh(level, pos);
    }
}

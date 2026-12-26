package io.github.beamworks.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Creative only. Gives every part within 8 blocks 1,000 FE/t without cables. Place more for more power. */
public class TestPowerBlock extends Block {
    private static final int RADIUS = 8;
    private static final int FE_PER_TICK = 1000;

    public TestPowerBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        level.scheduleTick(pos, this, 1);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-RADIUS, -RADIUS, -RADIUS), pos.offset(RADIUS, RADIUS, RADIUS))) {
            if (level.isLoaded(p) && level.getBlockState(p).getBlock() instanceof PartBlock block && block.kind.energyCapacity > 0
                    && level.getBlockEntity(p) instanceof PartBlockEntity part) {
                part.energy().receiveEnergy(FE_PER_TICK, false);
            }
        }
        level.scheduleTick(pos, this, 1);
    }
}

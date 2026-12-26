package io.github.beamworks.block;

import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

/** Lets our parts join Create's rotation network without extending Create's own block classes. */
public final class KineticHelper {
    private KineticHelper() {}

    /** Turns a part. Leaves its rotation network first, so no stress is left behind. */
    public static void turn(Level level, BlockPos pos, BlockState turned) {
        if (level.isClientSide || level.getBlockState(pos) == turned) return;
        if (level.getBlockEntity(pos) instanceof KineticBlockEntity part && turned.getBlock() instanceof IRotate) {
            if (part.hasNetwork()) part.getOrCreateNetwork().remove(part);
            part.detachKinetics();
            part.removeSource();
        }
        level.setBlock(pos, turned, 3);
    }

    /** The same steps as Create's KineticBlock#updateIndirectNeighbourShapes. */
    static void refresh(LevelAccessor level, BlockPos pos) {
        if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof KineticBlockEntity part)) return;
        if (part.preventSpeedUpdate > 0) return;
        part.warnOfMovement();
        part.clearKineticInformation();
        part.updateSpeed = true;
    }
}

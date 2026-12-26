package io.github.beamworks.block;

import io.github.beamworks.core.PartKind;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Cooling parts with no direction: fins (use air), the water jacket (boils piped-in water)
 * and the thermal generator (turns heat back into FE).
 */
public class FinsBlock extends PartBlock {
    public FinsBlock(PartKind kind, Properties properties) {
        super(kind, properties);
    }

    @Override
    public BlockState turned(BlockState state) {
        return state;
    }
}

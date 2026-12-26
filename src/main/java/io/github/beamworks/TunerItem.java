package io.github.beamworks;

import io.github.beamworks.block.KineticHelper;
import io.github.beamworks.block.PartBlock;
import io.github.beamworks.block.PartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Click a part to change its setting. Sneak-click to turn it. */
public class TunerItem extends Item {
    public TunerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        Player player = context.getPlayer();
        if (!(state.getBlock() instanceof PartBlock block) || !(level.getBlockEntity(pos) instanceof PartBlockEntity part)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            boolean turn = context.isSecondaryUseActive() || part.kind().settings <= 1;
            if (turn) {
                KineticHelper.turn(level, pos, block.turned(state));
            } else {
                part.nextSetting();
            }
            if (player != null) player.displayClientMessage(part.describeSetting(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}

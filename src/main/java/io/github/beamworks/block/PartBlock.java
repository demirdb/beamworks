package io.github.beamworks.block;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import io.github.beamworks.Beamworks;
import io.github.beamworks.core.PartKind;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;

/** Shared behaviour of every machine part. Subclasses only decide which way it can point. */
public abstract class PartBlock extends Block implements EntityBlock, IWrenchable {
    /** 0-3. Capacitors show charge, everything else shows heat. */
    public static final IntegerProperty GLOW = IntegerProperty.create("glow", 0, 3);

    public final PartKind kind;

    protected PartBlock(PartKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(GLOW, 0));
    }

    /** The same block, turned to its next direction. */
    public abstract BlockState turned(BlockState state);

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(GLOW);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PartBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != Beamworks.PART_ENTITY.get()) return null;
        return (lvl, pos, st, be) -> ((PartBlockEntity) be).tick();
    }

    /** Create's wrench turns the part. Sneaking picks it up, which is Create's default. */
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        KineticHelper.turn(context.getLevel(), context.getClickedPos(), turned(state));
        IWrenchable.playRotateSound(context.getLevel(), context.getClickedPos());
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        IBE.onRemove(state, level, pos, newState);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** Lets redstone react to heat and charge, for example opening a gate mirror just before something melts. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof PartBlockEntity part ? part.signal() : 0;
    }

    /** Dye an emitter to change its beam colour. Buckets fill parts that have a tank. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (kind.isEmitter() && stack.getItem() instanceof DyeItem dye && level.getBlockEntity(pos) instanceof PartBlockEntity part) {
            if (!level.isClientSide) {
                part.setColor(dye.getDyeColor().getTextureDiffuseColor() & 0xFFFFFF);
                stack.consume(1, player);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (kind.tankCapacity() > 0 && stack.getItem() instanceof BucketItem) {
            if (level.isClientSide || FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection())) {
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** Empty hand: read heat, stored power and the last beam. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof PartBlockEntity part) {
            player.displayClientMessage(part.describe(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}

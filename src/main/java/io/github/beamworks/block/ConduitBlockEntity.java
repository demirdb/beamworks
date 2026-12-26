package io.github.beamworks.block;

import io.github.beamworks.Beamworks;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Stores nothing. Energy pushed into any conduit is split fairly between everything the line touches, in the
 * same tick, so long lines cost no more than short ones.
 */
public class ConduitBlockEntity extends BlockEntity {
    private static final int MAX_LENGTH = 1024;
    private static final int REFRESH_TICKS = 20;
    /** Stops energy running in circles when a line touches another mod's cables. */
    private static boolean sending;

    private record Target(BlockPos pos, Direction side) {}

    private List<Target> route;
    private long routeExpires;

    public ConduitBlockEntity(BlockPos pos, BlockState state) {
        super(Beamworks.CONDUIT_ENTITY.get(), pos, state);
    }

    /** What a cable or generator on this side sees. */
    public IEnergyStorage side(Direction side) {
        return new Input(side == null ? null : worldPosition.relative(side));
    }

    void forgetRoute() {
        route = null;
    }

    private List<Target> route() {
        long now = level.getGameTime();
        if (route != null && now < routeExpires) return route;
        List<Target> found = new ArrayList<>();
        List<BlockPos> line = new ArrayList<>(List.of(worldPosition));
        Set<BlockPos> seen = new HashSet<>(line);
        for (int i = 0; i < line.size(); i++) {
            for (Direction dir : Direction.values()) {
                BlockPos next = line.get(i).relative(dir);
                if (!level.isLoaded(next)) continue;
                if (level.getBlockState(next).getBlock() instanceof ConduitBlock) {
                    if (line.size() < MAX_LENGTH && seen.add(next)) line.add(next);
                } else if (seen.add(next) && level.getCapability(Capabilities.EnergyStorage.BLOCK, next, dir.getOpposite()) != null) {
                    found.add(new Target(next, dir.getOpposite()));
                }
            }
        }
        route = found;
        routeExpires = now + REFRESH_TICKS;
        return found;
    }

    private int send(int amount, boolean simulate, BlockPos from) {
        if (sending || amount <= 0 || level == null || level.isClientSide) return 0;
        sending = true;
        try {
            List<IEnergyStorage> open = new ArrayList<>();
            for (Target target : route()) {
                if (target.pos.equals(from)) continue;
                IEnergyStorage storage = level.getCapability(Capabilities.EnergyStorage.BLOCK, target.pos, target.side);
                if (storage != null && storage.canReceive() && storage.receiveEnergy(amount, true) > 0) open.add(storage);
            }
            // Smallest appetite first, so whatever a nearly full part refuses goes to the others.
            int offered = amount;
            open.sort((a, b) -> Integer.compare(a.receiveEnergy(offered, true), b.receiveEnergy(offered, true)));
            int left = amount;
            for (int i = 0; i < open.size() && left > 0; i++) {
                int share = (int) Math.ceil(left / (double) (open.size() - i));
                left -= open.get(i).receiveEnergy(share, simulate);
            }
            return amount - left;
        } finally {
            sending = false;
        }
    }

    private final class Input implements IEnergyStorage {
        private final BlockPos from;

        private Input(BlockPos from) {
            this.from = from;
        }

        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            return send(amount, simulate, from);
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return 0;
        }

        @Override
        public int getMaxEnergyStored() {
            return Integer.MAX_VALUE;
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    }
}

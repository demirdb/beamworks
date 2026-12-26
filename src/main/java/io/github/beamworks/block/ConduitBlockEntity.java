package io.github.beamworks.block;

import io.github.beamworks.Beamworks;
import io.github.beamworks.Config;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Stores no energy. Whatever is pushed into any conduit is split fairly between everything the line touches, in
 * the same tick. Every conduit on the way heats up with the square of the flow, so two separate lines carrying
 * half each run four times cooler than one.
 */
public class ConduitBlockEntity extends BlockEntity {
    private static final int MAX_LENGTH = 1024;
    private static final int REFRESH_TICKS = 20;
    /** Stops energy running in circles when a line touches another mod's cables. */
    private static boolean sending;

    private static final double MELTS_AT = 800;
    /** Degrees gained per tick at 10,000 FE/t. */
    private static final double HEAT_RATE = 4;
    private static final double COOLING = 0.01;
    /** FE per degree, for swapping heat with machine parts. */
    private static final double HEAT_CAPACITY = 100;

    /** Something that takes power, and the conduits the power passes through to reach it. */
    private record Target(BlockPos pos, Direction side, List<BlockPos> path) {}

    private double heat;
    private double flow;

    private List<Target> route;
    /** Every conduit joined to this one, including itself. Found together with the route. */
    private List<BlockPos> line = List.of();
    /** Redstone touching this one conduit. */
    private boolean signal;
    private boolean signalRead;
    private boolean lineSignal;
    private long lineSignalTick = -1;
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
        this.line = line;
        Set<BlockPos> seen = new HashSet<>(line);
        Map<BlockPos, BlockPos> cameFrom = new HashMap<>();
        for (int i = 0; i < line.size(); i++) {
            for (Direction dir : Direction.values()) {
                BlockPos next = line.get(i).relative(dir);
                if (!level.isLoaded(next)) continue;
                if (level.getBlockState(next).getBlock() instanceof ConduitBlock) {
                    if (line.size() < MAX_LENGTH && seen.add(next)) {
                        line.add(next);
                        cameFrom.put(next, line.get(i));
                    }
                } else if (seen.add(next) && level.getCapability(Capabilities.EnergyStorage.BLOCK, next, dir.getOpposite()) != null) {
                    List<BlockPos> path = new ArrayList<>();
                    for (BlockPos p = line.get(i); p != null; p = cameFrom.get(p)) path.add(p);
                    found.add(new Target(next, dir.getOpposite(), path));
                }
            }
        }
        route = found;
        routeExpires = now + REFRESH_TICKS;
        return found;
    }

    void readSignal() {
        if (level != null && !level.isClientSide) signal = level.hasNeighborSignal(worldPosition);
    }

    /** True if redstone touches any conduit on this line. Worked out once per tick and shared along the line. */
    boolean lineHasSignal() {
        long now = level.getGameTime();
        if (lineSignalTick == now) return lineSignal;
        route();
        boolean found = false;
        for (BlockPos p : line) {
            if (level.isLoaded(p) && level.getBlockEntity(p) instanceof ConduitBlockEntity conduit && conduit.signal) {
                found = true;
                break;
            }
        }
        for (BlockPos p : line) {
            if (level.isLoaded(p) && level.getBlockEntity(p) instanceof ConduitBlockEntity conduit) {
                conduit.lineSignal = found;
                conduit.lineSignalTick = now;
            }
        }
        return found;
    }

    private int send(int amount, boolean simulate, BlockPos from) {
        if (sending || amount <= 0 || level == null || level.isClientSide) return 0;
        sending = true;
        try {
            List<Outlet> open = new ArrayList<>();
            for (Target target : route()) {
                if (target.pos.equals(from)) continue;
                IEnergyStorage storage = level.getCapability(Capabilities.EnergyStorage.BLOCK, target.pos, target.side);
                if (storage != null && storage.canReceive() && storage.receiveEnergy(amount, true) > 0) {
                    open.add(new Outlet(storage, target));
                }
            }
            // Smallest appetite first, so whatever a nearly full part refuses goes to the others.
            int offered = amount;
            open.sort((a, b) -> Integer.compare(a.storage.receiveEnergy(offered, true), b.storage.receiveEnergy(offered, true)));
            int left = amount;
            for (int i = 0; i < open.size() && left > 0; i++) {
                int share = (int) Math.ceil(left / (double) (open.size() - i));
                int sent = open.get(i).storage.receiveEnergy(share, simulate);
                left -= sent;
                if (simulate || sent == 0) continue;
                for (BlockPos p : open.get(i).target.path) {
                    if (level.getBlockEntity(p) instanceof ConduitBlockEntity conduit) conduit.flow += sent;
                }
            }
            return amount - left;
        } finally {
            sending = false;
        }
    }

    private record Outlet(IEnergyStorage storage, Target target) {}

    void serverTick(ServerLevel server) {
        if (!signalRead || server.getGameTime() % 20 == 0) {
            signalRead = true;
            readSignal();
        }
        if (flow > 0) {
            double load = flow / 10_000;
            heat += HEAT_RATE * load * load;
            flow = 0;
        }
        if (heat < 0.5) {
            heat = 0;
        } else {
            heat -= heat * COOLING;
            // Fins and water jackets touching the line cool it, and hot machines warm it up.
            for (Direction dir : Direction.values()) {
                if (server.isLoaded(worldPosition.relative(dir)) && server.getBlockEntity(worldPosition.relative(dir)) instanceof PartBlockEntity part) {
                    double moved = 0.08 * (heat - part.temperature()) * HEAT_CAPACITY;
                    heat -= moved / HEAT_CAPACITY;
                    part.addHeat(moved);
                }
            }
        }
        if (heat > MELTS_AT) {
            burn(server);
            return;
        }
        if ((server.getGameTime() + worldPosition.hashCode()) % 5 != 0) return;
        double ratio = heat / MELTS_AT;
        int glow = ratio >= 0.75 ? 3 : ratio >= 0.5 ? 2 : ratio >= 0.2 ? 1 : 0;
        BlockState state = getBlockState();
        if (state.getValue(PartBlock.GLOW) != glow) server.setBlock(worldPosition, state.setValue(PartBlock.GLOW, glow), 2 | 16);
        if (glow == 3) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 0.9, worldPosition.getZ() + 0.5, 1, 0.1, 0.1, 0.1, 0.01);
        }
    }

    /** Too much power through one line: it burns out and leaves a fire, cutting off everything behind it. */
    private void burn(ServerLevel server) {
        server.destroyBlock(worldPosition, false);
        server.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.8F, 0.6F);
        if (Config.EXPLOSIONS.get()) server.setBlock(worldPosition, Blocks.FIRE.defaultBlockState(), 3);
    }

    Component describe() {
        return Component.translatable("beamworks.read.heat", (int) heat, (int) MELTS_AT);
    }

    double heat() {
        return heat;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("Heat", heat);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        heat = tag.getDouble("Heat");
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

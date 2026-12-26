package io.github.beamworks.block;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import io.github.beamworks.BeamTracer;
import io.github.beamworks.Beamworks;
import io.github.beamworks.Config;
import io.github.beamworks.core.Beam;
import io.github.beamworks.core.BeamType;
import io.github.beamworks.core.Optics;
import io.github.beamworks.core.PartKind;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/**
 * Holds heat, stored FE, fluid and the current setting of one part, whichever part it is.
 * It is a Create kinetic block entity so that any part can use RPM; blocks without a shaft simply never spin.
 */
public class PartBlockEntity extends KineticBlockEntity {
    public static final TagKey<Fluid> PLASMA_FUEL = TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath(Beamworks.ID, "plasma_fuel"));
    private static final int FE_PER_FUEL = 200;
    /** Most capacitors that can fire through one emitter side. */
    private static final int MAX_BANK = 64;
    /** Heat, in FE, carried away by boiling one millibucket of water. */
    private static final double FE_PER_MB = 500;
    private static final int[] NO_BEAM = new int[0];
    private static final Direction[] HEAT_PAIRS = {Direction.EAST, Direction.UP, Direction.SOUTH};

    private final PartKind kind;
    private final PartEnergy energy;
    private final FluidTank tank;
    private double heat;
    private int setting;
    private int color = -1;

    private int coolingFaces = 6;
    private boolean discharging;
    private boolean firing;
    private boolean triggered;
    private int lastSignal;
    /** Most FE per tick this emitter takes right now. Builds up while firing. */
    private double intake = Optics.START_INTAKE;
    /** FE used by this emitter on the last tick it fired, for goggles. */
    private int lastInput;
    private long lastDrain = Long.MIN_VALUE / 2;
    private long lastBeamTick = Long.MIN_VALUE / 2;
    private long lastSound = Long.MIN_VALUE / 2;

    // The last beam as numbers, because goggles read these on the client.
    private double beamPower;
    private double beamWidth;
    private double beamFocus = -1;
    private boolean beamRecent;
    private int shownState;

    /** Air pushed over this part by fans since its last tick. 1 = one fan at 64 RPM. */
    private double airflow;

    // Combiner only: everything that arrived since its last tick.
    private final List<Beam> arrived = new ArrayList<>();
    private final List<Integer> arrivedColors = new ArrayList<>();

    // Beam drawing: what the server last sent, and what is waiting to be sent.
    private int[] sentPath = NO_BEAM;
    private int[] pendingPath = NO_BEAM;
    private long lastSync = Long.MIN_VALUE / 2;

    // Client only.
    public int[] clientPath = NO_BEAM;
    public long clientFadeStart = -1;

    public PartBlockEntity(BlockPos pos, BlockState state) {
        super(Beamworks.PART_ENTITY.get(), pos, state);
        this.kind = state.getBlock() instanceof PartBlock block ? block.kind : PartKind.FINS;
        this.energy = new PartEnergy(this);
        this.tank = kind.tankCapacity() == 0 ? null : new FluidTank(kind.tankCapacity(), this::acceptsFluid) {
            @Override
            protected void onContentsChanged() {
                setChanged();
            }
        };
    }

    private boolean acceptsFluid(FluidStack stack) {
        if (kind == PartKind.WATER_JACKET) return stack.is(FluidTags.WATER);
        return stack.is(PLASMA_FUEL) || stack.is(FluidTags.LAVA);
    }

    /** Null for parts without a tank. Create's pipes find this by themselves. */
    public FluidTank tank() {
        return tank;
    }

    public PartKind kind() {
        return kind;
    }

    public PartEnergy energy() {
        return energy;
    }

    public boolean isDischarging() {
        return discharging;
    }

    public double heatRatio() {
        return heat / kind.meltsAt;
    }

    public double temperature() {
        return heat;
    }

    public void addHeat(double fe) {
        heat += fe / kind.heatCapacity;
    }

    public void setColor(int rgb) {
        color = rgb;
        setChanged();
    }

    // ---- every tick ----

    @Override
    public void tick() {
        super.tick();
        if (level instanceof ServerLevel server && !isRemoved()) serverTick(server);
    }

    private void serverTick(ServerLevel server) {
        long now = server.getGameTime();

        if (kind == PartKind.CAPACITOR) tickCapacitor(now);
        if (kind.isEmitter()) tickEmitter(server, now);
        if (kind == PartKind.COMBINER) tickCombiner(server, now);
        if (kind == PartKind.COOLING_FAN) tickFan(server);
        if (kind == PartKind.WATER_JACKET) tickJacket(server);
        if (kind == PartKind.THERMAL_GENERATOR) tickGenerator(server);
        if (isRemoved()) return;

        tickHeat(now);
        if (heat > kind.meltsAt) {
            fail(server);
            return;
        }
        if ((now + worldPosition.hashCode()) % 5 == 0) updateGlow();
        updateSignal();
        if ((now + worldPosition.hashCode()) % 4 == 0) updateGoggles(now);
        if (heatRatio() > 0.7 && server.random.nextInt(4) == 0) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, 1, 0.2, 0.1, 0.2, 0.01);
        }
    }

    private void tickHeat(long now) {
        if (Math.floorMod(now + worldPosition.hashCode(), 20) == 0) countCoolingFaces();
        for (Direction dir : HEAT_PAIRS) {
            if (partAt(worldPosition.relative(dir)) instanceof PartBlockEntity other) {
                double difference = heat - other.heat;
                if (Math.abs(difference) < 0.1) continue;
                double moved = Math.max(kind.conductivity, other.kind.conductivity) * difference
                        * Math.min(kind.heatCapacity, other.kind.heatCapacity);
                heat -= moved / kind.heatCapacity;
                other.heat += moved / other.kind.heatCapacity;
            }
        }
        double faces = coolingFaces + (airflow > 0 ? 1 : 0);
        heat -= heat * Math.min(0.5, kind.coolingPerFace * faces * (1 + airflow));
        airflow = 0;
        if (heat > 1 && now % 40 == 0) setChanged();
    }

    /** Open air counts once per side. Water counts as eight. */
    private void countCoolingFaces() {
        int faces = 0;
        for (Direction dir : Direction.values()) {
            BlockPos p = worldPosition.relative(dir);
            if (!level.isLoaded(p)) continue;
            BlockState state = level.getBlockState(p);
            if (state.getFluidState().is(FluidTags.WATER)) faces += 8;
            else if (state.getCollisionShape(level, p).isEmpty()) faces += 1;
        }
        coolingFaces = faces;
    }

    private void tickCapacitor(long now) {
        if (now - lastDrain > 1) discharging = false;
        // Capacitors pointing into other capacitors keep them topped up.
        if (energy.stored > 0 && !discharging
                && partAt(worldPosition.relative(facing())) instanceof PartBlockEntity next
                && next.kind == PartKind.CAPACITOR && !next.discharging) {
            int moved = Math.min(100_000, Math.min(energy.stored, next.energy.getMaxEnergyStored() - next.energy.stored));
            next.energy.stored += moved;
            energy.stored -= moved;
        }
    }

    /**
     * An emitter fires when redstone reaches it directly, through a conduit line, through a capacitor bank that
     * feeds it, or through a cooling part touching it. So a trigger never has to use up one of its sides.
     */
    private boolean isTriggered() {
        if (level.hasNeighborSignal(worldPosition)) return true;
        for (Direction dir : Direction.values()) {
            BlockPos p = worldPosition.relative(dir);
            if (!level.isLoaded(p)) continue;
            BlockEntity next = level.getBlockEntity(p);
            if (next instanceof ConduitBlockEntity conduit) {
                if (conduit.lineHasSignal()) return true;
            } else if (next instanceof PartBlockEntity part) {
                switch (part.kind) {
                    case FINS, WATER_JACKET, THERMAL_GENERATOR, COOLING_FAN -> {
                        if (level.hasNeighborSignal(p)) return true;
                    }
                    case CAPACITOR -> {
                        if (part.facing() == dir.getOpposite() && kind.energyCapacity > 0) {
                            for (PartBlockEntity cap : part.bank()) {
                                if (level.hasNeighborSignal(cap.worldPosition)) return true;
                            }
                        }
                    }
                    default -> { }
                }
            }
        }
        return false;
    }

    /** This capacitor and every capacitor feeding it, directly or through others. */
    private List<PartBlockEntity> bank() {
        List<PartBlockEntity> bank = new ArrayList<>();
        bank.add(this);
        for (int i = 0; i < bank.size() && bank.size() < MAX_BANK; i++) {
            PartBlockEntity front = bank.get(i);
            for (Direction dir : Direction.values()) {
                if (partAt(front.worldPosition.relative(dir)) instanceof PartBlockEntity back && back.kind == PartKind.CAPACITOR
                        && back.facing() == dir.getOpposite() && !bank.contains(back)) {
                    bank.add(back);
                }
            }
        }
        return bank;
    }

    /**
     * Called on the capacitor touching a firing emitter. The whole bank behind it empties together, using this
     * capacitor's settings: how many ticks it takes, and whether to wait until everything is full.
     */
    private int drainBank(long now) {
        List<PartBlockEntity> bank = bank();
        if (!discharging && !isReady(bank)) return 0;
        int total = 0;
        for (PartBlockEntity cap : bank) {
            int amount = cap.energy.spend(cap.energy.getMaxEnergyStored() / Optics.RELEASE_TICKS[setting % 3]);
            cap.discharging = true;
            cap.lastDrain = now;
            cap.addHeat(amount * 0.02);
            cap.setChanged();
            total += amount;
        }
        if (total == 0) {
            for (PartBlockEntity cap : bank) cap.discharging = false;
        }
        return total;
    }

    /** Any charge will do on "fires at any charge"; otherwise the whole bank must be full. */
    private boolean isReady(List<PartBlockEntity> bank) {
        if (firesAnytime()) return bank.stream().anyMatch(cap -> cap.energy.stored > 0);
        return bank.stream().allMatch(cap -> cap.energy.stored >= cap.energy.getMaxEnergyStored());
    }

    /** Capacitor setting: release a partly charged shot instead of waiting until full. */
    boolean firesAnytime() {
        return kind == PartKind.CAPACITOR && setting >= 3;
    }

    int intakeLimit() {
        return (int) Math.min(intake, Optics.INTAKE_LIMITS[setting % 5]);
    }

    boolean isFiring() {
        return firing;
    }

    /** Blows through up to five parts in a line. Faster shafts move more air. */
    private void tickFan(ServerLevel server) {
        double rpm = Math.abs(getSpeed());
        if (rpm < 1) return;
        for (int i = 1; i <= 5; i++) {
            BlockPos p = worldPosition.relative(facing(), i);
            if (partAt(p) instanceof PartBlockEntity part) {
                part.airflow += rpm / 64;
            } else if (!server.isLoaded(p) || !server.getBlockState(p).getCollisionShape(server, p).isEmpty()) {
                break;
            }
        }
    }

    /** Turns heat drawn from touching parts into FE, and pushes it into conduits, cables or parts beside it. */
    private void tickGenerator(ServerLevel server) {
        if (heat > 50) {
            double used = (heat - 50) * 0.04 * kind.heatCapacity;
            energy.stored = (int) Math.min(energy.getMaxEnergyStored(), energy.stored + used * Optics.generatorEfficiency(heat));
            heat -= used / kind.heatCapacity;
        }
        for (Direction dir : Direction.values()) {
            if (energy.stored <= 0) return;
            BlockPos p = worldPosition.relative(dir);
            if (!server.isLoaded(p)) continue;
            IEnergyStorage target = server.getCapability(Capabilities.EnergyStorage.BLOCK, p, dir.getOpposite());
            if (target != null && target.canReceive()) energy.spend(target.receiveEnergy(energy.stored, false));
        }
    }

    /** Warms up and carries off water above 40 degrees. Steam shows once it passes 100. */
    private void tickJacket(ServerLevel server) {
        if (heat <= 40 || tank.isEmpty()) return;
        double wanted = (heat - 40) * kind.heatCapacity * 0.5;
        int used = tank.drain((int) Math.ceil(wanted / FE_PER_MB), IFluidHandler.FluidAction.EXECUTE).getAmount();
        heat -= Math.min(wanted, used * FE_PER_MB) / kind.heatCapacity;
        if (used > 0 && heat > 100 && server.random.nextInt(6) == 0) {
            server.sendParticles(ParticleTypes.CLOUD, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, 2, 0.2, 0.1, 0.2, 0.03);
        }
    }

    private void tickEmitter(ServerLevel server, long now) {
        int[] path = NO_BEAM;
        // Out of fuel counts as idle, so the emitter does not quietly store energy meanwhile.
        triggered = isTriggered();
        firing = triggered && (kind != PartKind.PLASMA_EMITTER || !tank.isEmpty());
        if (firing) {
            intake = Optics.nextIntake(intake, heatRatio(), setting % 5 == 0);
            BeamType type = switch (kind) {
                case ELECTRIC_EMITTER -> BeamType.ELECTRIC;
                case SONIC_EMITTER -> BeamType.SONIC;
                case PLASMA_EMITTER -> tank.getFluid().is(FluidTags.LAVA) ? BeamType.THERMAL : BeamType.PLASMA;
                default -> BeamType.CRYSTAL;
            };
            int normal = 0;
            int boost = 0;
            if (kind == PartKind.SONIC_EMITTER) {
                normal = (int) (Math.abs(getSpeed()) * 8);
            } else {
                normal = energy.spend(intakeLimit());
                for (Direction dir : Direction.values()) {
                    if (partAt(worldPosition.relative(dir)) instanceof PartBlockEntity cap
                            && cap.kind == PartKind.CAPACITOR && cap.facing() == dir.getOpposite()) {
                        boost += cap.drainBank(now);
                    }
                }
            }
            int total = normal + boost;
            if (kind == PartKind.PLASMA_EMITTER && total > 0) {
                // Without enough fuel the rest of the energy is wasted.
                int fuel = tank.drain((total + FE_PER_FUEL - 1) / FE_PER_FUEL, IFluidHandler.FluidAction.EXECUTE).getAmount();
                total = Math.min(total, fuel * FE_PER_FUEL);
            }
            if (total > 0) {
                lastInput = total;
                Beam beam = Beam.emit(type, total * type.efficiencyAt(total));
                addHeat((total - beam.power()) * Optics.EMITTER_HEAT);
                noteBeam(beam, now);
                path = BeamTracer.fire(server, this, facing(), beam, color >= 0 ? color : type.defaultColor);
                playFireSound(server, now, type, boost > 0);
                setChanged();
            }
        }
        if (!firing) intake = Math.max(Optics.START_INTAKE, intake * 0.9);
        syncPath(server, now, path);
    }

    /** Sends out everything that arrived since last tick as one beam. This one-tick delay lets loops store power. */
    private void tickCombiner(ServerLevel server, long now) {
        int[] path = NO_BEAM;
        if (!arrived.isEmpty()) {
            double power = 0, radius = 0, boost = 1, red = 0, green = 0, blue = 0;
            Beam strongest = arrived.get(0);
            Set<BeamType> types = EnumSet.noneOf(BeamType.class);
            for (int i = 0; i < arrived.size(); i++) {
                Beam beam = arrived.get(i);
                int rgb = arrivedColors.get(i);
                power += beam.power();
                radius = Math.max(radius, beam.radius());
                boost = Math.max(boost, beam.boost());
                types.add(beam.type());
                if (beam.power() > strongest.power()) strongest = beam;
                red += (rgb >> 16 & 255) * beam.power();
                green += (rgb >> 8 & 255) * beam.power();
                blue += (rgb & 255) * beam.power();
            }
            boost = Math.max(boost, Optics.combineBoost(arrived.size(), types.size()));
            int rgb = (int) (red / power) << 16 | (int) (green / power) << 8 | (int) (blue / power);
            arrived.clear();
            arrivedColors.clear();
            Beam out = new Beam(strongest.type(), power, radius, Beam.NATURAL_SPREAD, radius, boost);
            noteBeam(out, now);
            path = BeamTracer.fire(server, this, facing(), out, rgb);
        }
        syncPath(server, now, path);
    }

    private void playFireSound(ServerLevel server, long now, BeamType type, boolean burst) {
        if (now - lastSound < (burst ? 10 : 30)) return;
        lastSound = now;
        if (type == BeamType.SONIC) {
            server.playSound(null, worldPosition, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.BLOCKS, 0.4F, 0.8F);
        } else if (type == BeamType.ELECTRIC) {
            server.playSound(null, worldPosition, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.BLOCKS, burst ? 0.8F : 0.25F, burst ? 1.2F : 1.8F);
        } else if (burst) {
            server.playSound(null, worldPosition, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.BLOCKS, 0.8F, 1.8F);
        } else {
            server.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.4F, 1.8F);
        }
    }

    /** For comparators: charge for capacitors, heat for everything else. 15 means full, or about to melt. */
    int signal() {
        double ratio = kind == PartKind.CAPACITOR ? energy.stored / (double) energy.getMaxEnergyStored() : heatRatio();
        return ratio <= 0.01 ? 0 : Math.min(15, 1 + (int) (ratio * 14));
    }

    private void updateSignal() {
        int signal = signal();
        if (signal == lastSignal) return;
        lastSignal = signal;
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    private void updateGlow() {
        double ratio = kind == PartKind.CAPACITOR ? energy.stored / (double) energy.getMaxEnergyStored() : heatRatio();
        int glow = ratio >= (kind == PartKind.CAPACITOR ? 0.999 : 0.75) ? 3 : ratio >= 0.5 ? 2 : ratio >= 0.2 ? 1 : 0;
        BlockState state = getBlockState();
        if (state.getValue(PartBlock.GLOW) != glow) {
            level.setBlock(worldPosition, state.setValue(PartBlock.GLOW, glow), 2 | 16); // 16: do not restart rotation
        }
    }

    /** Too hot. Stored energy decides whether this is a puddle or a crater. */
    private void fail(ServerLevel server) {
        // An emitter goes up with the energy that was running through it.
        tellWhy(server);
        float blast = Optics.blastSize(kind.isEmitter() ? lastInput : energy.stored);
        energy.stored = 0;
        double x = worldPosition.getX() + 0.5, y = worldPosition.getY() + 0.5, z = worldPosition.getZ() + 0.5;
        server.destroyBlock(worldPosition, false);
        server.sendParticles(ParticleTypes.LAVA, x, y, z, 12, 0.3, 0.3, 0.3, 0.05);
        server.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 0.7F);
        if (blast > 0) {
            server.explode(null, x, y, z, blast, Config.EXPLOSIONS.get() ? Level.ExplosionInteraction.BLOCK : Level.ExplosionInteraction.NONE);
        }
    }

    /** Tells nearby players what melted and why, because it is often too quick to see. */
    private void tellWhy(ServerLevel server) {
        Component name = getBlockState().getBlock().getName();
        Component message = kind.isEmitter()
                ? Component.translatable("beamworks.melted.emitter", name, (int) heat, (int) kind.meltsAt, lastInput)
                : Component.translatable("beamworks.melted", name, (int) heat, (int) kind.meltsAt);
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(Vec3.atCenterOf(worldPosition)) < 48 * 48) player.displayClientMessage(message, false);
        }
    }

    // ---- beams passing through ----

    /** Handles a beam arriving from the given travel direction. New beams go to the tracer. */
    public void receive(Direction dir, Beam in, long now, BeamTracer tracer) {
        BlockState state = getBlockState();
        switch (kind) {
            case FOCUSING_LENS, WIDE_LENS, AMPLIFIER, SHUTTER -> {
                if (state.getValue(AxisPartBlock.AXIS) != dir.getAxis()) {
                    absorbAll(in);
                    return;
                }
                Beam beam = clip(in);
                if (kind == PartKind.SHUTTER) {
                    lastBeamTick = now;
                    if (!Optics.shutterOpen(setting, getSpeed(), now)) {
                        addHeat(beam.power() * 0.5);
                        return;
                    }
                } else if (kind == PartKind.AMPLIFIER) {
                    double gain = Optics.amplifierGain(beam.power(), energy.stored);
                    int cost = energy.spend((int) Math.ceil(gain / 0.8));
                    addHeat(Math.max(0, cost - gain));
                    beam = beam.withPower(beam.power() + gain);
                    if (cost > 0) setChanged();
                } else {
                    beam = absorb(beam, 0.01);
                    double focal = Optics.FOCAL_LENGTHS[setting % 5];
                    beam = kind == PartKind.FOCUSING_LENS ? Optics.focus(beam, focal) : Optics.widen(beam, focal);
                }
                noteBeam(beam, now);
                tracer.add(worldPosition, dir, beam);
            }
            case COMBINER -> {
                if (dir == facing().getOpposite()) {
                    absorbAll(in);
                    return;
                }
                arrived.add(absorb(clip(in), 0.01));
                arrivedColors.add(tracer.color());
            }
            case MIRROR, GATE_MIRROR -> {
                if (kind == PartKind.GATE_MIRROR && level.hasNeighborSignal(worldPosition)) {
                    noteBeam(in, now);
                    tracer.add(worldPosition, dir, in);
                    return;
                }
                Direction out = MirrorBlock.reflect(state, dir);
                if (out == null) {
                    absorbAll(in);
                    return;
                }
                Beam beam = absorb(clip(in), 0.02);
                noteBeam(beam, now);
                tracer.add(worldPosition, out, beam);
            }
            case PRISM -> {
                Beam beam = absorb(clip(in), 0.01);
                noteBeam(beam, now);
                Direction side = facing();
                if (side.getAxis() == dir.getAxis()) {
                    tracer.add(worldPosition, dir, beam);
                } else {
                    Beam half = beam.withPower(beam.power() / 2);
                    tracer.add(worldPosition, dir, half);
                    tracer.add(worldPosition, side, half);
                }
            }
            default -> absorbAll(in);
        }
    }

    /** The beam hit solid casing. This is also how enemy lasers damage your machine. */
    private void absorbAll(Beam in) {
        addHeat(in.power() * Math.min(4, in.intensity()));
    }

    private Beam clip(Beam in) {
        Optics.Result r = Optics.clip(in);
        addHeat(r.heat());
        return r.beam();
    }

    private Beam absorb(Beam in, double fraction) {
        Optics.Result r = Optics.absorb(in, fraction, heatRatio());
        addHeat(r.heat());
        return r.beam();
    }

    private void noteBeam(Beam beam, long now) {
        beamPower = beam.power();
        beamWidth = beam.radius() * 2;
        beamFocus = beam.focusDistance();
        beamRecent = true;
        lastBeamTick = now;
    }

    /** Sends the numbers shown by goggles, but only when they changed. */
    private void updateGoggles(long now) {
        beamRecent = now - lastBeamTick < 60;
        int state = Objects.hash(triggered, (int) heat, kind.isEmitter() ? lastInput : energy.stored, tank == null ? 0 : tank.getFluidAmount(), setting,
                beamRecent ? (int) beamPower : -1, beamRecent ? (int) (beamWidth * 100) : -1, beamRecent ? (int) (beamFocus * 10) : -1);
        if (state == shownState) return;
        shownState = state;
        sendData();
    }

    // ---- settings and readouts ----

    public void nextSetting() {
        setting = (setting + 1) % kind.settings;
        notifyUpdate();
    }

    public Component describeSetting() {
        String key = "beamworks.setting." + kind.name().toLowerCase(Locale.ROOT);
        return switch (kind) {
            case CRYSTAL_EMITTER, ELECTRIC_EMITTER, PLASMA_EMITTER -> switch (setting % 5) {
                case 0 -> Component.translatable("beamworks.setting.emitter.automatic");
                case 4 -> Component.translatable("beamworks.setting.emitter.unlimited");
                case 3 -> Component.translatable("beamworks.setting.emitter.capacitors");
                default -> Component.translatable("beamworks.setting.emitter", Optics.INTAKE_LIMITS[setting % 5]);
            };
            case CAPACITOR -> Component.translatable(setting >= 3 ? key + ".anytime" : key, Optics.RELEASE_TICKS[setting % 3]);
            case FOCUSING_LENS, WIDE_LENS -> Component.translatable(key, Optics.FOCAL_LENGTHS[setting % 5]);
            case SHUTTER -> Component.translatable(setting >= 4 ? key + ".offset" : key, Optics.SHUTTER_OPEN_PERCENT[setting % 4]);
            default -> Component.translatable("beamworks.setting.turned");
        };
    }

    /** One line per fact. Used by goggles and by clicking with an empty hand. */
    private List<Component> facts() {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("beamworks.read.heat", (int) heat, (int) kind.meltsAt)
                .withStyle(heatRatio() > 0.7 ? ChatFormatting.RED : heatRatio() > 0.4 ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        if (kind.isEmitter() && kind.energyCapacity > 0) {
            if (beamRecent) lines.add(Component.translatable("beamworks.read.input", lastInput).withStyle(ChatFormatting.AQUA));
        } else if (kind.energyCapacity > 0) {
            lines.add(Component.translatable("beamworks.read.energy", energy.stored, energy.getMaxEnergyStored()).withStyle(ChatFormatting.AQUA));
        }
        if (tank != null) {
            lines.add(tank.isEmpty() ? Component.translatable("beamworks.read.tank_empty").withStyle(ChatFormatting.GOLD)
                    : Component.translatable("beamworks.read.tank", tank.getFluid().getHoverName(), tank.getFluidAmount(), tank.getCapacity()).withStyle(ChatFormatting.BLUE));
        }
        if (kind.settings > 1) lines.add(((MutableComponent) describeSetting()).withStyle(ChatFormatting.GRAY));
        addHints(lines);
        if (beamRecent) {
            lines.add(Component.translatable("beamworks.read.beam", (int) beamPower, String.format(Locale.ROOT, "%.2f", beamWidth)).withStyle(ChatFormatting.GREEN));
            if (beamFocus >= 0) lines.add(Component.translatable("beamworks.read.focus", String.format(Locale.ROOT, "%.1f", beamFocus)).withStyle(ChatFormatting.GREEN));
        }
        return lines;
    }

    /** Says why a gun is not firing. Works on the client too, because it only looks at neighbouring blocks. */
    private void addHints(List<Component> lines) {
        if (level == null) return;
        if (kind == PartKind.CAPACITOR) {
            PartBlockEntity target = partAt(worldPosition.relative(facing()));
            if (target != null && target.kind.isEmitter() && target.kind.energyCapacity > 0) {
                lines.add(Component.translatable("beamworks.hint.capacitor.emitter").withStyle(ChatFormatting.GREEN));
            } else if (target != null && target.kind == PartKind.CAPACITOR) {
                lines.add(Component.translatable("beamworks.hint.capacitor.bank").withStyle(ChatFormatting.GREEN));
            } else {
                lines.add(Component.translatable("beamworks.hint.capacitor.nothing").withStyle(ChatFormatting.RED));
            }
        } else if (kind.isEmitter()) {
            if (!triggered) {
                lines.add(Component.translatable("beamworks.hint.no_signal").withStyle(ChatFormatting.GOLD));
            }
            if (kind.energyCapacity == 0) return;
            int banks = 0;
            int ready = 0;
            for (Direction dir : Direction.values()) {
                if (partAt(worldPosition.relative(dir)) instanceof PartBlockEntity cap && cap.kind == PartKind.CAPACITOR
                        && cap.facing() == dir.getOpposite()) {
                    banks++;
                    if (cap.isReady(cap.bank())) ready++;
                }
            }
            if (banks > 0) {
                lines.add(Component.translatable("beamworks.hint.banks", ready, banks).withStyle(ready > 0 ? ChatFormatting.GREEN : ChatFormatting.GOLD));
            } else if (setting % 5 == 3) {
                lines.add(Component.translatable("beamworks.hint.no_capacitor").withStyle(ChatFormatting.RED));
            }
        }
    }

    public Component describe() {
        MutableComponent text = Component.empty();
        for (Component line : facts()) {
            text.append(line).append(Component.literal("   "));
        }
        return text;
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        // Create indents goggle text by four spaces to leave room for the icon.
        tooltip.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        for (Component line : facts()) {
            tooltip.add(Component.literal("     ").append(line));
        }
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        return true;
    }

    public int setting() {
        return setting;
    }

    public Direction facing() {
        BlockState state = getBlockState();
        return state.hasProperty(FacingPartBlock.FACING) ? state.getValue(FacingPartBlock.FACING) : Direction.NORTH;
    }

    private PartBlockEntity partAt(BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof PartBlockEntity part ? part : null;
    }

    // ---- saving and syncing ----

    private void syncPath(ServerLevel server, long now, int[] path) {
        // Keep short pulses until they have been sent once, otherwise a one-tick shot could be invisible.
        if (path.length > 0) pendingPath = path;
        if (now - lastSync < 2) return;
        int[] next = pendingPath.length > 0 ? pendingPath : path;
        pendingPath = NO_BEAM;
        if (Arrays.equals(next, sentPath)) return;
        sentPath = next;
        lastSync = now;
        server.getChunkSource().blockChanged(worldPosition);
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putDouble("Heat", heat);
        tag.putInt("Energy", energy.stored);
        tag.putInt("Setting", setting);
        tag.putInt("Color", color);
        if (tank != null) tag.put("Tank", tank.writeToNBT(registries, new CompoundTag()));
        if (clientPacket) {
            tag.putIntArray("Path", sentPath);
            tag.putBoolean("BeamRecent", beamRecent);
            tag.putInt("Input", lastInput);
            tag.putBoolean("Triggered", triggered);
            tag.putDouble("BeamPower", beamPower);
            tag.putDouble("BeamWidth", beamWidth);
            tag.putDouble("BeamFocus", beamFocus);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        heat = tag.getDouble("Heat");
        setting = Math.floorMod(tag.getInt("Setting"), kind.settings);
        energy.stored = Math.max(0, Math.min(tag.getInt("Energy"), kind.energyCapacity));
        color = tag.contains("Color") ? tag.getInt("Color") : -1;
        if (tank != null) tank.readFromNBT(registries, tag.getCompound("Tank"));
        if (clientPacket) {
            readPath(tag.getIntArray("Path"));
            beamRecent = tag.getBoolean("BeamRecent");
            lastInput = tag.getInt("Input");
            triggered = tag.getBoolean("Triggered");
            beamPower = tag.getDouble("BeamPower");
            beamWidth = tag.getDouble("BeamWidth");
            beamFocus = tag.getDouble("BeamFocus");
        }
    }

    private void readPath(int[] path) {
        if (path.length > 0) {
            clientPath = path;
            clientFadeStart = -1;
        } else if (clientPath.length > 0 && clientFadeStart < 0 && level != null) {
            clientFadeStart = level.getGameTime();
        }
    }
}

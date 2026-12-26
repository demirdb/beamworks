package io.github.beamworks.block;

import io.github.beamworks.core.PartKind;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** FE input for a part. Cables can fill it but never drain it. */
public class PartEnergy implements IEnergyStorage {
    private static final int MAX_PER_TICK = 10_000_000;

    private final PartBlockEntity part;
    int stored;

    PartEnergy(PartBlockEntity part) {
        this.part = part;
    }

    /**
     * A firing emitter takes whatever it is given and burns it the same tick. An idle one keeps only a little,
     * so its buffer cannot be used as a free capacitor.
     */
    private int capacity() {
        PartKind kind = part.kind();
        if (!kind.isEmitter() || kind.energyCapacity == 0) return kind.energyCapacity;
        int limit = part.intakeLimit();
        if (!part.isFiring()) return Math.min(kind.energyCapacity, limit);
        return Math.min(MAX_PER_TICK, limit);
    }

    @Override
    public int receiveEnergy(int amount, boolean simulate) {
        if (part.kind() == PartKind.THERMAL_GENERATOR) return 0;
        if (part.kind() == PartKind.CAPACITOR && part.isDischarging() && !part.firesAnytime()) return 0;
        int taken = Math.max(0, Math.min(amount, capacity() - stored));
        if (!simulate && taken > 0) {
            stored += taken;
            part.setChanged();
        }
        return taken;
    }

    @Override
    public int extractEnergy(int amount, boolean simulate) {
        return 0;
    }

    /** Used by the machine itself. */
    int spend(int amount) {
        int used = Math.max(0, Math.min(amount, stored));
        stored -= used;
        return used;
    }

    @Override
    public int getEnergyStored() {
        return stored;
    }

    @Override
    public int getMaxEnergyStored() {
        return capacity();
    }

    @Override
    public boolean canExtract() {
        return false;
    }

    @Override
    public boolean canReceive() {
        return part.kind() != PartKind.THERMAL_GENERATOR;
    }
}

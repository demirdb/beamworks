package io.github.beamworks.core;

/** Heat behaviour of every part. All values are deliberately in one table so they are easy to balance. */
public enum PartKind {
    //               FE per degree  melts at  conducts  cooling/face  FE storage  settings
    CRYSTAL_EMITTER (300,           900,      0.08,     0.0005,       2_000,      4),
    ELECTRIC_EMITTER(300,           900,      0.08,     0.0005,       4_000,      4),
    CAPACITOR       (400,           400,      0.06,     0.0005,       100_000,    6),
    FOCUSING_LENS   (60,            600,      0.05,     0.0005,       0,          5),
    WIDE_LENS       (60,            600,      0.05,     0.0005,       0,          5),
    MIRROR          (80,            500,      0.05,     0.0005,       0,          1),
    PRISM           (60,            600,      0.05,     0.0005,       0,          1),
    SHUTTER         (150,           700,      0.08,     0.0008,       0,          8),
    AMPLIFIER       (300,           800,      0.08,     0.0005,       8_000,      1),
    FINS            (300,           1200,     0.12,     0.0008,       0,          1),
    PLASMA_EMITTER  (300,           900,      0.08,     0.0005,       2_000,      4),
    SONIC_EMITTER   (300,           900,      0.08,     0.0008,       0,          1),
    COMBINER        (120,           600,      0.06,     0.0005,       0,          1),
    GATE_MIRROR     (80,            500,      0.05,     0.0005,       0,          1),
    WATER_JACKET    (300,           1200,     0.12,     0.0005,       0,          1),
    COOLING_FAN     (300,           900,      0.05,     0.0005,       0,          1),
    THERMAL_GENERATOR(300,          800,      0.12,     0.0005,       50_000,     1);

    public final double heatCapacity;
    public final double meltsAt;
    public final double conductivity;
    public final double coolingPerFace;
    public final int energyCapacity;
    public final int settings;

    PartKind(double heatCapacity, double meltsAt, double conductivity, double coolingPerFace, int energyCapacity, int settings) {
        this.heatCapacity = heatCapacity;
        this.meltsAt = meltsAt;
        this.conductivity = conductivity;
        this.coolingPerFace = coolingPerFace;
        this.energyCapacity = energyCapacity;
        this.settings = settings;
    }

    public boolean isEmitter() {
        return this == CRYSTAL_EMITTER || this == ELECTRIC_EMITTER || this == PLASMA_EMITTER || this == SONIC_EMITTER;
    }

    /** Parts that start a new beam, and so are the ones that draw it. */
    public boolean isSource() {
        return isEmitter() || this == COMBINER;
    }

    /** Fluid tank size in millibuckets. */
    public int tankCapacity() {
        return this == PLASMA_EMITTER || this == WATER_JACKET ? 4000 : 0;
    }
}

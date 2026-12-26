package io.github.beamworks.core;

/** How each kind of beam behaves. Add a line here (plus an emitter) to add a new beam. */
public enum BeamType {
    //       range loss/block normal   eff.  radius cutting blast damage colour
    CRYSTAL (64,   0.002,     1000,    0.70, 0.20,  1.0,    1.0,  1.0,   0xFF2A1E),
    ELECTRIC(14,   0.040,     2000,    0.85, 0.30,  0.6,    0.0,  1.0,   0x59B8FF),
    /** Plasma emitter running on plasma gas: weak cutter, big explosions. */
    PLASMA  (40,   0.010,     1000,    0.75, 0.30,  0.4,    3.0,  1.3,   0x4DFF6A),
    /** Plasma emitter running on lava: short, hot cutting beam that hardly explodes. */
    THERMAL (20,   0.015,     1000,    0.60, 0.25,  2.5,    0.3,  1.2,   0xFFA031),
    /** Runs on RPM instead of FE. Pushes things and breaks glass. */
    SONIC   (24,   0.020,     0,       0.90, 0.35,  0.5,    0.6,  0.5,   0xD8E6F0);

    public final int range;
    public final double lossPerBlock;
    public final int inputRate;
    public final double efficiency;
    public final double startRadius;
    public final double cutting;
    public final double blast;
    public final double damage;
    public final int defaultColor;

    BeamType(int range, double lossPerBlock, int inputRate, double efficiency, double startRadius, double cutting, double blast, double damage, int defaultColor) {
        this.range = range;
        this.lossPerBlock = lossPerBlock;
        this.inputRate = inputRate;
        this.efficiency = efficiency;
        this.startRadius = startRadius;
        this.cutting = cutting;
        this.blast = blast;
        this.damage = damage;
        this.defaultColor = defaultColor;
    }

    /** There is no input limit, but pushing far more than the normal rate wastes more of it as heat. */
    public double efficiencyAt(double input) {
        if (this == SONIC) return efficiency;
        return efficiency - 0.20 * Math.min(1, Math.max(0, input - inputRate) / 40_000.0);
    }
}

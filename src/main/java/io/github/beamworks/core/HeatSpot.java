package io.github.beamworks.core;

/** One world block being cooked by beams. */
public final class HeatSpot {
    private double energy;
    private double plume;
    private long lastTick;
    private long lastHit = Long.MIN_VALUE;

    public HeatSpot(long now) {
        lastTick = now;
    }

    /** FE needed to melt a block of this hardness. Stone is about 9,000 and obsidian 1.2 million. */
    public static double energyToMelt(double hardness) {
        return 4000 * (hardness + 0.5) * (1 + hardness / 10);
    }

    /**
     * Steady beams make vapour that blocks part of the beam. Gaps let the vapour clear,
     * which is why shutters and bursts are useful.
     */
    public double hit(Beam beam, long now) {
        cool(now);
        energy += beam.power() * beam.type().cutting * beam.intensity() * (1 - 0.65 * plume);
        if (lastHit != now) {
            plume += (1 - plume) * 0.2;
            lastHit = now;
        }
        return energy;
    }

    public double cool(long now) {
        long dt = Math.max(0, now - lastTick);
        if (dt > 0) {
            energy *= Math.pow(0.995, dt);
            long gap = lastHit == Long.MIN_VALUE ? dt : Math.max(0, Math.min(dt, now - lastHit - 1));
            plume *= Math.pow(0.6, gap);
            lastTick = now;
        }
        return energy;
    }
}

package io.github.beamworks.core;

/**
 * A beam at one point in space.
 *
 * @param power  energy carried this tick, in FE
 * @param radius current radius in blocks
 * @param slope  radius change per block: negative = converging, positive = spreading
 * @param waist  smallest radius it can be squeezed to before it spreads again
 * @param boost  blast bonus from combining beams that arrive on the same tick, 1 = none
 */
public record Beam(BeamType type, double power, double radius, double slope, double waist, double boost) {
    public static final double NATURAL_SPREAD = 0.0005;

    public static Beam emit(BeamType type, double power) {
        return new Beam(type, power, type.startRadius, NATURAL_SPREAD, type.startRadius, 1);
    }

    public Beam withPower(double newPower) {
        return new Beam(type, newPower, radius, slope, waist, boost);
    }

    /** Travel through open air. Shrinks to the focus point, then spreads out again. */
    public Beam advance(double distance) {
        double p = power * Math.pow(1 - type.lossPerBlock, distance);
        double r = radius + slope * distance;
        if (slope < 0 && r < waist) {
            double past = distance - (radius - waist) / -slope;
            return new Beam(type, p, waist - slope * past, -slope, waist, boost);
        }
        return new Beam(type, p, r, slope, waist, boost);
    }

    /** Blocks until the sharpest point, or -1 when the beam is not converging. */
    public double focusDistance() {
        return slope < 0 ? Math.max(0, (radius - waist) / -slope) : -1;
    }

    /** How well this beam cuts, relative to a plain crystal beam. */
    public double intensity() {
        double f = 0.2 / Math.max(radius, 0.01);
        return Math.min(16, Math.max(0.02, f * f));
    }
}

package io.github.beamworks.core;

/** What each part does to a beam: beam in, change it, beam out, plus some heat. */
public final class Optics {
    /** Widest beam that fits through a part. Anything outside heats the frame. */
    public static final double APERTURE = 0.45;
    public static final int[] FOCAL_LENGTHS = {2, 4, 8, 16, 32};
    /** Most FE per tick an emitter takes from cables. Capacitors are not limited by this. Setting 0 is automatic. */
    public static final int[] INTAKE_LIMITS = {Integer.MAX_VALUE, 10_000, 1_000, 0, Integer.MAX_VALUE};
    /** What an emitter starts at. From there it builds up, so heat has time to reach the cooling. */
    public static final double START_INTAKE = 2_000;
    private static final double MAX_INTAKE = 10_000_000;

    /** Intake builds up by 4% per tick. On automatic it settles where the cooling holds about 70% heat. */
    public static double nextIntake(double intake, double heatRatio, boolean automatic) {
        double change = 1.04;
        if (automatic) {
            if (heatRatio > 0.75) change = 0.9;
            else if (heatRatio > 0.68) change = 0.995;
            else if (heatRatio > 0.55) change = 1.005;
        }
        return Math.max(500, Math.min(MAX_INTAKE, intake * change));
    }
    public static final int[] RELEASE_TICKS = {5, 1, 20};
    /** Share of each turn that the shutter lets the beam through. */
    public static final int[] SHUTTER_OPEN_PERCENT = {50, 25, 10, 75};
    /** At 2.6, a basic gun can just crack stone. TNT is size 4. */
    private static final double BLAST_SCALE = 2.6;
    /** Wasted energy heats emitters by this much extra. */
    public static final double EMITTER_HEAT = 1.5;
    private static final double SHARPNESS_LIMIT = 0.002;

    private Optics() {}

    public record Result(Beam beam, double heat) {}

    /** Cut off whatever is wider than the part. */
    public static Result clip(Beam in) {
        if (in.radius() <= APERTURE) return new Result(in, 0);
        double kept = Math.pow(APERTURE / in.radius(), 2);
        Beam out = new Beam(in.type(), in.power() * kept, APERTURE, in.slope(), Math.min(in.waist(), APERTURE), in.boost());
        return new Result(out, in.power() * (1 - kept));
    }

    /** Glass and mirrors soak up a little. Narrow beams and hot parts soak up more, which can run away. */
    public static Result absorb(Beam in, double fraction, double heatRatio) {
        double narrow = Math.min(4, Math.max(0.5, 0.2 / Math.max(in.radius(), 0.01)));
        double lost = in.power() * Math.min(0.5, fraction * narrow * (1 + Math.max(0, heatRatio)));
        return new Result(in.withPower(in.power() - lost), lost);
    }

    /** Wider beams going into the lens give a sharper focus, so wide lens + focusing lens is a real trick. */
    public static Beam focus(Beam in, double focalLength) {
        return bend(in, in.slope() - in.radius() / focalLength);
    }

    public static Beam widen(Beam in, double focalLength) {
        return bend(in, in.slope() + in.radius() / focalLength);
    }

    private static Beam bend(Beam in, double slope) {
        if (slope >= 0) return new Beam(in.type(), in.power(), in.radius(), slope, in.radius(), in.boost());
        double focusAt = in.radius() / -slope;
        double waist = Math.min(in.radius(), SHARPNESS_LIMIT * focusAt / Math.max(in.radius(), 0.01));
        // Slope is adjusted so the sharpest point lands exactly at the focus distance.
        return new Beam(in.type(), in.power(), in.radius(), -(in.radius() - waist) / focusAt, waist, in.boost());
    }

    /** Power added by an amplifier holding this much FE. It costs FE / 0.8, and the rest is heat. */
    public static double amplifierGain(double beamPower, double storedFe) {
        return Math.min(beamPower * 0.5, storedFe * 0.8);
    }

    /** The wheel has two gaps, so it opens twice per turn. 0 to 1 through one of those half turns. */
    public static double shutterPhase(int setting, double rpm, double time) {
        double phase = time * Math.abs(rpm) / 600 + (setting >= 4 ? 0.5 : 0);
        return phase - Math.floor(phase);
    }

    /** A stopped shutter stays open, or closed if it is set to offset. */
    public static boolean shutterOpen(int setting, double rpm, long time) {
        if (Math.abs(rpm) < 0.5) return setting < 4;
        return shutterPhase(setting, rpm, time) < SHUTTER_OPEN_PERCENT[setting % 4] / 100.0;
    }

    /**
     * Size of the explosion when the front of a beam lands. The target must have been left alone for a moment
     * first, so steady beams explode once and chopped beams explode every pulse. Narrow beams drill instead.
     */
    public static float contactBlast(Beam beam, long gap) {
        return contactBlast(beam, gap, 0, 0);
    }

    /**
     * @param hot     0 to 1, how close the target is to melting from earlier beams. Up to four times the energy
     * @param cracked 0 to 1, how far sonic beams have shaken it loose. Up to twice the energy
     */
    public static float contactBlast(Beam beam, long gap, double hot, double cracked) {
        if (gap < 2 || beam.radius() < 0.1) return 0;
        double charge = Math.min(1, (gap - 1) / 20.0);
        double spread = Math.min(2, beam.radius() / 0.2);
        double energy = beam.power() * beam.type().blast * beam.boost() * spread * charge * (1 + 3 * hot) * (1 + cracked);
        return (float) (BLAST_SCALE * Math.cbrt(energy / 1000));
    }

    /** Beams landing together hit harder, and different types together hit harder still. */
    public static double combineBoost(int beams, int types) {
        return 1 + 0.15 * Math.max(0, beams - 1) + 0.25 * Math.max(0, types - 1);
    }

    /**
     * Share of heat a thermal generator turns back into FE. Hotter is better, so the best machines run close to
     * melting. Always well below what was wasted, so there is no free energy.
     */
    public static double generatorEfficiency(double temperature) {
        return Math.min(0.45, Math.max(0, temperature - 50) / 1500);
    }

    /** Explosion size of a part that fails while storing energy. */
    public static float blastSize(double storedFe) {
        return storedFe < 500 ? 0 : (float) Math.min(16, 1 + 1.6 * Math.cbrt(storedFe / 1000));
    }
}

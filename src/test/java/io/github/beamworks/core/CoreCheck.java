package io.github.beamworks.core;

import java.util.function.LongFunction;

/** Runs without Minecraft: checks the beam rules and prints balance numbers. */
public final class CoreCheck {
    static int failed;

    static void check(String name, boolean ok, String info) {
        System.out.println((ok ? "ok    " : "FAIL  ") + name + "  [" + info + "]");
        if (!ok) failed++;
    }

    static int ticksToMelt(double hardness, LongFunction<Beam> shot) {
        HeatSpot s = new HeatSpot(0);
        for (int t = 0; t < 12000; t++) {
            Beam b = shot.apply(t);
            if (b != null && b.power() > 0 && s.hit(b, t) >= HeatSpot.energyToMelt(hardness)) return t + 1;
        }
        return -1;
    }

    static Beam emit(BeamType t, double fe) { return Beam.emit(t, fe * t.efficiencyAt(fe)); }

    /** Final temperature of a heated part with n fins touching it. */
    static double settle(PartKind k, double heat, int fins) {
        double t = 0; double[] f = new double[fins];
        for (int i = 0; i < 20000; i++) {
            t += heat / k.heatCapacity;
            for (int j = 0; j < fins; j++) {
                double q = Math.max(k.conductivity, PartKind.FINS.conductivity) * (t - f[j]) * 300;
                t -= q / k.heatCapacity; f[j] += q / PartKind.FINS.heatCapacity;
                f[j] -= f[j] * PartKind.FINS.coolingPerFace * 5;
            }
            t -= t * k.coolingPerFace * (5 - fins);
        }
        return t;
    }

    public static void main(String[] a) {
        Beam plain = emit(BeamType.CRYSTAL, 1000);
        Beam f8 = Optics.focus(plain, 8);
        Beam wideThenFocus = Optics.focus(Optics.widen(plain, 2).advance(2), 2);
        check("focus lands at set distance", Math.abs(f8.focusDistance() - 8) < 1.5 && f8.advance(8).radius() < 0.1, "at " + f8.focusDistance() + " r=" + f8.advance(8).radius());
        check("beam spreads again past focus", f8.advance(20).radius() > f8.advance(9).radius(), "r20=" + f8.advance(20).radius());
        check("one long step equals many short ones", Math.abs(f8.advance(20).radius() - step(f8, 20).radius()) < 1e-9, "");
        Beam direct = Optics.focus(plain, 16), pre = Optics.focus(new Beam(plain.type(), plain.power(), 0.4, 0, 0.4, 1), 16);
        check("widening first gives sharper focus", pre.waist() < direct.waist(), pre.waist() + " vs " + direct.waist());

        int stone = ticksToMelt(1.5, t -> plain), stoneF = ticksToMelt(1.5, t -> f8.advance(8));
        int obs = ticksToMelt(50, t -> plain), obsF = ticksToMelt(50, t -> f8.advance(8));
        check("basic gun melts stone", stone > 0, stone + " ticks");
        check("focused gun is faster", stoneF < stone, stoneF + " ticks");
        check("basic gun cannot melt obsidian", obs < 0, "" + obs);
        System.out.println("      focused basic gun on obsidian: " + obsF + " ticks");
        Beam burst = emit(BeamType.CRYSTAL, 21000);
        int bo = ticksToMelt(50, t -> t % 55 < 5 ? burst : null);
        int bof = ticksToMelt(50, t -> t % 55 < 5 ? Optics.focus(burst, 8).advance(8) : null);
        System.out.println("      one capacitor on obsidian: plain " + bo + ", focused " + bof);
        for (int rpm : new int[]{16, 32, 64, 128, 256}) {
            int open = 0, pops = 0; long last = -100; float best = 0;
            Beam strong = plain.withPower(2350);
            for (long t = 0; t < 1200; t++) if (Optics.shutterOpen(0, rpm, t)) {
                open++;
                float b = Optics.contactBlast(strong, t - last - 1);
                if (b >= 0.5F) { pops++; if (t > 100) best = Math.max(best, b); }
                last = t;
            }
            System.out.println("      shutter " + rpm + " RPM: open " + open / 12 + "%, blasts per minute " + pops + ", size " + best);
        }
        check("steady beam explodes only on first contact", Optics.contactBlast(plain, 100) > 0.5 && Optics.contactBlast(plain, 0) == 0, "size " + Optics.contactBlast(plain, 100));
        check("tight focus drills instead of exploding", Optics.contactBlast(f8.advance(8), 100) == 0, "");
        System.out.println("      first hit: capacitor " + Optics.contactBlast(burst, 100) + ", plasma capacitor " + Optics.contactBlast(emit(BeamType.PLASMA, 21000), 100));
        double hot = 300;
        System.out.println("      crystal alone " + settle(PartKind.CRYSTAL_EMITTER, hot, 0) + ", 1 fin " + settle(PartKind.CRYSTAL_EMITTER, hot, 1) + ", 3 fins " + settle(PartKind.CRYSTAL_EMITTER, hot, 3));
        check("basic gun never overheats", settle(PartKind.CRYSTAL_EMITTER, hot, 0) < 900, "");
        check("electric alone survives", settle(PartKind.ELECTRIC_EMITTER, 300, 0) < 900, "");
        double burstHeat = 5 * 21000 * (1 - BeamType.CRYSTAL.efficiencyAt(21000)) / 55;
        for (int f = 0; f < 5; f++) System.out.println("      nonstop sniper, " + f + " fins: " + (int) settle(PartKind.CRYSTAL_EMITTER, burstHeat, f));
        check("nonstop sniper needs cooling", settle(PartKind.CRYSTAL_EMITTER, burstHeat, 0) > 900 && settle(PartKind.CRYSTAL_EMITTER, burstHeat, 4) < 900, "");
        double p = 700; StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 6; i++) { p += Optics.amplifierGain(p, 1600); sb.append((int) p).append(' '); }
        System.out.println("      amplifier chain at 1600 FE/t each: " + sb);
        for (int f = 0; f < 4; f++) System.out.println("      amp at full rate, " + f + " fins: " + (int) settle(PartKind.AMPLIFIER, 320, f));
        for (double pw : new double[]{700, 3000, 6000, 12000}) System.out.println("      lens steady at " + pw + " FE/t: " + (int) lens(pw));
        check("huge steady beams melt one lens", lens(12000) > 600 && lens(700) < 100, "");
        check("clip conserves energy", Math.abs(sum(Optics.clip(new Beam(BeamType.CRYSTAL, 1000, 0.9, 0, 0.9, 1))) - 1000) < 1e-6, "");
        System.out.println(failed == 0 ? "ALL PASSED" : failed + " FAILED");
        if (failed > 0) System.exit(1);
    }

    static double sum(Optics.Result r) { return r.beam().power() + r.heat(); }

    static double lens(double power) {
        double t = 0;
        for (int i = 0; i < 20000 && t < 5000; i++) {
            t += Optics.absorb(Beam.emit(BeamType.CRYSTAL, power), 0.01, t / 600).heat() / 60;
            t -= t * 0.0005 * 4;
        }
        return t;
    }

    static Beam step(Beam b, int n) { for (int i = 0; i < n; i++) b = b.advance(1); return b; }
}

package io.github.beamworks;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Per-world settings, stored in serverconfig/beamworks-server.toml. */
public final class Config {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue BREAK_BLOCKS = B.comment("Can beams melt blocks?").define("breakBlocks", true);
    public static final ModConfigSpec.IntValue MAX_BREAKS = B.comment("Most blocks that beams may melt per tick in each dimension").defineInRange("maxBreaksPerTick", 8, 1, 256);
    public static final ModConfigSpec.BooleanValue EXPLOSIONS = B.comment("Do explosions from failing parts destroy blocks?").define("explosionsBreakBlocks", true);
    public static final ModConfigSpec.BooleanValue CONTACT_BLASTS = B.comment("Do beams explode where their front first lands?").define("contactBlasts", true);
    public static final ModConfigSpec.DoubleValue MAX_BLAST = B.comment("Largest explosion a beam may cause. TNT is 4").defineInRange("maxBlastSize", 16.0, 0.0, 32.0);
    public static final ModConfigSpec.DoubleValue DAMAGE = B.comment("Damage multiplier against mobs and players").defineInRange("damageMultiplier", 1.0, 0.0, 100.0);

    public static final ModConfigSpec SPEC = B.build();

    private Config() {}
}

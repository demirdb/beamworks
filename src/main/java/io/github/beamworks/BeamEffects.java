package io.github.beamworks;

import io.github.beamworks.core.Beam;
import io.github.beamworks.core.BeamType;
import io.github.beamworks.core.HeatSpot;
import io.github.beamworks.core.Optics;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** What beams do to the world: melting blocks, hurting mobs and chaining lightning. */
public final class BeamEffects {
    public static final ResourceKey<DamageType> BEAM_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(Beamworks.ID, "beam"));
    public static final TagKey<Block> CONDUCTIVE = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Beamworks.ID, "conductive"));
    private static final double DAMAGE_PER_FE = 0.0006;
    private static final double ARC_REACH = 5;

    private static final Map<ServerLevel, State> STATES = new WeakHashMap<>();

    private static final class State {
        final Map<BlockPos, HeatSpot> spots = new HashMap<>();
        final Map<LivingEntity, Float> damage = new HashMap<>();
        final Set<LivingEntity> burning = new HashSet<>();
        /** When each beam end last touched something, so only the front of a beam explodes. */
        final Map<BeamEnd, Long> contacts = new HashMap<>();
        int breaks;
        int blasts;
    }

    private record BeamEnd(BlockPos from, Direction dir) {}

    private BeamEffects() {}

    /** Explodes if this beam was not already touching something a moment ago. */
    static void contact(ServerLevel level, BlockPos from, Direction dir, Vec3 point, Beam beam, BlockPos hit) {
        long now = level.getGameTime();
        State state = state(level);
        Long last = state.contacts.put(new BeamEnd(from.immutable(), dir), now);
        long gap = last == null ? 100 : now - last - 1;
        if (!Config.CONTACT_BLASTS.get() || state.blasts >= 6) return;
        double hot = 0, cracked = 0;
        HeatSpot spot = hit == null ? null : state.spots.get(hit);
        if (spot != null) {
            // Blocks already heated or shaken by other beams blow up harder.
            spot.cool(now);
            float hardness = level.getBlockState(hit).getDestroySpeed(level, hit);
            hot = hardness < 0 ? 0 : Math.min(1, spot.progress(hardness));
            cracked = spot.cracked();
        }
        float size = Math.min(Optics.contactBlast(beam, gap, hot, cracked), Config.MAX_BLAST.get().floatValue());
        if (size < 0.5F) return;
        state.blasts++;
        level.explode(null, point.x, point.y, point.z, size,
                Config.EXPLOSIONS.get() ? Level.ExplosionInteraction.BLOCK : Level.ExplosionInteraction.NONE);
    }

    private static State state(ServerLevel level) {
        return STATES.computeIfAbsent(level, l -> new State());
    }

    static void hitEntity(ServerLevel level, LivingEntity target, Beam beam, Vec3 dir) {
        double damage = beam.power() * beam.type().damage * DAMAGE_PER_FE * Math.min(1, 0.5 / beam.radius());
        hurt(level, target, damage);
        if (beam.type() == BeamType.ELECTRIC) {
            arc(level, target.getBoundingBox().getCenter(), target, damage * 0.5);
        } else if (beam.type() == BeamType.SONIC) {
            double push = Math.min(0.4, beam.power() / 8000);
            target.push(dir.x * push, dir.y * push + 0.02, dir.z * push);
            target.hurtMarked = true;
        } else {
            state(level).burning.add(target);
        }
    }

    /** Lightning jumps to up to three nearby bodies. */
    private static void arc(ServerLevel level, Vec3 from, LivingEntity except, double damage) {
        List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, new AABB(from, from).inflate(ARC_REACH),
                e -> e != except && e.isAlive() && !e.isSpectator());
        near.sort((a, b) -> Double.compare(a.distanceToSqr(from), b.distanceToSqr(from)));
        for (LivingEntity target : near.subList(0, Math.min(3, near.size()))) {
            hurt(level, target, damage);
            Vec3 to = target.getBoundingBox().getCenter();
            for (int i = 1; i <= 6; i++) {
                Vec3 p = from.lerp(to, i / 6.0);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 1, 0.1, 0.1, 0.1, 0);
            }
        }
    }

    private static void hurt(ServerLevel level, LivingEntity target, double damage) {
        state(level).damage.merge(target, (float) (damage * Config.DAMAGE.get()), Float::sum);
    }

    static void hitBlock(ServerLevel level, BlockPos pos, BlockState block, Beam beam) {
        Vec3 center = Vec3.atCenterOf(pos);
        if (level.random.nextInt(3) == 0) {
            level.sendParticles(beam.type() == BeamType.ELECTRIC ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.SMOKE,
                    center.x, center.y, center.z, 2, 0.4, 0.4, 0.4, 0.02);
        }
        if (beam.type() == BeamType.ELECTRIC && block.is(CONDUCTIVE)) {
            arc(level, center, null, beam.power() * DAMAGE_PER_FE);
            return; // Metal carries the current away instead of melting.
        }
        float hardness = block.getDestroySpeed(level, pos);
        if (hardness < 0 || !Config.BREAK_BLOCKS.get()) return;

        State state = state(level);
        BlockPos key = pos.immutable();
        HeatSpot spot = state.spots.computeIfAbsent(key, p -> new HeatSpot(level.getGameTime()));
        spot.hit(beam, level.getGameTime());
        if (beam.type() == BeamType.SONIC) spot.shake(beam.power());
        double progress = spot.progress(hardness);
        if (progress < 1) {
            level.destroyBlockProgress(crackId(key), key, (int) (progress * 10));
            return;
        }
        if (state.breaks >= Config.MAX_BREAKS.get()) return;
        state.breaks++;
        state.spots.remove(key);
        level.destroyBlockProgress(crackId(key), key, -1);
        // Ask first, so land-claim mods can refuse.
        BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(level, key, block, FakePlayerFactory.getMinecraft(level));
        if (!NeoForge.EVENT_BUS.post(event).isCanceled()) level.destroyBlock(key, true);
    }

    private static int crackId(BlockPos pos) {
        return pos.hashCode() | 0x40000000;
    }

    static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        State state = STATES.get(level);
        if (state == null) return;
        state.breaks = 0;
        state.blasts = 0;
        long now = level.getGameTime();
        if (now % 5 == 0 && !state.damage.isEmpty()) applyDamage(level, state);
        if (now % 20 == 0) {
            state.contacts.values().removeIf(last -> now - last > 100);
            for (Iterator<Map.Entry<BlockPos, HeatSpot>> it = state.spots.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<BlockPos, HeatSpot> entry = it.next();
                if (entry.getValue().cool(now) < 200 && entry.getValue().cracked() < 0.05) {
                    level.destroyBlockProgress(crackId(entry.getKey()), entry.getKey(), -1);
                    it.remove();
                }
            }
        }
    }

    /** Damage is saved up and dealt four times a second, so armour and hurt sounds behave normally. */
    private static void applyDamage(ServerLevel level, State state) {
        Map<LivingEntity, Float> due = new HashMap<>(state.damage);
        Set<LivingEntity> burning = new HashSet<>(state.burning);
        state.damage.clear();
        state.burning.clear();
        DamageSource source = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(BEAM_DAMAGE));
        due.forEach((target, amount) -> {
            if (!target.isAlive() || target.level() != level || amount <= 0) return;
            target.invulnerableTime = 0;
            target.hurt(source, amount);
            if (burning.contains(target)) target.igniteForSeconds(2);
        });
    }

    static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) STATES.remove(level);
    }
}

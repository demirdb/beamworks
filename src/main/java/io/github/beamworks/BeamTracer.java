package io.github.beamworks;

import io.github.beamworks.block.PartBlockEntity;
import io.github.beamworks.core.Beam;
import io.github.beamworks.core.BeamType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Follows one emitter's beam through parts, air, mobs and blocks for a single tick. */
public final class BeamTracer {
    public static final TagKey<Block> SEE_THROUGH = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Beamworks.ID, "see_through"));
    /** Safety limit on bounces and splits, so mirror loops cannot lag the game. */
    private static final int MAX_LEGS = 48;
    private static final double MIN_POWER = 5;
    /** Numbers stored per drawn piece: start xyz, end xyz, start radius, end radius, colour, brightness. */
    public static final int STRIDE = 10;

    private record Leg(BlockPos from, Direction dir, Beam beam) {}

    private final ServerLevel level;
    private final BlockPos origin;
    private final int color;
    private final long now;
    private final Deque<Leg> queue = new ArrayDeque<>();
    private final List<Integer> path = new ArrayList<>();
    /** First thing outside the machine that the current leg touched. */
    private Vec3 touched;
    private Beam touchedBeam;

    private BeamTracer(ServerLevel level, BlockPos origin, int color) {
        this.level = level;
        this.origin = origin;
        this.color = color;
        this.now = level.getGameTime();
    }

    public int color() {
        return color;
    }

    public static int[] fire(ServerLevel level, PartBlockEntity emitter, Direction dir, Beam beam, int color) {
        BeamTracer tracer = new BeamTracer(level, emitter.getBlockPos(), color);
        tracer.add(emitter.getBlockPos(), dir, beam);
        for (int i = 0; i < MAX_LEGS && !tracer.queue.isEmpty(); i++) {
            tracer.run(tracer.queue.poll());
        }
        return tracer.path.stream().mapToInt(Integer::intValue).toArray();
    }

    public void add(BlockPos from, Direction dir, Beam beam) {
        if (beam.power() >= MIN_POWER) queue.add(new Leg(from.immutable(), dir, beam));
    }

    private void run(Leg leg) {
        int range = leg.beam.type().range;
        double transmission = 1;
        int length = range;
        BlockPos hitPos = null;
        BlockState hitState = null;
        PartBlockEntity hitPart = null;

        for (int i = 1; i <= range; i++) {
            BlockPos pos = leg.from.relative(leg.dir, i);
            if (!level.isInWorldBounds(pos) || !level.isLoaded(pos)) {
                length = i - 1;
                break;
            }
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            if (level.getBlockEntity(pos) instanceof PartBlockEntity part) {
                hitPart = part;
                length = i;
                break;
            }
            if (state.getFluidState().is(FluidTags.WATER)) transmission *= 0.85;
            if (state.getCollisionShape(level, pos).isEmpty()) continue;
            if (state.is(SEE_THROUGH) && leg.beam.type() != BeamType.SONIC) {
                transmission *= 0.98;
                continue;
            }
            hitPos = pos;
            hitState = state;
            length = i;
            break;
        }
        if (length <= 0) return;

        double end = hitPart != null ? length : hitPos != null ? length - 0.5 : length;
        touched = null;
        BlockPos touchedBlock = null;
        transmission *= hitEntities(leg, end);
        draw(leg, end);
        if (touched == null && hitPos != null) {
            // Just in front of the block, so the explosion is not swallowed by it.
            touched = Vec3.atCenterOf(leg.from).add(Vec3.atLowerCornerOf(leg.dir.getNormal()).scale(end - 0.1));
            touchedBlock = hitPos;
            touchedBeam = leg.beam.advance(end).withPower(leg.beam.advance(end).power() * transmission);
        }
        if (touched != null) BeamEffects.contact(level, leg.from, leg.dir, touched, touchedBeam, touchedBlock);

        Beam arriving = leg.beam.advance(end);
        arriving = arriving.withPower(arriving.power() * transmission);
        if (arriving.power() < MIN_POWER) return;
        if (hitPart != null) {
            hitPart.receive(leg.dir, arriving, now, this);
        } else if (hitPos != null) {
            BeamEffects.hitBlock(level, hitPos, hitState, arriving);
        }
    }

    /** Hurts everything along the beam, nearest first. Each body lets half of the beam through. */
    private double hitEntities(Leg leg, double end) {
        Vec3 start = Vec3.atCenterOf(leg.from);
        Vec3 dir = Vec3.atLowerCornerOf(leg.dir.getNormal());
        double widest = Math.max(leg.beam.radius(), leg.beam.advance(end).radius());
        AABB area = new AABB(start, start.add(dir.scale(end))).inflate(Math.min(widest, 4));
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, area, e -> e.isAlive() && !e.isSpectator());
        if (targets.isEmpty()) return 1;
        targets.sort(Comparator.comparingDouble(e -> e.position().subtract(start).dot(dir)));
        double remaining = 1;
        for (LivingEntity target : targets) {
            double distance = Math.max(0, Math.min(end, target.getBoundingBox().getCenter().subtract(start).dot(dir)));
            Beam local = leg.beam.advance(distance);
            // The search box covers the widest point, so check the real width here.
            AABB slice = new AABB(start.add(dir.scale(distance)), start.add(dir.scale(distance))).inflate(local.radius());
            if (!target.getBoundingBox().intersects(slice)) continue;
            if (touched == null) {
                touched = target.getBoundingBox().getCenter();
                touchedBeam = local;
            }
            BeamEffects.hitEntity(level, target, local.withPower(local.power() * remaining), dir);
            remaining *= 0.5;
        }
        return remaining;
    }

    private void draw(Leg leg, double end) {
        double focus = leg.beam.focusDistance();
        if (focus > 0.01 && focus < end) {
            drawPiece(leg, 0, focus);
            drawPiece(leg, focus, end);
        } else {
            drawPiece(leg, 0, end);
        }
    }

    private void drawPiece(Leg leg, double from, double to) {
        for (double at : new double[] {from, to}) {
            path.add(bits(leg.from.getX() - origin.getX() + 0.5 + leg.dir.getStepX() * at));
            path.add(bits(leg.from.getY() - origin.getY() + 0.5 + leg.dir.getStepY() * at));
            path.add(bits(leg.from.getZ() - origin.getZ() + 0.5 + leg.dir.getStepZ() * at));
        }
        path.add(bits(leg.beam.advance(from).radius()));
        path.add(bits(leg.beam.advance(to).radius()));
        path.add(color);
        // Rounded, so tiny power changes do not cause network traffic every tick.
        path.add((int) Math.round(Math.log10(Math.max(10, leg.beam.power())) * 2));
    }

    private static int bits(double value) {
        return Float.floatToIntBits((float) value);
    }
}

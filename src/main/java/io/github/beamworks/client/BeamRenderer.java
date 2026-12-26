package io.github.beamworks.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.beamworks.BeamTracer;
import io.github.beamworks.Beamworks;
import io.github.beamworks.block.AxisPartBlock;
import io.github.beamworks.block.PartBlockEntity;
import io.github.beamworks.core.Optics;
import io.github.beamworks.core.PartKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Draws glowing beams: a white-hot core inside a coloured halo. */
public class BeamRenderer implements BlockEntityRenderer<PartBlockEntity> {
    public static final ModelResourceLocation SHUTTER_BLADE = model("shutter_blade");
    public static final ModelResourceLocation FAN_BLADE = model("fan_blade");
    private static final float FADE_TICKS = 5;

    private static ModelResourceLocation model(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(Beamworks.ID, "block/" + name));
    }

    public BeamRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(PartBlockEntity part, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (part.kind() == PartKind.SHUTTER || part.kind() == PartKind.COOLING_FAN) renderBlade(part, partialTick, pose, buffers, light, overlay);
        int[] path = part.clientPath;
        if (path.length < BeamTracer.STRIDE || part.getLevel() == null) return;
        float time = part.getLevel().getGameTime() + partialTick;
        float strength = 1;
        if (part.clientFadeStart >= 0) {
            strength = 1 - (time - part.clientFadeStart) / FADE_TICKS;
            if (strength <= 0) {
                part.clientPath = new int[0];
                return;
            }
        }
        strength *= 0.9F + 0.1F * (float) Math.sin(time * 1.7F);

        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        Matrix4f matrix = pose.last().pose();
        for (int i = 0; i + BeamTracer.STRIDE <= path.length; i += BeamTracer.STRIDE) {
            Vector3f a = new Vector3f(f(path[i]), f(path[i + 1]), f(path[i + 2]));
            Vector3f b = new Vector3f(f(path[i + 3]), f(path[i + 4]), f(path[i + 5]));
            float ra = Math.max(0.03F, f(path[i + 6])), rb = Math.max(0.03F, f(path[i + 7]));
            int color = path[i + 8];
            float red = (color >> 16 & 255) / 255F, green = (color >> 8 & 255) / 255F, blue = (color & 255) / 255F;
            float bright = Math.min(1, 0.35F + path[i + 9] * 0.06F) * strength;
            tube(out, matrix, a, b, ra, rb, red, green, blue, bright * 0.30F);
            tube(out, matrix, a, b, ra * 0.6F, rb * 0.6F, red, green, blue, bright * 0.55F);
            tube(out, matrix, a, b, ra * 0.25F, rb * 0.25F, 1, 1, 1, bright);
        }
    }

    /** Turns with the real shaft speed. The shutter's gap lines up with when the beam gets through. */
    private static void renderBlade(PartBlockEntity part, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (part.getLevel() == null) return;
        boolean shutter = part.kind() == PartKind.SHUTTER;
        double time = part.getLevel().getGameTime() + (double) partialTick;
        double rpm = part.getSpeed();
        float angle = shutter ? (float) (Optics.shutterPhase(part.setting(), rpm, time) * 180) : (float) (time * rpm * 0.3 % 360);
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        // Blade models are drawn facing north; turn them to match the block.
        Direction face = shutter ? switch (part.getBlockState().getValue(AxisPartBlock.AXIS)) {
            case X -> Direction.EAST;
            case Y -> Direction.UP;
            case Z -> Direction.NORTH;
        } : part.facing();
        switch (face) {
            case SOUTH -> pose.mulPose(Axis.YP.rotationDegrees(180));
            case WEST -> pose.mulPose(Axis.YP.rotationDegrees(90));
            case EAST -> pose.mulPose(Axis.YP.rotationDegrees(-90));
            case UP -> pose.mulPose(Axis.XP.rotationDegrees(90));
            case DOWN -> pose.mulPose(Axis.XP.rotationDegrees(-90));
            default -> { }
        }
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        pose.translate(-0.5, -0.5, -0.5);
        Minecraft mc = Minecraft.getInstance();
        BakedModel blade = mc.getModelManager().getModel(shutter ? SHUTTER_BLADE : FAN_BLADE);
        mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(RenderType.cutout()), null, blade, 1, 1, 1, light, overlay);
        pose.popPose();
    }

    /** A square tube between two points. Every beam runs along one axis, so the sides are easy to find. */
    private static void tube(VertexConsumer out, Matrix4f m, Vector3f a, Vector3f b, float ra, float rb, float r, float g, float bl, float alpha) {
        Vector3f dir = new Vector3f(b).sub(a);
        if (dir.lengthSquared() < 1.0E-6F) return;
        dir.normalize();
        Vector3f u = Math.abs(dir.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f v = new Vector3f(dir).cross(u);
        float[][] corners = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
        for (int i = 0; i < 4; i++) {
            float[] c = corners[i], d = corners[(i + 1) % 4];
            vertex(out, m, a, u, v, c, ra, r, g, bl, alpha);
            vertex(out, m, a, u, v, d, ra, r, g, bl, alpha);
            vertex(out, m, b, u, v, d, rb, r, g, bl, alpha);
            vertex(out, m, b, u, v, c, rb, r, g, bl, alpha);
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f m, Vector3f p, Vector3f u, Vector3f v, float[] corner, float radius, float r, float g, float b, float alpha) {
        float s = corner[0] * radius, t = corner[1] * radius;
        out.addVertex(m, p.x + u.x * s + v.x * t, p.y + u.y * s + v.y * t, p.z + u.z * s + v.z * t).setColor(r, g, b, alpha);
    }

    private static float f(int bits) {
        return Float.intBitsToFloat(bits);
    }

    @Override
    public boolean shouldRenderOffScreen(PartBlockEntity part) {
        return part.kind().isSource();
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(PartBlockEntity part) {
        return part.kind().isSource() ? AABB.INFINITE : new AABB(part.getBlockPos());
    }
}

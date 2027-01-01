package com.gruppa.client;

import com.gruppa.block.GearBlock;
import com.gruppa.block.GearBlockEntity;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Голова прожектора, луч и пятно света. Луч — две вложенные воронки: край гаснет сам, если смотреть на него вскользь. */
final class SpotRenderer implements BlockEntityRenderer<GearBlockEntity> {
    private static final int SIDES = 16;
    private static final float[] SIN = new float[SIDES + 1], COS = new float[SIDES + 1];

    static {
        for (int i = 0; i <= SIDES; i++) {
            SIN[i] = (float) Math.sin(Math.PI * 2 * i / SIDES);
            COS[i] = (float) Math.cos(Math.PI * 2 * i / SIDES);
        }
    }

    /** Свет складывается с тем, что под ним, и ничего собой не загораживает. */
    private static final class Shine extends RenderStateShard {
        static final RenderType TYPE = RenderType.create("gruppa_shine", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 65536, false, false,
            RenderType.CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setTransparencyState(LIGHTNING_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));

        private Shine() { super("", () -> {}, () -> {}); }
    }

    static RenderType shine() { return Shine.TYPE; }

    SpotRenderer(BlockEntityRendererProvider.Context c) {}

    @Override
    public void render(GearBlockEntity e, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        if (e.kind() != GearBlock.SPOT) return;
        Lights.Spot s = Lights.frame(e);
        boolean hung = e.getBlockState().getValue(GearBlock.HANGING);
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-s.yaw));
        pose.pushPose();
        if (hung) pose.mulPose(Axis.ZP.rotationDegrees(180));
        Baked.draw("spot_yoke", pose, buf, light);
        pose.popPose();
        pose.mulPose(Axis.XP.rotationDegrees(s.pitch));
        Baked.draw("spot_head", pose, buf, light);
        float k = Math.min(1, 0.22F + s.power);
        Baked.draw("spot_lens", pose, buf, s.power > 0.08F ? LightTexture.FULL_BRIGHT : light, s.r * k, s.g * k, s.b * k);
        if (s.power > 0.02F) {
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(e.getBlockPos().getCenter());
            Vector3f eye = new Vector3f((float) cam.x, (float) cam.y, (float) cam.z).rotateY(s.yaw * Mth.RAD).rotateX(-s.pitch * Mth.RAD);
            VertexConsumer v = buf.getBuffer(Shine.TYPE);
            cone(v, pose.last(), s, eye, 1, 0.20F);
            cone(v, pose.last(), s, eye, 0.5F, 0.16F);
        }
        pose.popPose();
        if (s.power > 0.02F && s.side != null) pool(buf.getBuffer(Shine.TYPE), pose.last(), s);
        pose.popPose();
    }

    private static final class Mth { static final float RAD = (float) Math.PI / 180; }

    private static float fade(float z) {
        float t = Math.max(0, 1 - z / ((float) Lights.LENGTH + 1.5F));
        return t * t * 0.75F + t * 0.25F;
    }

    private static float wide(float z) { return 0.16F + z * 0.135F; }

    /** Воронка кусками: яркость каждой точки — по тому, насколько прямо на неё смотрят. */
    private static void cone(VertexConsumer v, PoseStack.Pose p, Lights.Spot s, Vector3f eye, float thick, float glow) {
        float z0 = 0.26F, end = Math.max(0.5F, s.length);
        int rings = 3;
        float[] near = ring(s, eye, z0, thick, glow), far;
        float za = z0;
        for (int r = 1; r <= rings; r++) {
            float zb = z0 + (end - z0) * r * r / (rings * rings), ra = wide(za) * thick, rb = wide(zb) * thick;
            far = ring(s, eye, zb, thick, glow);
            for (int i = 0; i < SIDES; i++) {
                int j = i + 1;
                put(v, p, COS[i] * ra, SIN[i] * ra, za, s, near[i]);
                put(v, p, COS[j] * ra, SIN[j] * ra, za, s, near[j]);
                put(v, p, COS[j] * rb, SIN[j] * rb, zb, s, far[j]);
                put(v, p, COS[i] * rb, SIN[i] * rb, zb, s, far[i]);
            }
            near = far;
            za = zb;
        }
    }

    private static float[] ring(Lights.Spot s, Vector3f eye, float z, float thick, float glow) {
        float[] a = new float[SIDES + 1];
        float r = wide(z) * thick, k = glow * s.power * s.seen * fade(z);
        for (int i = 0; i <= SIDES; i++) {
            float dx = eye.x - COS[i] * r, dy = eye.y - SIN[i] * r, dz = eye.z - z, d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float face = Math.abs(COS[i] * dx + SIN[i] * dy) / Math.max(0.01F, d);
            a[i] = k * face * face * Math.min(1, d / 1.5F);                 // вплотную к глазам луч не слепит
        }
        return a;
    }

    private static void put(VertexConsumer v, PoseStack.Pose p, float x, float y, float z, Lights.Spot s, float a) { v.addVertex(p, x, y, z).setColor(s.r, s.g, s.b, Math.min(1, a)); }

    /** Пятно там, куда луч упёрся. */
    private static void pool(VertexConsumer v, PoseStack.Pose p, Lights.Spot s) {
        Vec3 d = s.dir();
        Direction n = s.side;
        Vector3f c = new Vector3f((float) d.x, (float) d.y, (float) d.z).mul(s.length).add(n.step().mul(0.02F));
        Vector3f a = n.getAxis() == Direction.Axis.Y ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), b = n.step().cross(a);
        float r = wide(s.length), k = 0.42F * s.power * (0.3F + 0.7F * s.seen) * (0.35F + 0.65F * fade(s.length));
        for (int i = 0; i < SIDES; i++) for (int q = 0; q < 2; q++) {
            float in = r * (q == 0 ? 0 : 0.62F), out = r * (q == 0 ? 0.62F : 1.15F), ka = q == 0 ? k : k * 0.72F, kb = q == 0 ? k * 0.72F : 0;
            spot(v, p, c, a, b, i, in, s, ka);
            spot(v, p, c, a, b, i + 1, in, s, ka);
            spot(v, p, c, a, b, i + 1, out, s, kb);
            spot(v, p, c, a, b, i, out, s, kb);
        }
    }

    private static void spot(VertexConsumer v, PoseStack.Pose p, Vector3f c, Vector3f a, Vector3f b, int i, float r, Lights.Spot s, float k) {
        put(v, p, c.x + (a.x * COS[i] + b.x * SIN[i]) * r, c.y + (a.y * COS[i] + b.y * SIN[i]) * r, c.z + (a.z * COS[i] + b.z * SIN[i]) * r, s, k);
    }

    @Override public boolean shouldRenderOffScreen(GearBlockEntity e) { return true; }
    @Override public int getViewDistance() { return 80; }
    @Override public AABB getRenderBoundingBox(GearBlockEntity e) { return e.show instanceof Lights.Spot s && s.power > 0.02F ? new AABB(e.getBlockPos()).inflate(Lights.LENGTH) : new AABB(e.getBlockPos()).inflate(0.5); }
}

package com.mycloset.client;

import com.mycloset.MyCloset;
import com.mycloset.block.MirrorBlockEntity;
import com.mycloset.block.WideBlock;
import com.mycloset.net.Net;
import com.mycloset.wear.Cloth;
import com.mycloset.wear.Outfit;
import com.mycloset.wear.Shops;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

/**
 * Настоящее отражение: перед кадром игроки у зеркала рисуются в отдельную картинку глазами, стоящими за стеклом.
 * Картинка одна на игру — для ближайшего зеркала, остальные зеркала ничего не стоят.
 */
final class Reflection {
    static final ResourceLocation ID = MyCloset.id("dynamic/mirror");
    private static final int SIZE = 640;
    static MirrorBlockEntity active;
    static double dist = 99;
    /** Какой наряд посередине: 0 — своё, дальше комплекты по порядку. */
    static int pick;
    private static boolean broken;
    private static float slide;
    private static long last;
    private static TextureTarget target;

    static boolean ready() { return target != null; }

    /** Нажали на соседнее отражение: оно едет на середину. */
    static void go(int to) {
        int n = Cloth.SETS.length + 1;
        slide += Math.floorMod(to - pick, n) == 1 ? 1 : -1;
        pick = to;
    }

    /** Наряд поменялся не здесь (вешалка, продавщица) — встаём на него же. */
    static void changed(Net.Wear v) {
        int s = -1;
        for (int k = 0; k < Cloth.KINDS; k++) {
            Cloth c = Cloth.of(Outfit.seen(v.worn(), v.trial(), k));
            if (v.trial()[k] < 0 && v.trial()[k] != Outfit.NONE) return;
            s = c == null ? -2 : s == -1 || s == c.set() ? c.set() : -2;
        }
        boolean trying = v.trial()[0] != Outfit.NONE || v.trial()[1] != Outfit.NONE || v.trial()[2] != Outfit.NONE;
        if (!trying) {
            if (pick > 0 && v.worn()[0] == (pick - 1) * 3 && v.worn()[1] == (pick - 1) * 3 + 1 && v.worn()[2] == (pick - 1) * 3 + 2) return;   // купили то, что было на примерке
            pick = 0;
        } else if (s >= 0) pick = s + 1;
    }

    private static int[] set(int i, Net.Wear v) {
        int back = v == null ? -1 : Outfit.seen(v.worn(), v.trial(), Cloth.BACK);
        if (i > 0) return new int[]{(i - 1) * 3, (i - 1) * 3 + 1, (i - 1) * 3 + 2, back};
        return v == null ? new int[]{-1, -1, -1, back} : new int[]{v.hood() ? v.worn()[0] : -1, v.worn()[1], v.worn()[2], back};
    }

    static void frame(float pt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        MirrorBlockEntity m = active;
        if (m == null || me == null || m.isRemoved() || m.getLevel() != mc.level || m.wake < 0.3F || mc.noRender) {
            if (m != null && (m.isRemoved() || m.getLevel() != mc.level)) active = null;
            return;
        }
        EntityRenderDispatcher dis = mc.getEntityRenderDispatcher();
        if (broken || dis.camera == null || !mc.gameRenderer.getMainCamera().isInitialized()) return;   // самый первый кадр в мире: камеры ещё нет
        long t = Util.getMillis();
        float dt = Math.min(0.1F, (t - last) / 1000F);
        last = t;
        slide *= (float) Math.exp(-dt * 8);
        if (Math.abs(slide) < 0.004F) slide = 0;

        var state = m.getBlockState();
        Vec3 eye = WideBlock.local(state, m.getBlockPos(), mc.options.getCameraType() == CameraType.FIRST_PERSON ? me.getEyePosition(pt) : ClientHooks.eye());
        double d = eye.z - MirrorRenderer.GZ;
        if (d < 0.12) return;
        if (target == null) {
            target = new TextureTarget(SIZE, SIZE, true, Minecraft.ON_OSX);
            target.setFilterMode(GL11.GL_LINEAR);
            mc.getTextureManager().register(ID, new Texture());
        }
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        buf.endBatch();
        target.setClearColor(0.62F, 0.70F, 0.71F, 0);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        Matrix4f proj = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sort = RenderSystem.getVertexSorting();
        // глаз за стеклом смотрит в комнату; ближняя плоскость — само стекло, поэтому лишнего не видно
        float n = (float) d, l = (float) (-MirrorRenderer.GW + eye.x), r = (float) (MirrorRenderer.GW + eye.x), b = (float) (MirrorRenderer.G0 - eye.y), top = (float) (MirrorRenderer.G1 - eye.y);
        RenderSystem.setProjectionMatrix(new Matrix4f().setFrustum(l, r, b, top, n, n + 14), VertexSorting.DISTANCE_TO_ORIGIN);
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        float yaw = state.getValue(WideBlock.FACING).toYRot();
        // оси мебели -> глаз за стеклом (на d позади него)
        mv.identity().scale(-1, 1, -1).translate((float) -eye.x, (float) -eye.y, (float) (d - MirrorRenderer.GZ)).rotateY(yaw * Mth.DEG_TO_RAD);
        RenderSystem.applyModelViewMatrix();
        Lighting.setupLevel();

        Vec3 o = WideBlock.world(state, m.getBlockPos(), 0, 0, 0);
        boolean shop = Shops.near(mc.level, m.getBlockPos()) != null, shadow = mc.options.entityShadows().get();
        dis.setRenderShadow(false);
        try {
            Net.Wear v = ClientOutfits.mine();
            int count = Cloth.SETS.length + 1;
            Vec3 side = WideBlock.world(state, m.getBlockPos(), 1, 0, 0).subtract(o);
            Vec3 deep = WideBlock.world(state, m.getBlockPos(), 0, 0, 1).subtract(o);
            floor(buf, side, deep);
            buf.endBatch();
            glow = Math.round(13 * m.wake);
            for (int k = shop ? -2 : 0; k <= (shop ? 2 : 0); k++) {
                float x = k + slide;
                if (Math.abs(x) > 1.7F) continue;
                float far = Math.min(1, Math.abs(x)), g = 1 - 0.20F * far;
                if (k != 0) ClientOutfits.force = set(Math.floorMod(pick + k, count), v);
                shade(buf, me, o, side.scale(x * 1.32), side, deep, pt);
                buf.endBatch();
                RenderSystem.setShaderColor(g * 0.95F, g * 0.98F, g, 1);
                draw(dis, me, o, side.scale(x * 1.32), pt, buf);
                buf.endBatch();
                ClientOutfits.force = null;
            }
            RenderSystem.setShaderColor(0.95F, 0.98F, 1, 1);
            int others = 0;
            for (AbstractClientPlayer p : mc.level.players()) {              // друзья рядом тоже видны
                if (p == me || p.isSpectator() || others >= 4) continue;
                Vec3 q = WideBlock.local(state, m.getBlockPos(), p.position());
                if (q.z < 0 || q.z > 6 || Math.abs(q.x) > 4) continue;
                others++;
                shade(buf, p, o, Vec3.ZERO, side, deep, pt);
                draw(dis, p, o, Vec3.ZERO, pt, buf);
            }
            buf.endBatch();
        } catch (RuntimeException e) {                                       // чужой мод не смог нарисовать игрока вне мира: зеркало просто станет обычным стеклом
            broken = true;
            org.slf4j.LoggerFactory.getLogger("my_closet").error("Mirror reflection turned off", e);
        } finally {
            ClientOutfits.force = null;
            RenderSystem.setShaderColor(1, 1, 1, 1);
            dis.setRenderShadow(shadow);
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(proj, sort);
            mc.getMainRenderTarget().bindWrite(true);
        }
    }

    private static void draw(EntityRenderDispatcher dis, AbstractClientPlayer p, Vec3 o, Vec3 off, float pt, MultiBufferSource buf) {
        double x = Mth.lerp(pt, p.xOld, p.getX()) - o.x + off.x, y = Mth.lerp(pt, p.yOld, p.getY()) - o.y, z = Mth.lerp(pt, p.zOld, p.getZ()) - o.z + off.z;
        dis.render(p, x, y, z, Mth.lerp(pt, p.yRotO, p.getYRot()), pt, new PoseStack(), buf, light(dis.getPackedLightCoords(p, pt)));
    }

    /** Лампочки зеркала освещают того, кто перед ним. */
    private static int glow;
    private static int light(int l) { return LightTexture.pack(Math.max(glow, LightTexture.block(l)), LightTexture.sky(l)); }

    /** Пол за стеклом: светлее у зеркала и растворяется вдали, чтобы отражения не висели в пустоте. */
    private static void floor(MultiBufferSource buf, Vec3 side, Vec3 deep) {
        VertexConsumer vc = buf.getBuffer(RenderType.debugQuads());
        float[] z = {-0.5F, 1.5F, 3.5F, 7F}, a = {0.85F, 0.75F, 0.45F, 0};
        for (int i = 0; i < 3; i++) {
            point(vc, side, deep, -7, z[i], 0, a[i], 0.50F);
            point(vc, side, deep, -7, z[i + 1], 0, a[i + 1], 0.50F);
            point(vc, side, deep, 7, z[i + 1], 0, a[i + 1], 0.50F);
            point(vc, side, deep, 7, z[i], 0, a[i], 0.50F);
        }
    }

    /** Мягкая тень под ногами. */
    private static void shade(MultiBufferSource buf, AbstractClientPlayer p, Vec3 o, Vec3 off, Vec3 side, Vec3 deep, float pt) {
        Vec3 c = p.getPosition(pt).subtract(o).add(off);
        if (c.y > 1.5) return;
        VertexConsumer vc = buf.getBuffer(RenderType.debugQuads());
        for (int i = 0; i < 8; i += 2) for (int k = 0; k < 4; k++) {         // восьмиугольник веером, к краю прозрачный
            float an = (i + k - 1) * Mth.PI / 4, r = k == 0 ? 0 : 0.46F;
            Vec3 v = new Vec3(c.x, 0.01, c.z).add(side.scale(Mth.cos(an) * r)).add(deep.scale(Mth.sin(an) * r));
            vc.addVertex((float) v.x, (float) v.y, (float) v.z).setColor(0.12F, 0.14F, 0.16F, k == 0 ? 0.55F : 0.02F);
        }
    }

    private static void point(VertexConsumer vc, Vec3 side, Vec3 deep, float x, float z, float y, float a, float g) { vc.addVertex((float) (side.x * x + deep.x * z), y, (float) (side.z * x + deep.z * z)).setColor(g, g * 1.06F, g * 1.05F, a); }

    private static final class Texture extends AbstractTexture {
        @Override public void load(ResourceManager manager) {}
        @Override public int getId() { return target.getColorTextureId(); }
        @Override public void releaseId() {}
        @Override public void setFilter(boolean blur, boolean mipmap) { super.setFilter(true, false); }
    }

    private Reflection() {}
}

package com.garderob.client;

import com.garderob.Garderob;
import com.garderob.block.MirrorBlockEntity;
import com.garderob.block.WideBlock;
import com.garderob.net.Net;
import com.garderob.wear.Cloth;
import com.garderob.wear.Outfit;
import com.garderob.wear.Shops;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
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
    static final ResourceLocation ID = Garderob.id("dynamic/mirror");
    private static final int SIZE = 640;
    static MirrorBlockEntity active;
    static double dist = 99;
    /** Какой наряд посередине: 0 — своё, дальше комплекты по порядку. */
    static int pick;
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
        if (i > 0) return new int[]{(i - 1) * 3, (i - 1) * 3 + 1, (i - 1) * 3 + 2};
        return v == null ? new int[]{-1, -1, -1} : new int[]{v.hood() ? v.worn()[0] : -1, v.worn()[1], v.worn()[2]};
    }

    static void frame(float pt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        MirrorBlockEntity m = active;
        if (m == null || me == null || m.isRemoved() || m.getLevel() != mc.level || m.wake < 0.3F || mc.noRender) {
            if (m != null && (m.isRemoved() || m.getLevel() != mc.level)) active = null;
            return;
        }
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

        EntityRenderDispatcher dis = mc.getEntityRenderDispatcher();
        Vec3 o = WideBlock.world(state, m.getBlockPos(), 0, 0, 0);
        boolean shop = Shops.near(mc.level, m.getBlockPos()) != null, shadow = mc.options.entityShadows().get();
        dis.setRenderShadow(false);
        try {
            Net.Wear v = ClientOutfits.mine();
            int count = Cloth.SETS.length + 1;
            Vec3 side = WideBlock.world(state, m.getBlockPos(), 1, 0, 0).subtract(o);
            for (int k = shop ? -2 : 0; k <= (shop ? 2 : 0); k++) {
                float x = k + slide;
                if (Math.abs(x) > 1.7F) continue;
                float far = Math.min(1, Math.abs(x)), g = 1 - 0.20F * far;
                if (k != 0) ClientOutfits.force = set(Math.floorMod(pick + k, count), v);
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
                draw(dis, p, o, Vec3.ZERO, pt, buf);
            }
            buf.endBatch();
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
        dis.render(p, x, y, z, Mth.lerp(pt, p.yRotO, p.getYRot()), pt, new PoseStack(), buf, dis.getPackedLightCoords(p, pt));
    }

    private static final class Texture extends AbstractTexture {
        @Override public void load(ResourceManager manager) {}
        @Override public int getId() { return target.getColorTextureId(); }
        @Override public void releaseId() {}
        @Override public void setFilter(boolean blur, boolean mipmap) { super.setFilter(true, false); }
    }

    private Reflection() {}
}

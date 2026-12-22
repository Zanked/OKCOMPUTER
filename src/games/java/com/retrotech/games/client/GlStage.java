package com.retrotech.games.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.retrotech.client.os.GlLayer;
import com.retrotech.client.os.SpriteBatch;
import com.retrotech.games.RetroGames;
import com.retrotech.games.engine.Air;
import com.retrotech.games.engine.Art;
import com.retrotech.games.engine.Cam;
import com.retrotech.games.engine.Model;
import com.retrotech.games.engine.Spr;
import com.retrotech.games.engine.Stage;
import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.system.MemoryUtil;

/**
 * Рисует игру видеокартой. Вся модель один раз лежит в её памяти; деталь — это только матрица и «нарисуй кусок буфера»,
 * поэтому кадр стоит меньше сотни лёгких вызовов. Сцена рисуется в свой экранчик 480x320 (пиксели — как на концепте) и
 * кладётся на монитор одной картинкой, интерфейс поверх — одним пакетом спрайтов. У гонок есть вторая модель — местность
 * трассы со своей картинкой; она меняется вместе с трассой.
 */
final class GlStage implements Stage {
    static final ResourceLocation UI = RetroGames.id("textures/ui.png");
    /** Экранчик один на все запуски: буфер кадра заново не создаём. */
    private static final GlLayer LAYER = new GlLayer(Cam.W, Cam.H);

    /** Модель, лежащая в памяти видеокарты, и её картинка. */
    private static final class Mesh {
        final Model model;
        final ResourceLocation sheet;
        private int vao, vbo;

        Mesh(Model model, ResourceLocation sheet) {
            this.model = model;
            this.sheet = sheet;
            ByteBuffer b = MemoryUtil.memAlloc(model.data.length * 4);
            try {
                b.asFloatBuffer().put(model.data);
                vao = GlStateManager._glGenVertexArrays();
                vbo = GlStateManager._glGenBuffers();
                BufferUploader.invalidate();
                GlStateManager._glBindVertexArray(vao);
                GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
                GlStateManager._glBufferData(GL15.GL_ARRAY_BUFFER, b, GL15.GL_STATIC_DRAW);
                DefaultVertexFormat.POSITION_TEX.setupBufferState();
                GlStateManager._glBindVertexArray(0);
                GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
            } finally {
                MemoryUtil.memFree(b);
            }
        }

        int texture() {
            return Minecraft.getInstance().getTextureManager().getTexture(sheet).getId();
        }

        void free() {
            if (vao != 0) GlStateManager._glDeleteVertexArrays(vao);
            if (vbo != 0) GlStateManager._glDeleteBuffers(vbo);
            vao = vbo = 0;
        }
    }

    private final Mesh own;
    private Mesh land;
    /** Сейчас рисуем местность, а не свою модель. */
    private boolean outside;
    private final ByteBufferBuilder bytes = new ByteBufferBuilder(1 << 15);
    private GuiGraphics out, in;
    private final Matrix4f view = new Matrix4f(), part = new Matrix4f(), both = new Matrix4f();
    private final Matrix4f proj = new Matrix4f();
    private final float[] v = new float[16];
    private ShaderInstance shader;
    /** Шейдер с туманом и изгибом мира: обычный рисует без них. */
    static ShaderInstance road;
    private Air air;
    private float fog = 1, unit = Cam.F, midX = Cam.W / 2F, midY = Cam.H / 2F;
    private boolean bend = true;
    private boolean open, blending, depthWas, cullWas;
    private BufferBuilder quads;

    GlStage(Model model, ResourceLocation scene) {
        var tm = Minecraft.getInstance().getTextureManager();
        tm.getTexture(scene);                                   // уже прочитаны заранее — здесь только на случай, если нет
        tm.getTexture(UI);
        own = new Mesh(model, scene);
    }

    @Override
    public void land(Model m, String sheet) {
        if (land != null && land.model == m) return;
        if (land != null) land.free();
        land = m == null ? null : new Mesh(m, RetroGames.id("textures/" + sheet + ".png"));
    }

    /** Куда рисовать этот кадр. */
    void target(GuiGraphics g) {
        out = g;
    }

    void close() {
        own.free();
        if (land != null) land.free();
        land = null;
        bytes.close();
    }

    // ------------------------------------------------------------------ сцена
    @Override
    public void begin(Cam cam) {
        in = LAYER.begin();
        open = true;
        depthWas = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        cullWas = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        shoot(cam);
    }

    /** Навести камеру: всё, что рисуется дальше, — её глазами и в её части экранчика. */
    private void shoot(Cam cam) {
        view.set(cam.view(v));
        proj.setPerspective((float) Math.toRadians(cam.fov), (float) cam.vw / cam.vh, Cam.NEAR, cam.far * cam.deep);
        unit = cam.f;
        midX = cam.vx + cam.vw / 2F;
        midY = cam.vy + cam.vh / 2F;
        RenderSystem.viewport(cam.vx, Cam.H - cam.vy - cam.vh, cam.vw, cam.vh);
        air = road == null ? null : cam.air;
        fog = 1;
        bend = true;
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShaderTexture(0, own.sheet);
        blending = false;
        shader = air != null ? road : GameRenderer.getPositionTexShader();
        shader.setDefaultUniforms(VertexFormat.Mode.TRIANGLES, view, proj, Minecraft.getInstance().getWindow());
        if (shader.PROJECTION_MATRIX != null) shader.PROJECTION_MATRIX.set(proj);
        if (air != null) {
            shader.safeGetUniform("AirColor").set((air.color >> 16 & 255) / 255F, (air.color >> 8 & 255) / 255F, (air.color & 255) / 255F, air.max);
            shader.safeGetUniform("AirFog").set(air.near, air.far, fog);
            shader.safeGetUniform("Bend").set(air.bendX, air.bendY);
        }
        shader.apply();
        BufferUploader.invalidate();
        GlStateManager._glBindVertexArray(own.vao);
        outside = false;
    }

    @Override
    public void again(Cam cam) {
        flush();
        shoot(cam);
    }

    @Override
    public void air(float k, boolean on) {
        if (air == null || shader == null) return;
        if (k != fog) {
            fog = k;
            Uniform u = shader.getUniform("AirFog");
            if (u != null) {
                u.set(air.near, air.far, fog);
                u.upload();
            }
        }
        if (on != bend) {
            bend = on;
            Uniform u = shader.getUniform("Bend");
            if (u != null) {
                u.set(on ? air.bendX : 0, on ? air.bendY : 0);
                u.upload();
            }
        }
    }

    @Override
    public void part(int id, float[] m, int color, boolean blend) {
        draw(id, blend, m, color, blend);
    }

    @Override
    public void ghost(int id, float[] m, int color) {
        draw(id, false, m, color, true);
    }

    /** Половина детали (clear — полупрозрачная); blend — смешивать ли её с тем, что уже нарисовано. */
    private void draw(int id, boolean clear, float[] m, int color, boolean blend) {
        boolean far = id >= LAND;
        Mesh mesh = far ? land : own;
        if (shader == null || mesh == null) return;
        int k = (far ? id - LAND : id) * 2 + (clear ? 1 : 0), n = mesh.model.count[k];
        if (n == 0) return;
        if (far != outside) {
            outside = far;
            GlStateManager._glBindVertexArray(mesh.vao);
            int unitWas = GlStateManager._getActiveTexture();
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(mesh.texture());
            GlStateManager._activeTexture(unitWas);
        }
        if (blend != blending) {
            blending = blend;
            RenderSystem.depthMask(!blend);
            if (blend) blend();
            else RenderSystem.disableBlend();
        }
        view.mul(part.set(m), both);
        if (shader.MODEL_VIEW_MATRIX != null) {
            shader.MODEL_VIEW_MATRIX.set(both);
            shader.MODEL_VIEW_MATRIX.upload();
        }
        if (shader.COLOR_MODULATOR != null) {
            shader.COLOR_MODULATOR.set((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, (color >>> 24) / 255F);
            shader.COLOR_MODULATOR.upload();
        }
        GL11.glDrawArrays(GL11.GL_TRIANGLES, mesh.model.first[k], n);
    }

    private static void blend() {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    /** Модель нарисована: вернуть шейдер в исходное состояние, дальше обычные четырёхугольники. */
    private BufferBuilder quads() {
        if (shader != null) {
            if (shader.COLOR_MODULATOR != null) {
                shader.COLOR_MODULATOR.set(1F, 1F, 1F, 1F);
                shader.COLOR_MODULATOR.upload();
            }
            shader.clear();
            shader = null;
            GlStateManager._glBindVertexArray(0);
            BufferUploader.invalidate();
        }
        if (quads == null) quads = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        return quads;
    }

    private static void corner(BufferBuilder b, float x, float y, float z, float u, float w, int color) {
        b.addVertex(x, y, z).setUv(u / Art.W, w / Art.H).setColor(color);
    }

    @Override
    public void quad(float[] p, Spr s, int color) {
        BufferBuilder b = quads();
        for (int i = 0; i < 4; i++) {
            int k = i == 0 ? 0 : 4 - i;                          // обход: лево-верх, лево-низ, право-низ, право-верх
            float x = p[k * 3], y = p[k * 3 + 1], z = p[k * 3 + 2];
            float vx = view.m00() * x + view.m10() * y + view.m20() * z + view.m30(), vy = view.m01() * x + view.m11() * y + view.m21() * z + view.m31(),
                    vz = view.m02() * x + view.m12() * y + view.m22() * z + view.m32();
            if (air != null) {
                vx += air.bendX * vz * vz;
                vy -= air.bendY * vz * vz;
            }
            corner(b, vx, vy, vz, s.u() + (k == 1 || k == 2 ? s.w() : 0), s.v() + (k >= 2 ? s.h() : 0), color);
        }
    }

    @Override
    public void spark(float x, float y, float w, float h, float depth, Spr s, int color) {
        BufferBuilder b = quads();
        float k = depth / unit, x0 = (x - midX) * k, x1 = (x + w - midX) * k, y0 = (midY - y) * k, y1 = (midY - y - h) * k;
        corner(b, x0, y0, -depth, s.u(), s.v(), color);
        corner(b, x0, y1, -depth, s.u(), s.v() + s.h(), color);
        corner(b, x1, y1, -depth, s.u() + s.w(), s.v() + s.h(), color);
        corner(b, x1, y0, -depth, s.u() + s.w(), s.v(), color);
    }

    /** Нарисовать накопленные картинки: следы, искры, брызги. */
    private void flush() {
        MeshData mesh = quads().build();
        quads = null;
        if (mesh == null) return;
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity();
        RenderSystem.applyModelViewMatrix();
        Matrix4f was = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(proj, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.depthMask(false);
        blend();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, UI);
        BufferUploader.drawWithShader(mesh);
        RenderSystem.setProjectionMatrix(was, sorting);
        mv.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    @Override
    public void end() {
        flush();
        restore();
        LAYER.draw(out, 0, 0, Cam.W, Cam.H, 0, 0, Cam.W, Cam.H, 1);
    }

    private void restore() {
        RenderSystem.viewport(0, 0, Cam.W, Cam.H);
        RenderSystem.depthMask(true);
        if (!depthWas) RenderSystem.disableDepthTest();
        if (cullWas) RenderSystem.enableCull();
        blend();
        LAYER.end(in);
        open = false;
    }

    /** Игра упала посреди кадра: вернуть всё, как было, чтобы ОС рисовала дальше. */
    void abort() {
        if (!open) return;
        quads();
        quads = null;
        restore();
    }

    // ------------------------------------------------------------------ интерфейс
    @Override
    public void glyph(int u, int w, int uw, int vh, float x, float y, float dw, float dh, int color) {
        SpriteBatch.add(out, UI, Art.W, Art.H, x, y, dw, dh, u, w, uw, vh, color);
    }
}

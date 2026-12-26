package com.retrotech.horror.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.retrotech.client.os.GlLayer;
import com.retrotech.horror.HorrorMod;
import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

/**
 * Рисует дом видеокартой. Весь дом лежит в её памяти одним куском, свет запечён, поэтому кадр — это несколько десятков
 * «нарисуй деталь» с разными цветами ламп. Рисуем в экранчик 480x320 (крупные пиксели — так задумано) и кладём на монитор.
 */
final class Scene {
    static final int W = 480, H = 320, CW = 120, CH = 104;
    static final ResourceLocation COLOR = HorrorMod.id("textures/house/color.png"), LIGHT = HorrorMod.id("textures/house/light.png");
    /** Экранчики одни на все запуски. */
    private static final GlLayer LAYER = new GlLayer(W, H), CAMERA = new GlLayer(CW, CH);
    static ShaderInstance shader;

    final House house;
    private int vao, vbo;

    /** Лампы: цвет уже умножен на яркость. */
    final float[] moon = new float[3], near = new float[3], far = new float[3], kitchen = new float[3], fridge = new float[3], study = new float[3], crt = new float[3], bed = new float[3], night = new float[3],
            l1 = new float[3], l2 = new float[3], l3 = new float[3];
    /** Туман: цвет и густота; яркость плёнки и зерно. */
    final float[] fog = new float[4];
    float bright = 2.2F, grain = 0.05F;
    /** Что на мониторе в кабинете: картинка (null — выключен) и её яркость. */
    ResourceLocation screen;
    float screenGlow = 1;

    /** Он: где стоит, куда смотрит, наклон головы, шаг; light — насколько виден скин (0 — чёрный силуэт). */
    static final class Man {
        boolean on;
        float x, z, yaw, tilt, nod, walk, light, fade = 1, sit;
        ResourceLocation skin;
        boolean slim, face;
    }

    final Man man = new Man(), second = new Man();
    private final Matrix4f view = new Matrix4f(), proj = new Matrix4f(), mv = new Matrix4f(), base = new Matrix4f();
    private int bound;
    private float time;
    private boolean depthWas, cullWas;
    private GuiGraphics in;
    private GlLayer open;

    Scene(House house) {
        this.house = house;
        var tm = Minecraft.getInstance().getTextureManager();
        AbstractTexture color = tm.getTexture(COLOR), light = tm.getTexture(LIGHT);
        color.bind();                                            // вдали берём уменьшенный рисунок, иначе плитка рябит
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 1);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LOD, 1);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST_MIPMAP_LINEAR);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        light.bind();
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        ByteBuffer b = MemoryUtil.memAlloc(house.data.length * 4);
        try {
            b.asFloatBuffer().put(house.data);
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

    void close() {
        if (vao != 0) GlStateManager._glDeleteVertexArrays(vao);
        if (vbo != 0) GlStateManager._glDeleteBuffers(vbo);
        vao = vbo = 0;
        var tm = Minecraft.getInstance().getTextureManager();        // большие картинки нужны только во время игры
        tm.release(COLOR);
        tm.release(LIGHT);
    }

    static boolean ready() {
        return shader != null;
    }

    static ResourceLocation cameraPicture() {
        CAMERA.prepare();
        return CAMERA.texture();
    }

    /** Кадр глазами игрока; кладётся на монитор в g. */
    void draw(GuiGraphics g, float x, float y, float z, float yaw, float pitch, float roll, float fov, float time) {
        shoot(LAYER, W, H, x, y, z, yaw, pitch, roll, fov, time);
        LAYER.draw(g, 0, 0, W, H, 0, 0, W, H, 1);
    }

    /** Кадр камеры наблюдения: картинка для монитора в кабинете. */
    void film(float x, float y, float z, float yaw, float pitch, float fov, float time) {
        float was = bright, grainWas = grain;
        bright *= 2.4F;
        grain = 0.16F;
        flip = true;                                             // у картинки из видеопамяти строки идут снизу вверх
        try {
            shoot(CAMERA, CW, CH, x, y, z, yaw, pitch, 0, fov, time);
        } finally {
            flip = false;
            bright = was;
            grain = grainWas;
        }
    }

    private void shoot(GlLayer layer, int w, int h, float x, float y, float z, float yaw, float pitch, float roll, float fov, float now) {
        if (shader == null || vao == 0) return;
        time = now;
        room = x > 10 ? House.LONG : x < -0.97F ? z > -4.55F ? House.KITCHEN : House.BEDROOM : House.HALL;
        in = layer.begin();
        open = layer;
        try {
            begin(w, h, fov);
            // отражение в плитке: тот же дом вверх ногами, поверх него — полупрозрачный пол
            view.identity().rotateZ(roll).rotateX(-pitch).rotateY(-yaw).translate(-x, -y, -z);
            base.set(view).scale(1, -1, 1);
            boolean tiles = y > 0.1F;
            if (tiles) {
                front(true);
                all(true);
                front(false);
                RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
            }
            base.set(view);
            all(false);
        } finally {
            end();
        }
    }

    private void begin(int w, int h, float fov) {
        depthWas = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        cullWas = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        RenderSystem.viewport(0, 0, w, h);
        RenderSystem.enableCull();                                // изнанку стен не рисуем: сквозь неё смотрят окна
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        proj.setPerspective((float) Math.toRadians(fov), (float) w / h, 0.04F, 60F);
        if (flip) proj.scaleLocal(1, -1, 1);
        shader.setDefaultUniforms(VertexFormat.Mode.TRIANGLES, view.identity(), proj, Minecraft.getInstance().getWindow());
        // после setDefaultUniforms: она подставляет свои картинки
        shader.setSampler("Sampler0", Minecraft.getInstance().getTextureManager().getTexture(COLOR));
        shader.setSampler("Sampler1", Minecraft.getInstance().getTextureManager().getTexture(LIGHT));
        if (shader.PROJECTION_MATRIX != null) shader.PROJECTION_MATRIX.set(proj);
        shader.safeGetUniform("Fog").set(fog[0], fog[1], fog[2], fog[3]);
        shader.apply();
        BufferUploader.invalidate();
        GlStateManager._glBindVertexArray(vao);
        front(false);
        bound = 0;
        group = -1;
    }

    private boolean flip;

    /** Какая сторона граней лицевая: в отражении и в перевёрнутом кадре всё наоборот. */
    private void front(boolean mirrored) {
        GL11.glFrontFace(mirrored != flip ? GL11.GL_CW : GL11.GL_CCW);
    }

    private void end() {
        if (shader != null) shader.clear();
        GlStateManager._glBindVertexArray(0);
        BufferUploader.invalidate();
        RenderSystem.depthMask(true);
        if (!depthWas) RenderSystem.disableDepthTest();
        GL11.glFrontFace(GL11.GL_CCW);
        if (!cullWas) RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        if (open != null) {                                       // картинка непрозрачная целиком
            RenderSystem.colorMask(false, false, false, true);
            RenderSystem.clearColor(0, 0, 0, 1);
            RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
            RenderSystem.colorMask(true, true, true, true);
            open.end(in);
        }
        open = null;
    }

    // ------------------------------------------------------------------ детали
    private int group;
    private static final float[] OFF = new float[3];

    private void set(String name, float... v) {
        var u = shader.getUniform(name);
        if (u == null) return;
        if (v.length == 3) u.set(v[0], v[1], v[2]);
        else u.set(v[0], v[1], v[2], v[3]);
        u.upload();
    }

    private void lights(int g, float[] c) {
        switch (g) {
            case House.HALL -> lamps(near, far, c);
            case House.KITCHEN -> lamps(kitchen, fridge, near);
            case House.STUDY -> lamps(study, crt, far);
            case House.BEDROOM -> lamps(bed, night, far);
            default -> lamps(l1, l2, l3);
        }
        set("Glow", 0, 0, 0, 0);
    }

    private void lamps(float[] a, float[] b, float[] c) {
        set("Moon", moon);
        set("LampA", a);
        set("LampB", b);
        set("LampC", c);
    }

    private void texture(int id) {
        if (bound == id) return;
        bound = id;
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(id);
    }

    private static int id(ResourceLocation t) {
        return Minecraft.getInstance().getTextureManager().getTexture(t).getId();
    }

    /** Где камера: чего оттуда не видно, то и не рисуем. */
    private int room;

    private boolean hidden(House.Part p) {
        if (p.away != (room == House.LONG)) return true;
        return room == House.KITCHEN && p.bedroom || room == House.BEDROOM && p.group == House.KITCHEN;
    }

    private void put(House.Part p, Matrix4f m) {
        if (shader.MODEL_VIEW_MATRIX != null) {
            shader.MODEL_VIEW_MATRIX.set(m);
            shader.MODEL_VIEW_MATRIX.upload();
        }
        GL11.glDrawArrays(GL11.GL_TRIANGLES, p.first, p.count);
    }

    /** Весь дом; below — отражение (без пола и мелочей на нём). */
    private void all(boolean below) {
        texture(id(COLOR));
        set("Film", bright, below ? 0 : grain, time, 1);
        group = -1;
        for (int pass = 0; pass < 2; pass++) {
            // сперва полупрозрачный пол поверх отражения, потом всё остальное
            if (below && pass == 0) continue;
            if (pass == 0) {
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
                set("Film", bright, grain, time, 0.86F);
            }
            for (House.Part p : house.parts) {
                boolean floor = p.name.endsWith("_floor");
                if (!p.on || p.count == 0 || p.group == House.SKIN || floor != (pass == 0) || hidden(p)) continue;
                if (p.group == House.SCREEN) {
                    monitor(p);
                    continue;
                }
                if (p.group >= House.GLOW) glow(p);
                else {
                    int g = p.name.equals("d_study") ? 100 : p.name.equals("d_bed") ? 101 : p.group;
                    if (p.name.equals("key2")) {                      // его видно только на экране, и там он блестит
                        set("Glow", 2.4F, 1.7F, 0.5F, 1);
                        g = -1;
                    } else if (g != group) lights(p.group, g == 100 ? study : g == 101 ? bed : kitchen);
                    group = g;
                }
                mv.set(base).translate(p.x, p.y, p.z);
                if (p.turn != 0) mv.rotateY(p.turn);
                if (p.scale != 1) mv.scale(p.scale);
                put(p, mv);
            }
            if (pass == 0) {
                RenderSystem.disableBlend();
                set("Film", bright, grain, time, 1);
            }
        }
        person(man);
        person(second);
        texture(id(COLOR));
    }

    /** То, что светится само: плафоны, окна, экран. */
    private void glow(House.Part p) {
        group = -1;
        float k = 1.6F / bright;                                  // яркость плафона на снимке не зависит от плёнки
        float[] c = switch (p.name) {
            case "lamp_near" -> near;
            case "lamp_far" -> far;
            case "lamp_kit" -> kitchen;
            case "lamp_study" -> study;
            case "lamp_bed" -> bed;
            case "nightlamp" -> night;
            case "fridge_back" -> fridge;
            case "ll1", "ll2" -> l1;
            case "ll3" -> l2;
            case "ll4" -> l3;
            default -> OFF;
        };
        if (p.name.startsWith("win_")) set("Glow", moon[0] * 2.4F * k + 0.02F, moon[1] * 2.4F * k + 0.02F, moon[2] * 2.4F * k + 0.02F, 1);
        else if (p.name.equals("cam_led")) set("Glow", (time % 1.6F) < 0.8F ? k : 0.05F, 0, 0, 1);
        else if (p.group == House.VOID) set("Glow", 0, 0, 0, 1);
        else set("Glow", 0.02F + c[0] * 0.9F * k, 0.02F + c[1] * 0.9F * k, 0.02F + c[2] * 0.9F * k, 1);
    }

    /** Экран монитора в кабинете. */
    private void monitor(House.Part p) {
        group = -1;
        float k = screen == null ? 0 : screenGlow * 1.6F / bright;
        if (screen != null) texture(id(screen));
        set("Glow", k, k, k, 1);
        put(p, mv.set(base).translate(p.x, p.y, p.z));
        texture(id(COLOR));
    }

    private static final String[] LIMBS = {"m_head", "m_hat", "m_body", "m_legr", "m_legl", "m_armr", "m_arml"};

    private void person(Man m) {
        if (!m.on) return;
        boolean lit = m.light > 0.01F && m.skin != null;
        if (m.skin != null) texture(id(m.skin));
        float l = lit ? m.light : 0.0005F;
        set("Glow", l, l * 0.93F, l * 0.84F, lit ? 2 : m.skin != null ? 2 : 1);
        float swing = (float) Math.sin(m.walk * 4.2F) * 0.55F * Math.min(1, m.walk == 0 ? 0 : 1);
        for (String n : LIMBS) {
            boolean arm = n.startsWith("m_arm");
            if (n.equals("m_hat") && !lit) continue;
            House.Part p = house.part(arm ? n + (m.slim ? "s" : "w") : n);
            mv.set(base).translate(m.x, -0.23F * m.sit, m.z).rotateY(m.yaw).scale(m.fade).translate(p.x, p.y, p.z);
            switch (n) {
                case "m_head", "m_hat" -> mv.rotateX(m.nod).rotateZ(-m.tilt);
                case "m_legr" -> mv.rotateX(swing - 1.5F * m.sit);
                case "m_legl" -> mv.rotateX(-swing - 1.5F * m.sit);
                case "m_body" -> {}
                default -> mv.rotateX((n.equals("m_arml") ? swing : -swing) - 0.95F * m.sit);
            }
            put(p, mv);
        }
        if (lit && !m.face) {
            House.Part p = house.part("m_blank");
            put(p, mv.set(base).translate(m.x, -0.23F * m.sit, m.z).rotateY(m.yaw).scale(m.fade).translate(p.x, p.y, p.z).rotateX(m.nod).rotateZ(-m.tilt));
        }
        texture(id(COLOR));
        group = -1;
    }
}

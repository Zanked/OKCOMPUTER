package com.cinematicspawn.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.cinematicspawn.Kind;
import com.cinematicspawn.client.ui.Ink;
import com.cinematicspawn.client.ui.Paper;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** То, что поверх кадра: полосы, завеса света, веки и надпись, куда вы попали. */
final class Title {
    private static String big, small;
    private static Scene of;
    private static float shade;

    // ---------------------------------------------------------------- надпись
    static void enter(Scene q) {
        Minecraft mc = Minecraft.getInstance();
        String name = mc.getSingleplayerServer() != null ? mc.getSingleplayerServer().getWorldData().getLevelName() : mc.getCurrentServer() != null ? mc.getCurrentServer().name : "";
        big = name.isBlank() ? dimension() : name.strip();
        small = time();
        of = q;
        place();
    }

    /** Земля ещё едет — биом пока не известен: до этого пишем только время суток. */
    static void place() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.level.hasChunkAt(mc.player.blockPosition())) small = biome() + "  ·  " + time();
    }

    static void world(Scene q) {
        big = dimension();
        small = biome();
        of = q;
    }

    static void clear() { of = null; }

    private static String biome() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level.getBiome(mc.player.blockPosition()).unwrapKey().map(k -> I18n.get(Util.makeDescriptionId("biome", k.location()))).orElse("");
    }

    private static String dimension() {
        ResourceLocation r = Minecraft.getInstance().level.dimension().location();
        String key = "dimension.cinematic_spawn." + r.getPath();
        if (r.getNamespace().equals("minecraft") && I18n.exists(key)) return I18n.get(key);
        String s = r.getPath().replace('_', ' ').replace('/', ' ');
        return s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static String time() {
        long t = Math.floorMod(Minecraft.getInstance().level.getDayTime(), 24000L);
        return I18n.get("time.cinematic_spawn." + (t < 5000 ? "morning" : t < 11000 ? "day" : t < 13800 ? "evening" : t < 22500 ? "night" : "dawn"));
    }

    static String clock() {
        long t = Math.floorMod(Minecraft.getInstance().level.getDayTime() + 6000, 24000L);
        return String.format("%02d:%02d", t / 1000, t % 1000 * 60 / 1000);
    }

    // ---------------------------------------------------------------- кадр
    static void draw(GuiGraphics g, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        double s = Paper.pixel();
        float k = (float) (s / mc.getWindow().getGuiScale());
        int w = Mth.ceil(mc.getWindow().getWidth() / s), h = Mth.ceil(mc.getWindow().getHeight() / s);
        float want = Film.on() && (Film.scene().started || Film.death()) ? 1 : 0;
        shade += (want - shade) * Math.min(1, mc.getTimer().getRealtimeDeltaTicks() * 0.22F);
        if (shade < 0.005F && !Film.busy()) {
            shade = 0;
            of = null;
            return;
        }
        RenderSystem.disableDepthTest();
        g.pose().pushPose();
        g.pose().scale(k, k, 1);
        Scene q = Film.scene();
        float t = q == null ? 1e6F : q.time(mc.getTimer().getGameTimeDeltaPartialTick(true));
        if (q != null && q.s.kind() == Kind.WAKE) lids(g, w, h, q.started ? t : 0);
        else {
            if (q != null && Film.death()) {                                 // краски гаснут: холодная дымка, гуще к краям
                float a = Glow.soft(t / 50);
                g.fill(0, 0, w, h, alpha(0x20284A, 0.26F * a));
                g.fillGradient(0, 0, w, h / 2, alpha(0x12162C, 0.55F * a), alpha(0x12162C, 0));
                g.fillGradient(0, h / 2, w, h, alpha(0x12162C, 0), alpha(0x12162C, 0.62F * a));
            }
            if (q != null && !Film.death()) {
                float a = !q.started ? 1 : q.sky ? Math.max(Film.cloud(t), 1 - Glow.soft(t / 7)) : 1 - Glow.soft(t / 11);
                if (a > 0.004F) g.fill(0, 0, w, h, alpha(veil(q), a));
            }
            int bar = Math.round(h * 0.075F * Glow.soft(shade));
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
            if (of != null && of == q && of.started) words(g, w, h, t);
            if (q != null && q.started && !Film.death() && q.s.kind() != Kind.WAKE && bar > 14) {     // подсказка в нижней полосе, первые секунды
                float a = Glow.soft((t - 6) / 10) * (1 - Glow.soft((t - 62) / 14)) * 0.62F;
                if (a > 0.03F) Ink.text(g, Paper.tr("ui.cinematic_spawn.skip"), w - 34, h - bar / 2F - 3, alpha(0xF2E6D2, a), 2);
            }
        }
        g.pose().popPose();
        RenderSystem.enableDepthTest();
    }

    static int alpha(int c, float a) { return Mth.clamp((int) (a * 255), 0, 255) << 24 | c & 0xFFFFFF; }

    /** Днём завеса светлая, ночью и под землёй тёмная: глаза не режет. */
    private static int veil(Scene q) {
        Minecraft mc = Minecraft.getInstance();
        if (q.level.dimensionType().hasSkyLight()) {                         // цвет самого неба, а не серая краска
            var s = q.level.getSkyColor(mc.gameRenderer.getMainCamera().getPosition(), 1);
            float w = 0.35F * Birds.day(q.level);
            return (int) (Mth.lerp(w, s.x, 1) * 255) << 16 | (int) (Mth.lerp(w, s.y, 1) * 255) << 8 | (int) (Mth.lerp(w, s.z, 1) * 255);
        }
        float d = !q.level.dimensionType().hasSkyLight() ? 0.12F : Mth.clamp((q.level.getSkyDarken(1) - 0.2F) / 0.8F, 0, 1) * 0.86F;
        int c = q.s.color(), r = (int) Mth.lerp(d, 26 + (c >> 16 & 255) * 0.10F, 240), g = (int) Mth.lerp(d, 22 + (c >> 8 & 255) * 0.08F, 232), b = (int) Mth.lerp(d, 36 + (c & 255) * 0.08F, 218);
        return r << 16 | g << 8 | b;
    }

    private static void words(GuiGraphics g, int w, int h, float t) {
        float end = of.shown() + 2, in = Glow.soft((t - 9) / 20), out = 1 - Glow.soft((t - end) / 12);
        if (in <= 0 || out <= 0.02F) return;
        boolean large = Ink.font().width(Ink.big(big)) < w * 0.7F;
        int x = 34, y = Math.round(h * 0.075F) + 16, wide = Math.max(large ? Ink.font().width(Ink.big(big)) : Ink.wide(big), Ink.width(small)) + 6;
        int a = Math.max(5, (int) (out * 255)) << 24, col = of.s.color();
        var win = Minecraft.getInstance().getWindow();
        double k = Paper.pixel() / win.getGuiScale();
        g.enableScissor(0, 0, (int) Math.ceil((x + wide * in) * k), win.getGuiScaledHeight());
        if (large) {
            Ink.big(g, big, x + 1, y + 23, a / 2 & 0xFF000000 | 0x1A1420, 0);
            Ink.big(g, big, x, y + 21, a | 0xFFF8EA, 0);
        } else Ink.title(g, big, x, y + 14, a | 0xFFF8EA, 0);
        Ink.text(g, small, x + 2, y + 44, a / 2 & 0xFF000000 | 0x1A1420, 0);
        Ink.text(g, small, x + 1, y + 43, a | 0xF2E6D2, 0);
        g.disableScissor();
        // линейка растёт первой, на её конце — квадратик света
        float line = Glow.soft((t - 4) / 16);
        int to = x + 1 + Math.round((wide - 6) * line);
        g.fill(x + 1, y + 37, to, y + 38, a | col);
        g.fill(to, y + 36, to + 3, y + 39, a | 0xFFF8EA);
    }

    /** Веки: приоткрылись, моргнули, открылись. */
    private static void lids(GuiGraphics g, int w, int h, float t) {
        float o = 0.34F * Glow.soft((t - 2) / 9) - 0.26F * Glow.soft((t - 12) / 4) + 1.0F * Glow.soft((t - 17) / 16);
        if (o > 1.02F) return;
        int n = 96;
        for (int i = 0; i < n; i++) {
            float u = (i + 0.5F) / n * 2 - 1, edge = h * 0.5F * (1.32F * o - 0.40F * o * u * u * (1.6F - o));
            int x0 = w * i / n, x1 = w * (i + 1) / n, a = Math.round(h * 0.5F - edge), b = Math.round(h * 0.5F + edge * 0.92F);
            if (a > 0) {
                g.fill(x0, 0, x1, a, 0xFF120E16);
                g.fillGradient(x0, a, x1, a + 10, 0xFF120E16, 0x00120E16);
            }
            if (b < h) {
                g.fill(x0, b, x1, h, 0xFF120E16);
                g.fillGradient(x0, b - 8, x1, b, 0x00120E16, 0xFF120E16);
            }
        }
    }

    private Title() {}
}

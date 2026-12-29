package com.retrotech.client.os;

import com.mojang.blaze3d.systems.RenderSystem;
import com.retrotech.RetroTech;
import com.retrotech.client.os.gen.OsAtlas;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Пиксельное рисование на холсте 480x320: 1 единица = 1 пиксель арта = 1 пиксель шрифта Minecraft.
 * Скругления — ступеньками из целых пикселей (как в tools/gen_os.py), без сглаживания.
 */
public final class OsDraw {
    public static final int W = 480, H = 320;
    private static final Map<String, ResourceLocation> TEXTURES = new java.util.concurrent.ConcurrentHashMap<>();
    public static final ResourceLocation ATLAS = tex("atlas");
    /** Сколько пикселей срезать в каждой строке угла скругления радиуса r (совпадает с CORNER в gen_os.py). */
    private static final int[][] CORNER = {{}, {1}, {2, 1}, {3, 1, 1}, {4, 2, 1, 1}, {5, 3, 2, 1, 1}};
    private static final Map<Integer, int[]> CIRCLES = new HashMap<>();
    public static final int TL = 1, TR = 2, BL = 4, BR = 8, ALL = 15;
    /** Радиус углов текущего окна: 3, у развёрнутого на весь экран — 0 (боковые панели приложений тоже без скругления). */
    public static int winR = 3;
    /**
     * Общая прозрачность всего, что рисуется сейчас (0..1): так меню проявляются и гаснут без отдельного буфера —
     * прямо на экране, без ореолов полупрозрачности.
     */
    public static float fade = 1;
    /** Текущий цвет спрайтов (вместо setColor: цвет запекается в вершины пакета спрайтов). */
    private static int tint = 0xFFFFFFFF;

    /** Окрасить следующие спрайты (r, g, b, a в 0..1); {@link #untint()} — вернуть белый. */
    public static void tint(float r, float g, float b, float a) {
        tint = (int) (Math.max(0, Math.min(1, a)) * 255) << 24 | (int) (r * 255) << 16 | (int) (g * 255) << 8 | (int) (b * 255);
    }

    public static void untint() {
        tint = 0xFFFFFFFF;
    }

    /** Сбросить накопленные спрайты и заливки/текст: перед рисованием в обход пакетов. */
    public static void sync(GuiGraphics g) {
        SpriteBatch.flush();
        g.flush();
    }

    /** Заливка по углам (x0,y0)-(x1,y1) в обход скруглений — с соблюдением порядка рисования. */
    public static void rawFill(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        SpriteBatch.flush();
        color = faded(color);
        if ((color >>> 24) != 0) g.fill(x0, y0, x1, y1, color);
    }

    /** Цвет с учётом {@link #fade}. */
    public static int faded(int color) {
        if (fade >= 1) return color;
        return (int) ((color >>> 24) * fade) << 24 | (color & 0xFFFFFF);
    }

    public static ResourceLocation tex(String name) {
        return TEXTURES.computeIfAbsent(name, n -> ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "textures/gui/os/" + n + ".png"));
    }

    /** Подписи, у которых с модом на деньги есть второй вариант — про доллары (ключ с хвостом .usd). */
    private static final java.util.Set<String> USD = java.util.Set.of(
            "os.retrotech.shop.food.sub",
            "os.retrotech.store.sub.bank",
            "os.retrotech.bank.brand",
            "os.retrotech.bank.card_kind",
            "os.retrotech.bank.empty",
            "os.retrotech.bank.s.deposit",
            "os.retrotech.bank.min_savings",
            "os.retrotech.bank.r.no_items",
            "os.retrotech.bank.t.shop",
            "os.retrotech.bank.s.withdraw",
            "os.retrotech.shop.note1",
            "os.retrotech.shop.note2",
            "os.retrotech.bank.r.limit");

    public static String tr(String key, Object... args) {
        if (USD.contains(key) && com.retrotech.money.Dollars.on()) key += ".usd";
        if (args.length > 0 || !net.minecraft.client.Minecraft.getInstance().isSameThread()) return I18n.get(key, args);
        checkLanguage();
        String hit = LABELS.get(key);
        if (hit == null) LABELS.put(key, hit = I18n.get(key));       // I18n каждый раз разбирает строку как шаблон — запоминаем
        return hit;
    }

    public static Font font() {
        return Minecraft.getInstance().font;
    }

    // ------------------------------------------------------------------ shapes
    public static void fill(GuiGraphics g, int x, int y, int w, int h, int color) {
        color = faded(color);
        if (w > 0 && h > 0 && (color >>> 24) != 0) {
            SpriteBatch.flush();
            g.fill(x, y, x + w, y + h, color);
        }
    }

    /** Профиль круга диаметра d: срез по строкам верхней половины. */
    public static int[] circle(int d) {
        return CIRCLES.computeIfAbsent(d, k -> {
            double r = k / 2.0;
            int[] out = new int[(k + 1) / 2];
            for (int i = 0; i < out.length; i++) {
                double dy = i + 0.5 - r, s = r * r - dy * dy;
                out[i] = s < 0 ? (int) r : Math.max(0, (int) Math.ceil(r - Math.sqrt(s) - 0.5));
            }
            return out;
        });
    }

    public static int[] corner(int r) {
        return r < CORNER.length ? CORNER[Math.max(0, r)] : circle(2 * r);
    }

    /** Скруглённый прямоугольник; corners — какие углы скруглять (TL|TR|BL|BR). */
    public static void rect(GuiGraphics g, int x, int y, int w, int h, int r, int color, int corners) {
        if (w <= 0 || h <= 0) return;
        shape(g, x, y, w, h, corner(r), color, corners);
    }

    public static void rect(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        rect(g, x, y, w, h, r, color, ALL);
    }

    /** Таблетка: концы — полукруги высоты h. */
    public static void pill(GuiGraphics g, int x, int y, int w, int h, int color) {
        shape(g, x, y, w, h, circle(h), color, ALL);
    }

    public static void disc(GuiGraphics g, int x, int y, int d, int color) {
        shape(g, x, y, d, d, circle(d), color, ALL);
    }

    private static void shape(GuiGraphics g, int x, int y, int w, int h, int[] p, int color, int corners) {
        if ((color >>> 24) == 0) return;
        if (color == Theme.SIDEBAR && Glass.ON && fade >= 1) {      // боковые панели приложений — матовое стекло
            Glass.frost(g, x, y, w, h, p, corners);
            return;
        }
        int n = Math.min(p.length, h / 2);
        for (int i = 0; i < n; i++) {
            int top = y + i, bot = y + h - 1 - i;
            int lt = (corners & TL) != 0 ? p[i] : 0, rt = (corners & TR) != 0 ? p[i] : 0;
            int lb = (corners & BL) != 0 ? p[i] : 0, rb = (corners & BR) != 0 ? p[i] : 0;
            fill(g, x + lt, top, w - lt - rt, 1, color);
            if (bot != top) fill(g, x + lb, bot, w - lb - rb, 1, color);
        }
        fill(g, x, y + n, w, h - 2 * n, color);
    }

    /** Рамка толщиной 1 px по контуру скруглённого прямоугольника. */
    public static void outline(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        int[] p = corner(r);
        // ниже углов рамка — просто две вертикальные линии: рисуем их целиком, а не по пикселю на строку
        int mid = p.length + 1, len = h - 2 * mid;
        if (len > 0) {
            fill(g, x, y + mid, 1, len, color);
            fill(g, x + w - 1, y + mid, 1, len, color);
        }
        for (int row = 0; row < h; row++) {
            if (len > 0 && row == mid) row = h - mid;
            int i = Math.min(row, h - 1 - row);
            int cut = i < p.length ? p[i] : 0;
            int l = x + cut, rr = x + w - cut;                       // внешний пролёт [l, rr)
            if (i == 0) {
                fill(g, l, y + row, rr - l, 1, color);
                continue;
            }
            int prev = i - 1 < p.length ? p[i - 1] : 0;              // ступенька: соединяем с предыдущей строкой
            int span = Math.max(1, prev - cut);
            fill(g, l, y + row, span, 1, color);
            fill(g, rr - span, y + row, span, 1, color);
        }
    }

    /** Мягкая тень вокруг окна: несколько колец снаружи, без затемнения под самим окном. */
    public static void shadow(GuiGraphics g, int x, int y, int w, int h, int r, int strength) {
        int[] a = {strength, strength * 3 / 4, strength / 2, strength / 3, strength / 5, strength / 8};
        for (int k = 0; k < a.length; k++) {
            int d = k + 1;
            outline(g, x - d, y - d + 2, w + 2 * d, h + 2 * d, Math.min(5, r + (d + 1) / 2), a[k] << 24);
        }
    }

    // ------------------------------------------------------------------ обрезка
    /** Дальше рисовать только внутри прямоугольника (списки уезжают под заголовок ровно по краю). Парный вызов — {@link #unclip}. */
    public static void clip(GuiGraphics g, int x, int y, int w, int h) {
        sync(g);
        org.joml.Matrix4f m = g.pose().last().pose();
        org.joml.Vector3f a = m.transformPosition(x, y, 0, new org.joml.Vector3f()), b = m.transformPosition(x + Math.max(0, w), y + Math.max(0, h), 0, new org.joml.Vector3f());
        GlLayer.scissor(Math.round(a.x), Math.round(a.y), Math.round(b.x), Math.round(b.y));
    }

    public static void unclip(GuiGraphics g) {
        sync(g);
        RenderSystem.disableScissor();
    }

    // ------------------------------------------------------------------ textures
    public static void blit(GuiGraphics g, ResourceLocation t, int x, int y, int w, int h, int u, int v, int uw, int vh, int tw, int th) {
        int c = faded(tint);
        if ((c >>> 24) == 0) return;
        if (t == ATLAS || t == EmojiArt.TEX || t == com.retrotech.client.os.gen.PuzzleAtlas.TEX || t == com.retrotech.client.os.gen.CasualAtlas.TEX || Glass.batched(t)) {             // атлас и размытые обои — в общий пакет, одним вызовом
            if (!SpriteBatch.pending()) g.flush();
            SpriteBatch.add(g, t, tw, th, x, y, w, h, u, v, uw, vh, c);
            return;
        }
        SpriteBatch.flush();
        g.flush();
        blend();
        RenderSystem.setShaderColor((c >> 16 & 0xFF) / 255F, (c >> 8 & 0xFF) / 255F, (c & 0xFF) / 255F, (c >>> 24) / 255F);
        g.blit(t, x, y, w, h, u, v, uw, vh, tw, th);
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    /**
     * Обычное смешивание цвета, но альфа накапливается (ONE, ONE_MINUS_SRC_ALPHA), а не затирается альфой картинки,
     * как в defaultBlendFunc. Иначе полупрозрачные спрайты «пробивали» дыры в буфере экрана, и на мониторе в мире
     * сквозь них просвечивал тёмный корпус — отсюда рваный текст и тёмные пятна.
     */
    public static void blend() {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(0x0302, 0x0303, 1, 0x0303);
    }

    /**
     * Делает углы прямоугольника (0,0,w,h) прозрачными по профилю радиуса r: всё, что приложение нарисовало
     * до самого края окна (фон «Сейчас играет», баннеры), не вылезает за скругление.
     */
    public static void clipCorners(GuiGraphics g, int w, int h, int r) {
        int[] p = corner(r);
        if (p.length == 0) return;
        sync(g);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(0, 0, 0, 0);          // GL_ZERO: пиксели под квадом просто стираются
        for (int i = 0; i < p.length && i < h / 2; i++) {
            int c = p[i];
            if (c <= 0) continue;
            g.blit(ATLAS, 0, i, c, 1, 0, 0, 1, 1, OsAtlas.SIZE, OsAtlas.SIZE);
            g.blit(ATLAS, w - c, i, c, 1, 0, 0, 1, 1, OsAtlas.SIZE, OsAtlas.SIZE);
            g.blit(ATLAS, 0, h - 1 - i, c, 1, 0, 0, 1, 1, OsAtlas.SIZE, OsAtlas.SIZE);
            g.blit(ATLAS, w - c, h - 1 - i, c, 1, 0, 0, 1, 1, OsAtlas.SIZE, OsAtlas.SIZE);
        }
        blend();
    }

    /** Картинка целиком, пиксель в пиксель. */
    public static void image(GuiGraphics g, ResourceLocation t, int x, int y, int w, int h) {
        blit(g, t, x, y, w, h, 0, 0, w, h, w, h);
    }

    public static void sprite(GuiGraphics g, Sprite s, int x, int y) {
        sprite(g, s, x, y, 1);
    }

    /** Спрайт с целым увеличением (каждый пиксель — scale x scale). */
    public static void sprite(GuiGraphics g, Sprite s, int x, int y, int scale) {
        if (s.tex() != null) blit(g, s.tex(), x, y, s.w() * scale, s.h() * scale, s.u(), s.v(), s.w(), s.h(), s.size(), s.size());
        else blit(g, ATLAS, x, y, s.w() * scale, s.h() * scale, s.u(), s.v(), s.w(), s.h(), OsAtlas.SIZE, OsAtlas.SIZE);
    }

    /** Белая маска из атласа, окрашенная в color (с его альфой). */
    /** Лицо скина игрока. Сначала дорисовываем накопленные спрайты, иначе они лягут поверх лица. */
    /** Лицо скина игрока (голова + слой шляпы) — тем же путём, что и картинки приложений. */
    public static void playerFace(GuiGraphics g, net.minecraft.client.resources.PlayerSkin skin, int x, int y, int size) {
        ResourceLocation t = skin.texture();
        blit(g, t, x, y, size, size, 8, 8, 8, 8, 64, 64);
        blit(g, t, x, y, size, size, 40, 8, 8, 8, 64, 64);
    }

    public static void glyph(GuiGraphics g, Sprite s, int x, int y, int color) {
        glyph(g, s, x, y, color, 1);
    }

    public static void glyph(GuiGraphics g, Sprite s, int x, int y, int color, int scale) {
        int was = tint;
        tint = color;
        sprite(g, s, x, y, scale);
        tint = was;
    }

    /** Спрайт, растянутый до w x h и окрашенный в color: заливки игр идут одним пакетом с их картинками. */
    public static void stretch(GuiGraphics g, Sprite s, float x, float y, float w, float h, int color) {
        if (w <= 0 || h <= 0) return;
        int c = faded(color);
        if ((c >>> 24) == 0) return;
        if (!SpriteBatch.pending()) g.flush();
        SpriteBatch.add(g, s.tex() != null ? s.tex() : ATLAS, s.tex() != null ? s.size() : OsAtlas.SIZE, s.tex() != null ? s.size() : OsAtlas.SIZE,
                x, y, w, h, s.u(), s.v(), s.w(), s.h(), c);
    }

    public static void glyphCentered(GuiGraphics g, Sprite s, int cx, int cy, int color) {
        glyph(g, s, cx - s.w() / 2, cy - s.h() / 2, color);
    }

    /** Скругляет углы картинки (радиус 3), закрашивая их цветом фона. */
    public static void roundCorners(GuiGraphics g, int x, int y, int w, int h, int bg) {
        glyph(g, OsAtlas.G_CORNER_TL, x, y, bg);
        glyph(g, OsAtlas.G_CORNER_TR, x + w - 3, y, bg);
        glyph(g, OsAtlas.G_CORNER_BL, x, y + h - 3, bg);
        glyph(g, OsAtlas.G_CORNER_BR, x + w - 3, y + h - 3, bg);
    }

    /** Повторяющийся узор (маска) на прямоугольнике, обрезается по краям. */
    public static void tile(GuiGraphics g, Sprite s, int x, int y, int w, int h, int color) {
        int was = tint;
        tint = color;
        for (int ty = 0; ty < h; ty += s.h()) {
            for (int tx = 0; tx < w; tx += s.w()) {
                int cw = Math.min(s.w(), w - tx), ch = Math.min(s.h(), h - ty);
                blit(g, ATLAS, x + tx, y + ty, cw, ch, s.u(), s.v(), cw, ch, OsAtlas.SIZE, OsAtlas.SIZE);
            }
        }
        tint = was;
    }

    /** Предмет игры размером 16, 32 или 48 px: пиксели предмета ложатся ровно на пиксели холста. */
    public static void item(GuiGraphics g, ItemStack stack, int x, int y, int size) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        float k = size / 16F;
        g.pose().scale(k, k, 1);
        sync(g);
        g.renderItem(stack, 0, 0);
        g.flush();
        g.pose().popPose();
    }

    // ------------------------------------------------------------------ text (шрифт Minecraft, 1:1, без тени)
    public static Component comp(String s, boolean bold) {
        if (com.retrotech.chat.Emoji.has(s)) return EmojiArt.component(s, net.minecraft.network.chat.Style.EMPTY.withBold(bold));
        return bold ? run(s, net.minecraft.network.chat.Style.EMPTY.withBold(true)) : Component.literal(s);
    }

    /** Буквы, у которых обычная «жирность» игры закрашивает просветы: для них свой шрифт retrotech:bold (tools/gen_bold.py). */
    private static final String WIDE = "жшщфмюыЖШЩФМЮЫmwMW";
    private static final net.minecraft.network.chat.Style WIDE_FONT = net.minecraft.network.chat.Style.EMPTY.withBold(false).withFont(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "bold"));

    static Component run(String s, net.minecraft.network.chat.Style style) {
        int from = 0;
        MutableComponent out = null;
        if (style.isBold()) for (int i = 0; i < s.length(); i++) {
            if (WIDE.indexOf(s.charAt(i)) < 0) continue;
            int end = i + 1;
            while (end < s.length() && WIDE.indexOf(s.charAt(end)) >= 0) end++;
            if (out == null) out = Component.empty();
            if (i > from) out.append(Component.literal(s.substring(from, i)).withStyle(style));
            out.append(Component.literal(s.substring(i, end)).withStyle(WIDE_FONT));
            from = end;
            i = end - 1;
        }
        if (out == null) return Component.literal(s).withStyle(style);
        if (from < s.length()) out.append(Component.literal(s.substring(from)).withStyle(style));
        return out;
    }

    /** Ширина строки; считается один раз и запоминается. */
    public static int width(String s, boolean bold) {
        return s == null || s.isEmpty() ? 0 : line(s, 1 << 20, bold).width;
    }

    private static int measure(String s, boolean bold) {
        return font().width(comp(s, bold));
    }

    /** Готовая к рисованию строка: обрезанный текст, его компонент (внутри хранит раскладку глифов) и ширина. */
    private record Line(String text, Component comp, int width) {}

    private record LineKey(String s, int maxPx, boolean bold) {}

    /** Одни и те же подписи рисуются каждый кадр — раскладываем их один раз. Давно не нужные строки вытесняются. */
    private static final Map<LineKey, Line> LINES = new java.util.LinkedHashMap<>(256, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<LineKey, Line> e) {
            return size() > 2048;
        }
    };
    private static final Map<String, String> LABELS = new HashMap<>();
    private static net.minecraft.locale.Language language;

    /** Сменился язык или перезагрузились ресурсы (шрифт) — подписи надо считать заново. */
    private static void checkLanguage() {
        net.minecraft.locale.Language now = net.minecraft.locale.Language.getInstance();
        if (now == language) return;
        language = now;
        clearCaches();
    }

    public static void clearCaches() {
        LINES.clear();
        LABELS.clear();
    }

    private static Line line(String s, int maxPx, boolean bold) {
        checkLanguage();
        LineKey key = new LineKey(s == null ? "" : s, maxPx, bold);
        Line hit = LINES.get(key);
        if (hit != null) return hit;
        String t = key.s;
        if (maxPx < 1 << 20 && width(t, bold) > maxPx) {
            int n = t.length();
            while (n > 0 && measure(t.substring(0, n).stripTrailing() + "…", bold) > maxPx) n = t.offsetByCodePoints(n, -1);
            t = n == 0 ? "" : t.substring(0, n).stripTrailing() + "…";
        }
        Component c = comp(t, bold);
        Line out = new Line(t, c, font().width(c));
        LINES.put(key, out);
        return out;
    }

    /** Строка, обрезанная с «…» под maxPx. */
    public static String fit(String s, int maxPx, boolean bold) {
        return s == null ? "" : line(s, maxPx, bold).text;
    }

    /** Левый край в x, верх глифов в y (заглавные занимают 7 строк). Возвращает ширину. */
    public static int text(GuiGraphics g, String s, int x, int y, int color, boolean bold, int maxPx) {
        Line t = line(s, maxPx, bold);
        if (t.text.isEmpty()) return 0;
        draw(g, t, x, y, color);
        return t.width;
    }

    /** Подсматривает за каждой нарисованной строкой: так проверки находят подписи, которые налезли друг на друга. */
    public interface Probe {
        void text(String s, float x0, float y0, float x1, float y1);
    }

    /** null — никто не смотрит (так всегда, кроме проверок). */
    public static Probe probe;

    private static void watch(GuiGraphics g, Line t, int x, int y) {
        org.joml.Matrix4f m = g.pose().last().pose();
        org.joml.Vector3f a = m.transformPosition(x, y, 0, new org.joml.Vector3f()), b = m.transformPosition(x + t.width - 1, y + 7, 0, new org.joml.Vector3f());
        probe.text(t.text, a.x, a.y, b.x, b.y);
    }

    private static void draw(GuiGraphics g, Line t, int x, int y, int color) {
        color = faded(color);
        if (probe != null && (color >>> 24) > 40) watch(g, t, x, y);
        SpriteBatch.flush();
        if ((color >>> 24) > 4) g.drawString(font(), t.comp, x, y, color, false);
    }

    public static int text(GuiGraphics g, String s, int x, int y, int color) {
        return text(g, s, x, y, color, false, 9999);
    }

    public static void textCentered(GuiGraphics g, String s, int cx, int y, int color, boolean bold, int maxPx) {
        Line t = line(s, maxPx, bold);
        draw(g, t, cx - t.width / 2, y, color);
    }

    public static void textRight(GuiGraphics g, String s, int rx, int y, int color, boolean bold, int maxPx) {
        Line t = line(s, maxPx, bold);
        draw(g, t, rx - t.width, y, color);
    }

    /** Крупный текст: каждый пиксель шрифта — scale x scale. Возвращает ширину. */
    public static int textBig(GuiGraphics g, String s, int x, int y, int color, int scale, boolean bold, int maxPx) {
        boolean soft = bold && scale > 1 && color >>> 24 == 255 && cyrillic(s);                   // жирные «ш», «ж», «ы» слипаются в кирпич: толщина +1 пиксель экрана, а не шрифта
        Line t = line(s, (maxPx - (soft ? 1 : 0)) / scale, bold && !soft);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        draw(g, t, 0, 0, color);
        if (soft) {
            g.pose().translate(1F / scale, 0, 0);
            draw(g, t, 0, 0, color);
        }
        g.pose().popPose();
        return t.width * scale + (soft ? 1 : 0);
    }

    private static boolean cyrillic(String s) {
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) >= 0x400 && s.charAt(i) < 0x460) return true;
        return false;
    }

    /** Пять звёзд рейтинга: все одной формы и на одной линии, пустые — бледные. big — 7 точек, иначе 5. Возвращает ширину. */
    public static int stars(GuiGraphics g, int x, int y, float rating, int color, boolean big) {
        Sprite s = big ? OsAtlas.G_STAR : OsAtlas.G_STAR_S;
        int step = s.w() + 1;
        for (int i = 0; i < 5; i++) glyph(g, s, x + i * step, y, rating >= i + 0.5F ? color : Theme.CONTROL2);
        return step * 5 - 1;
    }

    // ------------------------------------------------------------------ hit tests
    public static boolean in(int rx, int ry, int rw, int rh, int x, int y) {
        return x >= rx && y >= ry && x < rx + rw && y < ry + rh;
    }

    private OsDraw() {}
}

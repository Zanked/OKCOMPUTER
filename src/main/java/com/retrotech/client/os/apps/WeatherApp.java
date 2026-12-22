package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.retrotech.client.apps.ClientApps;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.WeatherModel;
import com.retrotech.client.os.WorldInfo;
import com.retrotech.client.os.gen.OsAtlas;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;

/**
 * «Погода»: как в macOS, только прогноз настоящий — по таймерам погоды сервера. Слева места (своё и сохранённые),
 * справа живое небо (облака, дождь, снег, звёзды, молнии) и плитки: по часам, на 5 дней, опасность мобов,
 * ветер, луна и слизни, солнце, осадки.
 */
public final class WeatherApp implements OsApp {
    private static final int SIDE = 124, MAX_PLACES = 8;
    private static final int WHITE = 0xFFFFFFFF, SOFT = 0xCCFFFFFF, DIM = 0x99FFFFFF;

    private final OsScreen os;
    private int w = 440, h = 266;

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>();

    /** Сохранённое место: биом, где оно, базовая температура биома и вид осадков (0 нет, 1 дождь, 2 снег). */
    private static final class Place {
        String biome = "minecraft:plains", dim = "overworld";
        int x, y = 64, z, precip = 1;
        float base = 0.8F;
    }

    /** Место, каким его рисуем: special — 0 обычное, 1 Незер, 2 Энд. */
    private record View(String name, String sub, float base, int precip, int y, int special, boolean mine, int index) {}

    private List<Place> places;
    private int sel;                  // 0 — моё место, дальше — сохранённые
    private float scroll, scrollTarget, sideScroll, sideTarget;
    private int maxScroll, maxSide;
    private long lastFrame = System.nanoTime(), shownAt = System.nanoTime();

    public WeatherApp(OsScreen os) {
        this.os = os;
    }

    @Override public String title() { return tr("os.retrotech.app.weather"); }
    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public void setSize(int w, int h) { this.w = w; this.h = h; }
    @Override public int defaultWidth() { return 440; }
    @Override public int defaultHeight() { return 266; }
    @Override public int minWidth() { return 280; }
    @Override public int minHeight() { return 190; }

    @Override
    public void opened() {
        shownAt = System.nanoTime();
        ClientApps.sky();
    }

    private boolean side() {
        return w >= 380;
    }

    // ================================================================== места
    private static Path file() {
        return com.retrotech.client.Profile.file("weather.json");
    }

    private List<Place> places() {
        if (places == null) {
            places = new ArrayList<>();
            try {
                Path f = file();
                if (Files.exists(f)) {
                    List<Place> l = new Gson().fromJson(Files.readString(f, StandardCharsets.UTF_8), new TypeToken<List<Place>>() {}.getType());
                    if (l != null) for (Place p : l) if (p != null && p.biome != null && places.size() < MAX_PLACES) places.add(p);
                }
            } catch (Exception ignored) {
                // повреждённый файл — начинаем с пустого списка
            }
        }
        return places;
    }

    private void save() {
        com.retrotech.client.SaveIo.write(file(), new Gson().toJson(places()));
    }

    private static int special(Level level) {
        String path = level.dimension().location().getPath();
        return path.equals("the_nether") ? 1 : path.equals("the_end") ? 2 : 0;
    }

    private static String biomeName(String id) {
        net.minecraft.resources.ResourceLocation loc = net.minecraft.resources.ResourceLocation.tryParse(id);
        return loc != null ? tr(Util.makeDescriptionId("biome", loc)) : id;
    }

    private View mine(Level level) {
        var p = Minecraft.getInstance().player;
        BlockPos at = p != null ? p.blockPosition() : os.pos;
        var biome = level.getBiome(at);
        Biome.Precipitation pr = biome.value().getPrecipitationAt(at);
        String id = biome.unwrapKey().map(k -> k.location().toString()).orElse("minecraft:plains");
        int precip = pr == Biome.Precipitation.NONE ? 0 : pr == Biome.Precipitation.SNOW ? 2 : 1;
        return new View(biomeName(id), tr("os.retrotech.wx.coords", at.getX(), at.getZ()), biome.value().getBaseTemperature(), precip,
                at.getY(), special(level), true, 0);
    }

    private View view(Level level, int i) {
        if (i <= 0 || i > places().size()) return mine(level);
        Place p = places().get(i - 1);
        int sp = p.dim.equals("the_nether") ? 1 : p.dim.equals("the_end") ? 2 : 0;
        return new View(biomeName(p.biome), tr("os.retrotech.wx.coords", p.x, p.z), p.base, p.precip, p.y, sp, false, i);
    }

    private void addHere(Level level) {
        var pl = Minecraft.getInstance().player;
        if (pl == null) return;
        BlockPos at = pl.blockPosition();
        String dim = level.dimension().location().getPath();
        for (int i = 0; i < places().size(); i++) {
            Place q = places().get(i);
            if (q.dim.equals(dim) && Math.abs(q.x - at.getX()) < 48 && Math.abs(q.z - at.getZ()) < 48) {     // уже есть рядом
                sel = i + 1;
                return;
            }
        }
        if (places().size() >= MAX_PLACES) return;
        var biome = level.getBiome(at);
        Biome.Precipitation pr = biome.value().getPrecipitationAt(at);
        Place p = new Place();
        p.biome = biome.unwrapKey().map(k -> k.location().toString()).orElse("minecraft:plains");
        p.dim = dim;
        p.x = at.getX();
        p.y = at.getY();
        p.z = at.getZ();
        p.base = biome.value().getBaseTemperature();
        p.precip = pr == Biome.Precipitation.NONE ? 0 : pr == Biome.Precipitation.SNOW ? 2 : 1;
        places().add(p);
        save();
        sel = places().size();
        os.click();
    }

    // ================================================================== состояние неба
    /** Что в месте v видно в момент dayTime при погоде a. */
    private static WorldInfo.Sky skyOf(View v, WeatherModel.At a, long dayTime) {
        boolean night = WeatherModel.daylight(dayTime) < 0.5F;
        if (v.special() != 0) return WorldInfo.Sky.CLEAR;
        if (v.precip() != 0 && a.rain()) {
            if (v.precip() == 2) return WorldInfo.Sky.SNOW;
            return a.thunder() ? WorldInfo.Sky.THUNDER : WorldInfo.Sky.RAIN;
        }
        return night ? WorldInfo.Sky.NIGHT : WorldInfo.Sky.CLEAR;
    }

    private static Sprite icon(WorldInfo.Sky s) {
        return switch (s) {
            case CLEAR -> OsAtlas.WX_CLEAR;
            case NIGHT -> OsAtlas.WX_NIGHT;
            case RAIN -> OsAtlas.WX_RAIN;
            case SNOW -> OsAtlas.WX_SNOW;
            case THUNDER -> OsAtlas.WX_THUNDER;
        };
    }

    private static String condKey(View v, WorldInfo.Sky s) {
        if (v.special() == 1) return "os.retrotech.wx.heat";
        if (v.special() == 2) return "os.retrotech.wx.void";
        return "os.retrotech.weather." + s.name().toLowerCase(java.util.Locale.ROOT);
    }

    private static int temp(View v, long dayTime, WeatherModel.At a) {
        if (v.special() == 1) return Math.round(v.base() * 22 + 10);
        if (v.special() == 2) return Math.round(v.base() * 22 - 12);
        boolean wet = v.precip() != 0 && a.rain();
        return WeatherModel.temp(v.base(), dayTime, wet, wet && a.thunder(), v.y());
    }

    /** Цвета неба сверху и снизу. */
    private static int[] palette(View v, WorldInfo.Sky s, long dayTime) {
        if (v.special() == 1) return new int[] {0xFF3A0B07, 0xFF9A3214};
        if (v.special() == 2) return new int[] {0xFF120B1E, 0xFF3D2E58};
        float d = WeatherModel.daylight(dayTime), dusk = WeatherModel.dusk(dayTime);
        int[] day, night;
        switch (s) {
            case RAIN -> { day = new int[] {0xFF56677D, 0xFF94A3B4}; night = new int[] {0xFF1B222E, 0xFF394352}; }
            case THUNDER -> { day = new int[] {0xFF2E3244, 0xFF5D6378}; night = new int[] {0xFF14161F, 0xFF2F3342}; }
            case SNOW -> { day = new int[] {0xFF8EA6C2, 0xFFD6E1EC}; night = new int[] {0xFF27324C, 0xFF56658A}; }
            default -> { day = new int[] {0xFF2F7DE1, 0xFF8CC6FF}; night = new int[] {0xFF0A1433, 0xFF24376E}; }
        }
        int top = Theme.mix(night[0], day[0], d), bottom = Theme.mix(night[1], day[1], d);
        if (s == WorldInfo.Sky.CLEAR || s == WorldInfo.Sky.NIGHT) {
            top = Theme.mix(top, 0xFF3C4C9A, dusk * 0.6F);
            bottom = Theme.mix(bottom, 0xFFF59A6B, dusk * 0.75F);
        }
        return new int[] {top, bottom};
    }

    // ================================================================== отрисовка
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        Level level = Minecraft.getInstance().level;
        if (level == null) return;
        long nowNs = System.nanoTime();
        float dt = Math.min(0.1F, (nowNs - lastFrame) / 1e9F);
        lastFrame = nowNs;
        scroll += (scrollTarget - scroll) * (1 - (float) Math.exp(-dt * 16));
        sideScroll += (sideTarget - sideScroll) * (1 - (float) Math.exp(-dt * 16));
        if (sel > places().size()) sel = 0;

        WeatherModel model = new WeatherModel(ClientApps.sky(), level.isRaining(), level.isThundering());
        long now = level.getDayTime();
        View v = view(level, sel);
        WeatherModel.At at0 = model.at(0);
        WorldInfo.Sky sky = skyOf(v, at0, now);
        int[] pal = palette(v, sky, now);
        float t = (nowNs % 3_600_000_000_000L) / 1e9F;

        skyBackground(g, 0, 0, w, h, pal, sky, v, now, t);
        int x0 = side() ? SIDE : 0;
        if (side()) sidebar(g, level, model, now, mx, my);
        content(g, x0, w - x0, level, model, v, sky, pal, now, mx, my);
    }

    private int[] range;
    private long rangeAt;

    /** {минимум, максимум} за сегодня там, где стоит игрок: виджет на столе показывает то же, что и само приложение. */
    int[] today(Level level) {
        if (range == null || System.nanoTime() - rangeAt > 1_000_000_000L) {
            rangeAt = System.nanoTime();
            range = dayRange(mine(level), new WeatherModel(ClientApps.sky(), level.isRaining(), level.isThundering()), level.getDayTime(), 0);
        }
        return range;
    }

    // ---- небо: полосы градиента, солнце/луна, звёзды, облака, осадки, молнии
    private void skyBackground(GuiGraphics g, int x, int y, int bw, int bh, int[] pal, WorldInfo.Sky sky, View v, long dayTime, float t) {
        for (int yy = 0; yy < bh; yy += 2) fill(g, x, y + yy, bw, Math.min(2, bh - yy), Theme.mix(pal[0], pal[1], yy / (float) Math.max(1, bh - 1)));
        float d = WeatherModel.daylight(dayTime);
        boolean clearish = sky == WorldInfo.Sky.CLEAR || sky == WorldInfo.Sky.NIGHT;
        if (v.special() == 0 && d < 0.6F && clearish) {                      // звёзды мерцают
            for (int i = 0; i < 46; i++) {
                int sx = x + Math.floorMod(i * 977 + 13, Math.max(1, bw)), sy = y + Math.floorMod(i * 613 + 7, Math.max(1, bh * 2 / 3));
                float tw = 0.5F + 0.5F * (float) Math.sin(t * (1.3F + (i % 5) * 0.4F) + i);
                fill(g, sx, sy, 1, 1, Theme.alpha(WHITE, (int) ((0x50 + 0x90 * tw) * (1 - d / 0.6F))));
            }
        }
        if (v.special() == 1) {                                                // Незер: пепел поднимается
            for (int i = 0; i < 40; i++) {
                float sp = 6 + (i % 7) * 2;
                int sx = x + Math.floorMod((int) (i * 131 + Math.sin(t + i) * 6), Math.max(1, bw));
                int sy = y + bh - Math.floorMod((int) (t * sp + i * 41), bh + 10);
                fill(g, sx, sy, 1, 1, (i % 3 == 0) ? 0xB0FF9A40 : 0x66C8B0A0);
            }
            return;
        }
        if (v.special() == 2) return;
        // солнце или луна по дуге над окном
        if (clearish) {
            float tod = Math.floorMod(dayTime, 24000L);
            boolean sunUp = tod < 12500 || tod > 23500;
            float f = sunUp ? (tod > 23500 ? (tod - 23500) / 13000F : (tod + 500) / 13000F) : (tod - 12500) / 11000F;
            int cx = x + Math.round(bw * (0.12F + f * 0.76F));
            int cy = y + 34 - Math.round((float) Math.sin(f * Math.PI) * 22);
            if (sunUp) {
                disc(g, cx - 14, cy - 14, 28, 0x22FFF2C0);
                disc(g, cx - 9, cy - 9, 18, 0x33FFF2C0);
                disc(g, cx - 5, cy - 5, 10, 0xFFFFF4C8);
            } else {
                disc(g, cx - 10, cy - 10, 20, 0x18FFFFFF);
                disc(g, cx - 5, cy - 5, 10, 0xFFE8ECF4);
                fill(g, cx - 2, cy - 2, 2, 2, 0xFFC8CEDA);
                fill(g, cx + 1, cy + 1, 1, 1, 0xFFC8CEDA);
            }
        }
        // облака: чем хуже погода, тем больше, темнее и плотнее
        int clouds = switch (sky) {
            case CLEAR, NIGHT -> 3;
            case SNOW -> 6;
            default -> 8;
        };
        int thick = switch (sky) {
            case RAIN -> 0x40D8E0EA;
            case THUNDER -> 0x50404658;
            case SNOW -> 0x48FFFFFF;
            case NIGHT -> 0x14FFFFFF;
            default -> 0x2EFFFFFF;
        };
        for (int i = 0; i < clouds; i++) {
            float speed = 3 + (i % 4) * 1.7F;
            int cwid = 34 + (i * 37) % 40;
            int cx = x - cwid + Math.floorMod((int) (t * speed) + i * 173, bw + cwid * 2);
            int cy = y + 8 + (i * 53) % Math.max(10, bh / 3);
            // у крупных градусов облако тает и проступает с другой стороны: белое на белом не прочитать
            int mid = (side() ? SIDE + w : w) / 2, gap = Math.max(cx - mid, mid - cx - cwid) - 64;
            int cc = Theme.alpha(thick, Math.round((thick >>> 24) * Math.max(0, Math.min(1, gap / 26F))));
            if (cc >>> 24 == 0) continue;
            pill(g, cx, cy + 6, cwid, 9, cc);
            pill(g, cx + cwid / 5, cy + 1, cwid / 2, 10, cc);
            pill(g, cx + cwid / 2, cy + 3, cwid / 3, 8, cc);
        }
        if (sky == WorldInfo.Sky.RAIN || sky == WorldInfo.Sky.THUNDER) {       // косые капли
            for (int i = 0; i < 70; i++) {
                float speed = 120 + (i % 5) * 20;
                int rx = x + Math.floorMod(i * 89 + (int) (t * 30), Math.max(1, bw));
                int ry = y + Math.floorMod((int) (t * speed) + i * 47, bh + 8) - 8;
                fill(g, rx, ry, 1, 4, 0x55DDE6F2);
            }
        } else if (sky == WorldInfo.Sky.SNOW) {                                 // снежинки качаются
            for (int i = 0; i < 60; i++) {
                float speed = 14 + (i % 6) * 4;
                int sx = x + Math.floorMod(i * 97 + (int) (Math.sin(t * 0.8F + i) * 6), Math.max(1, bw));
                int sy = y + Math.floorMod((int) (t * speed) + i * 31, bh + 4) - 4;
                fill(g, sx, sy, i % 4 == 0 ? 2 : 1, i % 4 == 0 ? 2 : 1, 0xCCFFFFFF);
            }
        }
        if (sky == WorldInfo.Sky.THUNDER) {                                     // вспышка молнии раз в несколько секунд
            float cycle = t % 7.3F;
            if (cycle < 0.35F) {
                float k = cycle < 0.08F ? 1 : 1 - (cycle - 0.08F) / 0.27F;
                fill(g, x, y, bw, bh, Theme.alpha(WHITE, (int) (0x55 * k)));
            }
        }
    }

    // ---- боковая панель с карточками мест
    private void sidebar(GuiGraphics g, Level level, WeatherModel model, long now, int mx, int my) {
        fill(g, 0, 0, SIDE, h, 0x2E000000);
        fill(g, SIDE - 1, 0, 1, h, 0x26FFFFFF);
        // «+» — запомнить место, где стоите
        boolean full = places().size() >= MAX_PLACES;
        int px = SIDE - 21;
        boolean overPlus = in(px, 4, 15, 15, mx, my) && !full;
        if (overPlus) rect(g, px, 4, 15, 15, 4, 0x33FFFFFF);
        glyph(g, OsAtlas.G_PLUS, px + 4, 8, full ? 0x55FFFFFF : WHITE);
        if (!full) hits.add(new Hit(px, 4, 15, 15, () -> addHere(level)));
        if (overPlus) Ui.tooltip(g, tr("os.retrotech.wx.add"), px + 7, 2 + 40);

        int n = places().size() + 1, ch = 46, gap = 5, top = 24;
        maxSide = Math.max(0, n * (ch + gap) - (h - top - 4));
        if (sideTarget > maxSide) sideTarget = maxSide;
        WeatherModel.At a = model.at(0);
        for (int i = 0; i < n; i++) {
            int cy = top + i * (ch + gap) - Math.round(sideScroll);
            if (cy + ch < top - 2 || cy > h) continue;
            View v = view(level, i);
            WorldInfo.Sky s = skyOf(v, a, now);
            int[] pal = palette(v, s, now);
            int cx = 6, cw = SIDE - 12;
            boolean over = in(cx, cy, cw, ch, mx, my) && my >= top - 2;
            card(g, cx, cy, cw, ch, pal, i == sel, over);
            int tp = temp(v, now, a);
            String deg = WorldInfo.degrees(tp);
            int dw = OsDraw.width(deg, true) * 2;
            textBig(g, deg, cx + cw - 5 - dw, cy + 14, WHITE, 2, true, 60);
            String name = v.mine() ? tr("os.retrotech.wx.my_place") : v.name();
            text(g, name, cx + 5, cy + 4, WHITE, true, cw - 10);
            text(g, v.mine() ? v.name() : WeatherModel.clockAt(now), cx + 5, cy + 15, SOFT, false, cw - dw - 13);
            String cond = tr(condKey(v, s));
            int condW = text(g, cond, cx + 5, cy + ch - 11, SOFT, false, cw / 2);
            int[] hl = dayRange(v, model, now, 0);
            textRight(g, tr("os.retrotech.weather.hl", WorldInfo.degrees(hl[1]), WorldInfo.degrees(hl[0])), cx + cw - 5, cy + ch - 11, DIM, false,
                    cw - 16 - condW);
            int k = i;
            hits.add(new Hit(cx, Math.max(cy, top - 2), cw, ch, () -> select(k)));      // карточка — раньше крестика
            if (!v.mine() && over) {                                   // убрать место
                int bx = cx + cw - 14, by = cy + 3;
                boolean overX = in(bx, by, 11, 11, mx, my);
                disc(g, bx, by, 11, overX ? 0xFFFF453A : 0x99000000);
                glyph(g, OsAtlas.G_X, bx + (11 - OsAtlas.G_X.w()) / 2, by + (11 - OsAtlas.G_X.h()) / 2, WHITE);
                hits.add(new Hit(bx - 1, by - 1, 13, 13, () -> remove(k)));
            }
        }
    }

    private void card(GuiGraphics g, int x, int y, int cw, int ch, int[] pal, boolean selected, boolean over) {
        int third = ch / 3;
        rect(g, x, y, cw, third, 6, Theme.mix(pal[0], pal[1], 0.15F), TL | TR);
        fill(g, x, y + third, cw, ch - third * 2, Theme.mix(pal[0], pal[1], 0.5F));
        rect(g, x, y + ch - third, cw, third, 6, Theme.mix(pal[0], pal[1], 0.85F), BL | BR);
        if (over && !selected) rect(g, x, y, cw, ch, 6, 0x1AFFFFFF);
        if (selected) outline(g, x - 1, y - 1, cw + 2, ch + 2, 7, 0xE6FFFFFF);
    }

    private void select(int i) {
        if (sel == i) return;
        os.click();
        sel = i;
        scroll = scrollTarget = 0;
        shownAt = System.nanoTime();
    }

    private void remove(int i) {
        if (i <= 0 || i > places().size()) return;
        os.click();
        places().remove(i - 1);
        save();
        if (sel >= i) sel = Math.max(0, sel - 1);
    }

    // ---- главное: шапка и плитки
    private void content(GuiGraphics g, int x0, int cw, Level level, WeatherModel model, View v, WorldInfo.Sky sky, int[] pal, long now,
                         int mx, int my) {
        int y = 24 - Math.round(scroll);
        int cx = x0 + cw / 2;
        WeatherModel.At a = model.at(0);
        // узкое окно: стрелки между местами
        if (!side()) {
            int n = places().size() + 1;
            if (n > 1) {
                boolean ol = in(x0 + 48, 4, 15, 15, mx, my), or = in(x0 + cw - 21, 4, 15, 15, mx, my);
                Ui.iconButton(g, OsAtlas.G_CHEV_L, x0 + 48, 4, 15, WHITE, ol);
                Ui.iconButton(g, OsAtlas.G_CHEV_R, x0 + cw - 21, 4, 15, WHITE, or);
                hits.add(new Hit(x0 + 48, 4, 15, 15, () -> select((sel + n - 1) % n)));
                hits.add(new Hit(x0 + cw - 21, 4, 15, 15, () -> select((sel + 1) % n)));
            } else {
                boolean op = in(x0 + cw - 21, 4, 15, 15, mx, my);
                Ui.iconButton(g, OsAtlas.G_PLUS, x0 + cw - 21, 4, 15, WHITE, op);
                hits.add(new Hit(x0 + cw - 21, 4, 15, 15, () -> addHere(level)));
            }
        }
        if (v.mine()) textCentered(g, caps(tr("os.retrotech.wx.my_place")), cx, y, SOFT, true, cw - 20);
        else textCentered(g, v.sub(), cx, y, SOFT, false, cw - 20);
        y += 11;
        textCentered(g, v.name(), cx, y, WHITE, true, cw - 20);
        y += 12;
        int tp = temp(v, now, a);
        String deg = WorldInfo.degrees(tp);
        int scale = cw >= 220 ? 5 : 4;
        int dw = OsDraw.width(deg, false) * scale;
        textBig(g, deg, cx - dw / 2, y, WHITE, scale, false, cw - 10);
        y += 8 * scale + 2;
        textCentered(g, tr(condKey(v, sky)), cx, y, WHITE, true, cw - 20);
        y += 11;
        int[] hl = dayRange(v, model, now, 0);
        textCentered(g, tr("os.retrotech.wx.hl", WorldInfo.degrees(hl[1]), WorldInfo.degrees(hl[0])), cx, y, SOFT, false, cw - 20);
        y += 16;

        // плитки «кладкой» в 1–2 колонки
        int pad = 8, gap = 6, cols = cw >= 300 ? 2 : 1;
        int tx0 = x0 + pad, tw = cw - pad * 2, colW = (tw - gap * (cols - 1)) / cols;
        int[] colY = {y, y};
        int tileBg = WeatherModel.daylight(now) > 0.5F && v.special() == 0 && sky != WorldInfo.Sky.SNOW ? 0x38102A55 : 0x2AFFFFFF;
        if (sky == WorldInfo.Sky.SNOW && WeatherModel.daylight(now) > 0.5F) tileBg = 0x3A30486A;

        int hy = Math.max(colY[0], colY[1]);
        int hh = hourly(g, tx0, hy, tw, tileBg, v, model, now);
        colY[0] = colY[1] = hy + hh + gap;
        int dy = days(g, tx0, colY[0], tw, tileBg, v, model, now);         // на 5 дней — во всю ширину
        colY[0] = colY[1] = colY[0] + dy + gap;
        int[][] tiles = {{1, 74}, {2, 80}, {3, 80}, {4, 80}, {5, 80}};
        for (int[] tile : tiles) {
            int c = cols == 1 || colY[0] <= colY[1] ? 0 : 1;
            int tx = tx0 + c * (colW + gap), ty = colY[c];
            int used = switch (tile[0]) {
                case 1 -> danger(g, tx, ty, colW, tileBg, level, v, a, now);
                case 2 -> wind(g, tx, ty, colW, tileBg, v, a, now);
                case 3 -> moon(g, tx, ty, colW, tileBg, level);
                case 4 -> sun(g, tx, ty, colW, tileBg, now);
                default -> precip(g, tx, ty, colW, tileBg, v, model, now);
            };
            colY[c] = ty + used + gap;
        }
        int bottom = Math.max(colY[0], colY[1]) + Math.round(scroll);
        maxScroll = Math.max(0, bottom - h + 4);
        if (scrollTarget > maxScroll) scrollTarget = maxScroll;
        Ui.fadeIn(g, x0, 0, cw, h, shownAt, pal[0]);
    }

    private void tile(GuiGraphics g, int x, int y, int tw, int th, int bg, Sprite icon, String label) {
        rect(g, x, y, tw, th, 7, bg);
        fill(g, x + 7, y, tw - 14, 1, 0x1FFFFFFF);
        if (icon != null) glyph(g, icon, x + 7, y + 6, DIM);
        text(g, caps(label), x + (icon != null ? 18 : 7), y + 6, DIM, true, tw - 25);
    }

    /** Заглавными (у пиксельного шрифта нет заглавной «Ё»). */
    static String caps(String s) {
        return s.toUpperCase(java.util.Locale.ROOT).replace('Ё', 'Е');
    }

    /** Мин. и макс. температура дня (через dayOffset дней от сегодняшнего). */
    private int[] dayRange(View v, WeatherModel model, long now, int dayOffset) {
        long start = (now / 24000L + dayOffset) * 24000L;
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int hgt = 0; hgt < 24; hgt += 2) {
            long at = start + hgt * 1000L;
            WeatherModel.At a = model.at((int) Math.max(0, Math.min(Integer.MAX_VALUE, at - now)));
            int t = temp(v, at, a);
            lo = Math.min(lo, t);
            hi = Math.max(hi, t);
        }
        return new int[] {lo, hi};
    }

    // ---- по часам и главная фраза
    private int hourly(GuiGraphics g, int x, int y, int tw, int bg, View v, WeatherModel model, long now) {
        String headline = headline(v, model, now);
        List<String> lines = Wrap.clamp(headline, tw - 16, false, 2);
        int th = 20 + lines.size() * 10 + 4 + 46;
        tile(g, x, y, tw, th, bg, OsAtlas.G_CLOCK, tr("os.retrotech.wx.hourly"));
        int ly = y + 18;
        for (String l : lines) {
            text(g, l, x + 8, ly, WHITE, false, tw - 16);
            ly += 10;
        }
        fill(g, x + 8, ly + 2, tw - 16, 1, 0x26FFFFFF);
        int sy = ly + 7;
        int n = Math.max(3, Math.min(12, (tw - 16) / 38));
        int sw = (tw - 16) / n;
        for (int i = 0; i < n; i++) {
            long at = i == 0 ? now : (now / 1000L + i) * 1000L;
            int dt = (int) (at - now);
            WeatherModel.At a = model.at(dt);
            WorldInfo.Sky s = skyOf(v, a, at);
            int cx = x + 8 + i * sw + sw / 2;
            textCentered(g, i == 0 ? tr("os.retrotech.wx.now") : WeatherModel.hourAt(at), cx, sy, i == 0 ? WHITE : SOFT, false, sw);
            Sprite ic = icon(s);
            boolean maybe = !a.sure() && v.precip() != 0 && a.pRain() >= 0.25F && !a.rain();
            if (maybe) ic = v.precip() == 2 ? OsAtlas.WX_SNOW : OsAtlas.WX_RAIN;
            if (v.special() == 0) sprite(g, ic, cx - 8, sy + 10);
            else glyph(g, v.special() == 1 ? OsAtlas.G_FIRE : OsAtlas.G_MOON, cx - 3, sy + 14, SOFT);
            if (maybe) textCentered(g, Math.round(a.pRain() * 100) + "%", cx, sy + 27, 0xFF8FD3FF, true, sw);
            else textCentered(g, WorldInfo.degrees(temp(v, at, a)), cx, sy + 28, WHITE, true, sw);
        }
        return th;
    }

    /** Главная фраза о погоде (как «Ожидается дождь около 15:00»). */
    private String headline(View v, WeatherModel model, long now) {
        if (v.special() == 1) return tr("os.retrotech.wx.h.nether");
        if (v.special() == 2) return tr("os.retrotech.wx.h.end");
        if (!model.known()) return tr("os.retrotech.wx.h.loading");
        if (model.frozen()) return tr("os.retrotech.wx.h.frozen");
        if (v.precip() == 0) return tr("os.retrotech.wx.h.dry");
        WeatherModel.At a = model.at(0);
        boolean snow = v.precip() == 2;
        int clear = model.clearFor();
        if (clear > 0) return tr("os.retrotech.wx.h.clear_until", when(now, clear));
        int rf = model.rainFlipIn(), tf = model.thunderFlipIn();
        StringBuilder sb = new StringBuilder();
        if (a.rain()) {
            String storm = !snow && tf > 0 && (rf < 0 || tf < rf)
                    ? tr(a.thunder() ? "os.retrotech.wx.h.storm_end" : "os.retrotech.wx.h.storm_start", when(now, tf)) : null;
            if (storm != null) sb.append(storm);                     // гроза раньше конца дождя — о ней первой
            if (rf > 0) sb.append(' ').append(tr(snow ? "os.retrotech.wx.h.snow_end" : "os.retrotech.wx.h.rain_end", when(now, rf)));
            if (sb.length() == 0) sb.append(tr(snow ? "os.retrotech.wx.h.snow_now" : "os.retrotech.wx.h.rain_now"));
        } else {
            if (rf > 0 && rf <= 24000) {
                sb.append(tr(snow ? "os.retrotech.wx.h.snow_start" : "os.retrotech.wx.h.rain_start", when(now, rf)));
                WeatherModel.At after = model.at(rf + 1);
                if (!snow && after.thunder()) sb.append(' ').append(tr("os.retrotech.wx.h.with_storm"));
            } else if (rf > 0) {
                sb.append(tr("os.retrotech.wx.h.clear_until", when(now, rf)));
            } else {
                sb.append(tr("os.retrotech.wx.h.clear_now"));
            }
        }
        return sb.toString().strip();
    }

    /** «15:30» сегодня или «15:30, день 14». */
    private static String when(long now, int dt) {
        long at = now + dt;
        String c = WeatherModel.clockAt(at);
        return WeatherModel.day(at) == WeatherModel.day(now) ? c : tr("os.retrotech.wx.day_at", c, WeatherModel.day(at));
    }

    // ---- на 5 дней
    private int days(GuiGraphics g, int x, int y, int tw, int bg, View v, WeatherModel model, long now) {
        int rows = 5, rh = 16, th = 20 + rows * rh + 4;
        tile(g, x, y, tw, th, bg, OsAtlas.G_LIST, tr("os.retrotech.wx.days"));
        int[][] ranges = new int[rows][];
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int d = 0; d < rows; d++) {
            ranges[d] = dayRange(v, model, now, d);
            lo = Math.min(lo, ranges[d][0]);
            hi = Math.max(hi, ranges[d][1]);
        }
        int labelW = Math.min(58, tw / 4), barX = x + 8 + labelW + 20 + 30, barW = Math.max(16, tw - (barX - x) - 38);
        long today = now / 24000L;
        for (int d = 0; d < rows; d++) {
            int ry = y + 20 + d * rh;
            if (d > 0) fill(g, x + 8, ry - 2, tw - 16, 1, 0x1AFFFFFF);
            text(g, d == 0 ? tr("os.retrotech.wx.today") : tr("os.retrotech.wx.day_n", today + d + 1), x + 8, ry + 3, WHITE, d == 0, labelW);
            // самая «мокрая» часть дня и вероятность
            float p = 0;
            boolean sureRain = false, storm = false;
            long start = (today + d) * 24000L;
            for (int hgt = 0; hgt < 24; hgt += 2) {
                long at = start + hgt * 1000L;
                if (at + 2000 < now) continue;
                WeatherModel.At a = model.at((int) Math.max(0, at - now));
                if (a.sure() && a.rain()) sureRain = true;
                if (a.sure() && a.thunder()) storm = true;
                p = Math.max(p, a.sure() ? (a.rain() ? 1 : 0) : a.pRain());
            }
            WorldInfo.Sky s = v.special() != 0 ? WorldInfo.Sky.CLEAR : v.precip() == 0 || p < 0.25F ? WorldInfo.Sky.CLEAR
                    : v.precip() == 2 ? WorldInfo.Sky.SNOW : storm ? WorldInfo.Sky.THUNDER : WorldInfo.Sky.RAIN;
            int ix = x + 8 + labelW + 2;
            if (v.special() == 0) sprite(g, icon(s), ix, ry - 1);
            if (!sureRain && p >= 0.25F && v.precip() != 0) textCentered(g, Math.round(p * 100) + "%", ix + 8, ry + 10, 0xFF8FD3FF, true, 24);
            int[] r = ranges[d];
            textRight(g, WorldInfo.degrees(r[0]), barX - 4, ry + 3, SOFT, false, 30);
            text(g, WorldInfo.degrees(r[1]), barX + barW + 4, ry + 3, WHITE, true, 32);
            pill(g, barX, ry + 5, barW, 3, 0x33000000);
            float a0 = (r[0] - lo) / (float) Math.max(1, hi - lo), a1 = (r[1] - lo) / (float) Math.max(1, hi - lo);
            int bx = barX + Math.round(a0 * (barW - 3)), bw2 = Math.max(3, Math.round((a1 - a0) * barW));
            for (int k = 0; k < bw2; k++) {
                float f = (bx + k - barX) / (float) barW;
                int c = f < 0.5F ? Theme.mix(0xFF5AC8FA, 0xFFFFD60A, f * 2) : Theme.mix(0xFFFFD60A, 0xFFFF9F0A, (f - 0.5F) * 2);
                fill(g, bx + k, ry + 5, 1, 3, c);
            }
            if (d == 0) {                                                       // сейчас — точка на полоске
                float f = (temp(v, now, model.at(0)) - lo) / (float) Math.max(1, hi - lo);
                int dx = barX + Math.round(f * (barW - 5));
                disc(g, dx - 1, ry + 3, 7, 0xFF1C2A44);
                disc(g, dx, ry + 4, 5, WHITE);
            }
        }
        return th;
    }

    // ---- опасность мобов: свет блоков и неба там, где стоите
    private int danger(GuiGraphics g, int x, int y, int tw, int bg, Level level, View v, WeatherModel.At a, long now) {
        int th = 74;
        tile(g, x, y, tw, th, bg, OsAtlas.G_CREEPER, tr("os.retrotech.wx.danger"));
        int idx;
        String why;
        boolean night = WeatherModel.daylight(now) < 0.5F;
        if (v.special() == 1) {
            idx = 92;
            why = tr("os.retrotech.wx.d.nether");
        } else if (v.special() == 2) {
            idx = 70;
            why = tr("os.retrotech.wx.d.end");
        } else if (v.mine() && Minecraft.getInstance().player != null) {
            BlockPos p = Minecraft.getInstance().player.blockPosition();
            int block = level.getBrightness(LightLayer.BLOCK, p);
            int skyLight = Math.max(0, level.getBrightness(LightLayer.SKY, p) - level.getSkyDarken());
            if (block > 0) {
                idx = 6 + (15 - block);
                why = tr("os.retrotech.wx.d.lit");
            } else if (skyLight > 7) {
                idx = 28;
                why = tr("os.retrotech.wx.d.day");
            } else {
                idx = 70 + (7 - skyLight) * 4;
                why = tr(a.thunder() && !night ? "os.retrotech.wx.d.storm" : "os.retrotech.wx.d.dark");
            }
        } else {
            idx = night || a.thunder() ? 74 : 24;
            why = tr(night || a.thunder() ? "os.retrotech.wx.d.night" : "os.retrotech.wx.d.day");
        }
        idx = Math.max(0, Math.min(100, idx));
        String level3 = tr(idx < 34 ? "os.retrotech.wx.d.low" : idx < 67 ? "os.retrotech.wx.d.mid" : "os.retrotech.wx.d.high");
        int vw = textBig(g, String.valueOf(idx), x + 8, y + 17, WHITE, 2, true, 40);
        text(g, level3, x + 12 + vw, y + 23, WHITE, true, tw - vw - 20);
        int bx = x + 8, bw = tw - 16, by = y + 37;
        for (int k = 0; k < bw; k++) {
            float f = k / (float) Math.max(1, bw - 1);
            int c = f < 0.5F ? Theme.mix(0xFF30D158, 0xFFFFD60A, f * 2) : Theme.mix(0xFFFFD60A, 0xFFFF453A, (f - 0.5F) * 2);
            fill(g, bx + k, by, 1, 3, c);
        }
        int mx = bx + Math.round(idx / 100F * (bw - 5));
        disc(g, mx - 1, by - 2, 7, 0xFF1C2A44);
        disc(g, mx, by - 1, 5, WHITE);
        List<String> wl = Wrap.clamp(why, tw - 16, false, 2);
        for (int i = 0; i < wl.size(); i++) text(g, wl.get(i), x + 8, y + 46 + i * 10, SOFT, false, tw - 16);
        return th;
    }

    // ---- ветер: компас
    private int wind(GuiGraphics g, int x, int y, int tw, int bg, View v, WeatherModel.At a, long now) {
        int th = 80;
        tile(g, x, y, tw, th, bg, OsAtlas.G_WIND, tr("os.retrotech.wx.wind"));
        int[] wv = v.special() == 0 ? WeatherModel.wind(now, a.thunder(), v.y()) : new int[] {v.special() == 1 ? 3 : 0, 90, 5};
        int r = 25, cx = x + tw - 8 - r, cy = y + 18 + r + 1;
        if (tw < 130) cx = x + tw / 2;
        // кольцо с делениями
        for (int k = 0; k < 32; k++) {
            double ang = k / 32.0 * Math.PI * 2;
            int px = cx + (int) Math.round(Math.sin(ang) * (r - 1)), py = cy - (int) Math.round(Math.cos(ang) * (r - 1));
            fill(g, px, py, 1, 1, k % 8 == 0 ? WHITE : 0x55FFFFFF);
        }
        String[] dirs = {tr("os.retrotech.wx.n"), tr("os.retrotech.wx.e"), tr("os.retrotech.wx.s"), tr("os.retrotech.wx.w")};
        textCentered(g, dirs[0], cx, cy - r + 3, DIM, true, 12);
        textCentered(g, dirs[1], cx + r - 7, cy - 3, DIM, true, 12);
        textCentered(g, dirs[2], cx, cy + r - 10, DIM, true, 12);
        textCentered(g, dirs[3], cx - r + 7, cy - 3, DIM, true, 12);
        // стрелка: куда дует (с направления dir); хвост — кружок, нос — наконечник
        double ang = Math.toRadians(wv[1] + 180);
        for (int k = -r + 9; k <= r - 9; k++) {
            int px = cx + (int) Math.round(Math.sin(ang) * k), py = cy - (int) Math.round(Math.cos(ang) * k);
            fill(g, px, py, 1, 1, WHITE);
        }
        int hx = cx + (int) Math.round(Math.sin(ang) * (r - 9)), hy = cy - (int) Math.round(Math.cos(ang) * (r - 9));
        int tx = cx - (int) Math.round(Math.sin(ang) * (r - 9)), ty = cy + (int) Math.round(Math.cos(ang) * (r - 9));
        disc(g, hx - 2, hy - 2, 5, WHITE);
        disc(g, tx - 1, ty - 1, 3, WHITE);
        disc(g, cx - 2, cy - 2, 5, 0xFF1C2A44);
        disc(g, cx - 1, cy - 1, 3, WHITE);
        if (tw < 130) textCentered(g, wv[0] + " " + tr("os.retrotech.wx.kmh"), cx, y + th - 12, WHITE, true, tw - 16);
        if (tw >= 130) {
            int lx = x + 8, lw = tw - 2 * r - 24;
            textBig(g, String.valueOf(wv[0]), lx, y + 22, WHITE, 2, true, lw);
            text(g, tr("os.retrotech.wx.kmh"), lx, y + 41, SOFT, false, lw);
            List<String> gl = Wrap.clamp(tr("os.retrotech.wx.gusts", wv[2]), lw, false, 2);
            for (int i = 0; i < gl.size(); i++) text(g, gl.get(i), lx, y + 54 + i * 10, DIM, false, lw);
        }
        return th;
    }

    private static final String[] MOON = {"full", "waning_gibbous", "third_quarter", "waning_crescent", "new", "waxing_crescent", "first_quarter", "waxing_gibbous"};
    private static final float[] LIT = {1, 0.75F, 0.5F, 0.25F, 0, 0.25F, 0.5F, 0.75F};

    // ---- луна и слизни
    private int moon(GuiGraphics g, int x, int y, int tw, int bg, Level level) {
        int th = 80;
        tile(g, x, y, tw, th, bg, OsAtlas.G_MOON, tr("os.retrotech.wx.moon"));
        int phase = Math.floorMod(level.getMoonPhase(), 8);
        int d = 22, mx0 = x + tw - 8 - d, my0 = y + 20;
        if (tw < 130) mx0 = x + (tw - d) / 2;
        disc(g, mx0, my0, d, 0x40FFFFFF);
        float lit = LIT[phase];
        int r = d / 2;
        for (int row = 0; row < d; row++) {                       // освещённая часть — построчно
            float dy = row + 0.5F - r;
            float half = (float) Math.sqrt(Math.max(0, r * r - dy * dy));
            int full = Math.round(half * 2), left = mx0 + r - Math.round(half);
            int lw = Math.round(full * lit);
            if (lw <= 0) continue;
            int lx = phase <= 4 ? left : left + full - lw;       // убывающая — светлая слева, растущая — справа
            fill(g, lx, my0 + row, lw, 1, 0xFFE9ECF2);
        }
        if (lit > 0.2F) {
            fill(g, mx0 + 8, my0 + 7, 3, 3, 0x30000000);
            fill(g, mx0 + 15, my0 + 14, 4, 3, 0x26000000);
            fill(g, mx0 + 9, my0 + 17, 2, 2, 0x26000000);
        }
        int lw = tw < 130 ? tw - 16 : tw - d - 24;
        int ty = tw < 130 ? my0 + d + 3 : y + 24;
        text(g, tr("os.retrotech.moon." + MOON[phase]), x + 8, ty, WHITE, true, lw);
        if (tw >= 130) {
            int until = (8 - phase) % 8;
            text(g, until == 0 ? tr("os.retrotech.wx.full_now") : tr("os.retrotech.wx.full_in", until), x + 8, y + 45, SOFT, false, tw - 16);
        }
        // слизни на болотах появляются чаще при яркой луне
        int sy = y + th - 21;
        text(g, tr("os.retrotech.wx.slimes"), x + 8, sy, DIM, false, tw - 16);
        int bw = tw - 16;
        pill(g, x + 8, sy + 11, bw, 3, 0x33000000);
        pill(g, x + 8, sy + 11, Math.max(3, Math.round(bw * lit)), 3, 0xFF7ED957);
        return th;
    }

    // ---- солнце: следующий закат или восход
    private int sun(GuiGraphics g, int x, int y, int tw, int bg, long now) {
        int th = 80;
        long tod = Math.floorMod(now, 24000L);
        boolean day = tod < 12500 || tod >= 23500;
        tile(g, x, y, tw, th, bg, OsAtlas.G_SUN_S, tr(day ? "os.retrotech.wx.sunset" : "os.retrotech.wx.sunrise"));
        long base = now - tod;
        long next = day ? base + 12500 + (tod >= 23500 ? 24000 : 0) : base + 23500;
        long other = day ? next + 11000 : next + 13000;
        textBig(g, WeatherModel.clockAt(next), x + 8, y + 18, WHITE, 2, true, tw - 16);
        // дуга дня и где сейчас солнце
        int ax = x + 10, aw = tw - 20, ay = y + 58;
        fill(g, ax, ay, aw, 1, 0x40FFFFFF);
        for (int k = 0; k <= 24; k++) {
            float f = k / 24F;
            int px = ax + Math.round(f * aw), py = ay - Math.round((float) Math.sin(f * Math.PI) * 14);
            fill(g, px, py, 1, 1, 0x66FFFFFF);
        }
        float f = day ? ((tod >= 23500 ? tod - 23500 : tod + 500) / 13000F) : -1;
        if (f >= 0) {
            int px = ax + Math.round(f * aw), py = ay - Math.round((float) Math.sin(f * Math.PI) * 14);
            disc(g, px - 3, py - 3, 7, 0x55FFE08A);
            disc(g, px - 2, py - 2, 5, 0xFFFFE08A);
        }
        text(g, tr(day ? "os.retrotech.wx.sunrise_at" : "os.retrotech.wx.sunset_at", WeatherModel.clockAt(other)), x + 8, y + th - 15, SOFT, false, tw - 16);
        return th;
    }

    // ---- осадки и влажность
    private int precip(GuiGraphics g, int x, int y, int tw, int bg, View v, WeatherModel model, long now) {
        int th = 80;
        tile(g, x, y, tw, th, bg, OsAtlas.G_DROP, tr("os.retrotech.wx.precip"));
        float p = 0;
        for (int dt = 0; dt <= 24000; dt += 1000) {
            WeatherModel.At a = model.at(dt);
            p = Math.max(p, a.sure() ? (a.rain() ? 1 : 0) : a.pRain());
        }
        if (v.precip() == 0 || v.special() != 0) p = 0;
        int pct = Math.round(p * 100);
        textBig(g, pct + "%", x + 8, y + 18, WHITE, 2, true, tw - 16);
        text(g, tr("os.retrotech.wx.next24"), x + 8, y + 37, SOFT, false, tw - 16);
        WeatherModel.At a = model.at(0);
        boolean wet = v.precip() != 0 && a.rain() && v.special() == 0;
        int hum = v.special() == 1 ? 0 : wet ? 96 : Math.max(8, Math.min(90, Math.round((1 - v.base() / 2F) * 70 + 18)));
        String now1 = tr(v.special() != 0 || v.precip() == 0 ? "os.retrotech.wx.p.never" : wet ? (v.precip() == 2 ? "os.retrotech.wx.p.snowing" : "os.retrotech.wx.p.raining")
                : "os.retrotech.wx.p.dry");
        text(g, now1, x + 8, y + 52, DIM, false, tw - 16);
        text(g, tr("os.retrotech.wx.humidity", hum), x + 8, y + th - 15, SOFT, false, tw - 16);
        return th;
    }

    // ================================================================== ввод
    @Override
    public boolean click(int mx, int my) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (in(hit.x(), hit.y(), hit.w(), hit.h(), mx, my)) {
                hit.action().run();
                return true;
            }
        }
        return my >= 22;
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (side() && mx < SIDE) {
            sideTarget = Math.max(0, Math.min(maxSide, sideTarget - (float) delta * 24));
            return true;
        }
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget - (float) delta * 28));
        return true;
    }

    @Override
    public boolean key(int key, int mods) {
        int n = places().size() + 1;
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_UP) {
            select((sel + n - 1) % n);
            return true;
        }
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_DOWN) {
            select((sel + 1) % n);
            return true;
        }
        return false;
    }
}

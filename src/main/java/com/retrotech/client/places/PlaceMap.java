package com.retrotech.client.places;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.NativeImage;
import com.retrotech.RetroTech;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.places.Place;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

/** Карта мест: настоящая местность сверху в спокойных красках. Рисуется понемногу, несколько строк за кадр, поэтому не тормозит. */
public final class PlaceMap {
    private static final int N = 128, ROWS = 6;
    private final ResourceLocation id;
    private DynamicTexture tex;
    private int[] back = new int[N * N];
    private int row = N, bx, bz, bstep, cx, cz, step;
    private boolean dark, bdark, ready;
    private Level level;
    private long made;
    /** Окно, внутри которого карта прокручивается вместе со страницей; null — не прокручивается. */
    public static int[] outer;

    public PlaceMap(String name) { id = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "dynamic/map_" + name); }

    /** Собрать картинку вокруг точки; span — сколько блоков видно по ширине. */
    private void build(int x, int z, int span) {
        Minecraft mc = Minecraft.getInstance();
        int s = Math.max(1, Mth.positiveCeilDiv(span, N));
        x = Math.floorDiv(x, s * 8) * s * 8;                                  // шагами: чуть отошёл — карта та же
        z = Math.floorDiv(z, s * 8) * s * 8;
        long now = net.minecraft.Util.getMillis();
        boolean other = level != mc.level || dark != Theme.dark || cx != x || cz != z || step != s;
        if (row >= N && (!ready || other || now - made > 20_000) || row < N && (bx != x || bz != z || bstep != s || bdark != Theme.dark)) {
            if (level != mc.level) ready = false;
            level = mc.level;
            bx = x;
            bz = z;
            bstep = s;
            bdark = Theme.dark;
            row = 0;
        }
        if (row >= N) return;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = 0; k < (ready ? ROWS : ROWS * 3) && row < N; k++, row++) for (int i = 0; i < N; i++) back[row * N + i] = color(level, p, bx + (i - N / 2) * bstep, bz + (row - N / 2) * bstep, bdark);
        if (row < N) return;
        if (tex == null) {
            tex = new DynamicTexture(N, N, false);
            mc.getTextureManager().register(id, tex);
        }
        NativeImage im = tex.getPixels();
        for (int i = 0; i < N * N; i++) {
            int c = back[i];
            im.setPixelRGBA(i % N, i / N, 0xFF000000 | (c & 255) << 16 | c & 0xFF00 | c >> 16 & 255);
        }
        tex.upload();
        cx = bx;
        cz = bz;
        step = bstep;
        dark = bdark;
        ready = true;
        made = now;
    }

    private static int land(boolean dark) { return dark ? 0x24262C : 0xEDEBE4; }

    private static int color(Level lv, BlockPos.MutableBlockPos p, int x, int z, boolean dark) {
        int land = land(dark);
        if (!lv.hasChunk(x >> 4, z >> 4)) return land;
        int h = lv.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, up = lv.hasChunk(x >> 4, z - 1 >> 4) ? lv.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z - 1) - 1 : h;
        BlockState s = null;
        MapColor m = MapColor.NONE;
        for (int d = 0; d < 6; d++) {
            p.set(x, h - d, z);
            s = lv.getBlockState(p);
            m = s.getMapColor(lv, p);
            if (m != MapColor.NONE) break;
        }
        if (m == MapColor.NONE) return land;
        int c = m.col;
        float k = dark ? 0.46F : 0.52F, light = 1 + Mth.clamp(h - up, -4, 4) * 0.045F;
        return ch(c >> 16 & 255, land >> 16 & 255, k, light) << 16 | ch(c >> 8 & 255, land >> 8 & 255, k, light) << 8 | ch(c & 255, land & 255, k, light);
    }

    private static int ch(int a, int b, float k, float light) { return Mth.clamp(Math.round((a * k + b * (1 - k)) * light), 0, 255); }

    /**
     * @param mid на что смотрит карта; null — на игрока
     * @param span сколько блоков по ширине
     * @return место, по которому щёлкнули бы в точке mx, my; null — мимо
     */
    public Place draw(GuiGraphics g, int x, int y, int w, int h, Place mid, int span, int mx, int my) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        double px = mid != null ? mid.cx() : mc.player.getX(), pz = mid != null ? mid.cz() : mc.player.getZ();
        var dim = mid != null ? mid.dim : mc.level.dimension().location();
        boolean here = dim.equals(mc.level.dimension().location());
        fill(g, x, y, w, h, 0xFF000000 | land(Theme.dark));
        float k = w / (float) span;
        int[] o = outer;
        if (o == null) clip(g, x, y, w, h);
        else {
            int ax = Math.max(x, o[0]), ay = Math.max(y, o[1]), bx = Math.min(x + w, o[0] + o[2]), by = Math.min(y + h, o[1] + o[3]);
            if (bx <= ax || by <= ay) return null;
            clip(g, ax, ay, bx - ax, by - ay);
        }
        if (here) {
            build((int) Math.floor(px), (int) Math.floor(pz), Math.max(span, span * h / w) * 9 / 8);
            if (ready) {
                float size = N * step * k, ox = (float) (x + w / 2.0 + (cx - N / 2.0 * step - px) * k), oy = (float) (y + h / 2.0 + (cz - N / 2.0 * step - pz) * k);
                g.pose().pushPose();
                g.pose().translate(ox, oy, 0);
                g.pose().scale(size / N, size / N, 1);
                blit(g, id, 0, 0, N, N, 0, 0, N, N, N, N);
                g.pose().popPose();
            }
        }
        Place over = null;
        double near = 1e9;
        for (Place p : ClientPlaces.all()) if (p.dim.equals(dim) && (mid == null || p.id != mid.id)) zone(g, p, x, y, w, h, px, pz, k, false);
        if (mid != null) zone(g, mid, x, y, w, h, px, pz, k, true);
        if (here) {                                                          // игрок: синяя точка, как на настоящих картах
            int ax = (int) Math.round(x + w / 2.0 + (mc.player.getX() - px) * k), ay = (int) Math.round(y + h / 2.0 + (mc.player.getZ() - pz) * k);
            float t = net.minecraft.Util.getMillis() % 2000 / 2000F;
            int d = 8 + Math.round(t * 8);
            disc(g, ax - d / 2, ay - d / 2, d, Theme.alpha(0xFF0A84FF, Math.round(70 * (1 - t))));
            disc(g, ax - 4, ay - 4, 8, 0xFFFFFFFF);
            disc(g, ax - 3, ay - 3, 6, 0xFF0A84FF);
        }
        for (Place p : ClientPlaces.all()) if (p.dim.equals(dim) && mid == null) {
            int ax = pin(x, w, p.cx(), px, k), ay = pin(y, h, p.cz(), pz, k);
            boolean on = p.on && p.open(mc.level.getDayTime());
            disc(g, ax - 6, ay - 5, 12, 0x33000000);
            disc(g, ax - 6, ay - 6, 12, 0xFFFFFFFF);
            disc(g, ax - 5, ay - 5, 10, on ? p.color : 0xFF8E8E93);
            glyphCentered(g, OsAtlas.G_NOTE, ax, ay, Theme.WHITE);
            double q = Math.hypot(mx - ax, my - ay);
            if (q < 8 && q < near) {
                near = q;
                over = p;
            }
        }
        if (o == null) unclip(g);
        else clip(g, o[0], o[1], o[2], o[3]);
        return in(x, y, w, h, mx, my) ? over : null;
    }

    /** Значок места за краем карты прижимается к краю. */
    private static int pin(int at, int len, double v, double mid, float k) { return Mth.clamp((int) Math.round(at + len / 2.0 + (v - mid) * k), at + 8, at + len - 8); }

    private static void zone(GuiGraphics g, Place p, int x, int y, int w, int h, double px, double pz, float k, boolean own) {
        int c = p.on ? p.color : 0xFF8E8E93, in = Theme.alpha(c, own ? 0x5C : 0x40), line = Theme.alpha(c, own ? 0xFF : 0xB0);
        double mx = x + w / 2.0 + (p.cx() - px) * k, my = y + h / 2.0 + (p.cz() - pz) * k;
        if (p.room) {
            int rw = Math.max(3, (int) Math.round((p.x2 - p.x + 1) * k)), rh = Math.max(3, (int) Math.round((p.z2 - p.z + 1) * k)), ax = (int) Math.round(mx - rw / 2.0), ay = (int) Math.round(my - rh / 2.0);
            if (ax > x + w || ay > y + h || ax + rw < x || ay + rh < y) return;
            fill(g, ax, ay, rw, rh, in);
            fill(g, ax, ay, rw, 1, line);
            fill(g, ax, ay + rh - 1, rw, 1, line);
            fill(g, ax, ay + 1, 1, rh - 2, line);
            fill(g, ax + rw - 1, ay + 1, 1, rh - 2, line);
            return;
        }
        double r = p.r * k;
        if (mx + r < x || mx - r > x + w || my + r < y || my - r > y + h) return;
        // круг строками: рисуется только видимая часть
        int y0 = Math.max(y, (int) Math.ceil(my - r)), y1 = Math.min(y + h - 1, (int) Math.floor(my + r));
        for (int yy = y0; yy <= y1; yy++) {
            double dy = yy + 0.5 - my, half = Math.sqrt(Math.max(0, r * r - dy * dy));
            int a = Math.max(x, (int) Math.round(mx - half)), b = Math.min(x + w, (int) Math.round(mx + half));
            if (b > a) fill(g, a, yy, b - a, 1, in);
        }
        int n = Mth.clamp((int) (r * 6.3), 24, 900);
        int ox = Integer.MIN_VALUE, oy = 0;
        for (int i = 0; i < n; i++) {
            double an = i * Math.PI * 2 / n;
            int ax = (int) Math.floor(mx + Math.cos(an) * r), ay = (int) Math.floor(my + Math.sin(an) * r);
            if (ax == ox && ay == oy || ax < x || ay < y || ax >= x + w || ay >= y + h) continue;
            fill(g, ax, ay, 1, 1, line);
            ox = ax;
            oy = ay;
        }
    }

    public void dispose() {
        if (tex == null) return;
        Minecraft.getInstance().getTextureManager().release(id);
        tex = null;
        ready = false;
        row = N;
    }
}

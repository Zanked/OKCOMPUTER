package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.apps.Wrap;
import com.retrotech.client.os.gen.OsAtlas;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * «Такси»: карта города с машинками, на ней карточка «Куда едем?», список мест, остановок и друзей. Выбрал — видны дорога и
 * цена, большая чёрная кнопка заказывает. Всё решает сервер (мод «Транспорт»), телефон только показывает и просит.
 */
final class PhoneTaxi implements PhoneApp {
    private static final int W = PhoneView.W, H = PhoneView.H, TOP = 13, SHEET = 40, ROW = 23;
    private static final int YELLOW = 0xFFFFC83A, AMBER = 0xFFF2B32E, INK = 0xFF17181D, RED = 0xFFFF3B30, GREEN = 0xFF34C759;
    private static final ItemStack EMERALD = new ItemStack(Items.EMERALD);
    private static final int[] TINT = {0xFF3E95F0, 0xFFFF9F2E, 0xFF43B85C, 0xFF8C8794, 0xFFF0605A, 0xFF9A6AE8};
    private static final int NAME_MAX = 24;
    /** Включать музыку в дороге (настройка телефона, с которого заказали). */
    static boolean radio;

    private enum Page { HOME, SEARCH, QUOTE, FRIEND, EDIT, RIDE, RATE }

    private record Hit(int x, int y, int w, int h, boolean fixed, Runnable run) {}

    private final List<Hit> hits = new ArrayList<>();
    private Page page = Page.HOME;
    private long pageAt = System.nanoTime(), asked, toastAt, seen = -1;
    private float scroll, target, max;
    private int pressY, tab, clipTop = TOP, clipBottom = H;
    private float scrollStart;
    private boolean pressed, moved, fresh = true;
    private CompoundTag st = new CompoundTag();
    private String toast = "";
    // поиск и правка
    private final StringBuilder text = new StringBuilder();
    private int editId = -1, icon;
    private boolean shared, sure;
    // заказ
    private String kind = "", id = "", quoteName = "";
    private boolean split, card = true, sent;
    private long sentAt;
    // друг
    private String friend = "", friendName = "";
    // оценка
    private int stars = 5, tip;

    // ------------------------------------------------------------------ связь
    private void sync() {
        long now = System.nanoTime();
        boolean wait = page == Page.QUOTE && waiting() || page == Page.EDIT && st.getInt("here") == -2 || sent;
        if (now - asked > (wait ? 350_000_000L : 1_000_000_000L)) {
            asked = now;
            TaxiLink.send("a", "sync", "full", fresh);
        }
        long v = TaxiLink.version();
        if (v == seen) return;
        seen = v;
        st = TaxiLink.state();
        if (st.isEmpty()) {
            fresh = true;
            return;
        }
        fresh = false;
        if (st.contains("err")) {
            say(tr("os.retrotech.taxi.e." + st.getString("err")));
            sent = false;
        }
        boolean ride = st.contains("ride");
        if (ride) {
            sent = false;
            if (page != Page.RIDE) show(Page.RIDE);
        } else if (st.contains("after")) {
            if (page != Page.RATE) {
                stars = 5;
                tip = 0;
                show(Page.RATE);
            }
        } else if (page == Page.RIDE || page == Page.RATE) {
            show(Page.HOME);
        }
    }

    private void act(Object... kv) {
        TaxiLink.send(kv);
        asked = System.nanoTime();
    }

    /** Говорит водитель: рядом его портрет. */
    private boolean talk;

    private void say(String s) {
        talk = false;
        toast = s;
        toastAt = System.nanoTime();
    }

    private void show(Page p) {
        page = p;
        pageAt = System.nanoTime();
        scroll = target = 0;
        sure = false;
    }

    private void go(Page p) {
        show(p);
        PhoneOs.click(1.3F);
    }

    private void quote(String kind, String id, String name) {
        this.kind = kind;
        this.id = id;
        quoteName = name;
        sent = false;
        act("a", "quote", "kind", kind, "id", id);
        go(Page.QUOTE);
    }

    private CompoundTag quoted() {
        CompoundTag q = st.getCompound("quote");
        return q.getString("kind").equals(kind) && q.getString("id").equals(id) ? q : new CompoundTag();
    }

    private boolean waiting() {
        CompoundTag q = quoted();
        return q.isEmpty() || q.getString("bad").isEmpty() && (q.getInt("near") == -2 || q.getInt("far") == -2);
    }

    // ------------------------------------------------------------------ кадр
    @Override
    public boolean lightStatus() {
        return !Theme.dark;
    }

    private static int bg() {
        return Theme.dark ? 0xFF131417 : 0xFFF4F4F7;
    }

    private static int strong() {
        return Theme.dark ? 0xFFF5F5F7 : INK;
    }

    private static int onStrong() {
        return Theme.dark ? INK : 0xFFFFFFFF;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my) {
        hits.clear();
        sync();
        String heard = TaxiLink.words();
        if (heard != null) {
            say(heard);
            talk = true;
        }
        fill(g, 0, 0, W, H, bg());
        scroll += (target - scroll) * 0.35F;
        if (Math.abs(target - scroll) < 0.05F) scroll = target;
        if (st.isEmpty()) {
            map(g, 0, W, H, 0);
            int w = width(tr("os.retrotech.taxi.loading"), true) + 18;
            rect(g, W / 2 - w / 2, 70, w, 20, 7, Theme.CARD);
            textCentered(g, tr("os.retrotech.taxi.loading"), W / 2, 76, Theme.TEXT, true, W - 12);
            return;
        }
        float in = Anim.easeOut(Math.min(1, (System.nanoTime() - pageAt) / 2.4e8F));
        switch (page) {
            case HOME -> home(g, mx, my, in);
            case RIDE -> ride(g, mx, my, in);
            case RATE -> rate(g, mx, my, in);
            default -> inner(g, mx, my, in);
        }
        toast(g);
    }

    /** Страница с шапкой «‹ Такси» и, если нужно, кнопкой внизу. */
    private void inner(GuiGraphics g, int mx, int my, float in) {
        int foot = page == Page.QUOTE || page == Page.EDIT ? 24 : 0, y0 = TOP + 13, y = y0 - Math.round(scroll), start = y;
        clipTop = y0;
        clipBottom = H - foot;
        int cx = my >= clipTop && my < clipBottom ? mx : -999;
        g.pose().pushPose();
        g.pose().translate(Math.round(16 * (1 - in)), 0, 0);
        try {
            y = switch (page) {
                case SEARCH -> search(g, y, cx, my);
                case QUOTE -> quotePage(g, y, cx, my);
                case FRIEND -> friendPage(g, y, cx, my);
                default -> edit(g, y, cx, my);
            };
        } finally {
            g.pose().popPose();
        }
        limit(y - start - (clipBottom - y0 - 4));
        fill(g, 0, 0, W, y0 - 1, bg());
        boolean ob = in(0, TOP, 60, 12, mx, my);
        int c = ob ? AMBER : strong();
        glyph(g, OsAtlas.G_CHEV_L, 5, TOP + 2, c);
        text(g, tr("os.retrotech.taxi.back"), 12, TOP + 2, c, true, 60);
        if (scroll > 2) fill(g, 0, y0 - 2, W, 1, Theme.SEP);
        fixed(0, TOP, 70, 12, this::back);
        if (foot == 0) return;
        fill(g, 0, H - foot, W, foot, bg());
        if (max > scroll + 2) fill(g, 0, H - foot, W, 1, Theme.SEP);
        if (page == Page.QUOTE) orderButton(g, mx, my);
        else editButtons(g, mx, my);
    }

    private void limit(float m) {
        max = Math.max(0, m);
        target = Math.max(0, Math.min(max, target));
    }

    private void hit(int x, int y, int w, int h, Runnable r) {
        hits.add(new Hit(x, y, w, h, false, r));
    }

    private void fixed(int x, int y, int w, int h, Runnable r) {
        hits.add(new Hit(x, y, w, h, true, r));
    }

    private void toast(GuiGraphics g) {
        float age = (System.nanoTime() - toastAt) / 1e9F;
        float live = 3.2F + Math.max(0, toast.length() - 24) * 0.05F;          // длинную фразу держим дольше
        if (toast.isEmpty() || age > live) return;
        int left = talk ? 21 : 0;
        List<String> l = Wrap.clamp(toast, W - 24 - left, false, 7);
        int h = Math.max(l.size() * 10 + 8, talk ? 24 : 0), y = Math.round(TOP + 2 - (1 - Math.min(1, Math.min(age / 0.2F, (live - age) / 0.25F))) * (h + 18));
        rect(g, 6, y, W - 12, h, 7, 0xF0222329);
        if (talk) portrait(g, 10, y + (h - 16) / 2);
        for (int i = 0; i < l.size(); i++) {
            int ty = y + (h - l.size() * 10) / 2 + 1 + i * 10;
            if (talk) text(g, l.get(i), 31, ty, Theme.WHITE, false, W - 39);
            else textCentered(g, l.get(i), W / 2, ty, Theme.WHITE, false, W - 20);
        }
    }

    /** Большая кнопка. */
    private void button(GuiGraphics g, int x, int y, int w, int h, String label, int color, int ink, boolean on, int mx, int my, Runnable r) {
        boolean ob = on && in(x, y, w, h, mx, my);
        rect(g, x, y, w, h, 7, on ? ob ? Theme.mix(color, 0xFF808080, 0.18F) : color : Theme.CONTROL);
        textCentered(g, label, x + w / 2, y + (h - 8) / 2, on ? ink : Theme.TEXT3, true, w - 6);
        if (on) fixed(x, y, w, h, r);
    }

    // ------------------------------------------------------------------ карта
    /** Нарисованный город: кварталы, парк, река и дороги, по которым ездят такси. pin: 0 — просто так, 1 — точка игрока. */
    private static void map(GuiGraphics g, int y0, int w, int h, int pin) {
        boolean d = Theme.dark;
        int land = d ? 0xFF24262C : 0xFFEDEBE4, block = d ? 0xFF2D3037 : 0xFFE2DFD6, road = d ? 0xFF43464F : 0xFFFFFFFF, park = d ? 0xFF25392B : 0xFFCDE6BE, water = d ? 0xFF1E3345 : 0xFFB4D8F2;
        fill(g, 0, y0, w, h, land);
        int[] cols = {-6, 20, 47, 78, 104, 132}, rows = {-8, 14, 33, 55, 78, 101, 124, 147, 170};
        for (int r = 0; r + 1 < rows.length; r++) for (int c = 0; c + 1 < cols.length; c++) {
            int x = cols[c] + 3, y = rows[r] + 3, bw = cols[c + 1] - cols[c] - 6, bh = rows[r + 1] - rows[r] - 6, k = (r * 7 + c * 5) % 9;
            box(g, x, y, bw, bh, y0, w, h, k == 4 ? park : block);
            if (k == 4) for (int i = 0; i < 4; i++) box(g, x + 2 + i * 5 % Math.max(1, bw - 3), y + 2 + i * 3 % Math.max(1, bh - 3), 2, 2, y0, w, h, d ? 0xFF335040 : 0xFFA9D08F);
            else if ((k & 1) == 0) box(g, x + bw / 2, y, 1, bh, y0, w, h, land);
        }
        for (int i = 0; i < h; i++) {                                     // река наискосок
            int x = 88 + Math.round(6 * (float) Math.sin(i / 11F)) - i / 5;
            fill(g, x, y0 + i, 9, 1, water);
        }
        for (int c : cols) box(g, c, 0, 3, h, y0, w, h, road);
        for (int r : rows) box(g, 0, r, w, 3, y0, w, h, road);
        long t = System.nanoTime() / 1_000_000L;
        for (int i = 0; i < 4; i++) {
            float p = ((t / (float) (9000 + i * 2100) + i * 0.31F) % 1F) * (w + 20) - 10;
            int x = Math.round((i & 1) == 0 ? p : w - p), y = rows[1 + i * 2 % 7] + ((i & 1) == 0 ? 1 : 0);
            if (y < h - 2) mini(g, x, y0 + y, (i & 1) == 0);
        }
        if (pin == 1) dot(g, 62, y0 + 27);
    }

    private static void box(GuiGraphics g, int x, int y, int w, int h, int y0, int mw, int mh, int c) {
        int xa = Math.max(0, x), xb = Math.min(mw, x + w), ya = Math.max(0, y), yb = Math.min(mh, y + h);
        if (xb > xa && yb > ya) fill(g, xa, y0 + ya, xb - xa, yb - ya, c);
    }

    /** Машинка на карте, вид сверху. */
    private static void mini(GuiGraphics g, int x, int y, boolean right) {
        fill(g, x, y, 5, 3, YELLOW);
        fill(g, x + 2, y + 1, 1, 1, INK);
        fill(g, right ? x + 4 : x, y, 1, 3, 0xFFFFF0B8);
    }

    private static void dot(GuiGraphics g, int x, int y) {
        float p = (System.nanoTime() / 1_000_000L % 1800) / 1800F;
        int r = Math.round(6 + p * 12);
        disc(g, x - r / 2, y - r / 2, r, Theme.alpha(0xFF3E95F0, (int) (70 * (1 - p))));
        disc(g, x - 5, y - 5, 10, 0xFFFFFFFF);
        disc(g, x - 3, y - 3, 6, 0xFF3E95F0);
    }

    // ------------------------------------------------------------------ главная
    private void home(GuiGraphics g, int mx, int my, float in) {
        map(g, 0, W, SHEET + 12, 1);
        int y = Math.max(TOP, SHEET - Math.round(scroll)) + Math.round(20 * (1 - in)), top = SHEET - Math.round(scroll);
        clipTop = Math.max(TOP, top);
        clipBottom = H;
        int cx = my >= clipTop ? mx : -999;
        sheet(g, y);
        int yy = top + Math.round(20 * (1 - in)) + 7, start = yy;
        yy = asks(g, yy, cx, my);
        // куда едем
        if (vis(yy, 18)) {
            boolean ob = in(6, yy, W - 12, 18, cx, my);
            rect(g, 6, yy, W - 12, 18, 7, ob ? Theme.CONTROL2 : Theme.CARD);
            glyph(g, OsAtlas.G_SEARCH, 12, yy + 5, Theme.TEXT2);
            text(g, tr("os.retrotech.taxi.where"), 25, yy + 5, Theme.TEXT, true, W - 40);
        }
        hit(6, yy, W - 12, 18, () -> {
            text.setLength(0);
            go(Page.SEARCH);
        });
        yy += 22;
        // домой
        int far = st.getInt("home");
        boolean ok = far >= 0, ob = in(6, yy, W - 12, 22, cx, my);
        rect(g, 6, yy, W - 12, 22, 8, ob ? Theme.mix(strong(), 0xFF808080, 0.2F) : strong());
        rect(g, 10, yy + 4, 14, 14, 4, YELLOW);
        glyphCentered(g, OsAtlas.G_HOME, 17, yy + 11, INK);
        if (ok) {
            text(g, tr("os.retrotech.taxi.home"), 29, yy + 7, onStrong(), true, 50);
            textRight(g, dist(far), W - 12, yy + 7, Theme.alpha(onStrong(), 0xB0), false, 44);
        } else {
            text(g, tr("os.retrotech.taxi.home"), 29, yy + 2, onStrong(), true, 80);
            text(g, tr(far == -2 ? "os.retrotech.taxi.otherworld" : "os.retrotech.taxi.nobed"), 29, yy + 12, Theme.alpha(onStrong(), 0xB0), false, W - 42);
        }
        hit(6, yy, W - 12, 22, () -> {
            if (ok) quote("home", "", tr("os.retrotech.taxi.home"));
            else say(tr(far == -2 ? "os.retrotech.taxi.e.dim" : "os.retrotech.taxi.e.nobed"));
        });
        yy += 26;
        yy = tabs(g, yy, cx, my);
        yy = switch (tab) {
            case 1 -> stops(g, yy, cx, my, "");
            case 2 -> friends(g, yy, cx, my, "");
            default -> places(g, yy, cx, my, "", true);
        };
        limit(yy - start - (H - SHEET - 12));
        if (top < TOP) fill(g, 0, 0, W, TOP, bg());                        // прокрученное уходит под строку состояния
    }

    private static void sheet(GuiGraphics g, int y) {
        rect(g, 0, y - 1, W, H - y + 12, 9, Theme.alpha(0xFF000000, 0x18));
        rect(g, 0, y, W, H - y + 12, 9, bg());
        rect(g, W / 2 - 8, y + 2, 16, 2, 1, Theme.CONTROL2);
    }

    private boolean vis(int y, int h) {
        return y + h > 0 && y < H;
    }

    /** Кто-то просится в гости или зовёт к себе. */
    private int asks(GuiGraphics g, int y, int mx, int my) {
        for (Tag e : st.getList("asks", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e;
            List<String> l = Wrap.clamp(tr(c.getBoolean("fetch") ? "os.retrotech.taxi.ask.fetch" : "os.retrotech.taxi.ask.visit", c.getString("name")), W - 26, false, 2);
            int h = l.size() * 10 + 24;
            rect(g, 6, y, W - 12, h, 8, Theme.CARD);
            rect(g, 6, y + 5, 2, h - 10, 1, AMBER);
            for (int i = 0; i < l.size(); i++) text(g, l.get(i), 13, y + 5 + i * 10, Theme.TEXT, false, W - 24);
            int by = y + l.size() * 10 + 7, bw = (W - 32) / 2;
            String who = c.getString("id");
            for (int i = 0; i < 2; i++) {
                boolean yes = i == 0;
                int x = 13 + i * (bw + 5);
                boolean ob = in(x, by, bw, 13, mx, my);
                rect(g, x, by, bw, 13, 5, yes ? ob ? Theme.mix(YELLOW, 0xFFFFFFFF, 0.3F) : YELLOW : ob ? Theme.CONTROL2 : Theme.CONTROL);
                textCentered(g, tr(yes ? "os.retrotech.taxi.yes" : "os.retrotech.taxi.no"), x + bw / 2, by + 3, yes ? INK : Theme.TEXT, true, bw);
                hit(x, by, bw, 13, () -> {
                    PhoneOs.click(yes ? 1.6F : 1.1F);
                    act("a", yes ? "yes" : "no", "id", who);
                });
            }
            y += h + 4;
        }
        return y;
    }

    /** Переключатель: выбранная вкладка раскрыта с названием, остальные — значки. */
    private int tabs(GuiGraphics g, int y, int mx, int my) {
        Sprite[] ic = {OsAtlas.G_PIN, OsAtlas.G_BUS, OsAtlas.G_PEOPLE};
        String[] key = {"places", "stops", "friends"};
        int wide = W - 12 - (tab == 0 ? 3 : 2) * 21, x = 6;
        for (int i = 0; i < 3; i++) {
            int w = i == tab ? wide : 18, n = i;
            boolean ob = in(x, y, w, 15, mx, my);
            rect(g, x, y, w, 15, 7, i == tab ? Theme.dark ? 0xFF3C3420 : 0xFFFFEBB4 : ob ? Theme.CONTROL2 : Theme.CONTROL);
            int c = i == tab ? Theme.dark ? YELLOW : 0xFF6E4C00 : Theme.TEXT2;
            if (i == tab) {
                String s = tr("os.retrotech.taxi.tab." + key[i]);
                int tw = ic[i].w() + 4 + width(s, false), at = x + (w - tw) / 2;
                glyph(g, ic[i], at, y + (15 - ic[i].h()) / 2, c);
                text(g, s, at + ic[i].w() + 4, y + 4, c, false, 62);
            } else glyphCentered(g, ic[i], x + w / 2, y + 7, c);
            hit(x, y, w, 15, () -> {
                if (tab != n) PhoneOs.click(1.4F);
                tab = n;
            });
            x += w + 3;
        }
        if (tab == 0) {
            rect(g, x, y, 18, 15, 7, in(x, y, 18, 15, mx, my) ? Theme.mix(YELLOW, 0xFFFFFFFF, 0.3F) : YELLOW);
            glyphCentered(g, OsAtlas.G_PLUS, x + 9, y + 7, INK);
            hit(x, y, 18, 15, () -> openEdit(null));
        }
        return y + 19;
    }

    static String dist(int m) {
        return m < 1000 ? tr("os.retrotech.taxi.m", m) : tr("os.retrotech.taxi.km", m >= 10000 ? String.valueOf(m / 1000) : String.format(Locale.ROOT, "%.1f", m / 1000F));
    }

    private static Sprite placeIcon(int i) {
        return switch (Math.floorMod(i, 6)) {
            case 0 -> OsAtlas.G_HOME;
            case 1 -> OsAtlas.G_BAG;
            case 2 -> OsAtlas.G_FARM;
            case 3 -> OsAtlas.G_MINE;
            case 4 -> OsAtlas.G_HEART;
            default -> OsAtlas.G_STAR;
        };
    }

    /** Строка списка: значок на цветной плитке, название, расстояние. */
    private int row(GuiGraphics g, int y, Sprite ic, int color, String name, int far, boolean pen, boolean sep, int mx, int my, Runnable open, Runnable editRun) {
        int h = ROW;
        if (vis(y, h)) {
            if (in(6, y, W - 12, h, mx, my)) fill(g, 6, y + 1, W - 12, h - 2, Theme.HOVER);
            rect(g, 10, y + 4, 15, 15, 5, color);
            glyphCentered(g, ic, 17, y + 11, Theme.WHITE);
            text(g, name, 30, y + 2, far == -2 ? Theme.TEXT3 : Theme.TEXT, false, W - 38 - (pen ? 12 : 0));
            text(g, far == -2 ? tr("os.retrotech.taxi.otherworld") : far >= 0 ? dist(far) : "", 30, y + 12, Theme.TEXT3, false, 70);
            if (pen) glyph(g, OsAtlas.G_PEN, W - 19, y + 8, Theme.TEXT3);
            if (sep) fill(g, 30, y + h - 1, W - 36, 1, Theme.SEP);
        }
        hit(6, y, W - 12, h, open);
        if (pen) hit(W - 24, y, 18, h, editRun);
        return y + h;
    }

    private int note(GuiGraphics g, int y, String s) {
        List<String> l = Wrap.clamp(s, W - 26, false, 4);
        rect(g, 6, y, W - 12, l.size() * 10 + 10, 7, Theme.CARD);
        for (int i = 0; i < l.size(); i++) textCentered(g, l.get(i), W / 2, y + 6 + i * 10, Theme.TEXT2, false, W - 20);
        return y + l.size() * 10 + 14;
    }

    private int places(GuiGraphics g, int y, int mx, int my, String find, boolean add) {
        List<CompoundTag> mine = new ArrayList<>(), all = new ArrayList<>();
        for (Tag e : st.getList("places", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e;
            if (!match(c.getString("name"), find)) continue;
            (c.getBoolean("mine") && !c.getBoolean("shared") ? mine : all).add(c);
        }
        if (add) {
            if (mine.isEmpty() && all.isEmpty()) return note(g, y, tr("os.retrotech.taxi.noplaces"));
        }
        for (int part = 0; part < 2; part++) {
            List<CompoundTag> l = part == 0 ? mine : all;
            if (l.isEmpty()) continue;
            l.sort((a, b) -> Integer.compare(order(a), order(b)));
            if (!mine.isEmpty() && !all.isEmpty()) {
                text(g, tr(part == 0 ? "os.retrotech.taxi.mine" : "os.retrotech.taxi.shared"), 9, y, Theme.TEXT2, true, W - 18);
                y += 11;
            }
            rect(g, 6, y, W - 12, l.size() * ROW, 7, Theme.CARD);
            for (int i = 0; i < l.size(); i++) {
                CompoundTag c = l.get(i);
                y = row(g, y, placeIcon(c.getInt("icon")), TINT[Math.floorMod(c.getInt("icon"), 6)], c.getString("name"), c.getInt("far"), c.getBoolean("edit") && find.isEmpty(), i < l.size() - 1, mx, my,
                        () -> pick(c.getInt("far"), "place", c.getInt("id") + "", c.getString("name")), () -> openEdit(c));
            }
            y += 5;
        }
        return y;
    }

    private static int order(CompoundTag c) {
        return c.getInt("far") < 0 ? 1 << 28 : c.getInt("far");
    }

    private void pick(int far, String kind, String id, String name) {
        if (far == -2) say(tr("os.retrotech.taxi.e.dim"));
        else quote(kind, id, name);
    }

    private static boolean match(String s, String find) {
        return find.isEmpty() || s.toLowerCase(Locale.ROOT).contains(find.toLowerCase(Locale.ROOT));
    }

    private int stops(GuiGraphics g, int y, int mx, int my, String find) {
        List<CompoundTag> l = new ArrayList<>();
        for (Tag e : st.getList("stops", Tag.TAG_COMPOUND)) if (match(((CompoundTag) e).getString("name"), find)) l.add((CompoundTag) e);
        if (l.isEmpty()) return find.isEmpty() ? note(g, y, tr("os.retrotech.taxi.nostops")) : y;
        l.sort((a, b) -> Integer.compare(order(a), order(b)));
        rect(g, 6, y, W - 12, l.size() * ROW, 7, Theme.CARD);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag c = l.get(i);
            y = row(g, y, OsAtlas.G_BUS, 0xFF000000 | c.getInt("color"), c.getString("name"), c.getInt("far"), false, i < l.size() - 1, mx, my, () -> pick(c.getInt("far"), "stop", c.getInt("id") + "", c.getString("name")), null);
        }
        return y + 5;
    }

    private static PlayerInfo info(String id) {
        var con = Minecraft.getInstance().getConnection();
        try {
            return con == null ? null : con.getPlayerInfo(java.util.UUID.fromString(id));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static void face(GuiGraphics g, String id, int x, int y, int size) {
        PlayerInfo p = info(id);
        if (p != null) playerFace(g, p.getSkin(), x, y, size);
        else rect(g, x, y, size, size, 2, Theme.CONTROL2);
    }

    private int friends(GuiGraphics g, int y, int mx, int my, String find) {
        List<CompoundTag> l = new ArrayList<>();
        for (Tag e : st.getList("friends", Tag.TAG_COMPOUND)) if (match(((CompoundTag) e).getString("name"), find)) l.add((CompoundTag) e);
        if (l.isEmpty()) return find.isEmpty() ? note(g, y, tr("os.retrotech.taxi.nofriends")) : y;
        rect(g, 6, y, W - 12, l.size() * ROW, 7, Theme.CARD);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag c = l.get(i);
            int s = Math.max(c.getInt("visit"), c.getInt("fetch"));
            if (vis(y, ROW)) {
                if (in(6, y, W - 12, ROW, mx, my)) fill(g, 6, y + 1, W - 12, ROW - 2, Theme.HOVER);
                face(g, c.getString("id"), 10, y + 3, 16);
                text(g, c.getString("name"), 31, y + 7, Theme.TEXT, false, W - 47 - (s > 0 ? 13 : 0));
                if (s == 2) glyph(g, OsAtlas.G_CHECK, W - 26, y + 8, GREEN);
                else if (s == 1) dots(g, W - 28, y + 11, AMBER);
                glyph(g, OsAtlas.G_CHEV_R, W - 14, y + 8, Theme.TEXT3);
                if (i < l.size() - 1) fill(g, 31, y + ROW - 1, W - 37, 1, Theme.SEP);
            }
            hit(6, y, W - 12, ROW, () -> {
                friend = c.getString("id");
                friendName = c.getString("name");
                go(Page.FRIEND);
            });
            y += ROW;
        }
        return y + 5;
    }

    /** Три прыгающие точки: ждём. */
    private static void dots(GuiGraphics g, int x, int y, int color) {
        long t = System.nanoTime() / 1_000_000L;
        for (int i = 0; i < 3; i++) fill(g, x + i * 4, y - (t / 160 % 4 == i ? 1 : 0), 2, 2, color);
    }

    // ------------------------------------------------------------------ поиск
    private int search(GuiGraphics g, int y, int mx, int my) {
        rect(g, 6, y, W - 12, 18, 7, Theme.CARD);
        outline(g, 6, y, W - 12, 18, 7, AMBER);
        glyph(g, OsAtlas.G_SEARCH, 12, y + 5, Theme.TEXT2);
        field(g, 25, y + 5, W - 40, tr("os.retrotech.taxi.where"));
        y += 22;
        String f = text.toString().strip();
        int was = y;
        y = places(g, y, mx, my, f, false);
        if (!f.isEmpty() || !st.getList("stops", Tag.TAG_COMPOUND).isEmpty()) y = stops(g, y, mx, my, f.isEmpty() ? " " : f);
        if (!f.isEmpty()) y = friends(g, y, mx, my, f);
        return y == was ? note(g, y, tr(f.isEmpty() ? "os.retrotech.taxi.noplaces" : "os.retrotech.taxi.nothing")) : y;
    }

    private void field(GuiGraphics g, int x, int y, int w, String hint) {
        boolean caret = System.nanoTime() / 500_000_000L % 2 == 0;
        if (text.isEmpty()) {
            if (caret) fill(g, x, y - 1, 1, 10, AMBER);
            text(g, hint, x + 2, y, Theme.TEXT3, false, w);
            return;
        }
        String s = text.toString();
        while (width(s, false) > w && s.length() > 1) s = s.substring(1);       // видно конец того, что печатают
        text(g, s, x, y, Theme.TEXT, false, w + 6);
        if (caret) fill(g, x + width(s, false) + 1, y - 1, 1, 10, AMBER);
    }

    // ------------------------------------------------------------------ смета
    private String price(long n) {
        return st.getBoolean("cash") ? String.format(Locale.ROOT, "$%d.%02d", n / 100, n % 100) : String.valueOf(n);
    }

    private int quotePage(GuiGraphics g, int y, int mx, int my) {
        CompoundTag q = quoted();
        String bad = q.getString("bad");
        int near = q.isEmpty() ? -2 : q.getInt("near"), far = q.isEmpty() ? -2 : q.getInt("far");
        // откуда и куда
        rect(g, 6, y, W - 12, 47, 8, Theme.CARD);
        disc(g, 12, y + 7, 7, strong());
        disc(g, 14, y + 9, 3, Theme.CARD);
        for (int i = 0; i < 4; i++) fill(g, 15, y + 17 + i * 3, 1, 2, Theme.TEXT3);
        fill(g, 12, y + 30, 7, 7, strong());
        fill(g, 14, y + 32, 3, 3, Theme.CARD);
        boolean call = kind.equals("call");
        text(g, call ? friendName : tr("os.retrotech.taxi.here"), 25, y + 4, Theme.TEXT, true, W - 37);
        if (bad.isEmpty()) text(g, near == -2 ? tr("os.retrotech.taxi.near.wait") : near == -1 ? tr("os.retrotech.taxi.near.none") : tr("os.retrotech.taxi.near.ok", near), 25, y + 14, near == -1 ? RED : Theme.TEXT2, false, W - 35);
        fill(g, 25, y + 25, W - 37, 1, Theme.SEP);
        text(g, call ? tr("os.retrotech.taxi.here") : quoteName, 25, y + 27, Theme.TEXT, true, W - 37);
        if (bad.isEmpty()) text(g, far == -2 ? tr("os.retrotech.taxi.far.wait") : far == -1 ? tr("os.retrotech.taxi.far.none") : tr("os.retrotech.taxi.far.ok", far), 25, y + 37, Theme.TEXT2, false, W - 35);
        y += 51;
        if (!bad.isEmpty()) return note(g, y, tr("os.retrotech.taxi.e." + bad));
        // машина и цена
        rect(g, 6, y, W - 12, 34, 8, Theme.CARD);
        sprite(g, OsAtlas.TAXI_CAR, 5, y - 2);
        if (q.isEmpty()) dots(g, 88, y + 16, Theme.TEXT3);
        else {
            long n = q.getLong("price");
            if (st.getBoolean("free")) textRight(g, tr("os.retrotech.taxi.free"), W - 11, y + 7, Theme.TEXT, true, 52);
            else if (st.getBoolean("cash")) {
                String s = price(n);
                boolean big = width(s, true) * 2 <= 52;
                if (big) textBig(g, s, W - 11 - width(s, true) * 2, y + 4, Theme.TEXT, 2, true, 60);
                else textRight(g, s, W - 11, y + 8, Theme.TEXT, true, 52);
            } else {
                String s = String.valueOf(n);
                textBig(g, s, W - 26 - width(s, true) * 2, y + 4, Theme.TEXT, 2, true, 40);
                item(g, EMERALD, W - 23, y + 5, 12);
            }
            textRight(g, dist(q.getInt("blocks")), W - 11, y + 22, Theme.TEXT2, false, 50);
        }
        y += 38;
        // чем платить
        if (!st.getBoolean("free")) {
            if (st.getBoolean("cash")) {
                long c = st.getLong("card"), w = st.getLong("wallet");
                int bw = (W - 15) / 2;
                boolean useCard = card && c >= 0;
                for (int i = 0; i < 2; i++) {
                    boolean isCard = i == 0, on = isCard == useCard;
                    int x = 6 + i * (bw + 3);
                    long have = isCard ? c : w;
                    rect(g, x, y, bw, 25, 7, Theme.CARD);
                    if (on) outline(g, x, y, bw, 25, 7, AMBER);
                    textCentered(g, tr(isCard ? "os.retrotech.taxi.card" : "os.retrotech.taxi.cash"), x + bw / 2, y + 4, isCard && c < 0 ? Theme.TEXT3 : Theme.TEXT, false, bw - 4);
                    textCentered(g, have < 0 ? tr("os.retrotech.taxi.nocard") : price(have), x + bw / 2, y + 14, Theme.TEXT3, false, bw - 4);
                    if (have >= 0) hit(x, y, bw, 25, () -> {
                        PhoneOs.click(1.4F);
                        card = isCard;
                    });
                }
                y += 28;
            } else {
                rect(g, 6, y, W - 12, 16, 7, Theme.CARD);
                text(g, tr("os.retrotech.taxi.have", st.getLong("wallet")), 12, y + 4, Theme.TEXT2, false, W - 40);
                item(g, EMERALD, W - 24, y + 2, 12);
                y += 19;
            }
            y = toggle(g, y, tr("os.retrotech.taxi.split"), split, mx, my, () -> split = !split);
        }
        PhonePrefs.P p = PhonePrefs.get(Phone.key());
        return toggle(g, y, tr("os.retrotech.taxi.radio"), p.taxiRadio, mx, my, () -> {
            p.taxiRadio = !p.taxiRadio;
            PhonePrefs.save();
        });
    }

    private int toggle(GuiGraphics g, int y, String label, boolean on, int mx, int my, Runnable r) {
        rect(g, 6, y, W - 12, 16, 7, in(6, y, W - 12, 16, mx, my) ? Theme.mix(Theme.CARD, Theme.CONTROL, 0.5F) : Theme.CARD);
        text(g, label, 12, y + 4, Theme.TEXT, false, W - 42);
        rect(g, W - 28, y + 4, 16, 9, 4, on ? GREEN : Theme.CONTROL2);
        disc(g, on ? W - 20 : W - 27, y + 5, 7, 0xFFFFFFFF);
        hit(6, y, W - 12, 16, () -> {
            PhoneOs.click(1.4F);
            r.run();
        });
        return y + 19;
    }

    private boolean poor(long n) {
        if (st.getBoolean("free")) return false;
        long c = st.getLong("card");
        return (st.getBoolean("cash") && card && c >= 0 ? c : st.getLong("wallet")) < n;
    }

    private void orderButton(GuiGraphics g, int mx, int my) {
        CompoundTag q = quoted();
        boolean wait = waiting() || sent && System.nanoTime() - sentAt < 4e9, none = !wait && (q.getInt("near") < 0 || !q.getString("bad").isEmpty()), poor = !wait && poor(q.getLong("price"));
        if (wait) {
            rect(g, 6, H - 21, W - 12, 17, 7, Theme.CONTROL);
            dots(g, W / 2 - 5, H - 13, Theme.TEXT2);
            return;
        }
        String s = none ? tr(q.getString("bad").isEmpty() ? "os.retrotech.taxi.near.none" : "os.retrotech.taxi.order") : poor ? tr("os.retrotech.taxi.e.poor") : tr(q.getInt("wait") > 0 ? "os.retrotech.taxi.line" : "os.retrotech.taxi.order");
        button(g, 6, H - 21, W - 12, 17, s, strong(), onStrong(), !none && !poor, mx, my, () -> {
            PhoneOs.click(1.7F);
            sent = true;
            sentAt = System.nanoTime();
            radio = PhonePrefs.get(Phone.key()).taxiRadio;
            int pay = !st.getBoolean("cash") ? 3 : card && st.getLong("card") >= 0 ? 2 : 1;
            act("a", "order", "pay", pay, "split", split);
        });
    }

    // ------------------------------------------------------------------ друг
    private int friendPage(GuiGraphics g, int y, int mx, int my) {
        CompoundTag f = null;
        for (Tag e : st.getList("friends", Tag.TAG_COMPOUND)) if (((CompoundTag) e).getString("id").equals(friend)) f = (CompoundTag) e;
        face(g, friend, W / 2 - 12, y + 2, 24);
        textCentered(g, friendName, W / 2, y + 30, Theme.TEXT, true, W - 16);
        y += 43;
        if (f == null) return note(g, y, tr("os.retrotech.taxi.e.gone"));
        if (!f.getBoolean("here")) return note(g, y, tr("os.retrotech.taxi.far_away"));
        for (int i = 0; i < 2; i++) {
            boolean fetch = i == 1;
            int s = f.getInt(fetch ? "fetch" : "visit");
            List<String> l = Wrap.clamp(tr(fetch ? "os.retrotech.taxi.fetch" : "os.retrotech.taxi.visit"), W - 50, true, 2);
            List<String> sub = Wrap.clamp(tr(s == 2 ? "os.retrotech.taxi.agreed" : s == 1 ? "os.retrotech.taxi.asked" : "os.retrotech.taxi.askfirst"), W - 50, false, 2);
            int h = 10 + (l.size() + sub.size()) * 10;
            boolean ob = in(6, y, W - 12, h, mx, my);
            rect(g, 6, y, W - 12, h, 8, ob ? Theme.mix(Theme.CARD, Theme.CONTROL, 0.5F) : Theme.CARD);
            if (s == 2) outline(g, 6, y, W - 12, h, 8, GREEN);
            rect(g, 11, y + h / 2 - 8, 16, 16, 5, s == 2 ? GREEN : YELLOW);
            glyphCentered(g, fetch ? OsAtlas.G_IN : OsAtlas.G_SEND, 19, y + h / 2, s == 2 ? Theme.WHITE : INK);
            int ty = y + 5;
            for (String line : l) {
                text(g, line, 32, ty, Theme.TEXT, true, W - 44);
                ty += 10;
            }
            for (String line : sub) {
                text(g, line, 32, ty, s == 2 ? GREEN : Theme.TEXT2, false, W - 44);
                ty += 10;
            }
            hit(6, y, W - 12, h, () -> {
                if (s == 2) quote(fetch ? "call" : "friend", friend, friendName);
                else if (s == 0) {
                    PhoneOs.click(1.5F);
                    act("a", "ask", "id", friend, "fetch", fetch);
                }
            });
            y += h + 4;
        }
        return y;
    }

    // ------------------------------------------------------------------ своё место
    private void openEdit(CompoundTag c) {
        text.setLength(0);
        editId = c == null ? -1 : c.getInt("id");
        icon = c == null ? 5 : c.getInt("icon");
        shared = c != null && c.getBoolean("shared");
        if (c != null) text.append(c.getString("name"));
        else act("a", "here");
        go(Page.EDIT);
    }

    private int edit(GuiGraphics g, int y, int mx, int my) {
        text(g, tr(editId < 0 ? "os.retrotech.taxi.new" : "os.retrotech.taxi.edit"), 8, y, Theme.TEXT, true, W - 16);
        y += 13;
        rect(g, 6, y, W - 12, 18, 7, Theme.CARD);
        outline(g, 6, y, W - 12, 18, 7, AMBER);
        field(g, 12, y + 5, W - 26, tr("os.retrotech.taxi.name"));
        y += 22;
        for (int i = 0; i < 6; i++) {
            int x = 6 + i * 19, n = i;
            if (i == icon) rect(g, x - 1, y - 1, 19, 19, 6, strong());
            rect(g, x, y, 17, 17, 5, in(x, y, 17, 17, mx, my) ? Theme.mix(TINT[i], 0xFFFFFFFF, 0.2F) : TINT[i]);
            glyphCentered(g, placeIcon(i), x + 8, y + 8, Theme.WHITE);
            hit(x - 1, y - 1, 19, 19, () -> {
                PhoneOs.click(1.3F + n * 0.05F);
                icon = n;
            });
        }
        y += 22;
        y = toggle(g, y, tr("os.retrotech.taxi.all"), shared, mx, my, () -> shared = !shared);
        if (editId < 0) {
            int r = st.contains("here") ? st.getInt("here") : -2;
            glyph(g, OsAtlas.G_PIN, 9, y + 1, r == -1 ? RED : r >= 0 ? GREEN : Theme.TEXT3);
            text(g, r == -2 ? tr("os.retrotech.taxi.near.wait") : r == -1 ? tr("os.retrotech.taxi.near.none") : tr("os.retrotech.taxi.near.ok", r), 19, y + 1, r == -1 ? RED : Theme.TEXT2, false, W - 26);
            y += 14;
        } else {
            textCentered(g, tr(sure ? "os.retrotech.taxi.sure" : "os.retrotech.taxi.delete"), W / 2, y + 3, RED, true, W - 16);
            hit(6, y, W - 12, 14, () -> {
                PhoneOs.click(0.9F);
                if (!sure) {
                    sure = true;
                    return;
                }
                act("a", "delete", "id", editId);
                show(Page.HOME);
            });
            y += 16;
        }
        return y;
    }

    private void editButtons(GuiGraphics g, int mx, int my) {
        button(g, 6, H - 21, W - 12, 17, tr("os.retrotech.taxi.save"), strong(), onStrong(), !text.toString().isBlank(), mx, my, this::save);
    }

    private void save() {
        String n = text.toString().strip();
        if (n.isEmpty()) return;
        PhoneOs.click(1.6F);
        if (editId < 0) act("a", "add", "name", n, "icon", icon, "shared", shared);
        else act("a", "edit", "id", editId, "name", n, "icon", icon, "shared", shared);
        tab = 0;
        show(Page.HOME);
    }

    // ------------------------------------------------------------------ поездка
    private void ride(GuiGraphics g, int mx, int my, float in) {
        CompoundTag r = st.getCompound("ride");
        String s = r.getString("st");
        boolean main = r.getBoolean("main"), can = r.getBoolean("payer") || main;
        int mh = 74;
        map(g, 0, W, mh + 10, 0);
        // дорога, по которой машина едет к точке игрока
        int ry = 44, dotX = 98;
        fill(g, 0, ry, W, 9, Theme.dark ? 0xFF565A66 : 0xFFFFFFFF);
        for (int x = -8 + (int) (System.nanoTime() / 60_000_000L % 8); x < W; x += 8) fill(g, x, ry + 4, 4, 1, Theme.dark ? 0xFF7A7F8C : 0xFFD9D4C6);
        float k = s.equals("here") ? 0 : s.equals("coming") && r.contains("dist") ? Math.min(1, r.getInt("dist") / 46F) : s.equals("go") ? 0.45F : 1;
        car += (k - car) * 0.06F;
        int cx = Math.round((dotX - 34) * (1 - car) + 2);
        if (!s.equals("go")) {
            for (int x = cx + 28; x < dotX - 6; x += 4) fill(g, x, ry + 4, 2, 1, AMBER);
            dot(g, dotX, ry + 4);
        }
        if (!s.equals("queue")) {
            int bob = s.equals("here") ? 0 : System.nanoTime() / 220_000_000L % 2 == 0 ? 0 : 1;
            sprite(g, OsAtlas.TAXI_SIDE, cx, ry - 5 + bob);
        }
        int y = mh + Math.round(24 * (1 - in));
        sheet(g, y);
        clipTop = 0;
        clipBottom = H;
        y += 8;
        String head = tr("os.retrotech.taxi.st." + s), sub = s.equals("coming") ? r.getInt("eta") > 0 ? tr("os.retrotech.taxi.st.eta", r.getInt("eta")) : tr("os.retrotech.taxi.st.soon") : s.equals("queue") ? tr("os.retrotech.taxi.st.queue2")
                : s.equals("here") ? tr("os.retrotech.taxi.st.here2") : tr("os.retrotech.taxi.st.go2", place(r.getString("name")));
        if (!main && !s.equals("go")) sub = tr("os.retrotech.taxi.st.for", r.getString("who"));
        text(g, head, 8, y, Theme.TEXT, true, W - 16);
        List<String> l = Wrap.clamp(sub, W - 16, false, 2);
        for (int i = 0; i < l.size(); i++) text(g, l.get(i), 8, y + 11 + i * 10, Theme.TEXT2, false, W - 16);
        y += 13 + l.size() * 10;
        driver(g, y, r);
        y += 25;
        if (can && !s.equals("go")) button(g, 6, H - 19, W - 12, 15, tr("os.retrotech.taxi.cancel"), Theme.dark ? 0xFF3A2526 : 0xFFFFE3E1, RED, true, mx, my, () -> {
            PhoneOs.click(0.9F);
            act("a", "cancel");
        });
        limit(0);
    }

    private float car = 1;

    private static String place(String s) {
        return s.equals("@home") ? tr("os.retrotech.taxi.home") : s;
    }

    /** Карточка водителя: портрет, имя, оценка. */
    private void driver(GuiGraphics g, int y, CompoundTag r) {
        rect(g, 6, y, W - 12, 21, 8, Theme.CARD);
        portrait(g, 10, y + 2);
        text(g, name(r), 31, y + 2, Theme.TEXT, true, 84);
        String n = String.format(Locale.ROOT, "%.1f", r.getInt("stars") / 10F);
        glyph(g, OsAtlas.G_STAR, 31, y + 11, YELLOW);
        text(g, n, 34 + OsAtlas.G_STAR.w(), y + 11, Theme.TEXT2, false, 24);
    }

    /** Голова водителя спереди: квадратная, как у всех в игре. */
    private static final String[] FACE = {
            "bbbbbbbbbbbbbbbb", "bbbbbbbYYbbbbbbb", "bbbbbbYYYYbbbbbb", "BBBBBBBYYBBBBBBB", "nnnnnnnnnnnnnnnn", "hhnnnnnnnnnnnnhh",
            "hhhsssssssssshhh", "hhsssssssssssshh", "hsswwuussuuwwssh", "hsswwuussuuwwssh", "hssssssppssssssh", "sssssmmmmmmsssss",
            "ssssmmmmmmmmssss", "ssssmmssssmmssss", "ssssssssssssssss", "ssssssssssssssss"};

    private static String name(CompoundTag t) {
        return tr("os.retrotech.taxi.driver." + Math.floorMod(t.getInt("driver"), 16));
    }

    private static void portrait(GuiGraphics g, int x, int y) {
        for (int r = 0; r < FACE.length; r++) for (int c = 0; c < 16; c++) {
            int k = switch (FACE[r].charAt(c)) { case 'b' -> 0xFF2F55A0; case 'B' -> 0xFF264687; case 'Y' -> 0xFFFFC83A; case 'n' -> 0xFF1E3768; case 'h' -> 0xFF7A4A2E; case 's' -> 0xFFEDB78E; case 'w' -> 0xFFF4F6FA; case 'u' -> 0xFF3F7FC0; case 'p' -> 0xFFE09A78; case 'm' -> 0xFF6A3E26; default -> 0; };
            if (k != 0) fill(g, x + c, y + r, 1, 1, k);
        }
    }

    // ------------------------------------------------------------------ оценка
    private void rate(GuiGraphics g, int mx, int my, float in) {
        CompoundTag a = st.getCompound("after");
        map(g, 0, W, 50, 0);
        int y = 34 + Math.round(24 * (1 - in));
        sheet(g, y);
        clipTop = 0;
        clipBottom = H;
        fill(g, W / 2 - 10, y + 8, 20, 20, Theme.CONTROL2);
        portrait(g, W / 2 - 8, y + 10);
        textCentered(g, tr("os.retrotech.taxi.rate"), W / 2, y + 33, Theme.TEXT, true, W - 12);
        textCentered(g, name(a), W / 2, y + 43, Theme.TEXT2, false, W - 16);
        for (int i = 1; i <= 5; i++) {
            int x = W / 2 - 50 + (i - 1) * 20, n = i;
            boolean ob = in(x, y + 54, 20, 18, mx, my);
            glyph(g, OsAtlas.G_STAR_BIG, x + 4, y + 57 - (ob ? 1 : 0), i <= stars ? YELLOW : Theme.CONTROL2);
            fixed(x, y + 53, 20, 20, () -> {
                PhoneOs.click(1.1F + n * 0.12F);
                stars = n;
            });
        }
        y += 76;
        long t1 = a.getLong("tip1"), t2 = a.getLong("tip2");
        if (t1 > 0) {
            textCentered(g, tr("os.retrotech.taxi.tips"), W / 2, y, Theme.TEXT2, false, W - 12);
            int bw = (W - 18) / 3;
            for (int i = 0; i < 3; i++) {
                int x = 6 + i * (bw + 3), n = i;
                boolean on = tip == i, ob = in(x, y + 11, bw, 15, mx, my);
                rect(g, x, y + 11, bw, 15, 6, on ? YELLOW : ob ? Theme.CONTROL2 : Theme.CONTROL);
                String s = i == 0 ? tr("os.retrotech.taxi.notip") : price(i == 1 ? t1 : t2);
                boolean em = i > 0 && !st.getBoolean("cash");
                textCentered(g, s, x + bw / 2 - (em ? 5 : 0), y + 15, on ? INK : Theme.TEXT, false, bw - 4);
                if (em) item(g, EMERALD, x + bw / 2 + 1, y + 13, 10);
                fixed(x, y + 11, bw, 15, () -> {
                    PhoneOs.click(1.4F);
                    tip = n;
                });
            }
        }
        button(g, 6, H - 19, W - 12, 15, tr("os.retrotech.taxi.done"), strong(), onStrong(), true, mx, my, () -> {
            PhoneOs.click(1.7F);
            act("a", "rate", "stars", stars, "tip", tip, "pay", st.getLong("card") >= 0 ? 2 : 1);
            CompoundTag c = st.copy();
            c.remove("after");
            st = c;
            show(Page.HOME);
        });
        limit(0);
    }

    // ------------------------------------------------------------------ ввод
    @Override
    public boolean back() {
        if (page == Page.HOME || page == Page.RIDE) return false;
        if (page == Page.RATE) {
            act("a", "rate", "stars", 0, "tip", 0, "pay", 0);
            show(Page.HOME);
            return true;
        }
        if (page == Page.QUOTE) act("a", "unquote");
        go(page == Page.QUOTE && (kind.equals("friend") || kind.equals("call")) ? Page.FRIEND : Page.HOME);
        return true;
    }

    @Override
    public boolean wantsText() {
        return page == Page.SEARCH || page == Page.EDIT;
    }

    @Override
    public void typed(char c) {
        if (wantsText() && !st.isEmpty() && net.minecraft.util.StringUtil.isAllowedChatCharacter(c) && text.length() < NAME_MAX && !(text.isEmpty() && (c == ' ' || c == '@'))) text.append(c);
    }

    @Override
    public boolean key(int key) {
        if (!wantsText()) return false;
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE) {
            if (!text.isEmpty()) text.setLength(text.length() - 1);
            return true;
        }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
            if (page == Page.EDIT) save();
            return true;
        }
        return false;
    }

    @Override
    public void press(int x, int y) {
        pressY = y;
        pressed = true;
        moved = false;
        scrollStart = target;
    }

    @Override
    public void drag(int x, int y) {
        if (!pressed) return;
        if (Math.abs(y - pressY) > 3) moved = true;
        if (moved) target = Math.max(0, Math.min(max, scrollStart - (y - pressY)));
    }

    @Override
    public void release(int x, int y) {
        if (pressed && !moved) for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (!in(h.x, h.y, h.w, h.h, x, y) || !h.fixed && (y < clipTop || y >= clipBottom)) continue;
            h.run.run();
            break;
        }
        pressed = false;
    }

    @Override
    public void scroll(double delta) {
        target = Math.max(0, Math.min(max, target - (float) delta * 14));
    }
}

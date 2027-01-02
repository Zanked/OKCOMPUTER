package com.npclive.client.ui;

import com.npclive.client.Dolls;
import com.npclive.client.Skins;
import com.npclive.entity.Anim;
import com.npclive.entity.Resident;
import com.npclive.look.Look;
import com.npclive.look.Parts;
import com.npclive.net.Net;
import com.npclive.talk.Act;
import com.npclive.talk.Bio;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Страница жителя в бумажном альбоме: слева фото и имя, справа закладки. */
public final class Album extends Paper {
    static final int BW = 532, BH = 308, LEFT = 186, RIGHT = 332;
    private static final String[] TABS = {"sage", "rose", "sky", "must", "lav", "coral", "mint", "gray"}, ICONS = {"i_face", "i_shirt", "i_pose", "i_path", "i_talk", "i_quest", "i_when", "i_voice"},
            NAMES = {"face", "cloth", "pose", "route", "talk", "quest", "rule", "self"};
    /** На какой закладке закрыли альбом в прошлый раз. */
    private static int page;

    final Resident who;
    final Bio b;
    private final AlbumCity city;
    private int sub, frame = -1;
    private float spin = 18, spinFrom, spinMouse;
    private boolean sure, saved;
    boolean away;
    private long opened = net.minecraft.Util.getMillis();

    public Album(Resident who, Bio b) {
        this.who = who;
        this.b = b;
        city = new AlbumCity(this);
        if (b.name.isBlank() && b.job.isBlank()) for (Parts.Preset p : Parts.PRESETS) if (TMP.set(p).key().equals(b.look.key())) {
            b.name = tr("preset.npc_live." + p.id() + ".name");
            b.job = tr("preset.npc_live." + p.id() + ".job");
        }
        sound("page", 0.9F);
    }

    /** Уйти в мир ставить точки: альбом потом откроется на том же месте. */
    void leave() { away = true; }

    @Override
    protected void init() { away = false; }

    @Override
    public void removed() {
        if (away || saved) return;
        saved = true;
        Net.send(who.getId(), b.save(Minecraft.getInstance().level.registryAccess()), PacketDistributor::sendToServer);
    }

    static void order(int what, int entity, String arg) { PacketDistributor.sendToServer(new Net.Order(what, entity, arg)); }

    // ---------------------------------------------------------------- разворот
    @Override
    protected void paint(GuiGraphics g, float pt) {
        float in = Mth.clamp((net.minecraft.Util.getMillis() - opened) / 220F, 0, 1);
        in = 1 - (1 - in) * (1 - in);
        g.fill(0, 0, W, H, (int) (0x70 * in) << 24 | 0x181418);
        int x0 = (W - BW - 26) / 2, y0 = (H - BH) / 2 + Math.round((1 - in) * 30);
        for (int i = 0; i < TABS.length; i++) {
            boolean on = i == page;
            int x = x0 + BW - 6, y = y0 + 16 + i * 34, w = on ? 36 : 28;
            boolean o = over(x + 6, y, w - 6, 28);
            Ink.pic(g, "tab_" + TABS[i], x, y, w + (o && !on ? 3 : 0), 28);
            Ink.icon(g, ICONS[i], x + (on ? 20 : 15) + (o && !on ? 2 : 0), y + 14);
            tip(tr("page.npc_live." + NAMES[i]), x + 6, y, w, 28);
            if (tap(x + 6, y, w, 28) && !on) {
                page = i;
                sub = 0;
                focus = null;
                sound("page", 1);
            }
        }
        g.fill(x0 + 4, y0 + 5, x0 + BW + 4, y0 + BH + 5, 0x50181418);
        Ink.pic(g, "cover", x0, y0, BW, BH);
        Ink.pic(g, "page", x0 + 7, y0 + 7, LEFT, BH - 14);
        Ink.pic(g, "page", x0 + 7 + LEFT, y0 + 7, RIGHT, BH - 14);
        int mid = x0 + 7 + LEFT;
        for (int i = 0; i < 12; i++) {
            int a = (int) (62 * Math.pow(1 - i / 12.0, 1.6)) << 24 | 0x785C46;
            g.fill(mid - 1 - i, y0 + 8, mid - i, y0 + BH - 8, a);
            g.fill(mid + i, y0 + 8, mid + 1 + i, y0 + BH - 8, a);
        }
        left(g, x0 + 18, y0 + 18);
        int x = mid + 18, y = y0 + 18;
        switch (page) {
            case 0 -> face(g, x, y);
            case 1 -> cloth(g, x, y);
            case 2 -> pose(g, x, y);
            case 3 -> city.routes(g, x, y);
            case 4 -> city.talk(g, x, y);
            case 5 -> city.quests(g, x, y);
            case 6 -> city.rules(g, x, y);
            default -> self(g, x, y);
        }
    }

    // ---------------------------------------------------------------- слева
    private void left(GuiGraphics g, int x, int y) {
        g.fill(x + 3, y + 3, x + 115, y + 147, 0xFFD6E0D2);
        g.fill(x + 3, y + 108, x + 115, y + 147, 0xFFE6D6BE);
        begin(g, "photo", x + 6, y + 4, 106, 142, 1);
        Anim a = Anim.STAND;
        if (page == 2 && frame >= 0 && frame < b.idle.size() && b.idle.get(frame).kind == Act.Kind.ANIM) a = Anim.of(b.idle.get(frame).s);
        else for (Act q : b.idle) if (q.kind == Act.Kind.ANIM) {
            a = Anim.of(q.s);
            break;
        }
        if (over(x + 4, y + 4, 110, 142) && clicked) {
            drag("spin");
            spinFrom = spin;
            spinMouse = (float) mx;
        }
        if (dragging("spin")) spin = spinFrom + (float) (mx - spinMouse) * 1.6F;
        if (Skins.ready(b.look, 0)) Dolls.draw(g, "photo", b.look, a, Math.max(0, Parts.FACES.indexOf(b.face)), b.main, b.off, b.head, x + 59, y + 134, 55 * b.size / Math.max(1, b.size / 1.12F), spin, 5, Dolls.age());
        end(g);
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        Ink.pic(g, "photo", x, y, 118, 150);
        Ink.pic(g, "tape", x + 39, y - 6, 40, 11);
        // ростомер: карандаш ставит отметку
        int rx = x + 128, ry = y;
        Ink.pic(g, "ruler", rx, ry, 20, 150);
        for (int i = 0; i <= 17; i++) {
            int yy = ry + 146 - i * 8, q = i % 2 == 0 ? 8 : 4;
            g.fill(rx + 1, yy, rx + 1 + q, yy + 1, 0xFF000000 | Ink.INK);
        }
        if (tap(rx, ry, 26, 150)) drag("size");
        if (dragging("size")) b.size = Mth.clamp(Math.round((0.3 + (ry + 146 - my) / 8 * 0.1) * 20) / 20F, 0.3F, 2);
        float py = ry + 146 - (b.size - 0.3F) * 80;
        Ink.pic(g, "pencil", rx + 6, py - 3, 20, 7);
        tip(tr("album.npc_live.size", String.format(java.util.Locale.ROOT, "%.2f", b.size * 1.8)), rx, ry, 26, 150);
        g.pose().popPose();
        b.name = field(g, "name", b.name, x, y + 160, 150, 32, tr("album.npc_live.name"), true, Ink.INK);
        b.job = field(g, "job", b.job, x, y + 182, 150, 32, tr("album.npc_live.job"), false, Ink.SOFT);
        b.showName = check(g, tr("album.npc_live.show"), x, y + 206, b.showName);
        if (stamp(g, tr("album.npc_live.ready"), x, y + 226, 92, 28)) onClose();
        if (icon(g, "i_dice", x + 98, y + 232, 18, 18, tr("album.npc_live.dice"))) b.look.random(RandomSource.create());
        if (icon(g, "i_copy", x + 118, y + 232, 18, 18, tr("album.npc_live.copy"))) {
            onClose();
            order(Net.COPY, who.getId(), "");
        }
        if (icon(g, "i_trash", x + 138, y + 232, 18, 18, tr(sure ? "album.npc_live.sure" : "album.npc_live.delete"))) {
            if (sure) {
                saved = true;
                onClose();
                order(Net.DELETE, who.getId(), "");
            }
            sure = true;
        }
        if (!over(x + 130, y + 225, 34, 34)) sure = false;
    }

    // ---------------------------------------------------------------- общее для страниц
    /** Заголовок и вкладки; возвращает выбранную. */
    int head(GuiGraphics g, int x, int y, String title, int cur, String... subs) {
        int xx = x + Ink.title(g, tr(title), x, y + 5, Ink.INK, 0) + 12;
        for (int i = 0; i < subs.length; i++) {
            String s = tr(subs[i]);
            int w = wide(s);
            if (btn(g, s, xx, y, w, 17, i == cur)) cur = i;
            xx += w + 4;
        }
        return cur;
    }

    /** Наклейка с фигуркой. crop: 0 — в рост, 1 — по пояс, 2 — голова. */
    boolean sticker(GuiGraphics g, String id, int x, int y, int w, int h, boolean on, Look k, Anim a, int face, int crop, ItemStack item) {
        if (!visible(y, h)) return false;
        boolean o = over(x, y, w, h);
        Ink.pic(g, on ? "sticker_on" : o ? "sticker_hot" : "sticker", x, y, w, h);
        if (k != null && Skins.ready(k, face)) {
            begin(g, "s" + id, x + 5, y + 3, w - 11, h - 7, 1);
            float s = crop == 0 ? (h - 12) / 2.05F : crop == 1 ? (h - 8) / 1.42F : (h - 8) / 0.74F, by = crop == 0 ? y + h - 7 : crop == 1 ? y + h - 6 + s * 0.62F : y + h - 7 + s * 1.30F;
            Dolls.draw(g, id, k, a, face, item, ItemStack.EMPTY, ItemStack.EMPTY, x + w / 2F, by, s, o ? 18 + Mth.sin(Dolls.age() * 0.15F) * 22 : 18, 3, Dolls.age());
            end(g);
        }
        if (!tap(x, y, w, h)) return false;
        sound("pen", 1.1F);
        return true;
    }

    private static final Look TMP = new Look();

    private Look like(Consumer<Look> c) {
        Look k = b.look.copy();
        k.file = "";
        c.accept(k);
        return k.changed();
    }

    /** Мазки краски; возвращает выбранный цвет. */
    int paints(GuiGraphics g, int x, int y, int[] colors, int cur, int per) {
        for (int i = 0; i < colors.length; i++) {
            int a = x + i % per * 17, c = y + i / per * 17;
            boolean on = colors[i] == cur;
            Ink.pic(g, "drop", a, c, 14, 14, 0xFF000000 | colors[i]);
            if (on || over(a - 1, c - 1, 16, 16)) {
                int q = 0xFF000000 | (on ? Ink.RED : Ink.SOFT);
                g.fill(a - 2, c - 2, a + 16, c - 1, q);
                g.fill(a - 2, c + 15, a + 16, c + 16, q);
                g.fill(a - 2, c - 1, a - 1, c + 15, q);
                g.fill(a + 15, c - 1, a + 16, c + 15, q);
            }
            if (tap(a - 1, c - 1, 16, 16)) {
                cur = colors[i];
                sound("pen", 1.2F);
            }
        }
        return cur;
    }

    private void paint(int slot, int c) {
        if (b.look.c[slot] == c) return;
        b.look.c[slot] = c;
        b.look.changed();
    }

    // ---------------------------------------------------------------- 1. облик
    private void face(GuiGraphics g, int x, int y) {
        sub = head(g, x, y, "page.npc_live.face", sub, "face.npc_live.ready", "face.npc_live.eyes", "face.npc_live.hair", "face.npc_live.own");
        if (sub == 0) {
            int n = Parts.PRESETS.size(), o = begin(g, "ready", x, y + 26, 296, 248, (n + 5) / 6 * 80);
            for (int i = 0; i < n; i++) {
                Parts.Preset p = Parts.PRESETS.get(i);
                int a = x + i % 6 * 49, c = y + 26 + i / 6 * 80 - o;
                if (!visible(c, 78)) continue;
                TMP.set(p);
                if (sticker(g, "r" + i, a, c, 47, 77, b.look.key().equals(TMP.key()), TMP.copy(), Anim.STAND, 0, 0, ItemStack.EMPTY)) {
                    b.look.set(p);
                    b.size = p.size();
                    if (b.name.isBlank() || known(b.name, "name")) b.name = tr("preset.npc_live." + p.id() + ".name");
                    if (b.job.isBlank() || known(b.job, "job")) b.job = tr("preset.npc_live." + p.id() + ".job");
                }
                tip(tr("preset.npc_live." + p.id() + ".name") + ", " + tr("preset.npc_live." + p.id() + ".job"), a, c, 47, 77);
            }
            end(g);
        } else if (sub == 1) {
            for (int i = 0; i < Parts.EYES.size(); i++) {
                String e = Parts.EYES.get(i);
                if (sticker(g, "e" + i, x + i % 5 * 59, y + 26 + i / 5 * 60, 56, 57, b.look.eye.equals(e), like(k -> { k.eye = e; k.hat = ""; }), Anim.STAND, 0, 2, ItemStack.EMPTY)) b.look.eye = e;
            }
            int yy = y + 154;
            Ink.text(g, tr("face.npc_live.brow"), x, yy, Ink.INK, 0);
            for (int i = 0; i < Parts.BROWS.size(); i++) if (btn(g, tr("brow.npc_live." + Parts.BROWS.get(i)), x + 40 + i * 51, yy - 5, 50, 16, b.look.brow.equals(Parts.BROWS.get(i)))) b.look.brow = Parts.BROWS.get(i);
            Ink.text(g, tr("face.npc_live.iris"), x, yy + 24, Ink.INK, 0);
            paint(Look.IRIS, paints(g, x + 54, yy + 20, Parts.EYE_COLORS, b.look.c[Look.IRIS], 14));
            Ink.text(g, tr("face.npc_live.skin"), x, yy + 47, Ink.INK, 0);
            paint(Look.SKIN, paints(g, x + 54, yy + 43, Parts.SKINS, b.look.c[Look.SKIN], 14));
            Ink.text(g, tr("face.npc_live.mood"), x, yy + 71, Ink.INK, 0);
            for (int i = 0; i < Parts.FACES.size(); i++) if (btn(g, tr("mood.npc_live." + Parts.FACES.get(i)), x + 52 + i % 4 * 61, yy + 66 + i / 4 * 19, 58, 16, b.face.equals(Parts.FACES.get(i)))) b.face = Parts.FACES.get(i);
            b.look.changed();
        } else if (sub == 2) {
            int n = Parts.HAIRS.size(), o = begin(g, "hair", x, y + 26, 296, 180, (n + 4) / 5 * 60);
            for (int i = 0; i < n; i++) {
                String e = Parts.HAIRS.get(i);
                if (sticker(g, "h" + i, x + i % 5 * 59, y + 26 + i / 5 * 60 - o, 56, 57, b.look.hair.equals(e), like(k -> { k.hair = e; k.hat = ""; }), Anim.STAND, 0, 2, ItemStack.EMPTY)) {
                    b.look.hair = e;
                    b.look.changed();
                }
            }
            end(g);
            Ink.text(g, tr("cloth.npc_live.paint"), x, y + 220, Ink.INK, 0);
            paint(Look.HAIR, paints(g, x + 54, y + 216, Parts.HAIR_COLORS, b.look.c[Look.HAIR], 14));
        } else {
            Ink.text(g, tr("face.npc_live.own1"), x, y + 30, Ink.INK, 0);
            Ink.text(g, tr("face.npc_live.own2"), x, y + 43, Ink.SOFT, 0);
            if (btn(g, tr("face.npc_live.folder"), x, y + 58, 120, 17, false)) {
                files = Skins.files();
                net.minecraft.Util.getPlatform().openPath(Skins.folder());
            }
            if (btn(g, tr("face.npc_live.again"), x + 126, y + 58, 84, 17, false) || files == null) files = Skins.files();
            int slim = check(g, tr("face.npc_live.slim"), x + 216, y + 60, b.look.slim) ? 1 : 0;
            if (slim == 1 != b.look.slim) {
                b.look.slim = slim == 1;
                b.look.changed();
            }
            int n = files.size() + 1, o = begin(g, "own", x, y + 84, 296, 190, (n + 5) / 6 * 80);
            for (int i = 0; i < n; i++) {
                String f = i == 0 ? "" : files.get(i - 1);
                Look k = b.look.copy();
                k.file = f;
                int a = x + i % 6 * 49, c = y + 84 + i / 6 * 80 - o;
                if (sticker(g, "o" + i, a, c, 47, 77, b.look.file.equals(f), k.changed(), Anim.STAND, 0, 0, ItemStack.EMPTY)) {
                    b.look.file = f;
                    b.look.changed();
                }
                tip(i == 0 ? tr("face.npc_live.built") : f, a, c, 47, 77);
            }
            end(g);
        }
    }

    private static List<String> files;

    private static boolean known(String s, String what) {
        for (Parts.Preset p : Parts.PRESETS) if (tr("preset.npc_live." + p.id() + "." + what).equals(s)) return true;
        return false;
    }

    // ---------------------------------------------------------------- 2. наряд
    private void cloth(GuiGraphics g, int x, int y) {
        sub = head(g, x, y, "page.npc_live.cloth", sub, "cloth.npc_live.top", "cloth.npc_live.bot", "cloth.npc_live.shoe", "cloth.npc_live.hat", "cloth.npc_live.ext");
        List<String> l = sub == 0 ? Parts.TOPS : sub == 1 ? Parts.BOTS : sub == 2 ? Parts.SHOES : sub == 3 ? Parts.HATS : Parts.EXTRAS;
        int slot = sub == 0 ? Look.TOP : sub == 1 ? Look.BOT : sub == 2 ? Look.SHOE : sub == 3 ? Look.HAT : Look.EXT, s = sub, ch = sub == 3 ? 57 : 62;
        int o = begin(g, "cloth" + sub, x, y + 26, 296, 196, (l.size() + 4) / 5 * (ch + 4));
        for (int i = 0; i < l.size(); i++) {
            String e = l.get(i);
            boolean on = switch (sub) {
                case 0 -> b.look.top.equals(e);
                case 1 -> b.look.bot.equals(e);
                case 2 -> b.look.shoe.equals(e);
                case 3 -> b.look.hat.equals(e);
                default -> b.look.ext.contains(e);
            };
            Consumer<Look> put = k -> {
                switch (s) {
                    case 0 -> k.top = e;
                    case 1 -> k.bot = e;
                    case 2 -> k.shoe = e;
                    case 3 -> k.hat = e;
                    default -> { if (!k.ext.contains(e)) k.ext.add(e); }
                }
                k.changed();
            };
            int a = x + i % 5 * 59, c = y + 26 + i / 5 * (ch + 4) - o;
            if (sticker(g, "c" + sub + "_" + i, a, c, 56, ch, on, like(k -> {
                if (s == 1) k.top = k.top.equals("dress") || k.top.equals("pinafore") || k.top.equals("apron") ? "tee" : k.top;
                if (s == 4) k.ext.clear();
                put.accept(k);
            }), Anim.STAND, 0, sub == 3 ? 2 : sub == 0 ? 1 : 0, ItemStack.EMPTY)) {
                if (sub == 4 && on) {
                    b.look.ext.remove(e);
                    b.look.changed();
                } else put.accept(b.look);
            }
            tip(e.isEmpty() ? tr("cloth.npc_live.none") : tr("wear.npc_live." + e), a, c, 56, ch);
        }
        end(g);
        for (int i = 0; i < 2; i++) {
            Ink.text(g, tr(i == 0 ? "cloth.npc_live.fabric" : "cloth.npc_live.pattern"), x, y + 233 + i * 21, i == 0 ? Ink.INK : Ink.SOFT, 0);
            paintsWide(g, x + 46, y + 229 + i * 21, slot + i);
        }
    }

    private void paintsWide(GuiGraphics g, int x, int y, int slot) {
        int cur = b.look.c[slot];
        for (int i = 0; i < Parts.CLOTH.length; i++) {
            int a = x + i * 14, c = Parts.CLOTH[i];
            boolean on = c == cur, o = over(a, y - 1, 14, 17);
            Ink.pic(g, "drop", a, y + (on ? -2 : o ? -1 : 0), 13, 14, 0xFF000000 | c);
            if (on) g.fill(a + 1, y + 14, a + 12, y + 16, 0xFF000000 | Ink.RED);
            if (tap(a, y - 1, 14, 17)) {
                paint(slot, c);
                sound("pen", 1.2F);
            }
        }
    }

    // ---------------------------------------------------------------- 3. движения и предметы
    private void pose(GuiGraphics g, int x, int y) {
        head(g, x, y, "page.npc_live.pose", 0);
        Ink.text(g, tr("pose.npc_live.queue"), x + 92, y + 5, Ink.SOFT, 0);
        // плёнка: что делает по очереди
        int n = b.idle.size(), per = 7, o = begin(g, "film", x, y + 22, 296, 62, (n + per) / per * 62);
        for (int i = 0; i <= n; i++) {
            int a = x + i % per * 42, c = y + 22 + i / per * 62 - o;
            if (i == n) {
                if (n < Act.MAX && icon(g, "i_plus", a, c + 8, 30, 36, tr("pose.npc_live.add"))) {
                    b.idle.add(Act.of(Act.Kind.ANIM, "stand", 6));
                    frame = n;
                }
                break;
            }
            Act q = b.idle.get(i);
            boolean anim = q.kind == Act.Kind.ANIM;
            if (sticker(g, "f" + i, a, c, 40, 48, frame == i, anim ? b.look : null, Anim.of(q.s), 0, 0, b.main)) frame = i;
            if (!anim) Ink.icon(g, Sheets.icon(q.kind), a + 20, c + 23);
            Ink.text(g, anim || q.kind == Act.Kind.WAIT ? Math.round(q.f) + tr("unit.npc_live.sec") : "", a + 20, c + 50, Ink.SOFT, 1);
        }
        end(g);
        int yy = y + 90;
        if (frame >= 0 && frame < n) {
            Act q = b.idle.get(frame);
            if (q.kind == Act.Kind.ANIM || q.kind == Act.Kind.WAIT) q.f = step(g, x, yy, 76, Math.round(q.f), 1, 600, 1, v -> v + " " + tr("unit.npc_live.sec"));
            if (icon(g, "i_left", x + 82, yy, 16, 16, null) && frame > 0) java.util.Collections.swap(b.idle, frame, --frame);
            if (icon(g, "i_right", x + 100, yy, 16, 16, null) && frame < n - 1) java.util.Collections.swap(b.idle, frame, ++frame);
            if (icon(g, "i_trash", x + 118, yy, 16, 16, tr("album.npc_live.remove"))) {
                b.idle.remove(frame);
                frame = Math.min(frame, b.idle.size() - 1);
            }
        } else Ink.text(g, tr("pose.npc_live.hint"), x, yy + 4, Ink.SOFT, 0);
        if (btn(g, tr("pose.npc_live.more"), x + 194, yy, 102, 16, false)) open(new Sheets.Acts(this, b.idle, tr("pose.npc_live.queue")));
        // все движения
        Anim[] all = Anim.values();
        int o2 = begin(g, "anims", x, yy + 22, 296, 122, (all.length + 5) / 6 * 62);
        for (int i = 0; i < all.length; i++) {
            Anim a = all[i];
            int ax = x + i % 6 * 49, c = yy + 22 + i / 6 * 62 - o2;
            boolean on = frame >= 0 && frame < b.idle.size() && b.idle.get(frame).kind == Act.Kind.ANIM && b.idle.get(frame).s.equals(a.id);
            if (sticker(g, "a" + i, ax, c, 47, 59, on, b.look, a, a == Anim.SLEEP || a == Anim.DOZE ? 6 : 0, 0, b.main)) {
                if (frame >= 0 && frame < b.idle.size() && b.idle.get(frame).kind == Act.Kind.ANIM) b.idle.get(frame).s = a.id;
                else {
                    b.idle.add(Act.of(Act.Kind.ANIM, a.id, 6));
                    frame = b.idle.size() - 1;
                }
            }
            tip(tr("anim.npc_live." + a.id), ax, c, 47, 59);
        }
        end(g);
        yy = y + 240;
        Ink.text(g, tr("pose.npc_live.things"), x, yy + 11, Ink.INK, 0);
        b.main = slot(g, x + 70, yy + 3, b.main, tr("pose.npc_live.right"), v -> b.main = v);
        b.off = slot(g, x + 96, yy + 3, b.off, tr("pose.npc_live.left"), v -> b.off = v);
        b.head = slot(g, x + 122, yy + 3, b.head, tr("pose.npc_live.head"), v -> b.head = v);
        Ink.text(g, tr("pose.npc_live.clear"), x + 150, yy + 11, Ink.SOFT, 0);
    }

    /** Место под предмет: щелчок — выбрать, правый — убрать. */
    ItemStack slot(GuiGraphics g, int x, int y, ItemStack s, String tip, Consumer<ItemStack> to) {
        boolean o = over(x, y, 22, 22);
        Ink.pic(g, "slot", x, y, 22, 22);
        if (o) g.fill(x + 1, y + 1, x + 21, y + 21, 0x50E8B878);
        if (s.isEmpty()) Ink.icon(g, "i_plus", x + 11, y + 11, 0x70FFFFFF);
        else {
            g.renderItem(s, x + 3, y + 3);
            g.renderItemDecorations(font, s, x + 3, y + 3);
        }
        tip(s.isEmpty() ? tip : tip + ": " + s.getHoverName().getString(), x, y, 22, 22);
        if (tap(x, y, 22, 22)) open(new Sheets.Items(to));
        if (tap2(x, y, 22, 22)) {
            sound("page", 0.9F);
            return ItemStack.EMPTY;
        }
        return s;
    }

    /** Колесо над местом меняет, сколько там предметов. */
    void count(ItemStack s, int x, int y) {
        double w = wheelOver(x, y, 22, 22);
        if (w != 0) s.setCount(Mth.clamp(s.getCount() + (int) Math.signum(w), 1, s.getMaxStackSize()));
    }

    // ---------------------------------------------------------------- 8. голос и характер
    private void self(GuiGraphics g, int x, int y) {
        head(g, x, y, "page.npc_live.self", 0);
        Ink.text(g, tr("self.npc_live.voice"), x, y + 30, Ink.INK, 0);
        for (int i = 0; i <= 8; i++) if (btn(g, tr("voice.npc_live." + i), x + i % 3 * 99, y + 44 + i / 3 * 21, 96, 18, b.voice == i)) {
            b.voice = i;
            hear(i, b.pitch);
        }
        Ink.text(g, tr("self.npc_live.pitch"), x, y + 116, Ink.INK, 0);
        float v = slide(g, "pitch", x + 92, y + 114, 190, (b.pitch - 0.6F));
        if (Math.abs(v + 0.6F - b.pitch) > 0.04F) {
            b.pitch = Math.round((v + 0.6F) * 20) / 20F;
            hear(b.voice, b.pitch);
        }
        g.fill(x, y + 136, x + 296, y + 137, 0xFF000000 | Ink.LINE);
        b.blink = check(g, tr("self.npc_live.blink"), x, y + 146, b.blink);
        b.watch = check(g, tr("self.npc_live.watch"), x, y + 164, b.watch);
        b.soft = check(g, tr("self.npc_live.soft"), x, y + 182, b.soft);
        g.fill(x, y + 204, x + 296, y + 205, 0xFF000000 | Ink.LINE);
        if (btn(g, tr("self.npc_live.here"), x, y + 214, 144, 18, false)) {
            onClose();
            order(Net.HERE, who.getId(), "");
        }
        tip(tr("self.npc_live.here.tip"), x, y + 214, 144, 18);
        if (btn(g, tr("self.npc_live.forget"), x + 150, y + 214, 144, 18, false)) order(Net.FORGET, who.getId(), "");
        tip(tr("self.npc_live.forget.tip"), x + 150, y + 214, 144, 18);
        Ink.text(g, tr("self.npc_live.save"), x, y + 246, Ink.SOFT, 0);
    }

    private static void hear(int v, float pitch) { if (v < 8) for (int i = 0; i < 1; i++) sound("voice" + v, pitch); }

    Screen me() { return this; }
    List<String> routeNames() {
        List<String> l = new ArrayList<>();
        for (int i = 0; i < b.routes.size(); i++) l.add(b.routes.get(i).name.isBlank() ? tr("route.npc_live.n", i + 1) : b.routes.get(i).name);
        return l;
    }
}

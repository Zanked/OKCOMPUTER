package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.InputConstants;
import com.retrotech.apps.AppData;
import com.retrotech.apps.AppData.Letter;
import com.retrotech.chat.ChatData;
import com.retrotech.client.apps.ClientApps;
import com.retrotech.client.chat.ClientChat;
import com.retrotech.client.chat.Faces;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.WeatherModel;
import com.retrotech.client.os.gen.OsAtlas;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * «Почта»: письма между игроками сервера, как Mail в macOS. Ящики слева, список писем, справа письмо и вся
 * цепочка ответов карточками. Новое письмо: получатели с подсказками, тема, текст, до трёх стопок предметов
 * во вложении — получатель забирает их к себе в инвентарь.
 */
public final class MailApp implements OsApp {
    static final int BLUE = 0xFF0A84FF;
    private static final int SIDE = 118, TOP = 26;

    private final OsScreen os;
    private int w = 486, h = 282;

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>(), topHits = new ArrayList<>();

    /** Ящики: входящие, избранные, отправленные, корзина. */
    private static final int BOX_INBOX = 0, BOX_STAR = 1, BOX_SENT = 2, BOX_TRASH = 3;
    private int box = BOX_INBOX;
    /** Выбранное письмо: id*2 + (своё ? 1 : 0). */
    private long selKey = -1;
    private boolean readerOnly;                 // узкое окно: показываем только письмо
    private float listScroll, listTarget, readScroll, readTarget;
    private int listMax, readMax;
    private long lastFrame = System.nanoTime(), boxAt = System.nanoTime(), openAt = System.nanoTime();
    private final TextField search = new TextField(40);
    private int lastMx, lastMy;
    /** Пока сервер не ответил: прочитано/избранное — сразу на экране. */
    private final Set<Long> readLocal = new HashSet<>();
    private final Map<Long, Boolean> starLocal = new HashMap<>();
    private int seenVersion = -1;

    // ---- новое письмо
    private boolean compose;
    private long composeAt;
    private final List<String> to = new ArrayList<>();
    private final TextField toField = new TextField(24), subject = new TextField(AppData.MAX_SUBJECT);
    private final TextArea body = new TextArea(AppData.MAX_BODY);
    private long replyTo;
    private final LinkedHashMap<Integer, Integer> attach = new LinkedHashMap<>();
    private boolean picker;
    private long sendingAt;
    private int suggestSel;

    public MailApp(OsScreen os) {
        this.os = os;
    }

    @Override public String title() { return tr("os.retrotech.app.mail"); }
    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public void setSize(int w, int h) { this.w = w; this.h = h; }
    @Override public int defaultWidth() { return 486; }
    @Override public int defaultHeight() { return 282; }
    @Override public int minWidth() { return 300; }
    @Override public int minHeight() { return 200; }

    @Override
    public void opened() {
        ClientApps.mailOp(0, AppData.M_SYNC, 0, false);
        if (ClientChat.people().isEmpty()) ClientChat.askSync();
    }

    private boolean side() {
        return w >= 400;
    }

    private boolean split() {
        return w >= 330;
    }

    private int listW() {
        int rest = w - (side() ? SIDE : 0);
        return split() ? Math.max(140, Math.min(196, rest * 2 / 5)) : rest;
    }

    private static long key(Letter l) {
        return l.id() * 2 + (l.mine() ? 1 : 0);
    }

    private boolean read(Letter l) {
        return l.read() || l.mine() || readLocal.contains(key(l));
    }

    private boolean starred(Letter l) {
        Boolean s = starLocal.get(key(l));
        return s != null ? s : l.starred();
    }

    private List<Letter> visible() {
        String q = search.text().strip().toLowerCase(Locale.ROOT);
        List<Letter> out = new ArrayList<>();
        for (Letter l : ClientApps.letters()) {
            boolean in = switch (box) {
                case BOX_INBOX -> !l.mine() && l.box() == AppData.INBOX;
                case BOX_STAR -> starred(l) && l.box() != AppData.TRASH;
                case BOX_SENT -> l.mine() && l.box() == AppData.SENT;
                default -> l.box() == AppData.TRASH;
            };
            if (!in) continue;
            if (!q.isEmpty() && !(who(l).toLowerCase(Locale.ROOT).contains(q) || ClientApps.subject(l).toLowerCase(Locale.ROOT).contains(q)
                    || ClientApps.body(l).toLowerCase(Locale.ROOT).contains(q))) continue;
            out.add(l);
        }
        return out;
    }

    private Letter selected() {
        for (Letter l : ClientApps.letters()) if (key(l) == selKey) return l;
        return null;
    }

    /** Имя в списке: у входящих — отправитель, у своих — получатели. */
    private static String who(Letter l) {
        if (l.system()) return "ParanoidOS";
        if (l.mine()) return tr("os.retrotech.mail.to_short", String.join(", ", l.to()));
        return l.fromName();
    }

    private static String when(long time) {
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(time), ZoneId.systemDefault());
        LocalDate today = LocalDate.now();
        if (t.toLocalDate().equals(today)) return String.format(Locale.ROOT, "%02d:%02d", t.getHour(), t.getMinute());
        if (t.toLocalDate().equals(today.minusDays(1))) return tr("os.retrotech.mail.yesterday");
        return String.format(Locale.ROOT, "%02d.%02d", t.getDayOfMonth(), t.getMonthValue());
    }

    // ================================================================== отрисовка
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        topHits.clear();
        if (seenVersion != ClientApps.mailVersion) {             // свежие данные с сервера — местные пометки больше не нужны
            seenVersion = ClientApps.mailVersion;
            readLocal.clear();
            starLocal.clear();
        }
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - lastFrame) / 1e9F);
        lastFrame = now;
        listScroll += (listTarget - listScroll) * (1 - (float) Math.exp(-dt * 16));
        readScroll += (readTarget - readScroll) * (1 - (float) Math.exp(-dt * 16));
        fill(g, 0, 0, w, h, Theme.BG);
        int lx = side() ? SIDE : 0, lw = listW();
        if (!split() && readerOnly && selected() != null) {
            reader(g, lx, w - lx, mx, my);
        } else {
            list(g, lx, lw, mx, my);
            if (split()) reader(g, lx + lw, w - lx - lw, mx, my);
        }
        if (side()) sidebar(g, mx, my);
        if (compose) compose(g, mx, my);
        if (picker) picker(g, mx, my);
    }

    // ---- ящики
    private void sidebar(GuiGraphics g, int mx, int my) {
        rect(g, 0, 0, SIDE, h, winR, Theme.SIDEBAR, TL | BL);
        fill(g, SIDE - 1, 0, 1, h, Theme.SEP);
        String c = tr("os.retrotech.mail.compose");
        int bw = SIDE - 16;
        boolean over = in(8, 24, bw, 17, mx, my);
        rect(g, 8, 24, bw, 17, 4, over ? Theme.mix(BLUE, 0xFF000000, 0.12F) : BLUE);
        int tw = OsDraw.width(c, true) + 12;
        glyph(g, OsAtlas.G_PEN, 8 + (bw - tw) / 2, 29, Theme.WHITE);
        text(g, c, 8 + (bw - tw) / 2 + 12, 29, Theme.WHITE, true, bw - 20);
        hits.add(new Hit(8, 24, bw, 17, () -> startCompose(List.of(), "", "", 0)));
        Ui.sideHeader(g, tr("os.retrotech.mail.boxes").toUpperCase(), 10, 50);
        String[] names = {tr("os.retrotech.mail.inbox"), tr("os.retrotech.mail.starred"), tr("os.retrotech.mail.sent"), tr("os.retrotech.mail.trash")};
        Sprite[] icons = {OsAtlas.G_INBOX, OsAtlas.G_STAR_O, OsAtlas.G_SEND, OsAtlas.G_TRASH};
        for (int i = 0; i < 4; i++) {
            int y = 62 + i * 16;
            boolean on = box == i, ov = in(4, y, SIDE - 8, 15, mx, my);
            if (on) {
                rect(g, 4, y, SIDE - 8, 15, 4, Theme.SIDE_SEL);
                fill(g, 4, y + 2, 2, 11, BLUE);
            } else if (ov) rect(g, 4, y, SIDE - 8, 15, 4, Theme.HOVER);
            glyph(g, icons[i], 12, y + (15 - icons[i].h()) / 2, on ? BLUE : Theme.TEXT2);
            int n = i == BOX_INBOX ? ClientApps.unreadMail() : 0;
            int cw = n > 0 ? 22 : 0;
            text(g, names[i], 24, Ui.ty(y, 15), Theme.TEXT, on, SIDE - 32 - cw);
            if (n > 0) {
                String s = n > 99 ? "99+" : String.valueOf(n);
                int pw = OsDraw.width(s, true) + 8;
                pill(g, SIDE - 10 - pw, y + 3, pw, 9, BLUE);
                textCentered(g, s, SIDE - 10 - pw / 2, y + 4, Theme.WHITE, true, pw);
            }
            int k = i;
            hits.add(new Hit(4, y, SIDE - 8, 15, () -> setBox(k)));
        }
    }

    private void setBox(int b) {
        if (box == b) return;
        os.click();
        box = b;
        boxAt = System.nanoTime();
        listScroll = listTarget = 0;
        selKey = -1;
        readerOnly = false;
    }

    // ---- список писем
    private void list(GuiGraphics g, int x, int lw, int mx, int my) {
        if (split()) fill(g, x + lw - 1, 0, 1, h, Theme.SEP);
        List<Letter> list = visible();
        int y0 = TOP + 20, rh = 50;
        listMax = Math.max(0, list.size() * rh - (h - y0));
        if (listTarget > listMax) listTarget = listMax;
        int y = y0 - Math.round(listScroll);
        for (Letter l : list) {
            if (y + rh > y0 && y < h) row(g, l, x, y, lw - (split() ? 1 : 0), rh, mx, my, y0);
            y += rh;
        }
        if (list.isEmpty()) {
            glyph(g, OsAtlas.G_ENVELOPE, x + lw / 2 - 9, y0 + 30, Theme.TEXT3, 2);
            String e = !ClientApps.mailSynced() ? tr("os.retrotech.mail.loading") : !search.text().isBlank() ? tr("os.retrotech.mail.nothing_found")
                    : tr("os.retrotech.mail.empty." + box);
            for (String s : Wrap.clamp(e, lw - 24, false, 2)) {
                textCentered(g, s, x + lw / 2, y0 + 52, Theme.TEXT2, false, lw - 20);
                y0 += 10;
            }
        }
        Ui.fadeIn(g, x, TOP + 20, lw, h - TOP - 20, boxAt, Theme.BG);       // только под шапкой: иначе гасит строку поиска
        // шапка: название ящика и поиск
        fill(g, x, 0, lw - (split() ? 1 : 0), TOP + 20, Theme.BG);
        int hx = side() ? x + 8 : x + 50;
        String[] names = {tr("os.retrotech.mail.inbox"), tr("os.retrotech.mail.starred"), tr("os.retrotech.mail.sent"), tr("os.retrotech.mail.trash")};
        int tw = text(g, names[box], hx, 6, Theme.TEXT, true, lw - (hx - x) - 40);
        int n = list.size();
        text(g, String.valueOf(n), hx + tw + 4, 6, Theme.TEXT3, false, 30);
        if (!side()) {                                                 // узкое окно: ящики и «новое» кнопками
            int bx = x + lw - 4 - 17 * 5;
            Sprite[] icons = {OsAtlas.G_INBOX, OsAtlas.G_STAR_O, OsAtlas.G_SEND, OsAtlas.G_TRASH, OsAtlas.G_PEN};
            for (int i = 0; i < 5; i++) {
                int bxi = bx + i * 17;
                boolean on = i == box;
                if (on) rect(g, bxi, 3, 15, 15, 4, Theme.alpha(BLUE, 0x30));
                Ui.iconButton(g, icons[i], bxi, 3, 15, on || i == 4 ? BLUE : Theme.TEXT2, in(bxi, 3, 15, 15, mx, my));
                int k = i;
                hits.add(new Hit(bxi, 3, 15, 15, () -> {
                    if (k == 4) startCompose(List.of(), "", "", 0);
                    else setBox(k);
                }));
            }
        } else if (box == BOX_TRASH && n > 0) {
            String e = tr("os.retrotech.mail.empty_trash");
            int ew = OsDraw.width(e, false) + 10;
            boolean ov = in(x + lw - 8 - ew, 4, ew, 12, mx, my);
            textRight(g, e, x + lw - 10, 6, ov ? BLUE : Theme.TEXT2, false, ew);
            hits.add(new Hit(x + lw - 8 - ew, 4, ew, 12, () -> {
                os.click();
                ClientApps.mailOp(0, AppData.M_EMPTY_TRASH, 0, false);
                selKey = -1;
            }));
        }
        int sx = x + 8, sw = lw - 16 - (split() ? 1 : 0);
        pill(g, sx, TOP - 8 + 2, sw, 14, Theme.CONTROL);
        if (search.focused) outline(g, sx - 1, TOP - 7, sw + 2, 16, 7, Theme.alpha(BLUE, 0xB0));
        glyph(g, OsAtlas.G_SEARCH, sx + 5, TOP - 3, Theme.TEXT3);
        search.render(g, sx + 15, TOP - 3, sw - 30, tr("os.retrotech.mail.search"), BLUE);
        if (!search.text().isEmpty()) {
            boolean ox = in(sx + sw - 13, TOP - 6, 12, 12, mx, my);
            glyph(g, OsAtlas.G_X, sx + sw - 10, TOP - 3, ox ? Theme.TEXT : Theme.TEXT3);
            hits.add(new Hit(sx + sw - 13, TOP - 6, 12, 12, () -> search.set("")));
        }
        hits.add(new Hit(sx, TOP - 6, sw - 14, 14, () -> {
            search.focused = true;
            search.clickAt(sx + 15, lastMx);
        }));
    }

    private void row(GuiGraphics g, Letter l, int x, int y, int rw, int rh, int mx, int my, int top) {
        boolean sel = key(l) == selKey;
        boolean over = in(x, y, rw, rh, mx, my) && my >= top;
        float hv = Anim.hover(x, y, 150, over && !sel);
        if (sel) fill(g, x, y, rw, rh, BLUE);
        else if (hv > 0.02F) fill(g, x, y, rw, rh, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * hv)));
        else fill(g, x + 26, y + rh - 1, rw - 26, 1, Theme.SEP);
        int fg = sel ? Theme.WHITE : Theme.TEXT, fg2 = sel ? 0xD9FFFFFF : Theme.TEXT2, fg3 = sel ? 0xB3FFFFFF : Theme.TEXT3;
        if (!read(l)) disc(g, x + 5, y + 8, 6, sel ? Theme.WHITE : BLUE);
        avatar(g, l, x + 12, y + 6, 14, sel ? BLUE : Theme.BG);
        String time = when(l.time());
        int tw = OsDraw.width(time, false);
        int nx = x + 30, nw = rw - (nx - x) - tw - 10;
        text(g, who(l), nx, y + 5, fg, true, nw);
        textRight(g, time, x + rw - 6, y + 5, fg3, false, tw + 2);
        int icons = 0;
        if (starred(l)) {
            glyph(g, OsAtlas.G_STAR, x + rw - 13, y + 16, sel ? Theme.WHITE : 0xFFFFB800);
            icons += 10;
        }
        if (!l.items().isEmpty()) {
            glyph(g, OsAtlas.G_BOX, x + rw - 14 - icons, y + 16, fg3);
            icons += 9;
        }
        text(g, ClientApps.subject(l), nx, y + 16, fg, !read(l), rw - (nx - x) - 8 - icons);
        List<String> pv = Wrap.clamp(ClientApps.body(l).replace('\n', ' '), rw - (nx - x) - 8, false, 2);
        for (int i = 0; i < pv.size(); i++) text(g, pv.get(i), nx, y + 27 + i * 9, fg2, false, rw - (nx - x) - 8);
        Letter ll = l;
        hits.add(new Hit(x, Math.max(y, top), rw, y + rh - Math.max(y, top), () -> open(ll)));
    }

    private void open(Letter l) {
        os.click();
        selKey = key(l);
        readerOnly = true;
        readScroll = readTarget = 0;
        openAt = System.nanoTime();
        if (!read(l)) {
            readLocal.add(key(l));
            ClientApps.mailOp(l.id(), AppData.M_READ, 1, l.mine());
        }
    }

    // ---- письмо и цепочка
    private void reader(GuiGraphics g, int x, int rw, int mx, int my) {
        Letter l = selected();
        if (l == null) {
            glyph(g, OsAtlas.G_ENVELOPE, x + rw / 2 - 9, h / 2 - 22, Theme.TEXT3, 2);
            textCentered(g, tr("os.retrotech.mail.none_selected"), x + rw / 2, h / 2, Theme.TEXT3, false, rw - 20);
            return;
        }
        fill(g, x, 0, rw, h, Theme.BG2);
        // цепочка: выбранное, потом письма, на которые отвечали
        List<Letter> chain = new ArrayList<>();
        chain.add(l);
        Letter cur = l;
        for (int k = 0; k < 5 && cur.replyTo() > 0; k++) {
            Letter parent = null;
            for (Letter c : ClientApps.letters()) if (c.id() == cur.replyTo() && c.box() != AppData.TRASH) parent = c;
            if (parent == null) break;
            chain.add(parent);
            cur = parent;
        }
        int pad = 10, cx = x + pad, cw = rw - pad * 2;
        int y = TOP + 4 - Math.round(readScroll);
        for (int i = 0; i < chain.size(); i++) {
            y = card(g, chain.get(i), cx, y, cw, i == 0, mx, my) + 8;
        }
        readMax = Math.max(0, y + Math.round(readScroll) - h + 4);
        if (readTarget > readMax) readTarget = readMax;
        Ui.fadeIn(g, x, TOP, rw, h - TOP, openAt, Theme.BG2);
        toolbar(g, l, x, rw, mx, my);
    }

    private void toolbar(GuiGraphics g, Letter l, int x, int rw, int mx, int my) {
        fill(g, x, 0, rw, TOP, Theme.BG2);
        if (readScroll > 1) fill(g, x, TOP - 1, rw, 1, Theme.SEP);
        int bx = x + 8;
        if (!split()) {
            boolean ob = in(x + 46, 5, 15, 15, mx, my);
            Ui.iconButton(g, OsAtlas.G_CHEV_L, x + 46, 5, 15, Theme.TEXT2, ob);
            hits.add(new Hit(x + 46, 5, 15, 15, () -> readerOnly = false));
            bx = x + 64;
        }
        // группа кнопок, как в Mail: корзина, ответить, ответить всем, переслать
        boolean trash = l.box() == AppData.TRASH;
        Sprite[] ic = {trash ? OsAtlas.G_HISTORY : OsAtlas.G_TRASH, OsAtlas.G_REPLY, OsAtlas.G_REPLY_ALL, OsAtlas.G_FORWARD};
        int n = l.system() ? 1 : 4;
        int gw = n * 18 + 4;
        int gx = x + rw - 8 - gw - 20;
        if (gx < bx) gx = bx;
        outline(g, gx, 5, gw, 15, 5, Theme.SEP);
        for (int i = 0; i < n; i++) {
            int ix = gx + 2 + i * 18;
            boolean over = in(ix, 6, 18, 13, mx, my);
            if (over) rect(g, ix, 6, 18, 13, 3, Theme.HOVER);
            glyph(g, ic[i], ix + 9 - ic[i].w() / 2, 12 - ic[i].h() / 2, Theme.TEXT2);
            int k = i;
            hits.add(new Hit(ix, 6, 18, 13, () -> action(l, k)));
            if (over) Ui.tooltip(g, tr("os.retrotech.mail.tip." + (k == 0 && trash ? "restore" : String.valueOf(k))), ix + 9, 26 + 12);
        }
        // избранное
        int sx = x + rw - 8 - 16;
        boolean st = starred(l), os2 = in(sx, 5, 15, 15, mx, my);
        Ui.iconButton(g, st ? OsAtlas.G_STAR : OsAtlas.G_STAR_O, sx, 5, 15, st ? 0xFFFFB800 : Theme.TEXT2, os2);
        hits.add(new Hit(sx, 5, 15, 15, () -> {
            os.click();
            starLocal.put(key(l), !st);
            ClientApps.mailOp(l.id(), AppData.M_STAR, st ? 0 : 1, l.mine());
        }));
    }

    private void action(Letter l, int k) {
        os.click();
        switch (k) {
            case 0 -> {
                if (l.box() == AppData.TRASH) ClientApps.mailOp(l.id(), AppData.M_RESTORE, 0, l.mine());
                else ClientApps.mailOp(l.id(), AppData.M_TRASH, 0, l.mine());
                selKey = -1;
                readerOnly = false;
            }
            case 1 -> startCompose(List.of(l.mine() ? (l.to().isEmpty() ? "" : l.to().get(0)) : l.fromName()), reSubject(l, "Re: "), "", l.id());
            case 2 -> {
                List<String> all = new ArrayList<>();
                String me = myName();
                if (!l.mine()) all.add(l.fromName());
                for (String t : l.to()) if (!t.equalsIgnoreCase(me) && !all.contains(t)) all.add(t);
                startCompose(all, reSubject(l, "Re: "), "", l.id());
            }
            default -> {
                String fwd = "\n\n" + tr("os.retrotech.mail.fwd_head") + "\n" + tr("os.retrotech.mail.fwd_from", l.system() ? "ParanoidOS" : l.fromName())
                        + "\n" + tr("os.retrotech.mail.fwd_subject", ClientApps.subject(l)) + "\n\n" + ClientApps.body(l);
                startCompose(List.of(), reSubject(l, "Fwd: "), fwd, 0);
                body.set(fwd.length() > AppData.MAX_BODY ? fwd.substring(0, AppData.MAX_BODY) : fwd);
            }
        }
    }

    private static String reSubject(Letter l, String prefix) {
        String s = ClientApps.subject(l);
        if (s.regionMatches(true, 0, prefix, 0, prefix.length())) return s;
        return (prefix + s).length() > AppData.MAX_SUBJECT ? (prefix + s).substring(0, AppData.MAX_SUBJECT) : prefix + s;
    }

    private static String myName() {
        var p = Minecraft.getInstance().player;
        return p != null ? p.getGameProfile().getName() : "";
    }

    /** Карточка письма. Первая — полная; ниже — письма цепочки. */
    private int card(GuiGraphics g, Letter l, int x, int y, int cw, boolean main, int mx, int my) {
        int inner = cw - 24;
        List<String> lines = Wrap.lines(ClientApps.body(l), inner, false);
        if (!main && lines.size() > 6) lines = Wrap.clamp(ClientApps.body(l), inner, false, 6);
        int bodyH = Math.max(10, lines.size() * 10);
        int itemsH = l.items().isEmpty() ? 0 : 34;
        int ch = 48 + bodyH + itemsH + 10;
        if (y + ch > TOP && y < h) {
            shadow(g, x, y, cw, ch, 6, Theme.dark ? 0x40 : 0x16);
            rect(g, x, y, cw, ch, 6, Theme.dark ? Theme.CONTROL : Theme.CARD);
            avatar(g, l, x + 12, y + 10, 22, Theme.dark ? Theme.CONTROL : Theme.CARD);
            int tx = x + 40, tw = cw - 52 - 50;
            text(g, ClientApps.subject(l), tx, y + 10, Theme.TEXT, true, tw);
            text(g, l.system() ? "ParanoidOS" : l.fromName(), tx, y + 21, Theme.TEXT2, false, tw);
            textRight(g, when(l.time()), x + cw - 12, y + 10, Theme.TEXT3, false, 60);
            textRight(g, tr("os.retrotech.mail.world_day", l.day(), WeatherModel.clockAt(l.tod())), x + cw - 12, y + 21, Theme.TEXT3, false, 90);
            String toLine = tr("os.retrotech.mail.to_line", String.join(", ", l.to()));
            text(g, toLine, tx, y + 31, Theme.TEXT3, false, cw - 52);
            fill(g, x + 12, y + 43, cw - 24, 1, Theme.SEP);
            int by = y + 49;
            for (String s : lines) {
                if (by + 10 > TOP && by < h) text(g, s, x + 12, by, Theme.TEXT, false, inner + 4);
                by += 10;
            }
            if (lines.isEmpty() || ClientApps.body(l).isBlank()) text(g, tr("os.retrotech.mail.no_text"), x + 12, by - 10, Theme.TEXT3, false, inner);
            if (itemsH > 0) items(g, l, x + 12, y + 48 + bodyH + 6, inner, mx, my);
        }
        return y + ch;
    }

    /** Вложения: стопки предметов и кнопка «Забрать». */
    private void items(GuiGraphics g, Letter l, int x, int y, int iw, int mx, int my) {
        rect(g, x, y, iw, 28, 5, Theme.BG2);
        int sx = x + 5;
        for (ItemStack st : l.items()) {
            rect(g, sx, y + 5, 18, 18, 3, Theme.CONTROL);
            item(g, st, sx + 1, y + 6, 16);
            if (st.getCount() > 1) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 400);
                textRight(g, String.valueOf(st.getCount()), sx + 18, y + 15, Theme.WHITE, true, 20);
                g.pose().popPose();
            }
            if (in(sx, y + 5, 18, 18, mx, my)) Ui.tooltip(g, st.getHoverName().getString(), sx + 9, y + 3);
            sx += 22;
        }
        boolean claimable = !l.mine() && !l.claimed() && l.box() != AppData.TRASH;
        String label = l.mine() ? tr("os.retrotech.mail.items_sent") : l.claimed() ? tr("os.retrotech.mail.claimed") : tr("os.retrotech.mail.claim");
        int bw = Ui.buttonWidth(label, claimable ? OsAtlas.G_IN : OsAtlas.G_CHECK);
        int bx = x + iw - bw - 6;
        if (bx < sx + 4) {
            bx = sx + 4;
            bw = Math.max(20, x + iw - 6 - bx);
        }
        boolean over = claimable && in(bx, y + 7, bw, Ui.BTN_H, mx, my);
        Ui.button(g, bx, y + 7, label, claimable ? OsAtlas.G_IN : OsAtlas.G_CHECK, claimable, claimable ? BLUE : Theme.CONTROL, over);
        if (claimable) hits.add(new Hit(bx, y + 7, bw, Ui.BTN_H, () -> {
            os.click();
            ClientApps.mailOp(l.id(), AppData.M_CLAIM, 0, false);
        }));
    }

    private static void avatar(GuiGraphics g, Letter l, int x, int y, int d, int bg) {
        if (l.system()) {
            disc(g, x, y, d, 0xFF1C1C1E);
            glyph(g, OsAtlas.G_LOGO, x + d / 2 - OsAtlas.G_LOGO.w() / 2, y + d / 2 - OsAtlas.G_LOGO.h() / 2, Theme.WHITE);
            return;
        }
        UUID id = l.mine() ? ClientChat.me() : l.from();
        if (id == null) id = l.from();
        ResourceLocation skin = Faces.skin(id);
        blit(g, skin, x, y, d, d, 8, 8, 8, 8, 64, 64);
        blit(g, skin, x, y, d, d, 40, 8, 8, 8, 64, 64);
        // скругляем уголки под фон
        fill(g, x, y, 1, 1, bg);
        fill(g, x + d - 1, y, 1, 1, bg);
        fill(g, x, y + d - 1, 1, 1, bg);
        fill(g, x + d - 1, y + d - 1, 1, 1, bg);
    }

    // ================================================================== новое письмо
    private void startCompose(List<String> recipients, String subj, String text, long reply) {
        os.click();
        compose = true;
        composeAt = System.nanoTime();
        to.clear();
        for (String r : recipients) if (r != null && !r.isBlank() && !to.contains(r)) to.add(r);
        toField.set("");
        subject.set(subj);
        body.set(text);
        replyTo = reply;
        attach.clear();
        picker = false;
        sendingAt = 0;
        search.focused = false;
        toField.focused = to.isEmpty();
        subject.focused = false;
        body.focused = !to.isEmpty();
    }

    private List<ChatData.Person> suggestions() {
        String q = toField.text().strip().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return List.of();
        List<ChatData.Person> out = new ArrayList<>();
        for (ChatData.Person p : ClientChat.people()) {
            if (to.stream().anyMatch(t -> t.equalsIgnoreCase(p.name()))) continue;
            if (p.name().toLowerCase(Locale.ROOT).startsWith(q)) out.add(p);
            if (out.size() >= 5) break;
        }
        return out;
    }

    private void addRecipient(String name) {
        String n = name.strip();
        if (n.isEmpty() || to.size() >= AppData.MAX_TO) return;
        for (ChatData.Person p : ClientChat.people()) if (p.name().equalsIgnoreCase(n)) n = p.name();
        String fn = n;
        if (to.stream().noneMatch(t -> t.equalsIgnoreCase(fn))) to.add(n);
        toField.set("");
        suggestSel = 0;
        if (to.size() != 1) attach.clear();                        // вложения — только одному получателю
    }

    private void compose(GuiGraphics g, int mx, int my) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 100);
        fill(g, 0, 0, w, h, 0x40000000);
        float a = Math.min(1, (System.nanoTime() - composeAt) / 1.6e8F);
        int dw = Math.min(360, w - 16), dh = Math.min(240, h - 16);
        int x = (w - dw) / 2, y = (h - dh) / 2 + Math.round((1 - Anim.easeOut(a)) * 10);
        shadow(g, x, y, dw, dh, 8, 0x60);
        rect(g, x, y, dw, dh, 8, Theme.dark ? 0xFF2A2A2E : 0xFFFFFFFF);
        outline(g, x, y, dw, dh, 8, Theme.dark ? 0x26FFFFFF : 0x14000000);
        topHits.add(new Hit(0, 0, w, h, () -> {
            toField.focused = subject.focused = body.focused = false;
        }));
        topHits.add(new Hit(x, y, dw, dh, () -> {}));
        // заголовок
        text(g, tr(replyTo > 0 ? "os.retrotech.mail.reply_title" : "os.retrotech.mail.new_title"), x + 12, y + 9, Theme.TEXT, true, dw - 120);
        String sendL = tr("os.retrotech.mail.send");
        int sbw = Ui.buttonWidth(sendL, OsAtlas.G_SEND);
        boolean waiting = sendingAt > 0 && System.currentTimeMillis() - sendingAt < 4000 && ClientApps.mailResultAt() < sendingAt;
        boolean can = !to.isEmpty() && !waiting && (!subject.isEmpty() || !body.isEmpty() || !attach.isEmpty());
        int sbx = x + dw - 12 - sbw;
        Ui.button(g, sbx, y + 6, waiting ? tr("os.retrotech.mail.sending") : sendL, OsAtlas.G_SEND, can, can ? BLUE : Theme.CONTROL,
                can && in(sbx, y + 6, sbw, Ui.BTN_H, mx, my));
        if (can) topHits.add(new Hit(sbx, y + 6, sbw, Ui.BTN_H, this::send));
        String cancel = tr("os.retrotech.chat.cancel");
        int cbw = Ui.buttonWidth(cancel, null), cbx = sbx - 6 - cbw;
        Ui.button(g, cbx, y + 6, cancel, null, false, 0, in(cbx, y + 6, cbw, Ui.BTN_H, mx, my));
        topHits.add(new Hit(cbx, y + 6, cbw, Ui.BTN_H, () -> {
            os.click();
            compose = false;
            picker = false;
        }));
        // ответ сервера
        int res = ClientApps.mailResult();
        if (sendingAt > 0 && ClientApps.mailResultAt() >= sendingAt && res >= 0) {
            if (res == AppData.OK) {
                compose = false;
                sendingAt = 0;
                g.pose().popPose();
                os.notify(this, tr("os.retrotech.mail.sent_ok"), tr("os.retrotech.mail.to_line", String.join(", ", to)));
                return;
            }
        }
        int fy = y + 26;
        // кому: «таблетки» с именами и поле
        fill(g, x + 12, fy + 16, dw - 24, 1, Theme.SEP);
        int lw2 = text(g, tr("os.retrotech.mail.to"), x + 12, fy + 4, Theme.TEXT3, false, 50) + 6;
        int px = x + 12 + lw2;
        for (int i = 0; i < to.size(); i++) {
            String n = to.get(i);
            boolean known = ClientChat.people().stream().anyMatch(p -> p.name().equalsIgnoreCase(n));
            int pw = Math.min(OsDraw.width(n, false) + 18, dw - 40);
            if (px + pw > x + dw - 60) {
                text(g, "+" + (to.size() - i), px, fy + 4, Theme.TEXT2, true, 30);
                px += 20;
                break;
            }
            pill(g, px, fy + 2, pw, 12, known ? Theme.alpha(BLUE, 0x30) : Theme.alpha(Theme.BAD, 0x30));
            text(g, n, px + 5, fy + 4, known ? BLUE : Theme.BAD, false, pw - 16);
            boolean ox = in(px + pw - 11, fy + 2, 10, 12, mx, my);
            glyph(g, OsAtlas.G_X, px + pw - 10, fy + 5, ox ? Theme.TEXT : Theme.TEXT3);
            int k = i;
            topHits.add(new Hit(px + pw - 11, fy + 2, 10, 12, () -> {
                to.remove(k);
                if (to.size() != 1) attach.clear();
            }));
            px += pw + 4;
        }
        int fw = Math.max(30, x + dw - 12 - px);
        toField.render(g, px + 2, fy + 4, fw - 4, to.isEmpty() ? tr("os.retrotech.mail.to_hint") : "", BLUE);
        int tfx = px;
        topHits.add(new Hit(tfx, fy, fw, 16, () -> focus(toField)));
        // тема
        int sy = fy + 18;
        fill(g, x + 12, sy + 16, dw - 24, 1, Theme.SEP);
        int lw3 = text(g, tr("os.retrotech.mail.subject"), x + 12, sy + 4, Theme.TEXT3, false, 60) + 6;
        subject.render(g, x + 12 + lw3, sy + 4, dw - 24 - lw3, "", BLUE);
        topHits.add(new Hit(x + 12, sy, dw - 24, 16, () -> {
            focus(subject);
            subject.clickAt(x + 12 + lw3, lastMx);
        }));
        // текст
        int ty = sy + 22, bh = dh - (ty - y) - 34;
        body.render(g, x + 12, ty, dw - 24, bh, tr("os.retrotech.mail.body_hint"), BLUE, Theme.TEXT, Theme.TEXT3);
        topHits.add(new Hit(x + 12, ty - 2, dw - 24, bh + 2, () -> {
            focus(body);
            body.clickAt(lastMx - (x + 12), lastMy - ty);
        }));
        // низ: вложения
        int by = y + dh - 26;
        fill(g, x, by - 4, dw, 1, Theme.SEP);
        boolean canAttach = to.size() == 1;
        String al = tr("os.retrotech.mail.attach");
        int abw = Ui.buttonWidth(al, OsAtlas.G_BOX);
        boolean oa = canAttach && in(x + 12, by + 2, abw, Ui.BTN_H, mx, my);
        Ui.button(g, x + 12, by + 2, al, OsAtlas.G_BOX, false, 0, oa);
        if (canAttach) topHits.add(new Hit(x + 12, by + 2, abw, Ui.BTN_H, () -> {
            os.click();
            picker = !picker;
        }));
        int ix = x + 12 + abw + 6;
        var player = Minecraft.getInstance().player;
        if (!canAttach) {
            text(g, tr(to.size() > 1 ? "os.retrotech.mail.attach_one" : "os.retrotech.mail.attach_who"), ix, by + 5, Theme.TEXT3, false, x + dw - 12 - ix);
        } else if (player != null) {
            var inv = player.getInventory().items;
            for (Map.Entry<Integer, Integer> e : attach.entrySet()) {
                int slot = e.getKey();
                ItemStack st = slot < inv.size() ? inv.get(slot) : ItemStack.EMPTY;
                if (st.isEmpty()) continue;
                rect(g, ix, by, 18, 18, 3, Theme.CONTROL);
                item(g, st, ix + 1, by + 1, 16);
                ix += 21;
            }
            if (attach.isEmpty()) text(g, tr("os.retrotech.mail.attach_hint"), ix, by + 5, Theme.TEXT3, false, x + dw - 12 - ix);
        }
        // ошибка от сервера
        if (sendingAt > 0 && ClientApps.mailResultAt() >= sendingAt && res > 0) {
            String err = switch (res) {
                case AppData.NO_PLAYER -> tr("os.retrotech.mail.r.no_player", ClientApps.mailArg());
                case AppData.NO_ITEMS -> tr("os.retrotech.mail.r.no_items");
                default -> tr("os.retrotech.mail.r.limit");
            };
            textRight(g, err, x + dw - 12, by + 5, Theme.BAD, false, Math.max(40, x + dw - 12 - ix - 6));
        }
        // подсказки имён
        if (toField.focused) {
            List<ChatData.Person> sug = suggestions();
            if (!sug.isEmpty()) {
                int sx = tfx, sw2 = 130, sh = sug.size() * 14 + 4, sy2 = fy + 17;
                sx = Math.min(sx, x + dw - sw2 - 6);
                shadow(g, sx, sy2, sw2, sh, 4, 0x40);
                rect(g, sx, sy2, sw2, sh, 4, Theme.dark ? 0xFF333338 : 0xFFFFFFFF);
                outline(g, sx, sy2, sw2, sh, 4, Theme.SEP);
                suggestSel = Math.max(0, Math.min(suggestSel, sug.size() - 1));
                for (int i = 0; i < sug.size(); i++) {
                    ChatData.Person p = sug.get(i);
                    int ry = sy2 + 2 + i * 14;
                    boolean ov = in(sx + 2, ry, sw2 - 4, 14, mx, my) || i == suggestSel;
                    if (ov) rect(g, sx + 2, ry, sw2 - 4, 14, 3, Theme.alpha(BLUE, 0x30));
                    ResourceLocation skin = Faces.skin(p.id());
                    blit(g, skin, sx + 6, ry + 3, 8, 8, 8, 8, 8, 8, 64, 64);
                    text(g, p.name(), sx + 18, ry + 3, Theme.TEXT, false, sw2 - 30);
                    if (p.online()) disc(g, sx + sw2 - 10, ry + 5, 5, Theme.OK);
                    String n = p.name();
                    topHits.add(new Hit(sx + 2, ry, sw2 - 4, 14, () -> addRecipient(n)));
                }
            }
        }
        g.pose().popPose();
    }

    private void focus(Object f) {
        toField.focused = f == toField;
        subject.focused = f == subject;
        body.focused = f == body;
        search.focused = false;
        if (f != toField && !toField.text().isBlank()) addRecipient(toField.text());
    }

    private void send() {
        if (!toField.text().isBlank()) addRecipient(toField.text());
        if (to.isEmpty()) return;
        os.click();
        List<Integer> flat = new ArrayList<>();
        var player = Minecraft.getInstance().player;
        if (player != null && to.size() == 1) {
            var inv = player.getInventory().items;
            for (Map.Entry<Integer, Integer> e : attach.entrySet()) {
                int slot = e.getKey();
                if (slot >= inv.size() || inv.get(slot).isEmpty()) continue;
                flat.add(slot);
                flat.add(Math.min(e.getValue(), inv.get(slot).getCount()));
            }
        }
        ClientApps.mailSend(List.copyOf(to), subject.text(), body.text(), replyTo, flat);
        sendingAt = System.currentTimeMillis();
        picker = false;
    }

    /** Выбор предметов: инвентарь сеткой 9×4, до трёх стопок. */
    private void picker(GuiGraphics g, int mx, int my) {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            picker = false;
            return;
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        int cell = 18, pw = 9 * cell + 12, ph = 4 * cell + 4 + 46;
        int x = (w - pw) / 2, y = Math.max(4, (h - ph) / 2);
        shadow(g, x, y, pw, ph, 6, 0x60);
        rect(g, x, y, pw, ph, 6, Theme.dark ? 0xFF2A2A2E : 0xFFFFFFFF);
        outline(g, x, y, pw, ph, 6, Theme.dark ? 0x26FFFFFF : 0x14000000);
        topHits.add(new Hit(x, y, pw, ph, () -> {}));
        text(g, tr("os.retrotech.mail.pick"), x + 7, y + 6, Theme.TEXT, true, pw - 50);
        textRight(g, attach.size() + "/" + AppData.MAX_ITEMS, x + pw - 7, y + 6, attach.size() >= AppData.MAX_ITEMS ? Theme.BAD : Theme.TEXT3, false, 30);
        var inv = player.getInventory().items;
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 9; col++) {
                int slot = row < 3 ? 9 + row * 9 + col : col;
                int sx = x + 6 + col * cell, sy = y + 18 + row * cell + (row == 3 ? 4 : 0);
                ItemStack st = slot < inv.size() ? inv.get(slot) : ItemStack.EMPTY;
                boolean sel = attach.containsKey(slot), over = in(sx, sy, cell - 1, cell - 1, mx, my);
                rect(g, sx, sy, cell - 1, cell - 1, 2, sel ? Theme.alpha(BLUE, 0x50) : over && !st.isEmpty() ? Theme.HOVER : Theme.CONTROL);
                if (sel) outline(g, sx, sy, cell - 1, cell - 1, 2, BLUE);
                if (st.isEmpty()) continue;
                item(g, st, sx + 1, sy + 1, 16);
                if (st.getCount() > 1) {
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 400);
                    textRight(g, String.valueOf(st.getCount()), sx + 17, sy + 10, Theme.WHITE, true, 20);
                    g.pose().popPose();
                }
                int s = slot, cnt = st.getCount();
                topHits.add(new Hit(sx, sy, cell - 1, cell - 1, () -> {
                    os.click();
                    if (attach.remove(s) == null && attach.size() < AppData.MAX_ITEMS) attach.put(s, cnt);
                }));
            }
        }
        String done = tr("os.retrotech.mail.done");
        int bw = Ui.buttonWidth(done, null), bx = x + pw - bw - 6, by = y + ph - 18;
        text(g, tr("os.retrotech.mail.pick_hint"), x + 7, by - 12, Theme.TEXT3, false, pw - 14);
        Ui.button(g, bx, by, done, null, true, BLUE, in(bx, by, bw, Ui.BTN_H, mx, my));
        topHits.add(new Hit(bx, by, bw, Ui.BTN_H, () -> {
            os.click();
            picker = false;
        }));
        g.pose().popPose();
    }

    // ================================================================== ввод
    @Override
    public boolean click(int mx, int my) {
        lastMx = mx;
        lastMy = my;
        for (int i = topHits.size() - 1; i >= 0; i--) {
            Hit hit = topHits.get(i);
            if (in(hit.x(), hit.y(), hit.w(), hit.h(), mx, my)) {
                hit.action().run();
                return true;
            }
        }
        boolean had = search.focused;
        search.focused = false;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (in(hit.x(), hit.y(), hit.w(), hit.h(), mx, my)) {
                hit.action().run();
                return true;
            }
        }
        return had || my >= 22;
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (compose) return true;
        int lx = side() ? SIDE : 0;
        boolean inList = split() ? mx < lx + listW() : !readerOnly;
        if (inList) listTarget = Math.max(0, Math.min(listMax, listTarget - (float) delta * 30));
        else readTarget = Math.max(0, Math.min(readMax, readTarget - (float) delta * 30));
        return true;
    }

    @Override
    public boolean key(int key, int mods) {
        if (compose) {
            boolean ctrl = (mods & 2) != 0 || (mods & 8) != 0;
            if (ctrl && (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER)) {
                send();
                return true;
            }
            if (toField.focused) {
                List<ChatData.Person> sug = suggestions();
                if (key == InputConstants.KEY_DOWN && !sug.isEmpty()) {
                    suggestSel = Math.min(sug.size() - 1, suggestSel + 1);
                    return true;
                }
                if (key == InputConstants.KEY_UP && !sug.isEmpty()) {
                    suggestSel = Math.max(0, suggestSel - 1);
                    return true;
                }
                if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER || key == InputConstants.KEY_TAB) {
                    if (!sug.isEmpty()) addRecipient(sug.get(Math.max(0, Math.min(suggestSel, sug.size() - 1))).name());
                    else if (!toField.text().isBlank()) addRecipient(toField.text());
                    else focus(subject);
                    return true;
                }
                if (key == InputConstants.KEY_BACKSPACE && toField.text().isEmpty() && !to.isEmpty()) {
                    to.remove(to.size() - 1);
                    if (to.size() != 1) attach.clear();
                    return true;
                }
                return toField.key(key, mods);
            }
            if (subject.focused) {
                if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER || key == InputConstants.KEY_TAB) {
                    focus(body);
                    body.caretToEnd();
                    return true;
                }
                return subject.key(key, mods);
            }
            if (body.focused) return body.key(key, mods);
            return true;
        }
        if (search.focused) {
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                search.focused = false;
                return true;
            }
            return search.key(key, mods);
        }
        List<Letter> list = visible();
        int idx = -1;
        for (int i = 0; i < list.size(); i++) if (key(list.get(i)) == selKey) idx = i;
        if ((key == InputConstants.KEY_DOWN || key == InputConstants.KEY_UP) && !list.isEmpty()) {
            int n = key == InputConstants.KEY_DOWN ? Math.min(list.size() - 1, idx + 1) : Math.max(0, idx - 1);
            open(list.get(n));
            float rowY = n * 50F;
            if (rowY < listTarget) listTarget = rowY;
            if (rowY + 50 > listTarget + h - TOP - 24) listTarget = Math.min(listMax, rowY + 50 - (h - TOP - 24));
            return true;
        }
        Letter l = selected();
        if (l != null && (key == InputConstants.KEY_DELETE || key == InputConstants.KEY_BACKSPACE)) {
            action(l, 0);
            return true;
        }
        boolean ctrl = (mods & 2) != 0 || (mods & 8) != 0;
        if (ctrl && key == InputConstants.KEY_N) {
            startCompose(List.of(), "", "", 0);
            return true;
        }
        if (ctrl && key == InputConstants.KEY_F) {
            search.focused = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean typed(char c) {
        if (compose) {
            if (toField.focused) {
                if (c == ',' || c == ';' || c == ' ') {
                    if (!toField.text().isBlank()) addRecipient(toField.text());
                    return true;
                }
                suggestSel = 0;
                return toField.typed(c);
            }
            if (subject.focused) return subject.typed(c);
            if (body.focused) return body.typed(c);
            return true;
        }
        if (search.focused) return search.typed(c);
        return false;
    }

    @Override
    public boolean back() {
        if (picker) {
            picker = false;
            return true;
        }
        if (compose) {
            compose = false;
            return true;
        }
        if (search.focused) {
            search.focused = false;
            return true;
        }
        if (readerOnly && !split()) {
            readerOnly = false;
            return true;
        }
        return false;
    }

    /** Есть непрочитанные — для значка в доке. */
    public int unread() {
        return ClientApps.unreadMail();
    }
}

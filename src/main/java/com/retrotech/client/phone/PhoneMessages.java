package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.chat.ChatData;
import com.retrotech.chat.ChatData.Msg;
import com.retrotech.chat.ChatData.Person;
import com.retrotech.chat.Emoji;
import com.retrotech.client.chat.ClientChat;
import com.retrotech.client.chat.ClientChat.Room;
import com.retrotech.client.chat.EmojiPicker;
import com.retrotech.client.chat.Faces;
import com.retrotech.client.chat.Waypoint;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.CharPair;
import com.retrotech.client.os.EmojiArt;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.apps.Wrap;
import com.retrotech.client.os.gen.OsAtlas;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * «Сообщения» телефона — переписка «Чирика» в стиле iMessage: список бесед, синие и серые облачка с хвостиком,
 * «Прочитано», «печатает…», реакции долгим нажатием, место и эмодзи через «+». Беседы общие с компьютером.
 */
final class PhoneMessages implements PhoneApp {
    private static final int W = PhoneView.W, H = PhoneView.H, TOP = 13, HEAD = 24, INPUT = 18;
    private static final int BLUE = 0xFF0A84FF, BLUE_DARK = 0xFF0070E0;
    private static final int MAXB = 84;                                     // ширина облачка
    private static final Sprite[] STICKERS = {OsAtlas.STICKER0, OsAtlas.STICKER1, OsAtlas.STICKER2, OsAtlas.STICKER3,
            OsAtlas.STICKER4, OsAtlas.STICKER5, OsAtlas.STICKER6, OsAtlas.STICKER7};
    /** Быстрые реакции: ❤ 👍 😂 😮 😢 🔥; остальные — за «+». */
    private static final int[] QUICK = {0, 1, 2, 34, 39, 3};
    private static final int[] NAME_COLORS = {0xFFE0533D, 0xFF2E8BD6, 0xFF2FA84F, 0xFF9B59D0, 0xFFE08A1E, 0xFF1AA6A0, 0xFFD6457F, 0xFF6C7A89};
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm"), DM = DateTimeFormatter.ofPattern("dd.MM");

    private enum Page { LIST, CHAT, NEW }

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    /** Строка раскладки беседы: время, имя, облачко, системная, стикер, карточка. */
    private static final class Row {
        int kind;                                   // 0 время, 1 имя, 2 сообщение, 3 системная
        Msg msg;
        String text;
        List<String> lines;
        int y, h, bw, bh;
        boolean mine, tail;
        int[] jumbo;                                // только эмодзи (до трёх) — крупно, без облачка
    }

    private final List<Hit> hits = new ArrayList<>();
    private Page page = Page.LIST;
    private long pageAt;
    private boolean forward = true;
    private int convId = Integer.MIN_VALUE;
    private UUID pendingTo;
    // список
    private float lScroll, lTarget, lMax;
    // беседа: прокрутка — расстояние от низа
    private float cScroll, cTarget, cMax;
    private final List<Row> rows = new ArrayList<>();
    private int layoutVersion = -1, layoutConv = Integer.MIN_VALUE, contentH;
    private final StringBuilder input = new StringBuilder();
    private boolean focused;
    private long typingSentAt;
    private int tray;                               // 0 нет, 1 вложения, 2 эмодзи
    private final EmojiPicker picker = new EmojiPicker(17);
    /** Панель эмодзи открыта для реакции на это сообщение; 0 — вставляем в текст. */
    private long reactTo;
    private final CharPair pair = new CharPair();
    private long trayAt;
    // касания
    private boolean pressed, moved, longFired;
    private int pressX, pressY;
    private long pressAt;
    private float scrollStart;
    private Row pressRow;
    private Row reactRow;
    /** С какого номера в hits идут кнопки панели реакций (под ней ничего не нажимается). */
    private int reactHits = -1;
    private long reactAt;

    // ------------------------------------------------------------------ общее
    private void go(Page p, boolean fwd) {
        if (page == Page.CHAT && p != Page.CHAT) ClientChat.view(Integer.MIN_VALUE);
        page = p;
        forward = fwd;
        pageAt = System.nanoTime();
        tray = 0;
        reactTo = 0;
        reactRow = null;
        if (p != Page.CHAT) lScroll = lTarget = 0;
        PhoneOs.click(1.3F);
    }

    private void openRoom(int id) {
        convId = id;
        pendingTo = null;
        cScroll = cTarget = 0;
        layoutVersion = -1;
        input.setLength(0);
        focused = false;
        go(Page.CHAT, true);
        ClientChat.view(id);
    }

    private void openPending(UUID to) {
        Room r = ClientChat.dmWith(to);
        if (r != null) {
            openRoom(r.conv.id());
            return;
        }
        convId = Integer.MIN_VALUE;
        pendingTo = to;
        rows.clear();
        layoutVersion = -1;
        input.setLength(0);
        focused = true;
        go(Page.CHAT, true);
    }

    private Room room() {
        return convId != Integer.MIN_VALUE ? ClientChat.room(convId) : null;
    }

    @Override
    public boolean back() {
        if (reactRow != null) {
            reactRow = null;
            return true;
        }
        if (tray != 0) {
            tray = 0;
            reactTo = 0;
            return true;
        }
        if (page == Page.LIST) return false;
        go(Page.LIST, false);
        return true;
    }

    @Override
    public boolean wantsText() {
        return page == Page.CHAT && focused;
    }

    @Override
    public boolean lightStatus() {
        return !Theme.dark;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my) {
        hits.clear();
        checkLong();
        if (!ClientChat.synced()) ClientChat.askSync();
        fill(g, 0, 0, W, H, Theme.BG);
        float in = Anim.easeOut(Math.min(1, (System.nanoTime() - pageAt) / 2.2e8F));
        g.pose().pushPose();
        g.pose().translate(Math.round((forward ? 16 : -16) * (1 - in)), 0, 0);
        try {
            switch (page) {
                case LIST -> list(g, mx, my);
                case CHAT -> chat(g, mx, my);
                case NEW -> people(g, mx, my);
            }
        } finally {
            g.pose().popPose();
        }
        fill(g, 0, 0, W, TOP, page == Page.LIST ? Theme.BG : Theme.BG2);
    }

    // ------------------------------------------------------------------ список бесед
    private void list(GuiGraphics g, int mx, int my) {
        lScroll += (lTarget - lScroll) * 0.35F;
        if (Math.abs(lTarget - lScroll) < 0.05F) lScroll = lTarget;
        int y0 = TOP + 1, y = y0 - Math.round(lScroll), start = y;
        text(g, tr("os.retrotech.phone.app.msgs"), 7, y + 3, Theme.TEXT, true, W - 30);
        boolean oc = in(W - 19, y + 1, 14, 13, mx, my);
        if (oc) disc(g, W - 19, y + 1, 13, Theme.HOVER);
        glyphCentered(g, OsAtlas.G_PEN, W - 12, y + 8, BLUE);
        hits.add(new Hit(W - 21, y, 18, 16, () -> go(Page.NEW, true)));
        y += 18;
        List<Room> list = ClientChat.rooms();
        if (!ClientChat.synced()) {
            textCentered(g, tr("os.retrotech.phone.msg.loading"), W / 2, y + 30, Theme.TEXT2, false, W - 16);
            y += 60;
        } else if (list.isEmpty()) {
            glyphCentered(g, OsAtlas.G_COMMENT, W / 2, y + 26, Theme.TEXT3);
            textCentered(g, tr("os.retrotech.phone.msg.empty"), W / 2, y + 36, Theme.TEXT2, false, W - 16);
            y += 60;
        }
        for (int i = 0; i < list.size(); i++) {
            Room r = list.get(i);
            int rh = 27;
            if (y + rh > TOP && y < H) {
                if (in(0, y, W, rh, mx, my) && my > TOP) fill(g, 0, y, W, rh, Theme.HOVER);
                if (r.unread > 0) disc(g, 2, y + 11, 4, BLUE);
                avatar(g, r, 8, y + 4, 19);
                String time = r.last() != null ? when(r.last().time(), false) : "";
                int tw = width(time, false);
                text(g, time, W - 6 - tw, y + 5, Theme.TEXT3, false, 52);
                text(g, ClientChat.title(r), 31, y + 4, Theme.TEXT, true, W - 40 - tw);
                Msg last = r.last();
                String pv = last == null ? "" : last.kind() == ChatData.SYSTEM ? ClientChat.preview(last)
                        : r.conv.kind() != ChatData.K_DM && !last.from().equals(ClientChat.me()) ? ClientChat.name(last.from()) + ": " + ClientChat.preview(last)
                        : ClientChat.preview(last);
                text(g, oneLine(pv), 31, y + 14, r.unread > 0 ? Theme.TEXT : Theme.TEXT2, false, W - 37);
                if (i < list.size() - 1) fill(g, 31, y + rh - 1, W - 31, 1, Theme.SEP);
                int id = r.conv.id();
                hits.add(new Hit(0, Math.max(y, TOP), W, rh, () -> openRoom(id)));
            }
            y += rh;
        }
        lMax = Math.max(0, y - start - (H - 4 - y0));
        lTarget = Math.max(0, Math.min(lMax, lTarget));
        if (lScroll > 18) {                                            // маленький заголовок, когда большой уехал
            fill(g, 0, TOP, W, 11, Theme.BG2);
            textCentered(g, tr("os.retrotech.phone.app.msgs"), W / 2, TOP + 2, Theme.TEXT, true, W - 30);
            fill(g, 0, TOP + 11, W, 1, Theme.SEP);
        }
    }

    private static String oneLine(String s) {
        return s.replace('\n', ' ');
    }

    /** Время сообщения: сегодня — «12:30», раньше — «вчера» / дата. */
    private static String when(long ms, boolean full) {
        var t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault());
        LocalDate today = LocalDate.now();
        if (t.toLocalDate().equals(today)) return t.format(HM);
        if (t.toLocalDate().equals(today.minusDays(1))) return tr("os.retrotech.phone.msg.yesterday") + (full ? " " + t.format(HM) : "");
        return t.format(DM) + (full ? " " + t.format(HM) : "");
    }

    private static void face(GuiGraphics g, UUID id, int x, int y, int size) {
        var skin = Faces.skin(id);
        blit(g, skin, x, y, size, size, 8, 8, 8, 8, 64, 64);
        blit(g, skin, x, y, size, size, 40, 8, 8, 8, 64, 64);
    }

    /** Круглая аватарка: лицо (личная беседа), глобус (общий чат) или буква на цвете группы. */
    private static void avatar(GuiGraphics g, Room r, int x, int y, int d) {
        switch (r.conv.kind()) {
            case ChatData.K_DM -> {
                disc(g, x, y, d, Theme.CONTROL);
                int f = d - 5;
                face(g, ClientChat.partner(r), x + (d - f) / 2, y + (d - f) / 2, f);
                roundRing(g, x, y, d);
            }
            case ChatData.K_GLOBAL -> {
                disc(g, x, y, d, 0xFF5856D6);
                glyphCentered(g, OsAtlas.G_GLOBE, x + d / 2, y + d / 2, Theme.WHITE);
            }
            default -> {
                disc(g, x, y, d, Theme.ACCENTS[Math.floorMod(r.conv.color(), Theme.ACCENTS.length)]);
                String name = r.conv.name();
                String letter = name.isEmpty() ? "?" : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT);
                textCentered(g, letter, x + d / 2, y + (d - 7) / 2, Theme.WHITE, true, d);
            }
        }
    }

    /** Скругляем квадратное лицо внутри круга: уголки закрашиваем фоном круга. */
    private static void roundRing(GuiGraphics g, int x, int y, int d) {
        int bg = Theme.CONTROL;
        int f = d - 5, fx = x + (d - f) / 2, fy = y + (d - f) / 2;
        for (int i = 0; i < 2 && i < f; i++) {
            int cut = 2 - i;
            fill(g, fx, fy + i, cut, 1, bg);
            fill(g, fx + f - cut, fy + i, cut, 1, bg);
            fill(g, fx, fy + f - 1 - i, cut, 1, bg);
            fill(g, fx + f - cut, fy + f - 1 - i, cut, 1, bg);
        }
    }

    // ------------------------------------------------------------------ новое сообщение
    private void people(GuiGraphics g, int mx, int my) {
        int y = TOP + 12;
        List<Person> all = new ArrayList<>(ClientChat.people());
        UUID me = ClientChat.me();
        all.removeIf(p -> p.id().equals(me));
        all.sort((a, b) -> a.online() != b.online() ? (a.online() ? -1 : 1) : a.name().compareToIgnoreCase(b.name()));
        lScroll += (lTarget - lScroll) * 0.35F;
        int yy = y + 14 - Math.round(lScroll), start = yy;
        if (all.isEmpty()) textCentered(g, tr("os.retrotech.phone.msg.nobody"), W / 2, yy + 24, Theme.TEXT2, false, W - 16);
        for (int i = 0; i < all.size(); i++) {
            Person p = all.get(i);
            int rh = 20;
            if (yy + rh > y + 14 && yy < H) {
                if (in(0, yy, W, rh, mx, my)) fill(g, 0, yy, W, rh, Theme.HOVER);
                disc(g, 8, yy + 3, 14, Theme.CONTROL);
                face(g, p.id(), 10, yy + 5, 10);
                if (p.online()) {
                    disc(g, 17, yy + 12, 6, Theme.BG);
                    disc(g, 18, yy + 13, 4, 0xFF34C759);
                }
                text(g, p.name(), 27, yy + 3, Theme.TEXT, false, W - 33);
                text(g, tr(p.online() ? "os.retrotech.phone.msg.online" : "os.retrotech.phone.msg.offline"), 27, yy + 11, Theme.TEXT3, false, W - 33);
                if (i < all.size() - 1) fill(g, 27, yy + rh - 1, W - 27, 1, Theme.SEP);
                UUID id = p.id();
                hits.add(new Hit(0, Math.max(yy, y + 14), W, rh, () -> openPending(id)));
            }
            yy += rh;
        }
        lMax = Math.max(0, yy - start - (H - y - 18));
        lTarget = Math.max(0, Math.min(lMax, lTarget));
        // шапка и «Кому:»
        fill(g, 0, TOP, W, 26, Theme.BG2);
        backButton(g, mx, my, tr("os.retrotech.phone.msg.back"));
        textCentered(g, tr("os.retrotech.phone.msg.new"), W / 2 + 14, TOP + 2, Theme.TEXT, true, W - 60);
        text(g, tr("os.retrotech.phone.msg.to"), 7, y + 3, Theme.TEXT2, false, W - 14);
        fill(g, 0, y + 13, W, 1, Theme.SEP);
    }

    private void backButton(GuiGraphics g, int mx, int my, String label) {
        boolean ob = in(0, TOP, 44, 11, mx, my);
        int c = ob ? BLUE_DARK : BLUE;
        glyph(g, OsAtlas.G_CHEV_L, 4, TOP + 2, c);
        text(g, label, 11, TOP + 2, c, false, 34);
        hits.add(new Hit(0, TOP, 44, 12, this::back));
    }

    // ------------------------------------------------------------------ беседа
    private void chat(GuiGraphics g, int mx, int my) {
        Room r = room();
        if (r == null && pendingTo != null) {                           // первое сообщение создало беседу
            Room made = ClientChat.dmWith(pendingTo);
            if (made != null) {
                convId = made.conv.id();
                pendingTo = null;
                ClientChat.view(convId);
                r = made;
            }
        }
        if (r == null && pendingTo == null) {
            go(Page.LIST, false);
            return;
        }
        if (r != null) ClientChat.shown();
        int top = TOP + HEAD, bottom = H - INPUT - trayH();
        layout(r);
        cScroll += (cTarget - cScroll) * 0.35F;
        if (Math.abs(cTarget - cScroll) < 0.05F) cScroll = cTarget;
        int view = bottom - top;
        cMax = Math.max(0, contentH - view + 6);
        cTarget = Math.max(0, Math.min(cMax, cTarget));
        if (r != null && cScroll > cMax - 20 && r.more && !r.loading) ClientChat.loadOlder(r);
        // содержимое прижато к низу
        int base = bottom - 4 - contentH + Math.round(cScroll);
        List<UUID> typing = r != null ? ClientChat.typing(r) : List.of();
        if (!typing.isEmpty()) base -= 16;
        boolean live = reactRow == null && tray == 0;
        for (Row it : rows) {
            int y = base + it.y;
            if (y + it.h < top || y > bottom) continue;
            drawRow(g, r, it, y, live ? mx : -999, live ? my : -999, top, bottom);
        }
        if (!typing.isEmpty()) {
            int ty = base + contentH + 2;
            if (ty < bottom && ty > top - 14) typingBubble(g, 6, ty);
        }
        reactHits = -1;
        if (reactRow != null) {
            reactHits = hits.size();
            reactionBar(g, r, base, mx, my, top);
        }
        // шапка: назад, аватар и имя по центру (как в iMessage)
        fill(g, 0, TOP, W, HEAD, Theme.BG2);
        fill(g, 0, TOP + HEAD - 1, W, 1, Theme.SEP);
        int unread = 0;
        for (Room o : ClientChat.rooms()) if (o != r && o.conv.kind() != ChatData.K_GLOBAL) unread += o.unread;
        backButton(g, mx, my, unread > 0 ? String.valueOf(Math.min(99, unread)) : "");
        if (r != null) avatar(g, r, W / 2 - 6, TOP + 1, 12);
        else {
            disc(g, W / 2 - 6, TOP + 1, 12, Theme.CONTROL);
            face(g, pendingTo, W / 2 - 4, TOP + 3, 8);
        }
        String title = r != null ? ClientChat.title(r) : ClientChat.name(pendingTo);
        textCentered(g, title, W / 2, TOP + 14, Theme.TEXT, false, W - 56);
        inputBar(g, mx, my);
        if (tray != 0) trayPanel(g, mx, my);
    }

    private int trayH() {
        if (tray == 0) return 0;
        float a = Anim.easeOut(Math.min(1, (System.nanoTime() - trayAt) / 1.8e8F));
        return Math.round((tray == 1 ? 34 : 3 * 17 + EmojiPicker.TABS + 4) * a);
    }

    private Room layoutOf;

    /** Раскладка беседы: пересобираем, только когда сообщения поменялись. */
    private void layout(Room r) {
        int ver = r != null ? r.version : -2, id = r != null ? r.conv.id() : Integer.MIN_VALUE;
        if (ver == layoutVersion && id == layoutConv && r == layoutOf) return;
        layoutOf = r;
        long held = reactRow != null ? reactRow.msg.id() : 0, down = pressRow != null ? pressRow.msg.id() : 0;
        reactRow = pressRow = null;                                    // строки пересобираются — найдём те же сообщения заново
        layoutVersion = ver;
        layoutConv = id;
        rows.clear();
        int y = 0;
        if (r == null) {
            contentH = 0;
            return;
        }
        List<Msg> msgs = r.msgs;
        UUID me = ClientChat.me();
        boolean group = r.conv.kind() != ChatData.K_DM;
        long lastTime = 0;
        UUID lastFrom = null;
        for (int i = 0; i < msgs.size(); i++) {
            Msg m = msgs.get(i);
            if (m.time() - lastTime > 10 * 60_000L) {                   // метка времени после паузы
                Row t = new Row();
                t.kind = 0;
                t.text = when(m.time(), true);
                t.y = y;
                t.h = 14;
                rows.add(t);
                y += 14;
                lastFrom = null;
            }
            lastTime = m.time();
            if (m.kind() == ChatData.SYSTEM) {
                Row s = new Row();
                s.kind = 3;
                s.msg = m;
                s.lines = Wrap.clamp(ClientChat.system(m), W - 20, false, 2);
                s.y = y;
                s.h = s.lines.size() * 9 + 4;
                rows.add(s);
                y += s.h;
                lastFrom = null;
                continue;
            }
            boolean mine = m.from().equals(me);
            if (group && !mine && !m.from().equals(lastFrom)) {
                Row n = new Row();
                n.kind = 1;
                n.msg = m;
                n.y = y + 1;
                n.h = 9;
                rows.add(n);
                y += 9;
            }
            Row b = new Row();
            b.kind = 2;
            b.msg = m;
            b.mine = mine;
            measure(b);
            Msg next = i + 1 < msgs.size() ? msgs.get(i + 1) : null;
            b.tail = next == null || !next.from().equals(m.from()) || next.kind() == ChatData.SYSTEM || next.time() - m.time() > 10 * 60_000L;
            b.y = y;
            b.h = b.bh + (m.reactions().isEmpty() ? 0 : 5) + (b.tail ? 4 : 2);
            if (!m.reactions().isEmpty()) b.y += 5;
            rows.add(b);
            if (m.id() == held) reactRow = b;
            if (m.id() == down) pressRow = b;
            y += b.h;
            lastFrom = m.from();
        }
        // «Доставлено / Прочитано» под последним моим
        for (int i = rows.size() - 1; i >= 0; i--) {
            Row it = rows.get(i);
            if (it.kind != 2) continue;
            if (it.mine && it == lastBubble()) {
                Row d = new Row();
                d.kind = 4;
                d.msg = it.msg;
                d.y = y;
                d.h = 10;
                rows.add(d);
                y += 10;
            }
            break;
        }
        contentH = y;
    }

    private Row lastBubble() {
        for (int i = rows.size() - 1; i >= 0; i--) if (rows.get(i).kind == 2) return rows.get(i);
        return null;
    }

    private void measure(Row b) {
        Msg m = b.msg;
        switch (m.kind()) {
            case ChatData.STICKER -> {
                b.bw = 36;
                b.bh = 36;
            }
            case ChatData.COORDS -> {
                b.bw = MAXB;
                b.bh = 40;
            }
            case ChatData.TEXT -> {
                b.jumbo = Emoji.only(m.text(), 3);
                if (b.jumbo != null) {
                    int s = b.jumbo.length < 3 ? 34 : 18;                // три крупных не влезли бы по ширине
                    b.bw = b.jumbo.length * s - 2;
                    b.bh = s - 2;
                    break;
                }
                b.lines = Wrap.lines(m.text(), MAXB - 10, false);
                if (b.lines.isEmpty()) b.lines = List.of("");
                int w = 0;
                for (String l : b.lines) w = Math.max(w, width(l, false));
                b.bw = Math.max(16, w + 10);
                b.bh = b.lines.size() * 9 + 5;
            }
            default -> {                                                // видео, посылка — карточкой с текстом
                b.lines = Wrap.clamp(ClientChat.preview(m), MAXB - 24, false, 2);
                b.bw = MAXB;
                b.bh = Math.max(20, b.lines.size() * 9 + 6);
            }
        }
    }

    private void drawRow(GuiGraphics g, Room r, Row it, int y, int mx, int my, int top, int bottom) {
        switch (it.kind) {
            case 0 -> textCentered(g, it.text, W / 2, y + 3, Theme.TEXT3, false, W - 16);
            case 1 -> text(g, ClientChat.name(it.msg.from()), 12, y, nameColor(it.msg.from()), false, W - 24);
            case 3 -> {
                for (int k = 0; k < it.lines.size(); k++) textCentered(g, it.lines.get(k), W / 2, y + 2 + k * 9, Theme.TEXT3, false, W - 20);
            }
            case 4 -> {
                boolean read = r != null && r.readByOthers >= it.msg.id();
                String s = tr(read ? "os.retrotech.phone.msg.read" : "os.retrotech.phone.msg.sent");
                text(g, s, W - 7 - width(s, false), y + 1, Theme.TEXT3, false, W - 14);
            }
            default -> bubble(g, r, it, y, mx, my, top, bottom);
        }
    }

    private static int nameColor(UUID id) {
        return NAME_COLORS[Math.floorMod(id.hashCode(), NAME_COLORS.length)];
    }

    private void bubble(GuiGraphics g, Room r, Row it, int y, int mx, int my, int top, int bottom) {
        Msg m = it.msg;
        int x = it.mine ? W - 6 - it.bw : 6;
        boolean held = pressRow == it && pressed && !moved || reactRow == it;
        int bg = it.mine ? BLUE : Theme.dark ? 0xFF2C2C30 : 0xFFE9E9EB;
        int fg = it.mine ? Theme.WHITE : Theme.TEXT, fg2 = it.mine ? 0xD9FFFFFF : Theme.TEXT2;
        if (held) bg = Theme.mix(bg, it.mine ? 0xFF000000 : (Theme.dark ? 0xFFFFFFFF : 0xFF000000), 0.12F);
        if (m.kind() == ChatData.STICKER) {
            int s = Math.floorMod(m.ints().length > 0 ? m.ints()[0] : 0, STICKERS.length);
            float age = (System.currentTimeMillis() - m.time()) / 1000F;
            float pop = age < 0.4F ? Anim.easeOutBack(Math.max(0, age / 0.4F)) : 1;
            g.pose().pushPose();
            g.pose().translate(x + 18, y + 18, 0);
            g.pose().scale(1.5F * pop, 1.5F * pop, 1);
            sprite(g, STICKERS[s], -12, -12);
            g.pose().popPose();
        } else if (it.jumbo != null) {
            int k = it.jumbo.length < 3 ? 2 : 1;
            for (int i = 0; i < it.jumbo.length; i++) EmojiArt.big(g, it.jumbo[i], x + i * (16 * k + 2), y, k);
        } else {
            rect(g, x, y, it.bw, it.bh, 6, bg);
            if (it.tail) tail(g, x, y, it, bg);
            switch (m.kind()) {
                case ChatData.TEXT -> {
                    for (int k = 0; k < it.lines.size(); k++) text(g, it.lines.get(k), x + 5, y + 3 + k * 9, fg, false, it.bw - 8);
                }
                case ChatData.COORDS -> coords(g, m, x, y, it.bw, fg, fg2, it.mine, mx, my);
                default -> {
                    Sprite ic = m.kind() == ChatData.VIDEO ? OsAtlas.G_PLAY_S : m.kind() == ChatData.PARCEL ? OsAtlas.G_BOX : OsAtlas.G_INFO;
                    disc(g, x + 4, y + it.bh / 2 - 6, 12, it.mine ? 0x33FFFFFF : Theme.CONTROL2);
                    glyphCentered(g, ic, x + 10, y + it.bh / 2, fg);
                    for (int k = 0; k < it.lines.size(); k++) text(g, it.lines.get(k), x + 19, y + 3 + k * 9 + (it.lines.size() == 1 ? 3 : 0), fg, false, it.bw - 22);
                }
            }
        }
        // реакции — кружок над углом облачка
        if (!m.reactions().isEmpty()) {
            List<Integer> kinds = new ArrayList<>();
            int total = 0;
            for (ChatData.Reaction re : m.reactions()) {
                if (!Emoji.valid(re.kind())) continue;
                total++;
                if (!kinds.contains(re.kind())) kinds.add(re.kind());
            }
            if (total > 0) {
                int n = Math.min(3, kinds.size());
                String count = total > 1 ? String.valueOf(total) : "";
                int bw = n * 10 + 4 + (total > 1 ? width(count, false) + 1 : 0);
                int bx = Math.max(2, Math.min(W - bw - 2, it.mine ? x - 6 : x + it.bw - bw + 6)), by = y - 6;
                pill(g, bx - 1, by - 1, bw + 2, 14, Theme.BG);
                pill(g, bx, by, bw, 12, Theme.dark ? 0xFF3A3A3F : 0xFFE9E9EB);
                for (int k = 0; k < n; k++) EmojiArt.small(g, kinds.get(k), bx + 2 + k * 10, by + 2);
                if (total > 1) text(g, count, bx + 3 + n * 10, by + 2, Theme.TEXT2, false, 20);
            }
        }
    }

    /** Пиксельный хвостик облачка внизу у края, как в iMessage. */
    private static void tail(GuiGraphics g, int x, int y, Row it, int bg) {
        int by = y + it.bh;
        if (it.mine) {
            int ex = x + it.bw;
            fill(g, ex - 3, by - 3, 3, 3, bg);
            fill(g, ex, by - 2, 1, 2, bg);
            fill(g, ex + 1, by - 1, 1, 1, bg);
        } else {
            fill(g, x, by - 3, 3, 3, bg);
            fill(g, x - 1, by - 2, 1, 2, bg);
            fill(g, x - 2, by - 1, 1, 1, bg);
        }
    }

    private void coords(GuiGraphics g, Msg m, int x, int y, int bw, int fg, int fg2, boolean mine, int mx, int my) {
        int[] c = m.ints().length >= 3 ? m.ints() : new int[3];
        disc(g, x + 4, y + 4, 12, 0xFFFF3B30);
        glyphCentered(g, OsAtlas.G_PIN, x + 10, y + 10, Theme.WHITE);
        String label = m.text().isEmpty() ? tr("os.retrotech.chat.coords.title") : m.text();
        text(g, label, x + 19, y + 3, fg, true, bw - 22);
        text(g, c[0] + " " + c[1] + " " + c[2], x + 19, y + 12, fg2, false, bw - 22);
        String dim = m.strs().length > 0 ? m.strs()[0] : "";
        boolean active = Waypoint.active(c[0], c[1], c[2]);
        String b = tr(active ? "os.retrotech.phone.msg.unroute" : "os.retrotech.phone.msg.route");
        int bx = x + 4, by = y + 25, bww = bw - 8;
        boolean over = in(bx, by, bww, 11, mx, my);
        pill(g, bx, by, bww, 11, mine ? (over ? 0x59FFFFFF : 0x40FFFFFF) : (over ? Theme.CONTROL2 : Theme.CONTROL));
        glyph(g, OsAtlas.G_NAVI, bx + 4, by + 2, fg);
        text(g, b, bx + 13, by + 2, fg, false, bww - 16);
        hits.add(new Hit(bx, by, bww, 11, () -> {
            PhoneOs.click(1.3F);
            if (active) Waypoint.clear();
            else Waypoint.set(label, dim, c[0], c[1], c[2]);
        }));
    }

    private static void typingBubble(GuiGraphics g, int x, int y) {
        int bg = Theme.dark ? 0xFF2C2C30 : 0xFFE9E9EB;
        rect(g, x, y, 22, 12, 6, bg);
        fill(g, x, y + 9, 3, 3, bg);
        fill(g, x - 1, y + 10, 1, 2, bg);
        double t = System.nanoTime() / 1e9;
        for (int i = 0; i < 3; i++) {
            float a = (float) (0.5 + 0.5 * Math.sin(t * 6 - i * 0.9));
            disc(g, x + 5 + i * 5, y + 4, 3, Theme.mix(Theme.TEXT3, Theme.TEXT, a * 0.6F));
        }
    }

    private static int myReaction(Msg m) {
        UUID me = ClientChat.me();
        for (ChatData.Reaction re : m.reactions()) if (re.who().equals(me)) return re.kind();
        return -1;
    }

    private void reactionBar(GuiGraphics g, Room r, int base, int mx, int my, int top) {
        Row it = reactRow;
        float a = Anim.easeOutBack(Math.min(1, (System.nanoTime() - reactAt) / 2.2e8F));
        int bw = QUICK.length * 17 + 18, bh = 20;
        int y = Math.max(top + 2, base + it.y - bh - 4);
        int x = it.mine ? W - 2 - bw : 2;
        g.pose().pushPose();
        g.pose().translate(x + bw / 2F, y + bh / 2F, 0);
        g.pose().scale(a, a, 1);
        g.pose().translate(-x - bw / 2F, -y - bh / 2F, 0);
        try {
            pill(g, x, y + 2, bw, bh, 0x33000000);
            pill(g, x, y, bw, bh, Theme.dark ? 0xFF3A3A3F : 0xFFFFFFFF);
            int mine = myReaction(it.msg);
            long id = it.msg.id();
            for (int k = 0; k < QUICK.length; k++) {
                int gx = x + 3 + k * 17, kind = QUICK[k];
                boolean over = in(gx, y, 17, bh, mx, my);
                if (kind == mine) rect(g, gx, y + 1, 17, 18, 4, Theme.alpha(BLUE, 0x50));
                else if (over) rect(g, gx, y + 1, 17, 18, 4, Theme.HOVER);
                EmojiArt.big(g, kind, gx, y + (over ? 1 : 2), 1);
                hits.add(new Hit(gx, y, 17, bh, () -> {
                    if (r != null) ClientChat.react(r.conv.id(), id, kind);
                    reactRow = null;
                    PhoneOs.click(1.5F);
                }));
            }
            int px = x + bw - 15;
            disc(g, px, y + 4, 12, in(px, y, 15, bh, mx, my) ? Theme.CONTROL2 : Theme.CONTROL);
            glyphCentered(g, OsAtlas.G_PLUS, px + 6, y + 10, Theme.TEXT2);
            hits.add(new Hit(px, y, 15, bh, () -> {
                reactRow = null;
                openEmoji(id);
            }));
        } finally {
            g.pose().popPose();
        }
    }

    /** Панель эмодзи: msg — для реакции на это сообщение, 0 — для текста. */
    private void openEmoji(long msg) {
        tray = 2;
        trayAt = System.nanoTime();
        reactTo = msg;
        PhoneOs.click(1.3F);
    }

    // ------------------------------------------------------------------ поле ввода и «+»
    private void inputBar(GuiGraphics g, int mx, int my) {
        int y = H - INPUT;
        fill(g, 0, y, W, INPUT, Theme.BG2);
        fill(g, 0, y, W, 1, Theme.SEP);
        boolean op = in(3, y + 3, 13, 13, mx, my);
        disc(g, 3, y + 3, 13, op || tray != 0 ? Theme.CONTROL2 : Theme.CONTROL);
        glyphCentered(g, tray != 0 ? OsAtlas.G_X : OsAtlas.G_PLUS, 9, y + 9, Theme.TEXT2);
        hits.add(new Hit(1, y + 1, 17, 17, () -> {
            tray = tray == 0 ? 1 : 0;
            reactTo = 0;
            trayAt = System.nanoTime();
            PhoneOs.click(1.3F);
        }));
        int fx = 19, fw = W - 22, fh = 13, fy = y + 3;
        rect(g, fx, fy, fw, fh, 6, Theme.BG);
        outline(g, fx, fy, fw, fh, 6, focused ? Theme.alpha(BLUE, 0xA0) : Theme.SEP);
        boolean has = input.length() > 0;
        int tw = fw - 18;
        if (!has && !focused) text(g, tr("os.retrotech.phone.msg.field"), fx + 5, fy + 3, Theme.TEXT3, false, tw);
        else {
            String s = input.toString().replace('\n', ' ');
            while (width(s, false) > tw - 2 && s.length() > 1) s = s.substring(s.offsetByCodePoints(0, 1));       // видна последняя часть
            text(g, s, fx + 5, fy + 3, Theme.TEXT, false, tw);
            if (focused && System.currentTimeMillis() / 500 % 2 == 0) fill(g, fx + 5 + width(s, false) + 1, fy + 3, 1, 7, BLUE);
        }
        hits.add(new Hit(fx, fy, fw - 14, fh, () -> {
            focused = true;
            tray = 0;
            reactTo = 0;
        }));
        if (has) {
            int sx = fx + fw - 12, sy = fy + 1;
            boolean os = in(sx, sy, 11, 11, mx, my);
            disc(g, sx, sy, 11, os ? BLUE_DARK : BLUE);
            glyphCentered(g, OsAtlas.G_CHEV_U, sx + 5, sy + 5, Theme.WHITE);
            hits.add(new Hit(sx - 2, sy - 2, 15, 15, this::sendText));
        } else {
            int sx = fx + fw - 12;
            boolean on = tray == 2 && reactTo == 0;
            glyphCentered(g, OsAtlas.G_SMILE, sx + 5, fy + 6, on || in(sx - 2, fy, 14, fh, mx, my) ? BLUE : Theme.TEXT3);
            hits.add(new Hit(sx - 2, fy - 1, 15, 15, () -> {
                if (on) tray = 0;
                else openEmoji(0);
            }));
        }
    }

    private void trayPanel(GuiGraphics g, int mx, int my) {
        int h = trayH(), y = H - INPUT - h;
        fill(g, 0, y, W, h, Theme.BG2);
        fill(g, 0, y, W, 1, Theme.SEP);
        if (h < 10) return;
        if (tray == 1) {
            trayButton(g, 6, y + 6, OsAtlas.G_PIN, 0xFFFF3B30, tr("os.retrotech.phone.msg.place"), mx, my, () -> {
                send(ChatData.COORDS, tr("os.retrotech.chat.coords.here"), List.of());
                tray = 0;
            });
            trayButton(g, W / 2 + 2, y + 6, OsAtlas.G_SMILE, 0xFFFF9F0A, tr("os.retrotech.phone.msg.sticker"), mx, my, () -> {
                openEmoji(0);
                trayAt -= 1_000_000_000L;
            });
        } else {
            int full = 3 * 17 + EmojiPicker.TABS + 4;
            if (h < full) return;                                       // пока выезжает — только фон
            Room r = room();
            Msg target = null;
            if (reactTo != 0) for (Row it : rows) if (it.kind == 2 && it.msg.id() == reactTo) target = it.msg;
            long to = reactTo;
            picker.render(g, 1, y + 2, 7, 3, mx, my, target != null ? myReaction(target) : -1, BLUE,
                    (hx, hy, hw, hh, run) -> hits.add(new Hit(hx, hy, hw, hh, run)), k -> {
                        PhoneOs.click(1.5F);
                        if (to != 0) {
                            if (r != null) ClientChat.react(r.conv.id(), to, k);
                            tray = 0;
                            reactTo = 0;
                        } else {
                            focused = true;
                            insert(Emoji.text(k));
                        }
                    });
        }
    }

    private void trayButton(GuiGraphics g, int x, int y, Sprite icon, int color, String label, int mx, int my, Runnable r) {
        int w = W / 2 - 8;
        boolean over = in(x, y, w, 22, mx, my);
        rect(g, x, y, w, 22, 6, over ? Theme.HOVER : Theme.CARD);
        disc(g, x + 3, y + 5, 12, color);
        glyphCentered(g, icon, x + 9, y + 11, Theme.WHITE);
        text(g, label, x + 18, y + 7, Theme.TEXT, false, w - 19);
        hits.add(new Hit(x, y, w, 22, () -> {
            PhoneOs.click(1.3F);
            r.run();
        }));
    }

    private void sendText() {
        String t = input.toString().strip();
        if (t.isEmpty()) return;
        if (send(ChatData.TEXT, t, List.of())) input.setLength(0);             // слишком часто — текст остаётся в поле
    }

    private boolean send(int kind, String text, List<Integer> ints) {
        Room r = room();
        boolean ok = false;
        if (r != null) ok = ClientChat.sendMsg(r.conv.id(), null, kind, text, ints, List.of());
        else if (pendingTo != null) ok = ClientChat.sendMsg(-1, pendingTo, kind, text, ints, List.of());
        if (!ok) return false;
        cTarget = 0;
        PhoneOs.click(1.6F);
        return true;
    }

    @Override
    public boolean key(int key) {
        if (!wantsText()) return false;
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE) {
            if (input.length() > 0) input.setLength(input.offsetByCodePoints(input.length(), -1));
            return true;
        }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
            sendText();
            return true;
        }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_V && net.minecraft.client.gui.screens.Screen.hasControlDown()) {
            String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
            if (clip != null) insert(clip.replace('\n', ' ').replace('\t', ' '));
            return true;
        }
        return false;
    }

    @Override
    public void typed(char c) {
        if (!wantsText()) return;
        String s = pair.accept(c);
        if (s != null) insert(s);
    }

    private void insert(String s) {
        for (int i = 0; i < s.length(); ) {
            int c = s.codePointAt(i), n = Character.charCount(c);
            i += n;
            if (c < ' ' || c == 127 || c == '§' || c >= 0xD800 && c <= 0xDFFF || Emoji.junk(c)) continue;
            if (input.length() + n > ChatData.MAX_TEXT) break;
            input.appendCodePoint(c);
        }
        Room r = room();
        long now = System.currentTimeMillis();
        if (r != null && now - typingSentAt > 2500) {
            typingSentAt = now;
            ClientChat.typing(r.conv.id());
        }
    }

    // ------------------------------------------------------------------ касания
    private Row bubbleAt(int x, int y) {
        if (page != Page.CHAT) return null;
        int top = TOP + HEAD, bottom = H - INPUT - trayH();
        if (y < top || y >= bottom) return null;
        Room r = room();
        int base = bottom - 4 - contentH + Math.round(cScroll);
        if (r != null && !ClientChat.typing(r).isEmpty()) base -= 16;
        for (Row it : rows) {
            if (it.kind != 2) continue;
            int bx = it.mine ? W - 6 - it.bw : 6, by = base + it.y;
            if (in(bx, by, it.bw, it.bh, x, y)) return it;
        }
        return null;
    }

    /** Из кадра PhoneOs: долгое нажатие на облачко — реакции. */
    private void checkLong() {
        if (pressed && !moved && !longFired && pressRow != null && System.nanoTime() - pressAt > 420_000_000L) {
            longFired = true;
            reactRow = pressRow;
            reactAt = System.nanoTime();
            PhoneOs.click(1.7F);
        }
    }

    @Override
    public void press(int x, int y) {
        pressed = true;
        moved = false;
        longFired = false;
        pressX = x;
        pressY = y;
        pressAt = System.nanoTime();
        scrollStart = page == Page.CHAT ? cTarget : lTarget;
        pressRow = reactRow == null && tray == 0 ? bubbleAt(x, y) : null;
    }

    @Override
    public void drag(int x, int y) {
        if (!pressed) return;
        if (Math.abs(y - pressY) > 3 || Math.abs(x - pressX) > 3) moved = true;
        if (!moved || reactRow != null) return;
        if (page == Page.CHAT) cTarget = Math.max(0, Math.min(cMax, scrollStart + (y - pressY)));
        else lTarget = Math.max(0, Math.min(lMax, scrollStart - (y - pressY)));
    }

    @Override
    public void release(int x, int y) {
        // кнопки реакций и эмодзи мелкие: небольшой сдвиг пальца — всё ещё нажатие
        boolean tap = !moved || (reactRow != null || tray == 2) && Math.abs(x - pressX) < 9 && Math.abs(y - pressY) < 9;
        if (pressed && tap && !longFired && y >= TOP) {
            boolean hit = false;
            int from = reactRow != null && reactHits >= 0 ? reactHits : 0;
            for (int i = hits.size() - 1; i >= from; i--) {
                Hit h = hits.get(i);
                if (in(h.x, h.y, h.w, h.h, x, y)) {
                    h.run.run();
                    hit = true;
                    break;
                }
            }
            if (!hit) {
                if (reactRow != null) reactRow = null;                 // мимо панели реакций — закрыть
                else if (tray != 0 && y < H - INPUT - trayH()) {
                    tray = 0;
                    reactTo = 0;
                }
                else if (page == Page.CHAT && y < H - INPUT) focused = false;
            }
        }
        pressed = false;
        pressRow = null;
    }

    @Override
    public void scroll(double delta) {
        if (page == Page.CHAT && tray == 2) {
            picker.scroll(delta);
            return;
        }
        if (page == Page.CHAT) cTarget = Math.max(0, Math.min(cMax, cTarget + (float) delta * 14));
        else lTarget = Math.max(0, Math.min(lMax, lTarget - (float) delta * 14));
    }
}

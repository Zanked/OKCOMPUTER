package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.InputConstants;
import com.retrotech.chat.ChatData;
import com.retrotech.chat.ChatData.Msg;
import com.retrotech.chat.ChatData.Person;
import com.retrotech.chat.ChatData.Reaction;
import com.retrotech.chat.ChatNet;
import com.retrotech.chat.Emoji;
import com.retrotech.client.chat.ClientChat;
import com.retrotech.client.chat.ClientChat.Room;
import com.retrotech.client.chat.EmojiPicker;
import com.retrotech.client.chat.Faces;
import com.retrotech.client.chat.Waypoint;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.EmojiArt;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.client.tube.Thumbs;
import com.retrotech.client.tube.TubeStore;
import com.retrotech.delivery.Order;
import com.retrotech.tube.Tube;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * «Чирик» — мессенджер между компьютерами сервера: общий чат, личные, свои группы. Кроме текста — координаты с
 * маршрутом на экране игры, посылки другу через котика-курьера, видео из PearTube «смотреть вместе», эмодзи и реакции.
 * Сообщения раскладываются один раз (при изменении беседы или ширины) и рисуются только видимые.
 */
public final class ChatApp implements OsApp {
    static final int BLUE = 0xFF1F8FEA, GREEN = 0xFF2FA84F;
    private static final int KEY_PAGE_UP = 266, KEY_PAGE_DOWN = 267;           // GLFW
    private static final int SIDE = 128, HEAD = 28, INPUT = 26, ROW = 26;
    /** Быстрые реакции: ❤ 👍 😂 😮 😢 🔥; остальные — за «+». */
    private static final int[] QUICK = {0, 1, 2, 34, 39, 3};
    private static final int BAR_W = QUICK.length * 18 + 20, BAR_H = 20;
    private static final Sprite[] STICKERS = {OsAtlas.STICKER0, OsAtlas.STICKER1, OsAtlas.STICKER2, OsAtlas.STICKER3,
            OsAtlas.STICKER4, OsAtlas.STICKER5, OsAtlas.STICKER6, OsAtlas.STICKER7};
    /** Цвета имён в группах (по игроку). */
    private static final int[] NAME_COLORS = {0xFFE0533D, 0xFF2E8BD6, 0xFF2FA84F, 0xFF9B59D0, 0xFFE08A1E, 0xFF1AA6A0, 0xFFD6457F, 0xFF6C7A89};

    private final OsScreen os;
    private int w = 400, h = 250;

    // выбор
    private int roomId = Integer.MIN_VALUE;
    /** Личка игроку, с которым ещё не переписывались (беседа появится после первого сообщения). */
    private UUID pendingTo;
    /** В узком окне: true — показываем беседу, false — список. */
    private boolean showChat;

    // список
    private final com.retrotech.client.os.Smooth listScroll = new com.retrotech.client.os.Smooth();
    private final TextField search = new TextField(24);

    // переписка
    private final TextField input = new TextField(ChatData.MAX_TEXT);
    private final Map<Integer, String> drafts = new HashMap<>();
    private float fromBottom, fromBottomTarget;
    private int contentH;
    private long typingSentAt;
    private final List<Row> items = new ArrayList<>();
    private int layoutVersion = -1, layoutWidth = -1, layoutRoom = Integer.MIN_VALUE;
    private long lastSeenMsg;
    private int newBelow;

    // всплывающее
    private enum Pop { NONE, ATTACH, EMOJI, VIDEO, PARCEL, PLACE, GROUP_NEW, GROUP_EDIT }
    private Pop pop = Pop.NONE;
    private long popAt;
    private final TextField dialogField = new TextField(ChatData.MAX_NAME);
    private int dialogColor;
    private final Set<UUID> picked = new LinkedHashSet<>();
    private final Map<Integer, Integer> parcelSlots = new java.util.LinkedHashMap<>();
    private final com.retrotech.client.os.Smooth dialogScroll = new com.retrotech.client.os.Smooth();
    private final EmojiPicker picker = new EmojiPicker(18);
    /** Панель эмодзи открыта для реакции на это сообщение; 0 — вставляем в текст. */
    private long reactTo;

    // полоска реакций: у какого сообщения, над каким сейчас мышь и с какого момента, когда мышь ушла
    private long barMsg, hoverMsg;
    private long hoverAt, barInside;
    private boolean barPinned;

    private long lastSyncAsk;
    private long lastFrame = System.nanoTime();

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>(), topHits = new ArrayList<>();

    /** Строка раскладки переписки: сообщение или разделитель дня. */
    private static final class Row {
        Msg msg;
        String day;
        int y, h;
        boolean mine, first, last;
        List<String> lines;
        int bw, bh;            // размер пузыря
        int[] jumbo;           // сообщение только из 1–3 эмодзи — крупно и без пузыря
        List<Chip> chips = List.of();
        int chipRows;
    }

    /** Реакция под сообщением: эмодзи, сколько раз, место в ряду и сам ряд, ширина. */
    private record Chip(int kind, int count, int x, int row, int w) {}

    public ChatApp(OsScreen os) {
        this.os = os;
    }

    @Override
    public String title() {
        return tr("os.retrotech.app.chat");
    }

    @Override public int width() { return w; }
    @Override public int height() { return h; }

    @Override
    public void setSize(int w, int h) {
        this.w = w;
        this.h = h;
    }

    @Override public int defaultWidth() { return 400; }
    @Override public int defaultHeight() { return 250; }
    @Override public int minWidth() { return 230; }
    @Override public int minHeight() { return 180; }

    @Override
    public void opened() {
        ClientChat.askSync();
    }

    @Override
    public void closed() {
        saveDraft();
        ClientChat.view(Integer.MIN_VALUE);
        pop = Pop.NONE;
    }

    /** Открыть беседу (из уведомления). */
    public void openRoom(int id) {
        select(id, null);
    }

    // ------------------------------------------------------------------ раскладка
    private boolean wide() {
        return w >= 330;
    }

    private int listW() {
        return wide() ? SIDE : w;
    }

    private int chatX() {
        return wide() ? SIDE : 0;
    }

    private boolean chatVisible() {
        return wide() || showChat;
    }

    private Room room() {
        return roomId == Integer.MIN_VALUE ? null : ClientChat.room(roomId);
    }

    private void select(int id, UUID to) {
        saveDraft();
        roomId = id;
        pendingTo = to;
        showChat = true;
        fromBottom = fromBottomTarget = 0;
        layoutVersion = -1;
        newBelow = 0;
        lastSeenMsg = 0;
        barMsg = hoverMsg = reactTo = 0;
        barPinned = false;
        pop = Pop.NONE;
        input.set(drafts.getOrDefault(id == Integer.MIN_VALUE && to != null ? -to.hashCode() - 2 : id, ""));
        input.focused = true;
        ClientChat.view(id);
    }

    private void saveDraft() {
        int key = roomId == Integer.MIN_VALUE && pendingTo != null ? -pendingTo.hashCode() - 2 : roomId;
        if (key == Integer.MIN_VALUE) return;
        if (input.isEmpty()) drafts.remove(key);
        else drafts.put(key, input.text());
    }

    // ------------------------------------------------------------------ отрисовка
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        topHits.clear();
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - lastFrame) / 1e9F);
        lastFrame = now;
        if (System.currentTimeMillis() - lastSyncAsk > 5000) {       // кто в сети и где — раз в 5 секунд
            lastSyncAsk = System.currentTimeMillis();
            ClientChat.askSync();
        }
        // первое сообщение новому собеседнику: беседа появилась — переходим в неё
        if (pendingTo != null) {
            Room r = ClientChat.dmWith(pendingTo);
            if (r != null) {
                roomId = r.conv.id();
                pendingTo = null;
                ClientChat.view(roomId);
            }
        }
        if (roomId != Integer.MIN_VALUE && room() == null && pendingTo == null) {   // вышли из группы
            roomId = Integer.MIN_VALUE;
            showChat = false;
        }
        lastMx = mx;
        lastMy = my;
        checkAwaiting();
        Room r = room();
        if (r != null && chatVisible()) {
            ClientChat.shown();
            if (ClientChat.viewing() != roomId || r.unread > 0) ClientChat.view(roomId);
        }
        fromBottom += (fromBottomTarget - fromBottom) * (1 - (float) Math.exp(-dt * 18));
        if (Math.abs(fromBottomTarget - fromBottom) < 0.3F) fromBottom = fromBottomTarget;

        fill(g, 0, 0, w, h, Theme.BG);
        if (chatVisible()) chatPane(g, mx, my);
        if (wide() || !showChat) sidebar(g, mx, my);
        if (pop != Pop.NONE) popover(g, mx, my);
        if (input.changed) {
            input.changed = false;
            if (!input.isEmpty() && r != null && System.currentTimeMillis() - typingSentAt > 2500) {
                typingSentAt = System.currentTimeMillis();
                ClientChat.typing(r.conv.id());
            }
        }
    }

    // ---- список бесед
    private void sidebar(GuiGraphics g, int mx, int my) {
        int lw = listW();
        fill(g, 0, 0, lw, h, Theme.SIDEBAR);
        if (wide()) fill(g, lw - 1, 0, 1, h, Theme.dark ? 0xFF000000 : 0x1A000000);
        int top = 46;
        // строки (прокручиваются под шапкой)
        List<Room> rooms = ClientChat.rooms();
        String q = search.text().trim().toLowerCase(java.util.Locale.ROOT);
        List<Object> rows = new ArrayList<>();
        Set<UUID> withDm = new java.util.HashSet<>();
        for (Room r : rooms) {
            if (r.conv.kind() == ChatData.K_DM) withDm.add(ClientChat.partner(r));
            if (q.isEmpty() || ClientChat.title(r).toLowerCase(java.util.Locale.ROOT).contains(q)) rows.add(r);
        }
        List<Person> online = new ArrayList<>();
        for (Person p : ClientChat.people()) {
            if (!p.online() || p.id().equals(ClientChat.me()) || withDm.contains(p.id())) continue;
            if (q.isEmpty() || p.name().toLowerCase(java.util.Locale.ROOT).contains(q)) online.add(p);
        }
        int total = rows.size() * ROW + (online.isEmpty() ? 0 : 14 + online.size() * 20) + 6;
        float maxScroll = Math.max(0, total - (h - top));
        int off = listScroll.step(maxScroll);
        int y = top - off;
        for (Object o : rows) {
            Room r = (Room) o;
            if (y + ROW > top - 2 && y < h) roomRow(g, r, 4, y, lw - 8, mx, my);
            y += ROW;
        }
        if (!online.isEmpty()) {
            if (y + 14 > top && y < h) text(g, tr("os.retrotech.chat.online_h"), 10, y + 4, Theme.TEXT3, true, lw - 20);
            y += 14;
            for (Person p : online) {
                if (y + 20 > top && y < h) personRow(g, p, 4, y, lw - 8, mx, my);
                y += 20;
            }
        }
        if (rows.isEmpty() && online.isEmpty() && ClientChat.synced()) {
            textCentered(g, tr(q.isEmpty() ? "os.retrotech.chat.nobody" : "os.retrotech.chat.nothing"), lw / 2, top + 20, Theme.TEXT3, false, lw - 16);
        }
        if (!ClientChat.synced()) TubeApp.spinnerSmall(g, lw / 2, top + 24, Theme.TEXT3);
        // шапка поверх строк
        fill(g, 0, 0, lw, top, Theme.SIDEBAR);
        text(g, tr("os.retrotech.chat.chats"), 10, 22, Theme.TEXT, true, lw - 40);
        boolean overNew = in(lw - 19, 18, 15, 15, mx, my);
        Ui.iconButton(g, OsAtlas.G_PEOPLE, lw - 19, 18, 15, Theme.TEXT2, overNew);
        hit(lw - 19, 18, 15, 15, () -> openGroupDialog(null));
        int sy = 32, sw = lw - 12;
        pill(g, 6, sy, sw, 12, Theme.CONTROL);
        glyph(g, OsAtlas.G_SEARCH, 11, sy + 3, Theme.TEXT3);
        if (search.focused) outline(g, 5, sy - 1, sw + 2, 14, 6, Theme.alpha(BLUE, 0xB0));
        search.render(g, 21, sy + 3, sw - 20, tr("os.retrotech.chat.search"), BLUE);
        hit(6, sy, sw, 12, () -> {
            search.focused = true;
            input.focused = false;
            search.clickAt(21, lastMx);
        });
        if (maxScroll > 0) {
            int trackH = h - top - 4, barH = Math.max(14, Math.round(trackH * (h - top) / (float) total));
            int by = top + 2 + Math.round((trackH - barH) * (off / maxScroll));
            pill(g, lw - 4, by, 2, barH, Theme.dark ? 0x40FFFFFF : 0x30000000);
        }
    }

    private int lastMx, lastMy;

    private void roomRow(GuiGraphics g, Room r, int x, int y, int rw, int mx, int my) {
        boolean sel = r.conv.id() == roomId && chatVisible();
        boolean over = in(x, y, rw, ROW - 2, mx, my) && my >= 46;
        if (sel) rect(g, x, y, rw, ROW - 2, 4, BLUE);
        else if (over) rect(g, x, y, rw, ROW - 2, 4, Theme.HOVER);
        avatar(g, r, x + 3, y + 3, 18, sel ? BLUE : over ? Theme.HOVER : Theme.SIDEBAR);
        if (r.conv.kind() == ChatData.K_DM) {
            Person p = ClientChat.person(ClientChat.partner(r));
            if (p != null && p.online()) onlineDot(g, x + 16, y + 16, sel ? BLUE : Theme.SIDEBAR);
        }
        int tx = x + 25, tw = rw - 27;
        Msg last = r.last();
        String time = last != null ? shortTime(last.time()) : "";
        int timeW = OsDraw.width(time, false);
        int fg = sel ? Theme.WHITE : Theme.TEXT, fg2 = sel ? 0xD9FFFFFF : Theme.TEXT2;
        text(g, ClientChat.title(r), tx, y + 3, fg, true, tw - timeW - 4);
        textRight(g, time, x + rw - 3, y + 3, sel ? 0xCCFFFFFF : Theme.TEXT3, false, 40);
        String prev = preview(r);
        int badgeW = r.unread > 0 ? OsDraw.width(String.valueOf(Math.min(99, r.unread)), true) + 8 : 0;
        text(g, prev, tx, y + 13, fg2, false, tw - badgeW - 3);
        if (r.unread > 0) {
            String n = String.valueOf(Math.min(99, r.unread));
            int bx = x + rw - 3 - badgeW;
            pill(g, bx, y + 12, badgeW, 9, sel ? Theme.WHITE : BLUE);
            textCentered(g, n, bx + badgeW / 2, y + 13, sel ? BLUE : Theme.WHITE, true, badgeW);
        }
        hitList(x, y, rw, ROW - 2, () -> select(r.conv.id(), null));
    }

    private String preview(Room r) {
        if (!ClientChat.typing(r).isEmpty()) return tr("os.retrotech.chat.typing_short");
        Msg m = r.last();
        if (m == null) return r.conv.kind() == ChatData.K_GLOBAL ? tr("os.retrotech.chat.global_hint") : "";
        String p = ClientChat.preview(m);
        if (m.kind() == ChatData.SYSTEM) return p;
        if (m.from().equals(ClientChat.me())) return tr("os.retrotech.chat.you") + ": " + p;
        if (r.conv.kind() != ChatData.K_DM) return ClientChat.name(m.from()) + ": " + p;
        return p;
    }

    private void personRow(GuiGraphics g, Person p, int x, int y, int rw, int mx, int my) {
        boolean sel = pendingTo != null && pendingTo.equals(p.id()) && chatVisible();
        boolean over = in(x, y, rw, 18, mx, my) && my >= 46;
        if (sel) rect(g, x, y, rw, 18, 4, BLUE);
        else if (over) rect(g, x, y, rw, 18, 4, Theme.HOVER);
        face(g, p.id(), x + 4, y + 1, 16);
        onlineDot(g, x + 15, y + 12, sel ? BLUE : Theme.SIDEBAR);
        text(g, p.name(), x + 25, y + 5, sel ? Theme.WHITE : Theme.TEXT, false, rw - 30);
        hitList(x, y, rw, 18, () -> {
            Room r = ClientChat.dmWith(p.id());
            if (r != null) select(r.conv.id(), null);
            else select(Integer.MIN_VALUE, p.id());
        });
    }

    private void hitList(int x, int y, int rw, int rh, Runnable r) {
        int top = Math.max(y, 46);
        if (y + rh <= top) return;
        hit(x, top, rw, y + rh - top, r);
    }

    // ---- аватарки
    private static void face(GuiGraphics g, UUID id, int x, int y, int size) {
        ResourceLocation skin = Faces.skin(id);
        blit(g, skin, x, y, size, size, 8, 8, 8, 8, 64, 64);
        blit(g, skin, x, y, size, size, 40, 8, 8, 8, 64, 64);
    }

    private static void onlineDot(GuiGraphics g, int x, int y, int ring) {
        disc(g, x - 1, y - 1, 7, ring);
        disc(g, x, y, 5, Theme.OK);
    }

    private void avatar(GuiGraphics g, Room r, int x, int y, int size, int bg) {
        switch (r.conv.kind()) {
            case ChatData.K_DM -> {
                face(g, ClientChat.partner(r), x + (size - 16) / 2, y + (size - 16) / 2, 16);
            }
            case ChatData.K_GLOBAL -> {
                rect(g, x, y, size, size, 4, 0xFF5856D6);
                glyphCentered(g, OsAtlas.G_GLOBE, x + size / 2, y + size / 2, Theme.WHITE);
            }
            default -> {
                rect(g, x, y, size, size, 4, Theme.ACCENTS[Math.floorMod(r.conv.color(), Theme.ACCENTS.length)]);
                String name = r.conv.name();
                String letter = name.isEmpty() ? "?" : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT);
                textCentered(g, letter, x + size / 2, y + (size - 7) / 2, Theme.WHITE, true, size);
            }
        }
    }

    // ---- беседа
    private void chatPane(GuiGraphics g, int mx, int my) {
        int x0 = chatX(), cw = w - x0;
        Room r = room();
        if (r == null && pendingTo == null) {
            emptyState(g, x0, cw);
            return;
        }
        int top = HEAD, bottom = h - INPUT;
        messages(g, r, x0, top, cw, bottom - top, mx, my);
        header(g, r, x0, cw, mx, my);
        inputBar(g, r, x0, cw, mx, my);
    }

    private void emptyState(GuiGraphics g, int x0, int cw) {
        int cx = x0 + cw / 2, cy = h / 2 - 16;
        sprite(g, OsAtlas.APP_CHAT, cx - 14, cy - 18);
        textCentered(g, tr("os.retrotech.chat.empty"), cx, cy + 16, Theme.TEXT, true, cw - 20);
        textCentered(g, tr("os.retrotech.chat.empty2"), cx, cy + 27, Theme.TEXT2, false, cw - 20);
    }

    private void header(GuiGraphics g, Room r, int x0, int cw, int mx, int my) {
        fill(g, x0, 0, cw, HEAD, Theme.BG);
        fill(g, x0, HEAD - 1, cw, 1, Theme.SEP);
        int x = x0 + 8;
        if (!wide()) {                                         // узкое окно: назад к списку
            x = x0 + 46;
            boolean over = in(x - 2, 7, 13, 14, mx, my);
            Ui.iconButton(g, OsAtlas.G_CHEV_L, x - 2, 7, 13, Theme.TEXT2, over);
            hit(x - 2, 7, 13, 14, () -> {
                saveDraft();
                showChat = false;
            });
            x += 14;
        }
        String title, sub;
        int subColor = Theme.TEXT2;
        if (r == null) {
            Person p = ClientChat.person(pendingTo);
            face(g, pendingTo, x, 6, 16);
            title = p != null ? p.name() : "?";
            sub = status(p);
            if (p != null && p.online()) subColor = GREEN;
        } else {
            avatar(g, r, x - 1, 5, 18, Theme.BG);
            title = ClientChat.title(r);
            switch (r.conv.kind()) {
                case ChatData.K_DM -> {
                    Person p = ClientChat.person(ClientChat.partner(r));
                    sub = status(p);
                    if (p != null && p.online()) subColor = GREEN;
                }
                case ChatData.K_GLOBAL -> sub = tr("os.retrotech.chat.online_n", onlineCount(null));
                default -> sub = tr("os.retrotech.chat.members", r.conv.members().size(), onlineCount(r.conv.members()));
            }
            List<UUID> typing = ClientChat.typing(r);
            if (!typing.isEmpty()) {
                sub = typing.size() == 1 && r.conv.kind() != ChatData.K_DM ? tr("os.retrotech.chat.typing", ClientChat.name(typing.get(0)))
                        : tr("os.retrotech.chat.typing_short");
                subColor = BLUE;
            }
        }
        int bx = x0 + cw - 8;
        // кнопки справа: группа (настройки), координаты
        if (r != null && r.conv.kind() == ChatData.K_GROUP) {
            bx -= 15;
            boolean over = in(bx, 7, 15, 15, mx, my);
            Ui.iconButton(g, OsAtlas.G_PEOPLE, bx, 7, 15, Theme.TEXT2, over);
            Room rr = r;
            hit(bx, 7, 15, 15, () -> openGroupDialog(rr));
        }
        bx -= 17;
        boolean overPin = in(bx, 7, 15, 15, mx, my);
        Ui.iconButton(g, OsAtlas.G_PIN, bx, 7, 15, 0xFFE5283A, overPin);
        hit(bx, 7, 15, 15, () -> openPlaceDialog());
        int tx = x + 22;
        text(g, title, tx, 5, Theme.TEXT, true, bx - tx - 4);
        text(g, sub, tx, 15, subColor, false, bx - tx - 4);
    }

    private static int onlineCount(List<UUID> members) {
        int n = 0;
        for (Person p : ClientChat.people()) if (p.online() && (members == null || members.contains(p.id()))) n++;
        return n;
    }

    private static String status(Person p) {
        if (p == null || !p.online()) return tr("os.retrotech.chat.s.offline");
        if (p.distance() < 0) return tr("os.retrotech.chat.s.online");
        if (p.distance() < 8) return tr("os.retrotech.chat.s.near");
        return tr("os.retrotech.chat.s.dist", p.distance(), tr("os.retrotech.chat.dir" + p.dir()));
    }

    // ---- сообщения
    private Room layoutOf;

    private void layout(Room r, int cw) {
        int ver = r != null ? r.version : 0;
        int id = r != null ? r.conv.id() : Integer.MIN_VALUE;
        if (ver == layoutVersion && cw == layoutWidth && id == layoutRoom && r == layoutOf) return;
        layoutOf = r;
        layoutVersion = ver;
        layoutWidth = cw;
        layoutRoom = id;
        items.clear();
        if (r == null) {
            contentH = 0;
            return;
        }
        boolean group = r.conv.kind() != ChatData.K_DM;
        int maxB = Math.min(210, (cw - (group ? 34 : 24)) * 3 / 4);
        int y = 6;
        LocalDate prevDay = null;
        Msg prev = null;
        List<Msg> ms = r.msgs;
        for (int i = 0; i < ms.size(); i++) {
            Msg m = ms.get(i);
            LocalDate day = LocalDateTime.ofInstant(Instant.ofEpochMilli(m.time()), ZoneId.systemDefault()).toLocalDate();
            if (!day.equals(prevDay)) {
                Row d = new Row();
                d.day = dayLabel(day);
                d.y = y;
                d.h = 18;
                items.add(d);
                y += d.h;
                prevDay = day;
                prev = null;
            }
            Row it = new Row();
            it.msg = m;
            it.mine = m.from().equals(ClientChat.me());
            it.first = prev == null || !prev.from().equals(m.from()) || prev.kind() == ChatData.SYSTEM || m.time() - prev.time() > 180_000;
            Msg next = i + 1 < ms.size() ? ms.get(i + 1) : null;
            it.last = next == null || !next.from().equals(m.from()) || next.kind() == ChatData.SYSTEM || next.time() - m.time() > 180_000;
            measure(it, group, maxB);
            if (it.first && i > 0) y += 3;
            it.y = y;
            items.add(it);
            y += it.h + 2;
            prev = m;
        }
        contentH = y + 4 + (statusRow(r, prev) ? 10 : 0);
    }

    /** Под последним сообщением беседы, если оно моё, — «Отправлено» / «Прочитано». */
    private static boolean statusRow(Room r, Msg last) {
        return last != null && last.kind() != ChatData.SYSTEM && r.conv.kind() != ChatData.K_GLOBAL && last.from().equals(ClientChat.me());
    }

    /** Реакции сообщения рядами не шире maxW. */
    private static void chips(Row it, int maxW) {
        Map<Integer, Integer> counts = new java.util.LinkedHashMap<>();
        for (Reaction re : it.msg.reactions()) if (Emoji.valid(re.kind())) counts.merge(re.kind(), 1, Integer::sum);
        if (counts.isEmpty()) return;
        it.chips = new ArrayList<>();
        int x = 0, row = 0;
        for (Map.Entry<Integer, Integer> e : counts.entrySet()) {
            int cw = 19 + OsDraw.width(String.valueOf(e.getValue()), true);
            if (x > 0 && x + cw > maxW) {
                x = 0;
                row++;
            }
            it.chips.add(new Chip(e.getKey(), e.getValue(), x, row, cw));
            x += cw + 2;
        }
        it.chipRows = row + 1;
    }

    private void measure(Row it, boolean group, int maxB) {
        Msg m = it.msg;
        boolean showName = group && !it.mine && it.first && m.kind() != ChatData.SYSTEM;
        int nameH = showName ? 10 : 0;
        switch (m.kind()) {
            case ChatData.TEXT -> {
                it.jumbo = Emoji.only(m.text(), 3);
                if (it.jumbo != null) {
                    it.bw = it.jumbo.length * 34 - 2;
                    it.bh = 32 + 11 + nameH;
                    break;
                }
                String time = shortTime(m.time());
                int timeW = OsDraw.width(time, false) + 6;
                it.lines = wrap(m.text(), maxB - 12);
                int widest = 0;
                for (String l : it.lines) widest = Math.max(widest, OsDraw.width(l, false));
                int lastW = OsDraw.width(it.lines.get(it.lines.size() - 1), false);
                boolean timeFits = lastW + timeW <= maxB - 12;
                int lines = it.lines.size() + (timeFits ? 0 : 1);
                it.bw = Math.max(Math.max(widest, timeFits ? lastW + timeW : timeW), showName ? OsDraw.width(ClientChat.name(m.from()), true) : 0) + 12;
                it.bh = lines * 10 + 7 + nameH;
            }
            case ChatData.COORDS -> {
                it.bw = 150;
                it.bh = 40 + 37 + nameH;
            }
            case ChatData.PARCEL -> {
                it.bw = 160;
                it.bh = 76 + nameH;
            }
            case ChatData.VIDEO -> {
                it.bw = 160;
                it.lines = wrap(m.strs().length > 1 ? m.strs()[1] : "", 148);
                if (it.lines.size() > 2) it.lines = it.lines.subList(0, 2);
                it.bh = 90 + 8 + it.lines.size() * 10 + 22 + nameH;
            }
            case ChatData.STICKER -> {
                it.bw = 48;
                it.bh = 48 + 10 + nameH;
            }
            case ChatData.SYSTEM -> {
                it.lines = wrap(ClientChat.system(m), Math.max(60, maxB));
                it.bw = 0;
                it.bh = it.lines.size() * 10 + 4;
            }
            default -> {
                it.bw = 60;
                it.bh = 18;
            }
        }
        chips(it, maxB);
        it.h = it.bh + it.chipRows * 14;
    }

    private void messages(GuiGraphics g, Room r, int x0, int top, int cw, int vh, int mx, int my) {
        layout(r, cw);
        if (r == null) {                                     // новый собеседник
            textCentered(g, tr("os.retrotech.chat.first"), x0 + cw / 2, top + vh / 2 - 4, Theme.TEXT3, false, cw - 20);
            return;
        }
        if (!r.loaded) {
            TubeApp.spinner(g, x0 + cw / 2, top + vh / 2, Theme.alpha(Theme.TEXT2, 0xE6));
            return;
        }
        // свои сообщения: всегда к низу; новые чужие, когда пролистано вверх, — счётчик
        Msg newest = r.msgs.isEmpty() ? null : r.msgs.get(r.msgs.size() - 1);
        if (newest != null && newest.id() != lastSeenMsg) {
            if (lastSeenMsg != 0 && fromBottomTarget > 8 && !newest.from().equals(ClientChat.me())) newBelow++;
            else fromBottomTarget = 0;
            lastSeenMsg = newest.id();
        }
        int typingH = ClientChat.typing(r).isEmpty() ? 0 : 16;
        int total = contentH + typingH;
        float maxScroll = Math.max(0, total - vh);
        if (fromBottomTarget > maxScroll) fromBottomTarget = maxScroll;
        if (fromBottom > maxScroll) fromBottom = maxScroll;
        if (fromBottomTarget < 2) newBelow = 0;
        // если всё помещается — прижимаем к низу; иначе низ контента у низа окна минус прокрутка
        int base = top + vh - total + Math.round(fromBottom);
        msgBase = base;
        if (r.more && maxScroll - fromBottom < 40) ClientChat.loadOlder(r);
        if (r.loading && r.more) TubeApp.spinnerSmall(g, x0 + cw / 2, Math.max(top + 8, base - 8), Theme.TEXT3);
        boolean group = r.conv.kind() != ChatData.K_DM;
        long myLast = statusRow(r, newest) ? newest.id() : 0;
        for (Row it : items) {
            int y = base + it.y;
            if (y > top + vh || y + it.h < top) continue;
            if (it.day != null) {
                int dw = OsDraw.width(it.day, false) + 12;
                pill(g, x0 + (cw - dw) / 2, y + 3, dw, 11, Theme.CONTROL);
                textCentered(g, it.day, x0 + cw / 2, y + 5, Theme.TEXT2, false, dw);
                continue;
            }
            int bx = bubbleX(it, x0, cw, group);
            drawMsg(g, r, it, bx, y, x0, cw, group, mx, my, it.msg.id() == myLast);
        }
        int ty = base + contentH;
        if (typingH > 0 && ty < top + vh) typingRow(g, r, x0 + 10, ty);
        updateBar(g, r, base, x0, top, cw, vh, group, mx, my);
        if (newBelow > 0 && fromBottomTarget > 8) {
            String s = tr("os.retrotech.chat.newmsgs", newBelow);
            int bw = OsDraw.width(s, true) + 18, bxx = x0 + cw - bw - 8, byy = top + vh - 18;
            pill(g, bxx, byy, bw, 13, BLUE);
            glyph(g, OsAtlas.G_CHEV_D, bxx + 5, byy + 4, Theme.WHITE);
            text(g, s, bxx + 13, byy + 3, Theme.WHITE, true, bw);
            hit(bxx, byy, bw, 13, () -> {
                fromBottomTarget = 0;
                newBelow = 0;
            });
        }
        if (maxScroll > 0) {
            int barH = Math.max(14, Math.round(vh * vh / (float) total));
            int by = top + 2 + Math.round((vh - 4 - barH) * (1 - fromBottom / maxScroll));
            pill(g, w - 4, by, 2, barH, Theme.dark ? 0x40FFFFFF : 0x30000000);
        }
    }

    private int bubbleX(Row it, int x0, int cw, boolean group) {
        if (it.msg.kind() == ChatData.SYSTEM) return x0;
        return it.mine ? x0 + cw - 10 - it.bw : x0 + (group ? 28 : 10);
    }

    private void typingRow(GuiGraphics g, Room r, int x, int y) {
        rect(g, x, y + 2, 26, 12, 6, Theme.CONTROL);
        double t = System.nanoTime() / 1e9;
        for (int k = 0; k < 3; k++) {
            int dy = (int) Math.round(Math.max(0, Math.sin(t * 7 - k * 0.9)) * 2);
            fill(g, x + 6 + k * 6, y + 7 - dy, 3, 3, Theme.TEXT2);
        }
    }

    private void drawMsg(GuiGraphics g, Room r, Row it, int bx, int y, int x0, int cw, boolean group, int mx, int my, boolean myLast) {
        Msg m = it.msg;
        if (m.kind() == ChatData.SYSTEM) {
            for (int i = 0; i < it.lines.size(); i++) textCentered(g, it.lines.get(i), x0 + cw / 2, y + 2 + i * 10, Theme.TEXT3, false, cw - 20);
            return;
        }
        boolean showName = group && !it.mine && it.first;
        if (group && !it.mine && it.last) face(g, m.from(), x0 + 8, y + it.bh - 16, 16);
        int bg = it.mine ? BLUE : Theme.CONTROL, fg = it.mine ? Theme.WHITE : Theme.TEXT, fg2 = it.mine ? 0xCCFFFFFF : Theme.TEXT3;
        int cy = y;
        switch (m.kind()) {
            case ChatData.TEXT -> {
                if (it.jumbo != null) {
                    if (showName) {
                        text(g, ClientChat.name(m.from()), bx, y, nameColor(m.from()), true, 120);
                        cy += 10;
                    }
                    for (int i = 0; i < it.jumbo.length; i++) EmojiArt.big(g, it.jumbo[i], bx + i * 34, cy, 2);
                    String t = shortTime(m.time());
                    if (it.mine) textRight(g, t, bx + it.bw, cy + 34, Theme.TEXT3, false, 40);
                    else text(g, t, bx, cy + 34, Theme.TEXT3, false, 40);
                    break;
                }
                rect(g, bx, y, it.bw, it.bh, 6, bg);
                if (showName) {
                    text(g, ClientChat.name(m.from()), bx + 6, y + 4, nameColor(m.from()), true, it.bw - 12);
                    cy += 10;
                }
                for (int i = 0; i < it.lines.size(); i++) text(g, it.lines.get(i), bx + 6, cy + 4 + i * 10, fg, false, it.bw);
                textRight(g, shortTime(m.time()), bx + it.bw - 5, y + it.bh - 10, fg2, false, 40);
            }
            case ChatData.COORDS -> coordsCard(g, it, bx, y, showName, mx, my);
            case ChatData.PARCEL -> parcelCard(g, r, it, bx, y, showName, mx, my);
            case ChatData.VIDEO -> videoCard(g, it, bx, y, showName, mx, my);
            case ChatData.STICKER -> {
                if (showName) {
                    text(g, ClientChat.name(m.from()), bx, y, nameColor(m.from()), true, 80);
                    cy += 10;
                }
                int s = Math.floorMod(m.ints().length > 0 ? m.ints()[0] : 0, STICKERS.length);
                float age = (System.currentTimeMillis() - m.time()) / 1000F;
                float pop = age < 0.4F ? Anim.easeOutBack(Math.max(0, age / 0.4F)) : 1;      // свежий стикер «выпрыгивает»
                g.pose().pushPose();
                g.pose().translate(bx + 24, cy + 24, 0);
                g.pose().scale(pop, pop, 1);
                sprite(g, STICKERS[s], -24, -24, 2);
                g.pose().popPose();
                String t = shortTime(m.time());
                if (it.mine) textRight(g, t, bx + 48, cy + 49, Theme.TEXT3, false, 40);
                else text(g, t, bx, cy + 49, Theme.TEXT3, false, 40);
            }
            default -> {}
        }
        // реакции
        if (!it.chips.isEmpty()) {
            int mine = -1;
            for (Reaction re : m.reactions()) if (re.who().equals(ClientChat.me())) mine = re.kind();
            int[] rowW = new int[it.chipRows];
            for (Chip c : it.chips) rowW[c.row] = c.x + c.w;
            for (Chip c : it.chips) {
                int rx = (it.mine ? bx + it.bw - rowW[c.row] : bx) + c.x, ry = y + it.bh + 2 + c.row * 14;
                boolean me = c.kind == mine;
                pill(g, rx, ry, c.w, 12, me ? Theme.alpha(BLUE, 0x40) : Theme.CONTROL);
                if (me) outline(g, rx, ry, c.w, 12, 5, Theme.alpha(BLUE, 0xA0));
                EmojiArt.small(g, c.kind, rx + 4, ry + 2);
                text(g, String.valueOf(c.count), rx + 15, ry + 2, me ? BLUE : Theme.TEXT2, true, 20);
                hitIn(rx, ry, c.w, 12, () -> {
                    os.click();
                    ClientChat.react(r.conv.id(), m.id(), c.kind);
                });
            }
        }
        // прочитано / отправлено под последним своим
        if (myLast) {
            boolean read = r.readByOthers >= m.id();
            String s = tr(read ? "os.retrotech.chat.read" : "os.retrotech.chat.sent");
            int sw = OsDraw.width(s, false), sx = bx + it.bw - sw, sy = y + it.h + 1;
            if (sy + 9 < h - INPUT) {
                text(g, s, sx, sy, read ? BLUE : Theme.TEXT3, false, sw + 2);
                glyph(g, read ? OsAtlas.G_CHECKS : OsAtlas.G_CHECK, sx - (read ? 13 : 9), sy + 1, read ? BLUE : Theme.TEXT3);
            }
        }
    }

    private static int nameColor(UUID id) {
        return NAME_COLORS[Math.floorMod(id.hashCode(), NAME_COLORS.length)];
    }

    private Row rowOf(long id) {
        if (id != 0) for (Row it : items) if (it.msg != null && it.msg.id() == id) return it;
        return null;
    }

    private int[] barRect(Row it, int base, int x0, int cw, boolean group) {
        int bx = bubbleX(it, x0, cw, group);
        int x = it.mine ? bx + it.bw - BAR_W : bx;
        return new int[] {Math.max(x0 + 4, Math.min(x0 + cw - BAR_W - 4, x)), Math.max(HEAD + 2, base + it.y - BAR_H)};
    }

    /**
     * Полоска реакций: появляется, если задержать мышь на сообщении (или сразу по правой кнопке), и не исчезает, пока
     * мышь на сообщении или на самой полоске, — до неё можно спокойно довести курсор.
     */
    private void updateBar(GuiGraphics g, Room r, int base, int x0, int top, int cw, int vh, boolean group, int mx, int my) {
        if (pop != Pop.NONE) {
            barMsg = 0;
            barPinned = false;
            return;
        }
        long now = System.nanoTime();
        Row bar = rowOf(barMsg);
        if (bar != null && (base + bar.y > top + vh || base + bar.y + bar.h < top)) bar = null;     // пролистали
        if (bar == null) {
            barMsg = 0;
            barPinned = false;
        }
        boolean onBar = false;
        if (bar != null) {
            int[] b = barRect(bar, base, x0, cw, group);
            onBar = in(b[0] - 4, b[1] - 4, BAR_W + 8, BAR_H + 6, mx, my);
        }
        Row over = null;
        if (!onBar && my > top && my < top + vh) {
            for (Row it : items) {
                if (it.msg == null || it.msg.kind() == ChatData.SYSTEM) continue;
                if (in(bubbleX(it, x0, cw, group) - 4, base + it.y, it.bw + 8, it.bh, mx, my)) over = it;
            }
        }
        if (onBar || over != null && over == bar) barInside = now;
        else if (over != null) {
            if (over.msg.id() != hoverMsg) {
                hoverMsg = over.msg.id();
                hoverAt = now;
            }
            if (!barPinned && now - hoverAt > 300_000_000L) {
                barMsg = hoverMsg;
                barInside = now;
                bar = over;
            }
        } else hoverMsg = 0;
        if (bar != null && !barPinned && now - barInside > 350_000_000L) {
            barMsg = 0;
            bar = null;
        }
        if (bar != null) {
            int[] b = barRect(bar, base, x0, cw, group);
            reactionBar(g, r, bar.msg, b[0], b[1]);
        }
    }

    private static int myReaction(Msg m) {
        for (Reaction re : m.reactions()) if (re.who().equals(ClientChat.me())) return re.kind();
        return -1;
    }

    private void reactionBar(GuiGraphics g, Room r, Msg m, int x, int y) {
        int mine = myReaction(m);
        g.pose().pushPose();
        g.pose().translate(0, 0, 30);
        shadow(g, x, y, BAR_W, BAR_H, 6, Theme.dark ? 0x60 : 0x28);
        rect(g, x, y, BAR_W, BAR_H, 5, Theme.dark ? 0xFF3A3A3F : 0xFFFFFFFF);
        outline(g, x, y, BAR_W, BAR_H, 5, Theme.dark ? 0x26FFFFFF : 0x1A000000);
        topHits.add(new Hit(x, y, BAR_W, BAR_H, () -> {}));
        for (int k = 0; k < QUICK.length; k++) {
            int kind = QUICK[k], gx = x + 2 + k * 18;
            boolean over = in(gx, y + 1, 18, 18, lastMx, lastMy);
            if (kind == mine) rect(g, gx, y + 1, 18, 18, 4, Theme.alpha(BLUE, 0x50));
            else if (over) rect(g, gx, y + 1, 18, 18, 4, Theme.HOVER);
            EmojiArt.big(g, kind, gx + 1, y + 2 - Math.round(Anim.hover(gx, y, 83, over)), 1);
            topHits.add(new Hit(gx, y, 18, BAR_H, () -> react(r, m.id(), kind)));
        }
        int px = x + BAR_W - 17;
        boolean over = in(px, y, 17, BAR_H, lastMx, lastMy);
        disc(g, px + 1, y + 3, 14, over ? Theme.CONTROL2 : Theme.CONTROL);
        glyph(g, OsAtlas.G_PLUS, px + 5, y + 7, Theme.TEXT2);
        topHits.add(new Hit(px, y, 17, BAR_H, () -> {
            togglePop(Pop.EMOJI);
            reactTo = m.id();
        }));
        g.pose().popPose();
    }

    private void react(Room r, long msg, int kind) {
        os.click();
        ClientChat.react(r.conv.id(), msg, kind);
        barMsg = 0;
        barPinned = false;
        hoverMsg = msg;                                      // не выскакивать снова сразу под курсором
        hoverAt = System.nanoTime() + 900_000_000L;
    }

    /** Правая кнопка по сообщению — реакции сразу. */
    @Override
    public boolean rightClick(int mx, int my) {
        Room r = room();
        if (r == null || !r.loaded || !chatVisible() || my <= HEAD || my >= h - INPUT) return false;
        int x0 = chatX(), cw = w - x0;
        boolean group = r.conv.kind() != ChatData.K_DM;
        for (Row it : items) {
            if (it.msg == null || it.msg.kind() == ChatData.SYSTEM) continue;
            if (!in(bubbleX(it, x0, cw, group) - 4, msgBase + it.y, it.bw + 8, it.h, mx, my)) continue;
            os.click();
            pop = Pop.NONE;
            barMsg = it.msg.id();
            barPinned = true;
            return true;
        }
        return false;
    }

    /** Верх содержимого переписки в окне на последнем кадре. */
    private int msgBase;

    // ---- карточки
    private void cardName(GuiGraphics g, Row it, int x, int y) {
        text(g, ClientChat.name(it.msg.from()), x + 6, y + 4, nameColor(it.msg.from()), true, it.bw - 12);
    }

    private void coordsCard(GuiGraphics g, Row it, int x, int y, boolean showName, int mx, int my) {
        Msg m = it.msg;
        int bg = it.mine ? BLUE : Theme.CONTROL, fg = it.mine ? Theme.WHITE : Theme.TEXT, fg2 = it.mine ? 0xD9FFFFFF : Theme.TEXT2;
        rect(g, x, y, it.bw, it.bh, 6, bg);
        if (showName) {
            cardName(g, it, x, y);
            y += 10;
        }
        int[] c = m.ints().length >= 3 ? m.ints() : new int[3];
        miniMap(g, x + 3, y + 3, it.bw - 6, 37, c[0], c[2]);
        String label = m.text().isEmpty() ? tr("os.retrotech.chat.coords.title") : m.text();
        text(g, label, x + 6, y + 44, fg, true, it.bw - 12);
        String xyz = "X " + c[0] + " · Y " + c[1] + " · Z " + c[2];
        text(g, xyz, x + 6, y + 54, fg2, false, it.bw - 12);
        String dim = m.strs().length > 0 ? m.strs()[0] : "";
        var player = Minecraft.getInstance().player;
        boolean same = player != null && player.level().dimension().location().toString().equals(dim);
        String dist = same ? tr("msg.retrotech.chat.dist", (int) Math.round(Math.hypot(c[0] + 0.5 - player.getX(), c[2] + 0.5 - player.getZ())))
                : tr("os.retrotech.chat.coords.other");
        text(g, dist, x + 6, y + 65, fg2, false, 80);
        boolean active = Waypoint.active(c[0], c[1], c[2]);
        String b = tr(active ? "os.retrotech.chat.coords.unroute" : "os.retrotech.chat.coords.route");
        int bw = OsDraw.width(b, true) + 14, bx = x + it.bw - bw - 5, by = y + 62;
        boolean over = in(bx, by, bw, 12, mx, my);
        pill(g, bx, by, bw, 12, it.mine ? (over ? 0xFFF0F6FF : Theme.WHITE) : (over ? 0xFF1A7FD4 : BLUE));
        glyph(g, OsAtlas.G_NAVI, bx + 4, by + 3, it.mine ? BLUE : Theme.WHITE);
        text(g, b, bx + 12, by + 2, it.mine ? BLUE : Theme.WHITE, true, bw);
        String name = label;
        hitIn(bx, by, bw, 12, () -> {
            os.click();
            if (active) Waypoint.clear();
            else Waypoint.set(name, dim, c[0], c[1], c[2]);
        });
    }

    /** Карта-«превью» местности: вода, трава, дорожки и домики, всегда одинаковые для одних координат. */
    private static void miniMap(GuiGraphics g, int x, int y, int mw, int mh, int wx, int wz) {
        long seed = (wx >> 4) * 341873128712L + (wz >> 4) * 132897987541L;
        java.util.Random rnd = new java.util.Random(seed);
        rect(g, x, y, mw, mh, 4, 0xFF7BBF5A);
        int cell = 4;
        for (int cy = 0; cy < mh / cell; cy++) {
            for (int cx = 0; cx < mw / cell; cx++) {
                double n = Math.sin((cx + (wx & 63) * 0.3) * 0.35) + Math.cos((cy + (wz & 63) * 0.3) * 0.45) + rnd.nextDouble() * 0.35;
                int col = n > 1.35 ? 0xFF4A8FD8 : n > 1.15 ? 0xFFD9C98F : n < -0.9 ? 0xFF5E9E45 : -1;
                if (col != -1) fill(g, x + cx * cell, y + cy * cell, cell, cell, col);
            }
        }
        int pathY = y + mh / 2 + 3, pathX = x + mw / 2;
        fill(g, x + 2, pathY, mw - 4, 2, 0xFFE2D3A0);
        fill(g, pathX, y + 3, 2, mh - 6, 0xFFE2D3A0);
        for (int k = 0; k < 4; k++) {
            int hx = x + 8 + rnd.nextInt(Math.max(1, mw - 20)), hy = y + 4 + rnd.nextInt(Math.max(1, mh - 14));
            fill(g, hx, hy + 2, 6, 4, 0xFFA0703E);
            fill(g, hx - 1, hy, 8, 2, 0xFF7A4A2A);
        }
        roundCorners(g, x, y, mw, mh, 0x00000000);
        disc(g, pathX - 4, pathY - 12, 10, 0xFFFFFFFF);
        disc(g, pathX - 3, pathY - 11, 8, 0xFFE5283A);
        fill(g, pathX, pathY - 3, 2, 4, 0xFFE5283A);
        fill(g, pathX, pathY - 8, 2, 2, Theme.WHITE);
    }

    private void parcelCard(GuiGraphics g, Room r, Row it, int x, int y, boolean showName, int mx, int my) {
        Msg m = it.msg;
        int bg = it.mine ? BLUE : Theme.CONTROL, fg = it.mine ? Theme.WHITE : Theme.TEXT, fg2 = it.mine ? 0xD9FFFFFF : Theme.TEXT2;
        rect(g, x, y, it.bw, it.bh, 6, bg);
        if (showName) {
            cardName(g, it, x, y);
            y += 10;
        }
        int status = m.ints().length > 1 ? m.ints()[1] : 0;
        sprite(g, OsAtlas.STICKER0, x + 5, y + 4);                 // котик-курьер
        String who = it.mine ? tr("os.retrotech.chat.parcel.to", r.conv.kind() == ChatData.K_DM ? ClientChat.name(ClientChat.partner(r)) : "")
                : tr("os.retrotech.chat.parcel.from", ClientChat.name(m.from()));
        text(g, who, x + 33, y + 6, fg, true, it.bw - 38);
        text(g, tr("os.retrotech.chat.parcel.st" + (status == ChatData.PARCEL_CANCELLED ? 9 : Math.max(0, Math.min(5, status)))), x + 33, y + 16, fg2, false, it.bw - 38);
        // что внутри
        int ix = x + 6, iy = y + 31;
        int n = Math.min(m.strs().length, m.ints().length - 2);
        boolean itemsVisible = iy >= HEAD && iy + 19 <= h - INPUT;          // 3D-предметы не прячутся под шапкой — не рисуем их там
        for (int i = 0; i < Math.min(n, 7) && itemsVisible; i++) {
            ResourceLocation id = ResourceLocation.tryParse(m.strs()[i]);
            Item item = id != null ? BuiltInRegistries.ITEM.get(id) : null;
            rect(g, ix + i * 21, iy, 19, 19, 3, it.mine ? 0x33FFFFFF : Theme.BG);
            if (item != null) item(g, new ItemStack(item), ix + i * 21 + 1, iy + 1, 16);
            int count = m.ints()[2 + i];
            if (count > 1) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 400);
                textRight(g, String.valueOf(count), ix + i * 21 + 19, iy + 11, Theme.WHITE, true, 20);
                g.pose().popPose();
            }
        }
        // шаги: собирает → в пути → у двери → вручено
        int step = status == ChatData.PARCEL_CANCELLED ? -1 : status <= Order.WAITING ? 0 : status == Order.EN_ROUTE ? 1 : status == Order.ARRIVED ? 2 : 3;
        int sx = x + 6, sw = it.bw - 12, sy = y + 56;
        for (int k = 0; k < 4; k++) {
            int seg = (sw - 6) / 4;
            int col = step < 0 ? (it.mine ? 0x40FFFFFF : Theme.CONTROL2) : k <= step ? (it.mine ? Theme.WHITE : BLUE) : (it.mine ? 0x40FFFFFF : Theme.CONTROL2);
            pill(g, sx + k * (seg + 2), sy, seg, 3, col);
        }
        if (it.mine && status <= Order.WAITING) {
            String c = tr("os.retrotech.chat.parcel.cancel");
            int cw2 = OsDraw.width(c, false), cx = x + it.bw - 6 - cw2;
            boolean over = in(cx - 2, sy + 5, cw2 + 4, 10, mx, my);
            text(g, c, cx, sy + 7, over ? Theme.WHITE : 0xCCFFFFFF, false, cw2 + 2);
            if (over) fill(g, cx, sy + 15, cw2, 1, Theme.WHITE);
            hitIn(cx - 2, sy + 5, cw2 + 4, 10, () -> {
                os.click();
                ClientChat.cancelParcel(roomId, m.id());
            });
        }
        if (!(it.mine && status <= Order.WAITING)) textRight(g, shortTime(m.time()), x + it.bw - 5, y + it.bh - 10 - (showName ? 10 : 0), fg2, false, 40);
    }

    private void videoCard(GuiGraphics g, Row it, int x, int y, boolean showName, int mx, int my) {
        Msg m = it.msg;
        int bg = it.mine ? BLUE : Theme.CONTROL, fg = it.mine ? Theme.WHITE : Theme.TEXT, fg2 = it.mine ? 0xD9FFFFFF : Theme.TEXT2;
        rect(g, x, y, it.bw, it.bh, 6, bg);
        if (showName) {
            cardName(g, it, x, y);
            y += 10;
        }
        String id = m.strs().length > 0 ? m.strs()[0] : "";
        String title = m.strs().length > 1 ? m.strs()[1] : "", channel = m.strs().length > 2 ? m.strs()[2] : "";
        int tw = it.bw - 6, th = 87;
        fill(g, x + 3, y + 3, tw, th, 0xFF000000);
        ResourceLocation t = Thumbs.get("https://i.ytimg.com/vi/" + id + "/mqdefault.jpg", false);
        if (t != null) blit(g, t, x + 3, y + 3, tw, th, 0, 0, 320, 180, 320, 180);
        boolean overThumb = in(x + 3, y + 3, tw, th, mx, my);
        disc(g, x + 3 + tw / 2 - 11, y + 3 + th / 2 - 11, 22, overThumb ? 0xD0E5283A : 0x99000000);
        glyph(g, OsAtlas.G_PLAY, x + 3 + tw / 2 - 3, y + 3 + th / 2 - 4, Theme.WHITE);
        int dur = m.ints().length > 1 ? m.ints()[1] : 0;
        if (dur > 0) {
            String d = TubeApp.time(dur);
            int dw = OsDraw.width(d, false) + 4;
            rect(g, x + 3 + tw - dw - 3, y + th - 9, dw, 10, 2, 0xCC000000);
            text(g, d, x + 3 + tw - dw - 1, y + th - 8, Theme.WHITE, false, dw);
        }
        int ty = y + th + 7;
        for (int i = 0; i < it.lines.size(); i++) text(g, it.lines.get(i), x + 6, ty + i * 10, fg, true, it.bw - 12);
        ty += it.lines.size() * 10;
        text(g, channel, x + 6, ty + 1, fg2, false, 70);
        String watch = tr("os.retrotech.chat.video.watch");
        int ww = OsDraw.width(watch, true) + 10, wx = x + it.bw - ww - 5, wy = ty - 1;
        boolean over = in(wx, wy, ww, 12, mx, my);
        pill(g, wx, wy, ww, 12, over ? 0xFFFF4252 : 0xFFE5283A);
        text(g, watch, wx + 5, wy + 2, Theme.WHITE, true, ww);
        Runnable open = () -> {
            os.click();
            // «вместе»: с того места, где сейчас был бы отправитель
            long start = (m.ints().length > 0 ? m.ints()[0] : 0) * 1000L + Math.max(0, System.currentTimeMillis() - m.time());
            if (dur > 0 && start > dur * 1000L - 3000) start = 0;
            os.tube().openShared(new Tube.Vid(id, "https://www.youtube.com/watch?v=" + id, title, channel, null, dur, -1, null,
                    "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg", false, null, false), start);
        };
        hitIn(wx, wy, ww, 12, open);
        hitIn(x + 3, y + 3, tw, th, open);
    }

    // ---- ввод
    private void inputBar(GuiGraphics g, Room r, int x0, int cw, int mx, int my) {
        int y = h - INPUT;
        fill(g, x0, y, cw, INPUT, Theme.BG);
        fill(g, x0, y, cw, 1, Theme.SEP);
        int bx = x0 + 6, by = y + 6;
        boolean overAttach = in(bx, by, 14, 14, mx, my);
        disc(g, bx, by, 14, overAttach || pop == Pop.ATTACH ? Theme.CONTROL2 : Theme.CONTROL);
        glyph(g, OsAtlas.G_PLUS, bx + 4, by + 4, Theme.TEXT2);
        hit(bx, by, 14, 14, () -> togglePop(Pop.ATTACH));
        int sx = bx + 17;
        boolean overSt = in(sx, by, 14, 14, mx, my);
        disc(g, sx, by, 14, overSt || pop == Pop.EMOJI ? Theme.CONTROL2 : Theme.CONTROL);
        glyph(g, OsAtlas.G_SMILE, sx + 4, by + 4, Theme.TEXT2);
        hit(sx, by, 14, 14, () -> togglePop(Pop.EMOJI));
        int fx = sx + 18, fw = x0 + cw - 24 - fx;
        pill(g, fx, by, fw, 14, Theme.CONTROL);
        if (input.focused) outline(g, fx - 1, by - 1, fw + 2, 16, 7, Theme.alpha(BLUE, 0x90));
        input.render(g, fx + 7, by + 4, fw - 14, tr("os.retrotech.chat.input"), BLUE);
        hit(fx, by, fw, 14, () -> {
            input.focused = true;
            search.focused = false;
            input.clickAt(fx + 7, lastMx);
        });
        int qx = x0 + cw - 21;
        boolean can = !input.isEmpty();
        boolean overSend = in(qx, by, 14, 14, mx, my);
        disc(g, qx, by, 14, can ? (overSend ? 0xFF1A7FD4 : BLUE) : Theme.CONTROL);
        glyph(g, OsAtlas.G_SEND, qx + 4, by + 3, can ? Theme.WHITE : Theme.TEXT3);
        hit(qx, by, 14, 14, this::sendText);
    }

    private void sendText() {
        if (input.isEmpty()) return;
        os.click();
        if (!sendMsg(ChatData.TEXT, input.text(), List.of(), List.of())) return;      // слишком часто — текст остаётся в поле
        input.set("");
        fromBottomTarget = 0;
    }

    private boolean sendMsg(int kind, String text, List<Integer> ints, List<String> strs) {
        Room r = room();
        boolean ok = false;
        if (r != null) ok = ClientChat.sendMsg(r.conv.id(), null, kind, text, ints, strs);
        else if (pendingTo != null) ok = ClientChat.sendMsg(-1, pendingTo, kind, text, ints, strs);
        if (ok) fromBottomTarget = 0;
        return ok;
    }

    // ------------------------------------------------------------------ всплывающие окна
    private void togglePop(Pop p) {
        os.click();
        pop = pop == p ? Pop.NONE : p;
        popAt = System.nanoTime();
        dialogScroll.reset();
        reactTo = 0;
    }

    private void openPlaceDialog() {
        os.click();
        pop = Pop.PLACE;
        popAt = System.nanoTime();
        dialogField.set("");
        dialogField.focused = true;
        input.focused = false;
    }

    private void openGroupDialog(Room r) {
        os.click();
        pop = r == null ? Pop.GROUP_NEW : Pop.GROUP_EDIT;
        popAt = System.nanoTime();
        dialogField.set(r != null ? r.conv.name() : "");
        dialogField.focused = true;
        input.focused = false;
        search.focused = false;
        dialogColor = r != null ? r.conv.color() : (int) (Math.random() * ChatData.COLORS);
        picked.clear();
        dialogScroll.reset();
    }

    private void popover(GuiGraphics g, int mx, int my) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 120);
        switch (pop) {
            case ATTACH -> attachMenu(g, mx, my);
            case EMOJI -> emojiPanel(g, mx, my);
            case VIDEO -> videoPanel(g, mx, my);
            case PARCEL -> parcelPanel(g, mx, my);
            case PLACE -> placeDialog(g, mx, my);
            case GROUP_NEW, GROUP_EDIT -> groupDialog(g, mx, my);
            default -> {}
        }
        g.pose().popPose();
    }

    /** Панель над полем ввода (слева) с тенью; возвращает её прямоугольник. */
    private int[] panel(GuiGraphics g, int pw, int ph) {
        int x = chatX() + 6, y = h - INPUT - ph - 2;
        float a = Math.min(1, (System.nanoTime() - popAt) / 1.2e8F);
        y += Math.round((1 - a) * 4);
        shadow(g, x, y, pw, ph, 5, Theme.dark ? 0x60 : 0x2A);
        rect(g, x, y, pw, ph, 5, Theme.POPOVER);
        outline(g, x, y, pw, ph, 5, Theme.dark ? 0x26FFFFFF : 0x1A000000);
        topHits.add(new Hit(x, y, pw, ph, () -> {}));
        return new int[] {x, y};
    }

    private void attachMenu(GuiGraphics g, int mx, int my) {
        boolean dm = room() != null ? room().conv.kind() == ChatData.K_DM : pendingTo != null;
        String[] keys = {"coords", "parcel", "video", "sticker"};
        Sprite[] icons = {OsAtlas.G_PIN, OsAtlas.G_BOX, OsAtlas.G_TV, OsAtlas.G_SMILE};
        int[] colors = {0xFFE5283A, 0xFFE08A1E, 0xFFE5283A, 0xFFF5B800};
        int pw = 0;
        for (String k : keys) pw = Math.max(pw, OsDraw.width(tr("os.retrotech.chat.a." + k), false) + 30);
        int ph = keys.length * 15 + 6;
        int[] p = panel(g, pw, ph);
        for (int i = 0; i < keys.length; i++) {
            int ry = p[1] + 3 + i * 15;
            boolean enabled = i != 1 || dm;
            boolean over = enabled && in(p[0] + 3, ry, pw - 6, 15, mx, my);
            if (over) rect(g, p[0] + 3, ry, pw - 6, 15, 3, Theme.alpha(BLUE, 0x26));
            glyph(g, icons[i], p[0] + 8, ry + 4, enabled ? colors[i] : Theme.TEXT3);
            text(g, tr("os.retrotech.chat.a." + keys[i]), p[0] + 22, ry + 4, enabled ? Theme.TEXT : Theme.TEXT3, false, pw - 26);
            if (!enabled) continue;
            int k = i;
            topHits.add(new Hit(p[0] + 3, ry, pw - 6, 15, () -> {
                os.click();
                popAt = System.nanoTime();
                switch (k) {
                    case 0 -> openPlaceDialog();
                    case 1 -> {
                        pop = Pop.PARCEL;
                        parcelSlots.clear();
                    }
                    case 2 -> pop = Pop.VIDEO;
                    default -> {
                        pop = Pop.EMOJI;
                        reactTo = 0;
                    }
                }
            }));
        }
    }

    /** Панель эмодзи: для текста не закрывается после выбора, для реакции — закрывается. */
    private void emojiPanel(GuiGraphics g, int mx, int my) {
        Room r = room();
        Row target = rowOf(reactTo);
        if (reactTo != 0 && (target == null || r == null)) {
            pop = Pop.NONE;
            return;
        }
        int rows = Math.max(2, Math.min(5, (h - INPUT - HEAD - 28 - EmojiPicker.TABS) / 18));
        int pw = 8 * 18 + 14, ph = 18 + rows * 18 + EmojiPicker.TABS + 5;
        int[] p = panel(g, pw, ph);
        text(g, tr(reactTo != 0 ? "os.retrotech.chat.emoji.react" : "os.retrotech.chat.emoji.title"), p[0] + 7, p[1] + 6, Theme.TEXT2, true, pw - 14);
        picker.render(g, p[0] + 6, p[1] + 17, 8, rows, mx, my, target != null ? myReaction(target.msg) : -1, BLUE,
                (x, y, w, h, run) -> topHits.add(new Hit(x, y, w, h, run)), k -> {
                    if (reactTo != 0) {
                        react(r, reactTo, k);
                        pop = Pop.NONE;
                        reactTo = 0;
                    } else {
                        os.click();
                        input.focused = true;
                        input.insert(Emoji.text(k));
                    }
                });
    }

    private void videoPanel(GuiGraphics g, int mx, int my) {
        List<TubeStore.Seen> hist = TubeStore.history();
        int n = Math.min(5, hist.size());
        int pw = Math.min(220, w - chatX() - 12), ph = 18 + Math.max(1, n) * 24 + 4;
        ph = Math.min(ph, h - INPUT - HEAD - 6);
        int[] p = panel(g, pw, ph);
        text(g, tr("os.retrotech.chat.video.pick"), p[0] + 7, p[1] + 6, Theme.TEXT2, true, pw - 14);
        if (n == 0) {
            text(g, tr("os.retrotech.chat.video.none"), p[0] + 7, p[1] + 20, Theme.TEXT3, false, pw - 14);
            return;
        }
        for (int i = 0; i < n; i++) {
            TubeStore.Seen s = hist.get(i);
            int ry = p[1] + 17 + i * 24;
            if (ry + 22 > p[1] + ph) break;
            boolean over = in(p[0] + 3, ry, pw - 6, 23, mx, my);
            if (over) rect(g, p[0] + 3, ry, pw - 6, 23, 3, Theme.alpha(BLUE, 0x22));
            ResourceLocation t = Thumbs.get(s.vid().thumb(), false);
            fill(g, p[0] + 6, ry + 2, 34, 19, 0xFF000000);
            if (t != null) blit(g, t, p[0] + 6, ry + 2, 34, 19, 0, 0, 320, 180, 320, 180);
            text(g, TubeApp.title(s.vid()), p[0] + 45, ry + 3, Theme.TEXT, false, pw - 52);
            text(g, s.vid().channel() != null ? s.vid().channel() : "", p[0] + 45, ry + 13, Theme.TEXT3, false, pw - 52);
            topHits.add(new Hit(p[0] + 3, ry, pw - 6, 23, () -> {
                os.click();
                pop = Pop.NONE;
                Tube.Vid v = s.vid();
                sendMsg(ChatData.VIDEO, "", List.of((int) (s.posMs() / 1000), (int) Math.max(0, v.seconds())),
                        List.of(v.id(), v.title() != null ? v.title() : "", v.channel() != null ? v.channel() : ""));
            }));
        }
    }

    /** Посылка: инвентарь сеткой 9×4 (снизу — хотбар), до 9 стопок. */
    private void parcelPanel(GuiGraphics g, int mx, int my) {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            pop = Pop.NONE;
            return;
        }
        int cell = 18, pw = 9 * cell + 12, ph = 4 * cell + 4 + 18 + 22;
        int[] p = panel(g, pw, ph);
        text(g, tr("os.retrotech.chat.parcel.pick"), p[0] + 7, p[1] + 6, Theme.TEXT, true, pw - 50);
        textRight(g, parcelSlots.size() + "/9", p[0] + pw - 7, p[1] + 6, parcelSlots.size() >= 9 ? 0xFFE5283A : Theme.TEXT3, false, 30);
        var inv = player.getInventory().items;
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 9; col++) {
                int slot = row < 3 ? 9 + row * 9 + col : col;
                int sx = p[0] + 6 + col * cell, sy = p[1] + 18 + row * cell + (row == 3 ? 4 : 0);
                ItemStack st = slot < inv.size() ? inv.get(slot) : ItemStack.EMPTY;
                boolean sel = parcelSlots.containsKey(slot);
                boolean over = in(sx, sy, cell - 1, cell - 1, mx, my);
                rect(g, sx, sy, cell - 1, cell - 1, 2, sel ? Theme.alpha(BLUE, 0x50) : over && !st.isEmpty() ? Theme.HOVER : Theme.CONTROL);
                if (sel) outline(g, sx, sy, cell - 1, cell - 1, 2, BLUE);
                if (!st.isEmpty()) {
                    item(g, st, sx + 1, sy + 1, 16);
                    if (st.getCount() > 1) {
                        g.pose().pushPose();
                        g.pose().translate(0, 0, 400);
                        textRight(g, String.valueOf(st.getCount()), sx + 17, sy + 10, Theme.WHITE, true, 20);
                        g.pose().popPose();
                    }
                    int s = slot;
                    topHits.add(new Hit(sx, sy, cell - 1, cell - 1, () -> {
                        os.click();
                        if (parcelSlots.remove(s) == null && parcelSlots.size() < ChatNet.ParcelP.MAX_STACKS) parcelSlots.put(s, st.getCount());
                    }));
                }
            }
        }
        // кнопки
        int by = p[1] + ph - 18;
        text(g, tr("os.retrotech.chat.parcel.hint"), p[0] + 7, by + 3, Theme.TEXT3, false, pw - 70);
        String send = tr("os.retrotech.chat.parcel.send");
        int bw = Ui.buttonWidth(send, null), bx = p[0] + pw - bw - 6;
        boolean ok = !parcelSlots.isEmpty();
        Ui.button(g, bx, by, send, null, ok, ok ? BLUE : Theme.CONTROL, ok && in(bx, by, bw, Ui.BTN_H, mx, my));
        if (ok) topHits.add(new Hit(bx, by, bw, Ui.BTN_H, this::sendParcel));
    }

    private void sendParcel() {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        List<Integer> flat = new ArrayList<>();
        var inv = player.getInventory().items;
        for (Map.Entry<Integer, Integer> e : parcelSlots.entrySet()) {
            int slot = e.getKey();
            if (slot >= inv.size() || inv.get(slot).isEmpty()) continue;
            flat.add(slot);
            flat.add(Math.min(e.getValue(), inv.get(slot).getCount()));     // стопка могла уменьшиться
        }
        if (flat.isEmpty()) return;
        os.click();
        Room r = room();
        ClientChat.parcel(r != null ? r.conv.id() : -1, r != null ? null : pendingTo, flat);
        parcelSlots.clear();
        pop = Pop.NONE;
        fromBottomTarget = 0;
    }

    /** Модальное окно по центру. */
    private int[] modal(GuiGraphics g, int dw, int dh) {
        fill(g, 0, 0, w, h, 0x59000000);
        int x = (w - dw) / 2, y = Math.max(4, (h - dh) / 2);
        float a = Math.min(1, (System.nanoTime() - popAt) / 1.4e8F);
        y += Math.round((1 - Anim.easeOut(a)) * 6);
        shadow(g, x, y, dw, dh, 5, 0x50);
        rect(g, x, y, dw, dh, 6, Theme.POPOVER);
        topHits.add(new Hit(0, 0, w, h, () -> {}));          // всё мимо окна — мимо
        return new int[] {x, y};
    }

    private void field(GuiGraphics g, TextField f, int x, int y, int fw, String placeholder) {
        pill(g, x, y, fw, 15, Theme.CARD);
        outline(g, x - 1, y - 1, fw + 2, 17, 7, Theme.alpha(BLUE, f.focused ? 0xB0 : 0x40));
        f.render(g, x + 7, y + 4, fw - 14, placeholder, BLUE);
        topHits.add(new Hit(x, y, fw, 15, () -> {
            f.focused = true;
            f.clickAt(x + 7, lastMx);
        }));
    }

    private int buttons(GuiGraphics g, int right, int y, String okText, boolean ok, Runnable onOk, int mx, int my) {
        String cancel = tr("os.retrotech.chat.cancel");
        int okW = Ui.buttonWidth(okText, null), cW = Ui.buttonWidth(cancel, null);
        int okX = right - okW, cX = okX - 6 - cW;
        Ui.button(g, cX, y, cancel, null, false, 0, in(cX, y, cW, Ui.BTN_H, mx, my));
        Ui.button(g, okX, y, okText, null, ok, ok ? BLUE : Theme.CONTROL, ok && in(okX, y, okW, Ui.BTN_H, mx, my));
        topHits.add(new Hit(cX, y, cW, Ui.BTN_H, () -> {
            os.click();
            pop = Pop.NONE;
            input.focused = true;
        }));
        if (ok) topHits.add(new Hit(okX, y, okW, Ui.BTN_H, onOk));
        return cX;
    }

    private void placeDialog(GuiGraphics g, int mx, int my) {
        int dw = Math.min(210, w - 16), dh = 72;
        int[] p = modal(g, dw, dh);
        glyph(g, OsAtlas.G_PIN, p[0] + 10, p[1] + 9, 0xFFE5283A);
        text(g, tr("os.retrotech.chat.a.coords"), p[0] + 22, p[1] + 9, Theme.TEXT, true, dw - 32);
        field(g, dialogField, p[0] + 10, p[1] + 24, dw - 20, tr("os.retrotech.chat.coords.place"));
        buttons(g, p[0] + dw - 10, p[1] + dh - 19, tr("os.retrotech.chat.send"), true, this::confirmPlace, mx, my);
    }

    private void confirmPlace() {
        os.click();
        String label = dialogField.isEmpty() ? tr("os.retrotech.chat.coords.here") : dialogField.text();
        sendMsg(ChatData.COORDS, label, List.of(), List.of());
        pop = Pop.NONE;
        input.focused = true;
    }

    private void groupDialog(GuiGraphics g, int mx, int my) {
        boolean edit = pop == Pop.GROUP_EDIT;
        Room r = room();
        if (edit && (r == null || r.conv.kind() != ChatData.K_GROUP)) {
            pop = Pop.NONE;
            return;
        }
        int dw = Math.min(230, w - 12), dh = Math.min(h - 8, 196);
        int[] p = modal(g, dw, dh);
        int x = p[0] + 10, y = p[1] + 9, iw = dw - 20;
        text(g, tr(edit ? "os.retrotech.chat.group.settings" : "os.retrotech.chat.group.new"), x, y, Theme.TEXT, true, iw);
        y += 14;
        field(g, dialogField, x, y, iw, tr("os.retrotech.chat.group.name"));
        y += 20;
        // цвет
        for (int k = 0; k < ChatData.COLORS; k++) {
            int cx = x + k * 14;
            int col = Theme.ACCENTS[k % Theme.ACCENTS.length];
            if (k == dialogColor) disc(g, cx - 1, y - 1, 13, Theme.alpha(col, 0x66));
            disc(g, cx, y, 11, col);
            if (k == dialogColor) disc(g, cx + 4, y + 4, 3, Theme.WHITE);
            int kk = k;
            topHits.add(new Hit(cx - 1, y - 1, 13, 13, () -> dialogColor = kk));
        }
        // превью значка
        int px = x + iw - 18;
        rect(g, px, y - 4, 18, 18, 4, Theme.ACCENTS[dialogColor % Theme.ACCENTS.length]);
        String nm = dialogField.text().trim();
        textCentered(g, nm.isEmpty() ? "?" : nm.substring(0, nm.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT), px + 9, y + 1, Theme.WHITE, true, 18);
        y += 18;
        // участники: при создании — кого позвать; в настройках — кого добавить
        text(g, tr(edit ? "os.retrotech.chat.group.add" : "os.retrotech.chat.group.members"), x, y, Theme.TEXT2, true, iw);
        y += 11;
        List<Person> cands = new ArrayList<>();
        for (Person pp : ClientChat.people()) {
            if (pp.id().equals(ClientChat.me())) continue;
            if (edit && r.conv.members().contains(pp.id())) continue;
            cands.add(pp);
        }
        int listH = p[1] + dh - 24 - y - (edit ? 14 : 0);
        int rowH = 15;
        float max = Math.max(0, cands.size() * rowH - listH);
        int off = dialogScroll.step(max);
        rect(g, x, y, iw, listH, 4, Theme.BG2);
        clip(g, x, y + 1, iw, listH - 2);
        if (cands.isEmpty()) textCentered(g, tr("os.retrotech.chat.nobody"), x + iw / 2, y + listH / 2 - 4, Theme.TEXT3, false, iw);
        for (int i = 0; i < cands.size(); i++) {
            Person pp = cands.get(i);
            int ry = y + 2 + i * rowH - off;
            int top = Math.max(y, ry), low = Math.min(y + listH, ry + rowH - 1);
            if (low <= top) continue;
            boolean on = picked.contains(pp.id());
            boolean over = in(x + 2, top, iw - 4, low - top, mx, my);
            if (over) rect(g, x + 2, ry, iw - 4, rowH - 1, 3, Theme.HOVER);
            face(g, pp.id(), x + 5, ry + 3, 8);
            text(g, pp.name(), x + 17, ry + 3, Theme.TEXT, false, iw - 40);
            if (pp.online()) disc(g, x + 18 + OsDraw.width(pp.name(), false) + 3, ry + 5, 4, Theme.OK);
            int bx = x + iw - 15;
            rect(g, bx, ry + 2, 10, 10, 3, on ? BLUE : Theme.CONTROL2);
            if (on) glyph(g, OsAtlas.G_CHECK, bx + 2, ry + 4, Theme.WHITE);
            topHits.add(new Hit(x + 2, top, iw - 4, low - top, () -> {
                if (!picked.remove(pp.id()) && picked.size() < ChatData.MAX_MEMBERS - 1) picked.add(pp.id());
            }));
        }
        unclip(g);
        if (edit) {
            String leave = tr("os.retrotech.chat.group.leave");
            int lw = OsDraw.width(leave, false);
            int ly = p[1] + dh - 34;
            boolean over = in(x, ly - 1, lw + 12, 11, mx, my);
            glyph(g, OsAtlas.G_DOOR, x, ly + 1, 0xFFE5283A);
            text(g, leave, x + 11, ly + 1, over ? 0xFFFF4252 : 0xFFE5283A, false, lw + 2);
            Room rr = r;
            topHits.add(new Hit(x, ly - 1, lw + 12, 11, () -> {
                os.click();
                ClientChat.leave(rr.conv.id());
                pop = Pop.NONE;
                roomId = Integer.MIN_VALUE;
                showChat = false;
            }));
        }
        boolean ok = !dialogField.isEmpty();
        buttons(g, p[0] + dw - 10, p[1] + dh - 19, tr(edit ? "os.retrotech.chat.group.save" : "os.retrotech.chat.group.create"), ok, this::confirmGroup, mx, my);
    }

    private void confirmGroup() {
        if (dialogField.isEmpty()) return;
        os.click();
        List<UUID> members = new ArrayList<>(picked);
        if (pop == Pop.GROUP_NEW) {
            ClientChat.group(ChatNet.GroupP.CREATE, 0, dialogField.text(), dialogColor, members);
            awaitingGroup = dialogField.text().trim();
        } else {
            Room r = room();
            if (r != null) {
                ClientChat.group(ChatNet.GroupP.EDIT, r.conv.id(), dialogField.text(), dialogColor, List.of());
                if (!members.isEmpty()) ClientChat.group(ChatNet.GroupP.ADD, r.conv.id(), "", 0, members);
            }
        }
        pop = Pop.NONE;
        input.focused = true;
    }

    /** Создали группу — откроем её, как только сервер пришлёт. */
    private String awaitingGroup;

    // ------------------------------------------------------------------ ввод
    private void hit(int x, int y, int w, int h, Runnable r) {
        hits.add(new Hit(x, y, w, h, r));
    }

    /** Внутри области сообщений (между шапкой и полем ввода). */
    private void hitIn(int x, int y, int w, int h, Runnable r) {
        int top = Math.max(y, HEAD), bottom = Math.min(y + h, this.h - INPUT);
        if (bottom <= top) return;
        hits.add(new Hit(x, top, w, bottom - top, r));
    }

    @Override
    public boolean click(int mx, int my) {
        lastMx = mx;
        lastMy = my;
        List<Hit> top = List.copyOf(topHits);
        for (int i = top.size() - 1; i >= 0; i--) {                 // нарисованное позже — сверху
            Hit hh = top.get(i);
            if (in(hh.x, hh.y, hh.w, hh.h, mx, my)) {
                hh.action.run();
                return true;
            }
        }
        boolean typing = pop == Pop.EMOJI && reactTo == 0 && my >= h - INPUT && mx >= chatX();   // с панелью эмодзи поле ввода работает
        if (pop != Pop.NONE && !typing) {                    // щелчок мимо меню — закрыть
            pop = Pop.NONE;
            return true;
        }
        barPinned = false;
        search.focused = false;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hh = hits.get(i);
            if (in(hh.x, hh.y, hh.w, hh.h, mx, my)) {
                hh.action.run();
                return true;
            }
        }
        return true;
    }

    @Override
    public void drag(int mx, int my) {
        lastMx = mx;
        lastMy = my;
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (pop == Pop.EMOJI) {
            picker.scroll(delta);
            return true;
        }
        if (pop == Pop.GROUP_NEW || pop == Pop.GROUP_EDIT) {
            dialogScroll.by((float) -delta * 24);
            return true;
        }
        if ((wide() || !showChat) && mx < listW()) {
            listScroll.by((float) -delta * 28);
            return true;
        }
        if (chatVisible()) {
            fromBottomTarget = Math.max(0, fromBottomTarget + (float) delta * 30);
            return true;
        }
        return false;
    }

    @Override
    public boolean back() {
        if (pop != Pop.NONE) {
            pop = Pop.NONE;
            input.focused = true;
            return true;
        }
        if (search.focused) {
            search.focused = false;
            return true;
        }
        if (!wide() && showChat) {
            saveDraft();
            showChat = false;
            return true;
        }
        return false;
    }

    @Override
    public boolean key(int key, int mods) {
        if (pop == Pop.PLACE || pop == Pop.GROUP_NEW || pop == Pop.GROUP_EDIT) {
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                if (pop == Pop.PLACE) confirmPlace();
                else confirmGroup();
                return true;
            }
            dialogField.focused = true;
            dialogField.key(key, mods);
            return true;
        }
        if (search.focused) {
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                search.focused = false;
                return true;
            }
            return search.key(key, mods);
        }
        if (!chatVisible() || (room() == null && pendingTo == null)) return false;
        if (key == InputConstants.KEY_SPACE && !input.focused) {     // пробел — сразу в поле
            input.focused = true;
            return true;
        }
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
            sendText();
            return true;
        }
        if (key == KEY_PAGE_UP || key == KEY_PAGE_DOWN) {
            fromBottomTarget = Math.max(0, fromBottomTarget + (key == KEY_PAGE_UP ? 1 : -1) * (h - HEAD - INPUT - 20));
            return true;
        }
        if (input.focused) return input.key(key, mods);
        return false;
    }

    @Override
    public boolean typed(char c) {
        if (pop == Pop.PLACE || pop == Pop.GROUP_NEW || pop == Pop.GROUP_EDIT) {
            dialogField.focused = true;
            return dialogField.typed(c);
        }
        if (search.focused) return search.typed(c);
        if (!chatVisible() || (room() == null && pendingTo == null)) return false;
        input.focused = true;                                // начали печатать — сразу в поле
        return input.typed(c);
    }

    /** Новая группа пришла с сервера — открыть. */
    void checkAwaiting() {
        if (awaitingGroup == null) return;
        for (Room r : ClientChat.rooms()) {
            if (r.conv.kind() == ChatData.K_GROUP && r.conv.name().equals(awaitingGroup)) {
                awaitingGroup = null;
                select(r.conv.id(), null);
                return;
            }
        }
    }

    // ------------------------------------------------------------------ текст и время
    private final Map<String, List<String>> wrapCache = new HashMap<>();

    /** Перенос по словам; слишком длинное слово режется посимвольно. */
    private List<String> wrap(String s, int maxPx) {
        String key = maxPx + "|" + s;
        List<String> c = wrapCache.get(key);
        if (c != null) return c;
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ", -1)) {
            String cand = line.length() == 0 ? word : line + " " + word;
            if (OsDraw.width(cand, false) <= maxPx) {
                line.setLength(0);
                line.append(cand);
                continue;
            }
            if (line.length() > 0) {
                out.add(line.toString());
                line.setLength(0);
            }
            // слово длиннее строки — по символам (не разрывая суррогатные пары)
            int i = 0;
            while (i < word.length()) {
                int j = i;
                while (j < word.length()) {
                    int next = word.offsetByCodePoints(j, 1);
                    if (OsDraw.width(word.substring(i, next), false) > maxPx && j > i) break;
                    j = next;
                }
                String part = word.substring(i, j);
                if (j < word.length()) out.add(part);
                else line.append(part);
                i = j;
            }
        }
        if (line.length() > 0 || out.isEmpty()) out.add(line.toString());
        if (wrapCache.size() > 800) wrapCache.clear();
        wrapCache.put(key, out);
        return out;
    }

    private static String shortTime(long ms) {
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault());
        LocalDate today = LocalDate.now();
        if (t.toLocalDate().equals(today)) return String.format(java.util.Locale.ROOT, "%d:%02d", t.getHour(), t.getMinute());
        if (t.toLocalDate().equals(today.minusDays(1))) return tr("os.retrotech.chat.yesterday_s");
        return String.format(java.util.Locale.ROOT, "%02d.%02d", t.getDayOfMonth(), t.getMonthValue());
    }

    private static String dayLabel(LocalDate d) {
        LocalDate today = LocalDate.now();
        if (d.equals(today)) return tr("os.retrotech.chat.today");
        if (d.equals(today.minusDays(1))) return tr("os.retrotech.chat.yesterday");
        return String.format(java.util.Locale.ROOT, "%02d.%02d.%d", d.getDayOfMonth(), d.getMonthValue(), d.getYear());
    }
}

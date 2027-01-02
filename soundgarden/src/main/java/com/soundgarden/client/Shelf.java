package com.soundgarden.client;

import com.soundgarden.block.DeskBlockEntity;
import com.soundgarden.block.PodiumBlockEntity;
import com.soundgarden.ears.Score;
import com.soundgarden.music.Classics;
import com.soundgarden.music.Key;
import com.soundgarden.music.Songs;
import com.soundgarden.music.Tune;
import com.soundgarden.net.Net;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Полка с музыкой: весь репертуар и свои файлы одним списком. Начал печатать — нашёл, нажал — играет. Игра при этом не останавливается. */
final class Shelf extends Screen {
    private static final int ALL = 0, LIKED = 1, BAND = 2, MINE = 3, ROW = 16, BG = 0xF0241A1E, LINE = 0xFF3A2C31, CREAM = 0xFFF5E9CE, DIM = 0xFFA8998A, AMBER = 0xFFFFC44A, GREEN = 0xFFA6F08C;
    private static final String[] TABS = {"all", "liked", "band", "mine"};

    /** Строка: номер в репертуаре или своя музыка. */
    private record Item(int what, Tune tune, String title, String group, int ms) {
        String id() { return tune != null ? tune.id() : "song:" + group + what; }
    }

    private static int tab;
    private static String looked = "";
    private final DeskBlockEntity desk;
    /** До чего дотянулись: усилитель, пульт или колонка, которая к ним подключена. */
    private final DeskBlockEntity from;
    private final List<Item> all = new ArrayList<>(), shown = new ArrayList<>();
    private EditBox search;
    private int left, top, wide, high, listTop, rows, order, seen = -1, hot = -1, mine;
    private double scroll;
    private boolean drag;

    private Shelf(DeskBlockEntity d, DeskBlockEntity at) {
        super(Component.translatable("shelf.soundgarden.title"));
        desk = d;
        from = at;
        order = d.order();
    }

    static void open(DeskBlockEntity d) {
        Library.refresh();
        Minecraft.getInstance().setScreen(new Shelf(d instanceof com.soundgarden.block.SpeakerBlockEntity s ? s.host() : d, d));
    }

    private static int count(DeskBlockEntity d) { return d.concert(); }

    private void collect() {
        seen = Library.version();
        all.clear();
        boolean classic = desk instanceof PodiumBlockEntity;
        for (int i = 0; i < count(desk); i++) {
            String id = classic ? Classics.ALL.get(i) : Songs.get(i).id;
            all.add(new Item(i, null, Component.translatable("song.soundgarden." + id).getString(), classic ? "c" : "r", classic ? 0 : Songs.get(i).lengthMs));
        }
        all.add(new Item(desk.concert(), null, Component.translatable("song.soundgarden.concert").getString(), classic ? "c" : "r", 0));
        mine = 0;
        for (Library.Own o : Library.shelf()) {
            all.add(new Item(desk.own(), o.tune(), o.tune().title(), o.folder(), o.tune().ms()));
            mine++;
        }
        filter();
    }

    /** Все слова запроса должны найтись в названии или папке, в любом порядке. */
    private void filter() {
        String[] words = search == null ? new String[]{""} : search.getValue().toLowerCase(Locale.ROOT).replace('ё', 'е').strip().split("\\s+");
        find(words, tab);
        if (shown.isEmpty() && tab != ALL && !words[0].isEmpty()) find(words, ALL);   // на этой вкладке такого нет — ищем везде
        hot = -1;
        scroll = Mth.clamp(scroll, 0, most());
    }

    private void find(String[] words, int tab) {
        shown.clear();
        for (Item i : all) {
            if (tab == LIKED && !Library.liked(i.id()) || tab == BAND && i.tune != null || tab == MINE && i.tune == null) continue;
            String t = (i.title + " " + (i.tune != null ? i.group : "")).toLowerCase(Locale.ROOT).replace('ё', 'е');
            boolean ok = true;
            for (String w : words) ok &= t.contains(w);
            if (ok) shown.add(i);
        }
    }

    private double most() { return Math.max(0, shown.size() * ROW - rows * ROW); }

    @Override
    protected void init() {
        wide = Math.min(330, width - 12);
        high = Math.min(260, height - 12);
        left = (width - wide) / 2;
        top = (height - high) / 2;
        listTop = top + 50;
        ear = ears();
        rows = Math.max(2, (high - 50 - 26 - (ear ? 19 : 0)) / ROW);
        search = new EditBox(font, left + 22, top + 20, wide - 34, 12, Component.translatable("shelf.soundgarden.search"));
        search.setBordered(false);
        search.setMaxLength(60);
        search.setHint(Component.translatable("shelf.soundgarden.search").withStyle(s -> s.withColor(0x8A7C70)));
        search.setValue(looked);
        search.setResponder(s -> {
            looked = s;
            scroll = 0;
            filter();
        });
        addWidget(search);
        setInitialFocus(search);
        search.moveCursorToEnd(false);
        search.setHighlightPos(0);                                         // прошлый поиск выделен: начал печатать — он заменился
        collect();
        for (int i = 0; i < shown.size(); i++) if (now(shown.get(i))) scroll = Mth.clamp((i - rows / 2) * ROW, 0, most());
    }

    private boolean now(Item i) { return i.tune != null ? desk.isOwn() && desk.tune() != null && desk.tune().id().equals(i.tune.id()) : desk.choice() == i.what; }

    private static void send(DeskBlockEntity d, int what, int order, Tune t) { PacketDistributor.sendToServer(new Net.Choose(d.getBlockPos(), what, order, Optional.ofNullable(t))); }

    private void play(Item i) {
        send(desk, i.what, order, i.tune);
        tick(1);
    }

    private void tick(float pitch) { minecraft.getSoundManager().play(SimpleSoundInstance.forUI(com.soundgarden.Soundgarden.KNOB.get(), pitch, 0.5F)); }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        if (desk.isRemoved() || from.isRemoved() || minecraft.player == null || minecraft.player.distanceToSqr(from.getBlockPos().getCenter()) > 10 * 10) {
            onClose();
            return;
        }
        if (seen != Library.version()) collect();
        if (ear != ears()) {
            ear = ears();
            rows = Math.max(2, (high - 50 - 26 - (ear ? 19 : 0)) / ROW);
            scroll = Mth.clamp(scroll, 0, most());
        }
    }

    // ---------------------------------------------------------------- рисуем
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float pt) {}

    /** Строка не шире места: длинная обрывается многоточием, а под курсором едет целиком. */
    private void line(GuiGraphics g, String s, int x, int y, int room, int color, boolean slide) {
        int w = font.width(s);
        if (w <= room) g.drawString(font, s, x, y, color, false);
        else if (slide) {
            double t = Util.getMillis() / 1000.0 % (2 + (w - room) / 20.0 * 2), k = Mth.clamp((t - 1) * 20, 0, w - room);
            g.enableScissor(x, y - 2, x + room, y + 11);
            g.drawString(font, s, x - (int) k, y, color, false);
            g.disableScissor();
        } else g.drawString(font, font.plainSubstrByWidth(s, room - font.width("…")) + "…", x, y, color, false);
    }

    private static String time(int ms) { return ms <= 0 ? "" : ms / 60000 + ":" + String.format("%02d", ms / 1000 % 60); }

    private int tabWide() { return (wide - 12) / TABS.length; }

    private String tabName(int i) { return Component.translatable("shelf.soundgarden." + TABS[i] + (i == BAND && desk instanceof PodiumBlockEntity ? "_classic" : "")).getString(); }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        int right = left + wide, bottom = top + high;
        g.fill(left, top, right, bottom, BG);
        g.fill(left + 1, top - 1, right - 1, top, BG);
        g.fill(left + 1, bottom, right - 1, bottom + 1, BG);
        boolean on = desk.playing();
        String head = on ? Component.translatable("shelf.soundgarden.now", desk.now().getString()).getString() : title.getString();
        line(g, head, left + 8, top + 6, wide - 30, on ? AMBER : CREAM, true);
        boolean x = in(mx, my, right - 18, top + 2, 16, 14);
        g.drawString(font, "✕", right - 13, top + 6, x ? AMBER : DIM, false);
        g.fill(left + 6, top + 17, right - 6, top + 32, 0xFF18110F);
        g.fill(left + 11, top + 21, left + 16, top + 26, DIM);               // лупа
        g.fill(left + 12, top + 22, left + 15, top + 25, 0xFF18110F);
        g.fill(left + 16, top + 26, left + 18, top + 28, DIM);
        search.render(g, mx, my, pt);
        int w = tabWide();
        for (int i = 0; i < TABS.length; i++) {
            int a = left + 6 + i * w;
            boolean is = i == tab;
            g.fill(a, top + 35, a + w - 2, top + 47, is ? 0xFFC8862A : in(mx, my, a, top + 35, w - 2, 12) ? 0xFF4A383E : LINE);
            String s = tabName(i);
            int room = w - 6, sw = Math.min(room, font.width(s));
            line(g, s, a + (w - 2 - sw) / 2, top + 37, room, is ? 0xFFFFF8E6 : CREAM, false);
        }
        list(g, mx, my);
        foot(g, mx, my);
        if (ear) ear(g, mx, my);
    }

    private void list(GuiGraphics g, int mx, int my) {
        int right = left + wide, end = listTop + rows * ROW;
        boolean over = in(mx, my, left + 4, listTop, wide - 14, rows * ROW);
        g.enableScissor(left, listTop, right, end);
        int first = (int) (scroll / ROW);
        for (int i = first; i < shown.size() && i <= first + rows; i++) {
            Item t = shown.get(i);
            int y = listTop + i * ROW - (int) scroll;
            boolean here = over && my >= y && my < y + ROW || i == hot, now = now(t), like = Library.liked(t.id());
            if (here) g.fill(left + 4, y, right - 10, y + ROW, 0xFF45343A);
            else if (now) g.fill(left + 4, y, right - 10, y + ROW, 0xFF3C2C22);
            boolean star = over && mx < left + 20 && my >= y && my < y + ROW;
            g.drawString(font, like ? "★" : "☆", left + 8, y + 4, like ? AMBER : star ? CREAM : 0xFF6A5A5E, false);
            String len = time(t.ms), kind = t.tune == null ? "" : t.tune.notes() ? "♪ " : "";
            int tail = font.width(len) + (len.isEmpty() ? 0 : 6);
            int color = now ? desk.playing() ? GREEN : AMBER : CREAM;
            String sub = t.tune != null && !t.group.isEmpty() ? t.group : "";
            int room = right - 14 - tail - (left + 22), name = font.width(kind + t.title);
            line(g, kind + t.title, left + 22, y + 4, room, color, here);
            if (!sub.isEmpty() && name + 20 < room) line(g, sub, left + 22 + name + 8, y + 4, room - name - 8, 0xFF7A6A6E, false);
            g.drawString(font, len, right - 14 - font.width(len), y + 4, DIM, false);
        }
        g.disableScissor();
        if (most() > 0) {
            int all = rows * ROW, h = Math.max(14, all * all / (shown.size() * ROW)), y = listTop + (int) ((all - h) * scroll / most());
            g.fill(right - 8, listTop, right - 5, end, LINE);
            g.fill(right - 8, y, right - 5, y + h, drag || in(mx, my, right - 10, listTop, 8, all) ? AMBER : DIM);
        }
        if (!shown.isEmpty()) return;
        String s = Component.translatable(Library.busy() && tab != BAND ? "shelf.soundgarden.busy" : tab == LIKED && looked.isBlank() ? "shelf.soundgarden.no_liked" : tab == MINE && mine == 0 ? "shelf.soundgarden.no_mine" : "shelf.soundgarden.nothing").getString();
        List<FormattedCharSequence> l = font.split(Component.literal(s), wide - 40);
        for (int i = 0; i < l.size(); i++) g.drawString(font, l.get(i), left + (wide - font.width(l.get(i))) / 2, listTop + 16 + i * 11, DIM, false);
    }

    // ---------------------------------------------------------------- как группа расслышала эту запись
    private static final int SLOWER = 0, TEMPO = 1, FASTER = 2, BEAT = 3, KEY = 7, MINOR = 8, PART = 9, VOCAL = 10, RESET = 11;
    private boolean ear;

    private record Cell(int id, int x, int w, String s) {}

    /** Играет своя запись — под списком строка, где слух можно поправить. */
    private boolean ears() { return desk.playing() && desk.isOwn() && desk.tune() != null && !desk.tune().notes(); }

    private List<Cell> cells(Score s, Learn.Fix f) {
        List<Cell> l = new ArrayList<>();
        int x = left + 6;
        String tempo = String.valueOf(Math.round(60000 / s.beatMs(s.beats[s.beats.length / 2])));
        float deep = Learn.progress(Show.file(desk));
        for (int id = SLOWER; id <= RESET; id++) {
            String t = switch (id) {
                case SLOWER -> "÷2";
                case TEMPO -> tempo;
                case FASTER -> "×2";
                case KEY -> Key.note(s.key.root());
                case MINOR -> Component.translatable(s.key.minor() ? "shelf.soundgarden.minor" : "shelf.soundgarden.major").getString();
                case PART -> deep >= 0 ? Component.translatable("shelf.soundgarden.deep", Math.round(deep * 100)).getString() : Component.translatable(f.beat() ? "shelf.soundgarden.part_beat" : "shelf.soundgarden.part_song").getString();
                case VOCAL -> Component.translatable("shelf.soundgarden.vocal", Component.translatable(f.vocal() == 1 ? "shelf.soundgarden.vocal_off" : f.vocal() == 2 ? "shelf.soundgarden.vocal_on" : s.sings ? "shelf.soundgarden.vocal_auto" : unsure(s) ? "shelf.soundgarden.vocal_wait" : "shelf.soundgarden.vocal_none")).getString();
                case RESET -> f.equals(Learn.Fix.NONE) ? "" : "↺";
                default -> "";
            };
            if (id == RESET && t.isEmpty()) continue;
            boolean lamp = id >= BEAT && id < KEY;
            int w = lamp ? 11 : id == TEMPO ? font.width("000") + 4 : id == KEY ? font.width("G#") + 8 : font.width(t) + 8;
            if (id == PART) w = Math.min(w, left + wide - 6 - x - font.width(Component.translatable("shelf.soundgarden.vocal", Component.translatable("shelf.soundgarden.vocal_off"))) - 11 - (f.equals(Learn.Fix.NONE) ? 0 : font.width("↺") + 11));
            l.add(new Cell(id, x, w, t));
            x += w + (id == TEMPO || id == SLOWER ? 1 : lamp && id < KEY - 1 ? 1 : 3);
        }
        return l;
    }

    private int earTop() { return top + high - 38; }

    private void ear(GuiGraphics g, int mx, int my) {
        int y = earTop();
        g.fill(left + 6, y - 3, left + wide - 6, y - 2, LINE);
        Score s = Show.heard(desk);
        if (s == null) {
            g.drawString(font, Component.translatable("shelf.soundgarden.learning"), left + 8, y + 3, DIM, false);
            return;
        }
        Learn.Fix f = Learn.fix(Show.file(desk));
        double at = Show.place(desk) / 4;
        Cell over = null;
        for (Cell c : cells(s, f)) {
            boolean here = in(mx, my, c.x, y, c.w, 14), lamp = c.id >= BEAT && c.id < KEY;
            if (here) over = c;
            if (lamp) {                                                    // четыре огонька идут вместе с песней, первый — сильная доля
                int i = c.id - BEAT;
                boolean lit = !Double.isNaN(at) && Math.floorMod((long) Math.floor(at + 0.04), 4) == i;
                g.fill(c.x, y + 2, c.x + c.w - 1, y + 12, here ? 0xFF8A7478 : 0xFF18110F);
                g.fill(c.x + 1, y + 3, c.x + c.w - 2, y + 11, lit ? i == 0 ? AMBER : GREEN : i == 0 ? 0xFF6B4A1E : LINE);
                continue;
            }
            boolean plain = c.id == TEMPO || c.id == PART && Learn.progress(Show.file(desk)) >= 0;
            if (!plain) g.fill(c.x, y, c.x + c.w, y + 14, here ? 0xFF5A464A : LINE);
            boolean own = c.id == SLOWER && f.twice() < 0 || c.id == FASTER && f.twice() > 0 || (c.id == KEY || c.id == MINOR) && f.key() >= 0 || c.id == PART && f.beat() || c.id == VOCAL && (f.vocal() > 0 || !f.hush().isEmpty());
            line(g, c.s, c.x + (plain ? 2 : 4), y + 3, c.w - (plain ? 2 : 7), own ? AMBER : plain ? DIM : CREAM, here);
        }
        if (over == null) return;
        String k = switch (over.id) {
            case SLOWER -> "half";
            case TEMPO -> "tempo";
            case FASTER -> "double";
            case KEY -> "key";
            case MINOR -> "mode";
            case PART -> Learn.progress(Show.file(desk)) >= 0 ? "deep" : "part";
            case VOCAL -> f.vocal() == 0 && !s.sings && !unsure(s) ? "vocal_none" : "vocal";
            case RESET -> "reset";
            default -> "beat";
        };
        List<FormattedCharSequence> l = font.split(Component.translatable("shelf.soundgarden.tip_" + k), Math.min(220, wide - 20));
        int w = l.stream().mapToInt(font::width).max().orElse(0) + 10, h = l.size() * 10 + 7, x = Mth.clamp(mx - w / 2, left + 2, left + wide - w - 2), ty = y - h - 5;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(x - 1, ty - 1, x + w + 1, ty + h + 1, 0xFF6A565A);
        g.fill(x, ty, x + w, ty + h, 0xFF18110F);
        for (int i = 0; i < l.size(); i++) g.drawString(font, l.get(i), x + 5, ty + 4 + i * 10, CREAM, false);
        g.pose().popPose();
    }

    /** Голос ещё ищут: рано говорить, что его нет. */
    private boolean unsure(Score s) { return !s.deep && Learn.progress(Show.file(desk)) >= 0; }

    /** «Тут не поют»: певец замолкает на фразе, которая звучит или только что прозвучала. Ещё раз в том же месте — снова поёт. */
    private Learn.Fix hush(Score s, Learn.Fix f) {
        double at = Show.time(desk);
        List<Integer> l = new ArrayList<>(f.hush());
        for (int i = 0; i + 1 < l.size(); i += 2) if (at >= l.get(i) - 500 && at <= l.get(i + 1) + 4000) {
            l.remove(i + 1);
            l.remove(i);
            return new Learn.Fix(f.twice(), f.shift(), f.key(), f.beat(), f.vocal(), List.copyOf(l));
        }
        int[] p = s.phrase(at);
        if (p == null || l.size() >= 200) return f;
        l.add(p[0]);
        l.add(p[1]);
        return new Learn.Fix(f.twice(), f.shift(), f.key(), f.beat(), f.vocal(), List.copyOf(l));
    }

    private boolean earClick(double mx, double my, int b) {
        Score s = Show.heard(desk);
        if (s == null) return false;
        java.nio.file.Path file = Show.file(desk);
        Learn.Fix f = Learn.fix(file);
        for (Cell c : cells(s, f)) if (in(mx, my, c.x, earTop(), c.w, 14)) {
            int key = s.key.root() + (s.key.minor() ? 12 : 0);
            Learn.Fix n = switch (c.id) {
                case SLOWER -> new Learn.Fix(Math.max(-1, f.twice() - 1), 0, f.key(), f.beat(), f.vocal(), f.hush());
                case FASTER -> new Learn.Fix(Math.min(1, f.twice() + 1), 0, f.key(), f.beat(), f.vocal(), f.hush());
                case KEY -> new Learn.Fix(f.twice(), f.shift(), key / 12 * 12 + Math.floorMod(key + (b == 1 ? -1 : 1), 12), f.beat(), f.vocal(), f.hush());
                case MINOR -> new Learn.Fix(f.twice(), f.shift(), (key + 12) % 24, f.beat(), f.vocal(), f.hush());
                case PART -> Learn.progress(file) >= 0 ? f : new Learn.Fix(f.twice(), f.shift(), f.key(), !f.beat(), f.vocal(), f.hush());
                case VOCAL -> b == 1 ? hush(s, f) : new Learn.Fix(f.twice(), f.shift(), f.key(), f.beat(), f.vocal() == 0 ? s.sings || unsure(s) ? 1 : 2 : 0, f.hush());
                case RESET -> Learn.Fix.NONE;
                case TEMPO -> f;
                default -> new Learn.Fix(f.twice(), Math.floorMod(f.shift() + c.id - BEAT, 4), f.key(), f.beat(), f.vocal(), f.hush());
            };
            if (!n.equals(f)) {
                Learn.fix(file, n);
                tick(1.3F);
            }
            return true;
        }
        return false;
    }

    /** Кнопки внизу: стоп, случайная, что потом, папка. */
    private String button(int i) {
        return Component.translatable(switch (i) {
            case 0 -> desk.playing() ? "shelf.soundgarden.stop" : "shelf.soundgarden.play";
            case 1 -> "shelf.soundgarden.random";
            case 2 -> "shelf.soundgarden.order_" + DeskBlockEntity.ORDERS[order];
            default -> "shelf.soundgarden.folder";
        }).getString();
    }

    private int[] buttons() {
        int[] x = new int[5];
        int room = wide - 12;
        int all = 0;
        for (int i = 0; i < 4; i++) all += font.width(button(i)) + 12;
        double k = Math.min(1, (double) room / all);
        x[0] = left + 6;
        for (int i = 0; i < 4; i++) x[i + 1] = x[i] + (int) ((font.width(button(i)) + 12) * k);
        return x;
    }

    private void foot(GuiGraphics g, int mx, int my) {
        int y = top + high - 20;
        int[] x = buttons();
        for (int i = 0; i < 4; i++) {
            boolean here = in(mx, my, x[i], y, x[i + 1] - x[i] - 2, 15);
            g.fill(x[i], y, x[i + 1] - 2, y + 15, here ? 0xFF5A464A : LINE);
            line(g, button(i), x[i] + 5, y + 4, x[i + 1] - x[i] - 11, i == 2 && order > 0 ? AMBER : CREAM, here);
        }
        String n = String.valueOf(shown.size());
        if (x[4] + font.width(n) + 6 < left + wide) g.drawString(font, n, left + wide - 8 - font.width(n), y + 4, 0xFF7A6A6E, false);
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }

    // ---------------------------------------------------------------- мышь и клавиши
    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        if (super.mouseClicked(mx, my, b)) return true;
        int right = left + wide;
        if (!in(mx, my, left, top, wide, high) || in(mx, my, right - 18, top + 2, 16, 14)) {
            onClose();
            return true;
        }
        for (int i = 0; i < TABS.length; i++) if (in(mx, my, left + 6 + i * tabWide(), top + 35, tabWide() - 2, 12)) {
            tab = i;
            scroll = 0;
            filter();
            tick(1.2F);
            return true;
        }
        if (most() > 0 && in(mx, my, right - 11, listTop, 10, rows * ROW)) {
            drag = true;
            return mouseDragged(mx, my, b, 0, 0);
        }
        if (in(mx, my, left + 4, listTop, wide - 14, rows * ROW)) {
            int i = (int) ((my - listTop + scroll) / ROW);
            if (i < 0 || i >= shown.size()) return true;
            Item t = shown.get(i);
            if (mx < left + 20 || b == 1) {
                Library.like(t.id());
                tick(1.4F);
                if (tab == LIKED) filter();
            } else play(t);
            return true;
        }
        if (ear && earClick(mx, my, b)) return true;
        int[] x = buttons();
        for (int i = 0; i < 4; i++) if (in(mx, my, x[i], top + high - 20, x[i + 1] - x[i] - 2, 15)) press(i, b);
        return true;
    }

    private void press(int i, int b) {
        tick(1.1F);
        switch (i) {
            case 0 -> {
                if (desk.playing()) send(desk, -1, order, null);
                else if (desk.isOwn() && desk.tune() == null) random();
                else send(desk, desk.choice(), order, desk.tune());
            }
            case 1 -> random();
            case 2 -> {
                order = Math.floorMod(order + (b == 1 ? -1 : 1), DeskBlockEntity.ORDERS.length);
                send(desk, -2, order, null);
            }
            default -> Util.getPlatform().openPath(Library.folder());
        }
    }

    /** Любая из того, что сейчас в списке. */
    private void random() {
        List<Item> l = shown.stream().filter(i -> !now(i) && i.what != desk.concert()).toList();
        if (!l.isEmpty()) play(l.get((int) (Math.random() * l.size())));
    }

    @Override
    public boolean mouseDragged(double mx, double my, int b, double dx, double dy) {
        if (!drag || most() <= 0) return super.mouseDragged(mx, my, b, dx, dy);
        int all = rows * ROW, h = Math.max(14, all * all / (shown.size() * ROW));
        scroll = Mth.clamp((my - listTop - h / 2.0) / (all - h) * most(), 0, most());
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int b) {
        drag = false;
        return super.mouseReleased(mx, my, b);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll = Mth.clamp(scroll - dy * ROW * 3, 0, most());
        return true;
    }

    @Override
    public boolean keyPressed(int k, int scan, int mods) {
        if (k == GLFW.GLFW_KEY_DOWN || k == GLFW.GLFW_KEY_UP) {
            if (shown.isEmpty()) return true;
            hot = Mth.clamp(hot < 0 ? (int) (scroll / ROW) : hot + (k == GLFW.GLFW_KEY_DOWN ? 1 : -1), 0, shown.size() - 1);
            if (hot * ROW < scroll) scroll = hot * ROW;
            if ((hot + 1) * ROW > scroll + rows * ROW) scroll = (hot + 1 - rows) * ROW;
            return true;
        }
        if (k == GLFW.GLFW_KEY_TAB) {
            tab = Math.floorMod(tab + ((mods & GLFW.GLFW_MOD_SHIFT) != 0 ? -1 : 1), TABS.length);
            scroll = 0;
            filter();
            return true;
        }
        if (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) {
            if (!shown.isEmpty()) play(shown.get(Math.max(0, hot)));
            return true;
        }
        return super.keyPressed(k, scan, mods);
    }
}

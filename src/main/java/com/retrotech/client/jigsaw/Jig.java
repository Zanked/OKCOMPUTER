package com.retrotech.client.jigsaw;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.EnglishArt;
import com.retrotech.jigsaw.JigBoard;
import com.retrotech.jigsaw.JigCut;
import com.retrotech.jigsaw.JigRooms;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/** «Пазлы»: полки с картинками, свои фото, пазл дня, столы друзей и коллекция; сама сборка — {@link Table}. */
final class Jig extends Kit {
    enum Page { PICS, PHOTOS, DAY, FRIENDS, DONE }

    private static final String[][] ICONS = {PIECE, CAM, STAR, FRIENDS, TICK};
    private static final int GREEN = 0xFF30B85A;

    Page page = Page.PICS;
    Table table;
    private int size = 1;
    private boolean opened;
    private float pageAt = -9, listAt = -99;
    private String note;
    private float noteAt;
    private boolean busy;
    /** Пока стол создаётся на сервере или мы к нему подсаживаемся. */
    private boolean joining;
    private long joinFrom;

    private static String tab(int i) {
        return switch (i) {
            case 0 -> tr("Картинки", "Pictures");
            case 1 -> tr("Мои фото", "My photos");
            case 2 -> tr("Пазл дня", "Daily");
            case 3 -> tr("С друзьями", "Friends");
            default -> tr("Собранные", "Finished");
        };
    }

    void open() {
        if (opened) return;
        opened = true;
        size = (int) Math.max(0, Math.min(JigBoard.SIZES.length - 1, JigSave.num("size", 1)));
        go(page);
    }

    void close() {
        opened = false;
        if (table != null) table.close();
        table = null;
        joining = false;
        dropHero();
        JigSave.flush();
    }

    void go(Page p) {
        page = p;
        pageAt = now();
        listAt = -99;
        top();
    }

    // ------------------------------------------------------------------ ввод
    boolean press(int x, int y) {
        if (tapDown(x, y)) return true;
        return table != null && table.press(x, y);
    }

    void move(int x, int y) {
        if (table != null) {
            mx = x;
            my = y;
            table.move(x, y);
        } else tapMove(x, y);
    }

    void release(int x, int y) {
        mx = x;
        my = y;
        if (table != null) table.release(x, y);
        tapUp(x, y);
    }

    void scroll(double d) {
        if (table != null) table.wheel(mx, my, d);
        else wheel(d);
    }

    boolean back() {
        if (table != null) {
            endTable();
            return true;
        }
        if (page != Page.PICS) {
            go(Page.PICS);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ сборка
    /** Начать или продолжить. */
    void play(String pic, String title, int size) {
        shut();
        table = new Table(this, pic, title, size, System.nanoTime() ^ pic.hashCode() * 31L, -1, false, false);
    }

    void playDay() {
        long d = JigSave.today();
        Shelf.Pic p = Shelf.daily(d);
        shut();
        table = new Table(this, p.key(), p.name(), Shelf.DAY_SIZE, d * 7919 + 13, d, false, false);
    }

    void look(String pic, int size) {
        shut();
        table = new Table(this, pic, JigSave.title(pic), size, pic.hashCode() * 31L + size, -1, false, true);
    }

    private void shut() {
        dropHero();
        if (table != null) table.close();
        table = null;
    }

    private void endTable() {
        Table was = table;
        table.close();
        table = null;
        pageAt = now();
        if (was.again) play(was.pic, was.title, was.size);
        JigSave.flush();
    }

    /** Стол переезжает на сервер. */
    void friends(Table from) {
        if (!JigNet.online()) {
            say(tr("Нужен мир с модом", "Needs a world with the mod"));
            return;
        }
        joining = true;
        joinFrom = JigNet.stateAt;
        JigNet.create(from.pic, from.title, from.size, from.b.seed, from.b.save(), from.ms);
    }

    void join(JigRooms.Info i) {
        joining = true;
        joinFrom = JigNet.stateAt;
        JigNet.join(i.id());
    }

    private void waiting() {
        if (!joining) return;
        if (JigNet.lost) {
            joining = false;
            JigNet.lost = false;
            say(tr("Не получилось", "It didn't work"));
            return;
        }
        JigRooms.State q = JigNet.state;
        if (JigNet.stateAt == joinFrom || q == null) return;
        joining = false;
        shut();
        if (q.pic().startsWith("m:")) JigSave.mine(q.pic(), q.title());
        Shelf.Pic p = Shelf.get(q.pic());
        table = new Table(this, q.pic(), p != null ? p.name() : q.title(), q.size(), q.seed(), -1, true, false);
    }

    void say(String s) {
        note = s;
        noteAt = now();
    }

    // ------------------------------------------------------------------ кадр
    void render(GuiGraphics g, int w, int h, int mx, int my, boolean small) {
        begin(w, h, mx, my, small);
        JigArt.pump();
        JigSave.tick();
        Snd.tick();
        if (!opened) open();
        waiting();
        if (table != null) {
            table.render(g);
            if (table.leave) endTable();
        } else page(g);
        toast(g);
        end(g);
    }

    private void toast(GuiGraphics g) {
        if (note == null || t - noteAt > 2.6F) return;
        int tw = Math.min(w - 8, width(note, false) + 16), y = small ? 118 : h - 28;
        rect(g, (w - tw) / 2, y, tw, small ? 14 : 18, 7, 0xF0282830);
        textCentered(g, note, w / 2, y + (small ? 3 : 5), WHITE, false, tw - 6);
    }

    private void page(GuiGraphics g) {
        fill(g, 0, 0, w, h, Theme.BG);
        int in = Math.round(6 * (1 - Anim.easeOut(Math.min(1, (t - pageAt) / 0.18F))));
        int x = small ? 6 : 114, cw = small ? 112 : w - 128, y0 = small ? 16 : 14;
        if (small) clipEnd = 138;
        int y = y0 + in - Math.round(scroll);
        int end = switch (page) {
            case PICS -> pics(g, x, y, cw);
            case PHOTOS -> photos(g, x, y, cw);
            case DAY -> day(g, x, y, cw);
            case FRIENDS -> friendsPage(g, x, y, cw);
            case DONE -> finished(g, x, y, cw);
        };
        scrollMax = Math.max(0, end + Math.round(scroll) - in - (small ? 134 : h - 10));
        clipEnd = h;
        if (!small && scrollMax > 0) {
            int area = h - 12, bh = Math.max(24, area * area / (area + scrollMax));
            pill(g, w - 5, 6 + Math.round((area - bh) * scroll / scrollMax), 2, bh, Theme.CONTROL2);
        }
        if (small) tabs(g);
        else sidebar(g);
    }

    private void sidebar(GuiGraphics g) {
        rect(g, 0, 0, 100, h, winR, Theme.dark ? 0xFF2A2A2E : 0xFFF0F0F4, TL | BL);
        fill(g, 100, 0, 1, h, Theme.SEP);
        int y = 26;
        for (int i = 0; i < 5; i++) {
            Page p = Page.values()[i];
            if (page == p) rect(g, 6, y, 88, 18, 4, Theme.SIDE_SEL);
            else if (over(6, y, 88, 18)) rect(g, 6, y, 88, 18, 4, Theme.HOVER);
            mid(g, ICONS[i], 17, y + 9, Theme.ACCENT);
            text(g, tab(i), 28, y + 5, Theme.TEXT, false, 64);
            hit(6, y, 88, 18, () -> {
                Snd.click();
                go(p);
            });
            y += 20;
        }
        int by = h - 62;
        boolean on = JigSave.on("murr", true);
        text(g, tr("Мурр шалит", "Sly Murr"), 10, by, Theme.TEXT2, false, 70);
        toggle(g, 10, by + 11, on);
        hit(6, by - 3, 88, 26, () -> {
            Snd.click();
            JigSave.put("murr", on ? 0 : 1);
        });
        int n = got();
        text(g, tr("Собрано", "Finished"), 10, h - 28, Theme.TEXT2, false, 84);
        text(g, n + tr(plural(n, " картинка", " картинки", " картинок"), n == 1 ? " picture" : " pictures"), 10, h - 17, Theme.TEXT, true, 88);
    }

    private static String plural(int n, String one, String few, String many) {
        int a = n % 10, b = n % 100;
        return a == 1 && b != 11 ? one : a >= 2 && a <= 4 && (b < 12 || b > 14) ? few : many;
    }

    private int gotAt = -1, got;

    private int got() {
        if (gotAt != JigSave.version) {
            gotAt = JigSave.version;
            got = JigSave.collection().size();
        }
        return got;
    }

    private void toggle(GuiGraphics g, int x, int y, boolean on) {
        float a = Anim.to(Anim.key(x, y, 931), on, 12);
        pill(g, x, y, 18, 10, Theme.mix(Theme.CONTROL2, GREEN, a));
        disc(g, x + 1 + Math.round(8 * a), y + 1, 8, WHITE);
    }

    private void tabs(GuiGraphics g) {
        fill(g, 0, 138, w, 22, Theme.BG);
        fill(g, 0, 138, w, 1, Theme.SEP);
        fill(g, 0, 0, w, 14, Theme.BG);
        for (int i = 0; i < 5; i++) {
            Page p = Page.values()[i];
            int x = 2 + i * 24;
            mid(g, ICONS[i], x + 12, 146, page == p ? Theme.ACCENT : Theme.TEXT3);
            hit(x, 138, 24, 16, () -> {
                Snd.click();
                go(p);
            });
        }
    }

    // ------------------------------------------------------------------ картинки
    private int pics(GuiGraphics g, int x, int y, int cw) {
        y = hero(g, x, y, cw, small ? 62 : 136, false) + (small ? 7 : 12);
        y = sizes(g, x, y, cw) + (small ? 4 : 6);
        for (Shelf.Album a : Shelf.ALBUMS) {
            y = heading(g, a.name(), x, y, cw);
            y = grid(g, x, y, cw, a.pics().size(), (i, px, py, tw, th) -> {
                Shelf.Pic p = a.pics().get(i);
                card(g, p.key(), p.name(), size, px, py, tw, th, () -> play(p.key(), p.name(), size));
            });
        }
        return y;
    }

    private int heading(GuiGraphics g, String s, int x, int y, int cw) {
        if (seen(y, 12)) label(g, s, x, y + 2, cw, Theme.TEXT);
        return y + (small ? 13 : 15);
    }

    private boolean seen(int y, int hh) {
        return y + hh > 0 && y < clipEnd;
    }

    /** Выбор, на сколько кусочков резать. */
    private int sizes(GuiGraphics g, int x, int y, int cw) {
        int n = JigBoard.SIZES.length, bw = small ? cw : 152, hh = small ? 14 : 16;
        if (!small) {
            text(g, tr("Сколько кусочков", "How many pieces"), x, y + 4, Theme.TEXT2, false, cw - bw - 4);
            x += cw - bw;
        }
        if (seen(y, hh)) {
            rect(g, x, y, bw, hh, 5, Theme.dark ? Theme.CONTROL : 0xFFEDEDF1);
            float at = Anim.value(Anim.key(7, small ? 1 : 0, 933), size, 16);
            float sw = (bw - 2F) / n;
            rect(g, x + 1 + Math.round(at * sw), y + 1, Math.round(sw), hh - 2, 4, Theme.dark ? 0xFF66666C : WHITE);
            for (int i = 0; i < n; i++) {
                int k = i, px = x + 1 + Math.round(i * sw);
                textCentered(g, String.valueOf(JigBoard.count(i)), px + Math.round(sw / 2), y + (hh - 7) / 2, i == size ? Theme.TEXT : Theme.TEXT2, i == size, 28);
                hit(px, y, Math.round(sw), hh, () -> {
                    Snd.tap();
                    size = k;
                    JigSave.put("size", k);
                });
            }
        }
        return y + hh;
    }

    private interface Cell {
        void at(int i, int x, int y, int w, int h);
    }

    /** Сетка миниатюр с подписями; рисуются только видимые. */
    private int grid(GuiGraphics g, int x, int y, int cw, int n, Cell c) {
        int tw = small ? 52 : 74, th = small ? 35 : 49, cols = small ? 2 : Math.max(4, (cw + 8) / 82), step = th + (small ? 14 : 17);
        float gap = cols == 1 ? 0 : (cw - cols * tw) / (float) (cols - 1);
        for (int i = 0; i < n; i++) {
            int py = y + i / cols * step;
            if (seen(py - 2, step)) c.at(i, x + Math.round(i % cols * (tw + gap)), py, tw, th);
        }
        return y + (n + cols - 1) / cols * step + (small ? 2 : 4);
    }

    /** Миниатюра: подпись, полоска начатого, галочка собранного. */
    private void card(GuiGraphics g, String pic, String name, int size, int x, int y, int tw, int th, Runnable run) {
        thumb(g, pic, x, y, tw, th);
        JigSave.Game q = JigSave.game(pic, size);
        if (q != null && q.placed() > 0) bar(g, x + 5, y + th - 7, tw - 10, 3, q.placed() / (float) JigBoard.count(size), WHITE, 0x80FFFFFF);
        if (JigSave.collected(pic)) {
            int d = small ? 9 : 11;
            disc(g, x + tw - d - 3, y + 3, d, WHITE);
            disc(g, x + tw - d - 2, y + 4, d - 2, GREEN);
            mid(g, TICK_S, x + tw - d / 2 - 3, y + 3 + d / 2, WHITE);
        }
        text(g, cut(name, tw + (small ? 2 : 6)), x, y + th + 3, Theme.TEXT, false, tw + 8);
        hit(x, y, tw, th + 12, () -> {
            Snd.click();
            run.run();
        });
    }

    private static final String[] TICK_S = {"....#", "#..#.", ".##.."};

    private void thumb(GuiGraphics g, String pic, int x, int y, int tw, int th) {
        boolean ov = over(x, y, tw, th);
        rect(g, x + 1, y + 2, tw, th, 3, Theme.dark ? 0x50000000 : 0x24000000);
        Sprite s = JigArt.thumb(pic, small);
        if (s == null) rect(g, x, y, tw, th, 3, Theme.CONTROL);
        else {
            stretch(g, s, x, y, tw, th, WHITE);
            notch(g, x, y, tw, th);
        }
        float k = Anim.hover(x, y + Math.round(scroll), 941, ov);
        if (k > 0.02F) rect(g, x, y, tw, th, 2, Theme.alpha(WHITE, Math.round(40 * k)));
    }

    /** Скруглить углы картинки цветом страницы. */
    private void notch(GuiGraphics g, int x, int y, int tw, int th) {
        int c = Theme.BG;
        for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
            int px = i == 0 ? x : x + tw - 1, py = j == 0 ? y : y + th - 1;
            fill(g, i == 0 ? x : x + tw - 2, py, 2, 1, c);
            fill(g, px, j == 0 ? y + 1 : y + th - 2, 1, 1, c);
        }
    }

    // ------------------------------------------------------------------ пазл дня
    private PieceSet hero;
    private JigArt.Tex heroT;
    private long heroKey = -1, heroWant = -1;
    private JigBoard heroB;

    private void dropHero() {
        if (heroT != null) heroT.close();
        heroT = null;
        hero = null;
        heroKey = heroWant = -1;
    }

    /** Картинка дня, как она лежит на столе: собранная часть и пара кусочков, сдвинутых по углам. */
    private void heroPic(GuiGraphics g, int x, int y, int pw, int ph) {
        long d = JigSave.today();
        JigSave.Game q = JigSave.game("day:" + d, Shelf.DAY_SIZE);
        long key = d * 1000 + (q == null ? 0 : q.placed() + 1) + pw * 10_000_000L;
        if (key != heroKey && key != heroWant) {
            heroWant = key;
            JigArt.load(Shelf.daily(d).key(), px -> {
                if (px == null || heroWant != key) return;
                JigBoard b = new JigBoard(Shelf.DAY_SIZE, d * 7919 + 13);
                if (q != null) b.load(q.board());
                JigCut c = new JigCut(b);
                JigArt.run(() -> {
                    PieceSet r = new PieceSet(px, b, c, pw, ph);
                    for (int p = 0; p < b.n; p++) if (q == null || q.placed() == 0 ? !corner(b, p) : b.done(p)) r.place(p, true);
                    return new Object[] {r, JigArt.image(r.sheet, r.size)};
                }, o -> {
                    PieceSet r = (PieceSet) o[0];
                    JigArt.Tex nt = new JigArt.Tex(o[1], r.size);
                    if (heroWant != key || !opened || table != null) {
                        nt.close();
                        return;
                    }
                    if (heroT != null) heroT.close();
                    hero = r;
                    heroT = nt;
                    heroB = b;
                    heroKey = key;
                });
            });
        }
        if (hero == null) {
            rect(g, x, y, pw, ph, 3, Theme.CONTROL);
            return;
        }
        fill(g, x, y, pw, ph, Theme.dark ? 0xFF2C2C2F : WHITE);
        stretch(g, heroT.at(0, ph, pw, ph), x, y, pw, ph, 0x50FFFFFF);
        stretch(g, heroT.at(0, 0, pw, ph), x, y, pw, ph, WHITE);
        if (q == null || q.placed() == 0) for (int p = 0; p < heroB.n; p++) if (corner(heroB, p)) {
            boolean l = p % heroB.nx == 0, u = p < heroB.nx;
            int o = small ? 2 : 6, px = x + hero.x[p] + (l ? -o : o), py = y + hero.y[p] + (u ? -o + (l ? 0 : 1) : o - (l ? 1 : 0));
            stretch(g, heroT.at(hero.u[p], hero.v[p], hero.pw[p], hero.ph[p]), px + 1, py + 2, hero.pw[p], hero.ph[p], 0x40000000);
            stretch(g, heroT.at(hero.u[p], hero.v[p], hero.pw[p], hero.ph[p]), px, py, hero.pw[p], hero.ph[p], WHITE);
        }
    }

    private static boolean corner(JigBoard b, int p) {
        int i = p % b.nx, j = p / b.nx;
        return (i == 0 || i == b.nx - 1) && (j == 0 || j == b.ny - 1);
    }

    private int hero(GuiGraphics g, int x, int y, int cw, int hh, boolean full) {
        long d = JigSave.today();
        Shelf.Pic p = Shelf.daily(d);
        JigSave.Game q = JigSave.game("day:" + d, Shelf.DAY_SIZE);
        long best = JigSave.day(d);
        String go = q != null && q.placed() > 0 ? tr("Продолжить", "Continue") : best > 0 ? tr("Ещё раз", "Again") : tr("Собрать", "Play");
        int back = Theme.dark ? 0xFF26324A : 0xFFEAF2FF;
        if (!seen(y - 4, hh + 12)) return y + hh;
        rect(g, x, y, cw, hh, 6, back);
        if (small) {
            int pw = 78, ph = 52;
            heroPic(g, x + cw - pw - 5, y + 5, pw, ph);
            Kit.draw(g, STAR, x + 11, y + 7, Theme.ACCENT);
            List<String> l = wrap(tr("Пазл дня", "Daily"), 24);
            for (int i = 0; i < l.size(); i++) textCentered(g, l.get(i), x + 14, y + 18 + i * 9, Theme.TEXT, false, 28);
            rect(g, x + 4, y + 42, 20, 14, 5, Theme.ACCENT);
            mid(g, NEXT, x + 14, y + 49, WHITE);
            hit(x, y, cw, hh, () -> {
                Snd.click();
                playDay();
            });
            return y + hh;
        }
        int ph = hh - 18, pw = ph * 3 / 2;
        heroPic(g, x + cw - pw - 9, y + 9, pw, ph);
        int tw = cw - pw - 34, ty = y + 14;
        text(g, tr("ПАЗЛ ДНЯ", "DAILY PUZZLE"), x + 12, ty, Theme.ACCENT, true, tw + 8);
        ty += 13;
        List<String> l = wrap(p.name(), (tw + 6) / 2);
        if (l.size() == 1 && width(p.name(), false) * 2 <= tw + 6) ty += title(g, p.name(), x + 12, ty, tw + 8, Theme.TEXT);
        else {
            for (String s : wrap(p.name(), tw - 4)) {
                label(g, s, x + 12, ty + 1, tw + 8, Theme.TEXT);
                ty += 11;
            }
            ty += 3;
        }
        text(g, pieces(JigBoard.count(Shelf.DAY_SIZE)), x + 12, ty + 1, Theme.TEXT2, false, tw + 6);
        if (best > 0) text(g, tr("рекорд ", "best ") + clock(best), x + 12, ty + 12, Theme.TEXT2, false, tw + 6);
        else if (q != null && q.placed() > 0) text(g, tr("собрано ", "placed ") + q.placed(), x + 12, ty + 12, Theme.TEXT2, false, tw + 6);
        button(g, x + 12, y + hh - 32, Math.min(tw, 76), 18, go, Theme.ACCENT, true, this::playDay);
        return y + hh;
    }

    private static final String[] NEXT = {"#..", "##.", "###", "##.", "#.."};

    private int day(GuiGraphics g, int x, int y, int cw) {
        if (t - listAt > 10) {
            listAt = t;
            JigNet.askDay(JigSave.today());
        }
        if (small) {
            int pw = 112, ph = 75;
            heroPic(g, x, y + 2, pw, ph);
            hit(x, y, pw, ph, this::playDay);
            y += ph + 6;
            label(g, Shelf.daily(JigSave.today()).name(), x, y, cw, Theme.TEXT);
            y += 11;
            long best = JigSave.day(JigSave.today());
            text(g, pieces(JigBoard.count(Shelf.DAY_SIZE)) + (best > 0 ? "  " + clock(best) : ""), x, y, Theme.TEXT2, false, cw);
            button(g, x, y + 12, cw, 15, best > 0 ? tr("Ещё раз", "Again") : tr("Собрать", "Play"), Theme.ACCENT, true, this::playDay);
            y += 33;
        } else y = hero(g, x, y, cw, 136, true) + 12;
        int s = JigSave.streak(), half = small ? cw : (cw - 10) / 2;
        // подряд
        rect(g, x, y, half, 40, 6, Theme.dark ? Theme.CARD : 0xFFF2F2F6);
        mid(g, FLAME, x + 13, y + 14, s > 0 ? 0xFFFF9F0A : Theme.TEXT3);
        text(g, s + tr(plural(s, " день", " дня", " дней"), s == 1 ? " day" : " days"), x + 24, y + 10, Theme.TEXT, true, half - 28);
        boolean today = JigSave.day(JigSave.today()) > 0;
        text(g, small ? tr("подряд", "in a row") : s == 0 ? tr("Начни серию сегодня", "Start a streak today") : today ? tr("подряд, сегодня готово", "in a row, today is done") : tr("подряд — не прерви!", "in a row, keep it up!"), x + 8, y + 25, Theme.TEXT2, false, half - 12);
        // времена на сервере
        int bx = small ? x : x + half + 10, by = small ? y + 46 : y;
        List<JigNet.Top> l = JigNet.top(JigSave.today());
        int n = Math.min(8, l.size()), bh = n == 0 ? 40 : 21 + n * 12;
        rect(g, bx, by, half, bh, 6, Theme.dark ? Theme.CARD : 0xFFF2F2F6);
        label(g, tr("Сегодня в мире", "In this world today"), bx + 8, by + 7, half - 14, Theme.TEXT);
        if (n == 0) text(g, tr("Пока никто не собрал", "Nobody yet"), bx + 8, by + 24, Theme.TEXT2, false, half - 12);
        for (int i = 0; i < n; i++) {
            JigNet.Top q = l.get(i);
            int yy = by + 20 + i * 12;
            text(g, String.valueOf(i + 1), bx + 8, yy, Theme.TEXT3, false, 12);
            text(g, q.me() ? tr("Ты", "You") : cut(q.name(), half - 64), bx + 20, yy, q.me() ? Theme.ACCENT : Theme.TEXT, false, half - 60);
            textRight(g, clock(q.ms()), bx + half - 8, yy, Theme.TEXT2, false, 40);
        }
        return Math.max(y + 40, by + bh) + 6;
    }

    // ------------------------------------------------------------------ свои фото
    private int photos(GuiGraphics g, int x, int y, int cw) {
        List<JigArt.Photo> l = JigArt.photos();
        if (l.isEmpty()) return empty(g, x, y, cw, tr("Здесь будут твои фото", "Your photos go here"), small ? tr("Сделай снимок или нажми F2", "Take a photo or press F2") : tr("Сделай снимок на фотоаппарат или нажми F2 — и собери его как пазл.", "Take a photo with the camera or press F2, then turn it into a puzzle."));
        y = head(g, tr("Мои фото", "My photos"), small ? tr("собери как пазл", "make a puzzle") : tr("Выбери снимок — он разрежется на кусочки", "Pick a photo and it is cut into pieces"), x, y, cw) + (small ? 2 : 4);
        y = sizes(g, x, y, cw) + 8;
        return grid(g, x, y, cw, l.size(), (i, px, py, tw, th) -> {
            JigArt.Photo p = l.get(i);
            rect(g, px + 1, py + 2, tw, th, 3, 0x24000000);
            if (!JigArt.drawPhoto(g, p, px, py, tw, th)) rect(g, px, py, tw, th, 3, Theme.CONTROL);
            else notch(g, px, py, tw, th);
            if (over(px, py, tw, th)) rect(g, px, py, tw, th, 2, 0x28FFFFFF);
            text(g, cut(p.name(), tw + 4), px, py + th + 3, Theme.TEXT, false, tw + 8);
            hit(px, py, tw, th + 12, () -> {
                if (busy) return;
                busy = true;
                Snd.click();
                JigArt.keep(p, key -> {
                    busy = false;
                    if (key == null) {
                        say(tr("Снимок не открылся", "Can't open this photo"));
                        return;
                    }
                    JigSave.mine(key, p.name());
                    if (opened && table == null && page == Page.PHOTOS) play(key, p.name(), size);
                });
            });
        });
    }

    private int head(GuiGraphics g, String s, String sub, int x, int y, int cw) {
        if (small) {
            label(g, s, x, y, cw, Theme.TEXT);
            text(g, sub, x, y + 11, Theme.TEXT2, false, cw + 4);
            return y + 24;
        }
        y += title(g, s, x, y + 2, cw, Theme.TEXT) + 2;
        text(g, sub, x, y, Theme.TEXT2, false, cw);
        return y + 14;
    }

    private int empty(GuiGraphics g, int x, int y, int cw, String s, String sub) {
        EnglishArt.Fr[] f = EnglishArt.CATS[small ? 2 : 1][EnglishArt.IDLE];
        EnglishArt.Fr q = f[(int) (t * 1.4F) % f.length];
        int foot = small ? 80 : h / 2 + 18, cx = x + cw / 2;
        stretch(g, q.s(), cx + q.dx(), foot + q.dy(), q.s().w(), q.s().h(), WHITE);
        int yy = foot + (small ? 4 : 10);
        yy = bold(s) && width(s, true) <= cw ? centered(g, s, cx, yy, cw) : paraC(g, s, cx, yy, cw, Theme.TEXT) + 2;
        paraC(g, sub, cx, yy, small ? cw : 250, Theme.TEXT2);
        return y;
    }

    private static int centered(GuiGraphics g, String s, int cx, int y, int cw) {
        textCentered(g, s, cx, y, Theme.TEXT, true, cw);
        return y + 13;
    }

    // ------------------------------------------------------------------ друзья
    private int friendsPage(GuiGraphics g, int x, int y, int cw) {
        if (t - listAt > 3) {
            listAt = t;
            JigNet.list();
        }
        List<JigRooms.Info> l = JigNet.rooms();
        String how = tr("Начни любой пазл и нажми на человечков вверху: друзья увидят стол здесь.", "Start any puzzle and tap the people icon on top: friends will see the table here.");
        if (l.isEmpty()) return empty(g, x, y, cw, tr("Пока никто не собирает", "No tables yet"), small ? tr("Начни пазл и позови сам", "Start one and invite") : how);
        y = head(g, tr("С друзьями", "Friends"), small ? tr("подсаживайся", "join in") : tr("Подсаживайся к столу — кусочков хватит всем", "Join a table, there are pieces for everyone"), x, y, cw);
        for (JigRooms.Info i : l) {
            int hh = small ? 44 : 60;
            if (seen(y, hh)) {
                rect(g, x, y, cw, hh, 6, Theme.dark ? Theme.CARD : 0xFFF2F2F6);
                int tw = small ? 52 : 74, th = small ? 35 : 49;
                Sprite s = JigArt.thumb(i.pic(), small);
                if (s != null) stretch(g, s, x + 5, y + 5, tw, th, WHITE);
                else rect(g, x + 5, y + 5, tw, th, 3, Theme.CONTROL);
                Shelf.Pic p = Shelf.get(i.pic());
                String name = p != null ? p.name() : i.title();
                int tx = x + tw + (small ? 9 : 14), room = x + cw - tx - 4, n = JigBoard.count(i.size());
                if (small) {
                    text(g, cut(i.host(), room), tx, y + 7, Theme.TEXT, false, room + 6);
                    text(g, i.placed() + "/" + n, tx, y + 18, Theme.TEXT2, false, room + 6);
                    text(g, i.players() + tr(" чел.", " in"), tx, y + 29, Theme.TEXT2, false, room + 6);
                    hit(x, y, cw, hh, () -> join(i));
                } else {
                    label(g, cut(name, room - 84), tx, y + 9, room - 78, Theme.TEXT);
                    text(g, cut(i.host(), 70) + "  " + i.players() + tr(" чел. за столом", " at the table"), tx, y + 22, Theme.TEXT2, false, room - 4);
                    bar(g, tx, y + 42, 92, 4, i.placed() / (float) n, Theme.ACCENT, Theme.CONTROL);
                    text(g, i.placed() + "/" + n, tx + 98, y + 40, Theme.TEXT2, false, 50);
                    button(g, x + cw - 72, y + 8, 64, 18, i.mine() ? tr("Вернуться", "Return") : tr("К столу", "Join"), Theme.ACCENT, !joining, () -> join(i));
                }
            }
            y += hh + 6;
        }
        return para(g, how, x, y + 2, cw, Theme.TEXT3) + 4;
    }

    // ------------------------------------------------------------------ собранные
    private int finished(GuiGraphics g, int x, int y, int cw) {
        List<String[]> a = started(), b = collection();
        if (a.isEmpty() && b.isEmpty()) return empty(g, x, y, cw, tr("Здесь будет коллекция", "Your collection"), small ? tr("Готовое можно повесить на стену", "Finished ones hang on a wall") : tr("Собранные картинки можно повесить на стену в мире.", "Finished pictures can be hung on a wall in the world."));
        if (!a.isEmpty()) {
            y = heading(g, tr("Начатые", "In progress"), x, y, cw);
            y = grid(g, x, y, cw, a.size(), (i, px, py, tw, th) -> {
                String p = a.get(i)[0];
                int z = at(a.get(i)[1]);
                JigSave.Game q = JigSave.game(p, z);
                thumb(g, p, px, py, tw, th);
                if (q != null) bar(g, px + 5, py + th - 7, tw - 10, 3, q.placed() / (float) JigBoard.count(z), WHITE, 0x80FFFFFF);
                text(g, (q == null ? 0 : q.placed()) + "/" + JigBoard.count(z), px, py + th + 3, Theme.TEXT2, false, tw);
                hit(px, py, tw, th + 12, () -> {
                    Snd.click();
                    play(p, JigSave.title(p), z);
                });
            });
        }
        if (!b.isEmpty()) {
            y = heading(g, tr("Собранные", "Finished"), x, y, cw);
            y = grid(g, x, y, cw, b.size(), (i, px, py, tw, th) -> {
                String p = b.get(i)[0];
                int z = at(b.get(i)[1]);
                thumb(g, p, px, py, tw, th);
                text(g, cut(JigSave.title(p), tw + 4), px, py + th + 3, Theme.TEXT, false, tw + 8);
                hit(px, py, tw, th + 12, () -> {
                    Snd.click();
                    look(p, z);
                });
            });
        }
        return y;
    }

    private static int at(String s) {
        try {
            return Math.max(0, Math.min(JigBoard.SIZES.length - 1, Integer.parseInt(s)));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private int listVer = -1;
    private List<String[]> startedL = new ArrayList<>(), doneL = new ArrayList<>();

    private void lists() {
        if (listVer == JigSave.version) return;
        listVer = JigSave.version;
        startedL = JigSave.started();
        doneL = JigSave.collection();
    }

    private List<String[]> started() {
        lists();
        return startedL;
    }

    private List<String[]> collection() {
        lists();
        return doneL;
    }
}

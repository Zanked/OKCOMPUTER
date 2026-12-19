package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.OsAtlas;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/**
 * «Заметки» телефона в стиле iOS — свои, не общие с компьютером (paranoid/phone_notes.json). Первая строка — жирный
 * заголовок, списки дел с кружками («[ ] » / «[x] » в тексте), закрепление и удаление долгим нажатием.
 */
final class PhoneNotes implements PhoneApp {
    private static final int W = PhoneView.W, H = PhoneView.H, TOP = 13, BAR = 16, MAX = 4000;
    private static final String TODO = "[ ] ", DONE = "[x] ";
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm"), DM = DateTimeFormatter.ofPattern("dd.MM");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static int yellow() {
        return Theme.dark ? 0xFFFFC72C : 0xFFD99A00;
    }

    // ------------------------------------------------------------------ хранение
    static final class Note {
        long id, edited;
        String text = "";
        boolean pinned;
    }

    private static final class Store {
        List<Note> notes = new ArrayList<>();
    }

    private static Store store;
    private static long saveAt;

    private static Path file() {
        return com.retrotech.client.Profile.file("phone_notes.json");
    }

    private static Store store() {
        if (store != null) return store;
        store = new Store();
        try {
            Path f = file();
            if (Files.exists(f)) {
                Store s = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), Store.class);
                if (s != null && s.notes != null) store = s;
            }
        } catch (Exception ignored) {
            store = new Store();
        }
        store.notes.removeIf(n -> n == null || n.text == null);
        return store;
    }

    private static void save() {
        saveAt = System.currentTimeMillis() + 600;
    }

    private static void flushIfDue(boolean now) {
        if (saveAt == 0 || !now && System.currentTimeMillis() < saveAt) return;
        saveAt = 0;
        String json = GSON.toJson(store());
        Path f = file();
        Runnable w = () -> {
            try {
                Files.createDirectories(f.getParent());
                Files.writeString(f, json, StandardCharsets.UTF_8);
            } catch (Exception ignored) {
                // запишем в следующий раз
            }
        };
        try {
            net.minecraft.Util.backgroundExecutor().execute(w);
        } catch (Throwable t) {
            w.run();
        }
    }

    static void reload() {
        flushIfDue(true);
        store = null;
    }

    static void flush() {
        flushIfDue(true);
    }

    /** Заметки по порядку: сначала закреплённые, внутри — свежие сверху. */
    private static List<Note> sorted() {
        List<Note> l = new ArrayList<>(store().notes);
        l.sort((a, b) -> a.pinned != b.pinned ? (a.pinned ? -1 : 1) : Long.compare(b.edited, a.edited));
        return l;
    }

    private static String title(Note n) {
        String t = n.text.strip();
        int nl = t.indexOf('\n');
        String first = strip(nl < 0 ? t : t.substring(0, nl)).strip();
        return first.isEmpty() ? tr("os.retrotech.phone.notes.new") : first;
    }

    private static String preview(Note n) {
        String t = n.text.strip();
        int nl = t.indexOf('\n');
        if (nl < 0) return tr("os.retrotech.phone.notes.no_text");
        for (String line : t.substring(nl + 1).split("\n")) {
            String s = strip(line).strip();
            if (!s.isEmpty()) return s;
        }
        return tr("os.retrotech.phone.notes.no_text");
    }

    private static String strip(String line) {
        return line.startsWith(TODO) || line.startsWith(DONE) ? line.substring(4) : line;
    }

    private static String when(long ms) {
        var t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault());
        return t.toLocalDate().equals(LocalDate.now()) ? t.format(HM) : t.format(DM);
    }

    // ------------------------------------------------------------------ состояние экрана
    private record Hit(int x, int y, int w, int h, Runnable run) {}

    /** Строка раскладки редактора: [start, end) в тексте, отступ, жирная, кружок (0 нет, 1 дело, 2 сделано). */
    private record Line(int start, int end, int x, boolean bold, int check, int para) {}

    private final List<Hit> hits = new ArrayList<>();
    private boolean editing;
    private Note note;
    private long pageAt;
    private boolean forward = true;
    private float scroll, target, max;
    private boolean focused;
    private int caret;
    private boolean followCaret;
    private final List<Line> lines = new ArrayList<>();
    private String layoutText;
    private int contentH;
    private boolean pressed, moved, longFired;
    private int pressX, pressY;
    private long pressAt;
    private float scrollStart;
    private Note pressNote, menuNote;
    private int[] menuBox;
    private long menuAt;
    private int menuHits = -1;
    /** Прямоугольники строк списка (для долгого нажатия). */
    private final List<Object[]> rowsAt = new ArrayList<>();

    @Override
    public boolean lightStatus() {
        return !Theme.dark;
    }

    @Override
    public boolean wantsText() {
        return editing && focused;
    }

    @Override
    public boolean back() {
        if (menuNote != null) {
            menuNote = null;
            return true;
        }
        if (!editing) return false;
        close();
        return true;
    }

    private void open(Note n, boolean focus) {
        note = n;
        editing = true;
        forward = true;
        pageAt = System.nanoTime();
        scroll = target = 0;
        focused = focus;
        caret = n.text.length();
        followCaret = focus;
        layoutText = null;
        PhoneOs.click(1.3F);
    }

    private void close() {
        if (note != null && note.text.strip().isEmpty()) {             // пустая заметка не сохраняется
            store().notes.remove(note);
            save();
        }
        editing = false;
        focused = false;
        note = null;
        forward = false;
        pageAt = System.nanoTime();
        scroll = target = 0;
        PhoneOs.click(1.2F);
    }

    private void newNote() {
        Note n = new Note();
        n.id = System.currentTimeMillis();
        n.edited = n.id;
        store().notes.add(n);
        open(n, true);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my) {
        hits.clear();
        flushIfDue(false);
        if (pressed && !moved && !longFired && pressNote != null && !editing && System.nanoTime() - pressAt > 420_000_000L) {
            longFired = true;
            menuNote = pressNote;
            menuAt = System.nanoTime();
            PhoneOs.click(1.6F);
        }
        fill(g, 0, 0, W, H, Theme.BG2);
        scroll += (target - scroll) * 0.35F;
        if (Math.abs(target - scroll) < 0.05F) scroll = target;
        float in = Anim.easeOut(Math.min(1, (System.nanoTime() - pageAt) / 2.2e8F));
        g.pose().pushPose();
        g.pose().translate(Math.round((forward ? 16 : -16) * (1 - in)), 0, 0);
        try {
            if (editing && note != null) editor(g, mx, my);
            else list(g, menuNote != null ? -999 : mx, my);
        } finally {
            g.pose().popPose();
        }
        fill(g, 0, 0, W, TOP, Theme.BG2);
        menuHits = -1;
        if (menuNote != null) {
            menuHits = hits.size();                                    // под меню ничего не нажимается
            menu(g, mx, my);
        }
    }

    // ------------------------------------------------------------------ список
    private void list(GuiGraphics g, int mx, int my) {
        rowsAt.clear();
        int y0 = TOP + 1, y = y0 - Math.round(scroll), start = y;
        text(g, tr("os.retrotech.phone.app.notes"), 7, y + 3, Theme.TEXT, true, W - 14);
        y += 18;
        List<Note> all = sorted();
        List<Note> pinned = new ArrayList<>(), rest = new ArrayList<>();
        for (Note n : all) (n.pinned ? pinned : rest).add(n);
        if (all.isEmpty()) {
            glyphCentered(g, OsAtlas.G_PEN, W / 2, y + 28, Theme.TEXT3);
            textCentered(g, tr("os.retrotech.phone.notes.empty"), W / 2, y + 38, Theme.TEXT2, false, W - 16);
            y += 60;
        }
        if (!pinned.isEmpty()) y = section(g, y, tr("os.retrotech.phone.notes.pinned"), pinned, true, mx, my);
        if (!rest.isEmpty()) y = section(g, y, pinned.isEmpty() ? "" : tr("os.retrotech.phone.app.notes"), rest, false, mx, my);
        max = Math.max(0, y - start - (H - BAR - 4 - y0));
        target = Math.max(0, Math.min(max, target));
        if (scroll > 18) {
            fill(g, 0, TOP, W, 11, Theme.BG2);
            textCentered(g, tr("os.retrotech.phone.app.notes"), W / 2, TOP + 2, Theme.TEXT, true, W - 20);
            fill(g, 0, TOP + 11, W, 1, Theme.SEP);
        }
        // нижняя панель: сколько заметок и «новая»
        int by = H - BAR;
        fill(g, 0, by, W, BAR, Theme.BG2);
        fill(g, 0, by, W, 1, Theme.SEP);
        textCentered(g, count(all.size()), W / 2, by + 5, Theme.TEXT2, false, W - 40);
        boolean on = in(W - 18, by + 1, 14, 14, mx, my);
        if (on) disc(g, W - 18, by + 1, 14, Theme.HOVER);
        glyphCentered(g, OsAtlas.G_PEN, W - 11, by + 8, yellow());
        hits.add(new Hit(W - 20, by, 20, BAR, this::newNote));
    }

    private static String count(int n) {
        int m10 = n % 10, m100 = n % 100;
        String key = m10 == 1 && m100 != 11 ? "1" : m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14) ? "2" : "5";
        return tr("os.retrotech.phone.notes.count" + key, n);
    }

    private int section(GuiGraphics g, int y, String header, List<Note> notes, boolean pin, int mx, int my) {
        if (!header.isEmpty()) {
            if (pin) glyph(g, OsAtlas.G_PIN, 8, y, Theme.TEXT2);
            text(g, header, pin ? 17 : 9, y, Theme.TEXT2, true, W - 26);
            y += 11;
        }
        int rh = 22;
        rect(g, 6, y, W - 12, notes.size() * rh, 6, Theme.CARD);
        for (int i = 0; i < notes.size(); i++) {
            Note n = notes.get(i);
            int ry = y + i * rh;
            if (ry + rh > TOP && ry < H - BAR) {
                boolean held = pressNote == n && pressed && !moved || menuNote == n;
                if (held || in(6, ry, W - 12, rh, mx, my) && my > TOP && my < H - BAR)
                    rect(g, 6, ry, W - 12, rh, 6, Theme.HOVER, i == 0 && notes.size() == 1 ? ALL : i == 0 ? TL | TR : i == notes.size() - 1 ? BL | BR : 0);
                text(g, title(n), 11, ry + 3, Theme.TEXT, true, W - 22);
                String d = when(n.edited);
                int dw = width(d, false);
                text(g, d, 11, ry + 12, Theme.TEXT, false, 40);
                text(g, preview(n), 15 + dw, ry + 12, Theme.TEXT3, false, W - 26 - dw);
                if (i < notes.size() - 1) fill(g, 11, ry + rh - 1, W - 17, 1, Theme.SEP);
                rowsAt.add(new Object[] {n, new int[] {6, Math.max(ry, TOP), W - 12, rh}});
                hits.add(new Hit(6, Math.max(ry, TOP), W - 12, rh, () -> open(n, false)));
            }
        }
        return y + notes.size() * rh + 8;
    }

    private void menu(GuiGraphics g, int mx, int my) {
        float a = Anim.easeOut(Math.min(1, (System.nanoTime() - menuAt) / 1.6e8F));
        fill(g, 0, 0, W, H, Theme.alpha(0xFF000000, (int) (0x50 * a)));
        int[] row = null;
        for (Object[] r : rowsAt) if (r[0] == menuNote) row = (int[]) r[1];
        int mw = 84, rh = 13, mh = 2 * rh;
        int y = row != null ? row[1] + row[3] + 3 : H / 2;
        if (y + mh > H - 6) y = (row != null ? row[1] : H / 2) - mh - 3;
        int x = W - 6 - mw;
        boolean dark = Theme.dark;
        int bg = dark ? 0xF5333338 : 0xF7F4F4F6, fg = dark ? 0xFFF5F5F7 : 0xFF1D1D1F;
        float base = fade;
        fade = base * a;
        try {
            rect(g, x, y + 2, mw, mh, 7, 0x33000000);
            rect(g, x, y, mw, mh, 7, bg);
            Note n = menuNote;
            String[] labels = {tr(n.pinned ? "os.retrotech.phone.notes.unpin" : "os.retrotech.phone.notes.pin"), tr("os.retrotech.phone.notes.delete")};
            for (int i = 0; i < 2; i++) {
                int ry = y + i * rh;
                int c = i == 1 ? 0xFFFF3B30 : fg;
                if (in(x, ry, mw, rh, mx, my)) rect(g, x, ry, mw, rh, 7, dark ? 0x1AFFFFFF : 0x12000000, i == 0 ? TL | TR : BL | BR);
                text(g, labels[i], x + 6, ry + 3, c, false, mw - 22);
                glyphCentered(g, i == 0 ? OsAtlas.G_PIN : OsAtlas.G_TRASH, x + mw - 9, ry + rh / 2, c);
                if (i == 0) fill(g, x, ry + rh - 1, mw, 1, dark ? 0xFF46464B : 0xFFDADADF);
                int k = i;
                hits.add(new Hit(x, ry, mw, rh, () -> {
                    if (k == 0) n.pinned = !n.pinned;
                    else store().notes.remove(n);
                    save();
                    menuNote = null;
                    PhoneOs.click(1.3F);
                }));
            }
        } finally {
            fade = base;
        }
    }

    // ------------------------------------------------------------------ редактор
    private static final int TX = 8, TW = W - 16, LH = 10;

    private void layout() {
        String s = note.text;
        if (s.equals(layoutText)) return;
        layoutText = s;
        lines.clear();
        int ps = 0, para = 0;
        while (true) {
            int nl = s.indexOf('\n', ps);
            int pe = nl < 0 ? s.length() : nl;
            String t = s.substring(ps, pe);
            int check = t.startsWith(TODO) ? 1 : t.startsWith(DONE) ? 2 : 0;
            int cs = check != 0 ? ps + 4 : ps, x = check != 0 ? TX + 11 : TX;
            boolean bold = para == 0;
            int ls = cs;
            boolean first = true;
            if (cs >= pe) lines.add(new Line(cs, pe, x, bold, check, para));
            while (ls < pe) {
                int le = ls, lastSpace = -1;
                while (le < pe && width(s.substring(ls, le + 1), bold) <= TW - (x - TX)) {
                    if (s.charAt(le) == ' ') lastSpace = le;
                    le++;
                }
                if (le < pe && lastSpace > ls) le = lastSpace + 1;      // переносим по слову
                if (le == ls) le = ls + 1;
                lines.add(new Line(ls, le, x, bold, first ? check : 0, para));
                first = false;
                ls = le;
            }
            if (nl < 0) break;
            ps = nl + 1;
            para++;
        }
        contentH = lines.size() * LH + 6;
    }

    private int lineOf(int index) {
        for (int i = lines.size() - 1; i >= 0; i--) if (index >= lines.get(i).start) return i;
        return 0;
    }

    private void editor(GuiGraphics g, int mx, int my) {
        layout();
        int top = TOP + 22, bottom = H - BAR;
        int view = bottom - top - 4;
        max = Math.max(0, contentH - view);
        if (followCaret) {                                             // держим курсор на экране
            int ly = lineOf(caret) * LH;
            if (ly < target) target = ly;
            if (ly + LH > target + view) target = ly + LH - view;
            followCaret = false;
        }
        target = Math.max(0, Math.min(max, target));
        int y0 = top + 2 - Math.round(scroll);
        String s = note.text;
        for (int i = 0; i < lines.size(); i++) {
            Line l = lines.get(i);
            int y = y0 + i * LH;
            if (y + LH < top || y > bottom) continue;
            boolean done = paraCheck(l.para) == 2;
            int color = done ? Theme.TEXT3 : Theme.TEXT;
            if (l.check != 0) {
                int cy = y + 1;
                if (l.check == 2) {
                    disc(g, TX, cy, 8, yellow());
                    glyphCentered(g, OsAtlas.G_CHECK, TX + 4, cy + 4, Theme.WHITE);
                } else outline(g, TX, cy, 8, 8, 4, Theme.TEXT3);
                int ps = l.start - 4;
                hits.add(new Hit(TX - 2, Math.max(top, cy - 2), 12, 12, () -> toggleDone(ps)));
            }
            String part = s.substring(l.start, l.end);
            text(g, part, l.x, y + 1, color, l.bold, W - l.x - 4);
            if (done && !part.isBlank()) fill(g, l.x, y + 4, width(part.stripTrailing(), l.bold), 1, Theme.TEXT3);
        }
        // курсор
        fixCaret();
        if (focused && System.currentTimeMillis() / 500 % 2 == 0 && !lines.isEmpty()) {
            int li = lineOf(caret);
            Line l = lines.get(li);
            int c = Math.max(l.start, Math.min(l.end, caret));
            int cx = l.x + width(s.substring(l.start, c), l.bold), cy = y0 + li * LH;
            if (cy >= top - 2 && cy < bottom) fill(g, cx, cy, 1, 9, yellow());
        }
        if (s.isEmpty() && !focused) text(g, tr("os.retrotech.phone.notes.new"), TX, y0 + 1, Theme.TEXT3, true, TW);
        // шапка: «‹ Заметки», дата, «Готово» во время набора
        fill(g, 0, TOP, W, 22, Theme.BG2);
        boolean ob = in(0, TOP, 52, 11, mx, my);
        int yc = ob ? Theme.mix(yellow(), Theme.BG2, 0.35F) : yellow();
        glyph(g, OsAtlas.G_CHEV_L, 4, TOP + 2, yc);
        text(g, tr("os.retrotech.phone.app.notes"), 11, TOP + 2, yc, false, 44);
        hits.add(new Hit(0, TOP, 52, 12, this::close));
        if (focused) {
            String done = tr("os.retrotech.phone.edit.done");
            int dw = width(done, true);
            text(g, done, W - 6 - dw, TOP + 2, yellow(), true, dw + 2);
            hits.add(new Hit(W - 10 - dw, TOP, dw + 10, 12, () -> {
                focused = false;
                PhoneOs.click(1.2F);
            }));
        } else {
            boolean ot = in(W - 16, TOP, 14, 12, mx, my);
            if (ot) disc(g, W - 16, TOP, 12, Theme.HOVER);
            glyphCentered(g, OsAtlas.G_TRASH, W - 10, TOP + 6, yellow());
            hits.add(new Hit(W - 18, TOP, 18, 12, () -> {
                store().notes.remove(note);
                save();
                note.text = "";
                close();
            }));
        }
        textCentered(g, when(note.edited) + (note.pinned ? "  ·  " + tr("os.retrotech.phone.notes.pinned") : ""), W / 2, TOP + 12, Theme.TEXT3, false, W - 16);
        if (scroll > 1) fill(g, 0, TOP + 21, W, 1, Theme.SEP);
        // нижняя панель: список дел и новая заметка
        int by = H - BAR;
        fill(g, 0, by, W, BAR, Theme.BG2);
        fill(g, 0, by, W, 1, Theme.SEP);
        boolean oc = in(6, by + 1, 14, 14, mx, my);
        if (oc) disc(g, 6, by + 1, 14, Theme.HOVER);
        glyphCentered(g, OsAtlas.G_CBOXON, 13, by + 8, yellow());
        hits.add(new Hit(4, by, 20, BAR, this::toggleList));
        boolean on = in(W - 18, by + 1, 14, 14, mx, my);
        if (on) disc(g, W - 18, by + 1, 14, Theme.HOVER);
        glyphCentered(g, OsAtlas.G_PEN, W - 11, by + 8, yellow());
        hits.add(new Hit(W - 20, by, 20, BAR, () -> {
            close();
            newNote();
        }));
        // тап по тексту — курсор туда
        hits.add(0, new Hit(0, top, W, bottom - top, () -> placeCaret(mx, my, y0)));
    }

    private int paraCheck(int para) {
        for (Line l : lines) if (l.para == para && l.check != 0) return l.check;
        return 0;
    }

    private int paraStart(int index) {
        String s = note.text;
        int p = s.lastIndexOf('\n', Math.max(0, index - 1));
        return index == 0 ? 0 : p < 0 ? 0 : p + 1;
    }

    private void placeCaret(int mx, int my, int y0) {
        focused = true;
        if (lines.isEmpty()) {
            caret = 0;
            return;
        }
        int li = Math.max(0, Math.min(lines.size() - 1, (my - y0) / LH));
        Line l = lines.get(li);
        String s = note.text;
        int best = l.start;
        for (int i = l.start; i <= l.end; i++) {
            int cx = l.x + width(s.substring(l.start, i), l.bold);
            if (cx <= mx + 2) best = i;
        }
        if (best == l.end && l.end > l.start && li + 1 < lines.size() && lines.get(li + 1).start == l.end && s.charAt(l.end - 1) == ' ') best = l.end - 1;
        caret = best;
        PhoneOs.click(1.1F);
    }

    /** Курсор не стоит внутри «[ ] » — переносим к тексту пункта. */
    private void fixCaret() {
        String s = note.text;
        caret = Math.max(0, Math.min(s.length(), caret));
        int ps = paraStart(caret);
        if ((s.startsWith(TODO, ps) || s.startsWith(DONE, ps)) && caret < ps + 4) caret = ps + 4;
    }

    private void edited() {
        note.edited = System.currentTimeMillis();
        followCaret = true;
        save();
    }

    private void insert(String str) {
        String s = note.text;
        if (s.length() + str.length() > MAX) return;
        caret = Math.max(0, Math.min(s.length(), caret));
        note.text = s.substring(0, caret) + str + s.substring(caret);
        caret += str.length();
        edited();
    }

    private void toggleList() {
        if (!focused) {
            focused = true;
            caret = note.text.length();
        }
        int ps = paraStart(caret);
        String s = note.text;
        if (s.startsWith(TODO, ps) || s.startsWith(DONE, ps)) {
            note.text = s.substring(0, ps) + s.substring(ps + 4);
            caret = Math.max(ps, caret - 4);
        } else {
            if (s.length() + 4 > MAX) return;
            note.text = s.substring(0, ps) + TODO + s.substring(ps);
            caret += 4;
        }
        PhoneOs.click(1.3F);
        edited();
    }

    private void toggleDone(int ps) {
        String s = note.text;
        if (ps < 0 || ps + 4 > s.length()) return;
        boolean done = s.startsWith(DONE, ps);
        note.text = s.substring(0, ps) + (done ? TODO : DONE) + s.substring(ps + 4);
        PhoneOs.click(done ? 1.1F : 1.6F);
        note.edited = System.currentTimeMillis();
        save();
    }

    @Override
    public boolean key(int key) {
        if (!wantsText()) return false;
        String s = note.text;
        caret = Math.max(0, Math.min(s.length(), caret));
        switch (key) {
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (caret == 0) return true;
                int ps = paraStart(caret);
                if ((s.startsWith(TODO, ps) || s.startsWith(DONE, ps)) && caret == ps + 4) {   // в начале пункта — снять кружок
                    note.text = s.substring(0, ps) + s.substring(ps + 4);
                    caret = ps;
                } else {
                    int from = s.offsetByCodePoints(caret, -1);
                    note.text = s.substring(0, from) + s.substring(caret);
                    caret = from;
                }
                edited();
            }
            case GLFW.GLFW_KEY_DELETE -> {
                if (caret < s.length()) {
                    note.text = s.substring(0, caret) + s.substring(s.offsetByCodePoints(caret, 1));
                    edited();
                }
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                int ps = paraStart(caret);
                boolean list = s.startsWith(TODO, ps) || s.startsWith(DONE, ps);
                int pe = s.indexOf('\n', caret);
                if (list && s.substring(ps + 4, pe < 0 ? s.length() : pe).isBlank()) {   // пустой пункт — конец списка
                    note.text = s.substring(0, ps) + s.substring(ps + 4);
                    caret = ps;
                    edited();
                } else insert(list ? "\n" + TODO : "\n");
            }
            case GLFW.GLFW_KEY_LEFT -> {
                int ps = paraStart(caret);
                boolean list = s.startsWith(TODO, ps) || s.startsWith(DONE, ps);
                if (list && caret <= ps + 4) caret = Math.max(0, ps - 1);     // через кружок — в конец прошлой строки
                else if (caret > 0) caret = s.offsetByCodePoints(caret, -1);
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                if (caret < s.length()) caret = s.offsetByCodePoints(caret, 1);
            }
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> {
                layout();
                int li = lineOf(caret), to = li + (key == GLFW.GLFW_KEY_UP ? -1 : 1);
                if (to < 0) caret = 0;
                else if (to >= lines.size()) caret = s.length();
                else {
                    Line a = lines.get(li), b = lines.get(to);
                    int cx = a.x + width(s.substring(a.start, Math.max(a.start, Math.min(a.end, caret))), a.bold);
                    int best = b.start;
                    for (int i = b.start; i <= b.end; i++) if (b.x + width(s.substring(b.start, i), b.bold) <= cx + 2) best = i;
                    caret = best;
                }
            }
            case GLFW.GLFW_KEY_HOME -> caret = lines.isEmpty() ? 0 : lines.get(lineOf(caret)).start;
            case GLFW.GLFW_KEY_END -> caret = lines.isEmpty() ? s.length() : lines.get(lineOf(caret)).end;
            case GLFW.GLFW_KEY_V -> {
                if (!net.minecraft.client.gui.screens.Screen.hasControlDown()) return false;
                String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
                if (clip != null && !clip.isEmpty()) insert(clip.replace("\r", "").replace("\t", " "));
            }
            default -> {
                return false;
            }
        }
        fixCaret();
        followCaret = true;
        return true;
    }

    @Override
    public void typed(char c) {
        if (!wantsText() || c < ' ') return;
        insert(String.valueOf(c));
    }

    // ------------------------------------------------------------------ касания
    @Override
    public void press(int x, int y) {
        pressed = true;
        moved = false;
        longFired = false;
        pressX = x;
        pressY = y;
        pressAt = System.nanoTime();
        scrollStart = target;
        pressNote = null;
        if (!editing && menuNote == null) for (Object[] r : rowsAt) {
            int[] b = (int[]) r[1];
            if (in(b[0], b[1], b[2], b[3], x, y) && y < H - BAR) pressNote = (Note) r[0];
        }
    }

    @Override
    public void drag(int x, int y) {
        if (!pressed) return;
        if (Math.abs(y - pressY) > 3) moved = true;
        if (moved && menuNote == null) target = Math.max(0, Math.min(max, scrollStart - (y - pressY)));
    }

    @Override
    public void release(int x, int y) {
        if (pressed && !moved && !longFired && y >= TOP) {
            boolean hit = false;
            for (int i = hits.size() - 1; i >= Math.max(0, menuHits); i--) {
                Hit h = hits.get(i);
                if (in(h.x, h.y, h.w, h.h, x, y)) {
                    h.run.run();
                    hit = true;
                    break;
                }
            }
            if (!hit && menuNote != null) menuNote = null;
        }
        pressed = false;
        pressNote = null;
    }

    @Override
    public void scroll(double delta) {
        target = Math.max(0, Math.min(max, target - (float) delta * 14));
    }
}

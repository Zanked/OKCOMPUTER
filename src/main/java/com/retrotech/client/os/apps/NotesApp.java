package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.InputConstants;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.apps.Notes.Note;
import com.retrotech.client.os.gen.OsAtlas;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * «Заметки»: папки и теги слева, список (или сетка карточек) посередине, редактор справа. Редактор
 * многострочный, с переносом по словам: строки «[ ] » и «[x] » рисуются как флажки, первая строка — заголовок,
 * #теги подсвечиваются и собираются в боковой панели. Отмена (Ctrl+Z), закрепление, «Недавно удалённые».
 */
public final class NotesApp implements OsApp {
    static final int MAX = 4000;
    private static final int YEL = 0xFFE8A800, TB = 22, LINE = 10, PAD = 12;

    private final OsScreen os;
    private int w = 430, h = 262;

    // что показываем
    private String filter = "all";                 // all | f:<папка> | deleted | t:<тег>
    private boolean grid, showSide = true, compactEdit;
    private Note editing;
    private final TextField search = new TextField(40);
    private final TextField folderName = new TextField(24);
    private boolean addingFolder;
    private float editScroll, editScrollTarget;
    private final com.retrotech.client.os.Smooth listScroll = new com.retrotech.client.os.Smooth();
    private long pageAt;

    // редактор
    private int caret;
    private int wantX = -1;
    private boolean editorFocus;
    private long movedAt;
    private final Deque<Object[]> undo = new ArrayDeque<>();
    private long lastUndoPush;
    private boolean confirmDelete;

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>();

    /** Визуальная строка редактора: [start, end) в тексте, отступ, жирная ли, флажок (-1 — нет, 0/1). */
    private record VLine(int start, int end, int indent, boolean bold, int check, int lineStart, int y) {}

    private List<VLine> layout = List.of();
    private String layoutText;
    private int layoutW = -1, contentH;

    public NotesApp(OsScreen os) {
        this.os = os;
    }

    @Override public String title() { return tr("os.retrotech.app.notes"); }
    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public void setSize(int w, int h) { this.w = w; this.h = h; }
    @Override public int defaultWidth() { return 430; }
    @Override public int defaultHeight() { return 262; }
    @Override public int minWidth() { return 220; }
    @Override public int minHeight() { return 170; }

    @Override
    public void opened() {
        if (editing == null && !grid && w - (showSide && w >= 360 ? 104 : 0) - 136 >= 170) {
            List<Note> v = visible();
            if (!v.isEmpty()) {
                open(v.get(0));
                editorFocus = false;
            }
        }
    }

    @Override
    public void closed() {
        dropIfEmpty();
        Notes.save();
    }

    // ------------------------------------------------------------------ данные
    private List<Note> visible() {
        List<Note> out = new ArrayList<>();
        String q = search.text().strip().toLowerCase(Locale.ROOT);
        boolean del = filter.equals("deleted");
        for (Note n : Notes.all()) {
            if ((n.deleted > 0) != del) continue;
            if (filter.startsWith("f:") && !n.folder.equals(filter.substring(2))) continue;
            if (filter.startsWith("t:") && !Notes.tagsOf(n.text).contains(filter.substring(2))) continue;
            if (!q.isEmpty() && !n.text.toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(n);
        }
        out.sort((a, b) -> del ? Long.compare(b.deleted, a.deleted)
                : a.pinned != b.pinned ? (a.pinned ? -1 : 1) : Long.compare(b.modified, a.modified));
        return out;
    }

    private int count(String f) {
        int c = 0;
        for (Note n : Notes.all()) {
            if (f.equals("deleted") ? n.deleted > 0 : n.deleted == 0 && (f.equals("all") || n.folder.equals(f.substring(2)))) c++;
        }
        return c;
    }

    private String filterName() {
        if (filter.equals("all")) return tr("os.retrotech.notes.all");
        if (filter.equals("deleted")) return tr("os.retrotech.notes.deleted");
        if (filter.startsWith("t:")) return "#" + filter.substring(2);
        String f = filter.substring(2);
        return f.isEmpty() ? tr("os.retrotech.notes.notes") : f;
    }

    /** Пустая заметка, из которой ушли, исчезает (как в настоящих «Заметках»). */
    private void dropIfEmpty() {
        if (editing != null && editing.text.isBlank() && editing.deleted == 0) {
            Notes.all().remove(editing);
            Notes.touch();
        }
    }

    private void open(Note n) {
        if (n == editing) return;
        dropIfEmpty();
        editing = n;
        caret = n == null ? 0 : n.text.length();
        caret = fixCaret(caret, 1);
        editScroll = editScrollTarget = 0;
        wantX = -1;
        undo.clear();
        confirmDelete = false;
        layoutText = null;
        editorFocus = n != null && n.deleted == 0;
        search.focused = false;
        movedAt = System.nanoTime();
        if (n != null) {
            compactEdit = true;
            if (n.deleted == 0) scrollToCaret(true);
        }
    }

    private void newNote() {
        os.click();
        if (filter.equals("deleted")) filter = "all";
        String folder = filter.startsWith("f:") ? filter.substring(2) : Notes.DEFAULT;
        String text = filter.startsWith("t:") ? "\n#" + filter.substring(2) : "";
        search.set("");
        Note n = Notes.add(folder, text);
        open(n);
        caret = 0;
        pageAt = System.nanoTime();
    }

    private void deleteNote() {
        if (editing == null) return;
        os.click();
        Note n = editing;
        if (n.deleted > 0) {
            if (!confirmDelete) {
                confirmDelete = true;
                return;
            }
            Notes.all().remove(n);
        } else {
            if (n.text.isBlank()) Notes.all().remove(n);
            else {
                n.deleted = System.currentTimeMillis();
                n.pinned = false;
            }
        }
        Notes.touch();
        // следующая заметка из списка
        editing = null;
        List<Note> vis = visible();
        open(vis.isEmpty() ? null : vis.get(0));
        compactEdit = false;
    }

    private void restore() {
        if (editing == null) return;
        os.click();
        editing.deleted = 0;
        if (!editing.folder.isEmpty() && !Notes.folders().contains(editing.folder)) editing.folder = Notes.DEFAULT;
        Notes.touch();
        Note n = editing;
        editing = null;
        filter = "all";
        open(n);
    }

    private void edited() {
        editing.modified = System.currentTimeMillis();
        Notes.touch();
        movedAt = System.nanoTime();
        wantX = -1;
        confirmDelete = false;
    }

    private void pushUndo(boolean force) {
        long now = System.nanoTime();
        if (!force && now - lastUndoPush < 700_000_000L) return;
        lastUndoPush = now;
        undo.push(new Object[] {editing.text, caret});
        while (undo.size() > 60) undo.removeLast();
    }

    // ------------------------------------------------------------------ правка текста
    private boolean editable() {
        return editing != null && editing.deleted == 0;
    }

    private static int lineStart(String t, int i) {
        return t.lastIndexOf('\n', i - 1) + 1;
    }

    private static int lineEnd(String t, int i) {
        int e = t.indexOf('\n', i);
        return e < 0 ? t.length() : e;
    }

    private static int prefix(String t, int ls) {
        return t.startsWith("[ ] ", ls) || t.startsWith("[x] ", ls) ? 4 : 0;
    }

    /** Курсор не встаёт внутрь «[ ] »: dir < 0 — уводим в конец предыдущей строки. */
    private int fixCaret(int c, int dir) {
        if (editing == null) return 0;
        String t = editing.text;
        c = Math.max(0, Math.min(t.length(), c));
        int ls = lineStart(t, c), p = prefix(t, ls);
        if (p > 0 && c < ls + p) c = dir < 0 && ls > 0 && c < ls + p && c != ls ? ls - 1 : ls + p;
        if (c > 0 && c < t.length() && Character.isLowSurrogate(t.charAt(c))) c += dir < 0 ? -1 : 1;
        return c;
    }

    private void insert(String s) {
        if (!editable()) return;
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\r') continue;
            if (c == '\t') c = ' ';
            if (c != '\n' && (c < ' ' || c == 127 || c == '§')) continue;
            clean.append(c);
        }
        String t = editing.text;
        int room = MAX - t.length();
        if (room <= 0 || clean.length() == 0) return;
        String add = clean.length() > room ? clean.substring(0, room) : clean.toString();
        pushUndo(add.contains(" ") || add.contains("\n") || add.length() > 1);
        editing.text = t.substring(0, caret) + add + t.substring(caret);
        caret += add.length();
        edited();
        scrollToCaret(false);
    }

    private void enter() {
        if (!editable()) return;
        String t = editing.text;
        int ls = lineStart(t, caret), le = lineEnd(t, caret), p = prefix(t, ls);
        pushUndo(true);
        if (p > 0) {
            if (t.substring(ls + p, le).isBlank()) {          // пустой пункт — конец списка
                editing.text = t.substring(0, ls) + t.substring(ls + p);
                caret = ls;
                edited();
                return;
            }
            insert("\n[ ] ");
            return;
        }
        for (String bullet : new String[] {"- ", "• ", "— "}) {
            if (t.startsWith(bullet, ls)) {
                if (t.substring(ls + bullet.length(), le).isBlank()) {
                    editing.text = t.substring(0, ls) + t.substring(le);
                    caret = ls;
                    edited();
                    return;
                }
                insert("\n" + bullet);
                return;
            }
        }
        insert("\n");
    }

    private void backspace(boolean word) {
        if (!editable() || caret == 0) return;
        String t = editing.text;
        int ls = lineStart(t, caret), p = prefix(t, ls);
        pushUndo(true);
        if (p > 0 && caret == ls + p) {                     // стираем флажок, текст остаётся
            editing.text = t.substring(0, ls) + t.substring(ls + p);
            caret = ls;
        } else {
            int from = word ? wordStart(t, caret) : caret - (caret >= 2 && Character.isLowSurrogate(t.charAt(caret - 1)) ? 2 : 1);
            if (from < ls + p && from >= ls && p > 0) from = ls + p;
            if (from == caret) from = caret - 1;
            editing.text = t.substring(0, from) + t.substring(caret);
            caret = fixCaret(from, -1);
        }
        edited();
        scrollToCaret(false);
    }

    private void delete(boolean word) {
        if (!editable() || caret >= editing.text.length()) return;
        String t = editing.text;
        pushUndo(true);
        int to = word ? wordEnd(t, caret) : caret + (Character.isHighSurrogate(t.charAt(caret)) && caret + 1 < t.length() ? 2 : 1);
        // склеивая со строкой-пунктом, убираем её «[ ] »
        if (t.charAt(caret) == '\n' && !word) to = caret + 1 + prefix(t, caret + 1);
        editing.text = t.substring(0, caret) + t.substring(to);
        edited();
    }

    private static int wordStart(String t, int i) {
        while (i > 0 && t.charAt(i - 1) == ' ') i--;
        while (i > 0 && t.charAt(i - 1) != ' ' && t.charAt(i - 1) != '\n') i--;
        return i;
    }

    private static int wordEnd(String t, int i) {
        int n = t.length();
        while (i < n && t.charAt(i) == ' ') i++;
        while (i < n && t.charAt(i) != ' ' && t.charAt(i) != '\n') i++;
        return i;
    }

    /** Флажок на строке с курсором: есть — убрать, нет — поставить. */
    private void toggleChecklist() {
        if (!editable()) return;
        os.click();
        String t = editing.text;
        int ls = lineStart(t, caret), p = prefix(t, ls);
        pushUndo(true);
        if (p > 0) {
            editing.text = t.substring(0, ls) + t.substring(ls + p);
            caret = Math.max(ls, caret - p);
        } else {
            if (t.length() + 4 > MAX) return;
            editing.text = t.substring(0, ls) + "[ ] " + t.substring(ls);
            caret += 4;
        }
        edited();
    }

    private void toggleCheck(int ls) {
        String t = editing.text;
        if (!editable() || prefix(t, ls) == 0) return;
        os.click();
        pushUndo(true);
        boolean done = t.charAt(ls + 1) == 'x';
        editing.text = t.substring(0, ls + 1) + (done ? ' ' : 'x') + t.substring(ls + 2);
        edited();
        checkedAt = System.nanoTime();
        checkedLine = ls;
    }

    private long checkedAt;
    private int checkedLine = -1;

    // ------------------------------------------------------------------ вёрстка редактора
    private void relayout(int textW) {
        if (editing == null) {
            layout = List.of();
            return;
        }
        if (editing.text.equals(layoutText) && textW == layoutW) return;
        layoutText = editing.text;
        layoutW = textW;
        List<VLine> out = new ArrayList<>();
        String t = editing.text;
        int y = 0, ls = 0;
        boolean first = true;
        while (true) {
            int le = lineEnd(t, ls);
            int p = prefix(t, ls);
            int check = p > 0 ? (t.charAt(ls + 1) == 'x' ? 1 : 0) : -1;
            int indent = p > 0 ? 13 : 0;
            String body = t.substring(ls + p, le);
            boolean bold = first;
            int[] br = Wrap.breaks(body, textW - indent, bold);
            for (int k = 0; k < br.length; k++) {
                int a = ls + p + br[k], b = k + 1 < br.length ? ls + p + br[k + 1] : le;
                out.add(new VLine(a, b, indent, bold, k == 0 ? check : -1, ls, y));
                y += LINE;
            }
            if (first) y += 5;                              // воздух после заголовка
            first = false;
            if (le >= t.length()) break;
            ls = le + 1;
        }
        layout = out;
        contentH = y;
    }

    private int lineOf(int c) {
        for (int i = layout.size() - 1; i >= 0; i--) {
            VLine v = layout.get(i);
            if (c >= v.start()) {
                // курсор в конце перенесённой строки принадлежит следующей, кроме самого конца абзаца
                return i;
            }
        }
        return 0;
    }

    private int caretX(VLine v, int c) {
        return v.indent() + OsDraw.width(editing.text.substring(v.start(), Math.min(c, v.end())), v.bold());
    }

    private int offsetAt(VLine v, int px) {
        String t = editing.text;
        int best = v.start(), bestD = Integer.MAX_VALUE;
        int end = v.end();
        // в конце перенесённой (не последней в абзаце) строки нельзя встать после пробела: это начало следующей
        boolean wrapped = end < t.length() && t.charAt(end) != '\n';
        for (int i = v.start(); i <= end; i = i < end ? t.offsetByCodePoints(i, 1) : end + 1) {
            if (wrapped && i == end && end > v.start()) break;
            int x = v.indent() + OsDraw.width(t.substring(v.start(), i), v.bold());
            int d = Math.abs(x - px);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
            if (i == end) break;
        }
        return best;
    }

    private int editorTextW() {
        return Math.max(40, edW - PAD * 2);
    }

    private void scrollToCaret(boolean instant) {
        if (editing == null) return;
        relayout(editorTextW());
        if (layout.isEmpty()) return;
        VLine v = layout.get(lineOf(caret));
        int viewH = h - TB - 22 - 8;
        if (v.y() < editScrollTarget) editScrollTarget = v.y();
        if (v.y() + LINE > editScrollTarget + viewH) editScrollTarget = v.y() + LINE - viewH;
        if (instant) editScroll = editScrollTarget;
    }

    // ------------------------------------------------------------------ отрисовка
    private int sideW, listX, listW, edX, edW;
    private boolean compact;

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Notes.tick();
        hits.clear();
        if (editing != null && !Notes.all().contains(editing)) editing = null;
        sideW = showSide && w >= 360 ? 104 : 0;
        int cx = sideW, cw = w - sideW;
        boolean editorOnly;
        if (grid) {
            compact = true;
            listW = 0;
            editorOnly = editing != null && compactEdit;
        } else {
            listW = Math.min(136, Math.max(110, cw / 3));
            compact = cw - listW < 170;
            if (compact) listW = cw;
            editorOnly = compact && editing != null && compactEdit;
        }
        listX = cx;
        edX = editorOnly ? cx : compact ? w : cx + listW;
        edW = w - edX;

        // фон
        rect(g, 0, 0, w, h, OsDraw.winR, Theme.BG, ALL);
        if (sideW > 0) {
            rect(g, 0, 0, sideW, h, OsDraw.winR, Theme.SIDEBAR, TL | BL);
            fill(g, sideW - 1, 0, 1, h, Theme.dark ? 0xFF000000 : 0x1A000000);
            sidebar(g, mx, my);
        }
        if (!editorOnly) {
            if (grid) gridView(g, cx, cw, mx, my);
            else listView(g, mx, my);
        }
        if (edW > 0 && !(grid && !editorOnly)) {
            if (!compact) fill(g, edX - 1, TB, 1, h - TB, Theme.SEP);
            editor(g, mx, my);
        }
        tipKey = null;
        toolbar(g, cx, cw, editorOnly, mx, my);
        if (tipKey != null) Ui.tooltip(g, tr(tipKey), Math.min(w - 30, tipX), TB + 14);
        Ui.fadeIn(g, cx, TB, cw, h - TB, pageAt, Theme.BG);
    }

    private void toolbar(GuiGraphics g, int cx, int cw, boolean editorOnly, int mx, int my) {
        fill(g, cx, TB - 1, cw, 1, Theme.SEP);
        int x = cx + (sideW == 0 ? 52 : 6), y = 4;
        // боковая панель
        if (w >= 360) {
            iconBtn(g, OsAtlas.G_SIDEBAR, x, y, mx, my, showSide, () -> showSide = !showSide);
            x += 17;
        }
        if (editorOnly) {
            iconBtn(g, OsAtlas.G_CHEV_L, x, y, mx, my, false, () -> {
                dropIfEmpty();
                compactEdit = false;
                if (editing != null && !Notes.all().contains(editing)) editing = null;
                pageAt = System.nanoTime();
            });
            x += 17;
        } else {
            // список / сетка
            iconBtn(g, OsAtlas.G_LIST, x, y, mx, my, !grid, () -> {
                grid = false;
                compactEdit = editing != null;
                pageAt = System.nanoTime();
            });
            x += 15;
            iconBtn(g, OsAtlas.G_GRID, x, y, mx, my, grid, () -> {
                grid = true;
                compactEdit = false;
                pageAt = System.nanoTime();
            });
            x += 17;
        }
        int left = x;
        // справа налево: новая, флажок, закрепить, удалить
        int rx = w - 20;
        iconBtn(g, OsAtlas.G_PEN, rx, y, mx, my, false, this::newNote);
        tip(OsAtlas.G_PEN, rx, mx, my, "os.retrotech.notes.new");
        boolean showEditTools = editing != null && (!compact || editorOnly);
        if (showEditTools && rx - 17 * 3 > left) {
            if (editable()) {
                rx -= 17;
                iconBtn(g, OsAtlas.G_CBOX, rx, y, mx, my, false, this::toggleChecklist);
                tip(null, rx, mx, my, "os.retrotech.notes.checklist");
                rx -= 17;
                Note n = editing;
                iconBtn(g, OsAtlas.G_PIN, rx, y, mx, my, n.pinned, () -> {
                    os.click();
                    n.pinned = !n.pinned;
                    Notes.touch();
                });
                tip(null, rx, mx, my, n.pinned ? "os.retrotech.notes.unpin" : "os.retrotech.notes.pin");
            }
            rx -= 17;
            iconBtn(g, OsAtlas.G_TRASH, rx, y, mx, my, confirmDelete, this::deleteNote);
            tip(null, rx, mx, my, "os.retrotech.notes.delete");
        }
    }

    private String tipKey;
    private int tipX;

    private void tip(Sprite unused, int x, int mx, int my, String key) {
        if (in(x, 4, 15, 14, mx, my)) {
            tipKey = key;
            tipX = x + 7;
        }
    }

    private void iconBtn(GuiGraphics g, Sprite icon, int x, int y, int mx, int my, boolean on, Runnable r) {
        boolean over = in(x, y, 15, 14, mx, my);
        if (on) rect(g, x, y, 15, 14, 3, Theme.CONTROL);
        Ui.iconButton(g, icon, x, y, 15, on ? YEL : Theme.TEXT2, over);
        hits.add(new Hit(x, y, 15, 14, () -> {
            os.click();
            r.run();
        }));
    }

    // ---- боковая панель
    private void sidebar(GuiGraphics g, int mx, int my) {
        int x = 5, sw = sideW - 10, y = 24;
        y = sideRow(g, x, y, sw, OsAtlas.G_FOLDER, tr("os.retrotech.notes.all"), "all", count("all"), mx, my);
        Ui.sideHeader(g, tr("os.retrotech.notes.folders"), x + 2, y + 4);
        y += 14;
        y = sideRow(g, x, y, sw, OsAtlas.G_FOLDER, tr("os.retrotech.notes.notes"), "f:", count("f:"), mx, my);
        for (String f : Notes.folders()) {
            if (y > h - 60) break;
            y = sideRow(g, x, y, sw, OsAtlas.G_FOLDER, f, "f:" + f, count("f:" + f), mx, my);
        }
        if (addingFolder) {
            rect(g, x, y, sw, 14, 2, Theme.CARD);
            outline(g, x, y, sw, 14, 2, YEL);
            folderName.render(g, x + 4, y + 3, sw - 8, tr("os.retrotech.notes.folder_name"), YEL);
            y += 16;
        } else {
            boolean over = in(x, y, sw, 13, mx, my);
            glyph(g, OsAtlas.G_PLUS, x + 5, y + 3, over ? YEL : Theme.TEXT3);
            text(g, tr("os.retrotech.notes.new_folder"), x + 17, y + 3, over ? Theme.TEXT : Theme.TEXT3, false, sw - 20);
            int yy = y;
            hits.add(new Hit(x, yy, sw, 13, () -> {
                os.click();
                addingFolder = true;
                folderName.set("");
                folderName.focused = true;
                search.focused = false;
                editorFocus = false;
            }));
            y += 15;
        }
        int del = count("deleted");
        if (del > 0) y = sideRow(g, x, y, sw, OsAtlas.G_TRASH, tr("os.retrotech.notes.deleted"), "deleted", del, mx, my);
        // теги
        List<String> tags = Notes.tags();
        if (!tags.isEmpty() && y < h - 30) {
            Ui.sideHeader(g, tr("os.retrotech.notes.tags"), x + 2, y + 5);
            y += 17;
            int tx = x;
            for (String t : tags) {
                String s = "#" + t;
                int tw = Math.min(sw, OsDraw.width(s, false) + 8);
                if (tx + tw > x + sw) {
                    tx = x;
                    y += 13;
                }
                if (y > h - 14) break;
                boolean sel = filter.equals("t:" + t), over = in(tx, y, tw, 11, mx, my);
                pill(g, tx, y, tw, 11, sel ? YEL : over ? Theme.HOVER : Theme.CONTROL);
                text(g, s, tx + 4, y + 2, sel ? Theme.WHITE : Theme.TEXT2, false, tw - 8);
                String f = "t:" + t;
                hits.add(new Hit(tx, y, tw, 11, () -> select(f)));
                tx += tw + 3;
            }
        }
    }

    private int sideRow(GuiGraphics g, int x, int y, int sw, Sprite icon, String label, String f, int n, int mx, int my) {
        boolean sel = filter.equals(f), over = in(x, y, sw, 14, mx, my);
        if (sel) rect(g, x, y, sw, 14, 3, Theme.SIDE_SEL);
        else if (over) rect(g, x, y, sw, 14, 3, Theme.HOVER);
        glyph(g, icon, x + 4, y + (14 - icon.h()) / 2, YEL);
        String c = String.valueOf(n);
        int cw = OsDraw.width(c, false);
        text(g, label, x + 17, y + 4, Theme.TEXT, false, sw - 24 - cw);
        text(g, c, x + sw - 4 - cw, y + 4, Theme.TEXT3, false, 30);
        hits.add(new Hit(x, y, sw, 14, () -> select(f)));
        return y + 15;
    }

    private void select(String f) {
        os.click();
        if (filter.equals(f)) return;
        dropIfEmpty();
        filter = f;
        listScroll.reset();
        editing = null;
        compactEdit = false;
        List<Note> v = visible();
        if (!v.isEmpty() && !compact) open(v.get(0));
        compactEdit = false;
        pageAt = System.nanoTime();
    }

    // ---- список
    private void listView(GuiGraphics g, int mx, int my) {
        int x = listX, lw = listW;
        // поиск
        int sy = TB + 4;
        boolean sf = search.focused;
        rect(g, x + 6, sy, lw - 12, 13, 3, Theme.CONTROL);
        if (sf) outline(g, x + 6, sy, lw - 12, 13, 3, YEL);
        glyph(g, OsAtlas.G_SEARCH, x + 10, sy + 3, Theme.TEXT3);
        search.render(g, x + 20, sy + 3, lw - 32, tr("os.retrotech.notes.search"), YEL);
        hits.add(new Hit(x + 6, sy, lw - 12, 13, () -> {
            search.focused = true;
            editorFocus = false;
            addingFolder = false;
            search.clickAt(x + 20, lastMx);
        }));
        if (!search.isEmpty()) {
            boolean over = in(x + lw - 18, sy + 1, 11, 11, mx, my);
            glyph(g, OsAtlas.G_X, x + lw - 16, sy + 3, over ? Theme.TEXT : Theme.TEXT3);
            hits.add(new Hit(x + lw - 18, sy + 1, 11, 11, () -> search.set("")));
        }
        int top = sy + 17, bottom = h - 3;
        List<Note> notes = visible();
        text(g, filterName(), x + 8, top + 1, Theme.TEXT, true, lw - 40);
        String cnt = tr("os.retrotech.notes.count", notes.size());
        text(g, cnt, x + lw - 8 - OsDraw.width(cnt, false), top + 1, Theme.TEXT3, false, 50);
        top += 13;
        if (notes.isEmpty()) {
            textCentered(g, tr(search.isEmpty() ? "os.retrotech.notes.empty" : "os.retrotech.notes.nothing"), x + lw / 2, top + 30, Theme.TEXT3, false, lw - 12);
            return;
        }
        // строки: закреплённые отдельной группой
        int rowH = 31, y = 0;
        List<int[]> pos = new ArrayList<>();
        boolean pinnedHeader = notes.get(0).pinned && !filter.equals("deleted");
        boolean otherHeader = false;
        for (Note n : notes) {
            if (pinnedHeader && !n.pinned && !otherHeader) {
                otherHeader = true;
                y += 13;
            }
            pos.add(new int[] {y});
            y += rowH;
        }
        int viewH = bottom - top - (pinnedHeader ? 13 : 0);
        float max = Math.max(0, y - viewH);
        int off = listScroll.step(max), rowsTop = top + (pinnedHeader ? 13 : 0);
        int base = rowsTop - off;
        if (pinnedHeader) {
            glyph(g, OsAtlas.G_PIN, x + 8, top + 1, YEL);
            text(g, tr("os.retrotech.notes.pinned"), x + 17, top + 2, Theme.TEXT3, true, lw - 24);
        }
        if (my < rowsTop || my >= bottom) my = -999;
        clip(g, x, rowsTop, lw, bottom - rowsTop);
        for (int i = 0; i < notes.size(); i++) {
            Note n = notes.get(i);
            int ry = base + pos.get(i)[0];
            if (otherHeader && i > 0 && notes.get(i - 1).pinned && !n.pinned) {
                int hy = ry - 13;
                if (hy + 13 > rowsTop && hy < bottom) text(g, tr("os.retrotech.notes.others"), x + 8, hy + 3, Theme.TEXT3, true, lw - 16);
            }
            if (ry + rowH <= rowsTop || ry >= bottom) continue;
            row(g, n, x + 4, ry, lw - 8, rowH - 1, rowsTop, bottom, mx, my);
        }
        unclip(g);
        if (max > 0) {
            int vh = bottom - top;
            int barH = Math.max(12, Math.round(vh * vh / (float) (y + 13)));
            int by = top + Math.round((vh - barH) * (off / max));
            pill(g, x + lw - 4, by, 2, barH, Theme.dark ? 0x40FFFFFF : 0x30000000);
        }
    }

    private int lastMx, lastMy;

    private void row(GuiGraphics g, Note n, int x, int y, int rw, int rh, int top, int bottom, int mx, int my) {
        boolean sel = n == editing, over = in(x, y, rw, rh, mx, my);
        if (sel) rect(g, x, y, rw, rh, 4, editorFocus || !search.focused ? Theme.alpha(YEL, 0x66) : Theme.SIDE_SEL);
        else if (over) rect(g, x, y, rw, rh, 4, Theme.HOVER);
        else fill(g, x + 6, y + rh, rw - 12, 1, Theme.SEP);
        String title = n.title().isEmpty() ? tr("os.retrotech.notes.new_note") : n.title();
        int tx = x + 7, tw = rw - 14;
        if (n.pinned && !sel) {
            glyph(g, OsAtlas.G_PIN, x + rw - 13, y + 4, YEL);
            tw -= 10;
        }
        text(g, title, tx, y + 5, Theme.TEXT, true, tw);
        String date = shortDate(n.deleted > 0 ? n.deleted : n.modified);
        int dw = text(g, date, tx, y + 16, Theme.TEXT, false, tw);
        int[] ch = n.checks();
        String pv = ch[1] > 0 && n.preview().startsWith("○") || ch[1] > 0 && n.preview().startsWith("●")
                ? tr("os.retrotech.notes.done", ch[0], ch[1]) : n.preview();
        if (pv.isEmpty()) pv = tr("os.retrotech.notes.no_text");
        text(g, pv, tx + dw + 5, y + 16, Theme.TEXT2, false, tw - dw - 5);
        int y0 = Math.max(top, y), y1 = Math.min(bottom, y + rh);
        if (y1 > y0) hits.add(new Hit(x, y0, rw, y1 - y0, () -> {
            os.click();
            open(n);
            pageAt = compact ? System.nanoTime() : pageAt;
        }));
    }

    // ---- сетка карточек
    private void gridView(GuiGraphics g, int cx, int cw, int mx, int my) {
        List<Note> notes = visible();
        int top = TB + 6, bottom = h - 4;
        text(g, filterName(), cx + 10, top, Theme.TEXT, true, cw - 70);
        String cnt = tr("os.retrotech.notes.count", notes.size());
        text(g, cnt, w - 10 - OsDraw.width(cnt, false), top, Theme.TEXT3, false, 60);
        top += 13;
        if (notes.isEmpty()) {
            textCentered(g, tr("os.retrotech.notes.empty"), cx + cw / 2, top + 40, Theme.TEXT3, false, cw - 20);
            return;
        }
        int cols = Math.max(1, (cw - 12) / 96), gap = 7;
        int cardW = (cw - 20 - gap * (cols - 1)) / cols, cardH = 76, rowH = cardH + 16;
        int rows = (notes.size() + cols - 1) / cols;
        float max = Math.max(0, rows * rowH - (bottom - top));
        int off = listScroll.step(max), clipTop = top - 2;
        if (my < clipTop) my = -999;
        clip(g, cx, clipTop, cw, h - 1 - clipTop);
        for (int i = 0; i < notes.size(); i++) {
            Note n = notes.get(i);
            int x = cx + 10 + (i % cols) * (cardW + gap), y = top + (i / cols) * rowH - off;
            if (y + rowH <= clipTop || y >= h) continue;
            boolean over = in(x, y, cardW, cardH + 14, mx, my);
            float hv = Anim.hover(x, i, 31, over);
            int lift = Math.round(hv);
            // «бумажная» карточка
            shadow(g, x, y - lift, cardW, cardH, 4, 1 + lift);
            rect(g, x, y - lift, cardW, cardH, 4, Theme.CARD);
            outline(g, x, y - lift, cardW, cardH, 4, over ? YEL : Theme.dark ? 0x22FFFFFF : 0x18000000);
            // мини-превью текста
            int ly = y - lift + 6;
            String[] lines = n.text.split("\n");
            for (int k = 0; k < lines.length && ly + 8 < y - lift + cardH - 3; k++) {
                String l = lines[k];
                int ind = 0;
                int col = k == 0 ? Theme.TEXT : Theme.TEXT2;
                if (l.startsWith("[ ] ") || l.startsWith("[x] ")) {
                    boolean d = l.charAt(1) == 'x';
                    glyph(g, d ? OsAtlas.G_CBOXON : OsAtlas.G_CBOX, x + 6, ly, d ? YEL : Theme.TEXT3);
                    l = l.substring(4);
                    ind = 11;
                    if (d) col = Theme.TEXT3;
                }
                text(g, l, x + 6 + ind, ly, col, k == 0, cardW - 12 - ind);
                ly += k == 0 ? 11 : 9;
            }
            if (n.pinned) glyph(g, OsAtlas.G_PIN, x + cardW - 11, y - lift + cardH - 11, YEL);
            String title = n.title().isEmpty() ? tr("os.retrotech.notes.new_note") : n.title();
            textCentered(g, title, x + cardW / 2, y + cardH + 3, Theme.TEXT, true, cardW);
            int y0 = Math.max(clipTop, y), y1 = y + cardH + 14;
            if (y1 > y0) hits.add(new Hit(x, y0, cardW, y1 - y0, () -> {
                os.click();
                open(n);
                compactEdit = true;
                pageAt = System.nanoTime();
            }));
        }
        unclip(g);
        if (max > 0) {
            int vh = bottom - top;
            int barH = Math.max(12, Math.round(vh * vh / (float) (rows * rowH)));
            int by = top + Math.round((vh - barH) * (off / max));
            pill(g, w - 4, by, 2, barH, Theme.dark ? 0x40FFFFFF : 0x30000000);
        }
    }

    // ---- редактор
    private void editor(GuiGraphics g, int mx, int my) {
        if (editing == null) {
            textCentered(g, tr("os.retrotech.notes.pick"), edX + edW / 2, h / 2 - 4, Theme.TEXT3, false, edW - 20);
            return;
        }
        int tw = editorTextW();
        relayout(tw);
        int x0 = edX + PAD;
        int top = TB + 22, bottom = h - 6;
        // дата и подсказки сверху
        String info = longDate(editing.modified);
        textCentered(g, info, edX + edW / 2, TB + 7, Theme.TEXT3, false, edW - 20);
        if (editing.deleted > 0) {
            int bw = Ui.buttonWidth(tr("os.retrotech.notes.restore"), null);
            int bx = edX + (edW - bw) / 2, by = bottom - 18;
            textCentered(g, tr("os.retrotech.notes.deleted_hint"), edX + edW / 2, by - 13, Theme.TEXT3, false, edW - 20);
            Ui.button(g, bx, by, tr("os.retrotech.notes.restore"), null, true, YEL, in(bx, by, bw, Ui.BTN_H, mx, my));
            hits.add(new Hit(bx, by, bw, Ui.BTN_H, this::restore));
            bottom = by - 16;
        }
        if (confirmDelete) {
            String s = tr("os.retrotech.notes.confirm");
            int sw = OsDraw.width(s, false) + 12;
            int bx = edX + edW - sw - 6;
            rect(g, bx, TB + 3, sw, 13, 3, Theme.BAD);
            text(g, s, bx + 6, TB + 6, Theme.WHITE, false, sw);
        }
        int viewH = bottom - top;
        float max = Math.max(0, contentH - viewH + 4);
        editScrollTarget = Math.max(0, Math.min(max, editScrollTarget));
        editScroll += (editScrollTarget - editScroll) * 0.35F;
        if (Math.abs(editScrollTarget - editScroll) < 0.5F) editScroll = editScrollTarget;
        int base = top - Math.round(editScroll);
        String t = editing.text;
        int caretLine = lineOf(caret);
        float checkPop = Math.min(1, (System.nanoTime() - checkedAt) / 2.5e8F);
        for (int i = 0; i < layout.size(); i++) {
            VLine v = layout.get(i);
            int y = base + v.y();
            if (y < top - 1 || y + 8 > bottom) continue;
            boolean done = false;
            if (v.check() >= 0) {
                done = v.check() == 1;
                boolean over = in(x0 - 2, y - 2, 12, 12, mx, my);
                float pop = v.lineStart() == checkedLine && checkPop < 1 ? Anim.easeOutBack(checkPop) : 1;
                if (done) {
                    disc(g, x0, y - 1, 9, YEL);
                    if (pop > 0.3F) glyph(g, OsAtlas.G_CHECK, x0 + 2, y + 1, Theme.WHITE);
                } else {
                    disc(g, x0, y - 1, 9, over ? YEL : Theme.TEXT3);
                    disc(g, x0 + 1, y, 7, Theme.BG);
                }
                int ls = v.lineStart();
                hits.add(new Hit(x0 - 2, y - 2, 12, 12, () -> toggleCheck(ls)));
            } else if (layoutLineIsCheckContinuation(i)) {
                done = isDoneLine(v.lineStart());
            }
            String s = t.substring(v.start(), v.end());
            int col = done ? Theme.TEXT3 : Theme.TEXT;
            int dx = x0 + v.indent();
            rich(g, s, dx, y, col, v.bold(), tw - v.indent());
            if (done && !s.isBlank()) {
                int sw = Math.min(tw - v.indent(), OsDraw.width(s.stripTrailing(), v.bold()));
                fill(g, dx, y + 3, sw, 1, Theme.TEXT3);
            }
        }
        // курсор
        if (editorFocus && editable() && ((System.nanoTime() - movedAt) / 530_000_000L) % 2 == 0 && !layout.isEmpty()) {
            VLine v = layout.get(caretLine);
            int y = base + v.y();
            if (y >= top - 1 && y + 8 <= bottom) {
                int cx = x0 + Math.min(tw, caretX(v, caret));
                fill(g, cx, y - 1, 1, 9, YEL);
            }
        }
        // клик в текст
        int fb = bottom;
        hits.add(0, new Hit(edX, top - 4, edW, Math.max(0, fb - top + 4), () -> {
            if (!editable()) return;
            editorFocus = true;
            search.focused = false;
            addingFolder = false;
            placeCaret(lastMx, lastMy);
        }));
        if (max > 0) {
            int barH = Math.max(12, Math.round(viewH * viewH / (float) (contentH + 4)));
            int by = top + Math.round((viewH - barH) * (editScroll / max));
            pill(g, w - 4, by, 2, barH, Theme.dark ? 0x40FFFFFF : 0x30000000);
        }
        // пустая заметка: подсказка
        if (t.isEmpty() && editable()) text(g, tr("os.retrotech.notes.title_hint"), x0 + 2, base, Theme.TEXT3, true, tw);
    }

    private boolean layoutLineIsCheckContinuation(int i) {
        VLine v = layout.get(i);
        return v.check() < 0 && v.indent() > 0;
    }

    private boolean isDoneLine(int ls) {
        return editing.text.startsWith("[x] ", ls);
    }

    /** Текст с подсвеченными #тегами. */
    private void rich(GuiGraphics g, String s, int x, int y, int color, boolean bold, int maxPx) {
        if (s.indexOf('#') < 0) {
            text(g, s, x, y, color, bold, maxPx + 4);
            return;
        }
        int i = 0, cx = x, end = x + maxPx + 4;
        while (i < s.length() && cx < end) {
            int j = i;
            boolean tag = Notes.isTagStart(s, i);
            if (tag) {
                j++;
                while (j < s.length() && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '_')) j++;
            } else {
                j++;
                while (j < s.length() && !Notes.isTagStart(s, j)) j++;
            }
            String part = s.substring(i, j);
            cx += text(g, part, cx, y, tag ? YEL : color, bold, end - cx);
            i = j;
        }
    }

    private void placeCaret(int mx, int my) {
        if (layout.isEmpty()) {
            caret = 0;
            return;
        }
        int top = TB + 22, base = top - Math.round(editScroll);
        int ry = my - base;
        int idx = layout.size() - 1;
        for (int i = 0; i < layout.size(); i++) {
            VLine v = layout.get(i);
            int next = i + 1 < layout.size() ? layout.get(i + 1).y() : Integer.MAX_VALUE;
            if (ry < next - 1) {
                idx = i;
                break;
            }
        }
        VLine v = layout.get(idx);
        caret = fixCaret(offsetAt(v, mx - edX - PAD), 1);
        movedAt = System.nanoTime();
        wantX = -1;
    }

    private void vertical(int dir) {
        relayout(editorTextW());
        if (layout.isEmpty()) return;
        int li = lineOf(caret);
        VLine v = layout.get(li);
        if (wantX < 0) wantX = caretX(v, caret);
        int ni = li + dir;
        if (ni < 0) {
            caret = fixCaret(0, 1);
        } else if (ni >= layout.size()) {
            caret = editing.text.length();
        } else {
            int keep = wantX;
            caret = fixCaret(offsetAt(layout.get(ni), wantX), dir);
            wantX = keep;
        }
        movedAt = System.nanoTime();
        scrollToCaret(false);
    }

    // ------------------------------------------------------------------ события
    @Override
    public boolean click(int mx, int my) {
        lastMx = mx;
        lastMy = my;
        tipKey = null;
        boolean wasAdding = addingFolder;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hh = hits.get(i);
            if (in(hh.x(), hh.y(), hh.w(), hh.h(), mx, my)) {
                if (wasAdding && addingFolder && !in(5, 0, sideW, h, mx, my)) addingFolder = false;
                hh.action().run();
                return true;
            }
        }
        search.focused = false;
        addingFolder = false;
        return true;
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (mx >= edX && edW > 0 && editing != null) editScrollTarget -= (float) delta * 20;
        else if (mx >= sideW) listScroll.by((float) -delta * 28);
        return true;
    }

    @Override
    public boolean back() {
        if (addingFolder) {
            addingFolder = false;
            return true;
        }
        if (search.focused) {
            search.focused = false;
            if (!search.isEmpty()) search.set("");
            return true;
        }
        if (confirmDelete) {
            confirmDelete = false;
            return true;
        }
        if ((compact || grid) && editing != null && compactEdit) {
            dropIfEmpty();
            compactEdit = false;
            pageAt = System.nanoTime();
            return true;
        }
        return false;
    }

    @Override
    public boolean key(int key, int mods) {
        boolean ctrl = (mods & 2) != 0 || (mods & 8) != 0;
        if (addingFolder) {
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                String name = folderName.text().strip();
                if (!name.isEmpty() && !Notes.folders().contains(name)) {
                    Notes.folders().add(name);
                    Notes.touch();
                    addingFolder = false;
                    select("f:" + name);
                } else addingFolder = false;
                return true;
            }
            return folderName.key(key, mods);
        }
        if (search.focused) {
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_DOWN) {
                List<Note> v = visible();
                if (!v.isEmpty()) open(v.get(0));
                return true;
            }
            listScroll.reset();
            return search.key(key, mods);
        }
        if (ctrl && key == InputConstants.KEY_N) {
            newNote();
            return true;
        }
        if (ctrl && key == InputConstants.KEY_F) {
            search.focused = true;
            editorFocus = false;
            return true;
        }
        if (!editable() || !editorFocus) return false;
        String t = editing.text;
        movedAt = System.nanoTime();
        switch (key) {
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> enter();
            case InputConstants.KEY_BACKSPACE -> backspace(ctrl);
            case InputConstants.KEY_DELETE -> delete(ctrl);
            case InputConstants.KEY_LEFT -> {
                int c = ctrl ? wordStart(t, caret) : caret - (caret >= 2 && Character.isLowSurrogate(t.charAt(caret - 1)) ? 2 : 1);
                caret = fixCaret(Math.max(0, c), -1);
                wantX = -1;
                scrollToCaret(false);
            }
            case InputConstants.KEY_RIGHT -> {
                int c = ctrl ? wordEnd(t, caret) : caret + (caret < t.length() && Character.isHighSurrogate(t.charAt(caret)) ? 2 : 1);
                caret = fixCaret(Math.min(t.length(), c), 1);
                wantX = -1;
                scrollToCaret(false);
            }
            case InputConstants.KEY_UP -> vertical(-1);
            case InputConstants.KEY_DOWN -> vertical(1);
            case InputConstants.KEY_HOME -> {
                relayout(editorTextW());
                caret = ctrl ? fixCaret(0, 1) : fixCaret(layout.get(lineOf(caret)).start(), 1);
                wantX = -1;
                scrollToCaret(false);
            }
            case InputConstants.KEY_END -> {
                relayout(editorTextW());
                if (ctrl) caret = t.length();
                else {
                    VLine v = layout.get(lineOf(caret));
                    int e = v.end();
                    boolean wrapped = e < t.length() && t.charAt(e) != '\n';
                    caret = wrapped ? Math.max(v.start(), e - 1) : e;
                }
                wantX = -1;
                scrollToCaret(false);
            }
            case 266 -> {
                for (int i = 0; i < 10; i++) vertical(-1);
            }
            case 267 -> {
                for (int i = 0; i < 10; i++) vertical(1);
            }
            case InputConstants.KEY_TAB -> insert("    ");
            case InputConstants.KEY_Z -> {
                if (!ctrl) return true;
                if (!undo.isEmpty()) {
                    Object[] u = undo.pop();
                    editing.text = (String) u[0];
                    caret = fixCaret((Integer) u[1], 1);
                    editing.modified = System.currentTimeMillis();
                    Notes.touch();
                    scrollToCaret(false);
                }
            }
            case InputConstants.KEY_V -> {
                if (!ctrl) return true;
                String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
                if (clip != null && !clip.isEmpty()) {
                    pushUndo(true);
                    insert(clip);
                }
            }
            case InputConstants.KEY_C -> {
                if (ctrl) Minecraft.getInstance().keyboardHandler.setClipboard(editing.text);
            }
            case InputConstants.KEY_L -> {
                if (ctrl && (mods & 1) != 0) toggleChecklist();
            }
            default -> {
                return key != InputConstants.KEY_ESCAPE;
            }
        }
        return true;
    }

    @Override
    public boolean typed(char c) {
        if (addingFolder) return folderName.typed(c);
        if (search.focused) {
            listScroll.reset();
            return search.typed(c);
        }
        if (!editable() || !editorFocus) return false;
        if (c < ' ' || c == 127 || c == '§') return true;
        insert(String.valueOf(c));
        return true;
    }

    // ------------------------------------------------------------------ даты
    private static String shortDate(long ms) {
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault());
        LocalDate today = LocalDate.now();
        if (t.toLocalDate().equals(today)) return String.format(Locale.ROOT, "%d:%02d", t.getHour(), t.getMinute());
        if (t.toLocalDate().equals(today.minusDays(1))) return tr("os.retrotech.notes.yesterday");
        return String.format(Locale.ROOT, "%02d.%02d.%02d", t.getDayOfMonth(), t.getMonthValue(), t.getYear() % 100);
    }

    static String longDate(long ms) {
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault());
        String[] months = tr("os.retrotech.cal.months_gen").split(",");
        String m = months.length == 12 ? months[t.getMonthValue() - 1] : String.valueOf(t.getMonthValue());
        return tr("os.retrotech.notes.date", t.getDayOfMonth(), m, t.getYear(), String.format(Locale.ROOT, "%d:%02d", t.getHour(), t.getMinute()));
    }
}

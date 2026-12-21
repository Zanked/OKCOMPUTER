package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.InputConstants;
import com.retrotech.client.os.CharPair;
import com.retrotech.client.os.OsDraw;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Многострочное поле (текст письма): перенос по словам, курсор стрелками (и вверх-вниз по строкам), Home/End,
 * Enter — новая строка, Backspace/Delete (с Ctrl — словом), Ctrl+V. Прокручивается так, чтобы курсор был виден.
 */
final class TextArea {
    private static final int LINE = 10;
    private final StringBuilder text = new StringBuilder();
    private final int max;
    private int caret, scroll, layoutW = -1, layoutHash;
    private long movedAt = System.nanoTime();
    private int wantX = -1;
    boolean focused;

    private record VLine(int start, int end) {}

    private List<VLine> lines = new ArrayList<>();

    TextArea(int max) {
        this.max = max;
    }

    String text() {
        return text.toString();
    }

    boolean isEmpty() {
        return text.toString().isBlank();
    }

    void set(String s) {
        text.setLength(0);
        text.append(s.length() > max ? s.substring(0, max) : s);
        caret = 0;
        scroll = 0;
        layoutW = -1;
        movedAt = System.nanoTime();
    }

    void caretToEnd() {
        caret = text.length();
    }

    // ------------------------------------------------------------------ раскладка
    private void layout(int w) {
        int hash = text.toString().hashCode();
        if (w == layoutW && hash == layoutHash) return;
        layoutW = w;
        layoutHash = hash;
        lines = new ArrayList<>();
        String t = text.toString();
        int p = 0;
        while (true) {
            int nl = t.indexOf('\n', p);
            int end = nl < 0 ? t.length() : nl;
            wrapPara(t, p, end, w);
            if (nl < 0) break;
            p = nl + 1;
        }
        if (lines.isEmpty()) lines.add(new VLine(0, 0));
    }

    private void wrapPara(String t, int a, int b, int w) {
        if (a == b) {
            lines.add(new VLine(a, b));
            return;
        }
        int start = a;
        while (start < b) {
            int end = start, lastSpace = -1;
            while (end < b) {
                int next = t.offsetByCodePoints(end, 1);
                if (OsDraw.width(t.substring(start, next), false) > w && end > start) break;
                if (t.charAt(end) == ' ') lastSpace = end;
                end = next;
            }
            if (end < b && lastSpace > start) end = lastSpace + 1;      // перенос по пробелу
            lines.add(new VLine(start, end));
            start = end;
        }
    }

    private int lineOf(int pos) {
        for (int i = lines.size() - 1; i >= 0; i--) if (pos >= lines.get(i).start()) return i;
        return 0;
    }

    /** Высота содержимого в пикселях (для подгонки поля). */
    int contentHeight(int w) {
        layout(w);
        return lines.size() * LINE;
    }

    // ------------------------------------------------------------------ отрисовка
    void render(GuiGraphics g, int x, int y, int w, int h, String placeholder, int caretColor, int color, int placeholderColor) {
        layout(w);
        int visible = Math.max(1, h / LINE);
        int cl = lineOf(caret);
        if (cl < scroll) scroll = cl;
        if (cl >= scroll + visible) scroll = cl - visible + 1;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, lines.size() - visible)));
        if (text.length() == 0) OsDraw.text(g, placeholder, x, y, placeholderColor, false, w);
        String t = text.toString();
        for (int i = scroll; i < Math.min(lines.size(), scroll + visible); i++) {
            VLine l = lines.get(i);
            String s = t.substring(l.start(), l.end()).replace("\n", "");
            OsDraw.text(g, s, x, y + (i - scroll) * LINE, color, false, w + 4);
        }
        if (focused && ((System.nanoTime() - movedAt) / 500_000_000L) % 2 == 0) {
            VLine l = lines.get(cl);
            int cx = x + OsDraw.width(t.substring(l.start(), Math.min(caret, l.end())).replace("\n", ""), false);
            fill(g, cx, y + (cl - scroll) * LINE - 1, 1, 9, caretColor);
        }
    }

    /** Щелчок: курсор в ближайшее место (координаты относительно начала поля). */
    void clickAt(int rx, int ry) {
        if (lines.isEmpty()) return;
        int li = Math.max(0, Math.min(lines.size() - 1, scroll + ry / LINE));
        caret = posAt(li, rx);
        wantX = -1;
        movedAt = System.nanoTime();
    }

    private int posAt(int li, int px) {
        VLine l = lines.get(li);
        String t = text.toString();
        int best = l.start(), bestD = Integer.MAX_VALUE;
        int end = l.end();
        if (end > l.start() && end <= t.length() && (t.charAt(end - 1) == '\n' || (li + 1 < lines.size() && t.charAt(end - 1) == ' '))) end--;
        for (int p = l.start(); p <= end; p = p < end ? t.offsetByCodePoints(p, 1) : end + 1) {
            int d = Math.abs(OsDraw.width(t.substring(l.start(), p), false) - px);
            if (d < bestD) {
                bestD = d;
                best = p;
            }
            if (p == end) break;
        }
        return best;
    }

    // ------------------------------------------------------------------ ввод
    private void insert(String s) {
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\r') continue;
            if (c == '\t') c = ' ';
            if ((c < ' ' && c != '\n') || c == 127 || c == '§') continue;
            clean.append(c);
        }
        int room = max - text.length();
        if (room <= 0 || clean.length() == 0) return;
        String add = clean.length() > room ? clean.substring(0, room) : clean.toString();
        if (!add.isEmpty() && Character.isHighSurrogate(add.charAt(add.length() - 1))) add = add.substring(0, add.length() - 1);
        text.insert(caret, add);
        caret += add.length();
        moved();
    }

    private void moved() {
        movedAt = System.nanoTime();
        wantX = -1;
    }

    private final CharPair pair = new CharPair();

    boolean typed(char c) {
        if (!focused) return false;
        String s = pair.accept(c);
        if (s != null) insert(s);
        return true;
    }

    boolean key(int key, int mods) {
        if (!focused) return false;
        boolean ctrl = (mods & 2) != 0 || (mods & 8) != 0;
        String t = text.toString();
        switch (key) {
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> insert("\n");
            case InputConstants.KEY_BACKSPACE -> {
                if (caret == 0) return true;
                int from = ctrl ? wordStart(caret) : t.offsetByCodePoints(caret, -1);
                text.delete(from, caret);
                caret = from;
                moved();
            }
            case InputConstants.KEY_DELETE -> {
                if (caret >= text.length()) return true;
                int to = ctrl ? wordEnd(caret) : t.offsetByCodePoints(caret, 1);
                text.delete(caret, to);
                moved();
            }
            case InputConstants.KEY_LEFT -> {
                if (caret > 0) caret = ctrl ? wordStart(caret) : t.offsetByCodePoints(caret, -1);
                moved();
            }
            case InputConstants.KEY_RIGHT -> {
                if (caret < text.length()) caret = ctrl ? wordEnd(caret) : t.offsetByCodePoints(caret, 1);
                moved();
            }
            case InputConstants.KEY_UP, InputConstants.KEY_DOWN -> {
                if (lines.isEmpty()) return true;
                int li = lineOf(caret);
                VLine l = lines.get(li);
                if (wantX < 0) wantX = OsDraw.width(t.substring(l.start(), Math.min(caret, l.end())).replace("\n", ""), false);
                int target = key == InputConstants.KEY_UP ? li - 1 : li + 1;
                if (target < 0) caret = 0;
                else if (target >= lines.size()) caret = text.length();
                else caret = posAt(target, wantX);
                movedAt = System.nanoTime();
            }
            case InputConstants.KEY_HOME -> {
                caret = ctrl ? 0 : lines.isEmpty() ? 0 : lines.get(lineOf(caret)).start();
                moved();
            }
            case InputConstants.KEY_END -> {
                if (ctrl || lines.isEmpty()) caret = text.length();
                else {
                    VLine l = lines.get(lineOf(caret));
                    int e = l.end();
                    if (e > l.start() && e <= t.length() && (t.charAt(e - 1) == '\n' || t.charAt(e - 1) == ' ') && e < t.length()) e--;
                    caret = e;
                }
                moved();
            }
            case InputConstants.KEY_V -> {
                if (!ctrl) return false;
                insert(Minecraft.getInstance().keyboardHandler.getClipboard());
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private int wordStart(int i) {
        int p = i;
        while (p > 0 && Character.isWhitespace(text.charAt(p - 1))) p--;
        while (p > 0 && !Character.isWhitespace(text.charAt(p - 1))) p--;
        return p;
    }

    private int wordEnd(int i) {
        int p = i, n = text.length();
        while (p < n && Character.isWhitespace(text.charAt(p))) p++;
        while (p < n && !Character.isWhitespace(text.charAt(p))) p++;
        return p;
    }
}

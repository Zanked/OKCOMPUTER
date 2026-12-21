package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.InputConstants;
import com.retrotech.chat.Emoji;
import com.retrotech.client.os.CharPair;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Однострочное поле ввода: курсор (стрелки, Home/End, щелчок мышью), Backspace/Delete, Ctrl+Backspace — слово,
 * Ctrl+V — вставка. Длинный текст прокручивается так, чтобы курсор всегда был виден.
 */
final class TextField {
    private final StringBuilder text = new StringBuilder();
    private final int max;
    private final CharPair pair = new CharPair();
    private int caret, scroll;
    private long movedAt = System.nanoTime();
    boolean focused;
    /** Поменялся текст (для «печатает…»). */
    boolean changed;

    TextField(int max) {
        this.max = max;
    }

    String text() {
        return text.toString();
    }

    void set(String s) {
        text.setLength(0);
        text.append(cut(s, max));
        caret = text.length();
        scroll = 0;
        movedAt = System.nanoTime();
    }

    boolean isEmpty() {
        return text.toString().isBlank();
    }

    /** Первые n символов, не разрывая эмодзи пополам. */
    private static String cut(String s, int n) {
        if (s.length() <= n) return s;
        return s.substring(0, n > 0 && Character.isHighSurrogate(s.charAt(n - 1)) ? n - 1 : n);
    }

    /** Вставить в место курсора (набор, буфер обмена, панель эмодзи). */
    void insert(String s) {
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < s.length(); ) {
            int c = s.codePointAt(i);
            i += Character.charCount(c);
            if (c == '\n' || c == '\t') c = ' ';
            if (c < ' ' || c == 127 || c == '§' || c >= 0xD800 && c <= 0xDFFF || Emoji.junk(c)) continue;
            clean.appendCodePoint(c);
        }
        int room = max - text.length();
        if (room <= 0 || clean.length() == 0) return;
        String add = cut(clean.toString(), room);
        if (add.isEmpty()) return;
        text.insert(caret, add);
        caret += add.length();
        changed = true;
        movedAt = System.nanoTime();
    }

    boolean typed(char c) {
        if (!focused) return false;
        String s = pair.accept(c);
        if (s != null) insert(s);
        return true;
    }

    /** true — клавиша обработана полем. Enter не обрабатывает: решает владелец. */
    boolean key(int key, int mods) {
        if (!focused) return false;
        boolean ctrl = (mods & 2) != 0 || (mods & 8) != 0;
        movedAt = System.nanoTime();
        switch (key) {
            case InputConstants.KEY_BACKSPACE -> {
                if (caret == 0) return true;
                int from = ctrl ? wordStart(caret) : text.offsetByCodePoints(caret, -1);
                text.delete(from, caret);
                caret = from;
                changed = true;
            }
            case InputConstants.KEY_DELETE -> {
                if (caret >= text.length()) return true;
                int to = ctrl ? wordEnd(caret) : text.offsetByCodePoints(caret, 1);
                text.delete(caret, to);
                changed = true;
            }
            case InputConstants.KEY_LEFT -> caret = ctrl ? wordStart(caret) : caret > 0 ? text.offsetByCodePoints(caret, -1) : 0;
            case InputConstants.KEY_RIGHT -> caret = ctrl ? wordEnd(caret) : caret < text.length() ? text.offsetByCodePoints(caret, 1) : caret;
            case InputConstants.KEY_HOME -> caret = 0;
            case InputConstants.KEY_END -> caret = text.length();
            case InputConstants.KEY_V -> {
                if (!ctrl) return true;
                String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
                if (clip != null) insert(clip);
            }
            case InputConstants.KEY_A -> {
                if (ctrl) caret = text.length();
            }
            case InputConstants.KEY_SPACE -> {}               // сам пробел придёт символом
            default -> {
                return key != InputConstants.KEY_ESCAPE && key != InputConstants.KEY_RETURN && key != InputConstants.KEY_NUMPADENTER
                        && key != InputConstants.KEY_UP && key != InputConstants.KEY_DOWN && key != InputConstants.KEY_TAB;
            }
        }
        if (caret > text.length()) caret = text.length();
        return true;
    }

    private int wordStart(int i) {
        while (i > 0 && text.charAt(i - 1) == ' ') i--;
        while (i > 0 && text.charAt(i - 1) != ' ') i--;
        return i;
    }

    private int wordEnd(int i) {
        while (i < text.length() && text.charAt(i) == ' ') i++;
        while (i < text.length() && text.charAt(i) != ' ') i++;
        return i;
    }

    /** Текст поля в ширину w (курсор, плейсхолдер). */
    void render(GuiGraphics g, int x, int y, int w, String placeholder, int caretColor) {
        String s = text.toString();
        if (caret < scroll) scroll = caret;
        // стёрли конец длинного текста — показываем, что поместится слева, а не пустое поле
        while (scroll > 0 && OsDraw.width(s.substring(s.offsetByCodePoints(scroll, -1)), false) <= w - 2) scroll = s.offsetByCodePoints(scroll, -1);
        // курсор за правым краем — сдвигаем начало
        while (scroll < caret && OsDraw.width(s.substring(scroll, caret), false) > w - 2) scroll = s.offsetByCodePoints(scroll, 1);
        if (s.isEmpty() && placeholder != null) OsDraw.text(g, placeholder, x, y, Theme.TEXT3, false, w);
        else {
            String vis = s.substring(scroll);
            int end = vis.length();
            while (end > 0 && OsDraw.width(vis.substring(0, end), false) > w) end = vis.offsetByCodePoints(end, -1);
            OsDraw.text(g, vis.substring(0, end), x, y, Theme.TEXT, false, w + 8);
        }
        if (focused && ((System.nanoTime() - movedAt) / 530_000_000L) % 2 == 0) {
            int cx = x + OsDraw.width(s.substring(scroll, caret), false);
            fill(g, Math.min(cx, x + w), y - 1, 1, 9, caretColor);
        }
    }

    /** Щелчок в поле: курсор к ближайшему символу. */
    void clickAt(int x, int mx) {
        String s = text.toString();
        int best = scroll;
        for (int i = Math.min(scroll, s.length()); ; i = s.offsetByCodePoints(i, 1)) {
            int px = x + OsDraw.width(s.substring(scroll, i), false);
            if (px <= mx + 2) best = i;
            else break;
            if (i >= s.length()) break;
        }
        caret = best;
        movedAt = System.nanoTime();
    }
}

package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.InputConstants;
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
        text.append(s.length() > max ? s.substring(0, max) : s);
        caret = text.length();
        scroll = 0;
        movedAt = System.nanoTime();
    }

    boolean isEmpty() {
        return text.toString().isBlank();
    }

    private void insert(String s) {
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\n' || c == '\t') c = ' ';
            if (c < ' ' || c == 127 || c == '§') continue;
            clean.append(c);
        }
        int room = max - text.length();
        if (room <= 0 || clean.length() == 0) return;
        String add = clean.length() > room ? clean.substring(0, room) : clean.toString();
        if (!add.isEmpty() && Character.isHighSurrogate(add.charAt(add.length() - 1))) add = add.substring(0, add.length() - 1);
        text.insert(caret, add);
        caret += add.length();
        changed = true;
        movedAt = System.nanoTime();
    }

    boolean typed(char c) {
        if (!focused) return false;
        if (c >= ' ' && c != 127 && c != '§') insert(String.valueOf(c));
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
                int from = ctrl ? wordStart(caret) : caret - (caret >= 2 && Character.isLowSurrogate(text.charAt(caret - 1)) ? 2 : 1);
                text.delete(from, caret);
                caret = from;
                changed = true;
            }
            case InputConstants.KEY_DELETE -> {
                if (caret >= text.length()) return true;
                int to = ctrl ? wordEnd(caret) : caret + (Character.isHighSurrogate(text.charAt(caret)) && caret + 1 < text.length() ? 2 : 1);
                text.delete(caret, to);
                changed = true;
            }
            case InputConstants.KEY_LEFT -> caret = ctrl ? wordStart(caret) : Math.max(0, caret - 1);
            case InputConstants.KEY_RIGHT -> caret = ctrl ? wordEnd(caret) : Math.min(text.length(), caret + 1);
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
        // курсор за правым краем — сдвигаем начало
        while (scroll < caret && OsDraw.width(s.substring(scroll, caret), false) > w - 2) scroll++;
        if (scroll > s.length()) scroll = s.length();
        if (s.isEmpty() && placeholder != null) OsDraw.text(g, placeholder, x, y, Theme.TEXT3, false, w);
        else {
            String vis = s.substring(scroll);
            int end = vis.length();
            while (end > 0 && OsDraw.width(vis.substring(0, end), false) > w) end--;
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
        for (int i = scroll; i <= s.length(); i++) {
            int px = x + OsDraw.width(s.substring(scroll, i), false);
            if (px <= mx + 2) best = i;
            else break;
        }
        caret = best;
        movedAt = System.nanoTime();
    }
}

package com.retrotech.chat;

import java.util.HashMap;
import java.util.Map;

/**
 * Эмодзи «Чирика»: номер ↔ код Unicode. В сообщениях ездит обычный текст с Unicode, в реакциях — номер.
 * Общий код для сервера и клиента; картинки рисует {@code client.os.EmojiArt}.
 */
public final class Emoji {
    public static final int COUNT = EmojiList.CODES.length, COLS = EmojiList.COLS, ROWS = EmojiList.ROWS, CATEGORIES = 5;
    private static final Map<Integer, Integer> BY_CODE = new HashMap<>();
    private static final int[][] BY_CATEGORY = new int[CATEGORIES][];
    private static final String[] TEXT = new String[COUNT];

    static {
        int[] n = new int[CATEGORIES];
        for (int i = 0; i < COUNT; i++) {
            BY_CODE.put(EmojiList.CODES[i], i);
            TEXT[i] = new String(Character.toChars(EmojiList.CODES[i]));
            n[EmojiList.CATS[i]]++;
        }
        for (int c = 0; c < CATEGORIES; c++) {
            BY_CATEGORY[c] = new int[n[c]];
            for (int i = 0, k = 0; i < COUNT; i++) if (EmojiList.CATS[i] == c) BY_CATEGORY[c][k++] = i;
        }
    }

    /** Номер эмодзи по коду символа или −1. */
    public static int index(int codePoint) {
        return codePoint < 0x2600 ? -1 : BY_CODE.getOrDefault(codePoint, -1);
    }

    /** Символ для вставки в текст. */
    public static String text(int index) {
        return TEXT[index];
    }

    /** Номера эмодзи раздела (не менять массив). */
    public static int[] category(int c) {
        return BY_CATEGORY[c];
    }

    public static boolean valid(int index) {
        return index >= 0 && index < COUNT;
    }

    /** Есть ли в строке наши эмодзи (быстро: обычный текст отсеивается по кодам). */
    public static boolean has(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) >= 0x2600 && index(s.codePointAt(i)) >= 0) return true;
        }
        return false;
    }

    /** Сообщение только из эмодзи (от 1 до max, пробелы не считаются) — их номера, иначе null. */
    public static int[] only(String s, int max) {
        int[] out = new int[max];
        int n = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == ' ') continue;
            int e = index(cp);
            if (e < 0 || n == max) return null;
            out[n++] = e;
        }
        return n == 0 ? null : java.util.Arrays.copyOf(out, n);
    }

    /** Невидимые спутники эмодзи (вариант начертания, цвет кожи, склейка): шрифт игры рисует их квадратами. */
    public static boolean junk(int cp) {
        return cp >= 0xFE00 && cp <= 0xFE0F || cp >= 0x1F3FB && cp <= 0x1F3FF || cp == 0x20E3 || cp >= 0xE0000 && cp <= 0xE01EF;
    }

    private Emoji() {}
}

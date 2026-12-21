package com.retrotech.client.os;

/**
 * Набор символов по одному char: эмодзи приходят двумя половинками (суррогатная пара). Половинка сама по себе —
 * не символ, поэтому первую придерживаем и отдаём вместе со второй.
 */
public final class CharPair {
    private char high;

    /** Готовый символ или null: ждём вторую половинку (или половинка пришла без пары). */
    public String accept(char c) {
        if (Character.isHighSurrogate(c)) {
            high = c;
            return null;
        }
        char h = high;
        high = 0;
        if (Character.isLowSurrogate(c)) return h != 0 ? new String(new char[] {h, c}) : null;
        return String.valueOf(c);
    }
}

package com.retrotech.client.os;

import com.retrotech.chat.Emoji;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

/**
 * Рисование эмодзи: крупные 16x16 — спрайты emoji.png, мелкие 9x9 внутри текста — глифы шрифта retrotech:emoji
 * (поэтому ширина, перенос и обрезка строк считаются сами). Всё рисует tools/gen_emoji.py.
 */
public final class EmojiArt {
    public static final int SIZE = 16;
    static final ResourceLocation TEX = OsDraw.tex("emoji");
    /** Белый цвет — «без окраски»: у глифов свои цвета, а цвет текста их бы затемнил. */
    private static final Style STYLE = Style.EMPTY.withFont(ResourceLocation.fromNamespaceAndPath("retrotech", "emoji"))
            .withColor(0xFFFFFF).withBold(false);

    /** Крупный эмодзи; каждый пиксель — scale x scale. */
    public static void big(GuiGraphics g, int index, int x, int y, int scale) {
        if (!Emoji.valid(index)) return;
        OsDraw.blit(g, TEX, x, y, SIZE * scale, SIZE * scale, index % Emoji.COLS * SIZE, index / Emoji.COLS * SIZE, SIZE, SIZE,
                Emoji.COLS * SIZE, Emoji.ROWS * SIZE);
    }

    /** Мелкий эмодзи в строке: y — как у текста. */
    public static void small(GuiGraphics g, int index, int x, int y) {
        if (Emoji.valid(index)) OsDraw.text(g, Emoji.text(index), x, y, Theme.WHITE);
    }

    /** Строка, где эмодзи — глифы нашего шрифта, а остальное оформлено style. */
    static Component component(String s, Style style) {
        MutableComponent out = Component.empty();
        int from = 0, i = 0;
        while (i < s.length()) {
            int cp = s.codePointAt(i), n = Character.charCount(cp);
            if (Emoji.index(cp) >= 0) {
                if (i > from) out.append(Component.literal(s.substring(from, i)).withStyle(style));
                out.append(Component.literal(s.substring(i, i + n)).withStyle(STYLE));
                from = i + n;
            }
            i += n;
        }
        if (from < s.length()) out.append(Component.literal(s.substring(from)).withStyle(style));
        return out;
    }

    private EmojiArt() {}
}

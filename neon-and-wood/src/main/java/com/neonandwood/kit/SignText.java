package com.neonandwood.kit;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.neonandwood.gen.SignSpecs;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Что записано в наборе вывесок: слово, стиль (block, marquee, neon), цвет (номер красителя, −1 — радуга), выравнивание.
 * Конструктор сам чистит данные — откуда бы они ни пришли (сеть, сохранение), в мир попадёт только допустимое.
 */
public record SignText(String text, String style, int color, boolean center) {
    public static final int MAX = 32;
    public static final int RAINBOW = -1;
    public static final List<String> STYLES = List.of("block", "marquee", "neon");
    public static final SignText DEFAULT = new SignText("CAFE", "neon", 6, true);

    public static final Codec<SignText> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("text").forGetter(SignText::text),
            Codec.STRING.fieldOf("style").forGetter(SignText::style),
            Codec.INT.fieldOf("color").forGetter(SignText::color),
            Codec.BOOL.fieldOf("center").forGetter(SignText::center)).apply(i, SignText::new));
    public static final StreamCodec<ByteBuf, SignText> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(256), SignText::text,
            ByteBufCodecs.stringUtf8(16), SignText::style,
            ByteBufCodecs.VAR_INT, SignText::color,
            ByteBufCodecs.BOOL, SignText::center,
            SignText::new);

    public SignText {
        text = normalize(text == null ? "" : text).strip();
        if (text.length() > MAX) text = text.substring(0, MAX).strip();
        if (!STYLES.contains(style)) style = "neon";
        color = Math.max(RAINBOW, Math.min(15, color));
    }

    /** Заглавные, только знаки набора и пробелы (без обрезки — для поля ввода). */
    public static String normalize(String s) {
        String up = s.toUpperCase(Locale.ROOT);
        StringBuilder b = new StringBuilder(up.length());
        for (int i = 0; i < up.length(); i++) {
            char c = up.charAt(i);
            if (c == ' ' || SignSpecs.CHARS.indexOf(c) >= 0) b.append(c);
        }
        return b.toString();
    }

    /** Сколько букв (без пробелов). */
    public int letters() {
        int n = 0;
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) != ' ') n++;
        return n;
    }
}

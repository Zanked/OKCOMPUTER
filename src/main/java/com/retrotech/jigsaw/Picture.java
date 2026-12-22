package com.retrotech.jigsaw;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Собранный пазл как вещь: какая картинка и как нарезана. */
public record Picture(String pic, String title, int size, long seed) {
    public static final Picture NONE = new Picture("b:city", "", 2, 1);

    public static final Codec<Picture> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("pic").forGetter(Picture::pic),
            Codec.STRING.optionalFieldOf("title", "").forGetter(Picture::title),
            Codec.INT.optionalFieldOf("size", 2).forGetter(Picture::size),
            Codec.LONG.optionalFieldOf("seed", 1L).forGetter(Picture::seed)).apply(i, Picture::new));

    public static final StreamCodec<ByteBuf, Picture> STREAM = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, Picture::pic,
            ByteBufCodecs.STRING_UTF8, Picture::title,
            ByteBufCodecs.VAR_INT, Picture::size,
            ByteBufCodecs.VAR_LONG, Picture::seed,
            Picture::new);

    /** Размер в допустимых пределах, ключ — настоящий (в предмет из команды можно записать что угодно). */
    public Picture safe() {
        return JigBoard.isPic(pic) ? size >= 0 && size < JigBoard.SIZES.length ? this : new Picture(pic, title, 2, seed) : NONE;
    }
}

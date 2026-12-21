package com.retrotech.games;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** Таблица рекордов на диске: пять лучших забегов, лучшие — первые. Не меняется — новый результат даёт новую таблицу. */
public record Scores(List<Entry> top) {
    public static final int KEEP = 5;
    public static final Scores EMPTY = new Scores(List.of());

    /** Забег: кто играл, сколько монет, до какой смены дошёл. */
    public record Entry(String name, int coins, int shift) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Entry::name),
                Codec.INT.fieldOf("coins").forGetter(Entry::coins),
                Codec.INT.fieldOf("shift").forGetter(Entry::shift)).apply(i, Entry::new));
        static final StreamCodec<ByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(64), Entry::name,
                ByteBufCodecs.VAR_INT, Entry::coins,
                ByteBufCodecs.VAR_INT, Entry::shift, Entry::new);
    }

    public static final Codec<Scores> CODEC = Entry.CODEC.listOf().xmap(Scores::new, Scores::top);
    public static final StreamCodec<ByteBuf, Scores> STREAM_CODEC = Entry.STREAM_CODEC.apply(ByteBufCodecs.list(KEEP)).map(Scores::new, Scores::top);

    public Scores {
        top = List.copyOf(top.size() > KEEP ? top.subList(0, KEEP) : top);
    }

    public static Scores of(ItemStack disc) {
        return disc.getOrDefault(RetroGames.SCORES.get(), EMPTY);
    }

    /** Таблица с ещё одним забегом; при равных монетах прежний результат выше. */
    public Scores with(Entry e) {
        List<Entry> l = new ArrayList<>(top);
        int at = 0;
        while (at < l.size() && l.get(at).coins() >= e.coins()) at++;
        l.add(at, e);
        return new Scores(l);
    }
}

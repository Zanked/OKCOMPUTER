package com.citycoins.bank;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Владелец карты: карта привязывается к игроку при активации в банкомате. */
public record CardData(UUID owner, String name) {
    public static final Codec<CardData> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("owner").forGetter(CardData::owner),
            Codec.STRING.fieldOf("name").forGetter(CardData::name)).apply(i, CardData::new));
    public static final StreamCodec<ByteBuf, CardData> STREAM = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, CardData::owner, ByteBufCodecs.STRING_UTF8, CardData::name, CardData::new);

    /** Четыре последние цифры «номера» — выводятся из владельца, чтобы у каждого были свои. */
    public int last4() {
        return 1000 + Math.floorMod(owner.hashCode(), 9000);
    }
}

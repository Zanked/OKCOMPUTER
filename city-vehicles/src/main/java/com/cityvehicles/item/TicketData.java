package com.cityvehicles.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * Что напечатано на билете. paid — цена в центах (0 — бесплатно), pay — чем платили (см. {@link com.cityvehicles.money.Money}),
 * чтобы вернуть ровно то же самое.
 */
public record TicketData(int from, int to, String fromName, String toName, int number, int color, long paid, int pay) {
    public static final Codec<TicketData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("from").forGetter(TicketData::from),
            Codec.INT.fieldOf("to").forGetter(TicketData::to),
            Codec.STRING.fieldOf("from_name").forGetter(TicketData::fromName),
            Codec.STRING.fieldOf("to_name").forGetter(TicketData::toName),
            Codec.INT.fieldOf("number").forGetter(TicketData::number),
            Codec.INT.fieldOf("color").forGetter(TicketData::color),
            Codec.LONG.optionalFieldOf("paid", 0L).forGetter(TicketData::paid),
            Codec.INT.optionalFieldOf("pay", 0).forGetter(TicketData::pay)).apply(i, TicketData::new));
    public static final StreamCodec<FriendlyByteBuf, TicketData> STREAM = StreamCodec.of((b, t) -> {
        b.writeVarInt(t.from); b.writeVarInt(t.to); b.writeUtf(t.fromName); b.writeUtf(t.toName); b.writeVarInt(t.number); b.writeVarInt(t.color); b.writeVarLong(t.paid); b.writeVarInt(t.pay);
    }, b -> new TicketData(b.readVarInt(), b.readVarInt(), b.readUtf(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readVarInt()));
}

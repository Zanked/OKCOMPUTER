package com.cinematicspawn;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Что выбрал игрок.
 *
 * @param style 0 — свет, 1 — город, 2 — по очереди
 * @param mask какие моменты включены
 * @param speed 0 — короче, 1 — обычно, 2 — длиннее
 * @param color 0 — сам подбирается, дальше номер цвета
 */
public record Prefs(int style, int mask, int speed, int color) implements CustomPacketPayload {
    public static final Type<Prefs> TYPE = new Type<>(CinematicSpawn.id("prefs"));
    public static final StreamCodec<FriendlyByteBuf, Prefs> CODEC = StreamCodec.of((b, v) -> {
        b.writeByte(v.style);
        b.writeByte(v.mask);
        b.writeByte(v.speed);
        b.writeByte(v.color);
    }, b -> new Prefs(b.readByte(), b.readByte(), b.readByte(), b.readByte()).fixed());
    public static final int[] COLORS = {0xFFD08A, 0xFFD08A, 0xFF9C86, 0xF2A8D0, 0xB9A4F4, 0x8FC4FF, 0x86E4CC, 0xC4E88A};
    public static final Prefs USUAL = new Prefs(2, 63, 1, 0);

    public Prefs fixed() { return new Prefs(Math.floorMod(style, 3), mask & 63, Math.floorMod(speed, 3), Math.floorMod(color, COLORS.length)); }
    public boolean on(Kind k) { return (mask & k.bit()) != 0; }
    public float rate() { return speed == 0 ? 1.35F : speed == 2 ? 0.78F : 1; }
    @Override public Type<Prefs> type() { return TYPE; }
}

package com.cinematicspawn;

import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * Одна сценка для одного игрока.
 *
 * @param in появляется или исчезает
 * @param at где это происходит
 * @param plan подробности для города: с какой стороны такси, куда выходит лифт
 * @param delay через сколько тактов начинается само появление (до этого камера летит)
 * @param rate во сколько раз быстрее обычного
 * @param first игрок в этом мире впервые
 */
public record Show(UUID who, int entity, Kind kind, Style style, boolean in, Vec3 at, float yaw, int plan, int color, int delay, float rate, boolean first) implements CustomPacketPayload {
    public static final Type<Show> TYPE = new Type<>(CinematicSpawn.id("show"));
    public static final StreamCodec<FriendlyByteBuf, Show> CODEC = StreamCodec.of((b, v) -> {
        b.writeUUID(v.who);
        b.writeVarInt(v.entity);
        b.writeByte(v.kind.ordinal());
        b.writeByte(v.style.ordinal());
        b.writeByte((v.in ? 1 : 0) | (v.first ? 2 : 0));
        b.writeVec3(v.at);
        b.writeFloat(v.yaw);
        b.writeVarInt(v.plan);
        b.writeInt(v.color);
        b.writeVarInt(v.delay);
        b.writeFloat(v.rate);
    }, b -> {
        UUID who = b.readUUID();
        int e = b.readVarInt();
        Kind k = Kind.of(b.readByte());
        Style s = Style.of(b.readByte());
        int f = b.readByte();
        return new Show(who, e, k, s, (f & 1) != 0, b.readVec3(), b.readFloat(), b.readVarInt(), b.readInt(), b.readVarInt(), b.readFloat(), (f & 2) != 0);
    });

    /** Сколько камера смотрит в небо на птиц, прежде чем пойти вниз, такты. Если мир ещё грузится, смотрит дольше. */
    public static final int SKY = 36;

    /** Пауза перед появлением: на входе в мир камера летит дольше. */
    public static int delay(Kind k, boolean first) {
        return switch (k) {
            case JOIN -> SKY + (first ? 78 : 54);
            case RESPAWN -> 14;
            case TELEPORT, PORTAL -> 22;
            default -> 0;
        };
    }

    @Override public Type<Show> type() { return TYPE; }
}

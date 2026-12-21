package com.retrotech.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Что «Чирик» передаёт по сети: беседы, сообщения, игроки. Общий код для сервера и клиента (без клиентских классов).
 * Все строки и списки читаются с ограничениями — чужой пакет не может раздуть память.
 */
public final class ChatData {
    public static final int GLOBAL = 0;
    /** Виды бесед. */
    public static final int K_GLOBAL = 0, K_DM = 1, K_GROUP = 2;
    /** Виды сообщений. */
    public static final int TEXT = 0, COORDS = 1, PARCEL = 2, VIDEO = 3, STICKER = 4, SYSTEM = 5;
    public static final int MAX_TEXT = 256, MAX_NAME = 24, MAX_MEMBERS = 16, STICKERS = 8, COLORS = 8;
    /** Реакция — номер эмодзи (первые шесть номеров — прежние реакции, старые миры читаются как раньше). */
    public static final int REACTIONS = Emoji.COUNT;
    /** Статус посылки, кроме статусов заказа: отменена отправителем. */
    public static final int PARCEL_CANCELLED = 9;

    /** Сообщение. ints/strs зависят от вида: координаты [x, y, z] + [измерение]; посылка [заказ, статус, кол-во…] + [предметы…];
     *  видео [секунда, длительность] + [id, название, канал]; стикер [номер]; системное — ключ перевода в text, аргументы в strs. */
    public record Msg(long id, UUID from, long time, int kind, String text, int[] ints, String[] strs, List<Reaction> reactions) {
        public void write(FriendlyByteBuf b) {
            b.writeVarLong(id);
            b.writeUUID(from);
            b.writeVarLong(time);
            b.writeVarInt(kind);
            b.writeUtf(text, 1024);
            b.writeVarInt(ints.length);
            for (int v : ints) b.writeVarInt(v);
            b.writeVarInt(strs.length);
            for (String s : strs) b.writeUtf(s, 512);
            b.writeVarInt(reactions.size());
            for (Reaction r : reactions) {
                b.writeUUID(r.who());
                b.writeVarInt(r.kind());
            }
        }

        public static Msg read(FriendlyByteBuf b) {
            long id = b.readVarLong();
            UUID from = b.readUUID();
            long time = b.readVarLong();
            int kind = b.readVarInt();
            String text = b.readUtf(1024);
            int n = Math.min(b.readVarInt(), 64);
            int[] ints = new int[n];
            for (int i = 0; i < n; i++) ints[i] = b.readVarInt();
            int m = Math.min(b.readVarInt(), 32);
            String[] strs = new String[m];
            for (int i = 0; i < m; i++) strs[i] = b.readUtf(512);
            int r = Math.min(b.readVarInt(), 64);
            List<Reaction> rs = new ArrayList<>(r);
            for (int i = 0; i < r; i++) rs.add(new Reaction(b.readUUID(), b.readVarInt()));
            return new Msg(id, from, time, kind, text, ints, strs, rs);
        }
    }

    public record Reaction(UUID who, int kind) {}

    /** Беседа в списке: участники, последнее сообщение, непрочитанные, до какого сообщения дочитали другие. */
    public record Conv(int id, int kind, String name, int color, List<UUID> members, int unread, Msg last, long readByOthers) {
        public void write(FriendlyByteBuf b) {
            b.writeVarInt(id);
            b.writeVarInt(kind);
            b.writeUtf(name, 64);
            b.writeVarInt(color);
            b.writeVarInt(members.size());
            for (UUID u : members) b.writeUUID(u);
            b.writeVarInt(unread);
            b.writeBoolean(last != null);
            if (last != null) last.write(b);
            b.writeVarLong(readByOthers);
        }

        public static Conv read(FriendlyByteBuf b) {
            int id = b.readVarInt(), kind = b.readVarInt();
            String name = b.readUtf(64);
            int color = b.readVarInt();
            int n = Math.min(b.readVarInt(), 64);
            List<UUID> members = new ArrayList<>(n);
            for (int i = 0; i < n; i++) members.add(b.readUUID());
            int unread = b.readVarInt();
            Msg last = b.readBoolean() ? Msg.read(b) : null;
            return new Conv(id, kind, name, color, members, unread, last, b.readVarLong());
        }
    }

    /** Игрок: имя, в сети ли, расстояние (-1 — другое измерение или не в сети) и сторона света (0 — север, по часовой, 8 шт.). */
    public record Person(UUID id, String name, boolean online, int distance, int dir) {
        public void write(FriendlyByteBuf b) {
            b.writeUUID(id);
            b.writeUtf(name, 32);
            b.writeBoolean(online);
            b.writeVarInt(distance + 1);
            b.writeVarInt(dir);
        }

        public static Person read(FriendlyByteBuf b) {
            return new Person(b.readUUID(), b.readUtf(32), b.readBoolean(), b.readVarInt() - 1, b.readVarInt());
        }
    }

    /**
     * Текст без кодов форматирования (§), управляющих и невидимых символов, без «половинок» эмодзи, без пробелов по краям,
     * не длиннее max.
     */
    public static String clean(String s, int max) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(Math.min(s.length(), max));
        for (int i = 0; i < s.length(); ) {
            int c = s.codePointAt(i), n = Character.charCount(c);
            i += n;
            if (c == '§' || c < ' ' || c == 127 || c >= 0x200B && c <= 0x200F || c >= 0x202A && c <= 0x202E || c == 0xFEFF) continue;
            if (c >= 0xD800 && c <= 0xDFFF || Emoji.junk(c)) continue;
            if (out.length() + n > max) break;
            out.appendCodePoint(c);
        }
        return out.toString().strip();
    }

    private ChatData() {}
}

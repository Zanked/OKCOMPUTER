package com.retrotech.client.chat;

import com.retrotech.api.OsGuests;
import com.retrotech.chat.ChatData;
import com.retrotech.chat.ChatData.Conv;
import com.retrotech.chat.ChatData.Msg;
import com.retrotech.chat.ChatData.Person;
import com.retrotech.chat.ChatNet;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * «Чирик» на клиенте: беседы и игроки (присылает сервер), подгруженные сообщения, кто печатает, кто прочитал.
 * Уведомления: в ОС — баннер, в игре — всплывающая карточка и звук.
 */
public final class ClientChat {
    /** Беседа на клиенте. */
    public static final class Room {
        public Conv conv;
        public final List<Msg> msgs = new ArrayList<>();
        public boolean loaded, more, loading;
        public int unread;
        public long readByOthers;
        public final Map<UUID, Long> typing = new HashMap<>();
        /** Растёт при любом изменении сообщений — интерфейс по нему сбрасывает свою раскладку. */
        public int version;
        public long lastAt;

        Room(Conv c) {
            conv = c;
        }

        public Msg last() {
            return !msgs.isEmpty() ? msgs.get(msgs.size() - 1) : conv.last();
        }
    }

    private static final Map<Integer, Room> rooms = new LinkedHashMap<>();
    private static final Map<UUID, Person> people = new LinkedHashMap<>();
    private static List<Room> ordered = List.of();
    private static boolean synced;
    private static long syncAskedAt;
    /** Беседа, открытая на экране (её не считаем непрочитанной и не уведомляем). */
    private static int viewing = Integer.MIN_VALUE;
    public static int listVersion;

    // ------------------------------------------------------------------ от сервера
    public static void sync(ChatNet.SyncP p) {
        Map<Integer, Room> keep = new HashMap<>(rooms);
        rooms.clear();
        for (Conv c : p.convs()) {
            Room r = keep.get(c.id());
            if (r == null) r = new Room(c);
            r.conv = c;
            r.unread = watching(c.id()) ? 0 : c.unread();
            r.readByOthers = Math.max(r.readByOthers, c.readByOthers());
            Msg last = r.last();
            r.lastAt = last != null ? last.time() : 0;
            rooms.put(c.id(), r);
        }
        people.clear();
        for (Person x : p.people()) people.put(x.id(), x);
        synced = true;
        guest(keep.get(OsGuests.ROOM));
        reorder();
    }

    /** Беседа с гостем аддона: её нет на сервере, поэтому кладём в список сами. */
    private static void guest(Room old) {
        var who = OsGuests.chatter();
        List<Msg> all = who == null ? List.of() : who.history();
        if (all.isEmpty()) {
            rooms.remove(OsGuests.ROOM);
            return;
        }
        Msg last = all.get(all.size() - 1);
        Room r = old != null ? old : new Room(new Conv(OsGuests.ROOM, ChatData.K_DM, "", 0, List.of(me(), who.id()), 0, last, 0));
        r.conv = withLast(r.conv, last);
        r.msgs.clear();
        r.msgs.addAll(all);
        r.loaded = true;
        r.readByOthers = Long.MAX_VALUE;
        r.lastAt = last.time();
        r.version++;
        rooms.put(OsGuests.ROOM, r);
    }

    /** Гость аддона вошёл, вышел или его переписка поменялась целиком; unread — сколько в ней новых. */
    public static void guestChanged(int unread) {
        guest(rooms.get(OsGuests.ROOM));
        Room r = rooms.get(OsGuests.ROOM);
        if (r != null) r.unread = unread;
        reorder();
    }

    /** Новое сообщение в беседе с гостем (от него или от игрока): счётчик, уведомление и звук — как у всех. */
    public static void guestSays(Msg m) {
        Room r = rooms.get(OsGuests.ROOM);
        if (r == null) {
            guest(null);
            r = rooms.get(OsGuests.ROOM);
            if (r == null) return;
            r.msgs.removeIf(x -> x.id() >= m.id());
            r.conv = new Conv(OsGuests.ROOM, ChatData.K_DM, "", 0, r.conv.members(), 0, r.msgs.isEmpty() ? null : r.msgs.get(r.msgs.size() - 1), 0);
        }
        push(new ChatNet.PushP(OsGuests.ROOM, m));
    }

    public static void page(ChatNet.PageP p) {
        Room r = rooms.get(p.conv());
        if (r == null) return;
        r.loading = false;
        if (p.fresh()) {
            // самые новые: заменяем, но не теряем то, что пришло пушами после запроса
            List<Msg> pushed = new ArrayList<>();
            long newest = p.msgs().isEmpty() ? 0 : p.msgs().get(p.msgs().size() - 1).id();
            for (Msg m : r.msgs) if (m.id() > newest) pushed.add(m);
            r.msgs.clear();
            r.msgs.addAll(p.msgs());
            r.msgs.addAll(pushed);
            r.loaded = true;
        } else {
            List<Msg> older = new ArrayList<>();
            long first = r.msgs.isEmpty() ? Long.MAX_VALUE : r.msgs.get(0).id();
            for (Msg m : p.msgs()) if (m.id() < first) older.add(m);
            r.msgs.addAll(0, older);
        }
        r.more = p.more();
        r.version++;
    }

    public static void push(ChatNet.PushP p) {
        Room r = rooms.get(p.conv());
        if (r == null) {                 // новая беседа (нас добавили в группу или первое личное) — список придёт следом
            askSync();
            return;
        }
        Msg m = p.msg();
        boolean updated = false;
        for (int i = r.msgs.size() - 1; i >= 0; i--) {
            if (r.msgs.get(i).id() == m.id()) {
                r.msgs.set(i, m);
                updated = true;
                break;
            }
        }
        Msg known = r.last();
        if (!updated && known != null && m.id() <= known.id()) {      // реакция на давнее, ещё не загруженное — не новое сообщение
            updated = true;
        }
        if (r.conv.last() != null && r.conv.last().id() == m.id()) r.conv = withLast(r.conv, m);
        if (!updated) {
            if (r.loaded && (r.msgs.isEmpty() || m.id() > r.msgs.get(r.msgs.size() - 1).id())) r.msgs.add(m);
            r.conv = withLast(r.conv, m);
            r.lastAt = m.time();
            r.typing.remove(m.from());
            boolean mine = m.from().equals(me());
            if (!mine && m.kind() != ChatData.SYSTEM) {
                if (watching(p.conv())) markRead(r);
                else {
                    r.unread++;
                    notifyNew(r, m);
                }
            }
            reorder();
        }
        r.version++;
    }

    private static Conv withLast(Conv c, Msg m) {
        return new Conv(c.id(), c.kind(), c.name(), c.color(), c.members(), c.unread(), m, c.readByOthers());
    }

    public static void event(ChatNet.EventP e) {
        Room r = rooms.get(e.conv());
        if (r == null) return;
        if (e.kind() == ChatNet.EventP.TYPING) r.typing.put(e.who(), System.currentTimeMillis());
        else if (e.kind() == ChatNet.EventP.READ) r.readByOthers = Math.max(r.readByOthers, e.arg());
        r.version++;
    }

    private static void reorder() {
        List<Room> l = new ArrayList<>(rooms.values());
        l.sort((a, b) -> {
            if (a.conv.kind() == ChatData.K_GLOBAL && a.lastAt == 0) return 1;      // пустой общий чат — в конец
            if (b.conv.kind() == ChatData.K_GLOBAL && b.lastAt == 0) return -1;
            return Long.compare(b.lastAt, a.lastAt);
        });
        ordered = List.copyOf(l);
        listVersion++;
    }

    // ------------------------------------------------------------------ для интерфейса
    public static boolean synced() {
        return synced;
    }

    public static List<Room> rooms() {
        return ordered;
    }

    public static Room room(int id) {
        return rooms.get(id);
    }

    public static Person person(UUID id) {
        var who = OsGuests.chatter();
        if (who != null && who.id().equals(id)) return new Person(id, who.name(), who.online(), -1, 0);
        return people.get(id);
    }

    public static List<Person> people() {
        return List.copyOf(people.values());
    }

    public static UUID me() {
        var p = Minecraft.getInstance().player;
        return p != null ? p.getUUID() : new UUID(0, 0);
    }

    public static String name(UUID id) {
        Person p = person(id);
        if (p != null) return p.name();
        if (id.equals(me()) && Minecraft.getInstance().player != null) return Minecraft.getInstance().player.getGameProfile().getName();
        return "?";
    }

    /** Личная беседа с игроком, если уже есть. */
    public static Room dmWith(UUID other) {
        for (Room r : rooms.values()) {
            if (r.conv.kind() == ChatData.K_DM && r.conv.members().contains(other)) return r;
        }
        return null;
    }

    /** Собеседник в личной беседе. */
    public static UUID partner(Room r) {
        for (UUID u : r.conv.members()) if (!u.equals(me())) return u;
        return me();
    }

    public static int unreadTotal() {
        int n = 0;
        for (Room r : rooms.values()) n += r.unread;
        return n;
    }

    /** Кто сейчас печатает в беседе (за последние 4 секунды). */
    public static List<UUID> typing(Room r) {
        long now = System.currentTimeMillis();
        List<UUID> out = new ArrayList<>();
        r.typing.entrySet().removeIf(e -> now - e.getValue() > 4000);
        out.addAll(r.typing.keySet());
        if (r.conv.id() == OsGuests.ROOM && OsGuests.chatter() != null && OsGuests.chatter().typing()) out.add(OsGuests.chatter().id());
        return out;
    }

    // ------------------------------------------------------------------ запросы
    public static void askSync() {
        long now = System.currentTimeMillis();
        if (now - syncAskedAt < 400) return;
        syncAskedAt = now;
        send(new ChatNet.OpP(ChatNet.OpP.SYNC, 0, 0, 0));
    }

    /** Открыли беседу на экране (или закрыли: id = MIN_VALUE). */
    public static void view(int id) {
        viewing = id;
        Room r = rooms.get(id);
        if (r == null) return;
        if (!r.loaded && !r.loading) {
            r.loading = true;
            send(new ChatNet.OpP(ChatNet.OpP.HISTORY, id, 0, 0));
        }
        markRead(r);
    }

    public static int viewing() {
        return viewing;
    }

    private static long seenAt;

    /** Окно с беседой нарисовано в этом кадре (свёрнутое или закрытое окно не считается). */
    public static void shown() {
        seenAt = System.nanoTime();
    }

    private static boolean watching(int conv) {
        return conv == viewing && System.nanoTime() - seenAt < 400_000_000L && (Minecraft.getInstance().screen instanceof OsScreen || Minecraft.getInstance().screen instanceof com.retrotech.client.phone.PhoneScreen);
    }

    public static void loadOlder(Room r) {
        if (r.loading || !r.more || r.msgs.isEmpty()) return;
        r.loading = true;
        send(new ChatNet.OpP(ChatNet.OpP.HISTORY, r.conv.id(), r.msgs.get(0).id(), 0));
    }

    private static void markRead(Room r) {
        Msg last = r.last();
        boolean had = r.unread > 0;
        r.unread = 0;
        if (last != null && (had || r.loaded)) send(new ChatNet.OpP(ChatNet.OpP.READ, r.conv.id(), last.id(), 0));
        if (had) listVersion++;
    }

    public static void typing(int conv) {
        send(new ChatNet.OpP(ChatNet.OpP.TYPING, conv, 0, 0));
    }

    public static void react(int conv, long msg, int kind) {
        send(new ChatNet.OpP(ChatNet.OpP.REACT, conv, msg, kind));
    }

    public static void leave(int conv) {
        send(new ChatNet.OpP(ChatNet.OpP.LEAVE, conv, 0, 0));
    }

    public static void cancelParcel(int conv, long msg) {
        send(new ChatNet.OpP(ChatNet.OpP.CANCEL_PARCEL, conv, msg, 0));
    }

    /** Когда ушли последние сообщения: сервер берёт не больше 6 за 4 секунды, лишние молча пропадали бы. */
    private static final long[] sentAt = new long[6];

    /** Сообщение в беседу conv, а если её ещё нет — в личку игроку to. false — слишком часто, не отправлено. */
    public static boolean sendMsg(int conv, UUID to, int kind, String text, List<Integer> ints, List<String> strs) {
        long now = System.currentTimeMillis();
        if (now - sentAt[0] < 4300) return false;
        System.arraycopy(sentAt, 1, sentAt, 0, sentAt.length - 1);
        sentAt[sentAt.length - 1] = now;
        send(new ChatNet.SendP(conv, to, kind, ChatData.clean(text, ChatData.MAX_TEXT), ints, strs));
        return true;
    }

    public static void group(int op, int conv, String name, int color, List<UUID> members) {
        send(new ChatNet.GroupP(op, conv, ChatData.clean(name, ChatData.MAX_NAME), color, members));
    }

    public static void parcel(int conv, UUID to, List<Integer> slots) {
        send(new ChatNet.ParcelP(conv, to, slots));
    }

    /** Всё, что относится к беседе с гостем аддона, до сервера не доходит. */
    private static boolean guestOp(net.minecraft.network.protocol.common.custom.CustomPacketPayload p) {
        var who = OsGuests.chatter();
        switch (p) {
            case ChatNet.OpP o when o.conv() == OsGuests.ROOM && o.op() != ChatNet.OpP.SYNC -> {
                if (who != null && o.op() == ChatNet.OpP.READ) who.read();
                else if (who != null && o.op() == ChatNet.OpP.REACT) who.react(o.a(), o.b());
            }
            case ChatNet.SendP s when s.conv() == OsGuests.ROOM || who != null && who.id().equals(s.to()) -> {
                if (who != null) who.said(s.kind(), s.text(), s.ints().stream().mapToInt(Integer::intValue).toArray(), s.strs().toArray(new String[0]));
            }
            case ChatNet.ParcelP c when c.conv() == OsGuests.ROOM || who != null && who.id().equals(c.to()) -> {}      // посылку везти некуда: вещи остаются у игрока
            default -> {
                return false;
            }
        }
        return true;
    }

    private static void send(net.minecraft.network.protocol.common.custom.CustomPacketPayload p) {
        if (guestOp(p)) return;
        if (Minecraft.getInstance().getConnection() != null) PacketDistributor.sendToServer(p);
    }

    /** Вышли из мира — всё забываем. */
    public static void reset() {
        rooms.clear();
        people.clear();
        ordered = List.of();
        synced = false;
        viewing = Integer.MIN_VALUE;
        listVersion++;
    }

    // ------------------------------------------------------------------ уведомления
    public static String title(Room r) {
        return switch (r.conv.kind()) {
            case ChatData.K_GLOBAL -> OsDraw.tr("os.retrotech.chat.global");
            case ChatData.K_DM -> name(partner(r));
            default -> r.conv.name();
        };
    }

    /** Короткий текст сообщения для списка и уведомлений. */
    public static String preview(Msg m) {
        if (m == null) return "";
        return switch (m.kind()) {
            case ChatData.TEXT -> m.text();
            case ChatData.COORDS -> OsDraw.tr("os.retrotech.chat.p.coords") + (m.text().isEmpty() ? "" : ": " + m.text());
            case ChatData.PARCEL -> OsDraw.tr("os.retrotech.chat.p.parcel");
            case ChatData.VIDEO -> OsDraw.tr("os.retrotech.chat.p.video") + (m.strs().length > 1 ? ": " + m.strs()[1] : "");
            case ChatData.STICKER -> OsDraw.tr("os.retrotech.chat.p.sticker");
            case ChatData.SYSTEM -> system(m);
            default -> "";
        };
    }

    public static String system(Msg m) {
        Object[] args = m.strs();
        return OsDraw.tr("os.retrotech.chat.sys." + m.text(), args);
    }

    private static void notifyNew(Room r, Msg m) {
        Minecraft mc = Minecraft.getInstance();
        String who = name(m.from());
        String title = r.conv.kind() == ChatData.K_DM ? who : title(r);
        String body = r.conv.kind() == ChatData.K_DM ? preview(m) : who + ": " + preview(m);
        boolean global = r.conv.kind() == ChatData.K_GLOBAL;
        if (mc.screen instanceof OsScreen os) {
            os.notifyChat(r.conv.id(), title, body);
        } else if (!global && mc.player != null) {
            mc.getToasts().addToast(new ChatToast(m.from(), title, body));
            com.retrotech.client.os.Notifs.PHONE.add(com.retrotech.client.os.gen.OsAtlas.APP_MSGS, OsDraw.tr("os.retrotech.phone.app.msgs"), title, body, null);
        } else return;
        if (r.conv.id() == OsGuests.ROOM && OsGuests.chatter() != null) {
            OsGuests.chatter().chime();
            return;
        }
        if (!global || mc.screen instanceof OsScreen) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), global ? 1.5F : 1.9F, global ? 0.25F : 0.45F));
        }
    }

    private ClientChat() {}
}

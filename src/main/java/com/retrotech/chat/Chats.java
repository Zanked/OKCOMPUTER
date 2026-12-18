package com.retrotech.chat;

import com.retrotech.chat.ChatData.Conv;
import com.retrotech.chat.ChatData.Msg;
import com.retrotech.chat.ChatData.Person;
import com.retrotech.chat.ChatData.Reaction;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Все беседы «Чирика» на сервере (хранятся вместе с миром): общий чат сервера, личные и группы. Сообщения
 * проверяются и рассылаются здесь; клиент только показывает. В каждой беседе хранится до {@link #KEEP} последних.
 */
public final class Chats extends SavedData {
    private static final String NAME = "retrotech_chats";
    static final int KEEP = 300, PAGE = 40, MAX_GROUPS = 20;

    static final class Conversation {
        int id, kind, color;
        String name = "";
        UUID owner;
        final LinkedHashSet<UUID> members = new LinkedHashSet<>();
        final ArrayDeque<Msg> msgs = new ArrayDeque<>();
        final Map<UUID, Long> read = new HashMap<>();
        long lastAt;

        boolean has(UUID u) {
            return kind == ChatData.K_GLOBAL || members.contains(u);
        }
    }

    private final Map<Integer, Conversation> convs = new LinkedHashMap<>();
    private final Map<UUID, String> names = new HashMap<>();
    private int nextConv = 1;
    private long nextMsg = 1;
    /** Защита от флуда: когда игрок может писать снова (не сохраняется). */
    private final Map<UUID, long[]> rate = new HashMap<>();
    private final Map<UUID, Long> typingAt = new HashMap<>();

    public static Chats get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Chats::new, Chats::load, null), NAME);
    }

    private Chats() {
        Conversation g = new Conversation();
        g.id = ChatData.GLOBAL;
        g.kind = ChatData.K_GLOBAL;
        convs.put(g.id, g);
    }

    // ------------------------------------------------------------------ сохранение
    private static Chats load(CompoundTag tag, HolderLookup.Provider registries) {
        Chats c = new Chats();
        c.nextConv = Math.max(1, tag.getInt("NextConv"));
        c.nextMsg = Math.max(1, tag.getLong("NextMsg"));
        CompoundTag n = tag.getCompound("Names");
        for (String k : n.getAllKeys()) {
            try {
                c.names.put(UUID.fromString(k), n.getString(k));
            } catch (IllegalArgumentException ignored) {
                // повреждённая запись — пропускаем
            }
        }
        ListTag list = tag.getList("Convs", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            Conversation cv = t.getInt("Id") == ChatData.GLOBAL ? c.convs.get(ChatData.GLOBAL) : new Conversation();
            cv.id = t.getInt("Id");
            cv.kind = t.getInt("Kind");
            cv.name = t.getString("Name");
            cv.color = t.getInt("Color");
            if (t.hasUUID("Owner")) cv.owner = t.getUUID("Owner");
            cv.lastAt = t.getLong("LastAt");
            ListTag mem = t.getList("Members", Tag.TAG_INT_ARRAY);
            for (int k = 0; k < mem.size(); k++) cv.members.add(net.minecraft.core.UUIDUtil.uuidFromIntArray(mem.getIntArray(k)));
            CompoundTag rd = t.getCompound("Read");
            for (String k : rd.getAllKeys()) {
                try {
                    cv.read.put(UUID.fromString(k), rd.getLong(k));
                } catch (IllegalArgumentException ignored) {
                }
            }
            ListTag ms = t.getList("Msgs", Tag.TAG_COMPOUND);
            for (int k = 0; k < ms.size(); k++) cv.msgs.add(loadMsg(ms.getCompound(k)));
            c.convs.put(cv.id, cv);
        }
        return c;
    }

    private static Msg loadMsg(CompoundTag t) {
        ListTag s = t.getList("S", Tag.TAG_STRING);
        String[] strs = new String[s.size()];
        for (int i = 0; i < strs.length; i++) strs[i] = s.getString(i);
        List<Reaction> rs = new ArrayList<>();
        ListTag r = t.getList("R", Tag.TAG_COMPOUND);
        for (int i = 0; i < r.size(); i++) rs.add(new Reaction(r.getCompound(i).getUUID("W"), r.getCompound(i).getInt("K")));
        return new Msg(t.getLong("Id"), t.getUUID("From"), t.getLong("Time"), t.getInt("Kind"), t.getString("Text"), t.getIntArray("I"), strs, rs);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("NextConv", nextConv);
        tag.putLong("NextMsg", nextMsg);
        CompoundTag n = new CompoundTag();
        names.forEach((k, v) -> n.putString(k.toString(), v));
        tag.put("Names", n);
        ListTag list = new ListTag();
        for (Conversation cv : convs.values()) {
            CompoundTag t = new CompoundTag();
            t.putInt("Id", cv.id);
            t.putInt("Kind", cv.kind);
            t.putString("Name", cv.name);
            t.putInt("Color", cv.color);
            if (cv.owner != null) t.putUUID("Owner", cv.owner);
            t.putLong("LastAt", cv.lastAt);
            ListTag mem = new ListTag();
            for (UUID u : cv.members) mem.add(net.minecraft.nbt.NbtUtils.createUUID(u));
            t.put("Members", mem);
            CompoundTag rd = new CompoundTag();
            cv.read.forEach((k, v) -> rd.putLong(k.toString(), v));
            t.put("Read", rd);
            ListTag ms = new ListTag();
            for (Msg m : cv.msgs) {
                CompoundTag mt = new CompoundTag();
                mt.putLong("Id", m.id());
                mt.putUUID("From", m.from());
                mt.putLong("Time", m.time());
                mt.putInt("Kind", m.kind());
                mt.putString("Text", m.text());
                mt.putIntArray("I", m.ints());
                ListTag s = new ListTag();
                for (String x : m.strs()) s.add(StringTag.valueOf(x));
                mt.put("S", s);
                ListTag r = new ListTag();
                for (Reaction re : m.reactions()) {
                    CompoundTag rt = new CompoundTag();
                    rt.putUUID("W", re.who());
                    rt.putInt("K", re.kind());
                    r.add(rt);
                }
                mt.put("R", r);
                ms.add(mt);
            }
            t.put("Msgs", ms);
            list.add(t);
        }
        tag.put("Convs", list);
        return tag;
    }

    // ------------------------------------------------------------------ игроки
    public void seen(ServerPlayer p) {
        String n = p.getGameProfile().getName();
        if (!n.equals(names.get(p.getUUID()))) {
            names.put(p.getUUID(), n);
            setDirty();
        }
    }

    public String name(UUID u) {
        return names.getOrDefault(u, "?");
    }

    /** Игрок уже заходил на сервер (есть имя). */
    public boolean known(UUID u) {
        return u != null && names.containsKey(u);
    }

    /** Игрок по имени без учёта регистра (или null). */
    public UUID byName(String name) {
        if (name == null) return null;
        for (Map.Entry<UUID, String> e : names.entrySet()) if (e.getValue().equalsIgnoreCase(name.strip())) return e.getKey();
        return null;
    }

    // ------------------------------------------------------------------ рассылка
    private static List<ServerPlayer> online(MinecraftServer s, Conversation cv) {
        if (cv.kind == ChatData.K_GLOBAL) return s.getPlayerList().getPlayers();
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID u : cv.members) {
            ServerPlayer p = s.getPlayerList().getPlayer(u);
            if (p != null) out.add(p);
        }
        return out;
    }

    private int unread(Conversation cv, UUID u) {
        long r = cv.read.getOrDefault(u, 0L);
        int n = 0;
        Iterator<Msg> it = cv.msgs.descendingIterator();
        while (it.hasNext()) {
            Msg m = it.next();
            if (m.id() <= r) break;
            if (!m.from().equals(u) && m.kind() != ChatData.SYSTEM) n++;
        }
        return n;
    }

    private long readByOthers(Conversation cv, UUID u) {
        long best = 0;
        for (Map.Entry<UUID, Long> e : cv.read.entrySet()) if (!e.getKey().equals(u)) best = Math.max(best, e.getValue());
        return best;
    }

    private Conv view(Conversation cv, UUID viewer) {
        List<UUID> members = cv.kind == ChatData.K_GLOBAL ? List.of() : List.copyOf(cv.members);
        return new Conv(cv.id, cv.kind, cv.name, cv.color, members, unread(cv, viewer), cv.msgs.peekLast(), readByOthers(cv, viewer));
    }

    /** Список бесед и игроков — при входе, при открытии приложения и раз в несколько секунд, пока оно открыто. */
    public void sync(ServerPlayer p) {
        seen(p);
        List<Conv> list = new ArrayList<>();
        for (Conversation cv : convs.values()) if (cv.has(p.getUUID())) list.add(view(cv, p.getUUID()));
        list.sort((a, b) -> Long.compare(lastAt(b), lastAt(a)));
        Set<UUID> people = new LinkedHashSet<>();
        for (ServerPlayer o : p.server.getPlayerList().getPlayers()) people.add(o.getUUID());
        for (Conv c : list) people.addAll(c.members());
        List<Person> ps = new ArrayList<>();
        for (UUID u : people) {
            if (ps.size() >= 200) break;
            ServerPlayer o = p.server.getPlayerList().getPlayer(u);
            int dist = -1, dir = 0;
            if (o != null && o != p && o.level() == p.level()) {
                double dx = o.getX() - p.getX(), dz = o.getZ() - p.getZ();
                dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
                if (dist > 100) dist = dist / 10 * 10;                      // вдали — примерно
                double ang = Math.toDegrees(Math.atan2(dx, -dz));            // 0 — север (−Z), по часовой
                dir = (int) Math.floorMod(Math.round(ang / 45.0), 8);
            }
            ps.add(new Person(u, o != null ? o.getGameProfile().getName() : name(u), o != null, dist, dir));
        }
        PacketDistributor.sendToPlayer(p, new ChatNet.SyncP(list, ps));
    }

    private long lastAt(Conv c) {
        Conversation cv = convs.get(c.id());
        return cv != null ? cv.lastAt : 0;
    }

    private void syncMembers(MinecraftServer s, Conversation cv) {
        for (ServerPlayer p : online(s, cv)) sync(p);
    }

    public void history(ServerPlayer p, int conv, long before) {
        Conversation cv = convs.get(conv);
        if (cv == null || !cv.has(p.getUUID())) return;
        List<Msg> page = new ArrayList<>();
        Iterator<Msg> it = cv.msgs.descendingIterator();
        boolean more = false;
        while (it.hasNext()) {
            Msg m = it.next();
            if (before > 0 && m.id() >= before) continue;
            if (page.size() >= PAGE) {
                more = true;
                break;
            }
            page.add(0, m);
        }
        PacketDistributor.sendToPlayer(p, new ChatNet.PageP(conv, page, more, before <= 0));
    }

    // ------------------------------------------------------------------ сообщения
    /** Не чаще 6 сообщений за 4 секунды. */
    private boolean allowed(ServerPlayer p) {
        long now = System.currentTimeMillis();
        long[] w = rate.computeIfAbsent(p.getUUID(), k -> new long[6]);
        long oldest = w[0];
        if (now - oldest < 4000) return false;
        System.arraycopy(w, 1, w, 0, w.length - 1);
        w[w.length - 1] = now;
        return true;
    }

    /** Личная беседа двух игроков (создаётся при первом сообщении). */
    private Conversation dm(UUID a, UUID b) {
        for (Conversation cv : convs.values()) {
            if (cv.kind == ChatData.K_DM && cv.members.size() == 2 && cv.members.contains(a) && cv.members.contains(b)) return cv;
        }
        Conversation cv = new Conversation();
        cv.id = nextConv++;
        cv.kind = ChatData.K_DM;
        cv.members.add(a);
        cv.members.add(b);
        convs.put(cv.id, cv);
        setDirty();
        return cv;
    }

    /** Беседа, куда пишет игрок: по номеру, а если номера ещё нет (первое личное сообщение) — по получателю. */
    Conversation target(ServerPlayer p, int conv, UUID to) {
        if (conv >= 0) {
            Conversation cv = convs.get(conv);
            return cv != null && cv.has(p.getUUID()) ? cv : null;
        }
        if (to == null || to.equals(p.getUUID()) || !names.containsKey(to) && p.server.getPlayerList().getPlayer(to) == null) return null;
        Conversation cv = dm(p.getUUID(), to);
        syncMembers(p.server, cv);
        return cv;
    }

    public void send(ServerPlayer p, int conv, UUID to, int kind, String text, int[] ints, String[] strs) {
        if (!allowed(p)) return;
        Conversation cv = target(p, conv, to);
        if (cv == null) return;
        Msg m = switch (kind) {
            case ChatData.TEXT -> {
                String t = ChatData.clean(text, ChatData.MAX_TEXT);
                yield t.isEmpty() ? null : msg(p.getUUID(), ChatData.TEXT, t, new int[0], new String[0]);
            }
            case ChatData.COORDS -> {                 // координаты берём настоящие, не из пакета
                String label = ChatData.clean(text, ChatData.MAX_NAME);
                yield msg(p.getUUID(), ChatData.COORDS, label, new int[] {p.getBlockX(), p.getBlockY(), p.getBlockZ()},
                        new String[] {p.level().dimension().location().toString()});
            }
            case ChatData.VIDEO -> {
                if (strs.length < 3 || ints.length < 2) yield null;
                String id = ChatData.clean(strs[0], 11);
                if (!id.matches("[A-Za-z0-9_-]{11}")) yield null;
                yield msg(p.getUUID(), ChatData.VIDEO, "", new int[] {Math.max(0, ints[0]), Math.max(0, ints[1])},
                        new String[] {id, ChatData.clean(strs[1], 100), ChatData.clean(strs[2], 40)});
            }
            case ChatData.STICKER -> ints.length > 0 && ints[0] >= 0 && ints[0] < ChatData.STICKERS
                    ? msg(p.getUUID(), ChatData.STICKER, "", new int[] {ints[0]}, new String[0]) : null;
            default -> null;
        };
        if (m == null) return;
        post(p.server, cv, m);
        cv.read.put(p.getUUID(), m.id());
    }

    Msg msg(UUID from, int kind, String text, int[] ints, String[] strs) {
        return new Msg(nextMsg++, from, System.currentTimeMillis(), kind, text, ints, strs, List.of());
    }

    void post(MinecraftServer s, Conversation cv, Msg m) {
        cv.msgs.addLast(m);
        while (cv.msgs.size() > KEEP) cv.msgs.removeFirst();
        cv.lastAt = m.time();
        setDirty();
        ChatNet.PushP push = new ChatNet.PushP(cv.id, m);
        for (ServerPlayer o : online(s, cv)) PacketDistributor.sendToPlayer(o, push);
    }

    private void system(MinecraftServer s, Conversation cv, UUID who, String key, String... args) {
        post(s, cv, msg(who, ChatData.SYSTEM, key, new int[0], args));
    }

    /** Сообщение изменилось (реакция, статус посылки) — разослать новую версию. */
    private void replace(MinecraftServer s, Conversation cv, Msg old, Msg now) {
        List<Msg> copy = new ArrayList<>(cv.msgs);
        int i = copy.indexOf(old);
        if (i < 0) return;
        copy.set(i, now);
        cv.msgs.clear();
        cv.msgs.addAll(copy);
        setDirty();
        ChatNet.PushP push = new ChatNet.PushP(cv.id, now);
        for (ServerPlayer o : online(s, cv)) PacketDistributor.sendToPlayer(o, push);
    }

    private static Msg find(Conversation cv, long id) {
        for (Msg m : cv.msgs) if (m.id() == id) return m;
        return null;
    }

    public void read(ServerPlayer p, int conv, long id) {
        Conversation cv = convs.get(conv);
        if (cv == null || !cv.has(p.getUUID())) return;
        Msg last = cv.msgs.peekLast();
        if (last == null) return;
        id = Math.min(id, last.id());
        if (id <= cv.read.getOrDefault(p.getUUID(), 0L)) return;
        cv.read.put(p.getUUID(), id);
        setDirty();
        if (cv.kind == ChatData.K_GLOBAL) return;               // «прочитано» в общем чате не показываем
        ChatNet.EventP e = new ChatNet.EventP(cv.id, ChatNet.EventP.READ, p.getUUID(), id);
        for (ServerPlayer o : online(p.server, cv)) if (o != p) PacketDistributor.sendToPlayer(o, e);
    }

    public void typing(ServerPlayer p, int conv) {
        Conversation cv = convs.get(conv);
        if (cv == null || !cv.has(p.getUUID())) return;
        long now = System.currentTimeMillis();
        Long was = typingAt.get(p.getUUID());
        if (was != null && now - was < 1500) return;
        typingAt.put(p.getUUID(), now);
        ChatNet.EventP e = new ChatNet.EventP(cv.id, ChatNet.EventP.TYPING, p.getUUID(), 0);
        for (ServerPlayer o : online(p.server, cv)) if (o != p) PacketDistributor.sendToPlayer(o, e);
    }

    /** Реакция: та же ещё раз — снять, другая — заменить. */
    public void react(ServerPlayer p, int conv, long id, int kind) {
        Conversation cv = convs.get(conv);
        if (cv == null || !cv.has(p.getUUID()) || kind < 0 || kind >= ChatData.REACTIONS) return;
        Msg m = find(cv, id);
        if (m == null || m.kind() == ChatData.SYSTEM) return;
        List<Reaction> rs = new ArrayList<>();
        boolean had = false;
        for (Reaction r : m.reactions()) {
            if (r.who().equals(p.getUUID())) had = r.kind() == kind;
            else rs.add(r);
        }
        if (!had) rs.add(new Reaction(p.getUUID(), kind));
        if (rs.size() > 32) return;
        replace(p.server, cv, m, new Msg(m.id(), m.from(), m.time(), m.kind(), m.text(), m.ints(), m.strs(), List.copyOf(rs)));
    }

    // ------------------------------------------------------------------ группы
    public void createGroup(ServerPlayer p, String name, int color, List<UUID> members) {
        String n = ChatData.clean(name, ChatData.MAX_NAME);
        if (n.isEmpty() || !allowed(p)) return;
        int mine = 0;
        for (Conversation cv : convs.values()) if (cv.kind == ChatData.K_GROUP && p.getUUID().equals(cv.owner)) mine++;
        if (mine >= MAX_GROUPS) return;
        Conversation cv = new Conversation();
        cv.id = nextConv++;
        cv.kind = ChatData.K_GROUP;
        cv.name = n;
        cv.color = Math.floorMod(color, ChatData.COLORS);
        cv.owner = p.getUUID();
        cv.members.add(p.getUUID());
        for (UUID u : members) {
            if (cv.members.size() >= ChatData.MAX_MEMBERS) break;
            if (names.containsKey(u) || p.server.getPlayerList().getPlayer(u) != null) cv.members.add(u);
        }
        convs.put(cv.id, cv);
        setDirty();
        system(p.server, cv, p.getUUID(), "created", name(p.getUUID()), n);
        syncMembers(p.server, cv);
    }

    public void editGroup(ServerPlayer p, int conv, String name, int color) {
        Conversation cv = convs.get(conv);
        if (cv == null || cv.kind != ChatData.K_GROUP || !cv.has(p.getUUID())) return;
        String n = ChatData.clean(name, ChatData.MAX_NAME);
        if (n.isEmpty()) return;
        boolean renamed = !n.equals(cv.name);
        cv.name = n;
        cv.color = Math.floorMod(color, ChatData.COLORS);
        setDirty();
        if (renamed) system(p.server, cv, p.getUUID(), "renamed", name(p.getUUID()), n);
        syncMembers(p.server, cv);
    }

    public void addMembers(ServerPlayer p, int conv, List<UUID> add) {
        Conversation cv = convs.get(conv);
        if (cv == null || cv.kind != ChatData.K_GROUP || !cv.has(p.getUUID())) return;
        for (UUID u : add) {
            if (cv.members.size() >= ChatData.MAX_MEMBERS) break;
            if (cv.members.contains(u) || !(names.containsKey(u) || p.server.getPlayerList().getPlayer(u) != null)) continue;
            cv.members.add(u);
            system(p.server, cv, p.getUUID(), "added", name(p.getUUID()), name(u));
        }
        setDirty();
        syncMembers(p.server, cv);
    }

    public void leave(ServerPlayer p, int conv) {
        Conversation cv = convs.get(conv);
        if (cv == null || cv.kind != ChatData.K_GROUP || !cv.members.remove(p.getUUID())) return;
        cv.read.remove(p.getUUID());
        if (cv.members.isEmpty()) convs.remove(cv.id);
        else {
            if (p.getUUID().equals(cv.owner)) cv.owner = cv.members.iterator().next();
            system(p.server, cv, p.getUUID(), "left", name(p.getUUID()));
            syncMembers(p.server, cv);
        }
        setDirty();
        sync(p);
    }

    // ------------------------------------------------------------------ посылки
    /** Сообщение о посылке: [заказ, статус, количества…] и названия предметов. Возвращает его номер. */
    long parcelPosted(ServerPlayer p, Conversation cv, int order, List<net.minecraft.world.item.ItemStack> items) {
        int[] ints = new int[2 + items.size()];
        String[] strs = new String[items.size()];
        ints[0] = order;
        ints[1] = 0;
        for (int i = 0; i < items.size(); i++) {
            ints[2 + i] = items.get(i).getCount();
            strs[i] = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(items.get(i).getItem()).toString();
        }
        Msg m = msg(p.getUUID(), ChatData.PARCEL, "", ints, strs);
        post(p.server, cv, m);
        cv.read.put(p.getUUID(), m.id());
        return m.id();
    }

    /** Заказ-посылка сменил статус — обновить карточку в беседе. */
    public void parcelStatus(MinecraftServer s, int conv, long msgId, int status) {
        Conversation cv = convs.get(conv);
        if (cv == null) return;
        Msg m = find(cv, msgId);
        if (m == null || m.kind() != ChatData.PARCEL || m.ints().length < 2 || m.ints()[1] == status) return;
        int[] ints = m.ints().clone();
        ints[1] = status;
        replace(s, cv, m, new Msg(m.id(), m.from(), m.time(), m.kind(), m.text(), ints, m.strs(), m.reactions()));
    }

    /** Номер заказа посылки из сообщения (если писал этот игрок), иначе −1. */
    int parcelOrder(ServerPlayer p, int conv, long msgId) {
        Conversation cv = convs.get(conv);
        if (cv == null || !cv.has(p.getUUID())) return -1;
        Msg m = find(cv, msgId);
        return m != null && m.kind() == ChatData.PARCEL && m.from().equals(p.getUUID()) && m.ints().length > 0 ? m.ints()[0] : -1;
    }

    Conversation conv(int id) {
        return convs.get(id);
    }
}

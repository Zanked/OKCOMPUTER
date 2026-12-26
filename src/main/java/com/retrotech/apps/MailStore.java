package com.retrotech.apps;

import com.retrotech.apps.AppData.Letter;
import com.retrotech.chat.ChatData;
import com.retrotech.chat.Chats;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Почта игроков (хранится вместе с миром). Письмо хранится один раз; у каждого участника своё состояние:
 * ящик, прочитано, избранное, забраны ли вложения. Вложения — настоящие предметы: при отправке списываются
 * из инвентаря, получатель забирает их к себе.
 */
public final class MailStore extends SavedData {
    private static final String NAME = "retrotech_mail";
    private static final int MAX_LETTERS = 3000, SYNC = 150;
    /** Состояние участника: ящик (−1 — удалено насовсем), прочитано, избранное, вложения забраны. */
    private static final int BOX = 0, READ = 1, STAR = 2, CLAIMED = 3;

    static final class Entry {
        long id, time, day, replyTo;
        int tod;
        UUID from;
        String fromName = "", subject = "", body = "";
        final List<UUID> to = new ArrayList<>();
        final List<String> toNames = new ArrayList<>();
        final List<ItemStack> items = new ArrayList<>();
        final Map<UUID, int[]> state = new HashMap<>();
        boolean sentCopy;            // у отправителя есть своя копия в «Отправленных»
    }

    private final Map<Long, Entry> letters = new LinkedHashMap<>();
    private final Set<UUID> welcomed = new HashSet<>();
    private long nextId = 1;
    private final Map<UUID, Long> rate = new HashMap<>();

    public static MailStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(MailStore::new, MailStore::load, null), NAME);
    }

    // ------------------------------------------------------------------ сохранение
    private static MailStore load(CompoundTag tag, HolderLookup.Provider reg) {
        MailStore m = new MailStore();
        m.nextId = Math.max(1, tag.getLong("NextId"));
        ListTag w = tag.getList("Welcomed", Tag.TAG_STRING);
        for (int i = 0; i < w.size(); i++) {
            try {
                m.welcomed.add(UUID.fromString(w.getString(i)));
            } catch (IllegalArgumentException ignored) {
                // повреждённая запись
            }
        }
        ListTag l = tag.getList("Letters", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag t = l.getCompound(i);
            if (!t.hasUUID("From")) continue;
            Entry e = new Entry();
            e.id = t.getLong("Id");
            e.time = t.getLong("Time");
            e.day = t.getLong("Day");
            e.tod = t.getInt("Tod");
            e.replyTo = t.getLong("ReplyTo");
            e.from = t.getUUID("From");
            e.fromName = t.getString("FromName");
            e.subject = t.getString("Subject");
            e.body = t.getString("Body");
            e.sentCopy = t.getBoolean("SentCopy");
            ListTag to = t.getList("To", Tag.TAG_COMPOUND);
            for (int k = 0; k < to.size(); k++) {
                CompoundTag r = to.getCompound(k);
                if (!r.hasUUID("Id")) continue;
                e.to.add(r.getUUID("Id"));
                e.toNames.add(r.getString("Name"));
            }
            ListTag items = t.getList("Items", Tag.TAG_COMPOUND);
            for (int k = 0; k < items.size(); k++) {
                ItemStack st = ItemStack.parseOptional(reg, items.getCompound(k));
                if (!st.isEmpty()) e.items.add(st);
            }
            CompoundTag st = t.getCompound("State");
            for (String k : st.getAllKeys()) {
                try {
                    int[] v = st.getIntArray(k);
                    if (v.length == 4) e.state.put(UUID.fromString(k), v);
                } catch (IllegalArgumentException ignored) {
                    // пропускаем
                }
            }
            m.letters.put(e.id, e);
        }
        return m;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        tag.putLong("NextId", nextId);
        ListTag w = new ListTag();
        for (UUID u : welcomed) w.add(StringTag.valueOf(u.toString()));
        tag.put("Welcomed", w);
        ListTag l = new ListTag();
        for (Entry e : letters.values()) {
            CompoundTag t = new CompoundTag();
            t.putLong("Id", e.id);
            t.putLong("Time", e.time);
            t.putLong("Day", e.day);
            t.putInt("Tod", e.tod);
            t.putLong("ReplyTo", e.replyTo);
            t.putUUID("From", e.from);
            t.putString("FromName", e.fromName);
            t.putString("Subject", e.subject);
            t.putString("Body", e.body);
            t.putBoolean("SentCopy", e.sentCopy);
            ListTag to = new ListTag();
            for (int k = 0; k < e.to.size(); k++) {
                CompoundTag r = new CompoundTag();
                r.putUUID("Id", e.to.get(k));
                r.putString("Name", e.toNames.get(k));
                to.add(r);
            }
            t.put("To", to);
            ListTag items = new ListTag();
            for (ItemStack st : e.items) if (!st.isEmpty()) items.add(st.save(reg));
            t.put("Items", items);
            CompoundTag st = new CompoundTag();
            e.state.forEach((u, v) -> st.putIntArray(u.toString(), v));
            t.put("State", st);
            l.add(t);
        }
        tag.put("Letters", l);
        return tag;
    }

    // ------------------------------------------------------------------ вид для игрока
    private static long day(MinecraftServer s) {
        return s.overworld().getDayTime() / 24000L + 1;
    }

    /** Ключ состояния отправителя, если он же и получатель (письмо самому себе): своя копия «Отправленных». */
    private static final UUID SENT_KEY_SALT = new UUID(0x5E57L, 0x5E57L);

    private static UUID sentKey(UUID u) {
        return new UUID(u.getMostSignificantBits() ^ SENT_KEY_SALT.getMostSignificantBits(), u.getLeastSignificantBits() ^ SENT_KEY_SALT.getLeastSignificantBits());
    }

    /** Все письма игрока (новые сначала): из «Входящих», «Отправленных» и «Корзины». */
    public List<Letter> view(ServerPlayer p) {
        welcome(p);
        UUID me = p.getUUID();
        List<Letter> out = new ArrayList<>();
        List<Entry> all = new ArrayList<>(letters.values());
        for (int i = all.size() - 1; i >= 0 && out.size() < SYNC; i--) {
            Entry e = all.get(i);
            int[] in = e.to.contains(me) ? e.state.get(me) : null;
            if (in != null && in[BOX] >= 0) out.add(letter(e, in, false));
            if (e.from.equals(me) && out.size() < SYNC) {
                int[] sent = e.state.get(e.to.contains(me) ? sentKey(me) : me);
                if (sent != null && sent[BOX] >= 0) out.add(letter(e, sent, true));
            }
        }
        return out;
    }

    private static Letter letter(Entry e, int[] st, boolean mine) {
        List<ItemStack> items = new ArrayList<>(e.items.size());
        for (ItemStack s : e.items) items.add(s.copy());
        return new Letter(e.id, e.from, e.fromName, List.copyOf(e.toNames), e.subject, e.body, e.time, e.day, e.tod, e.replyTo,
                st[BOX], mine, st[READ] != 0, st[STAR] != 0, items, st[CLAIMED] != 0);
    }

    /** Первое письмо от системы с маленьким подарком — показывает, как работают вложения. */
    private void welcome(ServerPlayer p) {
        if (!welcomed.add(p.getUUID())) return;
        Entry e = new Entry();
        e.id = nextId++;
        e.time = System.currentTimeMillis();
        e.day = day(p.server);
        e.tod = (int) Math.floorMod(p.server.overworld().getDayTime(), 24000L);
        e.from = AppData.SYSTEM;
        e.fromName = "ParanoidOS";
        e.subject = "os.retrotech.mail.welcome.subject";
        e.body = "os.retrotech.mail.welcome.body";
        e.to.add(p.getUUID());
        e.toNames.add(p.getGameProfile().getName());
        e.items.add(new ItemStack(Items.COOKIE, 3));
        e.state.put(p.getUUID(), new int[] {AppData.INBOX, 0, 0, 0});
        letters.put(e.id, e);
        setDirty();
    }

    /** Письмо игроку от системы или аддона: from — номер с нулевой старшей половиной, subject и body — ключи перевода. */
    public void deliver(ServerPlayer p, UUID from, String fromName, String subject, String body, List<ItemStack> items) {
        Entry e = new Entry();
        e.id = nextId++;
        e.time = System.currentTimeMillis();
        e.day = day(p.server);
        e.tod = (int) Math.floorMod(p.server.overworld().getDayTime(), 24000L);
        e.from = from;
        e.fromName = fromName;
        e.subject = subject;
        e.body = body;
        e.to.add(p.getUUID());
        e.toNames.add(p.getGameProfile().getName());
        for (ItemStack s : items) if (!s.isEmpty() && e.items.size() < AppData.MAX_ITEMS) e.items.add(s.copy());
        e.state.put(p.getUUID(), new int[] {AppData.INBOX, 0, 0, 0});
        letters.put(e.id, e);
        trim();
        setDirty();
        AppsNet.mailSync(p, -1, "");
    }

    // ------------------------------------------------------------------ отправка
    /** Результат отправки: код и (для «нет такого игрока») его имя. */
    public record Sent(int code, String arg) {}

    public Sent send(ServerPlayer p, List<String> toNames, String subject, String body, long replyTo, List<Integer> slots) {
        long now = p.server.getTickCount();
        Long last = rate.get(p.getUUID());
        if (last != null && now - last < 40) return new Sent(AppData.LIMIT, "");
        Chats chats = Chats.get(p.server);
        chats.seen(p);
        List<UUID> to = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (String n : toNames) {
            UUID u = chats.byName(n);
            if (u == null) return new Sent(AppData.NO_PLAYER, ChatData.clean(n, 32));
            if (to.contains(u)) continue;
            to.add(u);
            names.add(chats.name(u));
        }
        if (to.isEmpty()) return new Sent(AppData.NO_PLAYER, "");
        if (to.size() > AppData.MAX_TO) return new Sent(AppData.LIMIT, "");
        String subj = ChatData.clean(subject, AppData.MAX_SUBJECT);
        String text = cleanBody(body);
        if (subj.isEmpty() && text.isEmpty() && slots.isEmpty()) return new Sent(AppData.LIMIT, "");
        // вложения: только одному получателю; сначала проверяем всё, потом списываем
        List<ItemStack> items = new ArrayList<>();
        if (!slots.isEmpty()) {
            if (to.size() != 1 || p.isSpectator()) return new Sent(AppData.LIMIT, "");
            var inv = p.getInventory();
            Set<Integer> used = new HashSet<>();
            for (int i = 0; i + 1 < slots.size(); i += 2) {
                int slot = slots.get(i), n = slots.get(i + 1);
                if (slot < 0 || slot >= inv.items.size() || !used.add(slot) || n < 1) return new Sent(AppData.NO_ITEMS, "");
                ItemStack st = inv.items.get(slot);
                if (st.isEmpty() || n > st.getCount()) return new Sent(AppData.NO_ITEMS, "");
                if (st.getItem() instanceof BlockItem bi && bi.getBlock() instanceof ShulkerBoxBlock) return new Sent(AppData.NO_ITEMS, "");
            }
            if (used.size() > AppData.MAX_ITEMS) return new Sent(AppData.LIMIT, "");
            for (int i = 0; i + 1 < slots.size(); i += 2) items.add(inv.removeItem(slots.get(i), slots.get(i + 1)));
            p.containerMenu.broadcastChanges();
        }
        rate.put(p.getUUID(), now);
        Entry e = new Entry();
        e.id = nextId++;
        e.time = System.currentTimeMillis();
        e.day = day(p.server);
        e.tod = (int) Math.floorMod(p.server.overworld().getDayTime(), 24000L);
        e.from = p.getUUID();
        e.fromName = p.getGameProfile().getName();
        e.subject = subj;
        e.body = text;
        e.replyTo = letters.containsKey(replyTo) ? replyTo : 0;
        e.to.addAll(to);
        e.toNames.addAll(names);
        e.items.addAll(items);
        for (UUID u : to) e.state.put(u, new int[] {AppData.INBOX, 0, 0, 0});
        e.state.put(to.contains(p.getUUID()) ? sentKey(p.getUUID()) : p.getUUID(), new int[] {AppData.SENT, 1, 0, 1});
        letters.put(e.id, e);
        trim();
        setDirty();
        p.level().playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.6F, 1.3F);
        for (UUID u : to) {
            ServerPlayer rp = p.server.getPlayerList().getPlayer(u);
            if (rp != null && rp != p) {
                AppsNet.mailSync(rp, -1, "");
                rp.level().playSound(null, rp.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.4F, 1.6F);
            }
        }
        return new Sent(AppData.OK, "");
    }

    /** Текст письма: переводы строк остаются, остальное — как в чате. */
    private static String cleanBody(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder();
        String[] lines = s.replace("\r", "").split("\n", -1);
        for (int i = 0; i < lines.length && out.length() < AppData.MAX_BODY; i++) {
            if (i > 0) out.append('\n');
            out.append(ChatData.clean(lines[i], AppData.MAX_BODY - out.length()));
        }
        String r = out.toString().strip();
        while (r.contains("\n\n\n")) r = r.replace("\n\n\n", "\n\n");
        return r.length() > AppData.MAX_BODY ? r.substring(0, AppData.MAX_BODY) : r;
    }

    private void trim() {
        if (letters.size() <= MAX_LETTERS) return;
        var it = letters.values().iterator();
        while (letters.size() > MAX_LETTERS && it.hasNext()) {
            Entry e = it.next();
            boolean unclaimed = !e.items.isEmpty() && e.to.stream().anyMatch(u -> {
                int[] st = e.state.get(u);
                return st != null && st[BOX] >= 0 && st[CLAIMED] == 0;
            });
            if (!unclaimed) it.remove();
        }
    }

    // ------------------------------------------------------------------ действия
    public static final int OP_READ = AppData.M_READ, OP_STAR = AppData.M_STAR, OP_TRASH = AppData.M_TRASH, OP_RESTORE = AppData.M_RESTORE,
            OP_DELETE = AppData.M_DELETE, OP_CLAIM = AppData.M_CLAIM, OP_EMPTY_TRASH = AppData.M_EMPTY_TRASH;

    /** sent — действие над своей копией в «Отправленных». */
    public int op(ServerPlayer p, long id, int op, int arg, boolean sent) {
        UUID me = p.getUUID();
        if (op == OP_EMPTY_TRASH) {
            int n = 0;
            for (Entry e : letters.values()) {
                for (UUID key : List.of(me, sentKey(me))) {
                    int[] st = e.state.get(key);
                    if (st == null || st[BOX] != AppData.TRASH) continue;
                    if (key.equals(me) && e.to.contains(me) && !e.items.isEmpty() && st[CLAIMED] == 0) continue;   // предметы не пропадают
                    st[BOX] = -1;
                    n++;
                }
            }
            if (n > 0) {
                purge();
                setDirty();
            }
            return AppData.OK;
        }
        Entry e = letters.get(id);
        if (e == null) return AppData.NO_ITEMS;
        UUID key = sent ? (e.to.contains(me) ? sentKey(me) : me) : me;
        if (sent ? !e.from.equals(me) : !e.to.contains(me)) return AppData.NO_ITEMS;
        int[] st = e.state.get(key);
        if (st == null || st[BOX] < 0) return AppData.NO_ITEMS;
        switch (op) {
            case OP_READ -> st[READ] = arg != 0 ? 1 : 0;
            case OP_STAR -> st[STAR] = arg != 0 ? 1 : 0;
            case OP_TRASH -> st[BOX] = AppData.TRASH;
            case OP_RESTORE -> st[BOX] = sent ? AppData.SENT : AppData.INBOX;
            case OP_DELETE -> {
                if (st[BOX] != AppData.TRASH) return AppData.LIMIT;
                if (!sent && !e.items.isEmpty() && st[CLAIMED] == 0) return AppData.NO_ITEMS;
                st[BOX] = -1;
                purge();
            }
            case OP_CLAIM -> {
                if (sent || e.items.isEmpty() || st[CLAIMED] != 0) return AppData.NO_ITEMS;
                st[CLAIMED] = 1;
                for (ItemStack it : e.items) {
                    ItemStack give = it.copy();
                    if (!p.getInventory().add(give) && !give.isEmpty()) p.drop(give, false);
                }
                p.containerMenu.broadcastChanges();
                p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.6F, 1.0F);
            }
            default -> {
                return AppData.LIMIT;
            }
        }
        setDirty();
        return AppData.OK;
    }

    /** Письма, удалённые всеми участниками, больше не нужны. */
    private void purge() {
        letters.values().removeIf(e -> {
            for (int[] st : e.state.values()) if (st[BOX] >= 0) return false;
            return true;
        });
    }
}

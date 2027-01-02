package com.npclive.talk;

import com.npclive.Money;
import com.npclive.NpcLive;
import com.npclive.entity.Resident;
import com.npclive.net.Net;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** Кто какие поручения взял и выполнил, и где живут жители. Поручение копируется в записку целиком: пусть житель и уехал, оно не сломается. */
public final class Journal extends SavedData {
    private static final int ACTIVE_MAX = 8;

    private static final class Task {
        UUID npc;
        String who = "";
        Quest quest;
        int step, count;
        long start, given;
    }

    /** Где житель был последний раз. */
    public record Place(String name, String job, String dim, int x, int y, int z) {}

    private static final class Notes {
        final Map<String, Task> now = new LinkedHashMap<>();
        final Map<String, Long> done = new HashMap<>();
        final Set<UUID> met = new HashSet<>();
        /** Чтобы не слать одно и то же. */
        transient String marks = "";
    }

    private final Map<UUID, Notes> all = new HashMap<>();
    private final Map<UUID, Place> town = new LinkedHashMap<>();

    public static Journal get(MinecraftServer s) { return s.overworld().getDataStorage().computeIfAbsent(new Factory<>(Journal::new, Journal::load), "npc_live_journal"); }

    private Notes notes(UUID p) { return all.computeIfAbsent(p, k -> new Notes()); }
    private static String key(UUID npc, int quest) { return npc + "/" + quest; }

    // ---------------------------------------------------------------- город
    public void seen(Resident r) {
        Place p = new Place(r.bio.name, r.bio.job, r.level().dimension().location().toString(), r.getBlockX(), r.getBlockY(), r.getBlockZ());
        if (p.equals(town.put(r.getUUID(), p))) return;
        setDirty();
    }

    public void gone(UUID id) { if (town.remove(id) != null) setDirty(); }
    public Map<UUID, Place> town() { return town; }

    @Nullable
    private static Resident find(MinecraftServer s, UUID id) {
        for (ServerLevel lv : s.getAllLevels()) if (lv.getEntity(id) instanceof Resident r) return r;
        return null;
    }

    // ---------------------------------------------------------------- вопросы
    public boolean met(ServerPlayer p, UUID npc) { return notes(p.getUUID()).met.contains(npc); }
    public void meet(ServerPlayer p, UUID npc) { if (notes(p.getUUID()).met.add(npc)) setDirty(); }
    public boolean active(ServerPlayer p, UUID npc, int q) { return notes(p.getUUID()).now.containsKey(key(npc, q)); }
    public boolean done(ServerPlayer p, UUID npc, int q) { return notes(p.getUUID()).done.containsKey(key(npc, q)); }

    public boolean can(ServerPlayer p, Resident r, int id) {
        Quest q = r.bio.quest(id);
        if (q == null || q.steps.isEmpty() || active(p, r.getUUID(), id)) return false;
        Long d = notes(p.getUUID()).done.get(key(r.getUUID(), id));
        return d == null || q.again == Quest.Again.ALWAYS || q.again == Quest.Again.DAILY && d != p.level().getDayTime() / 24000;
    }

    // ---------------------------------------------------------------- ход поручения
    public void take(ServerPlayer p, Resident r, int id) {
        Notes n = notes(p.getUUID());
        if (!can(p, r, id) || n.now.size() >= ACTIVE_MAX) return;
        Task t = new Task();
        t.npc = r.getUUID();
        t.who = r.bio.name;
        t.quest = Quest.load(r.bio.quest(id).save(p.registryAccess()), p.registryAccess());
        t.start = p.level().getGameTime();
        n.now.put(key(r.getUUID(), id), t);
        begin(p, t);
        r.mind.on(Rule.When.TAKEN, p, id);
        play(p, "note");
        setDirty();
        send(p, "", 0);
    }

    private static void play(ServerPlayer p, String s) { p.playNotifySound(NpcLive.sound(s), SoundSource.PLAYERS, 0.8F, 1); }

    private void begin(ServerPlayer p, Task t) {
        Quest.Step s = t.quest.steps.get(t.step);
        t.count = 0;
        if (s.kind == Quest.Step.Kind.CARRY && !s.item.isEmpty()) {
            Money.give(p, s.item.copyWithCount(s.n));
            t.given = p.level().getGameTime();
        }
        if (s.kind == Quest.Step.Kind.ESCORT) {
            Resident r = find(p.server, t.npc);
            if (r != null) r.mind.guide(p, s.n);
        }
    }

    /** Шаг сделан; true — и всё поручение тоже. */
    private boolean advance(ServerPlayer p, String key, Task t) {
        setDirty();
        t.step++;
        if (t.step < t.quest.steps.size()) {
            begin(p, t);
            play(p, "tick");
            send(p, "", 0);
            return false;
        }
        Notes n = notes(p.getUUID());
        n.now.remove(key);
        n.done.put(key, p.level().getDayTime() / 24000);
        Quest q = t.quest;
        if (q.money > 0) Money.move(p, q.money, t.who);
        if (q.xp > 0) p.giveExperiencePoints(q.xp);
        for (ItemStack i : q.prize) if (!i.isEmpty()) Money.give(p, i.copy());
        Resident r = find(p.server, t.npc);
        if (r != null) {
            r.mind.act(q.acts, p);
            r.mind.on(Rule.When.DONE, p, q.id);
        }
        play(p, "stamp");
        send(p, q.title, 1);
        return true;
    }

    /** Игрок подошёл к жителю: отдаёт, что нёс. Ответ жителя или null — поручений с ним нет. */
    @Nullable
    String visit(ServerPlayer p, Resident r) {
        for (Map.Entry<String, Task> e : List.copyOf(notes(p.getUUID()).now.entrySet())) {
            Task t = e.getValue();
            Quest.Step s = t.quest.steps.get(t.step);
            UUID to = s.kind == Quest.Step.Kind.BRING || s.who == null ? t.npc : s.who;
            if (s.kind == Quest.Step.Kind.CARRY && r.getUUID().equals(t.npc) && !to.equals(t.npc) && !s.item.isEmpty() && Talks.count(p, s.item) == 0 && p.level().getGameTime() - t.given > 1200) {
                Money.give(p, s.item.copyWithCount(s.n));                       // потерял по дороге — дадут ещё раз
                t.given = p.level().getGameTime();
                return "@talk.npc_live.again";
            }
            if (!to.equals(r.getUUID())) continue;
            switch (s.kind) {
                case BRING, CARRY -> {
                    int have = Talks.count(p, s.item);
                    if (s.item.isEmpty() || have < s.n) {
                        if (s.kind == Quest.Step.Kind.CARRY) continue;
                        return "@talk.npc_live.lack|" + (s.n - have) + "|" + s.item.getItem().getDescriptionId(s.item);
                    }
                    ItemStack w = s.item;
                    p.getInventory().clearOrCountMatchingItems(i -> ItemStack.isSameItem(i, w), s.n, p.inventoryMenu.getCraftSlots());
                }
                case TALK -> {}
                default -> { continue; }
            }
            boolean all = advance(p, e.getKey(), t);
            if (!s.say.isBlank()) return s.say;
            return all && !t.quest.thanks.isBlank() ? t.quest.thanks : "@talk.npc_live.thanks";
        }
        return null;
    }

    public void arrived(ServerPlayer p, Resident r) {
        for (Map.Entry<String, Task> e : List.copyOf(notes(p.getUUID()).now.entrySet())) {
            Task t = e.getValue();
            if (t.npc.equals(r.getUUID()) && t.quest.steps.get(t.step).kind == Quest.Step.Kind.ESCORT) advance(p, e.getKey(), t);
        }
    }

    public void killed(ServerPlayer p, LivingEntity v) {
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(v.getType()).toString();
        for (Map.Entry<String, Task> e : List.copyOf(notes(p.getUUID()).now.entrySet())) {
            Quest.Step s = e.getValue().quest.steps.get(e.getValue().step);
            if (s.kind != Quest.Step.Kind.KILL || !s.name.equals(id)) continue;
            setDirty();
            if (++e.getValue().count >= s.n) advance(p, e.getKey(), e.getValue());
            else send(p, "", 0);
        }
    }

    public void used(ServerPlayer p, BlockPos b) {
        for (Map.Entry<String, Task> e : List.copyOf(notes(p.getUUID()).now.entrySet())) {
            Quest.Step s = e.getValue().quest.steps.get(e.getValue().step);
            if (s.kind == Quest.Step.Kind.USE && b.equals(s.pos)) advance(p, e.getKey(), e.getValue());
        }
    }

    public void drop(ServerPlayer p, String key) {
        Task t = notes(p.getUUID()).now.remove(key);
        if (t == null) return;
        Resident r = find(p.server, t.npc);
        if (r != null) r.mind.unguide(p.getUUID());
        setDirty();
        send(p, "", 0);
    }

    /** Забыть всё, что игрок делал для этого жителя: удобно проверять своё поручение. */
    public void forget(ServerPlayer p, Resident r) {
        Notes n = notes(p.getUUID());
        String s = r.getUUID() + "/";
        n.now.keySet().removeIf(k -> k.startsWith(s));
        n.done.keySet().removeIf(k -> k.startsWith(s));
        n.met.remove(r.getUUID());
        r.mind.unguide(p.getUUID());
        setDirty();
        send(p, "", 0);
    }

    /** Раз в полсекунды: дошёл ли, не вышло ли время, у кого есть новые поручения. */
    public void tick(MinecraftServer srv) {
        int time = srv.getTickCount();
        if (time % 10 != 0) return;
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            Notes n = notes(p.getUUID());
            for (Map.Entry<String, Task> e : List.copyOf(n.now.entrySet())) {
                Task t = e.getValue();
                Quest.Step s = t.quest.steps.get(t.step);
                if (t.quest.time > 0 && p.level().getGameTime() - t.start > t.quest.time * 20L) {
                    n.now.remove(e.getKey());
                    setDirty();
                    Resident r = find(srv, t.npc);
                    if (r != null) {
                        r.mind.unguide(p.getUUID());
                        r.mind.on(Rule.When.FAILED, p, t.quest.id);
                    }
                    play(p, "fail");
                    send(p, t.quest.title, 2);
                    continue;
                }
                if (s.kind == Quest.Step.Kind.GO && s.pos != null && p.position().distanceToSqr(Vec3.atBottomCenterOf(s.pos)) <= (s.radius + 0.5) * (s.radius + 0.5)) advance(p, e.getKey(), t);
                else if (s.kind == Quest.Step.Kind.ESCORT && time % 40 == 0) {
                    Resident r = find(srv, t.npc);
                    if (r != null && !r.mind.guides(p.getUUID())) r.mind.guide(p, s.n);
                }
            }
            if (time % 40 == 0) marks(p, n);
            if (time % 100 == 0 && !n.now.isEmpty()) send(p, "", 0);           // цель могла перейти на другое место
        }
    }

    private void marks(ServerPlayer p, Notes n) {
        List<Integer> l = new ArrayList<>();
        for (Resident r : p.serverLevel().getEntitiesOfClass(Resident.class, p.getBoundingBox().inflate(32, 12, 32))) {
            for (Quest q : r.bio.quests) if (can(p, r, q.id)) {
                l.add(r.getId());
                break;
            }
        }
        String s = l.toString();
        if (s.equals(n.marks)) return;
        n.marks = s;
        PacketDistributor.sendToPlayer(p, new Net.Marks(l));
    }

    // ---------------------------------------------------------------- записка на экране
    public void login(ServerPlayer p) {
        notes(p.getUUID()).marks = "";
        send(p, "", 0);
    }

    /** @param what 0 — просто обновить, 1 — выполнено, 2 — не успел */
    private void send(ServerPlayer p, String title, int what) {
        CompoundTag t = new CompoundTag();
        t.putString("title", title);
        t.putInt("what", what);
        ListTag l = new ListTag();
        for (Map.Entry<String, Task> e : notes(p.getUUID()).now.entrySet()) {
            Task k = e.getValue();
            CompoundTag q = new CompoundTag();
            q.putString("key", e.getKey());
            q.putString("title", k.quest.title);
            q.putString("text", k.quest.text);
            q.putString("who", k.who);
            q.putInt("step", k.step);
            q.putInt("count", k.count);
            if (k.quest.time > 0) q.putLong("end", k.start + k.quest.time * 20L);
            ListTag s = new ListTag();
            for (Quest.Step x : k.quest.steps) s.add(x.save(p.registryAccess()));
            q.put("steps", s);
            Quest.Step now = k.quest.steps.get(k.step);
            BlockPos at = null;
            if (now.kind == Quest.Step.Kind.GO || now.kind == Quest.Step.Kind.USE) at = now.pos;
            else if (now.kind != Quest.Step.Kind.KILL) {
                Place w = town.get(now.kind == Quest.Step.Kind.BRING || now.kind == Quest.Step.Kind.ESCORT || now.who == null ? k.npc : now.who);
                if (w != null && w.dim.equals(p.level().dimension().location().toString())) at = new BlockPos(w.x, w.y, w.z);
            }
            if (at != null) q.putLong("at", at.asLong());
            l.add(q);
        }
        t.put("tasks", l);
        PacketDistributor.sendToPlayer(p, new Net.Tasks(t));
    }

    // ---------------------------------------------------------------- сохранение
    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
        ListTag players = new ListTag(), places = new ListTag();
        all.forEach((id, n) -> {
            CompoundTag q = new CompoundTag();
            q.putUUID("id", id);
            ListTag now = new ListTag(), done = new ListTag(), met = new ListTag();
            n.now.forEach((k, v) -> {
                CompoundTag x = new CompoundTag();
                x.putString("key", k);
                x.putUUID("npc", v.npc);
                x.putString("who", v.who);
                x.put("quest", v.quest.save(r));
                x.putInt("step", v.step);
                x.putInt("count", v.count);
                x.putLong("start", v.start);
                now.add(x);
            });
            n.done.forEach((k, v) -> {
                CompoundTag x = new CompoundTag();
                x.putString("key", k);
                x.putLong("day", v);
                done.add(x);
            });
            for (UUID u : n.met) {
                CompoundTag x = new CompoundTag();
                x.putUUID("id", u);
                met.add(x);
            }
            q.put("now", now);
            q.put("done", done);
            q.put("met", met);
            players.add(q);
        });
        town.forEach((id, w) -> {
            CompoundTag q = new CompoundTag();
            q.putUUID("id", id);
            q.putString("name", w.name);
            q.putString("job", w.job);
            q.putString("dim", w.dim);
            q.putIntArray("at", new int[]{w.x, w.y, w.z});
            places.add(q);
        });
        t.put("players", players);
        t.put("town", places);
        return t;
    }

    private static Journal load(CompoundTag t, HolderLookup.Provider r) {
        Journal j = new Journal();
        for (Tag e : t.getList("players", Tag.TAG_COMPOUND)) {
            CompoundTag q = (CompoundTag) e;
            Notes n = j.notes(q.getUUID("id"));
            for (Tag f : q.getList("now", Tag.TAG_COMPOUND)) {
                CompoundTag x = (CompoundTag) f;
                Task k = new Task();
                k.npc = x.getUUID("npc");
                k.who = x.getString("who");
                k.quest = Quest.load(x.getCompound("quest"), r);
                k.step = x.getInt("step");
                k.count = x.getInt("count");
                k.start = x.getLong("start");
                if (k.step >= 0 && k.step < k.quest.steps.size()) n.now.put(x.getString("key"), k);
            }
            for (Tag f : q.getList("done", Tag.TAG_COMPOUND)) n.done.put(((CompoundTag) f).getString("key"), ((CompoundTag) f).getLong("day"));
            for (Tag f : q.getList("met", Tag.TAG_COMPOUND)) n.met.add(((CompoundTag) f).getUUID("id"));
        }
        for (Tag e : t.getList("town", Tag.TAG_COMPOUND)) {
            CompoundTag q = (CompoundTag) e;
            int[] a = q.getIntArray("at");
            if (a.length == 3) j.town.put(q.getUUID("id"), new Place(q.getString("name"), q.getString("job"), q.getString("dim"), a[0], a[1], a[2]));
        }
        return j;
    }
}

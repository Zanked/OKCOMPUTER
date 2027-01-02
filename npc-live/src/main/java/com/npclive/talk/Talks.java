package com.npclive.talk;

import com.npclive.Money;
import com.npclive.entity.Anim;
import com.npclive.entity.Mind;
import com.npclive.entity.Resident;
import com.npclive.net.Net;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** Идущие разговоры: какую фразу сейчас слышит игрок и что он может ответить. */
public final class Talks {
    private static final class Session {
        final Resident npc;
        List<Line.Answer> shown = List.of();
        Session(Resident npc) { this.npc = npc; }
    }

    private static final Map<UUID, Session> ALL = new HashMap<>();

    public static boolean with(ServerPlayer p, Resident r) {
        Session s = ALL.get(p.getUUID());
        return s != null && s.npc == r;
    }

    /** По жителю щёлкнули. */
    public static void click(ServerPlayer p, Resident r) {
        if (with(p, r)) return;
        r.mind.on(Rule.When.CLICK, p, 0);
        Journal j = Journal.get(p.server);
        String reply = j.visit(p, r);
        if (reply != null) {
            Line l = new Line();
            l.text = reply;
            l.face = "joy";
            l.answers.add(new Line.Answer("@talk.npc_live.ok", Line.END));
            say(p, r, l);
            return;
        }
        Line l = first(p, r);
        if (l != null) say(p, r, l);
        else if (r.bio.rules.stream().noneMatch(u -> u.when == Rule.When.CLICK)) r.mind.act(List.of(new Act(Act.Kind.TURN), Act.of(Act.Kind.ANIM, "nod", 1.4F)), p);
    }

    public static void open(ServerPlayer p, Resident r, int id) {
        Line l = r.bio.line(id);
        if (l == null) l = first(p, r);
        if (l != null) say(p, r, l);
    }

    @Nullable
    private static Line first(ServerPlayer p, Resident r) {
        for (Line l : r.bio.lines) if (l.when.kind != Cond.Kind.ALWAYS && l.when.kind != Cond.Kind.LINK && fits(l.when, p, r)) return l;
        for (Line l : r.bio.lines) if (l.when.kind == Cond.Kind.ALWAYS) return l;
        return null;
    }

    public static boolean fits(Cond c, ServerPlayer p, Resident r) {
        ServerLevel lv = p.serverLevel();
        Journal j = Journal.get(p.server);
        return switch (c.kind) {
            case ALWAYS, LINK -> true;
            case FIRST -> !j.met(p, r.getUUID());
            case NEW -> j.can(p, r, c.n);
            case ACTIVE -> j.active(p, r.getUUID(), c.n);
            case DONE -> j.done(p, r.getUUID(), c.n);
            case ITEM -> !c.item.isEmpty() && count(p, c.item) >= c.item.getCount();
            case MONEY -> Money.has(p) >= c.n;
            case DAY -> hour(lv) >= 6 && hour(lv) < 19;
            case NIGHT -> hour(lv) < 6 || hour(lv) >= 19;
            case RAIN -> lv.isRaining();
        };
    }

    private static int hour(ServerLevel lv) { return Mind.hourOf(lv); }

    static int count(ServerPlayer p, ItemStack what) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (ItemStack.isSameItem(p.getInventory().getItem(i), what)) n += p.getInventory().getItem(i).getCount();
        return n;
    }

    private static void say(ServerPlayer p, Resident r, Line l) {
        Session s = ALL.get(p.getUUID());
        if (s == null || s.npc != r) {
            if (s != null) s.npc.mind.talk(p, false);
            s = new Session(r);
            ALL.put(p.getUUID(), s);
            r.mind.talk(p, true);
        }
        s.shown = new ArrayList<>();
        for (Line.Answer a : l.answers) if (!a.text.isBlank() && fits(a.when, p, r)) s.shown.add(a);
        if (s.shown.isEmpty()) s.shown.add(new Line.Answer("@talk.npc_live.bye", Line.END));
        if (!r.anim().sit) r.setAnim(Anim.of(l.anim));
        r.setFace(l.face);
        if (!l.sound.isEmpty()) r.mind.sound(p.serverLevel(), l.sound, 1, 1);
        r.mind.act(l.acts, p);
        List<Net.Choice> c = new ArrayList<>();
        for (Line.Answer a : s.shown) c.add(new Net.Choice(Mind.words(a.text, p), a.quest() >= 0 ? 1 : a.to == Line.END ? 0 : 2));
        PacketDistributor.sendToPlayer(p, new Net.Talk(r.getId(), Mind.words(l.text, p), l.cam.ordinal(), r.bio.voice, r.bio.pitch, c));
    }

    public static void pick(ServerPlayer p, int i) {
        Session s = ALL.get(p.getUUID());
        if (s == null) return;
        if (i < 0 || i >= s.shown.size()) {
            end(p, true);
            return;
        }
        Line.Answer a = s.shown.get(i);
        s.npc.mind.act(a.acts, p);
        Line l = a.to == Line.END ? null : s.npc.bio.line(a.to);
        if (l == null) end(p, true);
        else say(p, s.npc, l);
    }

    public static void end(ServerPlayer p, boolean polite) {
        Session s = ALL.remove(p.getUUID());
        if (s == null) return;
        s.npc.mind.talk(p, false);
        Journal.get(p.server).meet(p, s.npc.getUUID());
        if (polite) s.npc.mind.on(Rule.When.TALKED, p, 0);
        PacketDistributor.sendToPlayer(p, new Net.Talk(-1, "", 0, 0, 1, List.of()));
    }

    public static void gone(Resident r) {
        if (!(r.level() instanceof ServerLevel lv)) return;
        for (ServerPlayer p : lv.getServer().getPlayerList().getPlayers()) if (with(p, r)) end(p, false);
    }

    /** Ушёл далеко, умер или вышел — разговор окончен. */
    public static void tick(MinecraftServer srv) {
        if (ALL.isEmpty()) return;
        for (UUID id : List.copyOf(ALL.keySet())) {
            Session s = ALL.get(id);
            ServerPlayer p = srv.getPlayerList().getPlayer(id);
            if (p == null) {
                ALL.remove(id);
                continue;
            }
            if (!p.isAlive() || s.npc.isRemoved() || p.level() != s.npc.level() || p.distanceToSqr(s.npc) > 100) end(p, false);
        }
    }

    public static void clear() { ALL.clear(); }

    private Talks() {}
}

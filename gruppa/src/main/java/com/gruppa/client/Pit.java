package com.gruppa.client;

import com.gruppa.entity.Person;
import com.gruppa.entity.Stand;
import com.gruppa.music.Bank;
import com.gruppa.music.Cast;
import com.gruppa.music.Hit;
import com.gruppa.music.Piece;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Оркестр за нотами: раздаёт партии тем, кто пришёл, и ведёт каждого по его строчке. */
final class Pit {
    private record Ev(int ms, int len, int slot, Piece.Note note) {}

    /** Музыкант на одной партии: second — он вторит, а не ведёт; hand — какая это у него партия по счёту. */
    private static final class Seat {
        final LivingEntity who;
        final int part, rank, hand;
        int next = -1;

        Seat(LivingEntity w, int part, int rank, int hand) {
            who = w;
            this.part = part;
            this.rank = rank;
            this.hand = hand;
        }

        boolean same(Seat s) { return who == s.who && part == s.part && rank == s.rank && hand == s.hand; }
    }

    /** Голоса партии у музыканта: первые восемь — для живой игры, дальше по шесть на руку. */
    private static final int OWN = 8, SLOTS = 6, HANDS = 3;
    final Piece piece;
    private final List<List<Ev>> parts = new ArrayList<>();
    private List<Seat> seats = List.of();
    private long start = Long.MIN_VALUE;
    private double last = -1e9;
    private int mine = -1, mineInst = -1, mineNext;

    Pit(Piece p) {
        piece = p;
        for (Piece.Part t : p.parts) {
            List<Ev> l = new ArrayList<>(t.notes().size());
            boolean sings = Hit.orchestra(t.kind()) && t.kind() != Hit.HARP && t.kind() != Hit.TIMPANI && t.kind() != Hit.PERCUSSION;
            int[] busy = new int[SLOTS];
            for (Piece.Note n : t.notes()) {
                int slot = 0;
                for (int i = 1; i < SLOTS; i++) if (busy[i] < busy[slot]) slot = i;
                for (int i = 0; i < SLOTS; i++) if (busy[i] <= n.ms() + 30) {
                    slot = i;
                    break;
                }
                busy[slot] = n.ms() + n.len();
                int at = 0, step = Bank.LONGEST - 250;
                if (sings) for (; n.len() - at > Bank.LONGEST; at += step) l.add(new Ev(n.ms() + at, step, slot, n));   // очень долгую ноту смычок берёт заново
                l.add(new Ev(n.ms() + at, n.len() - at, slot, n));
            }
            l.sort(java.util.Comparator.comparingInt(Ev::ms));
            parts.add(l);
        }
    }

    /** Раздать партии заново: зовут несколько раз в секунду, а меняется состав редко. */
    void cast(Show.Stage s) {
        List<LivingEntity> who = new ArrayList<>();
        for (LivingEntity e : s.people) if (Band.instrument(e) >= 0 && Band.instrument(e) != Hit.BATON) who.add(e);
        int[] kinds = who.stream().mapToInt(e -> Band.instrument(e) + (e instanceof Person p && !p.lady() ? Cast.MALE : 0)).toArray();
        List<List<Integer>> plan = Cast.assign(piece, kinds);
        List<Seat> l = new ArrayList<>();
        int[] hands = new int[kinds.length];
        for (int i = 0; i < plan.size(); i++) for (int r = 0; r < plan.get(i).size(); r++) {
            int k = plan.get(i).get(r);
            l.add(new Seat(who.get(k), i, r, Math.min(HANDS - 1, hands[k]++)));
        }
        for (int i = 0; i < l.size(); i++) for (Seat q : seats) if (q.same(l.get(i))) l.set(i, q);
        for (Seat q : seats) if (!l.contains(q)) {
            PlayState p = Band.of(q.who);
            if (p != null) p.quiet();
        }
        seats = l;
        for (LivingEntity e : who) Band.warm(Band.instrument(e), sound(e));
        LocalPlayer me = Minecraft.getInstance().player;
        int inst = Band.desk(me.position()) == s.desk ? Jam.playing() : -1;
        if (inst != mineInst) {
            mineInst = inst;
            mine = inst < 0 ? -1 : Cast.nearest(piece, inst, null);
            mineNext = -1;
        }
    }

    private static int sound(LivingEntity e) { return e.getVehicle() instanceof Stand t && t.kind() == Stand.UPRIGHT ? Band.UPRIGHT : 0; }

    void frame(double ms, long started) {
        boolean jump = started != start || ms < last - 400 || ms > last + 700;
        start = started;
        last = ms;
        for (Seat s : seats) {
            List<Ev> l = parts.get(s.part);
            if (jump || s.next < 0) {
                PlayState p = jump ? Band.of(s.who) : null;
                if (p != null) for (int v = OWN; v < p.voice.length; v++) p.release(v, 120);
                s.next = first(l, ms - 40);
            }
            int late = s.rank * 11;                                          // второй пульт дышит чуть позже первого
            for (; s.next < l.size() && l.get(s.next).ms + late <= ms; s.next++) if (ms - l.get(s.next).ms < 260) play(s, l.get(s.next));
        }
        if (mine < 0) return;
        List<Ev> l = parts.get(mine);
        if (jump || mineNext < 0) mineNext = first(l, ms - 40);
        for (; mineNext < l.size() && l.get(mineNext).ms <= ms; mineNext++) {
            Ev ev = l.get(mineNext);
            if (ms - ev.ms > 260) continue;
            int h = Piece.hit(piece.parts.get(mine), ev.note, mineInst, ev.slot, Jam.male);
            if (h >= 0) Jam.part(h, ev.len);
        }
    }

    private static int first(List<Ev> l, double ms) {
        int lo = 0, hi = l.size();
        while (lo < hi) {
            int m = (lo + hi) >>> 1;
            if (l.get(m).ms < ms) lo = m + 1;
            else hi = m;
        }
        return lo;
    }

    private void play(Seat s, Ev ev) {
        PlayState p = Band.of(s.who);
        if (p == null || s.who.isRemoved()) return;
        Piece.Part part = piece.parts.get(s.part);
        int h = Piece.hit(part, ev.note, p.inst, ev.slot, s.who instanceof Person q && !q.lady());
        if (h < 0) return;
        if (Hit.orchestra(p.inst) || p.stand >= 0 && p.inst == Hit.KEYS) {
            float gain = s.rank == 0 ? 1 : s.rank == 1 ? 0.62F : 0;            // третий и дальше только водят смычком: звуку это уже ничего не даёт
            Band.orchestra(s.who, p, h, Math.max(90, ev.len), gain, s.rank == 0 ? 0 : 0.06F, OWN + s.hand * SLOTS + ev.slot);
        } else Band.strike(s.who, p.inst, h, Math.max(90, ev.len), s.rank < 2);
    }

    double[] beat(double ms, boolean classic) {
        int p = piece.power(ms);
        return new double[]{Math.max(0, piece.beat(ms)), ms > 0 ? p : 0, classic ? 3 : p >= 3 ? 2 : 0, piece.beatMs(ms), piece.meter};
    }

    /** Есть ли у игрока здесь своя партия. */
    boolean mine() { return mine >= 0; }
}

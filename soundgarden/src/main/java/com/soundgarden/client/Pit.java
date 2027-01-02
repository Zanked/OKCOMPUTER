package com.soundgarden.client;

import com.soundgarden.entity.Person;
import com.soundgarden.entity.Stand;
import com.soundgarden.music.Bank;
import com.soundgarden.music.Cast;
import com.soundgarden.music.Hit;
import com.soundgarden.music.Piece;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Оркестр за нотами: раздаёт партии тем, кто пришёл, и ведёт каждого по его строчке. */
final class Pit {
    private record Ev(int ms, int len, int slot, Piece.Note note) {}

    /** Одна нота музыканта: rank 0 — ведёт, дальше — вторит; slot — голос, которым он её возьмёт. */
    private record Turn(Ev ev, int part, int rank, int slot) {}

    /** Музыкант и всё, что он сыграет от начала до конца. */
    private static final class Seat {
        /** null — музыканта нет, партию играют колонки; тогда hands — их «руки». */
        final LivingEntity who;
        final PlayState hands;
        final boolean male;
        final List<Turn> line;
        int next = -1;

        Seat(LivingEntity w, int kind, List<Turn> l) {
            who = w;
            line = l;
            hands = w != null ? null : new PlayState();
            male = w == null ? kind >= Cast.MALE : w instanceof Person p && !p.lady();
            if (hands == null) return;
            hands.inst = kind & ~Cast.MALE;
            hands.big = true;
            if (hands.inst == Hit.KEYS) hands.stand = Stand.GRAND;
        }

        PlayState state() { return who == null ? hands : Band.of(who); }
    }

    /** Голоса партии у музыканта: первые восемь — для живой игры, дальше по шесть на руку. */
    private static final int OWN = 8, SLOTS = 6, HANDS = 3;
    final Piece piece;
    private final List<List<Ev>> parts = new ArrayList<>();
    private List<Seat> seats = List.of();
    private long start = Long.MIN_VALUE;
    private com.soundgarden.block.DeskBlockEntity desk;
    private double last = -1e9;
    private List<Turn> mine = List.of();
    private int mineInst = -1, mineNext;
    private boolean mineMale;
    /** Кто сидел в прошлый раз: пока никто не пришёл и не ушёл, делить заново нечего. */
    private List<Integer> who = List.of();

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

    /** Раздать партии: зовут несколько раз в секунду, а меняется состав редко. */
    void cast(Show.Stage s) {
        List<LivingEntity> now = new ArrayList<>();
        for (LivingEntity e : s.people) if (Band.instrument(e) >= 0 && Band.instrument(e) != Hit.BATON) now.add(e);
        int[] kinds = now.stream().mapToInt(e -> Band.instrument(e) + (e instanceof Person p && !p.lady() ? Cast.MALE : 0)).toArray();
        // никого нет, но есть колонки: каждую партию играет свой инструмент
        boolean alone = now.isEmpty() && Speakers.linked(s.desk);
        if (alone) kinds = piece.parts.stream().mapToInt(q -> q.kind() + (q.kind() == Hit.OPERA && q.male() ? Cast.MALE : 0)).distinct().limit(12).toArray();
        desk = s.desk;
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < kinds.length; i++) {
            ids.add(alone ? -1 : now.get(i).getId());
            ids.add(kinds[i]);
        }
        if (!ids.equals(who)) {
            who = ids;
            for (Seat q : seats) if (q.who == null || !now.contains(q.who)) {
                PlayState p = q.state();
                if (p != null) p.quiet();
            }
            List<List<Cast.Job>> plan = Cast.plan(piece, kinds);
            List<Seat> l = new ArrayList<>();
            for (int i = 0; i < kinds.length; i++) l.add(new Seat(alone ? null : now.get(i), kinds[i], line(plan.get(i))));
            seats = l;
        }
        for (LivingEntity e : now) Band.warm(Band.instrument(e), sound(e));
        for (Seat q : seats) if (q.who == null) Band.warm(q.hands.inst, 0);
        LocalPlayer me = Minecraft.getInstance().player;
        int inst = Band.desk(me.position()) == s.desk ? Jam.playing() : -1;
        if (inst != mineInst || Jam.male != mineMale) {
            mineInst = inst;
            mineMale = Jam.male;
            mine = inst < 0 ? List.of() : line(Cast.plan(piece, new int[]{inst + (Jam.male ? Cast.MALE : 0)}).getFirst());
            mineNext = -1;
        }
    }

    private List<Turn> line(List<Cast.Job> jobs) {
        List<Turn> l = new ArrayList<>();
        List<Integer> hands = new ArrayList<>();
        for (Cast.Job j : jobs) {
            if (!hands.contains(j.part())) hands.add(j.part());
            int hand = OWN + hands.indexOf(j.part()) % HANDS * SLOTS;
            for (Ev ev : parts.get(j.part())) if (ev.ms >= j.from() && ev.ms < j.to() && ev.note.pitch() >= j.lo() && ev.note.pitch() <= j.hi()) l.add(new Turn(ev, j.part(), j.rank(), hand + ev.slot));
        }
        l.sort(java.util.Comparator.comparingInt(t -> t.ev.ms));
        return l;
    }

    private static int sound(LivingEntity e) { return e.getVehicle() instanceof Stand t && t.kind() == Stand.UPRIGHT ? Band.UPRIGHT : 0; }

    void frame(double ms, long started) {
        boolean jump = started != start || ms < last - 400 || ms > last + 700;
        start = started;
        last = ms;
        for (Seat s : seats) {
            List<Turn> l = s.line;
            if (jump || s.next < 0) {
                PlayState p = jump ? s.state() : null;
                if (p != null) for (int v = OWN; v < p.voice.length; v++) p.release(v, 120);
                s.next = first(l, ms - 40);
            }
            for (; s.next < l.size(); s.next++) {
                Turn t = l.get(s.next);
                int late = t.rank * 11;                                     // второй пульт дышит чуть позже первого
                if (t.ev.ms + late > ms) break;
                if (ms - t.ev.ms < 260) play(s, t);
            }
            PlayState p = s.who == null ? null : s.state();
            if (p == null || Hit.orchestra(p.inst) && p.inst != Hit.HARP && p.inst != Hit.TIMPANI && p.inst != Hit.PERCUSSION) continue;
            long now = net.minecraft.Util.getMillis();
            for (int i = s.next; i < l.size() && l.get(i).ev.ms <= ms + PlayState.AHEAD; i++) {
                Turn t = l.get(i);
                int h = Piece.hit(piece.parts.get(t.part), t.ev.note, p.inst, t.ev.slot, s.male);
                if (h >= 0) p.soon(h, now + Math.round(t.ev.ms + t.rank * 11 - ms), now);
            }
        }
        if (mine.isEmpty()) return;
        if (jump || mineNext < 0) mineNext = first(mine, ms - 40);
        for (; mineNext < mine.size() && mine.get(mineNext).ev.ms <= ms; mineNext++) {
            Turn t = mine.get(mineNext);
            if (ms - t.ev.ms > 260) continue;
            int h = Piece.hit(piece.parts.get(t.part), t.ev.note, mineInst, t.ev.slot, Jam.male);
            if (h >= 0) Jam.part(h, t.ev.len);
        }
    }

    /** Через сколько мс вступать игроку; -1 — он играет сейчас или больше нот нет. */
    int rest() {
        if (mineNext < 0 || mineNext >= mine.size() || mineNext > 0 && mine.get(mineNext - 1).ev.ms + mine.get(mineNext - 1).ev.len > last) return -1;
        return (int) (mine.get(mineNext).ev.ms - last);
    }

    private static int first(List<Turn> l, double ms) {
        int lo = 0, hi = l.size();
        while (lo < hi) {
            int m = (lo + hi) >>> 1;
            if (l.get(m).ev.ms < ms) lo = m + 1;
            else hi = m;
        }
        return lo;
    }

    /** Голоса колонок живут и без музыкантов. */
    void sound(long now) { for (Seat q : seats) if (q.who == null) q.hands.sound(now); }

    void quiet() { for (Seat q : seats) if (q.who == null) q.hands.quiet(); }

    private void play(Seat seat, Turn t) {
        LivingEntity who = seat.who;
        PlayState p = seat.state();
        if (p == null || who != null && who.isRemoved()) return;
        int h = Piece.hit(piece.parts.get(t.part), t.ev.note, p.inst, t.ev.slot, seat.male);
        if (h < 0) return;
        int len = Math.max(90, t.ev.len);
        if (Hit.orchestra(p.inst) || p.stand >= 0 && p.inst == Hit.KEYS) {
            float gain = t.rank == 0 ? 1 : t.rank == 1 ? 0.62F : 0;            // третий и дальше только водят смычком: звуку это уже ничего не даёт
            if (who != null) Band.orchestra(who, p, h, len, gain, t.rank == 0 ? 0 : 0.06F, t.slot);
            else Band.orchestra(desk.getBlockPos().getCenter().add(0, -1.2, 0), null, p, h, len, gain * desk.volume(), 0, t.slot);
        } else if (who != null) Band.strike(who, p.inst, h, len, t.rank < 2);
        else Band.play(p, desk.getBlockPos().getCenter(), null, h, len, t.rank < 2, desk);
    }

    double[] beat(double ms, boolean classic) {
        int p = piece.power(ms);
        return new double[]{Math.max(0, piece.beat(ms)), ms > 0 ? p : 0, classic ? 3 : p >= 3 ? 2 : 0, piece.beatMs(ms), piece.meter};
    }

    /** Есть ли у игрока здесь своя партия. */
    boolean mine() { return !mine.isEmpty(); }
}

package com.gruppa.client;

import com.gruppa.block.AmpBlockEntity;
import com.gruppa.entity.Person;
import com.gruppa.music.Hit;
import com.gruppa.music.Key;
import com.gruppa.music.Song;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Концерты вокруг: у каждого включённого усилителя — свои часы песни и свой состав. Ноты собираются здесь, у игрока. */
final class Show {
    private static final class Cursor {
        List<Song.Ev> part;
        int next, nextTake;
        long start = Long.MIN_VALUE;
        /** До какого мига (мс песни) ноты соло слышны в цельной записи. */
        double taken;
        boolean loud, lead;
    }

    static final class Stage {
        final AmpBlockEntity amp;
        /** Время песни, мс; идёт по настоящим часам и мягко подтягивается к игровым. */
        double ms;
        private long start = Long.MIN_VALUE, frameAt;
        private int scan;
        private boolean warned;
        final Map<Integer, Cursor> cast = new HashMap<>();
        private final List<LivingEntity> people = new ArrayList<>();
        final Beat beat = new Beat();
        // музыка с компьютера
        private final float[] now = new float[3], was = new float[3], avg = new float[3];
        private final long[] onset = new long[3];
        private boolean up;

        Stage(AmpBlockEntity a) { amp = a; }
    }

    private static final Map<AmpBlockEntity, Stage> STAGES = new HashMap<>();
    private static final Map<String, List<Song.Ev>> SOLO = new HashMap<>();
    /** Темп живой игры рядом с игроком, по каждому музыканту. */
    private static final Map<Integer, Beat> LIVE = new HashMap<>();

    static void clear() {
        STAGES.clear();
        LIVE.clear();
    }

    /** Одна гитара на всю группу: ведёт мелодию там, где она есть, в остальных тактах держит ритм. */
    private static List<Song.Ev> solo(Song s) {
        return SOLO.computeIfAbsent(s.id, k -> {
            List<Song.Ev> l = s.parts.get(Song.LEAD), out = new ArrayList<>(l);
            double bar = s.beatMs() * 4;
            java.util.Set<Integer> busy = new java.util.HashSet<>();
            for (Song.Ev e : l) busy.add((int) Math.floor((e.ms() - s.countMs + 40) / bar));
            for (Song.Ev e : s.parts.get(Song.RHYTHM)) if (!busy.contains((int) Math.floor((e.ms() - s.countMs + 40) / bar))) out.add(e);
            out.sort(Comparator.comparingInt(Song.Ev::ms));
            return List.copyOf(out);
        });
    }

    static void frame(float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        long now = Util.getMillis();
        LIVE.values().removeIf(b -> {
            b.frame(now);
            return b.power < 0.001F;
        });
        STAGES.keySet().removeIf(a -> {
            boolean gone = a.isRemoved() || !a.playing() || a.getLevel() != mc.level;
            if (gone) hush(STAGES.get(a));
            return gone;
        });
        if (mc.isPaused()) return;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        for (AmpBlockEntity a : AmpBlockEntity.CLIENT) {
            if (a.isRemoved() || !a.playing() || a.getLevel() != mc.level || Vec3.atCenterOf(a.getBlockPos()).distanceToSqr(eye) > 80 * 80) continue;
            Stage s = STAGES.computeIfAbsent(a, Stage::new);
            if (--s.scan <= 0) {
                s.scan = 12;
                cast(s, mc);
            }
            if (a.pc()) computer(s, now);
            else song(s, now, pt);
        }
    }

    private static void hush(Stage s) {
        for (LivingEntity e : s.people) {
            PlayState p = Band.of(e);
            if (p != null) p.quiet();
        }
    }

    /** Кто что играет. Живой гитарист у того же усилителя занимает место соло. */
    private static void cast(Stage s, Minecraft mc) {
        Vec3 at = Vec3.atCenterOf(s.amp.getBlockPos());
        s.people.clear();
        for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) if (e instanceof Person p && p.playing() >= 0 && p.position().distanceToSqr(at) < AmpBlockEntity.RANGE * AmpBlockEntity.RANGE && Band.amp(p.position()) == s.amp) s.people.add(p);
        s.people.sort(Comparator.comparingInt(LivingEntity::getId));
        int guests = 0, guitars = 0, bass = 0, drums = 0;
        boolean guestBass = false, guestDrums = false;
        for (AbstractClientPlayer p : mc.level.players()) if (p.position().distanceToSqr(at) < AmpBlockEntity.RANGE * AmpBlockEntity.RANGE) {
            int i = Band.instrument(p);
            if (i == Hit.GUITAR) guests++;
            guestBass |= i == Hit.BASS;
            guestDrums |= i == Hit.DRUMS;
        }
        for (LivingEntity e : s.people) if (((Person) e).playing() == Hit.GUITAR) guitars++;
        s.cast.keySet().removeIf(id -> s.people.stream().noneMatch(e -> e.getId() == id));
        Song song = s.amp.song();
        int g = 0;
        for (LivingEntity e : s.people) {
            Cursor c = s.cast.computeIfAbsent(e.getId(), i -> new Cursor());
            int inst = ((Person) e).playing();
            c.loud = true;
            c.lead = false;
            List<Song.Ev> part = null;
            if (inst == Hit.GUITAR) {
                c.lead = guitars == 1 && guests == 0 || g % 2 == 1;
                if (song != null) part = guitars == 1 && guests == 0 ? solo(song) : song.parts.get(g % 2 == 0 ? Song.RHYTHM : Song.LEAD);
                c.loud = g < 2;
                g++;
            } else if (inst == Hit.BASS) {
                if (song != null) part = song.parts.get(Song.BASS);
                c.loud = bass++ == 0;
            } else {
                if (song != null) part = song.parts.get(Song.DRUMS);
                c.loud = drums++ == 0;
            }
            if (c.part != part) {
                PlayState p = Band.of(e);
                if (p != null) p.take(null);
                c.part = part;
                c.start = Long.MIN_VALUE;
            }
            Band.warm(inst, s.amp.tone());
            if (song == null) continue;
            if (inst != Hit.DRUMS) for (int t = 0; t < 3; t++) Band.warm(inst, song.tone(t));
            if (c.lead) Band.warm(song);
        }
        if (!s.people.isEmpty()) mc.getMusicManager().stopPlaying();
        if (s.amp.pc() && !s.warned && mc.player.position().distanceToSqr(at) < 100) {
            s.warned = true;
            if (!RetroBridge.installed()) mc.player.displayClientMessage(Component.translatable("msg.gruppa.no_pc"), true);
            else if (!RetroBridge.levels(new float[3])) mc.player.displayClientMessage(Component.translatable("msg.gruppa.pc_quiet"), true);
        }
    }

    private static void song(Stage s, long now, float pt) {
        Song song = s.amp.song();
        if (song == null) return;
        double want = (s.amp.getLevel().getGameTime() - s.amp.start() + pt) * 50;
        if (s.start != s.amp.start()) {
            s.start = s.amp.start();
            s.ms = want;
        } else {
            s.ms += Math.min(250, now - s.frameAt);
            double off = want - s.ms;
            s.ms = Math.abs(off) > 180 ? want : s.ms + off * 0.03;
        }
        s.frameAt = now;
        for (LivingEntity e : s.people) {
            Cursor c = s.cast.get(e.getId());
            if (c == null || c.part == null || e.isRemoved()) continue;
            if (c.start != s.start || c.next > 0 && c.next <= c.part.size() && c.part.get(c.next - 1).ms() > s.ms + 400) {
                c.start = s.start;
                c.next = c.nextTake = 0;
                c.taken = -1;
                while (c.next < c.part.size() && c.part.get(c.next).ms() < s.ms - 40) c.next++;
                PlayState p = Band.of(e);
                if (p != null) p.take(null);
            }
            if (c.lead) while (c.nextTake < song.takes.size() && song.takes.get(c.nextTake).ms() <= s.ms) {
                Song.Take t = song.takes.get(c.nextTake++);
                if (c.loud && s.ms - t.ms() < 120 && Band.take(e, s.amp, t)) c.taken = t.ms() + t.len() - 5;
            }
            while (c.next < c.part.size() && c.part.get(c.next).ms() <= s.ms) {
                Song.Ev ev = c.part.get(c.next++);
                Band.strike(e, ((Person) e).playing(), ev.hit(), ev.len(), c.loud && s.ms - ev.ms() < 220 && !(ev.taken() && ev.ms() < c.taken));
            }
        }
    }

    /** Группа под музыку с компьютера: низ — бочка и бас, середина — гитара и малый, верх — тарелки. */
    private static void computer(Stage s, long t) {
        s.beat.frame(t);
        if (!RetroBridge.levels(s.now)) return;
        Minecraft mc = Minecraft.getInstance();
        for (int b = 0; b < 3; b++) {
            float v = s.now[b];
            boolean hit = v > s.avg[b] * 1.18F + 0.05F && v > s.was[b] + 0.015F && t - s.onset[b] > (b == 0 ? 200 : 150);
            s.avg[b] += (v - s.avg[b]) * 0.03F;
            s.was[b] += (v - s.was[b]) * 0.5F;
            if (!hit) continue;
            s.onset[b] = t;
            if (b == 0) s.beat.onset(t, 1);
            for (LivingEntity e : s.people) mime(s, e, b, v);
            for (AbstractClientPlayer p : mc.level.players()) if (Band.instrument(p) >= 0 && Band.amp(p.position()) == s.amp) mime(s, p, b, v);
            if (b == 1) s.up = !s.up;
        }
    }

    private static void mime(Stage s, LivingEntity e, int band, float v) {
        int i = Band.instrument(e), n = (int) (Util.getMillis() / 1900 % 5) * 2;
        if (i == Hit.DRUMS) Band.strike(e, i, Hit.drum(band == 0 ? Hit.KICK : band == 1 ? Hit.SNARE : v > 0.8F ? Hit.CRASH : Hit.HAT, 12), 0, false);
        else if (i == Hit.BASS && band == 0) Band.strike(e, i, Hit.of(Hit.NOTE, 28 + n, 0, 0, 12, Hit.AMP), 0, false);
        else if (i == Hit.GUITAR && band == 1) Band.strike(e, i, Hit.of(s.up ? Hit.UP : Hit.DOWN, 40 + n, 0, 0, 12, Hit.AMP), 0, false);
    }

    // ---------------------------------------------------------------- для публики и подсказок
    static void live(LivingEntity e, int inst, int hit) {
        int k = inst == Hit.DRUMS ? Hit.drumKind(hit) : Hit.kind(hit);
        if (inst != Hit.DRUMS && (k == Hit.CUT || k == Hit.BEND)) return;
        LIVE.computeIfAbsent(e.getId(), i -> new Beat()).onset(Util.getMillis(), inst != Hit.DRUMS || k == Hit.KICK || k == Hit.SNARE || k == Hit.CHINA ? 1 : 0.4F);
    }

    /** Доли и сила музыки в этом месте: {доли, сила 0..3}; null — музыки нет. */
    static double[] beat(Vec3 at) {
        Stage best = null;
        double d = 40 * 40;
        for (Stage s : STAGES.values()) {
            double q = Vec3.atCenterOf(s.amp.getBlockPos()).distanceToSqr(at);
            if (q < d) {
                d = q;
                best = s;
            }
        }
        if (best != null) {
            Song g = best.amp.song();
            return g == null ? new double[]{best.beat.beats(), Math.min(3, 0.6 + best.beat.power)} : new double[]{(best.ms - g.countMs) / g.beatMs(), best.ms > g.lengthMs - 2400 ? 0 : g.powerAt(best.ms)};
        }
        Beat b = LIVE.values().stream().max(Comparator.comparingDouble(q -> q.power)).orElse(null);
        return b == null ? null : new double[]{b.beats(), b.power};
    }

    /** Тональность и подсказка аккорда для игрока у этого усилителя. */
    static int chord(AmpBlockEntity a) {
        Stage s = a == null ? null : STAGES.get(a);
        Song g = s == null ? null : a.song();
        return g == null ? -1 : g.chordAt(s.ms);
    }

    /** Мс от начала шага песни до сейчас и длина шестнадцатой: {прошло, шаг}; без песни — просто шаг. */
    static double[] grid(AmpBlockEntity a) {
        Stage s = a == null ? null : STAGES.get(a);
        double step = fast(a);
        if (s == null || a.song() == null) return new double[]{0, step};
        double in = (s.ms - a.song().countMs) % step;
        return new double[]{in < 0 ? in + step : in, step};
    }

    /** Через сколько мс по песне ударить в каждый барабан; больше window или никогда — -1. */
    static boolean ahead(AmpBlockEntity a, int window, float[] out) {
        java.util.Arrays.fill(out, -1);
        Stage s = a == null ? null : STAGES.get(a);
        Song g = s == null ? null : a.song();
        if (g == null) return false;
        List<Song.Ev> l = g.parts.get(Song.DRUMS);
        int lo = 0, hi = l.size();
        while (lo < hi) {
            int m = (lo + hi) >>> 1;
            if (l.get(m).ms() < s.ms) lo = m + 1;
            else hi = m;
        }
        for (; lo < l.size() && l.get(lo).ms() <= s.ms + window; lo++) {
            int k = Hit.drumKind(l.get(lo).hit());
            if (out[k] < 0) out[k] = (float) (l.get(lo).ms() - s.ms);
        }
        return true;
    }

    /** Характер барабанов: под песню, а если играют сами — плотный у большой установки, сырой у маленькой. */
    static int kit(AmpBlockEntity a, boolean big) {
        Song g = a == null ? null : a.song();
        return g != null ? g.kit : big ? 0 : 1;
    }

    /** Шаг дроби, мс: шестнадцатые песни или просто быстро. */
    static double fast(AmpBlockEntity a) {
        Song g = a == null || !STAGES.containsKey(a) ? null : a.song();
        if (g == null) return 92;
        double q = g.beatMs() / 4;
        while (q > 130) q /= 2;
        return q;
    }

    /** Сколько ждать до ближайшей доли такого шага, чтобы дробь легла в песню. */
    static double untilGrid(AmpBlockEntity a, double step) {
        Stage s = a == null ? null : STAGES.get(a);
        if (s == null || a.song() == null) return step;
        double r = step - (s.ms - a.song().countMs) % step;
        return r < step * 0.35 ? r + step : r;
    }

    static Key key(AmpBlockEntity a) { return a == null ? Key.KNOB[0] : a.key(); }

    private Show() {}
}

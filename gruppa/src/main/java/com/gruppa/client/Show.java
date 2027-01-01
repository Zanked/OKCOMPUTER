package com.gruppa.client;

import com.gruppa.block.AmpBlockEntity;
import com.gruppa.entity.Person;
import com.gruppa.ears.Score;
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
        /** Ответ beat() на этот кадр: его спрашивает каждый зритель и каждый прожектор. */
        private double[] answer;
        private long answered;
        // музыка с компьютера
        private final float[] now = new float[3], was = new float[3], avg = new float[3];
        private final long[] onset = new long[3];
        private boolean up;
        /** Разученная песня игрока; null — группа ловит ритм на ходу. */
        Score score;
        private java.nio.file.Path file;
        /** Играет ли музыка прямо сейчас и докуда сыграны барабаны, гитара и бас. */
        private boolean going, told;
        private final int[] next = new int[3];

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
        int guests = 0, guitars = 0, bass = 0, drums = 0, voices = 0, keys = 0;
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
            } else if (inst == Hit.VOICE) {
                if (song != null) part = song.parts.get(Song.VOICE);
                c.loud = voices++ == 0;
            } else if (inst == Hit.KEYS) {
                if (song != null) part = song.parts.get(Song.KEYS);
                c.loud = keys++ == 0;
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
            Band.warm(inst, inst == Hit.KEYS ? song == null ? 0 : song.keys : s.amp.tone());
            if (song == null) continue;
            if (inst < Hit.DRUMS) for (int t = 0; t < 3; t++) Band.warm(inst, song.tone(t));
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

    /** Насколько раньше звука рука идёт к струне или барабану, мс. */
    private static final double REACH = 45;

    /** Группа под музыку игрока: песню из файла она сначала разучивает и играет по памяти. */
    private static void computer(Stage s, long t) {
        java.nio.file.Path file = RetroBridge.song();
        if (!java.util.Objects.equals(file, s.file)) {
            s.file = file;
            s.score = null;
            s.told = false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (s.score == null && file != null) {
            var known = Learn.get(file);
            boolean near = mc.player.position().distanceToSqr(Vec3.atCenterOf(s.amp.getBlockPos())) < 24 * 24;
            if (known == null) {
                if (!s.told && near) mc.player.displayClientMessage(Component.translatable("msg.gruppa.learning"), true);
                s.told = true;
            } else if (known.isPresent()) {
                s.score = known.get();
                s.ms = -1e9;
                double beat = s.score.beatMs(s.score.beats[s.score.beats.length / 2]);
                if (s.told && near) mc.player.displayClientMessage(Component.translatable("msg.gruppa.learned", Math.round(60000 / beat), s.score.key.name()), true);
            } else if (s.told) {
                s.told = false;
                s.file = file;
                if (near) mc.player.displayClientMessage(Component.translatable("msg.gruppa.not_learned"), true);
            }
        }
        if (s.score == null) {
            byEar(s, t);
            return;
        }
        double at = RetroBridge.position(), last = s.ms;
        s.going = at >= 0;
        if (!s.going) return;
        if (s.scan == 6) {                                                 // следующую песню разучить заранее
            java.nio.file.Path n = RetroBridge.nextSong();
            if (n != null) Learn.get(n);
        }
        s.ms = at;
        Score g = s.score;
        List<List<Song.Ev>> parts = List.of(g.drums, g.guitar, g.bass);
        boolean jump = at < last - 30 || at > last + 500;
        float voice = g.voice(at + 30);
        for (int p = 0; p < 3; p++) {
            List<Song.Ev> l = parts.get(p);
            if (jump) s.next[p] = first(l, at + REACH);
            for (; s.next[p] < l.size() && l.get(s.next[p]).ms() <= at + REACH; s.next[p]++) play(s, p == 0 ? Hit.DRUMS : p == 1 ? Hit.GUITAR : Hit.BASS, l.get(s.next[p]), voice);
        }
        for (LivingEntity e : s.people) if (Band.instrument(e) == Hit.VOICE) sing(e, voice, t);
        for (AbstractClientPlayer p : mc.level.players()) if (idle(s, p, Hit.VOICE, t)) sing(p, voice, t);
    }

    private static void sing(LivingEntity e, float voice, long t) {
        PlayState p = Band.of(e);
        if (p == null) return;
        p.shout = voice > 0.93F;
        if (voice > 0) p.sing(0.45F + 0.55F * voice, t + 90);
    }

    /** Игрок с инструментом у этого усилителя, который сам не играет: его руки идут за песней. */
    private static boolean idle(Stage s, AbstractClientPlayer p, int inst, long t) {
        if (Band.instrument(p) != inst || Band.amp(p.position()) != s.amp) return false;
        PlayState q = Band.of(p);
        return q != null && t - q.ownAt > 4000;
    }

    /** Один удар разученной песни — всем, кто на этом инструменте. Вторая гитара в проигрышах уходит вверх по грифу. */
    private static void play(Stage s, int inst, Song.Ev ev, float voice) {
        int n = 0;
        if (inst == Hit.DRUMS && s.people.stream().noneMatch(e -> Band.instrument(e) == Hit.DRUMS)) Lights.drum(Vec3.atCenterOf(s.amp.getBlockPos()), Hit.drumKind(ev.hit()), Util.getMillis());   // барабанщика нет, а свет тарелки видит
        if (inst == Hit.GUITAR) keys(s, ev);
        for (LivingEntity e : s.people) if (Band.instrument(e) == inst) {
            int h = ev.hit();
            if (inst == Hit.GUITAR && n++ % 2 == 1 && voice == 0 && s.score.power(ev.ms()) >= 2) {
                int i = (ev.ms() / 97) % 7;
                h = Hit.of(Hit.NOTE, s.score.key.step(0, 7 + i, 40), 0, i & 3, 12, Hit.AMP);
            }
            Band.strike(e, inst, h, 0, false);
        }
        long t = Util.getMillis();
        for (AbstractClientPlayer p : Minecraft.getInstance().level.players()) if (idle(s, p, inst, t)) Band.strike(p, inst, ev.hit(), 0, false);
    }

    /** Клавишник под музыку игрока берёт тот же аккорд, что и гитара, но не на каждый её удар. */
    private static void keys(Stage s, Song.Ev ev) {
        long t = Util.getMillis();
        int c = s.score.chord(ev.ms()), pitch = c < 0 ? s.score.root(ev.ms()) : s.score.key.chordPitch(c), h = Hit.of(Hit.DOWN, Hit.KEYS_LOW + pitch, c < 0 ? 0 : s.score.key.chordQ(c), 0, 12, Hit.PIANO);
        for (LivingEntity e : s.people) if (Band.instrument(e) == Hit.KEYS) chord(e, h, t);
        for (AbstractClientPlayer p : Minecraft.getInstance().level.players()) if (idle(s, p, Hit.KEYS, t)) chord(p, h, t);
    }

    private static void chord(LivingEntity e, int hit, long t) {
        PlayState q = Band.of(e);
        if (q != null && t - q.lastHit > 210) Band.strike(e, Hit.KEYS, hit, 0, false);
    }

    /** Номер первого удара не раньше ms. */
    private static int first(List<Song.Ev> l, double ms) {
        int lo = 0, hi = l.size();
        while (lo < hi) {
            int m = (lo + hi) >>> 1;
            if (l.get(m).ms() < ms) lo = m + 1;
            else hi = m;
        }
        return lo;
    }

    /** Песня из сети или ещё не разучена: низ — бочка и бас, середина — гитара и малый, верх — тарелки. */
    private static void byEar(Stage s, long t) {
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
            for (AbstractClientPlayer p : mc.level.players()) if (idle(s, p, Band.instrument(p), t)) mime(s, p, b, v);
            if (b == 1) s.up = !s.up;
        }
    }

    private static void mime(Stage s, LivingEntity e, int band, float v) {
        int i = Band.instrument(e), n = (int) (Util.getMillis() / 1900 % 5) * 2;
        if (i == Hit.DRUMS) Band.strike(e, i, Hit.drum(band == 0 ? Hit.KICK : band == 1 ? Hit.SNARE : v > 0.8F ? Hit.CRASH : Hit.HAT, 12), 0, false);
        else if (i == Hit.BASS && band == 0) Band.strike(e, i, Hit.of(Hit.NOTE, 28 + n, 0, 0, 12, Hit.AMP), 0, false);
        else if (i == Hit.VOICE && band == 1) sing(e, 0.7F, Util.getMillis() + 200);
        else if (i == Hit.KEYS && band == 1) Band.strike(e, i, Hit.of(Hit.DOWN, Hit.KEYS_LOW + n, 0, 0, 12, Hit.PIANO), 0, false);
        else if (i == Hit.GUITAR && band == 1) Band.strike(e, i, Hit.of(s.up ? Hit.UP : Hit.DOWN, 40 + n, 0, 0, 12, Hit.AMP), 0, false);
    }

    // ---------------------------------------------------------------- для публики и подсказок
    static void live(LivingEntity e, int inst, int hit) {
        int k = inst == Hit.DRUMS ? Hit.drumKind(hit) : Hit.kind(hit);
        if (inst != Hit.DRUMS && (k == Hit.CUT || k == Hit.BEND)) return;
        Beat b = LIVE.computeIfAbsent(e.getId(), i -> new Beat());
        b.where = e.position();
        b.onset(Util.getMillis(), inst != Hit.DRUMS || k == Hit.KICK || k == Hit.SNARE || k == Hit.CHINA ? 1 : 0.4F);
    }

    /** Музыка в этом месте: {доли, сила 0..3, настроение (см. Song.mood), длина доли в мс}; null — музыки нет. */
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
            long now = Util.getMillis();
            if (best.answer != null && best.answered == now) return best.answer;
            best.answered = now;
            Song g = best.amp.song();
            if (best.score != null && best.amp.pc()) return best.answer = new double[]{best.score.beat(best.ms) - best.score.first, best.going ? best.score.power(best.ms) : 0, best.score.mood(), best.score.beatMs(best.ms)};
            return best.answer = g == null ? new double[]{best.beat.beats(), Math.min(3, 0.6 + best.beat.power), mood(best.amp), best.beat.ms()}
                : new double[]{(best.ms - g.countMs) / g.beatMs(), best.ms > g.lengthMs - 2400 ? 0 : g.powerAt(best.ms), g.mood, g.beatMs()};
        }
        double[] tape = Tape.beat(at);
        if (tape != null) return tape;
        Beat b = null;
        for (Beat q : LIVE.values()) if (q.where.distanceToSqr(at) < 40 * 40 && (b == null || q.power > b.power)) b = q;
        return b == null ? null : new double[]{b.beats(), b.power, mood(Band.amp(b.where)), b.ms()};
    }

    /** Настроение музыки, у которой нет нот: его выдаёт звук усилителя. */
    static int mood(AmpBlockEntity a) { return a != null && a.tone() >= com.gruppa.music.Tone.PUNK.ordinal() ? 2 : 0; }

    /** Играет ли рядом песня с усилителя (портастудия при ней молчит). */
    static boolean busy(Vec3 at) {
        for (Stage s : STAGES.values()) if (Vec3.atCenterOf(s.amp.getBlockPos()).distanceToSqr(at) < 32 * 32 && (s.amp.song() != null || s.going || s.beat.power > 0.2F)) return true;
        return false;
    }

    /** Шестнадцатая у игрока под ногами, мс, или 0. */
    static double stepHere() {
        var p = Minecraft.getInstance().player;
        return p == null ? 0 : step(Band.amp(p.position()));
    }

    /** Разученная песня игрока, если она сейчас идёт у этого усилителя. */
    private static Score score(Stage s) { return s != null && s.amp.pc() && s.going ? s.score : null; }

    /** Подсказка аккорда для игрока у этого усилителя: номер клавиши или -1. */
    static int chord(AmpBlockEntity a) {
        Stage s = a == null ? null : STAGES.get(a);
        Score r = score(s);
        if (r != null) return r.chord(s.ms);
        Song g = s == null ? null : a.song();
        return g == null ? -1 : g.chordAt(s.ms);
    }

    /** Место в песне в шестнадцатых от сильной доли; NaN — песни рядом нет. */
    static double place(AmpBlockEntity a) {
        Stage s = a == null ? null : STAGES.get(a);
        Score r = score(s);
        if (r != null) return (r.beat(s.ms) - r.first) * 4;
        Song g = s == null ? null : a.song();
        return g == null ? Tape.place() : (s.ms - g.countMs) / g.beatMs() * 4;
    }

    /** Шестнадцатая песни, мс, или 0. */
    static double step(AmpBlockEntity a) {
        Stage s = a == null ? null : STAGES.get(a);
        Score r = score(s);
        if (r != null) return r.beatMs(s.ms) / 4;
        Song g = s == null ? null : a.song();
        return g == null ? Tape.step() : g.beatMs() / 4;
    }

    /** Мс от начала шага песни до сейчас и длина шестнадцатой: {прошло, шаг}; без песни — просто шаг. */
    static double[] grid(AmpBlockEntity a) {
        double step = fast(a), at = place(a);
        if (Double.isNaN(at)) return new double[]{0, step};
        double in = at * step(a) % step;
        return new double[]{in < 0 ? in + step : in, step};
    }

    /** Через сколько мс по песне ударить в каждый барабан; больше window или никогда — -1. */
    static boolean ahead(AmpBlockEntity a, int window, float[] out) {
        java.util.Arrays.fill(out, -1);
        Stage s = a == null ? null : STAGES.get(a);
        Score r = score(s);
        Song g = s == null ? null : a.song();
        if (g == null && r == null) return false;
        List<Song.Ev> l = r != null ? r.drums : g.parts.get(Song.DRUMS);
        for (int i = first(l, s.ms); i < l.size() && l.get(i).ms() <= s.ms + window; i++) {
            int k = Hit.drumKind(l.get(i).hit());
            if (out[k] < 0) out[k] = (float) (l.get(i).ms() - s.ms);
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
        double q = step(a);
        if (q <= 0) return 92;
        while (q > 130) q /= 2;
        return q;
    }

    /** Сколько ждать до ближайшей доли такого шага, чтобы дробь легла в песню. */
    static double untilGrid(AmpBlockEntity a, double step) {
        double at = place(a);
        if (Double.isNaN(at)) return step;
        double r = step - (at * step(a) % step + step) % step;
        return r < step * 0.35 ? r + step : r;
    }

    static Key key(AmpBlockEntity a) {
        if (a == null) return Key.KNOB[0];
        Score r = score(STAGES.get(a));
        return r != null ? r.key : a.key();
    }

    private Show() {}
}

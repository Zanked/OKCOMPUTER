package com.soundgarden.client;

import com.soundgarden.block.DeskBlockEntity;
import com.soundgarden.entity.Person;
import com.soundgarden.ears.Score;
import com.soundgarden.motion.Trick;
import com.soundgarden.music.Hit;
import com.soundgarden.music.Key;
import com.soundgarden.music.Piece;
import com.soundgarden.music.Song;
import com.soundgarden.music.Tune;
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

    /** Чего не хватает группе, играют колонки: партия без музыканта. */
    private static final class Ghost {
        final Cursor c = new Cursor();
        final PlayState s = new PlayState();

        Ghost(int part) {
            s.inst = INST[part];
            s.big = true;
            s.pan = part == Song.RHYTHM ? -0.7F : part == Song.LEAD ? 0.6F : part == Song.KEYS ? 0.35F : 0;
            c.loud = true;
            c.lead = part == Song.LEAD;
        }
    }

    /** Чем играют каждую партию песни. */
    private static final int[] INST = {Hit.GUITAR, Hit.GUITAR, Hit.BASS, Hit.DRUMS, Hit.VOICE, Hit.KEYS};

    static final class Stage {
        private final Ghost[] ghosts = new Ghost[Song.PARTS];
        final DeskBlockEntity desk;
        /** Время песни, мс; идёт по настоящим часам и мягко подтягивается к игровым. */
        double ms;
        private long start = Long.MIN_VALUE, frameAt;
        private int scan;
        private boolean warned;
        final Map<Integer, Cursor> cast = new HashMap<>();
        final List<LivingEntity> people = new ArrayList<>();
        /** Ответ beat() на этот кадр: его спрашивает каждый зритель и каждый прожектор. */
        private double[] answer;
        private long answered;
        /** Ноты для оркестра и кто их играет. */
        Pit pit;
        /** Запись игрока и то, что в ней расслышали; score — null, пока песня разучивается. */
        Score score;
        private Disc disc;
        private java.nio.file.Path file;
        /** Идёт ли запись прямо сейчас и докуда сыграны барабаны, гитара и бас. */
        private boolean going, told;
        private long again, thump;
        private final int[] next = new int[3];
        /** Трюки, которые вот-вот начнутся, и до какой сильной доли уже решено, кто что сделает. */
        private final List<Plan> plans = new ArrayList<>();
        private double planned = Double.NaN, planMs;
        private boolean ended;

        Stage(DeskBlockEntity a) { desk = a; }
    }

    /** Этот музыкант начнёт трюк в такой миг песни. */
    private record Plan(LivingEntity who, int kind, double at, float k, float power) {}

    private static final Map<DeskBlockEntity, Stage> STAGES = new HashMap<>();
    private static final Map<String, List<Song.Ev>> SOLO = new HashMap<>();
    /** Темп живой игры рядом с игроком, по каждому музыканту. */
    private static final Map<Integer, Beat> LIVE = new HashMap<>();

    static void clear() {
        STAGES.values().forEach(Show::stop);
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
            if (gone) {
                hush(STAGES.get(a));
                stop(STAGES.get(a));
            }
            return gone;
        });
        for (Stage s : STAGES.values()) {
            for (Ghost g : s.ghosts) if (g != null) g.s.sound(now);
            if (s.pit != null) s.pit.sound(now);
        }
        if (mc.isPaused()) return;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        for (DeskBlockEntity a : DeskBlockEntity.CLIENT) {
            if (a.isRemoved() || !a.playing() || a.getLevel() != mc.level || Vec3.atCenterOf(a.getBlockPos()).distanceToSqr(eye) > 80 * 80) continue;
            Stage s = STAGES.computeIfAbsent(a, Stage::new);
            if (--s.scan <= 0) {
                s.scan = 12;
                cast(s, mc);
            }
            Tune t = a.tune();
            if (t != null && !t.notes()) {
                unpit(s);
                record(s, t, now, pt);
                if (s.going && s.score != null) tricks(s, now);
                continue;
            }
            stop(s);
            java.util.Optional<Piece> own = t == null ? null : Library.piece(t);
            Piece piece = t == null ? a.piece() : own == null ? null : own.orElse(null);
            if (t != null && piece == null) wait(s, t, own != null);
            if (piece == null) {
                unpit(s);
                song(s, now, pt);
                if (a.song() != null) tricks(s, now);
            } else {
                if (s.pit == null || s.pit.piece != piece) {
                    hush(s);
                    s.pit = new Pit(piece);
                    s.scan = 0;
                }
                clock(s, now, pt);
                s.pit.frame(s.ms, s.start);
            }
        }
    }

    private static void stop(Stage s) {
        if (s.disc != null) s.disc.end();
        s.disc = null;
        s.score = null;
        s.file = null;
        s.going = false;
    }

    /** Файл ещё в пути: сказать, сколько приехало, или что его не достать. */
    private static void wait(Stage s, Tune t, boolean bad) {
        Minecraft mc = Minecraft.getInstance();
        if (s.scan != 11 || mc.player.position().distanceToSqr(Vec3.atCenterOf(s.desk.getBlockPos())) > 24 * 24) return;
        float p = Library.progress(t);
        if (bad || p < 0) {
            if (!s.warned) mc.player.displayClientMessage(Component.translatable("msg.soundgarden.lost", t.title()), true);
            s.warned = true;
        } else if (p > 0) mc.player.displayClientMessage(Component.translatable("msg.soundgarden.loading", t.title(), Math.round(p * 100)), true);
    }

    private static void unpit(Stage s) {
        if (s.pit != null) s.pit.quiet();
        s.pit = null;
    }

    private static void hush(Stage s) {
        for (LivingEntity e : s.people) {
            PlayState p = Band.of(e);
            if (p != null) p.quiet();
        }
        for (int i = 0; i < s.ghosts.length; i++) ghost(s, i, null);
        if (s.pit != null) s.pit.quiet();
    }

    /** Партию без музыканта — колонкам; null — больше не нужно. */
    private static void ghost(Stage s, int part, List<Song.Ev> line) {
        Ghost g = s.ghosts[part];
        if (line == null) {
            if (g != null) g.s.quiet();
            s.ghosts[part] = null;
            return;
        }
        if (g == null) s.ghosts[part] = g = new Ghost(part);
        if (g.c.part == line) return;
        g.s.quiet();
        g.c.part = line;
        g.c.start = Long.MIN_VALUE;
    }

    /** Кто что играет. Живой гитарист у того же усилителя занимает место соло. */
    private static void cast(Stage s, Minecraft mc) {
        Vec3 at = Vec3.atCenterOf(s.desk.getBlockPos());
        s.people.clear();
        for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) if (e instanceof Person p && p.playing() >= 0 && p.position().distanceToSqr(at) < s.desk.range() * s.desk.range() && Band.desk(p.position()) == s.desk) s.people.add(p);
        s.people.sort(Comparator.comparingInt(LivingEntity::getId));
        Vec3 mate = null;
        for (LivingEntity e : s.people) if (Band.instrument(e) == Hit.GUITAR) mate = e.position();
        for (LivingEntity e : s.people) if (Band.instrument(e) == Hit.VOICE && Band.of(e) != null) Band.of(e).mate = mate;
        if (s.pit != null) {
            for (int i = 0; i < s.ghosts.length; i++) ghost(s, i, null);
            s.pit.cast(s);
            s.cast.clear();
            if (!s.people.isEmpty()) mc.getMusicManager().stopPlaying();
            return;
        }
        int guests = 0, guitars = 0, bass = 0, drums = 0, voices = 0, keys = 0;
        boolean guestBass = false, guestDrums = false, guestVoice = false, guestKeys = false;
        for (AbstractClientPlayer p : mc.level.players()) if (p.position().distanceToSqr(at) < s.desk.range() * s.desk.range()) {
            int i = Band.instrument(p);
            if (i == Hit.GUITAR) guests++;
            guestBass |= i == Hit.BASS;
            guestDrums |= i == Hit.DRUMS;
            guestVoice |= i == Hit.VOICE;
            guestKeys |= i == Hit.KEYS;
        }
        for (LivingEntity e : s.people) if (((Person) e).playing() == Hit.GUITAR) guitars++;
        s.cast.keySet().removeIf(id -> s.people.stream().noneMatch(e -> e.getId() == id));
        Song song = s.desk.song();
        int g = 0;
        for (LivingEntity e : s.people) {
            int inst = ((Person) e).playing();
            if (Hit.orchestra(inst) || inst == Hit.BATON) continue;         // в рок-песне скрипкам партий нет
            Cursor c = s.cast.computeIfAbsent(e.getId(), i -> new Cursor());
            c.loud = true;
            c.lead = false;
            List<Song.Ev> part = null;
            if (inst == Hit.GUITAR) {
                c.lead = guitars == 1 && guests == 0 || g % 2 == 1;
                if (song != null) part = guitars == 1 && guests == 0 ? solo(song) : song.parts.get(g % 2 == 0 ? Song.RHYTHM : Song.LEAD);
                PlayState q = Band.of(e);
                if (q != null) q.pan = guitars == 1 ? 0 : g % 2 == 0 ? -0.6F : 0.6F;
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
            Band.warm(inst, inst == Hit.KEYS ? song == null ? 0 : song.keys : inst == Hit.BASS ? Band.bass(s.desk) : s.desk.tone());
            if (song == null) continue;
            if (inst == Hit.GUITAR) for (int t = 0; t < 3; t++) Band.warm(inst, song.tone(t));
            if (inst == Hit.BASS) Band.warm(inst, song.loudBass);
            if (c.lead) Band.warm(song);
        }
        boolean full = song != null && Speakers.linked(s.desk);             // с колонками песня звучит целиком, даже если музыкантов мало
        boolean[] busy = {guitars > 0, guitars > 0 || guests > 0, bass > 0 || guestBass, drums > 0 || guestDrums, voices > 0 || guestVoice, keys > 0 || guestKeys};
        for (int i = 0; i < Song.PARTS; i++) {
            boolean on = full && !busy[i];
            ghost(s, i, on ? song.parts.get(i) : null);
            if (!on) continue;
            int k = INST[i];
            if (k != Hit.GUITAR) Band.warm(k, k == Hit.KEYS ? song.keys : k == Hit.BASS ? song.bass : 0);
            else for (int t = 0; t < 3; t++) Band.warm(k, song.tone(t));
            if (k == Hit.BASS) Band.warm(k, song.loudBass);
            if (i == Song.LEAD) Band.warm(song);
        }
        if (!s.people.isEmpty()) mc.getMusicManager().stopPlaying();
    }

    /** Часы песни: идут по настоящему времени и мягко подтягиваются к игровому. */
    private static void clock(Stage s, long now, float pt) {
        double want = (s.desk.getLevel().getGameTime() - s.desk.start() + pt) * 50;
        if (s.start != s.desk.start()) {
            s.start = s.desk.start();
            s.ms = want;
        } else {
            s.ms += Math.min(250, now - s.frameAt);
            double off = want - s.ms;
            s.ms = Math.abs(off) > 180 ? want : s.ms + off * 0.03;
        }
        s.frameAt = now;
    }

    private static void song(Stage s, long now, float pt) {
        Song song = s.desk.song();
        if (song == null) return;
        clock(s, now, pt);
        for (LivingEntity e : s.people) {
            Cursor c = s.cast.get(e.getId());
            if (c != null && c.part != null && !e.isRemoved()) line(s, song, c, e, Band.of(e));
        }
        for (Ghost g : s.ghosts) if (g != null) line(s, song, g.c, null, g.s);
    }

    /** Сыграть всё, чему пора: музыкантом или, если его нет, колонками. */
    private static void line(Stage s, Song song, Cursor c, LivingEntity e, PlayState p) {
        if (c.start != s.start || c.next > 0 && c.next <= c.part.size() && c.part.get(c.next - 1).ms() > s.ms + 400) {
            c.start = s.start;
            c.next = c.nextTake = 0;
            c.taken = -1;
            while (c.next < c.part.size() && c.part.get(c.next).ms() < s.ms - 40) c.next++;
            if (p != null) p.take(null);
        }
        Vec3 at = Vec3.atCenterOf(s.desk.getBlockPos());
        if (c.lead) while (c.nextTake < song.takes.size() && song.takes.get(c.nextTake).ms() <= s.ms) {
            Song.Take t = song.takes.get(c.nextTake++);
            if (c.loud && s.ms - t.ms() < 120 && Band.take(p, e == null ? at : e.position(), s.desk, t)) c.taken = t.ms() + t.len() - 5;
        }
        while (c.next < c.part.size() && c.part.get(c.next).ms() <= s.ms) {
            Song.Ev ev = c.part.get(c.next++);
            boolean loud = c.loud && s.ms - ev.ms() < 220 && !(ev.taken() && ev.ms() < c.taken);
            if (e != null) Band.strike(e, ((Person) e).playing(), ev.hit(), ev.len(), loud);
            else if (loud) Band.play(p, at, null, ev.hit(), ev.len(), true, s.desk);
        }
        if (e == null || p == null) return;
        // что играть дальше, музыкант знает заранее: руки уже едут туда
        long now = Util.getMillis();
        if (p.inst == Hit.VOICE) {
            int i = c.next;
            while (i < c.part.size() && Hit.kind(c.part.get(i).hit()) == Hit.CUT) i++;
            p.singAt = i < c.part.size() ? now + (long) (c.part.get(i).ms() - s.ms) : Long.MAX_VALUE;
        } else for (int i = c.next; i < c.part.size() && c.part.get(i).ms() <= s.ms + PlayState.AHEAD; i++) p.soon(c.part.get(i).hit(), now + Math.round(c.part.get(i).ms() - s.ms), now);
    }

    /** Насколько раньше звука рука касается струны или барабана, мс: картинка на экране чуть запаздывает. */
    private static final double REACH = 16;

    /** Группа под запись игрока: играет сам файл, а музыканты его сначала разучивают и ведут руками по памяти. */
    private static void record(Stage s, Tune tune, long t, float pt) {
        Minecraft mc = Minecraft.getInstance();
        java.nio.file.Path file = Library.file(tune);
        if (file == null) {
            wait(s, tune, false);
            return;
        }
        if (!file.equals(s.file)) {
            stop(s);
            s.file = file;
            s.told = false;
        }
        boolean near = mc.player.position().distanceToSqr(Vec3.atCenterOf(s.desk.getBlockPos())) < 24 * 24;
        double want = (s.desk.getLevel().getGameTime() - s.desk.start() + pt) * 50;
        if (s.disc != null && (s.disc.dead() || s.start != s.desk.start())) {
            s.disc.end();
            s.disc = null;
        }
        double at = s.disc == null ? -1 : s.disc.position(t);
        if (at >= 0 && Math.abs(want - at) > 2500) {                         // игра надолго подвисла — встать на место
            s.disc.end();
            s.disc = null;
            at = -1;
        }
        if (s.disc == null && want >= 0 && want < tune.ms() - 300 && t > s.again) {
            s.again = t + 1500;
            s.start = s.desk.start();
            s.disc = new Disc(file, s.desk, want < 600 ? 0 : (int) want);
            mc.getMusicManager().stopPlaying();
            mc.getSoundManager().play(s.disc);
        }
        var known = Learn.get(file);
        if (s.score != null && known != null && known.isPresent() && known.get() != s.score) {   // дослушали или игрок поправил
            if (known.get().deep && !s.score.deep && near && !s.people.isEmpty()) mc.player.displayClientMessage(Component.translatable("msg.soundgarden.heard"), true);
            s.score = known.get();
            s.ms = -1e9;
        }
        if (s.score == null) {
            if (known == null) {
                if (!s.told && near && !s.people.isEmpty()) mc.player.displayClientMessage(Component.translatable("msg.soundgarden.learning"), true);
                s.told = true;
            } else if (known.isPresent()) {
                s.score = known.get();
                s.ms = -1e9;
                double beat = s.score.beatMs(s.score.beats[s.score.beats.length / 2]);
                if (s.told && near && !s.people.isEmpty()) mc.player.displayClientMessage(Component.translatable("msg.soundgarden.learned", Math.round(60000 / beat), s.score.key.name()), true);
            } else if (s.told) {
                s.told = false;
                if (near && !s.people.isEmpty()) mc.player.displayClientMessage(Component.translatable("msg.soundgarden.not_learned"), true);
            }
        }
        s.going = at >= 0;
        if (s.going && s.score == null && t - s.thump > 480 && Speakers.linked(s.desk)) {   // ещё не расслышали — диффузоры просто дышат
            s.thump = t;
            Speakers.pulse(s.desk.getBlockPos().getCenter(), 0.5F);
        }
        if (!s.going || s.score == null) return;
        double last = s.ms;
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
        int guitar = 0;
        for (LivingEntity e : s.people) {
            int i = Band.instrument(e);
            if (i == Hit.VOICE || i == Hit.OPERA) sing(s, e, voice, t);
            else soon(s, e, i, parts, t, i == Hit.GUITAR && guitar++ % 2 == 1 && !g.deep);
        }
        for (AbstractClientPlayer p : mc.level.players()) {
            int i = Band.instrument(p);
            if (i < 0 || !idle(s, p, i, t)) continue;
            if (i == Hit.VOICE) sing(s, p, voice, t);
            else soon(s, p, i, parts, t, false);
        }
    }

    /** Показать рукам ближайшие ноты разученной песни. Вторая гитара играет своё: о нём заранее не узнать. */
    private static void soon(Stage s, LivingEntity e, int inst, List<List<Song.Ev>> parts, long t, boolean own) {
        int k = inst == Hit.DRUMS ? 0 : inst == Hit.GUITAR ? 1 : inst == Hit.BASS ? 2 : -1;
        PlayState p = k < 0 || own ? null : Band.of(e);
        if (p == null) return;
        List<Song.Ev> l = parts.get(k);
        for (int i = s.next[k]; i < l.size() && l.get(i).ms() <= s.ms + REACH + PlayState.AHEAD; i++) p.soon(l.get(i).hit(), t + Math.round(l.get(i).ms() - s.ms - REACH), t);
    }

    private static void sing(Stage s, LivingEntity e, float voice, long t) {
        PlayState p = Band.of(e);
        if (p == null) return;
        p.singAt = voice == 0 && s.score.voice(s.ms + 800) > 0 ? t + 800 : Long.MAX_VALUE;
        p.shout = voice > 0.93F;
        if (voice > 0) p.sing(0.45F + 0.55F * voice, t + 90);
    }

    /** Игрок с инструментом у этого усилителя, который сам не играет: его руки идут за песней. */
    private static boolean idle(Stage s, AbstractClientPlayer p, int inst, long t) {
        if (Band.instrument(p) != inst || Band.desk(p.position()) != s.desk) return false;
        PlayState q = Band.of(p);
        return q != null && t - q.ownAt > 4000;
    }

    /** Один удар разученной песни — всем, кто на этом инструменте. Вторая гитара в проигрышах уходит вверх по грифу. */
    private static void play(Stage s, int inst, Song.Ev ev, float voice) {
        int n = 0;
        Speakers.pulse(s.desk.getBlockPos().getCenter(), inst == Hit.DRUMS ? Speakers.drum(Hit.drumKind(ev.hit())) : inst == Hit.BASS ? 0.6F : 0.15F);
        if (inst == Hit.DRUMS && s.people.stream().noneMatch(e -> Band.instrument(e) == Hit.DRUMS)) Lights.drum(Vec3.atCenterOf(s.desk.getBlockPos()), Hit.drumKind(ev.hit()), Util.getMillis());   // барабанщика нет, а свет тарелки видит
        if (inst == Hit.GUITAR) keys(s, ev);
        orchestra(s, inst, ev);
        for (LivingEntity e : s.people) if (Band.instrument(e) == inst) {
            int h = ev.hit();
            if (inst == Hit.GUITAR && !s.score.deep && n++ % 2 == 1 && voice == 0 && s.score.power(ev.ms()) >= 2) {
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

    /** Оркестр под запись: смычки и духовые ведут аккорд, низ идёт за басом, ударные — за барабанами. */
    private static void orchestra(Stage s, int from, Song.Ev ev) {
        long t = Util.getMillis();
        int c = s.score.chord(ev.ms()), pitch = c < 0 ? s.score.root(ev.ms()) : s.score.key.chordPitch(c);
        for (LivingEntity e : s.people) {
            int i = Band.instrument(e);
            if (!Hit.orchestra(i) || i == Hit.OPERA) continue;
            boolean drum = i == Hit.PERCUSSION || i == Hit.TIMPANI, low = i == Hit.CONTRABASS || i == Hit.TUBA || i == Hit.BASSOON;
            if (from != (drum ? Hit.DRUMS : low ? Hit.BASS : Hit.GUITAR)) continue;
            PlayState q = Band.of(e);
            if (q == null || t - q.strumAt < (drum ? 60 : 210)) continue;
            int k = Hit.drumKind(ev.hit());
            if (drum && (i == Hit.TIMPANI ? k != Hit.KICK && k != Hit.KICK2 : k == Hit.HAT || k == Hit.PEDAL)) continue;
            int note = i == Hit.PERCUSSION ? k == Hit.KICK || k == Hit.KICK2 ? Hit.BIG_DRUM : k >= Hit.CRASH && k != Hit.TOM4 && k != Hit.STICK && k != Hit.GHOST ? Hit.CYMBALS : Hit.SMALL_DRUM : i == Hit.TIMPANI ? 41 + pitch % 12 : 60 + pitch + e.getId() % 3 * 4;
            Band.orchestra(e, q, Hit.orch(Hit.NOTE, note, 0, 11), 420, 0, 0, -1);
        }
    }

    private static void chord(LivingEntity e, int hit, long t) {
        PlayState q = Band.of(e);
        if (q != null && t - q.lastHit > 210) Band.strike(e, Hit.KEYS, hit, 0, false);
    }

    /** Номер первого удара не раньше ms. */
    static int first(List<Song.Ev> l, double ms) {
        int lo = 0, hi = l.size();
        while (lo < hi) {
            int m = (lo + hi) >>> 1;
            if (l.get(m).ms() < ms) lo = m + 1;
            else hi = m;
        }
        return lo;
    }

    // ---------------------------------------------------------------- для публики и подсказок
    static void live(LivingEntity e, int inst, int hit) {
        int k = inst == Hit.DRUMS ? Hit.drumKind(hit) : Hit.kind(hit);
        if (inst != Hit.DRUMS && (k == Hit.CUT || k == Hit.BEND)) return;
        Beat b = LIVE.computeIfAbsent(e.getId(), i -> new Beat());
        b.where = e.position();
        b.classic = Hit.orchestra(inst) || e.getVehicle() instanceof com.soundgarden.entity.Stand;
        b.onset(Util.getMillis(), inst != Hit.DRUMS || k == Hit.KICK || k == Hit.SNARE || k == Hit.CHINA ? 1 : 0.4F);
    }

    /** Музыка в этом месте: {доли, сила 0..3, настроение (см. Song.mood), длина доли в мс}; null — музыки нет. */
    static double[] beat(Vec3 at) {
        Stage best = null;
        double d = 40 * 40;
        for (Stage s : STAGES.values()) {
            double q = Vec3.atCenterOf(s.desk.getBlockPos()).distanceToSqr(at);
            if (q < d) {
                d = q;
                best = s;
            }
        }
        if (best != null) return beat(best);
        double[] tape = Tape.beat(at);
        if (tape != null) return tape;
        Beat b = null;
        for (Beat q : LIVE.values()) if (q.where.distanceToSqr(at) < 40 * 40 && (b == null || q.power > b.power)) b = q;
        return b == null ? null : new double[]{b.beats(), b.power, b.classic ? 3 : mood(Band.desk(b.where)), b.ms()};
    }

    private static double[] beat(Stage s) {
        long now = Util.getMillis();
        if (s.answer != null && s.answered == now) return s.answer;
        s.answered = now;
        Song g = s.desk.song();
        boolean classic = s.desk.classic();
        if (s.pit != null) return s.answer = s.pit.beat(s.ms, classic);
        if (s.score != null) return s.answer = new double[]{s.score.beat(s.ms) - s.score.first, s.going ? s.score.power(s.ms) : 0, classic ? 3 : s.score.mood(), s.score.beatMs(s.ms), 4};
        return s.answer = g == null ? new double[]{now / 600.0, s.going ? 1 : 0, classic ? 3 : mood(s.desk), 600, 4}
            : new double[]{(s.ms - g.countMs) / g.beatMs(), s.ms > g.lengthMs - 2400 ? 0 : g.powerAt(s.ms), g.mood, g.beatMs()};
    }

    // ---------------------------------------------------------------- трюки под песню
    /** За сколько мс решается, что будет на ближайшей сильной доле: самый длинный разбег с запасом. */
    private static final double PLAN = 1750;

    /**
     * Музыканты сами решают, когда удивить: только на первой доле каждых двух тактов, по одному, а когда грянул припев —
     * все вместе. Решает песня, а не случай: у всех, кто смотрит, на сцене одно и то же.
     */
    private static void tricks(Stage s, long now) {
        if (s.ms < s.planMs - 60 || s.ms > s.planMs + 900) {                // перемотали или только начали
            s.plans.clear();
            s.planned = Double.NaN;
            s.ended = false;
        }
        s.planMs = s.ms;
        for (int i = 0; i < s.plans.size(); i++) if (s.plans.get(i).at <= s.ms) {
            Plan p = s.plans.remove(i--);
            PlayState q = p.who.isRemoved() ? null : Band.of(p.who);
            if (q != null && q.trick == null && s.ms - p.at < 250 && Trick.fits(p.kind, q.inst)) Tricks.start(q, p.kind, p.who.getId() + (int) Math.round(p.at / 1000), now - Math.round(s.ms - p.at), p.k, p.power);
        }
        if (s.people.isEmpty() || s.desk.classic()) return;
        double[] b = beat(s);
        List<Song.Ev> drums = s.score != null ? s.score.drums : s.desk.song().parts.get(Song.DRUMS);
        double end = drums.isEmpty() ? Double.MAX_VALUE : drums.getLast().ms();
        if (!s.ended && end - s.ms < PLAN && end - s.ms > 500) {            // последний удар: все, как на плакате
            s.ended = true;
            for (LivingEntity e : s.people) {
                int i = Band.instrument(e);
                plan(s, e, i == Hit.DRUMS ? Trick.CROSS : i == Hit.GUITAR ? Trick.HERO : i == Hit.KEYS ? Trick.SLAM : Trick.JUMP, i == Hit.DRUMS ? end + 420 : end, b[3], 1);
            }
        }
        double n = 8 * (Math.floor(b[0] / 8) + 1), wait = (n - b[0]) * b[3], at = s.ms + wait;
        if (n == s.planned || wait > PLAN || n <= 0 || s.ended || at > end - 2500) return;
        s.planned = n;
        if (wait < 700) return;                                            // песня только что включилась: разбежаться уже не успеть
        float will = power(s, at + 60), is = power(s, at - 120);
        boolean slow = b[2] == 1;
        int dice = Math.floorMod((int) n * 7919 + s.desk.getBlockPos().hashCode() * 31, 1000);
        if (will >= 2.5F && is < will - 0.5F && !slow) {                   // припев
            for (LivingEntity e : s.people) {
                int i = Band.instrument(e);
                int kind = i == Hit.DRUMS ? Trick.TOSS : i == Hit.KEYS ? Trick.SLAM : Trick.JUMP;
                plan(s, e, kind, at, b[3], 1);
            }
            return;
        }
        if (will < 1 || dice >= (will >= 2 ? 560 : 260) * (slow ? 0.5 : 1)) return;
        List<LivingEntity> can = new ArrayList<>();
        for (LivingEntity e : s.people) if (Band.instrument(e) <= Hit.KEYS && Band.of(e) != null && Band.of(e).stand < 0) can.add(e);
        if (can.isEmpty()) return;
        LivingEntity e = can.get(dice % can.size());
        plan(s, e, choose(s, e, dice / 7, at, will, slow), at, b[3], 0.55F + 0.1F * will);
    }

    private static void plan(Stage s, LivingEntity e, int kind, double at, double beat, float power) {
        PlayState q = Band.of(e);
        if (q == null || q.stand >= 0 || !Trick.fits(kind, q.inst)) return;
        float k = Trick.grid(kind, beat / 2);
        s.plans.add(new Plan(e, kind, at - Trick.accent(kind) * k, k, power));
    }

    private static float power(Stage s, double ms) { return s.score != null ? s.score.power(ms) : s.desk.song().powerAt(ms); }

    private static int choose(Stage s, LivingEntity e, int dice, double at, float will, boolean slow) {
        int[] from;
        switch (Band.instrument(e)) {
            case Hit.GUITAR -> {
                boolean solo = solos(s, e, at + 200);
                from = slow ? solo ? new int[]{Trick.KNEES, Trick.HERO} : new int[]{Trick.HERO}
                    : solo ? new int[]{Trick.BEHIND, Trick.KNEES, Trick.HERO, Trick.KNEES} : new int[]{Trick.MILL, Trick.SPIN, Trick.MILL, Trick.JUMP};
            }
            case Hit.BASS -> from = slow ? new int[]{Trick.HERO} : new int[]{Trick.SPIN, Trick.JUMP, Trick.HERO};
            case Hit.DRUMS -> from = new int[]{Trick.TWIRL, Trick.TOSS};
            case Hit.KEYS -> from = slow ? new int[]{Trick.GLISS} : new int[]{Trick.GLISS, Trick.TURN, Trick.FIST, Trick.SLAM};
            default -> from = silent(s, at - 1250, at + 550) ? new int[]{Trick.MIC, Trick.TURN} : slow || will < 2 ? new int[]{Trick.KNEES} : new int[]{Trick.JUMP, Trick.KNEES, Trick.TURN};
        }
        return from[dice % from.length];
    }

    /** Молчит ли певец всё это время: микрофон подбрасывают только в паузе. */
    private static boolean silent(Stage s, double from, double to) {
        if (s.score != null) {
            for (double t = from; t < to; t += 40) if (s.score.voice(t) > 0) return false;
            return true;
        }
        List<Song.Ev> l = s.desk.song().parts.get(Song.VOICE);
        for (int i = Math.max(0, first(l, from) - 1); i < l.size() && l.get(i).ms() < to; i++) {
            Song.Ev ev = l.get(i);
            if (Hit.kind(ev.hit()) != Hit.CUT && (ev.ms() >= from || ev.ms() + (ev.len() > 0 ? ev.len() : 1500) > from)) return false;
        }
        return true;
    }

    /** Ведёт ли этот гитарист в этот миг соло. */
    private static boolean solos(Stage s, LivingEntity e, double at) {
        if (s.score != null) return s.score.power(at) >= 2 && silent(s, at - 300, at + 2000);
        Cursor c = s.cast.get(e.getId());
        if (c == null || !c.lead) return false;
        for (Song.Take t : s.desk.song().takes) if (t.ms() <= at && t.ms() + t.len() > at + 1500) return true;
        return false;
    }

    /** Настроение музыки, у которой нет нот: его выдаёт звук усилителя. */
    static int mood(DeskBlockEntity a) { return a != null && a.tone() >= com.soundgarden.music.Tone.PUNK.ordinal() ? 2 : 0; }

    /** Играет ли рядом песня с усилителя (портастудия при ней молчит). */
    static boolean busy(Vec3 at) {
        for (Stage s : STAGES.values()) if (Vec3.atCenterOf(s.desk.getBlockPos()).distanceToSqr(at) < 32 * 32 && (s.desk.song() != null || s.going || s.pit != null)) return true;
        return false;
    }

    /** Шестнадцатая у игрока под ногами, мс, или 0. */
    static double stepHere() {
        var p = Minecraft.getInstance().player;
        return p == null ? 0 : step(Band.desk(p.position()));
    }

    /** Разученная песня игрока, если она сейчас идёт у этого усилителя. */
    private static Score score(Stage s) { return s != null && s.going ? s.score : null; }

    /** Разбор записи, которая стоит на усилителе, — для поправок; null — записи нет или её ещё учат. */
    static Score heard(DeskBlockEntity a) {
        Stage s = a == null ? null : STAGES.get(a);
        return s == null ? null : s.score;
    }

    static java.nio.file.Path file(DeskBlockEntity a) {
        Stage s = a == null ? null : STAGES.get(a);
        return s == null ? null : s.file;
    }

    /** Разбор с настоящими нотами, если его можно играть прямо сейчас; null — держим просто ритм. */
    static Score real(DeskBlockEntity a) {
        Score r = score(a == null ? null : STAGES.get(a));
        return r != null && r.deep && !Learn.fix(file(a)).beat() ? r : null;
    }

    /** Место в записи, мс. */
    static double time(DeskBlockEntity a) { return STAGES.get(a).ms; }

    /** Подсказка аккорда для игрока у этого усилителя: номер клавиши или -1. */
    static int chord(DeskBlockEntity a) {
        Stage s = a == null ? null : STAGES.get(a);
        Score r = score(s);
        if (r != null) return r.chord(s.ms);
        if (s != null && s.pit != null) return s.pit.piece.chord(s.ms);
        Song g = s == null ? null : a.song();
        return g == null ? -1 : g.chordAt(s.ms);
    }

    /** Место в песне в шестнадцатых от сильной доли; NaN — песни рядом нет. */
    static double place(DeskBlockEntity a) {
        Stage s = a == null ? null : STAGES.get(a);
        Score r = score(s);
        if (r != null) return (r.beat(s.ms) - r.first) * 4;
        if (s != null && s.pit != null) return s.pit.piece.beat(s.ms) * 4;
        Song g = s == null ? null : a.song();
        return g == null ? Tape.place() : (s.ms - g.countMs) / g.beatMs() * 4;
    }

    /** Шестнадцатая песни, мс, или 0. */
    static double step(DeskBlockEntity a) {
        Stage s = a == null ? null : STAGES.get(a);
        Score r = score(s);
        if (r != null) return r.beatMs(s.ms) / 4;
        if (s != null && s.pit != null) return s.pit.piece.beatMs(s.ms) / 4;
        Song g = s == null ? null : a.song();
        return g == null ? Tape.step() : g.beatMs() / 4;
    }

    /** Через сколько мс по песне ударить в каждый барабан; больше window или никогда — -1. */
    static boolean ahead(DeskBlockEntity a, int window, float[] out) {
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
    static int kit(DeskBlockEntity a, boolean big) {
        Song g = a == null ? null : a.song();
        return g != null ? g.kit : big ? 0 : 1;
    }

    /** Шаг дроби, мс: шестнадцатые песни или просто быстро. */
    static double fast(DeskBlockEntity a) {
        double q = step(a);
        if (q <= 0) return 92;
        while (q > 130) q /= 2;
        return q;
    }

    /** Сколько ждать до ближайшей доли такого шага, чтобы дробь легла в песню. */
    static double untilGrid(DeskBlockEntity a, double step) {
        double at = place(a);
        if (Double.isNaN(at)) return step;
        double r = step - (at * step(a) % step + step) % step;
        return r < step * 0.35 ? r + step : r;
    }

    /** Своя партия игрока в том, что сейчас звучит; null — такой нет. */
    static Pit pit(DeskBlockEntity a) {
        Stage s = a == null ? null : STAGES.get(a);
        return s == null ? null : s.pit;
    }

    static Key key(DeskBlockEntity a) {
        if (a == null) return Key.KNOB[0];
        Stage s = STAGES.get(a);
        Score r = score(s);
        return r != null ? r.key : s != null && s.pit != null ? s.pit.piece.key : a.key();
    }

    private Show() {}
}

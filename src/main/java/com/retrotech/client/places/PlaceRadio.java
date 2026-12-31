package com.retrotech.client.places;

import com.retrotech.client.music.MusicPlayer;
import com.retrotech.client.music.OggSoundInstance;
import com.retrotech.config.OsConfig;
import com.retrotech.places.Place;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.world.phys.Vec3;

/** Что слышно там, где стоит игрок: самое маленькое место из тех, где он внутри. Переходы мягкие. */
public final class PlaceRadio {
    private static final class Voice {
        final int place;
        final Place.Song song;
        final long run;
        Tune tune;
        float gain, goal;
        long born = Util.getMillis();
        int tries;

        Voice(int place, Place.Song song, long run) {
            this.place = place;
            this.song = song;
            this.run = run;
        }
    }

    /** Песня места: обе дорожки как есть, без направления — музыка заполняет зал. */
    private static final class Tune extends OggSoundInstance {
        private volatile float level;

        Tune(Path f, long ms) { super(f, ms); }
        @Override protected float level() { return Math.max(0.0001F, level); }
        @Override protected AudioStream meter(AudioStream s, long ms) { return s; }
    }

    /** Играющая сейчас и те, что затихают. */
    private static Voice cur;
    private static final List<Voice> OLD = new ArrayList<>();
    private static Place at;
    private static int tick;

    /** Место, которое сейчас слышно (для списка и подписей). */
    public static Place at() { return at; }
    public static boolean audible() { return cur != null && cur.tune != null && cur.gain > 0.02F; }

    /** Внутри важнее, чем рядом; из тех, где мы внутри, — самое маленькое. */
    private static Place find(Minecraft mc, Vec3 p) {
        Place best = null;
        double top = Double.MAX_VALUE;
        var dim = mc.level.dimension().location();
        long day = mc.level.getDayTime();
        for (Place o : ClientPlaces.all()) {
            if (!o.on || o.songs.isEmpty() || !o.dim.equals(dim)) continue;
            double e = o.edge(p.x, p.y, p.z);
            if (e > (o.room ? o.soft : 0) || !o.open(day)) continue;
            double s = e <= 0 ? o.size() : 1e12 + e;
            if (s < top) {
                top = s;
                best = o;
            }
        }
        return best;
    }

    static void tick(Minecraft mc) {
        tick++;
        if (ClientPlaces.all().isEmpty() && cur == null && OLD.isEmpty()) {
            at = null;
            return;
        }
        Vec3 p = mc.player.position().add(0, 0.9, 0);
        if (tick % 4 == 0 || at == null || ClientPlaces.get(at.id) != at) at = find(mc, p);
        long clock = ClientPlaces.clock();
        Place.Now now = at == null ? null : at.now(clock);
        float mine = OsConfig.PLACES.get() / 100F;
        if (mine <= 0) now = null;
        if (cur != null && (now == null || cur.place != at.id || cur.run != now.run() || !cur.song.key().equals(now.song().key()))) {
            cur.goal = 0;
            if (cur.tune != null) OLD.add(cur);
            cur = null;
        }
        if (now != null) {
            if (cur == null) {
                cur = new Voice(at.id, now.song(), now.run());
                Voice same = null;                                              // вышел и сразу вернулся: та же песня ещё не затихла
                for (Voice v : OLD) if (v.place == cur.place && v.run == cur.run && v.song.key().equals(cur.song.key())) same = v;
                if (same != null) {
                    OLD.remove(same);
                    cur = same;
                }
            }
            long left = now.song().seconds() * 1000L - now.ms();
            Voice v = cur;
            if (v.tune != null && Util.getMillis() - v.born > 2500 && v.tune.opened() && left > 1500 && !mc.getSoundManager().isActive(v.tune)) v.tune = null;     // движок потерял звук: сменили устройство
            if (v.tune == null && left > 400 && v.tries < 6) {
                Path f = ClientPlaces.file(v.song);
                if (f != null) {
                    v.tries++;
                    v.born = Util.getMillis();
                    v.tune = new Tune(f, now.ms() < 1200 ? 0 : now.ms() + 80);
                    if (now.ms() > 1200) v.gain = 0;
                    mc.getSoundManager().play(v.tune);
                }
            }
            v.goal = MusicPlayer.playing() ? 0 : at.level(p.x, p.y, p.z) * at.volume / 100F * mine;      // своя музыка в телефоне важнее
        }
        if (cur != null) step(cur);
        for (Iterator<Voice> i = OLD.iterator(); i.hasNext(); ) {
            Voice v = i.next();
            step(v);
            if (v.gain <= 0.002F) {
                stop(mc, v);
                i.remove();
            }
        }
        if (tick % 20 == 0 && (audible() || cur != null && cur.goal > 0)) mc.getMusicManager().stopPlaying();                 // музыка самой игры не мешает
        if (tick % 40 == 0) ahead(mc, p, clock);
    }

    /** Плавно к нужной громкости: появляется за полторы секунды, затихает за секунду. */
    private static void step(Voice v) {
        float d = v.goal - v.gain;
        v.gain += Math.max(-0.05F, Math.min(0.035F, d));
        if (v.tune != null) v.tune.level = v.gain;
    }

    /** Песню ближайших мест качаем заранее, чтобы у входа она уже была. */
    private static void ahead(Minecraft mc, Vec3 p, long clock) {
        if (OsConfig.PLACES.get() <= 0) return;
        Place near = null;
        double best = 160;
        var dim = mc.level.dimension().location();
        for (Place o : ClientPlaces.all()) {
            if (!o.on || !o.dim.equals(dim)) continue;
            Place.Now n = o.now(clock);
            if (n == null) continue;
            Place.Now next = o.now(clock + n.song().seconds() * 1000L + 1000 - n.ms());
            boolean all = known(n.song()) && (next == null || known(next.song()));
            double e = Math.max(0, o.edge(p.x, p.y, p.z));
            if (!all && e < best) {
                best = e;
                near = o;
            }
        }
        if (near == null) return;
        Place.Now n = near.now(clock);
        if (!known(n.song())) ClientPlaces.file(n.song());
        else {
            Place.Now next = near.now(clock + n.song().seconds() * 1000L + 1000 - n.ms());
            if (next != null) ClientPlaces.file(next.song());
        }
    }

    private static boolean known(Place.Song s) { return ClientPlaces.has(s); }

    private static void stop(Minecraft mc, Voice v) {
        if (v.tune == null) return;
        v.tune.cancel();
        mc.getSoundManager().stop(v.tune);
        v.tune = null;
    }

    static void reset() {
        Minecraft mc = Minecraft.getInstance();
        if (cur != null) stop(mc, cur);
        for (Voice v : OLD) stop(mc, v);
        cur = null;
        OLD.clear();
        at = null;
    }

    /** Для проверок. */
    public static String state() {
        Minecraft mc = Minecraft.getInstance();
        if (at == null) return "silence, old " + OLD.size();
        Place.Now n = at.now(ClientPlaces.clock());
        return String.format(java.util.Locale.ROOT, "%s: %s at %.1f s, gain %.2f of %.2f, sound %s, old %d, file %s", at.name, n == null ? "-" : n.song().title(), n == null ? 0 : n.ms() / 1000.0,
                cur == null ? 0 : cur.gain, cur == null ? 0 : cur.goal, cur != null && cur.tune != null && mc.getSoundManager().isActive(cur.tune), OLD.size(), cur == null || !ClientPlaces.has(cur.song) ? "-" : ClientPlaces.file(cur.song));
    }

    private PlaceRadio() {}
}

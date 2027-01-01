package com.gruppa.client;

import com.gruppa.Gruppa;
import com.gruppa.block.AmpBlockEntity;
import com.gruppa.block.DeskBlockEntity;
import com.gruppa.block.SpeakerBlockEntity;
import com.gruppa.entity.DrumKit;
import com.gruppa.entity.Furniture;
import com.gruppa.entity.Person;
import com.gruppa.entity.Stand;
import com.gruppa.item.InstrumentItem;
import com.gruppa.music.Bank;
import com.gruppa.music.BassTone;
import com.gruppa.music.Hit;
import com.gruppa.music.Licks;
import com.gruppa.music.Song;
import com.gruppa.music.Tone;
import com.gruppa.net.Net;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Все, кто играет вокруг: у каждого свои руки и свои голоса. Любой удар — свой, чужой, из песни — проходит через strike. */
public final class Band {
    /** Стойка игрока: пришла по сети (для себя — от Jam). */
    private record Stance(int inst, boolean real) {}
    /** Удары другого игрока, которые ждут своего мига. */
    private static final class Remote {
        final Deque<Net.StrikeOf> queue = new ArrayDeque<>();
        long offset, lastAt = -100000;
    }

    private static final Map<Integer, Stance> STANCES = new HashMap<>();
    private static final Map<Integer, PlayState> STATES = new HashMap<>();
    private static final Map<Integer, Remote> REMOTE = new HashMap<>();
    /** Какие записи уже в памяти и когда каждая папка звучала в последний раз. */
    private static final Set<String> READY = new HashSet<>();
    private static final Map<String, Long> USED = new HashMap<>();
    /** Дольше этого без дела записи в памяти не лежат, мс. */
    private static final long IDLE = 240000;
    private static int cleaned;

    static void stance(int who, int inst, boolean real) {
        if (inst < 0) STANCES.remove(who);
        else STANCES.put(who, new Stance(inst, real));
    }

    static void clear() {
        STANCES.clear();
        STATES.values().forEach(PlayState::quiet);
        STATES.clear();
        REMOTE.clear();
        Fx.clear();
    }

    /** Все, кто сейчас с инструментом: у прожекторов и публики. */
    static Map<Integer, PlayState> playing() { return STATES; }

    /** На чём играет это существо, -1 — ни на чём. */
    public static int instrument(LivingEntity e) {
        if (e instanceof Person p) return p.playing();
        if (!(e instanceof Player)) return -1;
        if (e.getVehicle() instanceof Furniture f) return f.inst();
        Stance s = STANCES.get(e.getId());
        return s != null && InstrumentItem.kind(e.getMainHandItem()) == s.inst ? s.inst : -1;
    }

    /** Руки музыканта, или null, если он сейчас без инструмента. */
    static PlayState of(LivingEntity e) {
        int i = instrument(e);
        PlayState s = STATES.get(e.getId());
        if (i < 0) {
            if (s != null) {
                s.quiet();
                STATES.remove(e.getId());
            }
            return null;
        }
        if (s == null) STATES.put(e.getId(), s = new PlayState());
        if (s.inst != i) {
            s.quiet();
            s.inst = i;
            if (Hit.orchestra(i)) {                                        // рука — на место этого инструмента
                s.neck = s.neckTo = s.slide = s.slideTo = 0;
                s.keyTo[0] = s.keyX[0] = 0.6F;
                s.keyTo[1] = s.keyX[1] = 0.4F;
            } else if (i == Hit.GUITAR || i == Hit.BASS) s.neck = s.neckTo = 17;
        }
        Stance st = STANCES.get(e.getId());
        s.real = st != null && st.real;
        s.stand = e.getVehicle() instanceof Stand t ? t.kind() : -1;
        s.big = e.getVehicle() instanceof DrumKit k && k.big();
        return s;
    }

    // ---------------------------------------------------------------- удар
    /** Ближайший усилитель, через который слышно это место. */
    static AmpBlockEntity amp(Vec3 at) { return near(at, AmpBlockEntity.class); }

    /** Во что воткнута гитара: в усилитель, а без него — в колонку. */
    private static DeskBlockEntity plug(Vec3 at) {
        AmpBlockEntity a = amp(at);
        return a != null ? a : Speakers.plug(at);
    }

    /** Усилитель или пульт, который ведёт музыку в этом месте. */
    static DeskBlockEntity desk(Vec3 at) { return near(at, DeskBlockEntity.class); }

    private static <T extends DeskBlockEntity> T near(Vec3 at, Class<T> what) {
        T best = null;
        double d = 1e9;
        for (DeskBlockEntity a : DeskBlockEntity.CLIENT) {
            if (!what.isInstance(a) || a.isRemoved() || a.getLevel() != Minecraft.getInstance().level || a instanceof SpeakerBlockEntity && !a.playing()) continue;
            double far = Vec3.atCenterOf(a.getBlockPos()).distanceToSqr(at), q = far * (a instanceof SpeakerBlockEntity ? 0.5 : a.playing() ? 0.25 : 1);
            if (far < a.range() * a.range() && q < d) {
                d = q;
                best = what.cast(a);
            }
        }
        return best;
    }

    /** @param len сколько звучит, мс (0 — пока само не затихнет, HELD — пока держат клавишу); sound — слышно или только движение */
    static void strike(LivingEntity e, int inst, int hit, int len, boolean sound) {
        PlayState s = of(e);
        if (s == null || s.inst != inst) return;
        if (Hit.orchestra(inst) || s.stand >= 0 && inst == Hit.KEYS) orchestra(e, s, hit, len, sound ? 1 : 0, 0, -1);
        else play(s, e.position(), e.getVehicle() instanceof DrumKit k ? k : null, hit, len, sound);
    }

    /**
     * Касание живого инструмента: звучит от самого музыканта, без усилителя.
     * @param gain громкость, 0 — только движение; tune — насколько расстроен (полутоны); slot — свой голос партии или -1
     */
    static void orchestra(LivingEntity e, PlayState s, int hit, int len, float gain, float tune, int slot) { orchestra(e.position(), e.getVehicle() instanceof Stand t ? t : null, s, hit, len, gain, tune, slot); }

    static void orchestra(Vec3 from, Stand stand, PlayState s, int hit, int len, float gain, float tune, int slot) {
        long now = Util.getMillis();
        int k = Hit.kind(hit), inst = s.inst;
        if (k == Hit.BEND) return;
        if (k == Hit.CUT) {
            s.strike(k, hit, now);
            for (int v = 0; v < 8; v++) if (Hit.voice(hit) == 7 || v == Hit.voice(hit)) s.release(v, tail(inst));
            return;
        }
        s.till = k == Hit.MUTE || k == Hit.PLUCK ? now + 200 : len > 0 ? now + len : len == HELD ? now + 3600 : now + 900;
        s.strike(k, hit, now);
        if (stand != null) stand.struck[inst == Hit.PERCUSSION ? Hit.value(hit) & 7 : inst == Hit.TIMPANI ? PlayState.kettle(Hit.value(hit)) : 0] = now;
        if (inst == Hit.PERCUSSION && Hit.value(hit) != Hit.TRIANGLE) Lights.drum(from, Hit.value(hit) == Hit.BIG_DRUM ? Hit.KICK : Hit.value(hit) == Hit.CYMBALS ? Hit.CRASH : Hit.SNARE, now);
        Vec3 at = from.add(0, 1.2, 0);
        Minecraft mc = Minecraft.getInstance();
        if (gain <= 0 || Speakers.mute(at, 60)) return;
        float pitch = tune == 0 ? 1 : Bank.semi(tune);
        List<ToneSound> all = new ArrayList<>(3);
        if (inst == Hit.KEYS) {
            if (k == Hit.DOWN) s.silence();
            for (Bank.Pick p : Bank.keys(hit, s.stand == Stand.UPRIGHT)) all.add(new ToneSound(p.sound(), at, Math.min(1, p.gain() * gain), p.pitch(), 0));
        } else {
            Bank.Pick p = Bank.orch(inst, hit, s.pickTake++);
            if (p == null) return;
            all.add(new ToneSound(p.sound(), at, Math.min(1, p.gain() * gain), p.pitch() * pitch, 0));
        }
        if (all.isEmpty()) return;
        int v = slot >= 0 ? slot : k <= Hit.CHUG ? 7 : Hit.voice(hit);
        if (k <= Hit.CHUG) s.silence();
        s.release(v, 90);                                                  // прежняя нота этого голоса уходит под новую
        float side = inst == Hit.KEYS ? 0.3F : SEATS[inst - Hit.VIOLIN];
        for (ToneSound t : all) t.pan(side);
        Speakers.pulse(at, inst == Hit.TIMPANI || inst == Hit.PERCUSSION && Hit.value(hit) == Hit.BIG_DRUM ? 0.9F : inst == Hit.CONTRABASS || inst == Hit.TUBA ? 0.5F : 0.22F);
        ToneSound first = all.getFirst();
        s.voice[v] = new Voice(first, Hit.value(hit), 0, gain, at, now, false, false).with(all.subList(1, all.size()));
        if (len > 0 && inst != Hit.PERCUSSION && inst != Hit.TIMPANI) for (ToneSound t : all) t.till(now + len, tail(inst));
        all.forEach(mc.getSoundManager()::play);
    }

    /** Кто где сидит, если слушать через колонки: скрипки слева, виолончели справа. По порядку от Hit.VIOLIN. */
    private static final float[] SEATS = new float[32];

    static {
        float[][] l = {{Hit.VIOLIN, -0.6F}, {Hit.CELLO, 0.5F}, {Hit.CONTRABASS, 0.7F}, {Hit.FLUTE, -0.2F}, {Hit.OBOE, 0.1F}, {Hit.CLARINET, -0.1F}, {Hit.BASSOON, 0.2F}, {Hit.SAX, 0.3F}, {Hit.TRUMPET, 0.3F}, {Hit.HORN, -0.4F}, {Hit.TROMBONE, 0.5F}, {Hit.TUBA, 0.6F}, {Hit.HARP, -0.7F}};
        for (float[] k : l) SEATS[(int) k[0] - Hit.VIOLIN] = k[1];
    }

    /** Сколько инструмент дозванивает, когда ноту отпустили, мс. */
    private static int tail(int inst) { return inst == Hit.KEYS ? 380 : inst == Hit.HARP ? 1500 : inst == Hit.OPERA ? 260 : Hit.bowed(inst) ? 240 : inst == Hit.TIMPANI || inst == Hit.PERCUSSION ? 1200 : 170; }

    /** То же без человека: так звучит портастудия, когда на дорожку нет музыканта. */
    static void play(PlayState s, Vec3 from, DrumKit kit, int hit, int len, boolean sound) { play(s, from, kit, hit, len, sound, null); }

    /** through — через что звучит; null — через то, что рядом. */
    static void play(PlayState s, Vec3 from, DrumKit kit, int hit, int len, boolean sound, DeskBlockEntity through) {
        long now = Util.getMillis();
        Minecraft mc = Minecraft.getInstance();
        int inst = s.inst;
        if (inst == Hit.DRUMS) {
            drum(from, kit, s, hit, now, sound, through);
            return;
        }
        int k = Hit.kind(hit);
        if (k == Hit.BEND) {
            if (inst != Hit.KEYS || Hit.sustained(s.keys)) s.bend(Hit.voice(hit), Hit.bend(hit));
            return;
        }
        if (inst == Hit.KEYS && k != Hit.CUT) s.keys = Hit.tone(hit);
        s.strike(k, hit, now);
        if (!sound) return;
        if (inst == Hit.KEYS && k == Hit.DOWN) {                           // бас и аккорд — две руки: следующий аккорд баса не глушит
            s.silence();
            voice(s, from, Hit.of(Hit.NOTE, Hit.value(hit), 0, 4, Math.max(0, Hit.vel(hit) - 4), Hit.tone(hit)), len, now, through);
            voice(s, from, Hit.of(Hit.UP, Hit.value(hit), Hit.q(hit), 0, Hit.vel(hit), Hit.tone(hit)), len, now, through);
        } else voice(s, from, hit, len, now, through);
    }

    /** Звук касания струны, клавиши или голоса. */
    private static void voice(PlayState s, Vec3 from, int hit, int len, long now, DeskBlockEntity through) {
        int inst = s.inst, k = Hit.kind(hit);
        Minecraft mc = Minecraft.getInstance();
        if (k == Hit.CUT) {
            boolean ring = Hit.vel(hit) >= 8;
            for (int v = 0; v < s.voice.length; v++) if (Hit.voice(hit) == 7 || v == Hit.voice(hit)) {
                if (ring) s.release(v, inst == Hit.VOICE ? 350 : inst == Hit.KEYS ? Hit.sustained(s.keys) ? 260 : 800 : inst == Hit.BASS ? 900 : 1700);
                else s.cut(v);
            }
            return;
        }
        DeskBlockEntity a = through != null ? through : plug(from);
        Song song = a == null ? null : a.song();
        int tone = Hit.tone(hit) == Hit.AMP ? a == null ? 0 : a.tone() : song == null ? Hit.tone(hit) == 0 ? 0 : Tone.HARD.ordinal() : song.tone(Hit.tone(hit));
        if (Hit.sound(hit) > 0) {                                          // сыграно не как на усилителе, а своим звуком
            if (inst == Hit.GUITAR) tone = Hit.sound(hit) - 1;
            warm(inst, inst == Hit.BASS ? Hit.sound(hit) : tone);
        } else if (inst == Hit.BASS) hit = Hit.with(hit, inst, song == null ? BassTone.of(tone) : song.bass, Hit.fx(hit));
        Bank.Pick p = Bank.pick(inst, hit, tone, s.pickTake++);
        if (p == null) return;
        Vec3 at = a == null ? from.add(0, 1, 0) : Vec3.atCenterOf(a.getBlockPos());
        if (k <= Hit.CHUG && (inst != Hit.KEYS || k == Hit.CHUG)) s.silence();
        else if (k <= Hit.CHUG) s.cut(7);
        else if (inst == Hit.KEYS) s.cut(Hit.voice(hit));                   // на клавишах ноты не мешают друг другу
        else {
            s.cut(Hit.voice(hit));
            s.cut(7);                                                      // новая нота глушит прошлый аккорд
        }
        s.bend = 0;
        if (Speakers.mute(at, 70)) return;
        // без усилителя электрогитара едва слышна — как в жизни
        float v = Math.min(1, p.gain() * 0.95F * (a == null ? inst == Hit.VOICE ? 0.9F : inst == Hit.KEYS ? 0.65F : 0.35F : a.volume()) * (inst == Hit.BASS ? Speakers.low(at) : 1));
        Speakers.pulse(at, inst == Hit.BASS ? 0.4F + 0.4F * v : 0.22F * v + 0.05F);
        boolean held = len == HELD && inst == Hit.GUITAR && Tone.of(tone).rings() && k >= Hit.NOTE && k != Hit.MUTE;
        long end = len > 0 ? now + len : 0;
        int fx = s.fx(from, now) | Hit.fx(hit);
        boolean wah = (fx & Fx.WAH) != 0 && inst != Hit.VOICE;
        ToneSound t = new ToneSound(p.sound(), at, v, p.pitch(), inst == Hit.KEYS && k == Hit.CHUG ? now + 130 : end).wah(wah);
        List<ToneSound> also = new ArrayList<>(3);
        float loud = v / Math.max(0.01F, p.gain());
        if (inst == Hit.KEYS) {
            Bank.Pick[] all = Bank.keys(hit);
            for (int i = 1; i < all.length; i++) also.add(new ToneSound(all[i].sound(), at, all[i].gain() * loud, all[i].pitch(), k == Hit.CHUG ? now + 130 : end).wah(wah));
            if (Hit.sustained(s.keys)) {
                t.endless(0);
                also.forEach(q -> q.endless(0));
            }
        }
        if ((fx & Fx.OCTAVE) != 0) {
            Bank.Pick o = Bank.octave(inst, hit, tone);
            if (o != null) {
                ToneSound q = new ToneSound(o.sound(), at, Math.min(1, o.gain() * loud), o.pitch(), end).wah(wah);
                also.add(inst == Hit.KEYS && Hit.sustained(s.keys) ? q.endless(0) : q);
            }
        }
        Voice voice = new Voice(t, Hit.value(hit), tone, v, at, now, held, len == HELD && Hit.voice(hit) == Licks.VOICE && inst != Hit.KEYS).with(also).wah(wah);
        if ((fx & Fx.ECHO) != 0) voice.echo(Fx.delay());
        s.voice[k <= Hit.CHUG ? 7 : Hit.voice(hit)] = voice;
        if (s.pan != 0) {
            t.pan(s.pan);
            also.forEach(q -> q.pan(s.pan));
        }
        mc.getSoundManager().play(t);
        also.forEach(mc.getSoundManager()::play);
    }

    static final int HELD = -1;
    /** Вместо звука клавиш: греть записи пианино. */
    static final int UPRIGHT = 9;

    /** Соло одной записью. false — отсюда его не слышно, пусть звучат отдельные ноты. */
    static boolean take(PlayState s, Vec3 from, DeskBlockEntity a, Song.Take t) {
        Vec3 at = Vec3.atCenterOf(a.getBlockPos());
        Minecraft mc = Minecraft.getInstance();
        if (s == null || Speakers.mute(at, 60) || s.fx(from, Util.getMillis()) != 0) return false;   // с педалями — по нотам
        ToneSound x = new ToneSound("solo." + t.id(), at, 0.95F, 1, 0).from(a).pan(s.pan);
        s.silence();
        s.take(x);
        mc.getSoundManager().play(x);
        return true;
    }

    /** Барабаны между колонками: хэт правее, райд левее, бочка и малый посередине. */
    private static float side(int k) {
        return switch (k) {
            case Hit.HAT, Hit.OPEN, Hit.HALF, Hit.PEDAL -> 0.4F;
            case Hit.CRASH, Hit.TOM1 -> 0.5F;
            case Hit.RIDE, Hit.BELL, Hit.TOM3 -> -0.5F;
            case Hit.CRASH2, Hit.CHINA, Hit.TOM4 -> -0.7F;
            default -> 0;
        };
    }

    private static void drum(Vec3 from, DrumKit kit, PlayState s, int hit, long now, boolean sound, DeskBlockEntity through) {
        boolean big = kit == null || kit.big();
        int k = big ? Hit.drumKind(hit) : DrumKit.fit(Hit.drumKind(hit));
        hit = Hit.drum(k, Hit.vel(hit));
        s.strike(k, hit, now);
        if (kit != null) kit.struck[k] = now;
        Lights.drum(from, k, now);
        Vec3 at = from.add(0, 1, 0);
        Minecraft mc = Minecraft.getInstance();
        if (!sound || Speakers.mute(at, 70)) return;
        DeskBlockEntity a = through != null ? through : plug(from);
        int kind = kit == null || kit.sound() == 0 ? Show.kit(a, big) : kit.sound() - 1;
        Bank.Pick p = Bank.drum(hit, kind, s.take[k]++);
        Speakers.pulse(at, Speakers.drum(k) * (0.4F + 0.6F * Hit.vel(hit) / 15F));
        float low = k == Hit.KICK || k == Hit.KICK2 || k == Hit.TOM3 ? Speakers.low(at) : 1, loud = a == null ? 1 : through != null ? a.volume() : 0.5F + 0.5F * a.volume();
        mc.getSoundManager().play(new ToneSound(p.sound(), at, Math.min(1, p.gain() * 0.85F * loud * low), 1, 0).pan(side(k)));
    }

    // ---------------------------------------------------------------- чужие удары
    static void remote(Net.StrikeOf m) {
        Remote r = REMOTE.computeIfAbsent(m.who(), i -> new Remote());
        long now = Util.getMillis();
        // часы у всех свои: держим наименьшую замеченную задержку и играем чуть позже неё — ритм остаётся ровным
        long off = now - m.ms();
        if (now - r.lastAt > 3000 || off < r.offset || off - r.offset > 400) r.offset = off;
        else r.offset += Math.min(2, off - r.offset);
        r.lastAt = now;
        r.queue.add(m);
        while (r.queue.size() > 200) r.queue.poll();
    }

    static void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        gulp();
        long now = Util.getMillis();
        Fx.frame(now);
        for (PlayState s : STATES.values()) s.sound(now);
        for (Iterator<Map.Entry<Integer, Remote>> i = REMOTE.entrySet().iterator(); i.hasNext(); ) {
            Map.Entry<Integer, Remote> en = i.next();
            Remote r = en.getValue();
            while (!r.queue.isEmpty() && r.queue.peek().ms() + r.offset + 45 <= now) {
                Net.StrikeOf m = r.queue.poll();
                if (mc.level.getEntity(m.who()) instanceof LivingEntity e) {
                    PlayState s = of(e);
                    if (s != null) s.ownAt = now;
                    strike(e, m.inst(), m.hit(), HELD, true);
                    Show.live(e, m.inst(), m.hit());
                }
            }
            if (r.queue.isEmpty() && now - r.lastAt > 30000) i.remove();
        }
    }

    /** Раз в секунду: убрать тех, кто ушёл. */
    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || ++cleaned % 20 != 0) return;
        if (cleaned % 600 == 0) tidy(IDLE);
        STATES.entrySet().removeIf(en -> {
            Entity e = mc.level.getEntity(en.getKey());
            if (e instanceof LivingEntity le && instrument(le) >= 0) return false;
            en.getValue().quiet();
            return true;
        });
        for (Map.Entry<Integer, PlayState> en : STATES.entrySet()) {       // друг взял гитару — его звук уже наготове
            Entity e = mc.level.getEntity(en.getKey());
            DeskBlockEntity a = e == null ? null : plug(e.position());
            warm(en.getValue().inst, en.getValue().inst == Hit.KEYS ? en.getValue().stand == Stand.UPRIGHT ? UPRIGHT : en.getValue().keys : en.getValue().inst == Hit.BASS ? bass(a) : a == null ? 0 : a.tone());
        }
        STANCES.keySet().removeIf(id -> mc.player != null && id != mc.player.getId() && mc.level.getEntity(id) == null);
    }

    // ---------------------------------------------------------------- заранее загрузить звуки
    /** Какой бас подходит к этому усилителю: к его песне, а без неё — к звуку гитар. */
    static int bass(DeskBlockEntity a) { return a != null && a.song() != null ? a.song().bass : BassTone.of(a == null ? 0 : a.tone()); }

    /** Первый удар не должен ждать, пока раскодируется файл. inst BASS — tone из BassTone. */
    static void warm(int inst, int tone) {
        if (inst == Hit.PERCUSSION) load("orch/perc/");
        else if (inst == Hit.BATON) return;
        else if (Hit.orchestra(inst)) load("orch/" + Hit.KIND_NAMES[inst] + "/");
        else if (inst == Hit.KEYS && tone == UPRIGHT) load("keys/upright/");
        else if (inst == Hit.DRUMS) for (String k : Bank.KITS) load("drums/" + k + "/");   // по папкам: так же они потом и выгружаются
        else if (inst == Hit.VOICE) load("voice/");
        else if (inst == Hit.KEYS) load("keys/" + Bank.KEYS[tone & 3] + "/");
        else if (inst == Hit.BASS) load("bass/" + BassTone.IDS[Math.max(1, tone & 7)] + "/");
        else load("guitar/" + Tone.of(tone).id + "/");
    }

    static void warm(Song s) {
        for (Song.Take t : s.takes) load("solo/" + t.id() + ".ogg");
    }

    /** Папка — её записи; список собирается в стороне от игры, как только загрузились звуки. */
    private static volatile java.util.concurrent.CompletableFuture<Map<String, List<ResourceLocation>>> files;
    /** Что ещё не разложено по памяти. */
    private static final Deque<String> WANTED = new ArrayDeque<>();
    private static final Deque<ResourceLocation> LOADING = new ArrayDeque<>();
    /** Записей за кадр: сразу сотня — это рывок. */
    private static final int GULP = 4;

    /** Игра перезагрузила звуки: всё готовить заново. */
    static void forget() {
        READY.clear();
        USED.clear();
        WANTED.clear();
        LOADING.clear();
        files = null;
    }

    private static java.util.concurrent.CompletableFuture<Map<String, List<ResourceLocation>>> files() {
        var f = files;
        if (f != null) return f;
        var from = Minecraft.getInstance().getResourceManager();
        return files = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            Map<String, List<ResourceLocation>> m = new HashMap<>();
            for (ResourceLocation r : from.listResources("sounds", p -> p.getNamespace().equals(Gruppa.ID) && p.getPath().endsWith(".ogg")).keySet()) m.computeIfAbsent(folder(r.getPath()), k -> new ArrayList<>()).add(r);
            return m;
        }, Util.backgroundExecutor());
    }

    /** Раз в кадр: понемногу раскладывать записи по памяти. Раскодирует их сама игра, в своих потоках. */
    private static void gulp() {
        if (WANTED.isEmpty() && LOADING.isEmpty()) return;
        var f = files();
        if (!f.isDone()) return;
        if (f.isCompletedExceptionally()) {
            WANTED.clear();
            return;
        }
        while (!WANTED.isEmpty() && LOADING.size() < GULP) LOADING.addAll(f.join().getOrDefault(WANTED.poll(), List.of()));
        for (int i = 0; i < GULP && !LOADING.isEmpty(); i++) Minecraft.getInstance().getSoundManager().soundEngine.soundBuffers.getCompleteBuffer(LOADING.poll());
    }

    private static String folder(String path) {
        int from = path.startsWith("sounds/") ? 7 : 0, cut = path.lastIndexOf('/');
        return path.startsWith("sounds/solo/") || cut < from ? path.substring(from) : path.substring(from, cut + 1);
    }

    /** Эта запись прозвучала только что. */
    static void used(String path) { USED.put(folder(path), Util.getMillis()); }

    /** Раз в полминуты: записи, на которых давно не играли, освобождают память. Понадобятся — загрузятся снова. */
    static int tidy(long idle) {
        long now = Util.getMillis();
        int n = 0;
        for (var i : Minecraft.getInstance().getSoundManager().soundEngine.instanceToChannel.keySet()) if (i.getLocation().getNamespace().equals(Gruppa.ID) && i.getSound() != null) USED.put(folder(i.getSound().getPath().getPath()), now + 1);   // ещё звучит
        for (var i = Minecraft.getInstance().getSoundManager().soundEngine.soundBuffers.cache.entrySet().iterator(); i.hasNext(); ) {
            var e = i.next();
            if (!e.getKey().getNamespace().equals(Gruppa.ID) || !e.getValue().isDone()) continue;
            String f = folder(e.getKey().getPath());
            if (now - USED.computeIfAbsent(f, k -> now) < idle) continue;
            e.getValue().thenAccept(com.mojang.blaze3d.audio.SoundBuffer::discardAlBuffer);
            i.remove();
            READY.remove(f);
            n++;
        }
        return n;
    }

    private static void load(String what) {
        USED.put(what, Util.getMillis());
        if (!READY.add(what)) return;
        WANTED.add(what);
    }

    private Band() {}
}

package com.gruppa.client;

import com.gruppa.Gruppa;
import com.gruppa.block.AmpBlockEntity;
import com.gruppa.entity.DrumKit;
import com.gruppa.entity.Person;
import com.gruppa.item.InstrumentItem;
import com.gruppa.music.Bank;
import com.gruppa.music.Hit;
import com.gruppa.music.Licks;
import com.gruppa.music.Song;
import com.gruppa.music.Tone;
import com.gruppa.net.Net;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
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
    private static final Set<String> READY = new HashSet<>();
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
        READY.clear();
    }

    /** На чём играет это существо, -1 — ни на чём. */
    public static int instrument(LivingEntity e) {
        if (e instanceof Person p) return p.playing();
        if (!(e instanceof Player)) return -1;
        if (e.getVehicle() instanceof DrumKit) return Hit.DRUMS;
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
        }
        Stance st = STANCES.get(e.getId());
        s.real = st != null && st.real;
        s.big = e.getVehicle() instanceof DrumKit k && k.big();
        return s;
    }

    // ---------------------------------------------------------------- удар
    /** Ближайший усилитель, через который слышно это место. */
    static AmpBlockEntity amp(Vec3 at) {
        AmpBlockEntity best = null;
        double d = AmpBlockEntity.RANGE * AmpBlockEntity.RANGE;
        for (AmpBlockEntity a : AmpBlockEntity.CLIENT) {
            if (a.isRemoved() || a.getLevel() != Minecraft.getInstance().level) continue;
            double q = Vec3.atCenterOf(a.getBlockPos()).distanceToSqr(at) * (a.playing() ? 0.25 : 1);
            if (q < d) {
                d = q;
                best = a;
            }
        }
        return best;
    }

    /** @param len сколько звучит, мс (0 — пока само не затихнет, HELD — пока держат клавишу); sound — слышно или только движение */
    static void strike(LivingEntity e, int inst, int hit, int len, boolean sound) {
        PlayState s = of(e);
        if (s == null || s.inst != inst) return;
        long now = Util.getMillis();
        Minecraft mc = Minecraft.getInstance();
        if (inst == Hit.DRUMS) {
            drum(e, s, hit, now, sound);
            return;
        }
        int k = Hit.kind(hit);
        if (k == Hit.BEND) {
            s.bend(Hit.voice(hit), Hit.bend(hit));
            return;
        }
        s.strike(k, hit, now);
        if (!sound) return;
        if (k == Hit.CUT) {
            boolean ring = Hit.vel(hit) >= 8;
            for (int v = 0; v < s.voice.length; v++) if (Hit.voice(hit) == 7 || v == Hit.voice(hit)) {
                if (ring) s.release(v, inst == Hit.VOICE ? 350 : inst == Hit.BASS ? 900 : 1700);
                else s.cut(v);
            }
            return;
        }
        AmpBlockEntity a = amp(e.position());
        Song song = a == null ? null : a.song();
        int tone = Hit.tone(hit) == Hit.AMP ? a == null ? 0 : a.tone() : song == null ? Hit.tone(hit) == 0 ? 0 : Tone.HARD.ordinal() : song.tone(Hit.tone(hit));
        Bank.Pick p = Bank.pick(inst, hit, tone, s.pickTake++);
        if (p == null) return;
        Vec3 at = a == null ? e.position().add(0, 1, 0) : Vec3.atCenterOf(a.getBlockPos());
        if (k <= Hit.CHUG) s.silence();
        else {
            s.cut(Hit.voice(hit));
            s.cut(7);                                                      // новая нота глушит прошлый аккорд
        }
        s.bend = 0;
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(at) > 70 * 70) return;
        // без усилителя электрогитара едва слышна — как в жизни
        float v = Math.min(1, p.gain() * 0.95F * (a == null ? inst == Hit.VOICE ? 0.9F : 0.35F : a.volume()));
        boolean held = len == HELD && inst == Hit.GUITAR && Tone.of(tone).rings() && k >= Hit.NOTE && k != Hit.MUTE;
        ToneSound t = new ToneSound(p.sound(), at, v, p.pitch(), len > 0 ? now + len : 0);
        s.voice[k <= Hit.CHUG ? 7 : Hit.voice(hit)] = new Voice(t, Hit.value(hit), tone, v, at, now, held, len == HELD && Hit.voice(hit) == Licks.VOICE);
        mc.getSoundManager().play(t);
    }

    static final int HELD = -1;

    /** Соло одной записью. false — отсюда его не слышно, пусть звучат отдельные ноты. */
    static boolean take(LivingEntity e, AmpBlockEntity a, Song.Take t) {
        PlayState s = of(e);
        Vec3 at = Vec3.atCenterOf(a.getBlockPos());
        Minecraft mc = Minecraft.getInstance();
        if (s == null || mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(at) > 60 * 60) return false;
        ToneSound x = new ToneSound("solo." + t.id(), at, 0.95F, 1, 0).from(a);
        s.silence();
        s.take(x);
        mc.getSoundManager().play(x);
        return true;
    }

    private static void drum(LivingEntity e, PlayState s, int hit, long now, boolean sound) {
        if (!(e.getVehicle() instanceof DrumKit kit)) return;
        int k = kit.big() ? Hit.drumKind(hit) : DrumKit.fit(Hit.drumKind(hit));
        hit = Hit.drum(k, Hit.vel(hit));
        s.strike(k, hit, now);
        kit.struck[k] = now;
        Vec3 at = e.position().add(0, 1, 0);
        Minecraft mc = Minecraft.getInstance();
        if (!sound || mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(at) > 70 * 70) return;
        AmpBlockEntity a = amp(e.position());
        int kind = kit.sound() == 0 ? Show.kit(a, kit.big()) : kit.sound() - 1;
        Bank.Pick p = Bank.drum(hit, kind, s.take[k]++);
        mc.getSoundManager().play(new ToneSound(p.sound(), at, p.gain() * 0.85F * (a == null ? 1 : 0.5F + 0.5F * a.volume()), 1, 0));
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
        long now = Util.getMillis();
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
        STATES.entrySet().removeIf(en -> {
            Entity e = mc.level.getEntity(en.getKey());
            if (e instanceof LivingEntity le && instrument(le) >= 0) return false;
            en.getValue().quiet();
            return true;
        });
        for (Map.Entry<Integer, PlayState> en : STATES.entrySet()) {       // друг взял гитару — его звук уже наготове
            Entity e = mc.level.getEntity(en.getKey());
            AmpBlockEntity a = e == null ? null : amp(e.position());
            warm(en.getValue().inst, a == null ? 0 : a.tone());
        }
        STANCES.keySet().removeIf(id -> mc.player != null && id != mc.player.getId() && mc.level.getEntity(id) == null);
    }

    // ---------------------------------------------------------------- заранее загрузить звуки
    /** Первый удар не должен ждать, пока раскодируется файл. */
    static void warm(int inst, int tone) {
        if (inst == Hit.DRUMS) load("drums/");
        else if (inst == Hit.VOICE) load("voice/");
        else if (inst == Hit.BASS) load(Tone.of(tone).dirty ? "bass/drive/" : "bass/clean/");
        else load("guitar/" + Tone.of(tone).id + "/");
    }

    static void warm(Song s) {
        for (Song.Take t : s.takes) load("solo/" + t.id() + ".ogg");
    }

    private static void load(String what) {
        if (!READY.add(what)) return;
        Minecraft mc = Minecraft.getInstance();
        if (what.endsWith("/")) for (ResourceLocation r : mc.getResourceManager().listResources("sounds/" + what.substring(0, what.length() - 1), p -> p.getNamespace().equals(Gruppa.ID) && p.getPath().endsWith(".ogg")).keySet()) mc.getSoundManager().soundEngine.soundBuffers.getCompleteBuffer(r);
        else mc.getSoundManager().soundEngine.soundBuffers.getCompleteBuffer(Gruppa.id("sounds/" + what));
    }

    private Band() {}
}

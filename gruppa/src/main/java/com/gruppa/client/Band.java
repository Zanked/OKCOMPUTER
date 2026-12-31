package com.gruppa.client;

import com.gruppa.Gruppa;
import com.gruppa.block.AmpBlockEntity;
import com.gruppa.entity.DrumKit;
import com.gruppa.entity.Person;
import com.gruppa.item.InstrumentItem;
import com.gruppa.music.Bank;
import com.gruppa.music.Hit;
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
        STATES.values().forEach(PlayState::silence);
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
                s.silence();
                STATES.remove(e.getId());
            }
            return null;
        }
        if (s == null) STATES.put(e.getId(), s = new PlayState());
        if (s.inst != i) {
            s.silence();
            s.inst = i;
        }
        Stance st = STANCES.get(e.getId());
        s.real = st != null && st.real;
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

    /** @param len сколько звучит, мс (0 — пока само не затихнет); sound — слышно или только движение */
    static void strike(LivingEntity e, int inst, int hit, int len, boolean sound) {
        PlayState s = of(e);
        if (s == null || s.inst != inst) return;
        long now = Util.getMillis();
        int k = Hit.kind(hit);
        s.strike(k, hit, now);
        if (inst == Hit.DRUMS && e.getVehicle() instanceof DrumKit kit) kit.struck[k] = now;
        if (!sound) return;
        Minecraft mc = Minecraft.getInstance();
        if (k == Hit.CUT && inst != Hit.DRUMS) {
            if (Hit.voice(hit) == 7) s.silence();
            else s.cut(Hit.voice(hit));
            return;
        }
        AmpBlockEntity a = amp(e.position());
        Bank.Pick p = Bank.pick(inst, hit, a == null ? 0 : a.tone());
        if (p == null) return;
        Vec3 at = inst == Hit.DRUMS || a == null ? e.position().add(0, 1, 0) : Vec3.atCenterOf(a.getBlockPos());
        if (inst != Hit.DRUMS) {
            if (k <= Hit.CHUG) s.silence();
            else {
                s.cut(Hit.voice(hit));
                s.cut(7);                                                  // новая нота глушит прошлый аккорд
            }
        }
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(at) > 70 * 70) return;
        // без усилителя электрогитара едва слышна — как в жизни
        float v = p.gain() * (inst == Hit.DRUMS ? 0.85F : (inst == Hit.BASS ? 0.95F : 0.8F) * (a == null ? 0.35F : a.volume()));
        if (inst == Hit.DRUMS && a != null) v *= 0.5F + 0.5F * a.volume();
        ToneSound t = new ToneSound(p.sound(), at, Math.min(1, v), p.pitch(), len > 0 ? now + len : 0);
        if (inst != Hit.DRUMS) s.voice[k <= Hit.CHUG ? 7 : Hit.voice(hit)] = t;
        mc.getSoundManager().play(t);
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
        for (Iterator<Map.Entry<Integer, Remote>> i = REMOTE.entrySet().iterator(); i.hasNext(); ) {
            Map.Entry<Integer, Remote> en = i.next();
            Remote r = en.getValue();
            while (!r.queue.isEmpty() && r.queue.peek().ms() + r.offset + 45 <= now) {
                Net.StrikeOf m = r.queue.poll();
                if (mc.level.getEntity(m.who()) instanceof LivingEntity e && !mimed(e)) {
                    strike(e, m.inst(), m.hit(), 0, true);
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
            en.getValue().silence();
            return true;
        });
        STANCES.keySet().removeIf(id -> mc.player != null && id != mc.player.getId() && mc.level.getEntity(id) == null);
    }

    /** Рядом играет музыка с компьютера: инструменты молчат, руки попадают в неё сами. */
    static boolean mimed(LivingEntity e) {
        AmpBlockEntity a = amp(e.position());
        return a != null && a.playing() && a.pc();
    }

    // ---------------------------------------------------------------- заранее загрузить звуки
    /** Первый удар не должен ждать, пока раскодируется файл. */
    static void warm(int inst, int tone) {
        String key = inst + "/" + (inst == Hit.DRUMS ? 0 : tone);
        if (!READY.add(key)) return;
        String dir = inst == Hit.DRUMS ? "sounds/drums/" : inst == Hit.BASS ? "sounds/bass/" + (tone == 0 ? "clean/" : "drive/") : "sounds/guitar/" + new String[]{"clean/", "crunch/", "lead/"}[tone];
        Minecraft mc = Minecraft.getInstance();
        for (ResourceLocation r : mc.getResourceManager().listResources(dir.substring(0, dir.length() - 1), p -> p.getNamespace().equals(Gruppa.ID) && p.getPath().endsWith(".ogg")).keySet()) mc.getSoundManager().soundEngine.soundBuffers.getCompleteBuffer(r);
    }

    private Band() {}
}

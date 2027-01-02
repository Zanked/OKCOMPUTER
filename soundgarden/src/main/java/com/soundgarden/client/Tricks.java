package com.soundgarden.client;

import com.soundgarden.motion.Act;
import com.soundgarden.motion.Trick;
import com.soundgarden.music.Hit;
import com.soundgarden.net.Net;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** Трюки: кто что делает прямо сейчас. Сами движения — в Trick, здесь только часы, звук и зал. */
final class Tricks {
    /** Один трюк одного музыканта. */
    static final class Run {
        final int kind, variant;
        final long start;
        /** Во сколько раз растянут под темп. */
        final float k;
        /** Насколько это событие для зала: припев всей группой, обычный трюк. */
        final float power;
        boolean landed;
        int slid;

        Run(int kind, int variant, long start, float k, float power) {
            this.kind = kind;
            this.variant = variant;
            this.start = start;
            this.k = k;
            this.power = power;
        }

        /** Время внутри трюка. */
        float at(long now) { return (now - start) / k; }
        int busy(long now) { return Trick.busy(kind, at(now)); }
    }

    private static final Act ACT = new Act();
    /** Не чаще, мс: пока трюк не кончился, новый не начнётся, но за четверть секунды до конца нажатие уже запомнится. */
    private static final int EARLY = 260;
    private static int asked = -1;
    private static long askedAt;
    /** Игроку пора подпрыгнуть по-настоящему. */
    static boolean hop;

    static void clear() {
        asked = -1;
        hop = false;
    }

    /** Поза трюка на этот миг или null. Ответ один на всех: им пользуются сразу. */
    static Act act(PlayState s, long now) {
        if (s.trick == null) return null;
        Trick.at(s.trick.kind, s.trick.variant, s.trick.at(now), ACT);
        return ACT;
    }

    /** Насколько ноги свободны: на ходу они идут, а не стоят враскоряку. */
    static float still(PlayState s, float walk) { return s.trick.kind == Trick.KNEES || s.trick.kind == Trick.JUMP || s.trick.kind == Trick.LEAP ? 1 : Math.max(0, 1 - walk * 3); }

    /** На сколько поднята фигура, пиксели. Без коленей вниз не опускается: прямые ноги ушли бы под пол. */
    static float lift(PlayState s, Act a, float still) { return a.lift > 0 ? a.lift : s.knees ? a.lift * still : 0; }

    /** Сдвинуть всю фигуру. Оси — музыканта: перёд — -z, верх — y. */
    static void move(PoseStack pose, LivingEntity e, float pt) {
        PlayState s = Band.of(e);
        Act a = s == null || e.isPassenger() ? null : act(s, Util.getMillis());
        if (a == null) return;
        float still = still(s, Math.min(1, e.walkAnimation.speed(pt)));
        if (a.lift != 0 || a.slide != 0) pose.translate(0, lift(s, a, still) * 0.9375F / 16, -a.slide * still * 0.9375F / 16);
        if (a.spin != 0) pose.mulPose(Axis.YP.rotation(a.spin));
    }

    /** Клавиатура стоит на полу и с музыкантом не крутится: вернуть её на место (оси модели, y вниз). */
    static void stay(PoseStack pose, PlayState s, LivingEntity e, float pt) {
        Act a = act(s, Util.getMillis());
        if (a == null) return;
        pose.mulPose(Axis.YP.rotation(a.spin));
        pose.translate(0, lift(s, a, still(s, Math.min(1, e.walkAnimation.speed(pt)))) / 16, 0);
    }

    static void start(PlayState s, int kind, int variant, long at, float k, float power) { s.trick = new Run(kind, variant, at, k, power); }

    /** Трюк другого игрока пришёл по сети. */
    static void remote(Net.TrickOf m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || m.who() == mc.player.getId() || !(mc.level.getEntity(m.who()) instanceof Player p)) return;
        PlayState s = Band.of(p);
        if (s != null && s.stand < 0 && Trick.fits(m.what(), s.inst)) start(s, m.what(), m.who() + m.what(), Util.getMillis(), Math.max(0.6F, Math.min(1.6F, m.pace() / 100F)), 0);
    }

    // ---------------------------------------------------------------- свои трюки
    /** Нажата стрелка: 0 — вверх, 1 — влево, 2 — вправо, 3 — вниз. */
    static void ask(int arrow, boolean shift) {
        LocalPlayer p = Minecraft.getInstance().player;
        PlayState s = p == null ? null : Band.of(p);
        int kind = s == null || s.stand >= 0 ? -1 : Trick.key(s.inst, arrow, shift);
        if (kind < 0) return;
        long now = Util.getMillis();
        if (s.trick != null && Trick.length(s.trick.kind) * s.trick.k - (now - s.trick.start) > EARLY) return;
        asked = kind;
        askedAt = now;
        go(p, s, now);
    }

    private static void go(LocalPlayer p, PlayState s, long now) {
        if (asked < 0) return;
        if (now - askedAt > 600 || !Trick.fits(asked, s.inst)) asked = -1;
        if (asked < 0 || s.trick != null) return;
        int kind = asked;
        asked = -1;
        double[] b = Show.beat(p.position());
        float k = b == null || b[1] <= 0 ? 1 : Trick.fit(kind, (1 - (b[0] * 2 - Math.floor(b[0] * 2))) * b[3] / 2, b[3] / 2);
        start(s, kind, p.getId() + kind + (int) (now / 1000), now, k, 0);
        if (kind == Trick.LEAP) hop = true;
        Jam.say("trick.soundgarden." + Trick.NAMES[kind]);
        if (Minecraft.getInstance().getConnection() != null) PacketDistributor.sendToServer(new Net.Trick(kind, Math.round(k * 100)));
    }

    /** Стоит ли сейчас игрок на коленях: с них не ходят. */
    static boolean rooted() {
        LocalPlayer p = Minecraft.getInstance().player;
        PlayState s = p == null ? null : Band.of(p);
        return s != null && s.trick != null && s.trick.kind == Trick.KNEES;
    }

    // ---------------------------------------------------------------- каждый кадр
    static void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        long now = Util.getMillis();
        boolean any = false;
        for (PlayState s : Band.playing().values()) any |= s.trick != null;
        if (any) for (var en : new java.util.ArrayList<>(Band.playing().entrySet())) {   // копия: удар по струнам может вычеркнуть того, кто убрал инструмент
            PlayState s = en.getValue();
            Run r = s.trick;
            if (r == null) continue;
            float t = r.at(now);
            boolean me = en.getKey() == mc.player.getId();
            if (r.kind == Trick.GLISS) gliss(r, t, me, mc.level.getEntity(en.getKey()));
            if (!r.landed && t >= Trick.accent(r.kind)) {
                r.landed = true;
                if (mc.level.getEntity(en.getKey()) instanceof LivingEntity e) {
                    if (t < Trick.accent(r.kind) + 400) land(e, s, r, now);
                    if (me) Jam.accent(r.kind);
                }
            }
            if (t >= Trick.length(r.kind)) s.trick = null;
        }
        if (asked >= 0) {
            PlayState s = Band.of(mc.player);
            if (s == null) asked = -1;
            else go(mc.player, s, now);
        }
    }

    /** Главный миг: свет вспыхивает, зал кричит. Повтор того же трюка радует меньше, а разные подряд — всё больше. */
    private static void land(LivingEntity e, PlayState s, Run r, long now) {
        int kind = r.kind == Trick.LEAP ? Trick.JUMP : r.kind;
        boolean old = now - s.shownAt > 15000;
        s.streak = old ? 1 : kind == s.shown ? 0 : Math.min(4, s.streak + 1);
        s.shown = kind;
        s.shownAt = now;
        float power = r.power > 0 ? r.power : s.streak == 0 ? 0.35F : 0.55F + 0.15F * s.streak;
        Vec3 at = e.position();
        Lights.drum(at, Hit.CRASH, now);
        Crowd.wow(at, power, now);
    }

    /** Рука проезжает по клавишам — и они звучат снизу вверх. Под запись игрока музыкант машет молча, а ноты других игроков приходят по сети. */
    private static void gliss(Run r, float t, boolean me, net.minecraft.world.entity.Entity e) {
        int want = (int) Math.max(0, Math.min(NOTES, (t - 150) / 42F));
        if (r.slid >= want) return;
        var a = me || !(e instanceof com.soundgarden.entity.Person) ? null : Band.desk(e.position());
        while (r.slid < want) {
            int i = r.slid++;
            if (me) Jam.slide(i, NOTES);
            else if (a != null && a.song() != null) {
                int n = slide(Show.key(a), i);
                PlayState s = Band.of((LivingEntity) e);
                if (n > 0 && s != null) Band.strike((LivingEntity) e, Hit.KEYS, Hit.of(Hit.NOTE, n, 0, i % 7, 7 + i * 3 / NOTES, s.keys), 130, true);
            }
        }
    }

    private static final int NOTES = 15;

    /** i-я нота такого проезда по ладу песни; 0 — клавиши кончились. */
    static int slide(com.soundgarden.music.Key k, int i) {
        for (int n = 52, at = 0; n < 96; n++) if (k.fits(2, n) && at++ == i) return n;
        return 0;
    }

    private Tricks() {}
}

package com.soundgarden.client;

import com.soundgarden.Soundgarden;
import com.soundgarden.block.DeskBlockEntity;
import com.soundgarden.block.SpeakerBlock;
import com.soundgarden.block.SpeakerBlockEntity;
import com.soundgarden.block.StudioBlockEntity;
import com.soundgarden.music.Hit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;

/**
 * Колонки. Звук не размножается: он один, но стоит там, откуда его слышно от всех колонок сразу, — с той громкостью, какую дали бы
 * они вместе. Поэтому двадцать колонок стоят столько же, сколько одна, а между левой и правой слышно стерео.
 */
final class Speakers {
    /** Дальше этого записи не слышно: столько же стоит в sounds.json. */
    static final double REACH = 48;
    /** Как далеко от усилителя может стоять музыкант, чтобы его повели через колонки. */
    private static final double AROUND = 24;
    private static final int PANS = 5;

    /** Память колонки: когда толкнули диффузор и как сильно; к чему подвешена. */
    static final class Cone {
        private float push;
        private long at;
        Direction.Axis truss;
        long looked = -10000;

        void kick(float k, long now) {
            push = Math.max(now(now), k);
            at = now;
        }

        private float now(long now) { return push * (float) Math.exp(-(now - at) / 95.0); }

        /** Насколько вышел вперёд, 0..1: толчок и дрожь после него. */
        float out(long now) { return now(now) * (0.62F + 0.38F * (float) Math.cos((now - at) * 0.16)); }
    }

    /** Всё, откуда слышен звук из одного места: он сам и колонки. */
    private static final class Field {
        final Vec3 from;
        final List<SpeakerBlockEntity> list;
        final Vec3[] at, face;
        final double[] side;
        final boolean low;
        private final Vec3[] spot = new Vec3[PANS];
        private Vec3 ear = Vec3.ZERO;

        Field(Vec3 from, List<SpeakerBlockEntity> l) {
            this.from = from;
            list = l;
            int n = l.size();
            at = new Vec3[n + 1];
            face = new Vec3[n];
            side = new double[n + 1];
            Vec3 f = Vec3.ZERO;
            boolean sub = false;
            for (int i = 0; i < n; i++) {
                SpeakerBlockEntity s = l.get(i);
                face[i] = Vec3.atLowerCornerOf(s.getBlockState().getValue(SpeakerBlock.FACING).getNormal());
                at[i] = s.getBlockPos().getCenter().add(face[i].scale(0.4));
                f = f.add(face[i]);
                sub |= s.kind() == SpeakerBlock.SUB;
            }
            low = sub;
            at[n] = from;
            double lo = 1e9, hi = -1e9;                                    // кто левее, кто правее для того, кто стоит перед сценой
            for (int i = 0; i <= n; i++) {
                side[i] = at[i].x * f.z - at[i].z * f.x;
                if (f.lengthSqr() > 1e-4) side[i] /= f.length();
                lo = i < n ? Math.min(lo, side[i]) : lo;
                hi = i < n ? Math.max(hi, side[i]) : hi;
            }
            double mid = (lo + hi) / 2, half = (hi - lo) / 2;
            for (int i = 0; i <= n; i++) side[i] = half < 1.2 ? 0 : Math.max(-1, Math.min(1, (side[i] - mid) / half));
        }

        Vec3 spot(Vec3 e, int pan) {
            if (e.distanceToSqr(ear) > 1e-4) {
                ear = e;
                java.util.Arrays.fill(spot, null);
            }
            if (spot[pan] == null) spot[pan] = count(e, pan / 2.0 - 1, REACH);
            return spot[pan];
        }

        Vec3 count(Vec3 e, double pan, double reach) {
            double x = 0, y = 0, z = 0, sum = 0, top = 0;
            int n = face.length;
            for (int i = 0; i <= n; i++) {
                double dx = at[i].x - e.x, dy = at[i].y - e.y, dz = at[i].z - e.z, d = Math.max(0.3, Math.sqrt(dx * dx + dy * dy + dz * dz)), g = 1 - d / reach;
                if (g <= 0) continue;
                g *= i == n ? 0.9 : 0.8 - 0.2 * (face[i].x * dx + face[i].y * dy + face[i].z * dz) / d;      // сзади глуше
                double w = g * g * g * g * (1 + 0.85 * side[i] * pan);
                x += dx / d * w;
                y += dy / d * w;
                z += dz / d * w;
                sum += w;
                top = Math.max(top, g);
            }
            if (sum <= 0) return new Vec3(e.x, e.y + reach * 2, e.z);        // отсюда не слышно
            double len = Math.sqrt(x * x + y * y + z * z), far = Math.max(0.5, reach * (1 - Math.min(1, top + 0.3 * (Math.sqrt(Math.sqrt(sum)) - top))));
            return len < 1e-3 * sum ? new Vec3(e.x, e.y + far, e.z) : new Vec3(e.x + x / len * far, e.y + y / len * far, e.z + z / len * far);
        }
    }

    private static final Map<BlockPos, Field> FIELDS = new HashMap<>();
    /** Кто ведёт — его колонки. */
    private static final Map<Vec3, List<SpeakerBlockEntity>> LINKS = new HashMap<>();
    private static int ticks;

    static void clear() {
        FIELDS.clear();
        LINKS.clear();
        ticks = 0;
    }

    /** Раз в секунду: какая колонка к чему подключена. */
    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (ticks++ % 20 == 0) link(mc);
        if (mc.isPaused() || LINKS.isEmpty()) return;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        for (List<SpeakerBlockEntity> l : LINKS.values()) for (SpeakerBlockEntity s : l)            // изредка из колонки вылетает нотка
            if (s.view instanceof Cone c && Util.getMillis() - c.at < 300 && mc.level.random.nextInt(34) == 0 && !s.isRemoved() && s.getBlockPos().getCenter().distanceToSqr(eye) < 24 * 24) {
                Direction f = s.getBlockState().getValue(SpeakerBlock.FACING);
                Vec3 p = s.getBlockPos().getCenter().add(f.getStepX() * 0.55 + (mc.level.random.nextDouble() - 0.5) * 0.5, 0.35, f.getStepZ() * 0.55 + (mc.level.random.nextDouble() - 0.5) * 0.5);
                mc.level.addParticle(ParticleTypes.NOTE, p.x, p.y, p.z, mc.level.random.nextInt(25) / 24.0, 0, 0);
            }
    }

    private static void link(Minecraft mc) {
        LINKS.clear();
        FIELDS.clear();
        for (DeskBlockEntity d : DeskBlockEntity.CLIENT) if (d instanceof SpeakerBlockEntity s && !s.isRemoved() && s.getLevel() == mc.level) {
            DeskBlockEntity h = s.host();
            BlockPos to = h.getBlockPos();
            if (!h.playing()) {                                            // песни нет — может, крутится портастудия
                double far = SpeakerBlockEntity.LINK * SpeakerBlockEntity.LINK;
                for (StudioBlockEntity t : StudioBlockEntity.CLIENT) {
                    double q = t.getBlockPos().distSqr(s.getBlockPos());
                    if (t.isRemoved() || !t.playing() || t.getLevel() != mc.level || q > far) continue;
                    far = q;
                    to = t.getBlockPos();
                }
            }
            LINKS.computeIfAbsent(to.getCenter(), k -> new ArrayList<>()).add(s);
        }
    }

    private static Field field(Vec3 from) {
        if (LINKS.isEmpty()) return null;
        return FIELDS.computeIfAbsent(BlockPos.containing(from), k -> {
            List<SpeakerBlockEntity> l = new ArrayList<>();
            for (var en : LINKS.entrySet()) if (en.getKey().distanceToSqr(from) < AROUND * AROUND) l.addAll(en.getValue());
            return new Field(from, l);
        });
    }

    private static Vec3 ear() { return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(); }

    /** Где поставить звук отсюда, чтобы он шёл из всех колонок; pan — левее (-1) или правее (1). Колонок нет — там же, где играют. */
    static Vec3 place(Vec3 from, float pan) {
        Field f = field(from);
        return f == null || f.list.isEmpty() ? from : f.spot(ear(), Math.round((Math.max(-1, Math.min(1, pan)) + 1) * (PANS - 1) / 2));
    }

    /** То же для записи игрока: её слышно дальше. */
    static Vec3 place(Vec3 from, double reach) {
        Field f = field(from);
        return f == null || f.list.isEmpty() ? from : f.count(ear(), 0, reach);
    }

    /** Слишком далеко, чтобы играть вслух. */
    static boolean mute(Vec3 from, double far) { return place(from, 0F).distanceToSqr(ear()) > far * far; }

    /** Подключены ли к этому усилителю или пульту колонки — или он и есть колонка. */
    static boolean linked(DeskBlockEntity d) { return d instanceof SpeakerBlockEntity || LINKS.containsKey(d.getBlockPos().getCenter()); }

    /** С сабвуфером низ сильнее. */
    static float low(Vec3 from) {
        Field f = field(from);
        return f != null && f.low ? 1.2F : 1;
    }

    /** Колонка рядом, если играть больше не через что. */
    static SpeakerBlockEntity plug(Vec3 from) {
        SpeakerBlockEntity best = null;
        double far = 16 * 16;
        for (List<SpeakerBlockEntity> l : LINKS.values()) for (SpeakerBlockEntity s : l) {
            double q = s.getBlockPos().getCenter().distanceToSqr(from) * (s.playing() ? 0.1 : 1);
            if (s.isRemoved() || q >= far) continue;
            far = q;
            best = s;
        }
        return best;
    }

    /** Звук пошёл: диффузоры толкнуло. */
    static void pulse(Vec3 from, float k) {
        Field f = field(from);
        if (f == null) return;
        long now = Util.getMillis();
        for (SpeakerBlockEntity s : f.list) cone(s).kick(k, now);
    }

    /** Насколько толкает диффузор этот барабан. */
    static float drum(int kind) { return kind == Hit.KICK || kind == Hit.KICK2 ? 1 : kind == Hit.TOM3 || kind == Hit.TOM4 || kind == Hit.TOM1 || kind == Hit.TOM2 ? 0.6F : kind == Hit.SNARE ? 0.42F : 0.1F; }

    static Cone cone(SpeakerBlockEntity s) {
        if (!(s.view instanceof Cone)) s.view = new Cone();
        return (Cone) s.view;
    }

    private Speakers() {}
}

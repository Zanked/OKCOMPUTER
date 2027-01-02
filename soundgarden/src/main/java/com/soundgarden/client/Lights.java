package com.soundgarden.client;

import com.soundgarden.Soundgarden;
import com.soundgarden.block.DeskBlockEntity;
import com.soundgarden.block.GearBlock;
import com.soundgarden.block.GearBlockEntity;
import com.soundgarden.entity.Person;
import com.soundgarden.music.Hit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Световая программа. Прожекторы одной сцены собраны в ряд и работают вместе: кого ведёт каждый, какой рисунок и цвет —
 * решает программа с пульта или сама песня. Всё считается у клиента, по сети не ходит ничего.
 */
final class Lights {
    /** Белый, вишня, мёд, мята, небо, сакура, слива — краски мода, только ярче: это свет. */
    static final float[][] COLORS = {{1, 0.95F, 0.84F}, {1, 0.27F, 0.24F}, {1, 0.70F, 0.24F}, {0.36F, 1, 0.74F}, {0.36F, 0.68F, 1}, {1, 0.50F, 0.68F}, {0.78F, 0.40F, 1}};
    /** Пары цветов: песня меняет их каждые восемь тактов. */
    private static final int[][] PAIRS = {{4, 2}, {1, 4}, {6, 3}, {5, 4}, {2, 1}, {3, 5}};
    /** Дальше этого луч не тянется. */
    static final double LENGTH = 15;
    /** Программы — порядок GearBlockEntity.SHOWS. */
    static final int AUTO = 0, STARS = 1, FAN = 2, WAVE = 3, CROSS = 4, HALL = 5, BEAT = 6, RAINBOW = 7, DUSK = 8, DARK = 9;
    /** Из чего песня выбирает сама: куплеты и припевы. */
    private static final int[] CALM = {STARS, DUSK}, VERSE = {STARS, FAN, WAVE, STARS, CROSS}, LOUD = {FAN, CROSS, HALL, BEAT, RAINBOW, WAVE};

    /** Один прожектор: куда смотрит, каким цветом и как ярко. Углы — как у игрока, градусы. */
    static final class Spot {
        float yaw, pitch, power, length = 6, r = 1, g = 1, b = 1;
        private float toYaw, toPitch, toPower, toLength = 6;
        private final float[] color = {1, 1, 1};
        private long at;
        boolean set;
        /** Насколько луч видно: на солнце — еле-еле, в зале и ночью — целиком. */
        float seen = 1;
        Direction side;
        /** Место в ряду: который по счёту и из скольких. */
        private Rig rig;
        private int i, n = 1;
        /** К чему прикручен: ось фермы за креплением или null. */
        Direction.Axis truss;
        private int look;

        Vec3 dir() { return Vec3.directionFromRotation(pitch, yaw); }
    }

    /** Лазер: веер лучей. */
    static final class Laser {
        static final int BEAMS = 7;
        float power, r, g, b, seen = 1;
        final float[] length = new float[BEAMS];
        private final float[] yaw = new float[BEAMS], pitch = new float[BEAMS];
        private long at;
        private int scan;
        Direction.Axis truss;

        Vec3 dir(int i) { return Vec3.directionFromRotation(pitch[i], yaw[i]); }
    }

    /** Дым-машина, фонтан, пушка, огонь: когда сработает снова. */
    private static final class Machine {
        int wait = 10, left, quiet = 999;
        long bar = Long.MIN_VALUE;
        boolean loud = true, was;
        float last;
    }

    /** Приборы одной сцены, слева направо, и кто на ней стоит. */
    private static final class Rig {
        final List<GearBlockEntity> lamps = new ArrayList<>();
        final List<Entity> stars = new ArrayList<>();
        Vec3 center = Vec3.ZERO, hall = new Vec3(0, 0, 1), side = new Vec3(1, 0, 0);
        int show;
    }

    private static final Set<GearBlockEntity> SPOTS = Collections.newSetFromMap(new WeakHashMap<>()), CONSOLES = Collections.newSetFromMap(new WeakHashMap<>());
    private static List<Rig> rigs = List.of();
    private static int ticks;

    static void clear() {
        SPOTS.clear();
        CONSOLES.clear();
        CRASH.clear();
        rigs = List.of();
    }

    // ---------------------------------------------------------------- удары, на которые отвечает свет
    private record Crash(Vec3 at, long when) {}
    private static final List<Crash> CRASH = new ArrayList<>();

    static void drum(Vec3 at, int kind, long now) {
        if (kind != Hit.CRASH && kind != Hit.CRASH2 && kind != Hit.CHINA) return;
        CRASH.removeIf(c -> now - c.when > 900);
        if (CRASH.size() < 12 && CRASH.stream().noneMatch(c -> now - c.when < 340)) CRASH.add(new Crash(at, now));   // вспышки не чаще трёх в секунду
    }

    private static boolean soft() { return Minecraft.getInstance().options.hideLightningFlash().get(); }

    /** Вспышка от тарелки рядом, 0..1. Кто отключил вспышки молний в настройках игры, не увидит и этих. */
    private static float flash(Vec3 at, long now) {
        if (soft()) return 0;
        float f = 0;
        for (Crash c : CRASH) if (c.at.distanceToSqr(at) < GearBlock.RANGE * GearBlock.RANGE) f = Math.max(f, (float) Math.exp(-(now - c.when) / 170.0));
        return f;
    }

    // ---------------------------------------------------------------- сцена целиком, раз в секунду
    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (++ticks % 20 == 0) rig(mc);
        if (ticks % 2 == 0) for (var en : Band.playing().entrySet()) if (mc.level.getEntity(en.getKey()) instanceof Person p) {   // кто попал в луч, тот и светлее
            tint(p.getX(), p.getY() + 1.2, p.getZ(), LIT);
            en.getValue().glow += (Math.min(1, LIT[3]) - en.getValue().glow) * 0.4F;
        }
    }

    private static final float[] LIT = new float[4];

    private static void rig(Minecraft mc) {
        List<GearBlockEntity> free = new ArrayList<>();
        for (GearBlockEntity e : SPOTS) if (!e.isRemoved() && e.getLevel() == mc.level) free.add(e);
        CONSOLES.removeIf(e -> e.isRemoved() || e.getLevel() != mc.level);
        free.sort(Comparator.comparingLong(e -> e.getBlockPos().asLong()));
        List<Rig> all = new ArrayList<>();
        while (!free.isEmpty()) {                                          // соседние приборы — одна сцена
            Rig r = new Rig();
            r.lamps.add(free.removeFirst());
            for (int i = 0; i < r.lamps.size(); i++) {
                BlockPos at = r.lamps.get(i).getBlockPos();
                free.removeIf(e -> e.getBlockPos().distSqr(at) < 13 * 13 && e.getBlockPos().distSqr(r.lamps.getFirst().getBlockPos()) < 40 * 40 && r.lamps.add(e));
            }
            all.add(r);
        }
        for (Rig r : all) {
            Vec3 mid = Vec3.ZERO, face = Vec3.ZERO;
            for (GearBlockEntity e : r.lamps) {
                mid = mid.add(e.getBlockPos().getCenter());
                face = face.add(Vec3.atLowerCornerOf(e.getBlockState().getValue(GearBlock.FACING).getNormal()));
            }
            Vec3 middle = mid.scale(1.0 / r.lamps.size());
            for (int id : Band.playing().keySet()) {
                Entity q = mc.level.getEntity(id);
                if (q != null && q.position().distanceToSqr(middle) < 26 * 26) r.stars.add(q);
            }
            Vec3 c = Vec3.ZERO;
            for (Entity q : r.stars) c = c.add(q.position());
            DeskBlockEntity d = Band.desk(r.stars.isEmpty() ? middle : c.scale(1.0 / r.stars.size()));
            if (d != null) face = Vec3.atLowerCornerOf(d.getBlockState().getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING).getNormal());
            r.hall = face.horizontalDistanceSqr() < 0.01 ? new Vec3(0, 0, 1) : new Vec3(face.x, 0, face.z).normalize();
            r.side = new Vec3(-r.hall.z, 0, r.hall.x);
            r.center = r.stars.isEmpty() ? new Vec3(middle.x, middle.y - 4, middle.z) : c.scale(1.0 / r.stars.size());
            r.stars.sort(Comparator.comparingDouble((Entity q) -> q.position().dot(r.side)).thenComparingInt(Entity::getId));
            r.lamps.sort(Comparator.comparingDouble((GearBlockEntity e) -> e.getBlockPos().getCenter().dot(r.side)).thenComparingLong(e -> e.getBlockPos().asLong()));
            double far = 32 * 32;
            for (GearBlockEntity e : CONSOLES) {
                double q = e.getBlockPos().getCenter().distanceToSqr(middle);
                if (q < far) {
                    far = q;
                    r.show = e.color();
                }
            }
            for (int i = 0; i < r.lamps.size(); i++) {
                Spot s = of(r.lamps.get(i));
                s.rig = r;
                s.i = i;
                s.n = r.lamps.size();
            }
        }
        rigs = all;
    }

    // ---------------------------------------------------------------- раз в такт игры, каждый прибор
    static void tick(GearBlockEntity e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        Vec3 at = e.getBlockPos().getCenter();
        if (e.kind() == GearBlock.CONSOLE) {
            CONSOLES.add(e);
            return;
        }
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(at) > 80 * 80) return;
        switch (e.kind()) {
            case GearBlock.SPOT -> spot(e, at, mc);
            case GearBlock.LASER -> laser(e, at, mc);
            case GearBlock.FOG, GearBlock.SPARK, GearBlock.CONFETTI, GearBlock.FLAME -> machine(e, at, mc);
            default -> {}
        }
    }

    private static float seen(Minecraft mc, BlockPos p) { return 1 - 0.68F * mc.level.getSkyDarken(1) * mc.level.getBrightness(LightLayer.SKY, p) / 15F; }

    /** Ось фермы, к которой прикручен прибор; null — не к ферме. */
    static Direction.Axis truss(GearBlockEntity e) {
        Direction to = support(e);
        var s = e.getLevel().getBlockState(e.getBlockPos().relative(to));
        return s.is(Soundgarden.TRUSS.get()) ? s.getValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS) : null;
    }

    static Direction support(GearBlockEntity e) {
        var s = e.getBlockState();
        return s.getValue(GearBlock.WALL) ? s.getValue(GearBlock.FACING).getOpposite() : s.getValue(GearBlock.HANGING) ? Direction.UP : Direction.DOWN;
    }

    private static BlockHitResult clip(Minecraft mc, Vec3 at, Vec3 d, double len) {
        return mc.level.clip(new ClipContext(at.add(d.scale(0.6)), at.add(d.scale(len)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
    }

    private static void spot(GearBlockEntity e, Vec3 at, Minecraft mc) {
        Spot s = of(e);
        if (s.look-- <= 0) {
            s.look = 20;
            s.truss = truss(e);
            s.seen = seen(mc, e.getBlockPos());
        }
        if (!e.getBlockState().getValue(GearBlock.LIT) || s.power < 0.02F || (mc.level.getGameTime() + e.getBlockPos().asLong()) % 3 != 0) return;
        Vec3 d = s.dir();
        BlockHitResult h = clip(mc, at, d, LENGTH);
        s.side = h.getType() == HitResult.Type.BLOCK ? h.getDirection() : null;
        s.toLength = s.side == null ? (float) LENGTH : (float) h.getLocation().distanceTo(at);
    }

    private static Spot of(GearBlockEntity e) {
        if (!(e.show instanceof Spot)) e.show = new Spot();
        SPOTS.add(e);
        return (Spot) e.show;
    }

    // ---------------------------------------------------------------- каждый кадр
    static Spot frame(GearBlockEntity e) {
        Spot s = of(e);
        long now = Util.getMillis();
        float dt = Math.min(100, now - s.at);
        if (dt <= 0) return s;
        s.at = now;
        aim(s, e, now);
        float turn = 1 - (float) Math.exp(-dt / 190), glow = 1 - (float) Math.exp(-dt / (s.toPower > s.power ? 35 : 130));
        if (!s.set) {
            turn = 1;
            s.set = true;
        }
        s.yaw += Mth.wrapDegrees(s.toYaw - s.yaw) * turn;
        s.pitch += (s.toPitch - s.pitch) * turn;
        s.power += (s.toPower - s.power) * glow;
        s.length += (s.toLength - s.length) * (1 - (float) Math.exp(-dt / 60));
        s.r += (s.color[0] - s.r) * glow;
        s.g += (s.color[1] - s.g) * glow;
        s.b += (s.color[2] - s.b) * glow;
        return s;
    }

    /** Программа, которую песня выбрала сама: меняется с куплетом и раз в восемь тактов. */
    private static int pick(double beats, double p) {
        if (p <= 0.05) return DUSK;
        int part = (int) Math.floor(beats / 32);
        int[] l = p < 1.5 ? CALM : p < 2.5 ? VERSE : LOUD;
        return l[Math.floorMod(part * 5 + (p < 2.5 ? 0 : 2), l.length)];
    }

    private static double wave(double x) { return 0.5 + 0.5 * Math.sin(x); }

    private static void aim(Spot s, GearBlockEntity e, long now) {
        var st = e.getBlockState();
        boolean hung = st.getValue(GearBlock.HANGING), on = st.getValue(GearBlock.LIT);
        Vec3 at = e.getBlockPos().getCenter();
        Rig r = s.rig;
        double[] b = on ? Show.beat(at) : null;
        int own = e.color();
        if (!on || r == null) {
            s.toYaw = st.getValue(GearBlock.FACING).toYRot();
            s.toPitch = hung ? 42 : -38;
            s.toPower = 0;
            return;
        }
        double x = b == null ? now / 600.0 : b[0], u = s.n < 2 ? 0 : s.i * 2.0 / (s.n - 1) - 1;      // место в ряду: -1 слева, 1 справа
        float p = b == null ? 2 : (float) b[1], beat = (float) Math.pow(wave((x + 0.25) * Math.PI * 2), 2);
        boolean classic = b != null && b[2] == 3, over = b != null && p <= 0.05F;
        int show = r.show == AUTO ? classic ? STARS : pick(x, p) : r.show;
        int[] pair = PAIRS[Math.floorMod((int) Math.floor(x / 32), PAIRS.length)];
        int star = star(s, r, x);
        Vec3 who = star < 0 ? r.center.add(r.side.scale(u * 4)) : r.stars.get(star).position(), to = who.add(0, 1.15, 0);
        float power = 0.7F, yaw = 0, pitch = 0;
        float[] c = COLORS[pair[s.i & 1]];
        boolean free = false;                                              // смотрит не в точку, а под углом
        switch (show) {
            case FAN -> {                                                  // веер дышит: сходится и раскрывается
                double open = 2 + 7 * wave(x * Math.PI / 8);
                to = r.center.add(r.side.scale(u * open)).add(r.hall.scale(1 + 2 * wave(x * Math.PI / 16))).add(0, 0.2, 0);
                power = 0.62F + 0.28F * beat;
            }
            case WAVE -> {                                                 // волна бежит по ряду
                double w = wave(x * Math.PI / 2 - u * Math.PI);
                to = r.center.add(r.side.scale(u * 7)).add(r.hall.scale(1 + 5 * w)).add(0, 0.2, 0);
                power = 0.15F + 0.85F * (float) (w * w);
            }
            case CROSS -> {                                                // крест-накрест через сцену
                to = r.center.add(r.side.scale(-u * 6 + 1.5 * Math.sin(x * Math.PI / 8))).add(r.hall.scale(1.5 * Math.cos(x * Math.PI / 8))).add(0, 0.6, 0);
                power = 0.45F + 0.45F * (Math.floorMod((int) Math.floor(x) + s.i, 2) == 0 ? beat : 0.25F);
            }
            case HALL -> {                                                 // по залу
                free = true;
                yaw = (float) (Math.toDegrees(Math.atan2(-r.hall.x, r.hall.z)) + 42 * Math.sin(x * Math.PI / 8 + s.i * 1.9));
                pitch = (hung ? 34 : -28) + 14 * (float) Math.sin(x * Math.PI / 6 + s.i * 1.1);
                power = 0.55F + 0.30F * beat;
            }
            case BEAT -> {                                                 // вспышка на долю; кому вспышки мешают — мягко
                double ms = b == null || b.length < 4 ? 500 : b[3], y = ms < 340 ? x / 2 : x, in = y - Math.floor(y);
                boolean mine = Math.floorMod((int) Math.floor(y) + s.i, 2) == 0;
                power = soft() ? 0.45F + 0.25F * beat : mine ? 1.25F * (float) Math.exp(-in * 5.5) : 0.12F;
                c = mine && !soft() ? COLORS[0] : c;
            }
            case RAINBOW -> {                                              // радуга течёт вдоль ряда
                double open = 4 + 3 * Math.sin(x * Math.PI / 16);
                to = r.center.add(r.side.scale(u * open)).add(r.hall.scale(2 * wave(x * Math.PI / 8 + s.i))).add(0, 0.2, 0);
                c = hue(x / 16 - u * 0.5);
                power = 0.66F + 0.20F * beat;
            }
            case DUSK -> {                                                 // полумрак: один густой цвет
                to = r.center.add(r.side.scale(u * 5 + 0.8 * Math.sin(x * Math.PI / 16 + s.i))).add(0, 0.2, 0);
                c = COLORS[pair[0]];
                power = 0.30F + 0.07F * (float) Math.sin(x * Math.PI / 8 + s.i);
            }
            case DARK -> power = 0;
            default -> {                                                   // каждому музыканту свой луч
                power = classic ? 0.50F + 0.14F * p : 0.62F + 0.22F * beat * Math.min(1, p / 2);
                to = to.add(r.side.scale(0.18 * Math.sin(x * Math.PI / 8 + s.i * 1.7)));
                if (classic) c = COLORS[0];
                else if (p < 2.5F) c = mix(c, 0.35F);
            }
        }
        if (over) power = Math.min(power, 0.16F);                          // песня кончилась — сцена в полумраке
        if (b == null) power *= st.getValue(GearBlock.POWERED) ? 1 : 0.5F;
        if (own > 0) c = COLORS[own - 1];
        if (!free) {
            Vec3 d = to.subtract(at);
            yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        }
        float f = b == null || over || classic || show == DARK || show == DUSK ? 0 : flash(at, now);
        s.toYaw = yaw;
        s.toPitch = Mth.clamp(pitch, hung ? -20 : -88, hung ? 88 : 20);
        s.toPower = Math.max(power, 1.25F * f);
        float w = Math.min(1, f * 1.2F);
        for (int i = 0; i < 3; i++) s.color[i] = Mth.lerp(w, c[i], 1);
    }

    /** Кого ведёт прожектор: приборов больше — на каждого по несколько, меньше — переходят от одного к другому. */
    private static int star(Spot s, Rig r, double beats) {
        int n = r.stars.size();
        if (n == 0) return -1;
        int i = s.n >= n ? s.i * n / s.n : Math.floorMod(s.i * n / s.n + (int) Math.floor(beats / 16), n);
        return r.stars.get(i).isRemoved() ? -1 : i;
    }

    private static float[] mix(float[] c, float white) { return new float[]{Mth.lerp(white, c[0], 1), Mth.lerp(white, c[1], 0.95F), Mth.lerp(white, c[2], 0.84F)}; }

    static float[] hue(double h) {
        double q = (h - Math.floor(h)) * 6;
        float[] c = new float[3];
        for (int i = 0; i < 3; i++) c[i] = 0.24F + 0.76F * (float) Mth.clamp(Math.abs((q + 6 - i * 2) % 6 - 3) - 1, 0, 1);
        return c;
    }

    /** Насколько освещён музыкант, 0..14: лучи рисуются, а это — свет на нём самом. */
    static int onStar(Person e) {
        PlayState s = Band.playing().get(e.getId());
        return s == null ? 0 : Math.round(s.glow * 14);
    }

    /** Каким светом подкрашен дым в этом месте: {r, g, b, сила}. */
    static void tint(double x, double y, double z, float[] out) {
        out[0] = out[1] = out[2] = out[3] = 0;
        for (Rig r : rigs) for (GearBlockEntity e : r.lamps) {
            if (e.isRemoved() || !(e.show instanceof Spot s) || s.power < 0.05F) continue;
            Vec3 c = e.getBlockPos().getCenter(), d = s.dir();
            double vx = x - c.x, vy = y - c.y, vz = z - c.z, along = vx * d.x + vy * d.y + vz * d.z;
            if (along < 0 || along > s.length + 1) continue;
            double off = Math.sqrt(Math.max(0, vx * vx + vy * vy + vz * vz - along * along)), wide = 0.5 + along * 0.22;
            if (off > wide * 2) continue;
            float k = s.power * (float) Math.exp(-off * off / (wide * wide));
            out[0] += s.r * k;
            out[1] += s.g * k;
            out[2] += s.b * k;
            out[3] += k;
        }
    }

    // ---------------------------------------------------------------- лазер
    private static void laser(GearBlockEntity e, Vec3 at, Minecraft mc) {
        if (!(e.show instanceof Laser)) e.show = new Laser();
        Laser l = (Laser) e.show;
        if (l.scan-- % 20 == 0) {
            l.truss = truss(e);
            l.seen = 0.35F + 0.65F * seen(mc, e.getBlockPos());
            if (l.scan < 0) l.scan = 1000;
        }
        if (l.power < 0.02F) return;
        int i = (int) Math.floorMod(mc.level.getGameTime(), (long) Laser.BEAMS);            // по одному лучу за такт
        BlockHitResult h = clip(mc, at, l.dir(i), 26);
        l.length[i] = h.getType() == HitResult.Type.BLOCK ? (float) h.getLocation().distanceTo(at) : 26;
    }

    static Laser frameLaser(GearBlockEntity e) {
        if (!(e.show instanceof Laser)) e.show = new Laser();
        Laser l = (Laser) e.show;
        long now = Util.getMillis();
        float dt = Math.min(100, now - l.at);
        if (dt <= 0) return l;
        l.at = now;
        Vec3 at = e.getBlockPos().getCenter();
        double[] b = Show.beat(at);
        boolean powered = e.getBlockState().getValue(GearBlock.POWERED);
        int show = show(at);
        float want = show == DARK ? 0 : powered ? 0.9F : b == null || b[2] == 3 ? 0 : b[1] >= 2.5 ? 1 : b[1] >= 1.5 && show != DUSK ? 0.55F : 0;
        l.power += (want - l.power) * (1 - (float) Math.exp(-dt / 160));
        double x = b == null ? now / 600.0 : b[0];
        float[] c = e.color() > 0 ? COLORS[e.color() - 1] : show == RAINBOW ? hue(x / 16) : COLORS[new int[]{3, 5, 4, 2}[Math.floorMod((int) Math.floor(x / 16), 4)]];
        float k = 1 - (float) Math.exp(-dt / 200);
        l.r += (c[0] - l.r) * k;
        l.g += (c[1] - l.g) * k;
        l.b += (c[2] - l.b) * k;
        boolean hung = e.getBlockState().getValue(GearBlock.HANGING);
        float rest = e.getBlockState().getValue(GearBlock.FACING).toYRot(), up = hung ? 16 : -14;
        int kind = Math.floorMod((int) Math.floor(x / 32), 4);             // веер, крест, волна, тоннель
        double sweep = Math.sin(x * Math.PI / 4);
        for (int i = 0; i < Laser.BEAMS; i++) {
            double q = i * 2.0 / (Laser.BEAMS - 1) - 1;
            double yaw = switch (kind) {
                case 1 -> (i % 2 == 0 ? 1 : -1) * 34 * sweep + q * 12;
                case 3 -> 24 * Math.cos(x * Math.PI / 4 + i * Math.PI * 2 / Laser.BEAMS);
                default -> q * (18 + 20 * wave(x * Math.PI / 8)) + (kind == 0 ? 16 * sweep : 0);
            }, pitch = switch (kind) {
                case 1 -> 8 * Math.cos(x * Math.PI / 4);
                case 2 -> 9 * Math.sin(x * Math.PI / 2 + i * 0.9);
                case 3 -> 12 * Math.sin(x * Math.PI / 4 + i * Math.PI * 2 / Laser.BEAMS);
                default -> 6 * Math.sin(x * Math.PI / 8);
            };
            l.yaw[i] = rest + (float) yaw;
            l.pitch[i] = up + (float) pitch;
            if (l.length[i] == 0) l.length[i] = 12;
        }
        return l;
    }

    /** Программа ближнего пульта. */
    static int show(Vec3 at) {
        int out = AUTO;
        double far = 32 * 32;
        for (GearBlockEntity e : CONSOLES) {
            double q = e.getBlockPos().getCenter().distanceToSqr(at);
            if (!e.isRemoved() && q < far) {
                far = q;
                out = e.color();
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- дым, искры, огонь, конфетти
    private static void sound(Minecraft mc, Vec3 at, net.minecraft.sounds.SoundEvent s, float loud) { mc.level.playLocalSound(at.x, at.y, at.z, s, SoundSource.BLOCKS, loud, 0.95F + mc.level.random.nextFloat() * 0.1F, false); }

    private static void machine(GearBlockEntity e, Vec3 at, Minecraft mc) {
        if (!(e.show instanceof Machine)) e.show = new Machine();
        Machine m = (Machine) e.show;
        boolean powered = e.getBlockState().getValue(GearBlock.POWERED);
        double[] b = at.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) < 64 * 64 ? Show.beat(at) : null;
        ParticleStatus how = mc.options.particles().get();
        Direction f = e.getBlockState().getValue(GearBlock.FACING);
        if (e.kind() == GearBlock.FOG) {
            if (b == null && !powered) {
                m.wait = Math.min(m.wait, 20);
                m.left = 0;
                return;
            }
            if (m.left == 0 && --m.wait <= 0) {
                m.left = 36;
                m.wait = b != null && b[1] < 1.5 ? 50 : 90;                  // в тихих местах дыма больше
                sound(mc, at, Soundgarden.FOG.get(), 0.45F);
            }
            if (m.left > 0 && m.left-- % (how == ParticleStatus.ALL ? 2 : 4) == 0 && how != ParticleStatus.MINIMAL) Puffs.fog(mc, at, f);
            return;
        }
        float p = b == null || b[2] == 3 || show(at) == DARK ? 0 : (float) b[1];       // под оркестр не стреляем
        m.quiet++;
        boolean rise = p >= 2.8F && !m.loud, edge = powered && !m.was, end = m.last > 1 && b != null && p <= 0.05F, hand = e.fire;
        m.last = b == null ? 0 : p;
        m.was = powered;
        e.fire = false;
        if (p < 2.3F) m.loud = false;
        else if (p >= 2.8F) m.loud = true;
        switch (e.kind()) {
            case GearBlock.CONFETTI -> {                                   // на взлёт в припев и на последний удар
                if (hand && m.quiet > 10 || edge || (rise || end) && m.quiet > 300) {
                    m.quiet = 0;
                    sound(mc, at, Soundgarden.POP.get(), 0.8F);
                    Puffs.paper(mc, at, f, how == ParticleStatus.ALL ? 90 : how == ParticleStatus.DECREASED ? 45 : 16);
                }
            }
            case GearBlock.FLAME -> {                                      // в тяжёлых припевах — на сильную долю
                long bar = b == null ? 0 : (long) Math.floor(b[0] / 4);
                boolean drop = p >= 2.8F && b[2] == 2 && bar != m.bar && bar % 2 == 0 || rise;
                if (b != null) m.bar = bar;
                if (hand && m.quiet > 8 || (powered ? edge || m.quiet > 30 : drop && m.quiet > 24)) {
                    m.left = 11;
                    m.quiet = 0;
                    sound(mc, at, Soundgarden.BLAZE.get(), 0.6F);
                }
                if (m.left > 0) Puffs.fire(mc, at, m.left-- / 11F, how == ParticleStatus.ALL ? 5 : how == ParticleStatus.DECREASED ? 3 : 1);
            }
            default -> {                                                   // фонтан: бьёт, когда песня взлетает в припев, и на красный камень
                if (hand && m.quiet > 20 || (powered ? edge || m.quiet > 44 : rise && m.quiet > 160)) {
                    m.left = 34;
                    m.quiet = 0;
                    sound(mc, at, Soundgarden.SPARKS.get(), 0.7F);
                }
                if (m.left > 0) Puffs.sparks(mc, at, Math.min(1, m.left-- / 12F), how == ParticleStatus.ALL ? 7 : how == ParticleStatus.DECREASED ? 3 : 1);
            }
        }
    }

    private Lights() {}
}

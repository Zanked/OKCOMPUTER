package com.gruppa.client;

import com.gruppa.Gruppa;
import com.gruppa.block.GearBlock;
import com.gruppa.block.GearBlockEntity;
import com.gruppa.entity.Person;
import com.gruppa.music.Hit;
import java.util.ArrayList;
import java.util.Collections;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Световая программа: что делает каждый прожектор, дым-машина и фонтан под эту долю и силу песни. Всё считается у клиента. */
final class Lights {
    /** Белый, вишня, мёд, мята, небо, сакура, слива — краски мода, только ярче: это свет. */
    private static final float[][] COLORS = {{1, 0.95F, 0.84F}, {1, 0.27F, 0.24F}, {1, 0.70F, 0.24F}, {0.36F, 1, 0.74F}, {0.36F, 0.68F, 1}, {1, 0.50F, 0.68F}, {0.78F, 0.40F, 1}};
    /** Пары цветов: песня меняет их каждые восемь тактов. */
    private static final int[][] PAIRS = {{4, 2}, {1, 4}, {6, 3}, {5, 4}, {2, 1}, {3, 5}};
    /** Дальше этого луч не тянется. */
    static final double LENGTH = 15;

    /** Один прожектор: куда смотрит, каким цветом и как ярко. Углы — как у игрока, градусы. */
    static final class Spot {
        float yaw, pitch, power, length = 6, r = 1, g = 1, b = 1;
        private float toYaw, toPitch, toPower, toLength = 6;
        private final float[] color = {1, 1, 1};
        private long at;
        private int scan;
        boolean set;
        /** Насколько луч видно: на солнце — еле-еле, в зале и ночью — целиком. */
        float seen = 1;
        Direction side;
        private Vec3 star;
        private int starId;

        Vec3 dir() { return Vec3.directionFromRotation(pitch, yaw); }
    }

    /** Дым-машина или фонтан: когда включится снова. */
    private static final class Machine {
        int wait = 10, left, quiet = 999;
        boolean loud = true, was;
    }

    private static final Set<GearBlockEntity> SPOTS = Collections.newSetFromMap(new WeakHashMap<>());

    static void clear() {
        SPOTS.clear();
        CRASH.clear();
    }

    // ---------------------------------------------------------------- удары, на которые отвечает свет
    private record Crash(Vec3 at, long when) {}
    private static final List<Crash> CRASH = new ArrayList<>();

    static void drum(Vec3 at, int kind, long now) {
        if (kind != Hit.CRASH && kind != Hit.CRASH2 && kind != Hit.CHINA) return;
        CRASH.removeIf(c -> now - c.when > 900);
        if (CRASH.size() < 12) CRASH.add(new Crash(at, now));
    }

    /** Вспышка от тарелки рядом, 0..1. Кто отключил вспышки молний в настройках игры, не увидит и этих. */
    private static float flash(Vec3 at, long now) {
        if (Minecraft.getInstance().options.hideLightningFlash().get()) return 0;
        float f = 0;
        for (Crash c : CRASH) if (c.at.distanceToSqr(at) < GearBlock.RANGE * GearBlock.RANGE) f = Math.max(f, (float) Math.exp(-(now - c.when) / 170.0));
        return f;
    }

    // ---------------------------------------------------------------- раз в такт игры
    static void tick(GearBlockEntity e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        Vec3 at = e.getBlockPos().getCenter();
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(at) > 80 * 80) return;
        if (e.kind() == GearBlock.SPOT) spot(e, at, mc);
        else if (e.kind() >= 0) machine(e, at, mc);
    }

    private static int seed(BlockPos p) { return p.getX() * 3 + p.getZ() * 5 + p.getY(); }

    private static void spot(GearBlockEntity e, Vec3 at, Minecraft mc) {
        Spot s = of(e);
        if (!e.getBlockState().getValue(GearBlock.LIT)) return;
        if (--s.scan <= 0) {
            s.scan = 8;
            star(s, e, at, mc);
            s.seen = 1 - 0.68F * mc.level.getSkyDarken(1) * mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, e.getBlockPos()) / 15F;
        }
        if ((mc.level.getGameTime() + e.getBlockPos().asLong()) % 2 != 0) return;
        Vec3 d = s.dir();
        BlockHitResult h = mc.level.clip(new ClipContext(at.add(d.scale(0.6)), at.add(d.scale(LENGTH)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
        s.side = h.getType() == HitResult.Type.BLOCK ? h.getDirection() : null;
        s.toLength = s.side == null ? (float) LENGTH : (float) h.getLocation().distanceTo(at);
    }

    /** Кого этот прожектор ведёт: музыкантов рядом разбирают по порядку. */
    private static void star(Spot s, GearBlockEntity e, Vec3 at, Minecraft mc) {
        List<Entity> who = new ArrayList<>();
        for (int id : Band.playing().keySet()) {
            Entity q = mc.level.getEntity(id);
            if (q != null && q.position().distanceToSqr(at) < 18 * 18) who.add(q);
        }
        who.sort(java.util.Comparator.comparingInt(Entity::getId));
        Entity q = who.isEmpty() ? null : who.get(Math.floorMod(seed(e.getBlockPos()), who.size()));
        s.star = q == null ? null : q.position().add(0, 1.15, 0);
        s.starId = q == null ? -1 : q.getId();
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
        if (s.starId >= 0 && s.power > 0.15F && Minecraft.getInstance().level.getEntity(s.starId) instanceof Person p) {
            PlayState q = Band.playing().get(p.getId());
            if (q != null) {
                if (now - q.glowAt > 120) q.glow = 0;
                q.glow = Math.max(q.glow * 0.9F, Math.min(1, s.power));
                q.glowAt = now;
            }
        }
        return s;
    }

    private static void aim(Spot s, GearBlockEntity e, long now) {
        var st = e.getBlockState();
        boolean hung = st.getValue(GearBlock.HANGING), on = st.getValue(GearBlock.LIT);
        float rest = st.getValue(GearBlock.FACING).toYRot(), yaw = rest, pitch = hung ? 42 : -38;
        int n = seed(e.getBlockPos());
        Vec3 at = e.getBlockPos().getCenter();
        double[] b = on ? Show.beat(at) : null;
        if (s.star != null && on) {
            Vec3 d = s.star.subtract(at);
            yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        }
        float power = on ? st.getValue(GearBlock.POWERED) ? 0.75F : 0.35F : 0;
        int own = e.color(), c = own > 0 ? own - 1 : 0;
        if (b != null) {
            double x = b[0];
            float p = (float) b[1], pulse = (float) Math.pow(0.5 + 0.5 * Math.cos(x * Math.PI * 2), 2);
            int[] pair = PAIRS[Math.floorMod((int) Math.floor(x / 32), PAIRS.length)];
            if (b[2] == 3 && p > 0.05F) {                                  // оркестр: спокойный тёплый свет, громче музыка — ярче сцена
                power = 0.50F + 0.14F * p;
                yaw += 3 * (float) Math.sin(x * Math.PI / 16 + n);
            } else if (p <= 0.05F) power = 0.10F;                                 // песня кончилась — сцена в полумраке
            else if (p < 1.5F) {                                           // тихо: один ровный цвет, луч медленно дышит
                power = 0.40F + 0.08F * (float) Math.sin(x * Math.PI / 8 + n);
                yaw += 5 * (float) Math.sin(x * Math.PI / 8 + n);
                if (own == 0) c = pair[0];
            } else if (p < 2.5F) {                                         // куплет: пульс через один
                power = 0.55F + 0.30F * (Math.floorMod((int) Math.floor(x) + n, 2) == 0 ? pulse : 0.2F);
                yaw += 10 * (float) Math.sin(x * Math.PI / 8 + n * 1.7);
                if (own == 0) c = pair[n & 1];
            } else {                                                       // припев: лучи машут, цвета меняются каждую долю
                power = 0.70F + 0.35F * pulse;
                yaw += 34 * (float) Math.sin(x * Math.PI / 4 + n * 2.1);
                pitch += (hung ? -9 : -16) + 11 * (float) Math.cos(x * Math.PI / 4 + n * 1.3);
                if (own == 0) c = pair[Math.floorMod((int) Math.floor(x) + n, 2)];
            }
        }
        float f = b == null || b[1] <= 0.05F ? 0 : flash(at, now);
        s.toYaw = yaw;
        s.toPitch = Mth.clamp(pitch, hung ? -20 : -88, hung ? 88 : 20);
        s.toPower = Math.max(power, 1.35F * f);
        float w = Math.min(1, f * 1.2F);
        for (int i = 0; i < 3; i++) s.color[i] = Mth.lerp(w, COLORS[c][i], 1);
    }

    /** Насколько освещён музыкант, 0..14: лучи рисуются, а это — свет на нём самом. */
    static int onStar(Person e) {
        PlayState s = Band.playing().get(e.getId());
        return s == null || Util.getMillis() - s.glowAt > 200 ? 0 : Math.round(s.glow * 14);
    }

    /** Каким светом подкрашен дым в этом месте: {r, g, b, сила}. */
    static void tint(double x, double y, double z, float[] out) {
        out[0] = out[1] = out[2] = out[3] = 0;
        for (GearBlockEntity e : SPOTS) {
            if (e.isRemoved() || !(e.show instanceof Spot s) || s.power < 0.05F) continue;
            Vec3 d = s.dir(), v = new Vec3(x, y, z).subtract(e.getBlockPos().getCenter());
            double along = v.dot(d);
            if (along < 0 || along > s.length + 1) continue;
            double off = Math.sqrt(Math.max(0, v.lengthSqr() - along * along)), wide = 0.5 + along * 0.22;
            if (off > wide * 2) continue;
            float k = s.power * (float) Math.exp(-off * off / (wide * wide));
            out[0] += s.r * k;
            out[1] += s.g * k;
            out[2] += s.b * k;
            out[3] += k;
        }
    }

    // ---------------------------------------------------------------- дым и искры
    private static void machine(GearBlockEntity e, Vec3 at, Minecraft mc) {
        if (!(e.show instanceof Machine)) e.show = new Machine();
        Machine m = (Machine) e.show;
        boolean powered = e.getBlockState().getValue(GearBlock.POWERED);
        double[] b = at.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) < 64 * 64 ? Show.beat(at) : null;
        ParticleStatus how = mc.options.particles().get();
        if (e.kind() == GearBlock.FOG) {
            if (b == null && !powered) {
                m.wait = Math.min(m.wait, 20);
                m.left = 0;
                return;
            }
            if (m.left == 0 && --m.wait <= 0) {
                m.left = 36;
                m.wait = b != null && b[1] < 1.5 ? 50 : 90;                  // в тихих местах дыма больше
                mc.level.playLocalSound(at.x, at.y, at.z, Gruppa.FOG.get(), SoundSource.BLOCKS, 0.45F, 0.95F + mc.level.random.nextFloat() * 0.1F, false);
            }
            if (m.left > 0 && m.left-- % (how == ParticleStatus.ALL ? 2 : 4) == 0 && how != ParticleStatus.MINIMAL) Puffs.fog(mc, at, e.getBlockState().getValue(GearBlock.FACING));
            return;
        }
        // фонтан: бьёт, когда песня взлетает в припев, и на красный камень
        float p = b == null || b[2] == 3 ? 0 : (float) b[1];                 // под оркестр искры не бьют
        m.quiet++;
        boolean go = powered ? !m.was || m.quiet > 44 : p >= 2.8F && !m.loud && m.quiet > 160;
        m.was = powered;
        if (p < 2.3F) m.loud = false;
        else if (p >= 2.8F) m.loud = true;
        if (go) {
            m.left = 34;
            m.quiet = 0;
            mc.level.playLocalSound(at.x, at.y, at.z, Gruppa.SPARKS.get(), SoundSource.BLOCKS, 0.7F, 0.95F + mc.level.random.nextFloat() * 0.1F, false);
        }
        if (m.left > 0) Puffs.sparks(mc, at, Math.min(1, m.left-- / 12F), how == ParticleStatus.ALL ? 7 : how == ParticleStatus.DECREASED ? 3 : 1);
    }

    private Lights() {}
}

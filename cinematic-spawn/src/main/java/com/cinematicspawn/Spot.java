package com.cinematicspawn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Что подходит этому месту: такси нужна ровная улица, лифту — пол позади, будке — немного воздуха вокруг. */
public final class Spot {
    /** Где стоит такси относительно игрока: сбоку и чуть впереди. */
    public static final double SIDE = 2.55, AHEAD = 0.55;
    /** Насколько позади игрока выезжает лифт. */
    public static final double LIFT = 1.95;
    private static final int FAR = 13, NEAR = 8;

    public record Pick(Style style, int plan) {}

    public static Vec3 dir(int plan) {
        Direction d = Direction.from2DDataValue(plan & 3);
        return new Vec3(d.getStepX(), 0, d.getStepZ());
    }
    /** Откуда выезжает и где исчезает такси, блоков. */
    public static int from(int plan) { return plan >> 2 & 15; }
    public static int to(int plan) { return plan >> 6 & 15; }

    public static Pick pick(Level lv, Vec3 at, float yaw, Kind kind, Entity who) {
        int face = Direction.fromYRot(yaw).get2DDataValue();
        if (kind == Kind.JOIN || kind == Kind.RESPAWN) {
            int t = taxi(lv, at, face, who);
            if (t >= 0) return new Pick(Style.TAXI, t);
        }
        if (kind == Kind.TELEPORT && booth(lv, at)) return new Pick(Style.BOOTH, face);
        int l = lift(lv, at, face);
        if (l >= 0) return new Pick(Style.LIFT, l);
        if (kind != Kind.TELEPORT && booth(lv, at)) return new Pick(Style.BOOTH, face);
        return new Pick(Style.LIGHT, face);
    }

    /** Ровный пол под точкой и свободно на high блоков вверх. */
    private static boolean flat(Level lv, BlockPos.MutableBlockPos q, double x, double y, double z, int high) {
        q.set(Mth.floor(x), Mth.floor(y + 0.01), Mth.floor(z));
        if (!lv.hasChunkAt(q)) return false;
        double base = y - q.getY();
        BlockState s = lv.getBlockState(q);
        double top;
        if (base > 0.05) top = s.getCollisionShape(lv, q).isEmpty() ? -9 : s.getCollisionShape(lv, q).max(Direction.Axis.Y);
        else {
            if (!s.getCollisionShape(lv, q).isEmpty() && s.getCollisionShape(lv, q).max(Direction.Axis.Y) > 0.13 || !s.getFluidState().isEmpty()) return false;
            q.move(0, -1, 0);
            s = lv.getBlockState(q);
            top = s.getCollisionShape(lv, q).isEmpty() ? -9 : s.getCollisionShape(lv, q).max(Direction.Axis.Y) - 1;
            q.move(0, 1, 0);
        }
        if (Math.abs(top - base) > 0.07) return false;
        for (int i = 1; i < high; i++) {
            q.move(0, 1, 0);
            s = lv.getBlockState(q);
            if (!s.getCollisionShape(lv, q).isEmpty() || !s.getFluidState().isEmpty()) return false;
        }
        return true;
    }

    private static int taxi(Level lv, Vec3 at, int face, Entity who) {
        var q = new BlockPos.MutableBlockPos();
        int best = -1, score = 0;
        for (int i = 0; i < 4; i++) {
            Vec3 d = dir(i), left = new Vec3(d.z, 0, -d.x), c = at.add(left.scale(SIDE)).add(d.scale(AHEAD));
            int a = 0, b = 0;
            while (a <= FAR && row(lv, q, c, d, left, -a)) a++;
            if (a <= NEAR) continue;
            while (b <= FAR && row(lv, q, c, d, left, b)) b++;
            if (b <= NEAR) continue;
            if (!free(lv, at, i | a - 1 << 2 | b - 1 << 6, who)) continue;
            int s = a + b + ((face & 1) != (i & 1) ? 3 : 0) + road(lv, at, c, d, left) * 3;   // красивее поперёк взгляда и на дороге, а не на тротуаре
            if (s > score) {
                score = s;
                best = i | a - 1 << 2 | b - 1 << 6;
            }
        }
        return best;
    }

    /**
     * Никто не стоит там, где остановится такси, и ничего крупного (машина, барабаны) нет на его пути.
     * Прохожие на самом пути не мешают: отойдут.
     */
    public static boolean free(Level lv, Vec3 at, int plan, Entity who) {
        Vec3 d = dir(plan), left = new Vec3(d.z, 0, -d.x), c = at.add(left.scale(SIDE)).add(d.scale(AHEAD));
        AABB stop = box(c.subtract(d.scale(2.7)).subtract(left.scale(1.9)), c.add(d.scale(2.7)).add(left.scale(1.45)));
        AABB way = box(c.subtract(d.scale(from(plan) + 1)).subtract(left.scale(1.35)), c.add(d.scale(to(plan) + 1)).add(left.scale(1.35)));
        for (Entity e : lv.getEntities(who, stop.minmax(way))) {
            if (e.isSpectator() || who != null && e.getVehicle() == who) continue;
            if (e instanceof LivingEntity ? e.getBoundingBox().intersects(stop) : e.getBbWidth() > 0.6F && !(e instanceof Projectile) && !(e instanceof Display) && e.getBoundingBox().intersects(way)) return false;
        }
        return true;
    }

    private static AABB box(Vec3 a, Vec3 b) { return new AABB(a.x, a.y + 0.05, a.z, b.x, b.y + 2.2, b.z); }

    /** Похоже ли это на дорогу: другой пол, чем под игроком, тёмный бетон или асфальт, и простор с той стороны. */
    private static int road(Level lv, Vec3 at, Vec3 c, Vec3 d, Vec3 left) {
        var q = new BlockPos.MutableBlockPos();
        BlockState own = lv.getBlockState(q.set(Mth.floor(at.x), Mth.floor(at.y - 0.4), Mth.floor(at.z)));
        int n = 0;
        for (int k = -9; k <= 9; k += 3) {
            BlockState s = lv.getBlockState(q.set(Mth.floor(c.x + d.x * k), Mth.floor(c.y - 0.4), Mth.floor(c.z + d.z * k)));
            String name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            if (s.getBlock() != own.getBlock()) n++;
            if (name.contains("asphalt") || name.contains("road") || name.contains("concrete") || name.contains("tarmac")) n++;
            if (flat(lv, q, c.x + d.x * k + left.x * 2.4, c.y, c.z + d.z * k + left.z * 2.4, 2)) n++;
        }
        return n;
    }

    private static boolean row(Level lv, BlockPos.MutableBlockPos q, Vec3 c, Vec3 d, Vec3 left, int k) {
        for (int s = -1; s <= 1; s++) {
            double x = c.x + d.x * k + left.x * s * 1.3, z = c.z + d.z * k + left.z * s * 1.3;
            if (!flat(lv, q, x, c.y, z, 3)) return false;
        }
        return true;
    }

    private static int lift(Level lv, Vec3 at, int face) {
        var q = new BlockPos.MutableBlockPos();
        for (int n : new int[]{0, 1, 3, 2}) {
            int i = face + n & 3;
            Vec3 d = dir(i), c = at.subtract(d.scale(LIFT)), s = new Vec3(-d.z, 0, d.x);
            boolean ok = flat(lv, q, at.x, at.y, at.z, 2);
            for (int a = -1; a <= 1 && ok; a++) for (int b = -1; b <= 1 && ok; b++) ok = flat(lv, q, c.x + s.x * a * 0.95 + d.x * b * 0.8, c.y, c.z + s.z * a * 0.95 + d.z * b * 0.8, 3);
            if (ok) return i;
        }
        return -1;
    }

    private static boolean booth(Level lv, Vec3 at) {
        var q = new BlockPos.MutableBlockPos();
        if (!flat(lv, q, at.x, at.y, at.z, 3)) return false;
        int bad = 0;
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (!flat(lv, q, at.x + a * 0.7, at.y, at.z + b * 0.7, 3)) bad++;
        return bad == 0;
    }

    private Spot() {}
}

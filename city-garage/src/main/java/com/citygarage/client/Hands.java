package com.citygarage.client;

import com.citygarage.Kind;
import com.citygarage.client.mesh.Mesh;
import com.citygarage.entity.CarEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Руки и ноги того, кто едет. В машине руки лежат на ободе руля и крутятся вместе с ним, а к магнитоле тянется правая рука водителя или левая — пассажира. */
public final class Hands {
    /** Размер фигурки в салоне. */
    static final float SCALE = 0.9375F * 0.92F;
    /** Рисуем самого себя от первого лица: без головы. low — камера у магнитолы. */
    public static boolean self;
    public static float low;
    private static final float U = 1 / 32F, RIM = 6.2F * U;

    public static void pose(CarEntity c, int place, boolean right, ModelPart arm, float pt) { pose(c, place, right, arm, pt, 0); }

    /** Поставить руку. pt — доля такта, low — камера у магнитолы: рука поднимается к кнопке снизу и не закрывает экран. */
    public static void pose(CarEntity c, int place, boolean right, ModelPart arm, float pt, float low) {
        boolean left = place == 0;                                           // сзади руки лежат на коленях, как у переднего пассажира
        float seat = (float) (left ? CarEntity.SEAT_X : -CarEntity.SEAT_X);
        Vector3f to = left ? rim(c, right, pt) : new Vector3f(seat + (right ? -0.14F : 0.14F), 0.50F + c.kind().lift(), (float) c.seatZ() + 0.30F);
        int i = left ? 0 : 1;
        float r = place > 1 ? 0 : Mth.lerp(pt, c.reachO[i], c.reach[i]);
        if (r > 0 && right == left) {
            r = r * r * (3 - 2 * r);
            to.lerp(Dash.spot(c.kind(), c.spot[i]), r);
            to.y += 0.10F * r * (1 - r);
            to.z -= 0.02F;
        }
        // точка в осях фигурки: вниз — y, вперёд — минус z, шестнадцатые блока
        float px = right ? -5 : 5, py = 2, pz = 0;
        if (low > 0 && right == left) {
            to.y += 0.02F * low;
            px = Mth.lerp(low, px, (to.x + (right ? 0.05F : -0.05F) - seat) / SCALE * 16);
            py = Mth.lerp(low, py, (1.501F - (to.y - 0.46F - (float) c.seatY()) / SCALE) * 16);
            pz = Mth.lerp(low, pz, -(to.z - 0.20F - (float) c.seatZ()) / SCALE * 16);
        }
        float x = (to.x - seat) / SCALE * 16 - px, y = (1.501F - (to.y - (float) c.seatY()) / SCALE) * 16 - py, z = -(to.z - (float) c.seatZ()) / SCALE * 16 - pz;
        x += right ? 0.8F : -0.8F;                                           // середина кисти чуть в стороне от плеча
        float len = Math.max(1, Mth.sqrt(x * x + y * y + z * z)), k = len / 10;
        x /= len;
        y /= len;
        z /= len;
        float s = Mth.clamp(k, 0.72F, 1.32F), more = (k - s) * 10;             // дальше длины руки — плечо чуть подаётся вперёд
        arm.x = px + x * more;
        arm.y = py + y * more;
        arm.z = pz + z * more;
        arm.xRot = -(float) Math.acos(Mth.clamp(y, -1, 1));
        arm.yRot = (float) Math.atan2(-x, -z);
        arm.zRot = 0;
        arm.yScale = s;
    }

    private static Vector3f rim(CarEntity c, boolean right, float pt) {
        float turn = Mth.clamp(-Mth.lerp(pt, c.steerO, c.steer) * 3.2F, -48, 48), a = ((right ? 158 : 22) + turn) * Mth.DEG_TO_RAD, h = RIM * Mth.sin(a), t = 22 * Mth.DEG_TO_RAD;
        return new Vector3f(15.6F * U + RIM * Mth.cos(a), 25.4F * U + c.kind().oy + h * Mth.cos(t), 6.6F * U + c.kind().oz + h * Mth.sin(t) - 0.02F);
    }

    // ---------------------------------------------------------------- велосипед и мотоцикл
    /** Наклонить седока вместе с машиной вокруг линии её колёс. */
    public static void lean(CarEntity c, Player p, PoseStack pose, float pt) {
        Vec3 s = c.seat(p);
        float pitch = Mth.lerp(pt, c.xRotO, c.getXRot()), q = 1 / 0.9375F;
        pose.mulPose(Axis.XP.rotationDegrees(180));                          // из осей фигурки в оси машины
        pose.translate(0, -(s.y - s.z * Math.tan(pitch * Mth.DEG_TO_RAD)) * q, -s.z * q);
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(pt, c.leanO, c.lean)));
        pose.translate(0, s.y * q, s.z * q);
        pose.mulPose(Axis.XP.rotationDegrees(-180));
    }

    /** Руки: водитель держит руль, пассажир держится за водителя. */
    public static void arm(CarEntity c, boolean first, boolean right, ModelPart arm, float pt) {
        Kind.Bike b = c.kind().bike;
        float side = right ? -1 : 1;
        double[] seat = b.seats()[first ? 0 : 1];
        Vector3f to;
        if (first) {
            Mesh.Part s = Mesh.get(c.kind().mesh).part("steer");
            float tilt = b.tilt() * Mth.DEG_TO_RAD;
            to = new Vector3f(side * b.grip()[0] * U - s.px, b.grip()[1] * U - s.py, b.grip()[2] * U - s.pz).rotateX(tilt).rotateY(Mth.lerp(pt, c.steerO, c.steer) * Mth.DEG_TO_RAD).rotateX(-tilt).add(s.px, s.py, s.pz);
        } else to = new Vector3f(side * 0.17F, (float) b.seats()[0][0] + 0.80F, (float) b.seats()[0][1] - 0.04F);
        float px = side * 5, py = self ? 5.5F : 2;                           // от своего лица плечи ниже и руки тоньше: не закрывают дорогу
        float x = to.x / SCALE * 16 - px + (right ? 0.8F : -0.8F), y = (1.501F - (to.y - (float) seat[0]) / SCALE) * 16 - py, z = -(to.z - (float) seat[1]) / SCALE * 16;
        float len = Math.max(1, Mth.sqrt(x * x + y * y + z * z)), s = Mth.clamp(len / 10, 0.72F, 1.32F), more = len - s * 10;
        arm.x = px + x / len * more;
        arm.y = py + y / len * more;
        arm.z = z / len * more;
        arm.xScale = arm.zScale = self ? 0.72F : 1;
        arm.xRot = -(float) Math.acos(Mth.clamp(y / len, -1, 1));
        arm.yRot = (float) Math.atan2(-x, -z);
        arm.zRot = 0;
        arm.yScale = s;
    }

    /** Ноги: на педалях (крутятся вместе с ними) или на подножках. */
    public static void leg(CarEntity c, boolean first, boolean right, ModelPart leg, float pt) {
        Kind.Bike b = c.kind().bike;
        float side = right ? -1 : 1, x, y, z;
        double[] seat = b.seats()[first ? 0 : 1];
        if (b.pedals()) {
            Mesh.Part k = Mesh.get(c.kind().mesh).part("crank");
            float a = Mth.lerp(pt, c.crankO, c.crank);
            x = side * 5.64F * U;
            y = k.py + (1.08F - side * 5.76F * Mth.sin(a)) * U;
            z = k.pz + side * 5.76F * Mth.cos(a) * U;
        } else {
            float[] p = b.pegs()[first ? 0 : 1];
            x = side * p[0] * U;
            y = p[1] * U;
            z = p[2] * U;
        }
        x = x / SCALE * 16 - side * 1.9F;
        y = (1.501F - (y - (float) seat[0]) / SCALE) * 16 - 12;
        z = -(z - (float) seat[1]) / SCALE * 16;
        float len = Math.max(1, Mth.sqrt(x * x + y * y + z * z));
        leg.x = side * 1.9F;
        leg.y = 12;
        leg.z = 0;
        leg.xRot = (float) Math.asin(Mth.clamp(z / len, -1, 1));
        leg.yRot = 0;
        leg.zRot = (float) Math.atan2(-x, y);
        leg.yScale = Mth.clamp(len / 12, 0.7F, 1.28F);
    }

    private Hands() {}
}

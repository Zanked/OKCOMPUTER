package com.garage.client;

import com.garage.entity.CarEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** Руки в машине: лежат на ободе руля и крутятся вместе с ним, а к магнитоле тянется правая рука водителя или левая — пассажира. */
public final class Hands {
    /** Размер фигурки в салоне. */
    static final float SCALE = 0.9375F * 0.92F;
    private static final float U = 1 / 32F, RIM = 6.2F * U;

    public static void pose(CarEntity c, boolean left, boolean right, ModelPart arm, float pt) { pose(c, left, right, arm, pt, 0); }

    /** Поставить руку. pt — доля такта, low — камера у магнитолы: рука поднимается к кнопке снизу и не закрывает экран. */
    static void pose(CarEntity c, boolean left, boolean right, ModelPart arm, float pt, float low) {
        float seat = (float) (left ? CarEntity.SEAT_X : -CarEntity.SEAT_X);
        Vector3f to = left ? rim(c, right, pt) : new Vector3f(seat + (right ? -0.2F : 0.2F), 0.47F + c.kind().oy, 0.10F + c.kind().oz);
        int i = left ? 0 : 1;
        float r = Mth.lerp(pt, c.reachO[i], c.reach[i]);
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

    private Hands() {}
}

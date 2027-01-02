package com.citygarage.client;

import com.citygarage.CityGarage;
import com.citygarage.entity.CarEntity;
import com.citygarage.entity.CarSolid;
import com.citygarage.entity.Ground;
import com.citygarage.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** Езда: считает только клиент водителя, раз в такт. Скорости — блоки за такт. */
final class Drive {
    static final double BACK = 0.34;
    private static int crash;

    static void tick(CarEntity c, LocalPlayer p) {
        if (c.flag(CarEntity.FUELING)) {                                     // заправляют: стоим
            c.run = c.slip = 0;
            c.steer *= 0.8F;
            return;
        }
        Input in = p.input;
        Level l = c.level();
        var keys = Minecraft.getInstance().options;                                // у магнитолы кнопки езды читаем сами
        boolean gas = in.up || RadioView.held(keys.keyUp), back = in.down || RadioView.held(keys.keyDown), hand = in.jumping || RadioView.held(keys.keyJump);
        float turn = (in.left || RadioView.held(keys.keyLeft) ? 1 : 0) - (in.right || RadioView.held(keys.keyRight) ? 1 : 0);
        if (in.shiftKeyDown || keys.keyShift.isDown() && Minecraft.getInstance().screen == null) {      // выходим: машина сразу стоит, а не катится, пока ответит сервер
            c.run = c.slip = 0;
            c.steer *= 0.5F;
            PacketDistributor.sendToServer(new Net.Drive(c.getId(), c.getX(), c.getY(), c.getZ(), c.getYRot(), c.getXRot(), c.roll, 0, c.steer, (byte) 0));
            return;
        }
        double u = c.run, w = c.slip, v = Math.abs(u);
        if (!l.hasChunk((int) Math.floor(c.getX() + c.getLookAngle().x * 6) >> 4, (int) Math.floor(c.getZ() + c.getLookAngle().z * 6) >> 4)) {
            c.run = c.slip = c.fall = 0;                                     // мир впереди ещё не загрузился: ждём, а не падаем
            return;
        }
        if (crash > 0) crash--;

        // ---- покрытие
        BlockPos under = BlockPos.containing(c.getX(), c.getY() - 0.3, c.getZ());
        BlockState road = l.getBlockState(under);
        var bike = c.kind().bike;
        boolean pedals = bike != null && bike.pedals();
        double max = c.kind().ride.max(), grip = 0.42, pull = bike == null ? 1 : bike.pull(), rear0 = bike == null ? BACK : pedals ? 0.08 : 0.12;
        if (road.is(BlockTags.ICE)) grip = 0.035;
        else if (road.is(BlockTags.SAND) || road.is(BlockTags.SNOW)) {
            max *= c.kind().rough ? 0.95 : bike == null ? 0.55 : 0.7;
            grip = 0.26;
        } else if (road.is(BlockTags.DIRT)) max *= c.kind().rough ? 1 : bike == null ? 0.72 : pedals ? 1 : 0.88;
        if (c.dry()) {                                                       // бак пустой: до колонки доползёт, но медленно
            max *= 0.15;
            pull *= 0.5;
        }
        boolean wet = l.getFluidState(BlockPos.containing(c.getX(), c.getY() + 0.7, c.getZ())).is(FluidTags.WATER) || c.isInLava();
        if (wet) max *= 0.12;
        boolean air = c.fall < -0.09;

        // ---- газ, тормоз, руль
        boolean brake = false;
        if (!air) {
            if (gas && !back) {
                if (u < -0.02) {
                    u += 0.05;
                    brake = true;
                } else if (u < max) u += pull * (0.026 * (1 - 0.86 * u / max) + (u < 0.2 ? 0.008 : 0));
            } else if (back) {
                if (u > 0.03) {
                    u -= 0.052;
                    brake = true;
                } else if (u > -rear0) u -= 0.014 * pull;
            }
            if (hand) {
                u -= Math.signum(u) * Math.min(Math.abs(u), 0.02);
                brake = true;
            }
            if (!gas && !back) u -= Math.signum(u) * Math.min(Math.abs(u), 0.004 + v * 0.008);
            if (u > max) u += (max - u) * 0.12;
        }
        float lim = (float) Mth.lerp(Math.min(1, v / 1.15), 34, 8), want = turn * lim, d = want - c.steer;
        float rate = (turn == 0 || want * c.steer < 0 ? 6.5F : 3.6F) * (bike == null ? 1 : 0.7F);
        c.steer += Mth.clamp(d, -rate, rate);
        double dyaw = air ? 0 : Math.toDegrees(u / c.kind().ride.base() * Math.tan(Math.toRadians(c.steer)));
        if (hand && v > 0.25) dyaw *= 1.55;
        dyaw = Mth.clamp(dyaw, -9, 9);

        // ---- поворот: скорость остаётся в мире прежней, боком шины её гасят
        float yaw = c.getYRot(), ny = (float) (yaw - dyaw);
        double a = Math.toRadians(yaw), b = Math.toRadians(ny), vx = -Math.sin(a) * u + Math.cos(a) * w, vz = Math.cos(a) * u + Math.sin(a) * w;
        double fu = -Math.sin(b) * vx + Math.cos(b) * vz, fw = Math.cos(b) * vx + Math.sin(b) * vz;
        if (!air) fw *= 1 - (hand ? Math.min(grip, 0.07) : grip);
        if (Math.abs(fw) < 0.004) fw = 0;
        u = fu;
        w = fw;
        if (Math.abs(u) < 0.0025 && !gas && !back) u = 0;

        double mx = -Math.sin(b) * u + Math.cos(b) * w, mz = Math.cos(b) * u + Math.sin(b) * w, x = c.getX(), y = c.getY(), z = c.getZ();
        // ---- стены: сначала всё сразу, потом без поворота, потом отскок
        if (!CarSolid.blocked(c, x + mx, y, z + mz, ny)) {
            x += mx;
            z += mz;
            yaw = ny;
        } else if (!CarSolid.blocked(c, x + mx, y, z + mz, yaw)) {
            x += mx;
            z += mz;
        } else {
            boolean alongX = Math.abs(mx) > Math.abs(mz), slid = !CarSolid.blocked(c, alongX ? x + mx : x, y, alongX ? z : z + mz, yaw);
            double hit = Math.hypot(mx, mz), rub = Math.min(Math.abs(mx), Math.abs(mz)) / Math.max(1e-6, hit);
            if (slid) {                                                      // чиркнул бортом — едет вдоль стены
                if (alongX) x += mx;
                else z += mz;
                u *= 1 - 0.35 * rub;
                hit *= rub;
            } else {
                for (double q = 0.5; q > 0.1; q /= 2) if (!CarSolid.blocked(c, x + mx * q, y, z + mz * q, yaw)) {      // подъехать вплотную
                    x += mx * q;
                    z += mz * q;
                    break;
                }
                u = hit > 0.3 ? -0.28 * u : 0;
            }
            w = 0;
            if (ny != yaw) for (double side : new double[]{0, 0.1, -0.1}) {   // от стены можно отвернуть, даже прижавшись бортом
                double qx = x + side * Math.cos(b), qz = z + side * Math.sin(b);
                if (CarSolid.blocked(c, qx, y, qz, ny)) continue;
                x = qx;
                z = qz;
                yaw = ny;
                break;
            }
            if (hit > 0.18 && crash == 0) thump(c, (float) Math.min(1, 0.25 + hit * (slid ? 0.5 : 0.9)));
        }

        // ---- земля под колёсами
        double front = c.kind().wheels.f(), rear = c.kind().wheels.b(), base = front - rear, wx = c.kind().track(), nose = c.kind().ride.nose();
        c.setYRot(yaw);
        double up = Math.tan(Math.toRadians(-c.getXRot())), hf = Double.NaN, hr = Double.NaN, hl = 0, hR = 0;
        int nl = 0, nr = 0;
        double sa = Math.sin(Math.toRadians(yaw)), ca = Math.cos(Math.toRadians(yaw));
        for (int k = 1; k >= -1; k -= 2) for (int s = 1; s >= -1; s -= 2) {
            double h = ground(l, x, y, z, sa, ca, up, s * wx, k > 0 ? front : rear);
            if (k * u > 0.05) {                                              // нос приподнимается ещё до ступеньки
                double n = ground(l, x, y, z, sa, ca, up, s * wx, k > 0 ? nose : -nose);
                if (n == n && !(n <= h)) h = n;
            }
            if (h != h) continue;
            if (k > 0) hf = hf == hf ? Math.max(hf, h) * 0.5 + Math.min(hf, h) * 0.5 : h;
            else hr = hr == hr ? (hr + h) * 0.5 : h;
            if (s > 0) {
                hl += h;
                nl++;
            } else {
                hR += h;
                nr++;
            }
        }
        double mf = ground(l, x, y, z, sa, ca, up, 0, front), mr = ground(l, x, y, z, sa, ca, up, 0, rear), mm = ground(l, x, y, z, sa, ca, up, 0, 0);
        if (hf == hf && mf - 0.2 > hf) hf = mf - 0.2;                        // одиночный блок посередине: днище проходит над ним
        if (hr == hr && mr - 0.2 > hr) hr = mr - 0.2;
        if (hf == hf && hr == hr && mm - 0.2 > (hf + hr) / 2) {
            double a2 = mm - 0.2 - (hf + hr) / 2;
            hf += a2;
            hr += a2;
        }
        double pitch = c.getXRot(), roll = 0;
        if (hf == hf || hr == hr) {
            double f = hf == hf ? hf : hr - 0.7, r = hr == hr ? hr : hf - 0.7, gap = r + (f - r) * (-rear / base) - y;
            if (gap > -0.5) {
                if (c.fall < -0.5) thump(c, 0.3F);
                c.fall = 0;
                y += gap * (gap > 0 ? 0.5 : 0.55);
                if (gap > 0.3) u *= 1 - 0.10 * gap;
            } else {
                c.fall = Math.max(c.fall - 0.07, -1.8);
                y += Math.max(c.fall, gap);
            }
            pitch = -Math.toDegrees(Math.atan((f - r) / base));
            if (bike == null && nl > 0 && nr > 0) roll = Math.toDegrees(Math.atan((hl / nl - hR / nr) / (2 * wx)));
        } else {
            c.fall = Math.max(c.fall - 0.07, -1.8);
            y += c.fall;
            pitch = Mth.clamp(-c.fall * 14, 0, 18);
        }
        if (wet && l.getFluidState(BlockPos.containing(x, y + 0.2, z)).is(FluidTags.WATER)) c.fall = Math.max(c.fall, -0.12);
        c.setXRot((float) (c.getXRot() + (pitch - c.getXRot()) * 0.35));
        c.roll += (float) (roll - c.roll) * 0.28F;
        c.setPos(x, y, z);

        // ---- другая машина
        CarEntity o = CarSolid.touches(c);
        if (o != null) {
            Vec3 away = c.position().subtract(o.position()).multiply(1, 0, 1);
            away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize().scale(0.12);
            if (!CarSolid.blocked(c, x + away.x, y, z + away.z, yaw)) c.setPos(x + away.x, y, z + away.z);
            if (Math.abs(u) > 0.18 && crash == 0) thump(c, (float) Math.min(1, 0.3 + Math.abs(u) * 0.7));
            Vec3 at = CarSolid.local(c, o.position());
            if (at.z * u > 0) u *= -0.2;
        }
        c.run = u;
        c.slip = w;
        boolean skid = !air && (Math.abs(w) > 0.10 || hand && v > 0.3);
        if (skid && c.tickCount % 2 == 0) for (int s = -1; s <= 1; s += 2) {
            Vec3 q = CarSolid.world(c, bike == null ? s * (wx + 0.1) : 0, 0.1, rear);
            l.addParticle(ParticleTypes.POOF, q.x, q.y, q.z, 0, 0.02, 0);
        }
        int flags = (brake ? CarEntity.BRAKE : 0) | (skid ? CarEntity.HAND : 0) | (gas ? CarEntity.GAS : 0);
        PacketDistributor.sendToServer(new Net.Drive(c.getId(), c.getX(), c.getY(), c.getZ(), c.getYRot(), c.getXRot(), c.roll, (float) u, c.steer, (byte) flags));
    }

    private static double ground(Level l, double x, double y, double z, double sa, double ca, double up, double lx, double lz) {
        double base = y + Mth.clamp(lz * up, -1.3, 1.3);
        return Ground.height(l, x + lx * ca - lz * sa, z + lx * sa + lz * ca, base + 1.05, base - 1.4);
    }

    /** Удар: слышат все (сервер разошлёт). */
    private static void thump(CarEntity c, float vol) {
        crash = 12;
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(CityGarage.CRASH.get(), SoundSource.NEUTRAL, vol, 0.95F + c.getRandom().nextFloat() * 0.1F, c.getRandom(), c.getX(), c.getY() + 0.7, c.getZ()));
        PacketDistributor.sendToServer(new Net.Key(c.getId(), Net.CRASH, (int) (vol * 100), ""));
    }

    private Drive() {}
}

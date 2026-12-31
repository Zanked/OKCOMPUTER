package com.zhiteli.client;

import com.zhiteli.entity.Anim;
import com.zhiteli.entity.Resident;
import com.zhiteli.talk.Line;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Камера разговора: для каждой фразы свой кадр. Место выбирается один раз так, чтобы собеседника ничего не заслоняло, дальше камера только чуть плывёт. */
public final class Cam {
    public record View(Vec3 pos, float yaw, float pitch) {}
    private record Shot(Vec3 pos, Vec3 look, float fov, float orbit) {}

    private static final int IN = 620, OUT = 420;
    private static Resident npc;
    private static Shot shot;
    private static CameraType before;
    private static long began, ended = -1, cut;
    private static View last;
    private static float lastFov = 70;
    private static int turn;

    public static boolean on() { return npc != null; }
    static Resident npc() { return npc; }
    /** Насколько выехали чёрные полосы, 0..1. */
    static float bars() {
        long now = Util.getMillis();
        float k = npc != null ? (now - began) / 420F : ended >= 0 ? 1 - (now - ended) / 320F : 0;
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    static void line(Resident r, Line.Cam kind) {
        Minecraft mc = Minecraft.getInstance();
        if (npc != r) {
            if (npc == null) before = mc.options.getCameraType();
            npc = r;
            began = Util.getMillis();
            ended = -1;
            turn = 0;
        }
        shot = plan(mc.player, r, kind == Line.Cam.AUTO ? auto() : kind);
        cut = Util.getMillis();
        turn++;
        if (shot != null && mc.options.getCameraType().isFirstPerson()) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if (shot == null && before != null) mc.options.setCameraType(before);
    }

    private static Line.Cam auto() {
        return switch (turn % 5) {
            case 0 -> Line.Cam.SHOULDER;
            case 1, 3 -> Line.Cam.CLOSE;
            case 2 -> Line.Cam.SIDE;
            default -> Line.Cam.LOW;
        };
    }

    static void end() {
        if (npc == null) return;
        npc = null;
        shot = null;
        ended = Util.getMillis();
        if (before != null) Minecraft.getInstance().options.setCameraType(before);
    }

    // ---------------------------------------------------------------- выбор места
    static Vec3 head(Resident r) {
        Anim a = r.anim();
        return r.position().add(0, (a.sit ? 1.02 : a == Anim.SLEEP ? 0.35 : 1.60) * r.getScale(), 0);
    }

    private static Shot plan(LocalPlayer p, Resident r, Line.Cam kind) {
        if (p == null || kind == Line.Cam.NONE) return null;
        Vec3 h = head(r), e = p.getEyePosition(), d = h.subtract(e).multiply(1, 0, 1);
        double far = Math.max(0.6, d.length());
        d = d.scale(1 / far);
        Vec3 f = d.scale(-1);
        if (r.anim().sit) {                                                  // сидящий не поворачивается: снимать надо спереди
            double y = Math.toRadians(r.getYRot());
            f = new Vec3(-Math.sin(y), 0, Math.cos(y));
        }
        double z = r.getScale();
        Shot best = null;
        for (int i = 0; i < 4 && best == null; i++) {
            Vec3 s = new Vec3(-d.z, 0, d.x).scale(i % 2 == 0 ? 1 : -1), mid = h.lerp(e, 0.5);
            Vec3 pos, look;
            float fov, orbit = 0;
            switch (i < 2 ? kind : Line.Cam.CLOSE) {
                case SHOULDER -> {
                    pos = e.subtract(d.scale(0.95)).add(s.scale(0.72)).add(0, 0.14, 0);
                    look = h.add(0, -0.16, 0).add(s.scale(-0.10));
                    fov = 46;
                }
                case SIDE -> {
                    pos = mid.add(s.scale(far * 0.75 + 1.5)).add(0, 0.05, 0);
                    look = mid.add(0, -0.22, 0);
                    fov = 48;
                }
                case WIDE -> {
                    pos = mid.add(s.scale(far * 0.8 + 3.0)).add(d.scale(-1.2)).add(0, 1.5, 0);
                    look = mid.add(0, -0.45, 0);
                    fov = 52;
                }
                case LOW -> {
                    pos = h.add(f.scale(1.55 * z)).add(s.scale(0.75 * z)).add(0, -0.72 * z, 0);
                    look = h.add(0, -0.12, 0);
                    fov = 48;
                }
                case ORBIT -> {
                    pos = h.add(f.scale(2.1)).add(s.scale(0.9)).add(0, 0.35, 0);
                    look = h.add(0, -0.22, 0);
                    fov = 48;
                    orbit = i % 2 == 0 ? 3.2F : -3.2F;
                }
                default -> {
                    pos = h.add(f.scale(1.42 * z)).add(s.scale(0.42 * z)).add(0, 0.04, 0);
                    look = h.add(0, -0.10 * z, 0);
                    fov = 44;
                }
            }
            Vec3 to = free(p, look, pos);
            if (to.distanceTo(look) > 0.85 * Math.min(1, z) && to.distanceTo(look) > pos.distanceTo(look) * 0.55) best = new Shot(to, look, fov, orbit);
        }
        return best;
    }

    /** Самое дальнее свободное место на луче от лица к камере. */
    private static Vec3 free(LocalPlayer p, Vec3 look, Vec3 pos) {
        HitResult t = p.level().clip(new ClipContext(look, pos, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
        if (t.getType() == HitResult.Type.MISS) return pos;
        Vec3 d = pos.subtract(look).normalize();
        return t.getLocation().subtract(d.scale(0.22));
    }

    // ---------------------------------------------------------------- кадр
    /** Куда поставить камеру; null — не вмешиваться. */
    public static View frame(Vec3 pos, float yaw, float pitch) {
        long now = Util.getMillis();
        if (npc != null && shot != null) {
            float t = (now - cut) / 1000F, slow = 1 - (float) Math.exp(-t * 0.22);
            Vec3 at = shot.pos;
            if (shot.orbit != 0) at = shot.look.add(shot.pos.subtract(shot.look).yRot(Mth.sin(t * 0.18F) * shot.orbit * 0.16F));
            at = at.lerp(shot.look, 0.09 * slow);
            Vec3 d = shot.look.subtract(at);
            View v = new View(at, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
            lastFov = shot.fov;
            if (turn == 1) {                                                 // в первый кадр камера выезжает из глаз игрока
                float k = Mth.clamp((now - began) / (float) IN, 0, 1);
                v = mix(eyes(), v, k * k * (3 - 2 * k));
            }
            return last = v;
        }
        if (ended >= 0 && last != null) {
            float k = (now - ended) / (float) OUT;
            if (k < 1) return mix(last, new View(pos, yaw, pitch), k * k * (3 - 2 * k));
            ended = -1;
            last = null;
        }
        return null;
    }

    private static View eyes() {
        LocalPlayer p = Minecraft.getInstance().player;
        float pt = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        return new View(p.getEyePosition(pt), p.getViewYRot(pt), p.getViewXRot(pt));
    }

    private static View mix(View a, View b, float k) { return new View(a.pos.lerp(b.pos, k), Mth.rotLerp(k, a.yaw, b.yaw), Mth.lerp(k, a.pitch, b.pitch)); }

    static double fov(double was) {
        long now = Util.getMillis();
        if (npc != null && shot != null) return turn == 1 ? Mth.lerp(Mth.clamp((now - began) / (float) IN, 0, 1), was, lastFov) : lastFov;
        if (ended >= 0) return Mth.lerp(Mth.clamp((now - ended) / (float) OUT, 0, 1), lastFov, was);
        return was;
    }

    /** Камера внутри игрока: его лучше не рисовать. */
    static boolean hides(LocalPlayer p) {
        if (npc == null && ended < 0 || last == null) return false;
        double dx = last.pos.x - p.getX(), dz = last.pos.z - p.getZ();
        return dx * dx + dz * dz < 0.42 * 0.42 && last.pos.y < p.getY() + 2.2 && last.pos.y > p.getY() - 0.4;
    }

    private Cam() {}
}

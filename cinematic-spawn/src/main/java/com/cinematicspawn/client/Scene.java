package com.cinematicspawn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.cinematicspawn.Kind;
import com.cinematicspawn.CinematicSpawn;
import com.cinematicspawn.Show;
import com.cinematicspawn.Style;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Одна сценка: кто, что и какой сейчас такт. Время растёт на клиенте, сервер прислал только начало. */
final class Scene {
    Show s;
    final ClientLevel level;
    final boolean self;
    AbstractClientPlayer actor;
    int age, wait;
    boolean started, over;
    /** Вход в мир под открытым небом: сначала камера смотрит на птиц. Пока земля не готова, время стоит. */
    final boolean sky;
    boolean ready;
    /** Показ из окна настроек. */
    boolean example;
    /** Пропустили: игрок уже весь на месте. */
    boolean skipped;
    /** Последнее известное место настоящего игрока. */
    private Vec3 at;
    private final Shards shards = new Shards();
    private float heard = -1;

    Scene(Show s, ClientLevel level, boolean self) {
        this.s = s;
        this.level = level;
        this.self = self;
        at = s.at();
        sky = self && s.kind() == Kind.JOIN && level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling();
    }

    boolean preview() { return example; }
    float time(float pt) { return !started ? 0 : waits() ? Show.SKY : (age + pt) * s.rate(); }
    private boolean waits() { return sky && !ready && age * s.rate() >= Show.SKY; }
    int length() { return s.style().length(s.in()); }
    float shown() { return s.delay() + length(); }

    /** Настоящего игрока сейчас рисовать не надо. */
    boolean hides() { return !over && !skipped && s.kind() != Kind.WAKE && (s.in() ? time(0) < shown() : s.kind() == Kind.DEATH); }

    /** Место появления: игрок мог сдвинуться (упасть, его толкнули) — идём за ним. */
    Vec3 place(float pt) {
        if (s.in() && actor != null && !actor.isRemoved() && actor.level() == level) {
            Vec3 p = actor.getPosition(pt);
            if (p.distanceToSqr(s.at()) < 64 * 64) at = p;
        }
        return at;
    }

    void tick() {
        if (!started || waits()) return;
        age++;
        float t = time(0) - s.delay(), was = heard;
        heard = t;
        switch (s.style()) {
            case LIGHT -> {
                if (s.kind() == Kind.WAKE) once(was, t, 1, "wake", 1);
                else if (s.kind() == Kind.DEATH) once(was, t, 1, "farewell", 1);
                else {
                    if (s.in()) once(was, t, 1, "gather", s.rate() > 1.2F ? 1.15F : 1);
                    else once(was, t, 1, "scatter", 1);
                    if (s.in()) once(was, t, 31, "land", 1);
                }
            }
            case TAXI -> {
                once(was, t, 0.5F, "taxi_in", 1);
                once(was, t, 22, "car_open", 1);
                once(was, t, 44, "car_close", 1);
                once(was, t, 48, "taxi_out", 1);
            }
            case LIFT -> {
                once(was, t, 1, "slide_open", 0.8F);
                once(was, t, 4, "lift", 1);
                once(was, t, 26, "ding", 1);
                once(was, t, 29, "slide_open", 1);
                once(was, t, 52, "slide_close", 1);
                once(was, t, 58, "lift", 0.9F);
            }
            case BOOTH -> {
                once(was, t, 1, "fold", 1);
                once(was, t, 13, "ring", 1);
                once(was, t, 18, s.in() ? "gather" : "scatter", 1.3F);
                once(was, t, 36, "fold", 0.9F);
            }
        }
        if (t > length() + s.style().tail()) over = true;
    }

    private void once(float was, float t, float at, String name, float pitch) {
        if (was >= at || t < at) return;
        Vec3 p = this.at;
        level.playLocalSound(p.x, p.y + 1, p.z, CinematicSpawn.sound(name), SoundSource.PLAYERS, self ? 0.9F : 0.7F, pitch, false);
    }

    /** Рисует всё, кроме камеры. Матрица — с началом в камере. */
    void draw(PoseStack pose, MultiBufferSource.BufferSource buf, float pt) {
        if (!started || actor == null || s.kind() == Kind.WAKE) return;
        Vec3 p = place(pt), c = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (p.distanceToSqr(c) > 110 * 110) return;
        float t = time(pt) - s.delay();
        boolean near = self && Film.close(p);                                // камера уже почти в голове
        if (skipped || self && !s.in() && example && t > length() + 4) {
            if (Film.holds(this) && !near) whole(pose, buf, p, Float.NaN, 0, 0, pt);
            return;
        }
        switch (s.style()) {
            case LIGHT -> light(pose, buf, p, c, t, pt, near);
            case TAXI -> City.taxi(this, pose, buf, p, t, pt, near);
            case LIFT -> City.lift(this, pose, buf, p, t, pt, near);
            case BOOTH -> City.booth(this, pose, buf, p, t, pt, near);
        }
    }

    /** Игрок стоит как есть (или как задано), без кусочков. */
    void whole(PoseStack pose, MultiBufferSource buf, Vec3 p, float yaw, float walked, float speed, float pt) {
        Puppet.draw(actor, p, yaw, walked, speed, pt, pose, buf, Puppet.light(actor, p));
    }

    /** Игрок из кусочков: k — ход 0..1. */
    void pieces(PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 p, float yaw, float k, boolean in, float floor, float pt) { pieces(pose, buf, p, yaw, k, in, floor, 1, false, pt); }
    void pieces(PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 p, float yaw, float k, boolean in, float floor, float wide, boolean bare, float pt) {
        Vec3 c = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double far = p.distanceToSqr(c);
        shards.wide = wide;
        shards.bare = bare;
        shards.begin(buf, p.x - c.x, p.y - c.y, p.z - c.z, in, k, floor, far < 14 * 14 ? 0.12F : far < 34 * 34 ? 0.24F : 0.5F);
        Puppet.draw(actor, p, yaw, 0, 0, pt, pose, shards, Puppet.light(actor, p));
        shards.end(new Matrix4f(), buf.getBuffer(Glow.TYPE), s.color());
    }

    private void light(PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 p, Vec3 c, float t, float pt, boolean near) {
        float n = length(), x = (float) (p.x - c.x), y = (float) (p.y - c.y), z = (float) (p.z - c.z);
        boolean in = s.in(), dead = s.kind() == Kind.DEATH;
        if (in ? t > 0 && t < n : t < n) pieces(pose, buf, p, Float.NaN, Math.max(0, t) / n, in, -99, pt);
        else if (in && t >= n && self && Film.holds(this) && !near) whole(pose, buf, p, Float.NaN, 0, 0, pt);
        Matrix4f m = pose.last().pose();
        var vc = buf.getBuffer(Glow.TYPE);
        int col = s.color();
        if (in) {
            float on = Glow.soft((t + 12) / 14) * (1 - Glow.soft((t - n + 8) / 14));
            Glow.shaft(vc, m, x, y, z, 0.55F + 0.45F * on, 9, col, on);
            Glow.motes(vc, m, x, y, z, t, on, col, 2.6F, 34);
            float r = 0.35F + 0.35F * on;
            Glow.ring(vc, m, x, y + 0.03F, z, r, r + 0.05F, Glow.tint(col, 0.6F, on), Glow.tint(col, 0.5F, on * 0.8F));
            Glow.ring(vc, m, x, y + 0.028F, z, r + 0.05F, r + 0.75F, Glow.tint(col, 0.1F, on * 0.4F), Glow.tint(col, 0.1F, 0));
            float w = (t - n + 6) / 16;                                      // собрался — по земле расходится круг
            if (w > 0 && w < 1) {
                float q = 0.5F + 2.6F * (1 - (1 - w) * (1 - w)), a = (1 - w) * 0.8F;
                Glow.ring(vc, m, x, y + 0.032F, z, q - 0.28F, q, Glow.tint(col, 0.2F, 0), Glow.tint(col, 0.5F, a));
                Glow.ring(vc, m, x, y + 0.032F, z, q, q + 0.10F, Glow.tint(col, 0.5F, a), Glow.tint(col, 0.2F, 0));
            }
        } else {
            float on = Glow.soft(t / 8) * (1 - Glow.soft((t - n * 0.55F) / (n * 0.6F)));
            Glow.motes(vc, m, x, y, z, t + 30, on, col, dead ? 4.2F : 3.2F, 30);
            if (!dead) Glow.shaft(vc, m, x, y, z, 0.6F, 7, col, on * 0.7F);
            Glow.ring(vc, m, x, y + 0.03F, z, 0.02F, 0.9F, Glow.tint(col, 0.2F, on * 0.35F), Glow.tint(col, 0.1F, 0));
        }
    }
}

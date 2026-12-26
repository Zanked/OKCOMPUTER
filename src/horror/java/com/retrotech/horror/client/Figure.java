package com.retrotech.horror.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.retrotech.api.OsGuests;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Кто-то на фотографиях. В мире его нет: он появляется только на снимке — стоит на земле, не ближе положенного, его могут
 * закрыть деревья и стены. С каждым разом чуть ближе. Рисуется размытым прямо на готовом снимке, в фоне.
 */
final class Figure implements OsGuests.Photo {
    private final Random rnd = new Random();
    /** Камера последнего кадра мира. */
    private final Matrix4f seen = new Matrix4f();
    private Vec3 eye = Vec3.ZERO;
    private boolean known;
    private final Stranger stranger;
    /** Для проверки: на этом снимке он будет обязательно. */
    static boolean always;

    Figure(Stranger stranger) {
        this.stranger = stranger;
    }

    void stage(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !com.retrotech.client.camera.PhotoCam.hudHidden()) return;
        seen.set(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        eye = e.getCamera().getPosition();
        known = true;
    }

    @Override
    public Consumer<NativeImage> paint(int x0, int y0, int fw, int fh, boolean selfie) {
        Tale t = Tale.get();
        var mc = Minecraft.getInstance();
        if (!known || !t.awake() && !always || mc.level == null || mc.player == null) return null;
        long time = Math.floorMod(mc.level.getDayTime(), 24000L);
        BlockPos at = mc.player.blockPosition();
        boolean dark = time > 12800 && time < 23200 || mc.level.getMaxLocalRawBrightness(at) < 7;
        t.plain++;
        float chance = dark ? t.plain > 3 ? 1 : 0.4F : t.run >= 4 ? 0.08F : 0;
        if (!always && rnd.nextFloat() > chance) return null;
        Vec3 spot = place(t, selfie, fw, fh, x0);
        if (spot == null) return null;
        float[] feet = project(spot, fw, fh), head = project(spot.add(0, 1.86, 0), fw, fh);
        if (feet == null || head == null) return null;
        float h = feet[1] - head[1];
        if (h < 9 || h > fh * 1.4F) return null;
        t.plain = 0;
        t.photos++;
        t.save();
        stranger.photographed();
        long seed = rnd.nextLong();
        float far = (float) Math.min(1, spot.distanceTo(eye) / 40);
        return img -> draw(img, feet[0] - x0, feet[1] - y0, h, 0.90F - 0.28F * far, seed);
    }

    private float[] project(Vec3 p, int w, int h) {
        Vector4f v = new Vector4f((float) (p.x - eye.x), (float) (p.y - eye.y), (float) (p.z - eye.z), 1);
        seen.transform(v);
        if (v.w < 0.1F) return null;
        return new float[] {(v.x / v.w * 0.5F + 0.5F) * w, (0.5F - v.y / v.w * 0.5F) * h};
    }

    /** Место на земле в кадре: видно хотя бы голову и грудь. */
    private Vec3 place(Tale t, boolean selfie, int fw, int fh, int edge) {
        var mc = Minecraft.getInstance();
        var level = mc.level;
        List<float[]> taken = others(selfie, fw, fh);
        double near = Math.max(5.5, 21 - t.photos * 3.5 - t.run), farthest = near * 1.6 + 6;
        // куда смотрит камера: направление через середину кадра
        Matrix4f back = new Matrix4f(seen).invert();
        for (int i = 0; i < 60; i++) {
            float sx = (rnd.nextFloat() * 2 - 1) * 0.72F, sy = (rnd.nextFloat() * 2 - 1) * 0.2F;
            Vector4f v = back.transform(new Vector4f(sx, sy, 0.9F, 1));
            if (Math.abs(v.w) < 1e-6F) continue;
            Vec3 dir = new Vec3(v.x / v.w, 0, v.z / v.w);
            if (dir.lengthSqr() < 1e-6) return null;                     // камера смотрит в пол или в небо
            // в пещере далеко не видно — пробуем и ближе
            double d = (near + rnd.nextDouble() * (farthest - near)) * (i < 30 ? 1 : 0.45 + 0.4 * rnd.nextDouble());
            if (d < (selfie ? 3.2 : 4)) d = selfie ? 3.2 : 4;
            dir = dir.normalize().scale(d);
            int bx = (int) Math.floor(eye.x + dir.x), bz = (int) Math.floor(eye.z + dir.z), top = (int) Math.floor(eye.y) + 5;
            for (int y = top; y > top - 16; y--) {
                BlockPos b = new BlockPos(bx, y, bz);
                if (!level.isLoaded(b)) break;
                if (level.getBlockState(b).getCollisionShape(level, b).isEmpty() || !level.getBlockState(b.above()).getCollisionShape(level, b.above()).isEmpty() || !level.getBlockState(b.above(2)).getCollisionShape(level, b.above(2)).isEmpty()) continue;
                Vec3 p = new Vec3(bx + 0.5, y + level.getBlockState(b).getCollisionShape(level, b).max(net.minecraft.core.Direction.Axis.Y), bz + 0.5);
                if (clear(p.add(0, 1.7, 0)) && clear(p.add(0, 1.0, 0)) && clear(p.add(0, 0.25, 0)) && sides(p) && alone(p, taken, fw, fh, edge)) return p;
                break;
            }
        }
        return null;
    }

    /** Где в кадре сам игрок, другие игроки и мобы: x0, y0, x1, y1 и расстояние. Фигура рисуется поверх снимка и не должна на них лечь. */
    private List<float[]> others(boolean selfie, int fw, int fh) {
        var mc = Minecraft.getInstance();
        List<float[]> out = new ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == mc.player && !selfie || e.isInvisible() || e.distanceToSqr(eye) > 48 * 48) continue;
            var b = e.getBoundingBox().inflate(e instanceof Player ? 0.45 : 0.15, 0.1, e instanceof Player ? 0.45 : 0.15);      // руки с фотоаппаратом шире самого игрока
            float[] r = {Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, (float) e.position().distanceTo(eye)};
            for (int i = 0; i < 8; i++) {
                float[] c = project(new Vec3((i & 1) == 0 ? b.minX : b.maxX, (i & 2) == 0 ? b.minY : b.maxY, (i & 4) == 0 ? b.minZ : b.maxZ), fw, fh);
                if (c == null) continue;
                r[0] = Math.min(r[0], c[0]);
                r[1] = Math.min(r[1], c[1]);
                r[2] = Math.max(r[2], c[0]);
                r[3] = Math.max(r[3], c[1]);
            }
            if (r[2] > r[0]) out.add(r);
        }
        return out;
    }

    /** Плечи и ноги с боков тоже ничем не закрыты: фигура рисуется поверх снимка целиком. */
    private boolean sides(Vec3 p) {
        Vec3 to = p.subtract(eye), side = new Vec3(-to.z, 0, to.x).normalize().scale(0.6);
        for (int s = -1; s <= 1; s += 2) for (double y : new double[] {0.3, 1.0, 1.6}) if (!clear(p.add(side.x * s, y, side.z * s))) return false;
        return true;
    }

    /** Фигура целиком в кадре и ни на кого не накладывается. */
    private boolean alone(Vec3 p, List<float[]> taken, int fw, int fh, int edge) {
        float[] feet = project(p, fw, fh), head = project(p.add(0, 1.86, 0), fw, fh);
        if (feet == null || head == null) return false;
        float h = feet[1] - head[1], w = h * 0.42F, x0 = feet[0] - w, x1 = feet[0] + w, y0 = head[1] - h * 0.08F, y1 = feet[1] + h * 0.05F;
        if (x0 < edge || x1 > fw - edge) return false;
        for (float[] r : taken) if (x1 > r[0] && x0 < r[2] && y1 > r[1] && y0 < r[3]) return false;
        return true;
    }

    private boolean clear(Vec3 p) {
        var mc = Minecraft.getInstance();
        return mc.level.clip(new ClipContext(eye, p, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS;
    }

    // ------------------------------------------------------------------ рисунок
    /** Прямоугольники тела в долях роста: середина x, середина y (от ног вверх), полуширина, полувысота. */
    private static final float[][] BODY = {{-0.060F, 0.22F, 0.060F, 0.22F}, {0.060F, 0.22F, 0.060F, 0.22F}, {0, 0.56F, 0.135F, 0.225F}, {-0.180F, 0.53F, 0.055F, 0.225F}, {0.180F, 0.53F, 0.055F, 0.225F}};

    /** Насколько точка внутри тела: 0..1, края мягкие. */
    private static float inside(float u, float v, float soft, float tilt) {
        float best = 0;
        for (float[] b : BODY) best = Math.max(best, edge(b[2] - Math.abs(u - b[0]), soft) * edge(b[3] - Math.abs(v - b[1]), soft));
        float c = (float) Math.cos(tilt), s = (float) Math.sin(tilt), hu = u - 0.125F * s, hv = v - 0.745F - 0.125F * c;
        float ru = hu * c - hv * s, rv = hu * s + hv * c;
        return Math.max(best, edge(0.125F - Math.abs(ru), soft) * edge(0.125F - Math.abs(rv), soft));
    }

    private static float edge(float d, float soft) {
        float k = Math.max(0, Math.min(1, d / soft * 0.5F + 0.5F));
        return k * k * (3 - 2 * k);
    }

    static void draw(NativeImage img, float fx, float fy, float h, float alpha, long seed) {
        Random r = new Random(seed);
        float soft = Math.max(0.045F, 2.2F / h), tilt = (0.18F + r.nextFloat() * 0.2F) * (r.nextBoolean() ? 1 : -1), smear = 0.10F + r.nextFloat() * 0.08F;
        int x0 = Math.max(0, (int) (fx - h * 0.55F)), x1 = Math.min(img.getWidth(), (int) (fx + h * 0.55F) + 1), y0 = Math.max(0, (int) (fy - h * 1.12F)), y1 = Math.min(img.getHeight(), (int) (fy + h * 0.06F) + 1);
        int grain = Math.max(1, Math.round(h / 190));
        // ночью чёрное на чёрном не видно: вокруг него воздух чуть светлее, как туман от вспышки
        long sum = 0;
        int seen = 0;
        for (int y = y0; y < y1; y += 5) for (int x = x0; x < x1; x += 5, seen++) {
            int c = img.getPixelRGBA(x, y);
            sum += (c & 255) + (c >> 8 & 255) + (c >> 16 & 255);
        }
        float around = seen == 0 ? 0 : sum / (seen * 3F), mist = Math.max(0, 1 - around / 70) * 15;
        if (mist > 1) for (int y = Math.max(0, (int) (fy - h * 2.6F)); y < Math.min(img.getHeight(), (int) (fy + h * 1.5F)); y++) for (int x = Math.max(0, (int) (fx - h * 3.6F)); x < Math.min(img.getWidth(), (int) (fx + h * 3.6F)); x++) {
            float dx = (x - fx) / (h * 3.6F), dy = (y - fy + h * 0.55F) / (h * 2.05F), k = 1 - dx * dx - dy * dy;
            if (k <= 0) continue;
            k = k * k * mist + (hash(x / grain, y / grain, (int) seed + 7) & 7) * 0.9F * k;
            int c = img.getPixelRGBA(x, y);
            img.setPixelRGBA(x, y, 0xFF000000 | Math.min(255, (c >> 16 & 255) + (int) (k * 1.05F)) << 16 | Math.min(255, (c >> 8 & 255) + (int) k) << 8 | Math.min(255, (c & 255) + (int) (k * 0.9F)));
        }
        for (int y = y0; y < y1; y++) {
            float v = (fy - y - 0.5F) / h, wave = (float) Math.sin(v * 31 + seed % 7) * 0.008F + (float) Math.sin(v * 11 + seed % 5) * 0.010F;
            for (int x = x0; x < x1; x++) {
                float u = (x + 0.5F - fx) / h + wave, a = 0;
                for (int k = -2; k <= 2; k++) a += inside(u + k * smear * 0.25F, v, soft, tilt) * (k == 0 ? 0.36F : Math.abs(k) == 1 ? 0.20F : 0.12F);
                a *= alpha * (0.62F + 0.38F * Math.min(1, v * 5));                 // ноги тают в темноте
                if (a < 0.01F) continue;
                int n = hash(x / grain, y / grain, (int) seed);
                a = Math.min(1, a * (0.90F + (n & 15) / 15F * 0.16F));
                int c = img.getPixelRGBA(x, y), cr = c & 255, cg = c >> 8 & 255, cb = c >> 16 & 255, d = 4 + (n >> 4 & 7);
                cr += (int) ((d - cr) * a);
                cg += (int) ((d - cg) * a);
                cb += (int) ((d + 2 - cb) * a);
                img.setPixelRGBA(x, y, 0xFF000000 | cb << 16 | cg << 8 | cr);
            }
        }
    }

    private static int hash(int x, int y, int s) {
        int h = x * 374761393 + y * 668265263 + s;
        h = (h ^ h >>> 13) * 1274126177;
        return h ^ h >>> 16;
    }
}

package com.gruppa.client;

import com.gruppa.Gruppa;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/** Сценический дым и искры. Числом ограничены, столкновения считаются только с уровнем пола. */
final class Puffs {
    private static final int FOG_LIMIT = 110, SPARK_LIMIT = 520;
    private static int fog, sparks;

    static void register(RegisterParticleProvidersEvent e) {
        e.registerSpriteSet(Gruppa.HAZE.get(), s -> (t, l, x, y, z, vx, vy, vz) -> new Haze(l, x, y, z, vx, vy, vz, s));
        e.registerSpriteSet(Gruppa.SPARK.get(), s -> (t, l, x, y, z, vx, vy, vz) -> new Spark(l, x, y, z, vx, vy, vz, s));
    }

    static void clear() { fog = sparks = 0; }

    static void fog(Minecraft mc, Vec3 at, Direction f) {
        if (fog >= FOG_LIMIT) return;
        RandomSource r = mc.level.random;
        double side = (r.nextDouble() - 0.5) * 0.10, k = 0.13 + r.nextDouble() * 0.10;
        mc.particleEngine.createParticle(Gruppa.HAZE.get(), at.x + f.getStepX() * 0.45, at.y - 0.24, at.z + f.getStepZ() * 0.45, f.getStepX() * k + f.getStepZ() * side, 0.012, f.getStepZ() * k + f.getStepX() * side);
    }

    static void sparks(Minecraft mc, Vec3 at, float power, int n) {
        RandomSource r = mc.level.random;
        for (int i = 0; i < n && sparks < SPARK_LIMIT; i++) {
            double a = r.nextDouble() * Math.PI * 2, out = r.nextDouble() * 0.055;
            mc.particleEngine.createParticle(Gruppa.SPARK.get(), at.x, at.y - 0.08, at.z, Math.cos(a) * out, (0.30 + r.nextDouble() * 0.22) * (0.5 + 0.5 * power), Math.sin(a) * out);
        }
    }

    private static final class Haze extends TextureSheetParticle {
        private static final float[] LIGHT = new float[4];
        private final float big, turn;

        Haze(ClientLevel l, double x, double y, double z, double vx, double vy, double vz, SpriteSet s) {
            super(l, x, y, z);
            fog++;
            pickSprite(s);
            xd = vx;
            yd = vy;
            zd = vz;
            friction = 0.95F;
            hasPhysics = false;
            lifetime = 110 + random.nextInt(70);
            big = 0.95F + random.nextFloat() * 0.75F;
            quadSize = 0.25F;
            alpha = 0;
            roll = oRoll = random.nextFloat() * 6.28F;
            turn = (random.nextFloat() - 0.5F) * 0.014F;
        }

        @Override
        public void tick() {
            super.tick();
            float t = age / (float) lifetime;
            quadSize = Mth.lerp(Math.min(1, age / 50F), 0.25F, big);
            alpha = 0.26F * Math.min(1, age / 12F) * (1 - t) * (1 - t * 0.3F);
            oRoll = roll;
            roll += turn;
            yd += 0.0002;
            if (age % 2 != 0) return;
            Lights.tint(x, y, z, LIGHT);
            float k = Math.min(1, LIGHT[3]), n = Math.max(0.001F, LIGHT[3]);
            rCol += (Mth.lerp(k * 0.85F, 0.86F, LIGHT[0] / n) - rCol) * 0.35F;
            gCol += (Mth.lerp(k * 0.85F, 0.86F, LIGHT[1] / n) - gCol) * 0.35F;
            bCol += (Mth.lerp(k * 0.85F, 0.90F, LIGHT[2] / n) - bCol) * 0.35F;
            lit = (int) (k * 15);
        }

        private int lit;

        /** Дым в луче виден и в полной темноте. */
        @Override
        protected int getLightColor(float pt) {
            int l = super.getLightColor(pt);
            return l & 0xF00000 | Math.max(l & 0xFF, lit << 4);
        }

        @Override
        public void remove() {
            if (!removed) fog = Math.max(0, fog - 1);
            super.remove();
        }

        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
    }

    private static final class Spark extends TextureSheetParticle {
        private final double floor;
        private final float size;

        Spark(ClientLevel l, double x, double y, double z, double vx, double vy, double vz, SpriteSet s) {
            super(l, x, y, z);
            sparks++;
            pickSprite(s);
            xd = vx;
            yd = vy;
            zd = vz;
            gravity = 0.72F;
            friction = 0.975F;
            hasPhysics = false;
            floor = y - 0.36;
            lifetime = 18 + random.nextInt(16);
            size = quadSize = 0.045F + random.nextFloat() * 0.04F;
            rCol = 1;
            gCol = 0.93F;
            bCol = 0.62F;
        }

        @Override
        public void tick() {
            super.tick();
            float t = age / (float) lifetime;
            gCol = 0.93F - 0.45F * t;
            bCol = 0.62F - 0.50F * t;
            quadSize = size * (1 - t * t);
            if (y < floor && yd < 0) {                                     // отскочила от пола
                yd *= -0.38;
                xd *= 0.7;
                zd *= 0.7;
            }
        }

        @Override
        public void remove() {
            if (!removed) sparks = Math.max(0, sparks - 1);
            super.remove();
        }

        @Override protected int getLightColor(float pt) { return 0xF000F0; }
        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
    }

    private Puffs() {}
}

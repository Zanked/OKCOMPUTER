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

/** Сценический дым, искры, огонь и конфетти. Числом ограничены, столкновения считаются только с уровнем пола. */
final class Puffs {
    private static final int FOG_LIMIT = 110, SPARK_LIMIT = 520, PAPER_LIMIT = 420, FIRE_LIMIT = 220;
    private static int fog, sparks, papers, fires;

    static void register(RegisterParticleProvidersEvent e) {
        e.registerSpriteSet(Gruppa.HAZE.get(), s -> (t, l, x, y, z, vx, vy, vz) -> new Haze(l, x, y, z, vx, vy, vz, s));
        e.registerSpriteSet(Gruppa.PAPER.get(), s -> (t, l, x, y, z, vx, vy, vz) -> new Paper(l, x, y, z, vx, vy, vz, s));
        e.registerSpriteSet(Gruppa.FIRE.get(), s -> (t, l, x, y, z, vx, vy, vz) -> new Fire(l, x, y, z, vx, vy, vz, s));
        e.registerSpriteSet(Gruppa.SPARK.get(), s -> (t, l, x, y, z, vx, vy, vz) -> new Spark(l, x, y, z, vx, vy, vz, s));
    }

    static void clear() { fog = sparks = papers = fires = 0; }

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

    /** Залп бумажек вперёд и вверх. */
    static void paper(Minecraft mc, Vec3 at, Direction f, int n) {
        RandomSource r = mc.level.random;
        for (int i = 0; i < n && papers < PAPER_LIMIT; i++) {
            double k = 0.45 + r.nextDouble() * 0.55, up = 0.62 + r.nextDouble() * 0.45, side = (r.nextGaussian()) * 0.16;
            mc.particleEngine.createParticle(Gruppa.PAPER.get(), at.x + f.getStepX() * 0.25, at.y + 0.25, at.z + f.getStepZ() * 0.25, f.getStepX() * k * 0.55 + f.getStepZ() * side, up, f.getStepZ() * k * 0.55 + f.getStepX() * side);
        }
    }

    /** Столб огня. */
    static void fire(Minecraft mc, Vec3 at, float power, int n) {
        RandomSource r = mc.level.random;
        for (int i = 0; i < n && fires < FIRE_LIMIT; i++) mc.particleEngine.createParticle(Gruppa.FIRE.get(), at.x + (r.nextDouble() - 0.5) * 0.12, at.y - 0.05 + r.nextDouble() * 0.25, at.z + (r.nextDouble() - 0.5) * 0.12, (r.nextDouble() - 0.5) * 0.03, (0.16 + r.nextDouble() * 0.16) * (0.55 + 0.45 * power), (r.nextDouble() - 0.5) * 0.03);
    }

    /** Бумажка: кувыркается, падает и немного лежит на полу. */
    private static final class Paper extends TextureSheetParticle {
        private final float size, turn, phase;

        Paper(ClientLevel l, double x, double y, double z, double vx, double vy, double vz, SpriteSet s) {
            super(l, x, y, z);
            papers++;
            pickSprite(s);
            xd = vx;
            yd = vy;
            zd = vz;
            gravity = 0.55F;
            friction = 0.90F;
            lifetime = 130 + random.nextInt(70);
            size = quadSize = 0.055F + random.nextFloat() * 0.035F;
            turn = 0.25F + random.nextFloat() * 0.35F;
            phase = random.nextFloat() * 6.28F;
            float[] c = Lights.COLORS[random.nextInt(Lights.COLORS.length)];
            rCol = c[0];
            gCol = c[1];
            bCol = c[2];
            setSize(0.05F, 0.05F);
        }

        @Override
        public void tick() {
            super.tick();
            oRoll = roll;
            if (onGround) {
                xd = zd = 0;
                return;
            }
            if (yd < -0.05) {                                               // порхает
                yd = -0.05;
                xd += Mth.sin(age * 0.23F + phase) * 0.004;
                zd += Mth.cos(age * 0.19F + phase) * 0.004;
            }
            roll += turn;
        }

        /** Поворот ребром: от ширины остаётся полоска. */
        @Override
        public float getQuadSize(float pt) {
            float k = onGround ? 0.8F : 0.35F + 0.65F * Math.abs(Mth.sin((age + pt) * turn + phase));
            return size * k * Math.min(1, (lifetime - age) / 20F);
        }

        @Override
        public void remove() {
            if (!removed) papers = Math.max(0, papers - 1);
            super.remove();
        }

        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_OPAQUE; }
    }

    private static final class Fire extends TextureSheetParticle {
        private final float size;

        Fire(ClientLevel l, double x, double y, double z, double vx, double vy, double vz, SpriteSet s) {
            super(l, x, y, z);
            fires++;
            pickSprite(s);
            xd = vx;
            yd = vy;
            zd = vz;
            gravity = -0.10F;
            friction = 0.93F;
            hasPhysics = false;
            lifetime = 12 + random.nextInt(8);
            size = 0.20F + random.nextFloat() * 0.16F;
            quadSize = size * 0.5F;
            roll = oRoll = random.nextFloat() * 6.28F;
            rCol = 1;
            gCol = 0.94F;
            bCol = 0.62F;
        }

        @Override
        public void tick() {
            super.tick();
            float t = age / (float) lifetime;
            gCol = 0.94F - 0.72F * t;
            bCol = 0.62F * (1 - t) * (1 - t);
            quadSize = size * (0.5F + 1.1F * t) * (1 - t * t * 0.6F);
            alpha = 0.95F * (1 - t * t);
            oRoll = roll;
            roll += 0.05F;
        }

        @Override
        public void remove() {
            if (!removed) fires = Math.max(0, fires - 1);
            super.remove();
        }

        @Override protected int getLightColor(float pt) { return 0xF000F0; }
        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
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
            big = 1.1F + random.nextFloat() * 0.9F;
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
            alpha = 0.40F * Math.min(1, age / 12F) * (1 - t) * (1 - t * 0.3F);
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

package com.zhiteli.client;

import com.zhiteli.entity.Anim;
import net.minecraft.util.Mth;

/** Движения считаются от времени: ни файлов, ни памяти, и у каждого жителя своя фаза. Углы — в радианах, руки: вперёд, внутрь, в сторону. */
final class Poses {
    static final int HEAD = 0, RA = 3, LA = 6, RL = 9, LL = 12, BEND = 15, TWIST = 16, TILT = 17, DOWN = 18, GAZE = 19, FLAT = 20, SIZE = 21;

    private static float s(float t, float hz) { return Mth.sin(t * hz * 0.314159F); }          // hz — разы за секунду, t — такты
    private static float up(float v) { return v * 0.5F + 0.5F; }
    private static float pulse(float t, float every, float len) {
        float k = t % every;
        return k < len ? Mth.sin(k / len * Mth.PI) : 0;
    }

    private static void arm(float[] p, int a, float fwd, float in, float out) {
        p[a] = fwd;
        p[a + 1] = a == RA ? -in : in;
        p[a + 2] = a == RA ? out : -out;
    }

    private static void head(float[] p, float x, float y, float z) {
        p[HEAD] = x;
        p[HEAD + 1] = y;
        p[HEAD + 2] = z;
    }

    private static void sit(float[] p, float t) {
        p[DOWN] = 10;
        p[RL] = p[LL] = -1.48F;
        p[RL + 1] = 0.12F;
        p[LL + 1] = -0.12F;
        arm(p, RA, -0.62F + s(t, 0.2F) * 0.02F, 0.05F, 0.05F);
        arm(p, LA, -0.62F - s(t, 0.2F) * 0.02F, 0.05F, 0.05F);
    }

    /** @param item что-то в правой руке, @param t время с фазой */
    static void fill(float[] p, Anim a, float t, boolean item) {
        java.util.Arrays.fill(p, 0);
        p[GAZE] = 1;
        float b = s(t, 0.22F);
        arm(p, RA, item ? -0.32F : 0, 0, 0.05F + b * 0.025F);
        arm(p, LA, 0, 0, 0.05F + b * 0.025F);
        switch (a) {
            case STAND -> {}
            case WAVE -> {
                arm(p, RA, -0.12F, 0, 2.62F + s(t, 1.7F) * 0.24F);
                head(p, -0.05F, 0, 0.09F);
            }
            case TALK -> {
                float g = up(s(t, 0.31F)), h = up(s(t + 31, 0.23F));
                arm(p, RA, -0.45F - g * 0.55F + s(t, 1.3F) * 0.08F, 0.10F * g, 0.16F + g * 0.14F);
                arm(p, LA, -0.22F - h * 0.45F + s(t + 9, 1.1F) * 0.06F, 0.12F * h, 0.10F + h * 0.10F);
                head(p, s(t, 0.6F) * 0.05F, s(t, 0.17F) * 0.10F, s(t, 0.27F) * 0.05F);
            }
            case LAUGH -> {
                float j = s(t, 3.2F);
                p[BEND] = -0.10F + j * 0.035F;
                arm(p, RA, -0.95F + j * 0.05F, 0.62F, 0);
                arm(p, LA, -0.20F, 0, 0.16F + j * 0.03F);
                head(p, -0.24F + j * 0.06F, 0, 0.04F);
                p[DOWN] = up(j) * 0.35F;
                p[GAZE] = 0.4F;
            }
            case THINK -> {
                arm(p, RA, -2.02F, 0.42F, 0);
                arm(p, LA, -0.92F, 0.78F, 0);
                head(p, 0.14F + s(t, 0.15F) * 0.05F, s(t, 0.11F) * 0.16F, 0.12F);
                p[GAZE] = 0.25F;
            }
            case NOD -> head(p, 0.10F + s(t, 1.4F) * 0.20F, 0, 0);
            case NO -> head(p, 0.05F, s(t, 1.1F) * 0.42F, 0);
            case SHRUG -> {
                float k = up(s(t, 0.42F));
                arm(p, RA, -0.62F * k, -0.35F * k, 0.10F + 0.42F * k);
                arm(p, LA, -0.62F * k, -0.35F * k, 0.10F + 0.42F * k);
                head(p, 0, 0, 0.18F * k);
            }
            case POINT -> {
                arm(p, RA, -1.52F + s(t, 0.5F) * 0.03F, -0.10F, 0);
                head(p, 0, -0.14F, 0);
                p[GAZE] = 0.7F;
            }
            case BOW -> {
                float k = Mth.clamp(up(s(t - 8, 0.24F)) * 1.6F - 0.15F, 0, 1);
                p[BEND] = 0.72F * k;
                arm(p, RA, -0.55F * k, 0, 0.03F);
                arm(p, LA, -0.55F * k, 0, 0.03F);
                head(p, 0.30F * k, 0, 0);
                p[GAZE] = 1 - k;
            }
            case CLAP -> {
                float k = Math.abs(s(t, 1.7F));
                arm(p, RA, -1.18F, 0.30F + 0.34F * k, 0);
                arm(p, LA, -1.18F, 0.30F + 0.34F * k, 0);
                head(p, -0.06F, 0, s(t, 0.8F) * 0.05F);
            }
            case CHEER -> {
                float j = Math.abs(s(t, 1.3F));
                arm(p, RA, -0.1F, 0, 2.55F + s(t, 2.6F) * 0.18F);
                arm(p, LA, -0.1F, 0, 2.55F - s(t, 2.6F) * 0.18F);
                p[DOWN] = -j * 3.2F;
                head(p, -0.18F, 0, 0);
            }
            case CROSS -> {
                arm(p, RA, -0.92F, 0.86F, 0);
                arm(p, LA, -1.04F, 0.80F, 0);
                p[RL + 2] = 0.05F;
                p[LL + 2] = -0.05F;
            }
            case HIPS -> {
                arm(p, RA, 0.16F, 0.55F, 0.52F);
                arm(p, LA, 0.16F, 0.55F, 0.52F);
                p[RL + 2] = 0.07F;
                p[LL + 2] = -0.07F;
            }
            case LOOK -> {
                float k = s(t, 0.10F);
                head(p, -0.03F, Mth.clamp(k * 1.7F, -1, 1) * 0.85F, 0);
                p[TWIST] = k * 0.12F;
                p[GAZE] = 0.15F;
            }
            case STRETCH -> {
                float k = Mth.clamp(up(s(t, 0.16F)) * 1.5F - 0.2F, 0, 1);
                arm(p, RA, -0.10F * k, 0, 0.05F + 2.85F * k);
                arm(p, LA, -0.10F * k, 0, 0.05F + 2.85F * k);
                p[BEND] = -0.14F * k;
                head(p, -0.34F * k, 0, 0);
                p[GAZE] = 1 - k;
            }
            case YAWN -> {
                float k = Mth.clamp(up(s(t, 0.13F)) * 2 - 0.8F, 0, 1);
                arm(p, RA, -2.10F * k, 0.50F * k, 0.05F);
                head(p, -0.26F * k, 0, 0.06F * k);
                p[GAZE] = 1 - k;
            }
            case COLD -> {
                float k = s(t, 6.5F) * 0.02F;
                arm(p, RA, -0.86F, 0.92F + k * 2, 0);
                arm(p, LA, -0.98F, 0.86F - k * 2, 0);
                p[BEND] = 0.12F;
                head(p, 0.18F, k, 0);
                p[TWIST] = k;
            }
            case HOT -> {
                arm(p, RA, -1.95F + s(t, 3) * 0.22F, 0.30F, 0.10F);
                head(p, -0.12F, 0, 0.08F);
                arm(p, LA, 0.05F, 0, 0.12F);
            }
            case CRY -> {
                float k = s(t, 2.4F) * 0.03F;
                arm(p, RA, -2.28F + k, 0.42F, 0);
                arm(p, LA, -2.28F - k, 0.42F, 0);
                head(p, 0.44F + k, 0, 0);
                p[BEND] = 0.13F + k;
                p[GAZE] = 0;
            }
            case SIT -> sit(p, t);
            case SWING -> {
                sit(p, t);
                p[RL] += s(t, 0.55F) * 0.24F;
                p[LL] -= s(t, 0.55F) * 0.24F;
                head(p, 0, s(t, 0.12F) * 0.2F, s(t, 0.27F) * 0.06F);
            }
            case DOZE -> {
                sit(p, t);
                head(p, 0.62F + s(t, 0.14F) * 0.10F, 0.16F, 0.10F);
                p[BEND] = 0.08F;
                p[GAZE] = 0;
            }
            case READ_SIT -> {
                sit(p, t);
                read(p, t);
            }
            case PHONE_SIT -> {
                sit(p, t);
                phone(p, t);
            }
            case FLOOR -> {
                sit(p, t);
                p[RL + 1] = -0.62F;
                p[LL + 1] = 0.62F;
                p[RL] = p[LL] = -1.52F;
                arm(p, RA, -0.75F, 0.30F, 0);
                arm(p, LA, -0.75F, 0.30F, 0);
            }
            case PHONE -> phone(p, t);
            case READ -> read(p, t);
            case WRITE -> {
                arm(p, LA, -1.02F, 0.32F, 0);
                arm(p, RA, -0.98F + s(t, 2.1F) * 0.05F, 0.42F + s(t, 0.35F) * 0.10F, 0);
                head(p, 0.46F, 0, 0);
                p[GAZE] = 0.2F;
            }
            case HOLD -> {
                arm(p, RA, -1.08F + b * 0.02F, 0.04F, 0);
                arm(p, LA, -1.08F + b * 0.02F, 0.04F, 0);
            }
            case DRINK -> {
                float k = Mth.clamp(up(s(t, 0.15F)) * 2.2F - 1, 0, 1);
                arm(p, RA, -0.95F - 0.92F * k, 0.30F + 0.10F * k, 0);
                head(p, -0.22F * k, 0, 0);
                p[GAZE] = 1 - k * 0.7F;
            }
            case EAT -> {
                float k = up(s(t, 0.9F));
                arm(p, RA, -1.42F - 0.38F * k, 0.42F, 0);
                head(p, 0.12F - 0.10F * k + s(t, 3.4F) * 0.02F, 0, 0);
            }
            case SWEEP -> {
                float k = s(t, 0.62F);
                arm(p, RA, -0.78F + k * 0.24F, 0.40F + k * 0.18F, 0);
                arm(p, LA, -0.98F + k * 0.24F, 0.62F - k * 0.18F, 0);
                p[BEND] = 0.16F;
                p[TWIST] = k * 0.20F;
                head(p, 0.24F, -k * 0.12F, 0);
                p[RL] = 0.10F;
                p[LL] = -0.14F;
                p[GAZE] = 0.3F;
            }
            case GUITAR -> {
                arm(p, RA, -0.62F + s(t, 2.1F) * 0.13F, 0.62F, 0);
                arm(p, LA, -1.02F, 0.18F + s(t, 0.35F) * 0.09F, 0.20F);
                head(p, 0.12F + Math.abs(s(t, 1.05F)) * 0.09F, 0.12F, s(t, 0.52F) * 0.06F);
                p[LL] = -0.06F - Math.abs(s(t, 1.05F)) * 0.10F;
                p[GAZE] = 0.5F;
            }
            case COOK -> {
                arm(p, RA, -0.98F + s(t, 0.9F) * 0.10F, 0.20F + s(t + 5, 0.9F) * 0.16F, 0);
                arm(p, LA, -0.80F, 0.16F, 0);
                head(p, 0.36F, 0, 0);
                p[GAZE] = 0.25F;
            }
            case TYPE -> {
                arm(p, RA, -1.12F + s(t, 3.1F) * 0.06F, 0.14F, 0);
                arm(p, LA, -1.12F + s(t + 4, 2.7F) * 0.06F, 0.14F, 0);
                head(p, 0.16F, s(t, 0.12F) * 0.08F, 0);
                p[GAZE] = 0.3F;
            }
            case HAMMER -> {
                float k = t * 0.09F % 1, h = k < 0.62F ? k / 0.62F : 1 - (k - 0.62F) / 0.38F;
                arm(p, RA, -0.80F - 1.35F * h * h, 0.12F, 0);
                arm(p, LA, -0.72F, 0.28F, 0);
                p[BEND] = 0.12F - 0.10F * h;
                head(p, 0.26F, 0, 0);
                p[GAZE] = 0.2F;
            }
            case FISH -> {
                float k = pulse(t, 170, 16);
                arm(p, RA, -0.92F - 0.60F * k, 0.16F, 0);
                arm(p, LA, -0.76F - 0.40F * k, 0.34F, 0);
                head(p, 0.14F, 0, 0);
            }
            case PHOTO -> {
                float k = pulse(t, 110, 9);
                arm(p, RA, -1.72F, 0.24F, 0);
                arm(p, LA, -1.72F, 0.24F, 0);
                head(p, 0.03F + k * 0.03F, 0, 0.06F);
                p[RL] = -0.12F;
                p[LL] = 0.14F;
                p[GAZE] = 0.6F;
            }
            case PLANT -> {
                p[BEND] = 0.62F;
                p[DOWN] = 3.5F;
                p[RL] = -0.95F;
                p[LL] = 0.42F;
                arm(p, RA, -0.92F + s(t, 1.1F) * 0.16F, 0.18F, 0);
                arm(p, LA, -0.86F - s(t, 0.8F) * 0.12F, 0.18F, 0);
                head(p, 0.18F, 0, 0);
                p[GAZE] = 0.2F;
            }
            case DANCE -> {
                float k = s(t, 1.05F), q = s(t, 2.1F);
                arm(p, RA, -0.95F - k * 0.75F, 0.18F, 0.30F + up(k) * 0.5F);
                arm(p, LA, -0.95F + k * 0.75F, 0.18F, 0.30F + up(-k) * 0.5F);
                p[TWIST] = k * 0.22F;
                p[TILT] = k * 0.07F;
                p[RL] = Math.max(0, k) * -0.45F;
                p[LL] = Math.max(0, -k) * -0.45F;
                p[DOWN] = -Math.abs(q) * 0.9F;
                head(p, q * 0.07F, -k * 0.16F, k * 0.10F);
            }
            case TWIST -> {
                float k = s(t, 1.5F);
                arm(p, RA, -0.85F, 0.35F * k, 0.35F);
                arm(p, LA, -0.85F, -0.35F * k, 0.35F);
                p[TWIST] = k * 0.42F;
                p[RL + 1] = p[LL + 1] = -k * 0.35F;
                p[RL + 2] = 0.12F;
                p[LL + 2] = -0.12F;
                p[DOWN] = 0.6F + Math.abs(k) * 0.4F;
                head(p, 0, -k * 0.35F, 0);
            }
            case JUMP -> {
                float k = Math.abs(s(t, 0.9F));
                p[DOWN] = -k * 5.5F;
                arm(p, RA, -0.2F, 0, 0.25F + k * 0.9F);
                arm(p, LA, -0.2F, 0, 0.25F + k * 0.9F);
                p[RL] = 0.25F * k;
                p[LL] = 0.12F * k;
            }
            case WARM_UP -> {
                float k = s(t, 0.55F);
                p[TILT] = k * 0.34F;
                arm(p, RA, 0, 0, k > 0 ? 0.55F : 0.55F - k * 2.1F);
                arm(p, LA, 0, 0, k > 0 ? 0.55F + k * 2.1F : 0.55F);
                p[RL + 2] = 0.16F;
                p[LL + 2] = -0.16F;
                p[GAZE] = 0.5F;
            }
            case SALUTE -> {
                arm(p, RA, -2.12F, 0.28F, 0.62F);
                p[GAZE] = 0.6F;
            }
            case SLEEP -> {
                p[FLAT] = 1;
                p[GAZE] = 0;
                p[BEND] = 0;
                arm(p, RA, -0.12F, 0.1F, 0.10F + b * 0.02F);
                arm(p, LA, -0.62F, 0.42F, 0);
                head(p, 0, 0.18F, 0);
            }
            case LEAN -> {
                p[BEND] = -0.13F;
                arm(p, RA, -0.92F, 0.86F, 0);
                arm(p, LA, -1.04F, 0.80F, 0);
                p[RL] = -0.26F;
                p[LL] = -0.10F;
                p[LL + 2] = 0.10F;
            }
        }
    }

    private static void phone(float[] p, float t) {
        arm(p, RA, -1.12F + pulse(t, 46, 8) * 0.05F, 0.30F, 0);
        head(p, 0.42F, 0.10F, 0);
        p[GAZE] = 0.25F;
    }

    private static void read(float[] p, float t) {
        float k = pulse(t, 180, 14);
        arm(p, RA, -1.08F - k * 0.14F, 0.16F + k * 0.34F, 0);
        arm(p, LA, -1.08F, 0.16F, 0);
        head(p, 0.34F, s(t, 0.12F) * 0.12F, 0);
        p[GAZE] = 0.25F;
    }

    /** Ноги и руки на ходу; k — насколько быстро идёт. */
    static void walk(float[] p, int gait, float swing, float k, boolean item) {
        float c = Mth.cos(swing * 0.6662F), big = gait == 3 ? 1.35F : gait == 4 ? 0.8F : 1.05F;
        p[RL] += c * big * k;
        p[LL] -= c * big * k;
        p[RA] += -c * (item ? 0.35F : 0.8F) * big * k;
        p[LA] += c * 0.8F * big * k;
        p[DOWN] -= Math.abs(c) * 0.35F * k;
        switch (gait) {
            case 3 -> {                                                      // бегом
                p[BEND] += 0.14F * k;
                p[RA] -= 0.35F * k;
                p[LA] -= 0.35F * k;
            }
            case 4 -> {                                                      // крадётся
                p[BEND] += 0.34F * k;
                p[DOWN] += 1.6F * k;
                p[RA] -= 0.55F * k;
                p[LA] -= 0.55F * k;
                p[HEAD] -= 0.2F * k;
            }
            case 5 -> {                                                      // вприпрыжку
                p[DOWN] -= Math.abs(Mth.sin(swing * 0.6662F)) * 3.2F * k;
                p[RA + 2] += 0.22F * k;
                p[LA + 2] -= 0.22F * k;
                p[HEAD + 2] += Mth.sin(swing * 0.33F) * 0.08F * k;
            }
            default -> {}
        }
    }

    private Poses() {}
}

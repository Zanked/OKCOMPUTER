package com.marshrut.client;

import com.marshrut.Marshrut;
import com.marshrut.entity.BusEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Водитель и пассажиры. Это не мобы, а часть рисунка автобуса: ни искусственного интеллекта, ни пакетов, ни сохранений.
 * Скины лежат в общем атласе, поэтому все люди уходят на видеокарту вместе с кузовом одним куском.
 */
final class BusCrew {
    private static final String[] WHO = {"ginger", "student", "granny", "grandpa", "coral", "surfer", "lady", "lumber"};
    private static final boolean[] SLIM = {true, false, true, false, true, false, true, false};
    /** Где могут сидеть пассажиры (места из {@link BusEntity#seat}); первые места всегда оставлены игрокам. */
    private static final int[] ROWS = {3, 8, 9, 10};
    private static final float U = 1 / 32F, HIP = 0.703F;
    private static final Map<Integer, int[]> CACHE = new HashMap<>();

    private final PlayerModel<LocalPlayer> wide, slim;

    BusCrew(EntityRendererProvider.Context ctx) {
        wide = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false);
        slim = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        wide.young = slim.young = false;
    }

    /** Кто где едет: пары «место, человек». Зависит только от номера компании, поэтому у всех игроков одинаково. */
    private static int[] seats(int crew) {
        return CACHE.computeIfAbsent(crew, k -> {
            RandomSource r = RandomSource.create(k * 7919L + 13);
            for (int i = 0; i < 4; i++) r.nextInt();
            int[] who = shuffle(new int[]{0, 1, 2, 3, 4, 5, 6, 7}, r);
            int[] all = shuffle(ROWS.clone(), r);
            int back = 1 + r.nextInt(3);                                     // на рядах 3, 8, 9, 10 — от одного до трёх
            int[] o = new int[(back + 1) * 2];
            for (int i = 0; i < back; i++) {
                o[i * 2] = all[i];
                o[i * 2 + 1] = who[i];
            }
            o[back * 2] = r.nextBoolean() ? 4 : 5;                           // и ещё один в середине салона
            o[back * 2 + 1] = who[back];
            return o;
        });
    }

    private static int[] shuffle(int[] a, RandomSource r) {
        for (int i = a.length - 1; i > 0; i--) {
            int j = r.nextInt(i + 1), t = a[i];
            a[i] = a[j];
            a[j] = t;
        }
        return a;
    }

    void draw(BusEntity e, PoseStack pose, VertexConsumer vc, int light, float time, float turn) {
        int crew = e.crew(), taken = e.getPassengers().size();
        person(pose, vc, light, "driver", wide, -e.side() * 24, 34.9F, 74.5F, look(crew + 99, time, 16) - turn * 0.8F, 3, turn, true);
        int[] s = seats(crew);
        for (int i = 0; i < s.length; i += 2) {
            if (s[i] < taken) continue;                                      // место занял игрок
            float[] at = BusEntity.seat(s[i]);
            int w = s[i + 1];
            person(pose, vc, light, WHO[w], SLIM[w] ? slim : wide, at[0], at[1] + 3.9F, at[2], look(crew * 11 + i, time, 52), 4 + look(crew * 5 + i + 77, time, 9), 0, false);
        }
    }

    /** Раз в несколько секунд человек поворачивает голову: чаще прямо, иногда в окно или к соседу. */
    private static float look(int seed, float time, float max) {
        float t = time / 74 + (seed * 0.37F) % 5;
        int n = Mth.floor(t);
        float k = Mth.clamp((t - n) * 6, 0, 1);
        return Mth.lerp(k * k * (3 - 2 * k), aim(seed, n), aim(seed, n + 1)) * max;
    }

    private static float aim(int seed, int n) {
        int h = seed * 374761393 + n * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        float v = ((h ^ h >>> 16) & 1023) / 511.5F - 1;
        return Math.abs(v) < 0.45F ? v * 0.15F : v;
    }

    private static void turn(ModelPart p, float x, float y, float z) {
        p.resetPose();
        p.setRotation(x, y, z);
    }

    /** @param y высота бёдер; x, y, z в единицах модели автобуса */
    private static void person(PoseStack pose, VertexConsumer vc, int light, String who, PlayerModel<LocalPlayer> m, float x, float y, float z, float yaw, float pitch, float wheel, boolean driver) {
        float a = driver ? -1.42F : -0.63F, in = driver ? 0.16F : 0.10F, w = driver ? wheel * 0.012F : 0;
        turn(m.head, pitch * Mth.DEG_TO_RAD, yaw * Mth.DEG_TO_RAD, 0);
        turn(m.body, 0, 0, 0);
        turn(m.rightArm, a - w, -in, 0);
        turn(m.leftArm, a + w, in, 0);
        turn(m.rightLeg, -1.41F, driver ? 0.12F : 0.2F, 0.05F);
        turn(m.leftLeg, -1.41F, driver ? -0.12F : -0.2F, -0.05F);
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
        pose.pushPose();
        pose.translate(x * U, y * U - HIP, z * U);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.scale(-0.9375F, -0.9375F, 0.9375F);
        pose.translate(0, -1.501F, 0);
        var sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(Marshrut.id("block/npc/" + who));
        m.renderToBuffer(pose, sprite.wrap(vc), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}

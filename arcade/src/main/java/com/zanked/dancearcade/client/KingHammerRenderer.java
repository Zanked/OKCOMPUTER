package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.KingHammerBlockEntity;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.client.arc.ArcRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Молоток силы: ждёт у башни, взлетает, когда подходит игрок, и бьёт по кнопке сбоку, не закрывая шкалу; лампы бегут вверх до колокола. */
public class KingHammerRenderer extends ArcRenderer<KingHammerBlockEntity> {
    private static final int LEDS = 17;
    private static final float HANDLE = 40f;
    private static final float RAD = Mth.DEG_TO_RAD;
    /** У башни: ручка вверх, чуть наклонён. Точка — верх ручки. */
    private static final Quaternionf REST = new Quaternionf().rotateZ(-8 * RAD).rotateY(68 * RAD);
    private static final Vector3f REST_AT = REST.transform(new Vector3f(0, HANDLE, 0)).add(24, 0, 33);
    private static final Vector3f HIT_AT = new Vector3f(34.2f, 20.4f, 18.4f);

    private final ArcMesh.Part hammer = mesh.part("hammer"), pad = mesh.part("pad"), bell = mesh.part("bell"), led = mesh.part("led");
    private final Quaternionf q = new Quaternionf(), up = new Quaternionf();

    public KingHammerRenderer(BlockEntityRendererProvider.Context ctx) {
        super("hammer", 0.78f, 1.6, 3.2);
    }

    private static final float[] SLOT = {5.8f, 12.2f, 2.7f, 6.5f, 4.4f};

    @Override protected float[] slot() { return SLOT; }

    @Override
    protected void moving(KingHammerBlockEntity be) {
        ps.pushPose();
        pivot(pad);
        at(0, -be.getAnvilPress(pt) * 2.2f, 0);
        part(pad);
        ps.popPose();

        int lit = Mth.clamp(Math.round(be.getBarLevel(pt) / 10f * LEDS), 0, LEDS);
        for (int i = 0; i < lit; i++) {
            float t = i / (LEDS - 1f);
            ps.pushPose();
            at(0, 30.77f + i * 3.205f, -1.1f);
            part(led, t < 0.5f ? mix(0x6CE07C, 0xFFD654, t * 2f) : mix(0xFFD654, 0xFA5A6E, t * 2f - 1f));
            ps.popPose();
        }

        ps.pushPose();
        pivot(bell);
        float ring = be.getBellRing(pt);
        if (ring > 0.01f) rz(Mth.sin(time * 1.9f) * 16f * ring);
        part(bell);
        ps.popPose();

        // молоток: r — поднят ли он над кнопкой, down — насколько опущен
        float r = be.getReady(pt), ease = r * r * (3f - 2f * r), down = be.getSmash(pt);
        float lift = Mth.lerp(down, 152f + Mth.sin(time * 0.12f) * 2f, 90f);
        ps.pushPose();
        at(Mth.lerp(ease, REST_AT.x, HIT_AT.x), Mth.lerp(ease, REST_AT.y, HIT_AT.y) + Mth.sin(ease * Mth.PI) * 10f, Mth.lerp(ease, REST_AT.z, HIT_AT.z));
        q.set(REST).slerp(up.identity().rotateZ(-lift * RAD).rotateY(90 * RAD), ease);
        ps.mulPose(q);
        at(0, -HANDLE, 0);
        part(hammer);
        ps.popPose();

        ps.pushPose();
        at(5.77f, 21.5f, 2.7f);
        text(String.valueOf(be.getLastScore() > 0 ? be.getLastScore() : be.getHighScore()), 3.4f, 8.2f, 0xFFC84C);
        ps.popPose();
    }
}

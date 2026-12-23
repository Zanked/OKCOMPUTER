package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.CatSlapBlockEntity;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.client.arc.ArcRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;

/** Кот-воришка: лента с рыбой, голова следит за добычей, лапа тянется через прилавок. */
public class CatSlapRenderer extends ArcRenderer<CatSlapBlockEntity> {
    private static final float SCALE = 0.80f, SLAT = 3.75f;
    /** Высота рыбы на ленте, в блоках: сюда целится курсор. */
    public static final float PLANE = 32.6f * SCALE / 32f;

    private final ArcMesh.Part belt = mesh.part("belt"), head = mesh.part("head"), face = mesh.part("face"), dizzy = mesh.part("dizzy"), paw = mesh.part("paw"), arm = mesh.part("arm");
    private final ArcMesh.Part[] fish = {mesh.part("fish0"), mesh.part("fish1"), mesh.part("fish2"), mesh.part("fish3")};

    public CatSlapRenderer(BlockEntityRendererProvider.Context ctx) {
        super("catslap", SCALE, 1.1, 2.4);
    }

    private static final float[] SLOT = {15.2f, 15.6f, 14.1f, 0f, 4.2f};

    @Override protected float[] slot() { return SLOT; }

    @Override
    protected void moving(CatSlapBlockEntity be) {
        // лента едет ровно с той же скоростью, что и рыба на ней
        ps.pushPose();
        at(Mth.positiveModulo(be.getBeltShift(pt) / unit, SLAT) - SLAT / 2f, 0, 0);
        part(belt);
        ps.popPose();

        float px = be.getPawX(pt), lunge = be.getPawLunge(pt), peek = be.getCatPeek(pt);
        boolean stun = be.isCatStunned();
        ps.pushPose();
        at(px * 11f, (peek - 1f) * 3f + Mth.sin(time * 0.18f) * 0.35f, peek * 0.6f);
        pivot(head);
        ry(stun ? Mth.sin(time * 0.9f) * 16f : px * 32f);
        if (stun) rz(Mth.cos(time * 1.1f) * 9f);
        part(head);
        part(stun ? dizzy : face);
        ps.popPose();

        float goal = be.getPawX(1f);        // без сглаживания: иначе в начале удара на миг дёрнулась бы не та лапа
        paw(-1f, goal < 0f ? lunge : 0f, goal / unit);
        paw(1f, goal < 0f ? 0f : lunge, goal / unit);

        for (int i = 0; i < CatSlapBlockEntity.FISH_COUNT; i++) {
            if (!be.isFishVisible(i)) continue;
            float x = be.getFishX(i, pt), edge = Mth.clamp((0.40f - Math.abs(x)) / 0.05f, 0.05f, 1f);
            ps.pushPose();
            at(x / unit, 30.7f, 8f);
            ry(Mth.sin(time * 0.32f + i * 2f) * 10f);
            ps.scale(edge, edge, edge);
            part(fish[Math.floorMod(be.getFishType(i), 4)]);
            ps.popPose();
        }
    }

    /** Лапа целиком: кисть лежит на прилавке или тянется к рыбе (reach от 0 до 1), рука всегда соединяет её с плечом. */
    private void paw(float side, float reach, float target) {
        float x = Mth.lerp(reach, side * 11.6f, target), y = Mth.lerp(reach, 28.7f, 32.4f) + 1.6f * Mth.sin(Mth.PI * reach), z = Mth.lerp(reach, 0.2f, 8f);
        ps.pushPose();
        at(x, y, z);
        ry(-side * 8f * (1f - reach));
        rz(reach * 10f * Mth.sin(time * 1.4f));
        part(paw);
        ps.popPose();

        float sx = side * 7f, dx = x - sx, dy = y - 31.2f, dz = z + 4f, len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        ps.pushPose();
        at(sx, 31.2f, -4f);
        ry((float) Math.toDegrees(Mth.atan2(dx, dz)));
        rx((float) -Math.toDegrees(Math.asin(dy / len)));
        ps.scale(1f, 1f, len / 10f);
        part(arm);
        ps.popPose();
    }
}

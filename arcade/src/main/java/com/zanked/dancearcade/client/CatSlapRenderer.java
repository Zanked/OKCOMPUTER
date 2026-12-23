package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.CatSlapBlockEntity;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.client.arc.ArcRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;

/** Кот-воришка: лента с рыбой, голова следит за добычей, лапа тянется через прилавок. */
public class CatSlapRenderer extends ArcRenderer<CatSlapBlockEntity> {
    private static final float SCALE = 0.80f, SLAT = 3.1f;
    /** Высота рыбы на ленте, в блоках: сюда целится курсор. */
    public static final float PLANE = 30.7f * SCALE / 32f;

    private final ArcMesh.Part belt = mesh.part("belt"), head = mesh.part("head"), face = mesh.part("face"), dizzy = mesh.part("dizzy"), paw = mesh.part("paw");
    private final ArcMesh.Part[] fish = {mesh.part("fish0"), mesh.part("fish1"), mesh.part("fish2"), mesh.part("fish3")};

    public CatSlapRenderer(BlockEntityRendererProvider.Context ctx) {
        super("catslap", SCALE, 1.1, 2.4);
    }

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
        at(px * 11f, (peek - 1f) * 3f + Mth.sin(time * 0.18f) * 0.35f, peek * 2f);
        pivot(head);
        ry(stun ? Mth.sin(time * 0.9f) * 16f : px * 32f);
        if (stun) rz(Mth.cos(time * 1.1f) * 9f);
        part(head);
        part(stun ? dizzy : face);
        ps.popPose();

        ps.pushPose();
        at(px / unit, 34.4f - lunge * 1.2f, -1f + lunge * 9.5f);
        rz(lunge * 10f * Mth.sin(time * 1.4f));
        part(paw);
        ps.popPose();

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
}

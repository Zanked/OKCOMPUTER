package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.FeedCapybaraBlockEntity;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.client.arc.ArcRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;

/** Капибара в бочке: открывает рот, жуёт и подпрыгивает от удовольствия. */
public class FeedCapybaraRenderer extends ArcRenderer<FeedCapybaraBlockEntity> {
    private final ArcMesh.Part upper = mesh.part("upper"), jaw = mesh.part("jaw");
    private final ArcMesh.Part[] food = {mesh.part("food0"), mesh.part("food1"), mesh.part("food2"), mesh.part("food3")};

    public FeedCapybaraRenderer(BlockEntityRendererProvider.Context ctx) {
        super("capy", 0.80f, 1.1, 2.4);
    }

    private static final float[] SLOT = {7.4f, 9.4f, 14.1f, 0f, 6f};

    @Override protected float[] slot() { return SLOT; }

    @Override
    protected void moving(FeedCapybaraBlockEntity be) {
        float open = be.getJawOpen(pt), hop = be.getHappyBounce(pt) * 1.6f * Math.abs(Mth.sin(time * 0.9f));
        ps.pushPose();
        at(0, hop, 0);
        pivot(upper);
        ps.pushPose();
        rx(-open * 20f);
        part(upper);
        ps.popPose();
        rx(open * 30f);
        part(jaw);
        ps.popPose();

        int state = be.getFoodState();
        float p = be.getFoodProg(pt);
        ps.pushPose();
        if (state == 0) {
            at(0, 30.4f + Mth.sin(time * 0.22f) * 0.35f, 14.5f);
            ry(time * 2.2f);
        } else if (state == 1) {
            float k = 1f - p * 0.4f;
            at(0, Mth.lerp(p, 30.4f, 44f) + Mth.sin(p * Mth.PI) * 9f, Mth.lerp(p, 14.5f, 4.5f));
            rx(-p * 360f);
            ps.scale(k, k, k);
        } else {
            float t = p < 0.5f ? p * 2f : (1f - p) * 2f;
            at(p > 0.5f ? (p - 0.5f) * 22f : 0f, Mth.lerp(t, 30.4f, 46f) + Mth.sin(p * Mth.PI) * 4f, Mth.lerp(t, 14.5f, 10.5f));
            rz(p * 540f);
        }
        part(food[Math.floorMod(state == 0 ? be.getFoodType() : be.getThrownType(), 4)]);
        ps.popPose();
    }
}

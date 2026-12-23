package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.AirHockeyBlockEntity;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.client.arc.ArcRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;

/** Аэрохоккей: биты, шайба, табло над столом, вспышка бортов при голе. */
public class AirHockeyRenderer extends ArcRenderer<AirHockeyBlockEntity> {
    private static final float SCALE = 1.03f, TOP = 26.15f;
    /** Блоков в единице поля из правил. */
    public static final float RINK = 42.25f * SCALE / 32f;
    /** Высота, на которой лежит ручка биты: сюда целится курсор. */
    public static final float PLANE = (TOP + 1f) * SCALE / 32f;

    private final ArcMesh.Part mallet1 = mesh.part("mallet1"), mallet2 = mesh.part("mallet2"), puck = mesh.part("puck"), flash = mesh.part("flash");

    public AirHockeyRenderer(BlockEntityRendererProvider.Context ctx) {
        super("hockey", SCALE, 1.4, 2.0);
    }

    private static final float[] SLOT = {4.85f, 8.5f, 22.8f, 0f, 3.4f};

    @Override protected float[] slot() { return SLOT; }

    @Override
    protected void moving(AirHockeyBlockEntity be) {
        int side = be.getBlockPos().equals(AirHockeyCameraController.getActivePos()) ? AirHockeyCameraController.getLocalSide() : 0;
        puck(mallet1, side == 1 ? AirHockeyCameraController.getPredictedX(pt) : be.getP1X(pt), side == 1 ? AirHockeyCameraController.getPredictedZ(pt) : be.getP1Z(pt), 0);
        puck(mallet2, side == 2 ? AirHockeyCameraController.getPredictedX(pt) : be.getP2X(pt), side == 2 ? AirHockeyCameraController.getPredictedZ(pt) : be.getP2Z(pt), 0);
        puck(puck, be.getPuckX(pt), be.getPuckZ(pt), 0.06f + 0.05f * Mth.sin(time * 0.45f));
        if (be.getGoalFlash() > 0 && be.getGoalFlash() / 2 % 2 == 0) part(flash);
        for (int s = 0; s < 2; s++) {
            ps.pushPose();
            ry(s * 180f);
            score(s == 0 ? be.getScore1() : be.getScore2(), -6.3f, s == 0 ? 0xFF7CB4 : 0x6CC4FF);
            score(s == 0 ? be.getScore2() : be.getScore1(), 6.3f, s == 0 ? 0x6CC4FF : 0xFF7CB4);
            ps.popPose();
        }
    }

    private void score(int n, float x, int color) {
        ps.pushPose();
        at(x, 53.9f, 2.45f);
        text(String.valueOf(n), 4.2f, 9f, color);
        ps.popPose();
    }

    private void puck(ArcMesh.Part p, float x, float z, float up) {
        ps.pushPose();
        ps.translate(x * RINK, (TOP + up) * unit, z * RINK);
        part(p);
        ps.popPose();
    }
}

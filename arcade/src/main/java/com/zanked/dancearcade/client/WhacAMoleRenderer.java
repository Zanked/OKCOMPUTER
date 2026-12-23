package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.WhacAMoleBlockEntity;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.client.arc.ArcRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;

/** «Ударь крота»: хомяки в норках, подсветка норки, молоток. */
public class WhacAMoleRenderer extends ArcRenderer<WhacAMoleBlockEntity> {
    private static final float SCALE = 0.84f, UNIT = SCALE / 32f;
    /** Норки на наклонной доске: (вправо, от игрока) — тот же порядок, что в правилах. */
    private static final float[][] DECK = {{-7.4f, 9.3f}, {7.4f, 9.3f}, {-12.3f, 0}, {0, 0}, {12.3f, 0}, {-7.4f, -9.3f}, {7.4f, -9.3f}};
    private static final float SLOPE = (float) Math.toDegrees(Math.atan2(13, 33));
    /** Середины норок в единицах модели. */
    private static final float[][] HOLE = new float[DECK.length][];

    static {
        double a = Math.toRadians(SLOPE), c = Math.cos(a), s = Math.sin(a);
        for (int i = 0; i < DECK.length; i++) HOLE[i] = new float[]{DECK[i][0], (float) (25.6 + DECK[i][1] * s + 1.4 * c), (float) (2.5 - DECK[i][1] * c + 1.4 * s)};
    }

    private final ArcMesh.Part ring = mesh.part("ring"), hammer = mesh.part("hammer");
    private final ArcMesh.Part[] mole = {mesh.part("mole1"), mesh.part("mole2"), mesh.part("mole3")};

    public WhacAMoleRenderer(BlockEntityRendererProvider.Context ctx) {
        super("mole", SCALE, 1.1, 2.2);
    }

    /** Середина норки в блоках от середины клетки автомата. */
    public static float holeX(int i) { return HOLE[i][0] * UNIT; }
    public static float holeY(int i) { return HOLE[i][1] * UNIT; }
    public static float holeZ(int i) { return HOLE[i][2] * UNIT; }

    private static final float[] SLOT = {4.9f, 8.2f, 17.2f, 0f, 6f};

    @Override protected float[] slot() { return SLOT; }

    @Override
    protected void moving(WhacAMoleBlockEntity be) {
        boolean mine = be.getBlockPos().equals(MoleCameraController.getActivePos());
        int hole = mine ? MoleCameraController.getSelectedHole() : be.getHoverHole();
        float strike = mine ? Math.max(be.getHammerStrike(pt), MoleCameraController.getLocalStrike(pt)) : be.getHammerStrike(pt);
        boolean active = (be.isPlaying() || mine) && hole >= 0 && hole < HOLE.length;

        for (int i = 0; i < HOLE.length; i++) {
            float pop = be.getMoleAnim(i, pt), squish = be.getBonkSquish(i, pt);
            if (pop <= 0.03f) continue;
            int type = be.isPlaying() || be.isFinished() ? Mth.clamp(be.getVisibleMoleType(i), 1, 3) : 1;
            ps.pushPose();
            at(HOLE[i][0], HOLE[i][1] - 11.2f + Math.min(pop, 1f) * 10.4f, HOLE[i][2]);   // поднимается со дна норки
            if (type == 3) rz(Mth.sin(time * 2.1f + i) * 5f);
            ps.scale(0.9f + squish * 0.06f, 0.9f - squish * 0.4f, 0.9f + squish * 0.06f);
            part(mole[type - 1]);
            ps.popPose();
        }
        if (active) {
            ps.pushPose();
            at(DECK[hole][0], DECK[hole][1] * (float) Math.sin(Math.toRadians(SLOPE)), -DECK[hole][1] * (float) Math.cos(Math.toRadians(SLOPE)));
            part(ring, mix(0xFFB040, 0xFFFFFF, 0.6f + 0.4f * Mth.sin(time * 0.35f)));
            ps.popPose();
        }
        ps.pushPose();
        if (active) {
            float x = mine ? MoleCameraController.getSmoothHammerX(pt) : holeX(hole), y = mine ? MoleCameraController.getSmoothHammerY(pt) : holeY(hole), z = mine ? MoleCameraController.getSmoothHammerZ(pt) : holeZ(hole);
            ps.translate(x, y, z);
            at(12f, 5f - strike * 2.6f + (1f - strike) * Mth.sin(time * 0.25f) * 0.4f, 4f);
            ry(-24f);
            rx(8f);
            rz(16f + strike * 68f);
            ps.scale(0.8f, 0.8f, 0.8f);
        } else {
            at(22.4f, 13f, 7.8f);
            rz(-3f);
            rx(-4f);
        }
        part(hammer);
        ps.popPose();

        ps.pushPose();
        at(0, 46.8f, -11.38f);
        text(String.valueOf(be.isPlaying() || be.isFinished() ? be.getScore() : be.getBestScore()), 6.4f, 24f, 0xFFD45C);
        at(0, -7.6f, 0);
        if (be.isPlaying()) text(be.getTimeLeftSeconds() + (be.getCombo() >= 2 ? "   x" + be.getCombo() : ""), 3.4f, 24f, 0x7CF5A8);
        else text("BEST", 3f, 24f, 0x9C92C8);
        ps.popPose();
    }
}

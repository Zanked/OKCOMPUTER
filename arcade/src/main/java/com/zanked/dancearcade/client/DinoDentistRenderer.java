package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.DinoDentistBlockEntity;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.client.arc.ArcRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;

/** Зубастый дино: 11 нижних зубов нажимаются, челюсть захлопывается, хвост виляет. */
public class DinoDentistRenderer extends ArcRenderer<DinoDentistBlockEntity> {
    private static final float SCALE = 0.53f, UNIT = SCALE / 32f, GUM = 8.2f;
    /** Зубы по дуге челюсти: x, z, поворот — в единицах модели. */
    private static final float[][] TEETH = new float[DinoDentistBlockEntity.TOOTH_COUNT][];

    static {
        float[][] path = {{-10f, -1.2f}, {-10f, 5.6f}, {-6.6f, 11.7f}, {-2.2f, 14.2f}, {2.2f, 14.2f}, {6.6f, 11.7f}, {10f, 5.6f}, {10f, -1.2f}};
        double total = 0;
        for (int i = 1; i < path.length; i++) total += Math.hypot(path[i][0] - path[i - 1][0], path[i][1] - path[i - 1][1]);
        for (int n = 0; n < TEETH.length; n++) {
            double at = total * n / (TEETH.length - 1);
            for (int i = 1; i < path.length; i++) {
                double dx = path[i][0] - path[i - 1][0], dz = path[i][1] - path[i - 1][1], len = Math.hypot(dx, dz);
                if (at <= len + 1e-4 || i == path.length - 1) {
                    double f = Math.min(1, at / len);
                    TEETH[n] = new float[]{(float) (path[i - 1][0] + dx * f), (float) (path[i - 1][1] + dz * f), (float) Math.toDegrees(Math.atan2(dx, dz)) - 90f};
                    break;
                }
                at -= len;
            }
        }
    }

    private final ArcMesh.Part head = mesh.part("head"), tail = mesh.part("tail"), tooth = mesh.part("tooth"), ring = mesh.part("ring");

    public DinoDentistRenderer(BlockEntityRendererProvider.Context ctx) {
        super("dino", SCALE, 0.8, 1.0);
    }

    /** Середина зуба в блоках от середины клетки — для прицела. */
    public static float toothX(int i) { return TEETH[i][0] * UNIT; }
    public static float toothY() { return (GUM + 2.2f) * UNIT; }
    public static float toothZ(int i) { return TEETH[i][1] * UNIT; }

    /** Ближе первого дино оживает, дальше второго замирает и уходит в чанк. */
    private static final double WAKE = 28 * 28, SLEEP = 34 * 34;

    @Override public int getViewDistance() { return 256; }

    @Override
    public void render(DinoDentistBlockEntity be, float partialTick, com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, int packedLight, int packedOverlay) {
        var pos = be.getBlockPos();
        double d = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        if (be.isStill() ? d < WAKE || !be.isCalm() : d > SLEEP && be.isCalm()) be.setStill(!be.isStill());
        // пока чанк не перерисован, голову ещё рисуем сами: лучше на миг дважды, чем ни разу
        if (be.isStillLong() && sectionVisible(pos)) return;
        super.render(be, partialTick, pose, buffers, packedLight, packedOverlay);
    }

    @Override
    protected void moving(DinoDentistBlockEntity be) {
        boolean snapped = be.isSnapped(), won = be.isWon();
        float tense = be.getSuspenseLevel();
        int hot = -1;
        boolean myTurn = true;
        if (!snapped && !won && be.getSyncedPlayerCount() > 0) {
            var player = Minecraft.getInstance().player;
            myTurn = player != null && be.isPlayersTurn(player.getUUID());
            hot = myTurn && be.getBlockPos().equals(DinoCameraController.getActivePos()) ? DinoCameraController.getSelectedTooth() : be.getHoveredTooth();
            if (hot < 0 || hot >= TEETH.length || be.isToothPressed(hot)) hot = -1;
        }

        ps.pushPose();
        pivot(tail);
        ry(Mth.sin(time * (won ? 0.85f : 0.18f + Math.round(tense * 4f) * 0.06f)) * (won ? 26f : 8f + tense * 10f));
        part(tail);
        ps.popPose();

        float pulse = 0.5f + 0.5f * Mth.sin(time * 0.32f);
        int glow = myTurn ? mix(0xFFDC50, 0xFFFA9C, pulse) : 0x8CF0FF;
        for (int i = 0; i < TEETH.length; i++) {
            float[] t = TEETH[i];
            boolean h = i == hot;
            if (h) {
                ps.pushPose();
                at(t[0], 8.3f, t[1]);
                float k = 0.95f + pulse * 0.1f;
                ps.scale(k, 1f, k);
                part(ring, glow);
                ps.popPose();
            }
            ps.pushPose();
            at(t[0], GUM - be.getToothAnim(i, pt) * 3.6f, t[1]);
            ry(t[2]);
            if (h) {
                int old = light;
                light = ArcMesh.FULL_LIGHT;
                ps.scale(1.08f, 1.06f, 1.08f);
                part(tooth, glow);
                light = old;
            } else part(tooth);
            ps.popPose();
        }

        // голова: дышит, дрожит перед укусом, радостно кивает после победы
        float open = Mth.clamp(be.getJawOpen(pt), 0f, 1.12f) * 34f;
        if (!snapped) open += Mth.sin(time * 0.14f) * (0.8f + tense) + (tense > 0.2f && !won ? Mth.sin(time * 2.6f) * 0.5f * tense : 0f);
        if (won) open += Math.abs(Mth.sin(time * 0.45f)) * 5f * be.getWinBounce(pt) - 3f;
        ps.pushPose();
        at(Mth.sin(time * 2.2f) * 0.5f * be.getBiteShake(pt), 0, 0);
        pivot(head);
        ry(Mth.sin(time * 2.2f) * 4f * be.getBiteShake(pt));
        rx(-Math.max(0f, open));
        part(head);
        ps.popPose();
    }
}

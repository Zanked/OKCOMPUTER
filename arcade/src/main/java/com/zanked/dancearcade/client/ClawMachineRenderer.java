package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.ClawMachineBlockEntity;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.client.arc.ArcRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;

/** Хваталка: джойстик, кнопка, тележка с тросом и клешнёй, игрушки. */
public class ClawMachineRenderer extends ArcRenderer<ClawMachineBlockEntity> {
    /** Поле в витрине шире, чем в правилах, во столько раз. */
    private static final float SPREAD = 1.25f;
    private static final float DECK = 20.9f, RAIL = 63.2f, FLOOR = 32.6f;

    private final ArcMesh.Part stick = mesh.part("stick"), button = mesh.part("button"), carriage = mesh.part("carriage"),
            cable = mesh.part("cable"), hub = mesh.part("hub"), prong = mesh.part("prong");
    private final ArcMesh.Part[] plush = new ArcMesh.Part[ClawMachineBlockEntity.PLUSH_VARIANTS];

    public ClawMachineRenderer(BlockEntityRendererProvider.Context ctx) {
        super("claw", 0.93f, 1.1, 2.8);
        for (int i = 0; i < plush.length; i++) plush[i] = ArcMesh.get("plush").part("plush" + i);
    }

    private static final float[] SLOT = {8.33f, 7.4f, 15.2f, 0f, 5.4f};

    @Override protected float[] slot() { return SLOT; }

    @Override
    protected void moving(ClawMachineBlockEntity be) {
        boolean mine = be.getPhase() == 0 && be.getBlockPos().equals(ClawCameraController.getActivePos());
        float cx = (mine ? ClawCameraController.getPredictedX(pt) : be.getClawX(pt)) * SPREAD;
        float cz = (mine ? ClawCameraController.getPredictedZ(pt) : be.getClawZ(pt)) * SPREAD;
        float jx = mine ? ClawCameraController.getPredictedJoyX(pt) : be.getJoyX(pt);
        float jz = mine ? ClawCameraController.getPredictedJoyZ(pt) : be.getJoyZ(pt);

        // пульт наклонён к игроку
        ps.pushPose();
        at(0, 32.45f, 19.6f);
        rx(DECK);
        ps.pushPose();
        at(-10.5f, 0, 0);
        rz(-jx * 22f);
        rx(jz * 22f);
        part(stick);
        ps.popPose();
        ps.pushPose();
        at(10.5f, 0.5f - be.getGrabBtn(pt) * 1.1f, 0);
        part(button);
        ps.popPose();
        ps.pushPose();
        at(-1.9f, 0.5f, 0);
        rx(-90f);
        int r = be.getLastResult();
        String s = r == 1 || r == 4 ? "WIN!" : r == 2 || r == 3 ? "OOPS" : String.valueOf(be.getWinsCount());
        text(s, 2.8f, 6.2f, r == 1 ? 0x7CF5A8 : r == 4 ? 0xFFE066 : r != 0 ? 0xFF7C8E : 0xFF8CC8);
        ps.popPose();
        ps.popPose();

        for (int i = 0; i < ClawMachineBlockEntity.PRIZE_COUNT; i++) {
            if (!be.isPrizeInPit(i)) continue;
            int kind = be.getSlotPrizeType(i);
            float[] sl = ClawMachineBlockEntity.PIT_SLOTS[i];
            ps.pushPose();
            ps.translate(sl[0] * SPREAD, FLOOR * unit, sl[1] * SPREAD);
            ry(sl[2]);
            if (kind == ClawMachineBlockEntity.JACKPOT_VARIANT) {
                float k = 1f + 0.03f * Mth.sin(time * 0.16f);
                ps.scale(k, k, k);
            }
            part(plush[kind], 0xFFFFFF, 0);
            ps.popPose();
        }

        float y = 59f - be.getClawDrop(pt) * 12f;
        ps.pushPose();
        ps.translate(cx, 0f, cz);
        ps.pushPose();
        at(0, RAIL, 0);
        part(carriage);
        ps.scale(1f, RAIL - y, 1f);
        part(cable);
        ps.popPose();
        at(0, y, 0);
        part(hub);
        float spread = -6f + be.getClawOpen(pt) * 34f;
        for (int i = 0; i < 3; i++) {
            ps.pushPose();
            ry(i * 120f + 30f);
            at(1f, 0, 0);
            rz(spread);
            at(-1f, 0, 0);
            part(prong);
            ps.popPose();
        }
        int held = be.getHeldPrizeType();
        if (held >= 0 && held < plush.length) {
            at(0, -15f, 0);
            part(plush[held], 0xFFFFFF, 0);
        }
        ps.popPose();
    }
}

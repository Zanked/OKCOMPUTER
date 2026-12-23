package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.BoxingMachineBlockEntity;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.client.arc.ArcRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;

/** Силомер-груша: груша качается в нише, на табло набегает счёт. */
public class BoxingMachineRenderer extends ArcRenderer<BoxingMachineBlockEntity> {
    private final ArcMesh.Part bag = mesh.part("bag");

    public BoxingMachineRenderer(BlockEntityRendererProvider.Context ctx) {
        super("boxing", 0.83f, 1.2, 2.9);
    }

    private static final float[] SLOT = {6.3f, 12.2f, 2.5f, 5f, 5.6f};

    @Override protected float[] slot() { return SLOT; }

    @Override
    protected void moving(BoxingMachineBlockEntity be) {
        // пружина в правилах уходит до 108 градусов; ниша пускает грушу на 44, дальше она мягко упирается в подушки
        float a = be.getBagAngle(pt);
        ps.pushPose();
        pivot(bag);
        rx(a > 0 ? 44f * Mth.sin(Math.min(a / 108f, 1f) * Mth.HALF_PI) : a * 0.9f);
        part(bag);
        ps.popPose();

        int v = Mth.clamp(be.getLastScore() > 0 ? be.getDisplayScore(pt) : be.getHighScore(), 0, 999);
        ps.pushPose();
        at(0, 75f, 21.82f);
        text(String.format("%03d", v), 7f, 28f, 0xFF5A64);
        ps.popPose();
    }
}

package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.CottonCandyMachineBlockEntity;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.client.arc.ArcRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;

/** Сладкая вата: палочка крутится, облачко растёт; на экране и кнопках — выбранный вкус. */
public class CottonCandyRenderer extends ArcRenderer<CottonCandyMachineBlockEntity> {
    private final ArcMesh.Part stick = mesh.part("stick");
    private final ArcMesh.Part[] cloud = new ArcMesh.Part[4], screen = new ArcMesh.Part[4];

    public CottonCandyRenderer(BlockEntityRendererProvider.Context ctx) {
        super("cotton", 0.86f, 1.2, 2.7);
        for (int i = 0; i < 4; i++) {
            cloud[i] = mesh.part("cloud" + i);
            screen[i] = mesh.part("scr" + i);
        }
    }

    @Override
    protected void moving(CottonCandyMachineBlockEntity be) {
        int f = Math.floorMod(be.getFlavor(), 4);
        part(screen[f]);
        float turn = be.getTurn(pt), k = be.isSpinning() ? 0.28f + be.getSpinProgress(pt) * 0.75f : 0.92f;
        ps.pushPose();
        pivot(stick);
        ry(turn);
        part(stick);
        ps.popPose();
        ps.pushPose();
        pivot(cloud[f]);
        at(0, be.isSpinning() ? 0f : Mth.sin(time * 0.12f) * 0.3f, 0);
        ry(turn);
        ps.scale(k, k, k);
        part(cloud[f]);
        ps.popPose();
    }
}

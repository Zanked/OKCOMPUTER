package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.DuckPartyBlockEntity;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.client.arc.ArcRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Тир: утки плывут по кругу вокруг средней волны, бластеры следят за прицелом. */
public class DuckPartyRenderer extends ArcRenderer<DuckPartyBlockEntity> {
    private static final float SCALE = 0.80f, UNIT = SCALE / 32f;

    private final ArcMesh.Part[] duck = {mesh.part("duck0"), mesh.part("duck1"), mesh.part("duck2")}, gun = {mesh.part("gun0"), mesh.part("gun1")};

    public DuckPartyRenderer(BlockEntityRendererProvider.Context ctx) {
        super("ducks", SCALE, 1.15, 2.4);
    }

    /** Угол утки на круге. */
    private static float angle(DuckPartyBlockEntity be, int i, float pt) {
        return (float) Mth.atan2(be.getDuckSin(i, pt), be.getDuckCos(i, pt));
    }

    /** Середина утки в блоках от середины клетки автомата — для прицела. */
    public static Vec3 duckAt(DuckPartyBlockEntity be, int i, float pt) {
        float a = angle(be, i, pt), t = (Mth.sin(a) + 1f) / 2f;
        return new Vec3(Mth.cos(a) * 17f * UNIT, (33.4f - t * 4.6f + 5.6f) * UNIT, (-8.6f + t * 7.2f) * UNIT);
    }

    private static final float[] SLOT = {17.5f, 15f, 16.3f, 0f, 4.6f};

    @Override protected float[] slot() { return SLOT; }

    @Override
    protected void moving(DuckPartyBlockEntity be) {
        for (int i = 0; i < DuckPartyBlockEntity.DUCK_COUNT; i++) {
            float a = angle(be, i, pt), t = (Mth.sin(a) + 1f) / 2f;
            ps.pushPose();
            at(Mth.cos(a) * 17f, 33.4f - t * 4.6f + Mth.sin(time * 0.22f + i * 1.4f) * 0.4f, -8.6f + t * 7.2f);
            ry((float) Math.toDegrees(Mth.atan2(Mth.cos(a) * 3.6f, Mth.sin(a) * 17f)));
            float flip = be.getDuckFlip(i, pt);
            if (flip > 0.01f) {
                at(0, -flip * 3f, 0);
                rx(-flip * 86f);
            }
            part(duck[Mth.clamp(be.getDuckType(i), 0, 2)]);
            ps.popPose();
        }
        Vec3 aim = be.getBlockPos().equals(MiniArcadeCameraController.getActivePos()) ? MiniArcadeCameraController.getAim() : null;
        float kick = be.getBtnBounce(pt);
        for (int s = 0; s < 2; s++) {
            float side = s == 0 ? -1f : 1f, gy = -16f * side, gp = 6f;
            if (aim != null) {
                double dx = aim.x / unit - side * 13f, dy = aim.y / unit - 32.6f, dz = aim.z / unit - 14f;
                gy = (float) Math.toDegrees(Mth.atan2(-dx, -dz));
                gp = Mth.clamp((float) Math.toDegrees(Mth.atan2(dy, Math.hypot(dx, dz))), -20f, 45f);
            }
            ps.pushPose();
            at(side * 13f, 31.2f, 14f);
            ry(gy);
            rx(gp + kick * 9f);
            at(0, 0, kick * 1.6f);
            part(gun[s]);
            ps.popPose();
        }
        ps.pushPose();
        at(0, 26.5f, 20.62f);
        text(String.valueOf(be.isPlaying() || be.isFinished() ? be.getScore() : be.getBestScore()), 1.7f, 12.6f, 0xFFE96E);
        ps.popPose();
    }
}

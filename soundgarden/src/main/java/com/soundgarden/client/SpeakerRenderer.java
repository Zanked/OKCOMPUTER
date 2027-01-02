package com.soundgarden.client;

import com.soundgarden.Soundgarden;
import com.soundgarden.block.SpeakerBlock;
import com.soundgarden.block.SpeakerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Колонка нарисована блоком; здесь только то, что движется: диффузор, пока звучит музыка, и хомут на ферме. */
final class SpeakerRenderer implements BlockEntityRenderer<SpeakerBlockEntity> {
    /** Середина басовика: высота, насколько вперёд от середины блока лицевая доска; то же на стене. Как в speaker_models.py. */
    private static final float[][] FLOOR = {{5.9F, 4.95F}, {8.0F, 5.95F}, {4.95F, 3.25F}}, WALL = {{5.55F, 3.55F}, {8.0F, 5.95F}, {6.2F, 0.15F}};

    SpeakerRenderer(BlockEntityRendererProvider.Context c) {}

    @Override public int getViewDistance() { return 48; }

    @Override
    public void render(SpeakerBlockEntity e, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        BlockState s = e.getBlockState();
        Speakers.Cone c = Speakers.cone(e);
        long now = Util.getMillis();
        boolean wall = s.getValue(SpeakerBlock.WALL), hung = s.getValue(SpeakerBlock.HANGING);
        Direction f = s.getValue(SpeakerBlock.FACING);
        if (wall || hung) {
            Direction to = wall ? f.getOpposite() : Direction.UP;
            if (now - c.looked > 1000) {
                c.looked = now;
                BlockState by = e.getLevel().getBlockState(e.getBlockPos().relative(to));
                c.truss = by.is(Soundgarden.TRUSS.get()) ? by.getValue(RotatedPillarBlock.AXIS) : null;
            }
            SpotRenderer.clamp(to, c.truss, pose, buf, light);
        }
        float out = c.out(now);
        if (out < 0.03F) return;
        float[] at = (wall ? WALL : FLOOR)[e.kind()];
        pose.pushPose();
        pose.translate(0.5, at[0] / 16, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-f.toYRot()));
        pose.translate(0, 0, (at[1] + 0.06F + out * (e.kind() == SpeakerBlock.SUB ? 1.1F : e.kind() == SpeakerBlock.BIG ? 0.85F : 0.55F)) / 16);
        Baked.draw("cone_" + BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath(), pose, buf, light);
        pose.popPose();
    }
}

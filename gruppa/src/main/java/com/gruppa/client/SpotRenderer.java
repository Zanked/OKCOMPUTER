package com.gruppa.client;

import com.gruppa.block.GearBlock;
import com.gruppa.block.GearBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/** Подвижное у сценических приборов: голова прожектора, струбцина на ферме, огни светодиодной стены. Сами лучи рисует Glow. */
final class SpotRenderer implements BlockEntityRenderer<GearBlockEntity> {
    SpotRenderer(BlockEntityRendererProvider.Context c) {}

    @Override
    public void render(GearBlockEntity e, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        switch (e.kind()) {
            case GearBlock.SPOT -> spot(e, pose, buf, light);
            case GearBlock.LASER -> {
                Lights.Laser l = Lights.frameLaser(e);
                clamp(e, l.truss, pose, buf, light);
                if (l.power > 0.02F) Glow.see(e);
            }
            case GearBlock.LED -> LedWall.draw(e, pose, buf);
            default -> {}
        }
    }

    private static void spot(GearBlockEntity e, PoseStack pose, MultiBufferSource buf, int light) {
        Lights.Spot s = Lights.frame(e);
        clamp(e, s.truss, pose, buf, light);
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-s.yaw));
        pose.pushPose();
        if (e.getBlockState().getValue(GearBlock.HANGING)) pose.mulPose(Axis.ZP.rotationDegrees(180));
        Baked.draw("spot_yoke", pose, buf, light);
        pose.popPose();
        pose.mulPose(Axis.XP.rotationDegrees(s.pitch));
        Baked.draw("spot_head", pose, buf, light);
        float k = Math.min(1, 0.22F + s.power);
        Baked.draw("spot_lens", pose, buf, s.power > 0.08F ? LightTexture.FULL_BRIGHT : light, s.r * k, s.g * k, s.b * k);
        pose.popPose();
        if (s.power > 0.02F) Glow.see(e);
    }

    /** Струбцина обнимает две трубы фермы: вдоль балки — за пояса, с торца — за рамку. */
    private static void clamp(GearBlockEntity e, Direction.Axis truss, PoseStack pose, MultiBufferSource buf, int light) {
        if (truss == null) return;
        Direction to = Lights.support(e);
        boolean end = to.getAxis() == truss;
        Vector3f y = to.step(), along = end ? (to.getAxis() == Direction.Axis.X ? new Vector3f(0, 0, 1) : new Vector3f(1, 0, 0)) : Direction.fromAxisAndDirection(truss, Direction.AxisDirection.POSITIVE).step(), z = new Vector3f(along).cross(y);
        pose.pushPose();
        pose.translate(0.5 + y.x * 0.5, 0.5 + y.y * 0.5, 0.5 + y.z * 0.5);
        Baked.axes(pose, new Matrix3f(new Vector3f(y).cross(z), y, z));
        if (end) pose.translate(0, -2.25F / 16, 0);
        Baked.draw("spot_clamp", pose, buf, light);
        pose.popPose();
    }

    @Override public int getViewDistance() { return 80; }

    @Override
    public AABB getRenderBoundingBox(GearBlockEntity e) {
        double r = e.show instanceof Lights.Spot s && s.power > 0.02F ? Lights.LENGTH : e.show instanceof Lights.Laser l && l.power > 0.02F ? 26 : 0.5;
        return new AABB(e.getBlockPos()).inflate(r);
    }
}

package com.marshrut.client;

import com.marshrut.Marshrut;
import com.marshrut.block.TallBlock;
import com.marshrut.rail.RailItem;
import com.marshrut.rail.RailPiece;
import com.marshrut.rail.RailPlan;
import com.marshrut.rail.Rails;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** Подсветка будущего пути: зелёный — ляжет, красный — мешают блоки, жёлтый — поезд заденет стену. */
@EventBusSubscriber(modid = Marshrut.ID, value = Dist.CLIENT)
public final class RailClient {
    static RailPlan plan;
    static boolean enough = true;
    private static Rails.Node node;
    private static Object last;
    private static Rails.Start from;
    private static long quiet;

    static boolean held() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && (p.getMainHandItem().getItem() instanceof RailItem || p.getOffhandItem().getItem() instanceof RailItem);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !held() || RideCam.active() || mc.screen != null) {
            plan = null;
            node = null;
            last = null;
            return;
        }
        Rails.Start s = Rails.start(mc.player);
        BlockHitResult hit = mc.hitResult instanceof BlockHitResult h && h.getType() == HitResult.Type.BLOCK && !(mc.level.getBlockState(h.getBlockPos()).getBlock() instanceof TallBlock) ? h : null;
        if (hit == null && s != null && mc.player.pick(RailItem.FAR, 1, false) instanceof BlockHitResult h && h.getType() == HitResult.Type.BLOCK && !(mc.level.getBlockState(h.getBlockPos()).getBlock() instanceof TallBlock)) hit = h;   // путь видно и дальше вытянутой руки
        Object now = java.util.Arrays.asList(s, hit == null ? null : hit.getBlockPos(), hit == null ? null : hit.getDirection(), mc.player.getDirection(), mc.level.getGameTime() / 10);
        if (now.equals(last)) return;
        last = now;
        node = hit == null ? null : Rails.node(mc.level, hit.getBlockPos(), hit.getDirection(), mc.player.getDirection());
        plan = node == null || s == null ? null : Rails.plan(mc.level, s, node, mc.player.getDirection());
        enough = plan == null || RailItem.count(mc.player) >= plan.items();
        if (s != from) {
            from = s;
            quiet = mc.level.getGameTime() + 45;                             // сначала даём прочитать, что вышло
        }
        if (plan == null || mc.level.getGameTime() < quiet) return;
        Component c = plan.error != null ? Component.translatable("msg.marshrut.rail." + plan.error) : !enough ? Component.translatable("msg.marshrut.rail.need", plan.items(), RailItem.count(mc.player)) : Component.translatable("msg.marshrut.rail.length", plan.items());
        mc.gui.setOverlayMessage(c.copy().withStyle(plan.error != null || !enough ? ChatFormatting.RED : plan.tight.isEmpty() ? ChatFormatting.GREEN : ChatFormatting.YELLOW), false);
    }

    @SubscribeEvent
    public static void draw(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || node == null || mc.options.hideGui || mc.player == null) return;
        Vec3 c = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        pose.translate(-c.x, -c.y, -c.z);
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buf.getBuffer(RenderType.debugQuads());
        Matrix4f m = pose.last().pose();
        if (plan != null) {
            int rgb = plan.error != null || !enough ? 0xF0564A : plan.tight.isEmpty() ? 0x58D08A : 0xFFC24A;
            if (plan.pieces.isEmpty()) box(m, vc, node.at(), 0xB0F0564A);
            for (RailPiece p : plan.pieces) {
                band(m, vc, p, -1.5, 1.5, 0.09, 0x48000000 | rgb);
                for (int s = -1; s <= 1; s += 2) band(m, vc, p, s * 0.75 - 0.07, s * 0.75 + 0.07, 0.2, 0xD8000000 | rgb);
            }
            cubes(m, vc, plan.blocked, 0x70F0564A);
            if (plan.error == null) cubes(m, vc, plan.tight, 0x48FFC24A);
        } else box(m, vc, node.at(), 0xB058D08A);
        Rails.Start s = Rails.start(mc.player);
        if (s != null) box(m, vc, s.at(), 0xC0FFFAEE);
        buf.endBatch(RenderType.debugQuads());
        pose.popPose();
    }

    private static void v(Matrix4f m, VertexConsumer vc, double x, double y, double z, int c) { vc.addVertex(m, (float) x, (float) y, (float) z).setColor(c); }

    private static void band(Matrix4f m, VertexConsumer vc, RailPiece p, double a, double b, double y, int c) {
        v(m, vc, p.a.x - p.az * a, p.a.y + y, p.a.z + p.ax * a, c);
        v(m, vc, p.b.x - p.bz * a, p.b.y + y, p.b.z + p.bx * a, c);
        v(m, vc, p.b.x - p.bz * b, p.b.y + y, p.b.z + p.bx * b, c);
        v(m, vc, p.a.x - p.az * b, p.a.y + y, p.a.z + p.ax * b, c);
    }

    private static void box(Matrix4f m, VertexConsumer vc, Vec3 p, int c) {
        for (double[] q : new double[][]{{-0.4, -0.4, 0.4, -0.3}, {-0.4, 0.3, 0.4, 0.4}, {-0.4, -0.3, -0.3, 0.3}, {0.3, -0.3, 0.4, 0.3}}) flat(m, vc, p.x + q[0], p.y + 0.08, p.z + q[1], p.x + q[2], p.z + q[3], c);
    }

    private static void flat(Matrix4f m, VertexConsumer vc, double x0, double y, double z0, double x1, double z1, int c) {
        v(m, vc, x0, y, z0, c);
        v(m, vc, x0, y, z1, c);
        v(m, vc, x1, y, z1, c);
        v(m, vc, x1, y, z0, c);
    }

    private static void cubes(Matrix4f m, VertexConsumer vc, List<BlockPos> l, int c) {
        for (BlockPos p : l) {
            double x0 = p.getX() - 0.004, y0 = p.getY() - 0.004, z0 = p.getZ() - 0.004, x1 = x0 + 1.008, y1 = y0 + 1.008, z1 = z0 + 1.008;
            flat(m, vc, x0, y1, z0, x1, z1, c);
            double[][] w = {{x0, z0, x1, z0}, {x1, z0, x1, z1}, {x1, z1, x0, z1}, {x0, z1, x0, z0}};
            for (double[] q : w) {
                v(m, vc, q[0], y0, q[1], c);
                v(m, vc, q[0], y1, q[1], c);
                v(m, vc, q[2], y1, q[3], c);
                v(m, vc, q[2], y0, q[3], c);
            }
        }
    }

    private RailClient() {}
}

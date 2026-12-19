package com.vyveski.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.vyveski.Vyveski;
import com.vyveski.VyveskiClient;
import com.vyveski.block.LetterBlock;
import com.vyveski.kit.SignKitItem;
import com.vyveski.kit.SignPlacer;
import com.vyveski.kit.SignText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** С набором в руке: контуры будущих букв там, куда смотришь (цветом слова; красным — если место занято). */
@EventBusSubscriber(modid = Vyveski.MODID, value = Dist.CLIENT)
public final class KitPreview {
    private static SignPlacer.Plan plan;
    private static Object key;
    private static long tick = -1;

    @SubscribeEvent
    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null || mc.options.hideGui) return;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        ItemStack stack = mc.player.getMainHandItem();
        if (!(stack.getItem() instanceof SignKitItem)) {
            stack = mc.player.getOffhandItem();
            if (!(stack.getItem() instanceof SignKitItem)) return;
        }
        if (mc.player.isSecondaryUseActive()) return;                              // Shift+ПКМ — это меню, ставить не будем
        SignText t = SignKitItem.text(stack);
        BlockPos hp = hit.getBlockPos();
        Direction dir = mc.player.getDirection();
        Object k = java.util.List.of(hp, hit.getDirection(), dir, t);
        long now = mc.level.getGameTime();
        if (!k.equals(key) || now != tick) {                                       // не чаще раза в тик
            key = k;
            tick = now;
            plan = SignPlacer.plan(mc.level, mc.player, hit, stack, t);
        }
        if (plan.cells().isEmpty()) return;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buf.getBuffer(RenderType.lines());
        int[] pal = VyveskiClient.palette(t.style());
        float pulse = 0.65F + 0.35F * (float) Math.sin((now + event.getPartialTick().getGameTimeDeltaPartialTick(false)) * 0.25);
        for (SignPlacer.Cell c : plan.cells()) {
            AABB b = c.state().getShape(mc.level, c.pos()).bounds().move(c.pos()).inflate(0.004).move(-cam.x, -cam.y, -cam.z);
            float r, g, bl;
            if (c.free()) {
                int col = pal[c.state().getValue(LetterBlock.COLOR)];
                r = ((col >> 16) & 255) / 255F; g = ((col >> 8) & 255) / 255F; bl = (col & 255) / 255F;
            } else {
                r = 1F; g = 0.25F; bl = 0.3F;
            }
            LevelRenderer.renderLineBox(pose, vc, b, r, g, bl, c.free() ? pulse : 1F);
        }
        buf.endBatch(RenderType.lines());
    }

    private KitPreview() {}
}

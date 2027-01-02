package com.neonandwood.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.neonandwood.NeonAndWood;
import com.neonandwood.NeonAndWoodClient;
import com.neonandwood.block.LetterBlock;
import com.neonandwood.kit.SignKitItem;
import com.neonandwood.kit.SignPlacer;
import com.neonandwood.kit.SignText;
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
@EventBusSubscriber(modid = NeonAndWood.MODID, value = Dist.CLIENT)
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
        if (paintingPreview(event, mc, hit)) return;
        if (studioPreview(event, mc, hit)) return;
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
        int[] pal = NeonAndWoodClient.palette(t.style());
        float pulse = 0.65F + 0.35F * (float) Math.sin((now + event.getPartialTick().getGameTimeDeltaPartialTick(false)) * 0.25);
        for (SignPlacer.Cell c : plan.cells()) {
            AABB b = c.state().getShape(mc.level, c.pos()).bounds().move(c.pos()).inflate(0.004).move(-cam.x, -cam.y, -cam.z);
            float r, g, bl;
            if (c.free()) {
                int col = pal[c.color()];
                r = ((col >> 16) & 255) / 255F; g = ((col >> 8) & 255) / 255F; bl = (col & 255) / 255F;
            } else {
                r = 1F; g = 0.25F; bl = 0.3F;
            }
            LevelRenderer.renderLineBox(pose, vc, b, r, g, bl, c.free() ? pulse : 1F);
        }
        buf.endBatch(RenderType.lines());
    }

    // ------------------------------------------------------------------ ящик художника: рамка будущей картины
    private static Object pKey;
    private static AABB pBox;
    private static boolean pOk;

    private static boolean paintingPreview(RenderLevelStageEvent event, Minecraft mc, BlockHitResult hit) {
        ItemStack stack = mc.player.getMainHandItem();
        if (!(stack.getItem() instanceof com.neonandwood.paint.ArtistBoxItem)) {
            stack = mc.player.getOffhandItem();
            if (!(stack.getItem() instanceof com.neonandwood.paint.ArtistBoxItem)) return false;
        }
        if (mc.player.isSecondaryUseActive() || !hit.getDirection().getAxis().isHorizontal()) return true;
        var id = com.neonandwood.paint.ArtistBoxItem.choice(stack);
        long now = mc.level.getGameTime();
        Object k = java.util.List.of(hit.getBlockPos(), hit.getDirection(), id, now / 4);   // пересчёт не чаще раза в 4 тика
        if (!k.equals(pKey)) {
            pKey = k;
            pBox = null;
            com.neonandwood.paint.ArtistBoxItem.variant(mc.level, id)
                    .flatMap(v -> com.neonandwood.paint.ArtistBoxItem.make(mc.level, hit.getBlockPos(), hit.getDirection(), v))
                    .ifPresent(p -> {
                        pBox = p.getBoundingBox();
                        pOk = p.survives();
                    });
        }
        if (pBox == null) return true;
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buf.getBuffer(RenderType.lines());
        float pulse = 0.6F + 0.4F * (float) Math.sin(now * 0.25);
        LevelRenderer.renderLineBox(event.getPoseStack(), vc, pBox.inflate(0.01).move(-cam.x, -cam.y, -cam.z),
                pOk ? 1F : 1F, pOk ? 0.9F : 0.25F, pOk ? 0.6F : 0.3F, pOk ? pulse : 1F);
        buf.endBatch(RenderType.lines());
        return true;
    }

    // ------------------------------------------------------------------ мастерская: рамка будущей вывески
    private static Object sKey;
    private static com.neonandwood.sign.SignPlacement.Plan sPlan;

    private static boolean studioPreview(RenderLevelStageEvent event, Minecraft mc, BlockHitResult hit) {
        ItemStack stack = mc.player.getMainHandItem();
        if (!(stack.getItem() instanceof com.neonandwood.sign.SignStudioItem)) {
            stack = mc.player.getOffhandItem();
            if (!(stack.getItem() instanceof com.neonandwood.sign.SignStudioItem)) return false;
        }
        if (mc.player.isSecondaryUseActive() || !hit.getDirection().getAxis().isHorizontal()
                || mc.level.getBlockEntity(hit.getBlockPos()) instanceof com.neonandwood.sign.SignPanelBlockEntity) return true;
        long now = mc.level.getGameTime();
        Object k = java.util.List.of(hit.getBlockPos(), hit.getDirection(), now / 4, System.identityHashCode(com.neonandwood.sign.SignStudioItem.design(stack)));
        if (!k.equals(sKey)) {                                                     // пересчёт не чаще раза в 4 тика
            sKey = k;
            sPlan = com.neonandwood.sign.SignPlacement.plan(mc.level, mc.player, hit.getBlockPos(), hit.getDirection(), com.neonandwood.sign.SignStudioItem.design(stack));
        }
        if (sPlan == null) return true;
        AABB box = null;
        for (com.neonandwood.sign.SignPlacement.Cell c : sPlan.cells()) {
            AABB b = NeonAndWood.SIGN_PANEL.get().defaultBlockState().setValue(LetterBlock.FACING, sPlan.facing()).getShape(mc.level, c.pos()).bounds().move(c.pos());
            box = box == null ? b : box.minmax(b);
        }
        if (box == null) return true;
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        float pulse = 0.6F + 0.4F * (float) Math.sin(now * 0.25);
        LevelRenderer.renderLineBox(event.getPoseStack(), buf.getBuffer(RenderType.lines()), box.inflate(0.01).move(-cam.x, -cam.y, -cam.z),
                1F, sPlan.ok() ? 0.9F : 0.25F, sPlan.ok() ? 0.6F : 0.3F, sPlan.ok() ? pulse : 1F);
        buf.endBatch(RenderType.lines());
        return true;
    }

    private KitPreview() {}
}

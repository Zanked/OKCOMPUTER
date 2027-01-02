package com.mycloset.client;

import com.mycloset.MyCloset;
import com.mycloset.block.WideBlock;
import com.mycloset.client.mesh.Mesh;
import com.mycloset.client.mesh.RackModel;
import com.mycloset.net.Net;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class ClientSetup {
    /** Переодеться; с Shift — только накинуть или снять капюшон. */
    static final KeyMapping HOOD = new KeyMapping("key.my_closet.hood", GLFW.GLFW_KEY_O, "itemGroup.my_closet");
    /** Открыть рюкзак на спине. */
    static final KeyMapping BAG = new KeyMapping("key.my_closet.bag", GLFW.GLFW_KEY_B, "itemGroup.my_closet");

    @SuppressWarnings("removal")                                             // старым версиям NeoForge нужно явное указание
    @EventBusSubscriber(modid = MyCloset.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Mod {
        @SubscribeEvent public static void models(ModelEvent.RegisterGeometryLoaders e) { e.register(RackModel.ID, new RackModel.Loader()); }
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent e) { e.register(HOOD); e.register(BAG); }
        @SubscribeEvent public static void atlas(TextureAtlasStitchedEvent e) { Mesh.forget(); }

        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerBlockEntityRenderer(MyCloset.RACK_BE.get(), RackRenderer::new);
            e.registerBlockEntityRenderer(MyCloset.MIRROR_BE.get(), MirrorRenderer::new);
            e.registerBlockEntityRenderer(MyCloset.COUNTER_BE.get(), CounterRenderer::new);
        }

        @SubscribeEvent
        public static void layers(EntityRenderersEvent.AddLayers e) {
            for (PlayerSkin.Model k : e.getSkins()) if (e.getSkin(k) instanceof PlayerRenderer r) r.addLayer(new OutfitLayer(r, k == PlayerSkin.Model.SLIM));
        }
    }

    @SuppressWarnings("removal")
    @EventBusSubscriber(modid = MyCloset.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
    public static final class Game {
        @SubscribeEvent
        public static void tick(ClientTickEvent.Post e) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            Aim.tick();
            Closet.tick();
            Satchel.tick();
            while (BAG.consumeClick()) Satchel.toggle();
            while (HOOD.consumeClick()) if (mc.player != null) {
                if (mc.player.isShiftKeyDown()) PacketDistributor.sendToServer(new Net.Act(Net.HOOD, BlockPos.ZERO, 0));
                else Closet.toggle();
            }
        }

        @SubscribeEvent
        public static void frame(RenderFrameEvent.Pre e) {
            if (Minecraft.getInstance().level == null) return;
            Closet.frame();
            Reflection.frame(e.getPartialTick().getGameTimeDeltaPartialTick(true));
        }

        @SubscribeEvent public static void distance(CalculateDetachedCameraDistanceEvent e) { if (Closet.open > 0) e.setDistance(Closet.distance()); }
        @SubscribeEvent public static void hud(RenderGuiEvent.Pre e) { if (Closet.open > 0 || Satchel.open > 0) e.setCanceled(true); }
        @SubscribeEvent public static void hand(RenderHandEvent e) { if (Satchel.open > 0) e.setCanceled(true); }
        @SubscribeEvent public static void closet(RenderLevelStageEvent e) {
            if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
            if (Satchel.open > 0) Satchel.render();
            if (Closet.open > 0) Closet.render(e.getModelViewMatrix(), e.getProjectionMatrix(), e.getCamera().getPosition(), e.getPartialTick().getGameTimeDeltaPartialTick(true));
        }

        /** Чёрная рамка блока поверх вешалки и зеркала ни к чему: и так видно, на что смотришь. */
        @SubscribeEvent public static void outline(RenderHighlightEvent.Block e) { if (Minecraft.getInstance().level != null && Minecraft.getInstance().level.getBlockState(e.getTarget().getBlockPos()).getBlock() instanceof WideBlock) e.setCanceled(true); }

        /** Колёсико на вешалке в магазине листает наряды, а не пояс. */
        @SubscribeEvent
        public static void wheel(InputEvent.MouseScrollingEvent e) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen != null || mc.level == null || e.getScrollDeltaY() == 0 || Aim.what != Net.RACK || !(mc.level.getBlockEntity(Aim.pos) instanceof com.mycloset.block.RackBlockEntity r) || !r.shop()) return;
            e.setCanceled(true);
            PacketDistributor.sendToServer(new Net.Act(Net.SCROLL, Aim.pos, e.getScrollDeltaY() < 0 ? 1 : 0));
        }

        /** Нажатие по нашим вещам не отдаём игре: ни блок не поставится, ни еда не съестся. */
        @SubscribeEvent(priority = EventPriority.HIGH)
        public static void use(InputEvent.InteractionKeyMappingTriggered e) {
            if (!e.isUseItem() || !Aim.use()) return;
            e.setCanceled(true);
            e.setSwingHand(true);
        }

        @SubscribeEvent
        public static void out(ClientPlayerNetworkEvent.LoggingOut e) {
            ClientOutfits.clear();
            Closet.forget();
            Satchel.forget();
            Reflection.active = null;
            Reflection.pick = 0;
        }
    }

    private ClientSetup() {}
}

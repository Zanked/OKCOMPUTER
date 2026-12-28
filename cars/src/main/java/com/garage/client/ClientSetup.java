package com.garage.client;

import com.garage.Garage;
import com.garage.client.mesh.Mesh;
import com.garage.entity.CarEntity;
import com.garage.net.Net;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class ClientSetup {
    /** Кнопки машины работают только в машине и не спорят с кнопками других модов. */
    private static final IKeyConflictContext IN_CAR = new IKeyConflictContext() {
        @Override public boolean isActive() { return Minecraft.getInstance().screen == null && car() != null; }
        @Override public boolean conflicts(IKeyConflictContext o) { return o == this; }
    };
    static final KeyMapping RADIO = key("radio", GLFW.GLFW_KEY_R), HORN = key("horn", GLFW.GLFW_KEY_H), LIGHTS = key("lights", GLFW.GLFW_KEY_V);

    private static KeyMapping key(String name, int k) { return new KeyMapping("key.garage." + name, IN_CAR, InputConstants.Type.KEYSYM, k, "key.categories.garage"); }

    /** Машина, в которой сидит игрок. */
    static CarEntity car() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getVehicle() instanceof CarEntity c ? c : null;
    }

    static void send(CarEntity c, int what, int arg, String s) { PacketDistributor.sendToServer(new Net.Key(c.getId(), what, arg, s)); }

    @SuppressWarnings("removal")                                         // старым версиям NeoForge нужно явное указание
    @EventBusSubscriber(modid = Garage.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Mod {
        @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e) { e.registerEntityRenderer(Garage.SHMEL.get(), CarRenderer::new); }
        @SubscribeEvent public static void setup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) { e.enqueueWork(() -> net.minecraft.client.renderer.item.ItemProperties.register(Garage.SHMEL_ITEM.get(), Garage.id("paint"), (s, l, p, i) -> com.garage.item.CarItem.paint(s) / 16F)); }
        @SubscribeEvent public static void atlas(TextureAtlasStitchedEvent e) { Mesh.forget(); }
        @SubscribeEvent public static void screens(RegisterMenuScreensEvent e) { e.register(Garage.TRUNK.get(), TrunkScreen::new); }

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            e.register(RADIO);
            e.register(HORN);
            e.register(LIGHTS);
        }
    }

    @EventBusSubscriber(modid = Garage.ID, value = Dist.CLIENT)
    public static final class Game {
        @SubscribeEvent
        public static void tick(ClientTickEvent.Post e) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            CarEntity c = car();
            while (RADIO.consumeClick()) if (c != null && mc.screen == null) mc.setScreen(new RadioScreen(c));
            while (HORN.consumeClick()) if (c != null) send(c, Net.HORN, 0, "");
            while (LIGHTS.consumeClick()) if (c != null) send(c, Net.LIGHTS, 0, "");
            Deck.sweep();
            Songs.tick();
            Hud.tick(c);
        }

        @SubscribeEvent public static void hud(RenderGuiEvent.Post e) { Hud.draw(e.getGuiGraphics(), e.getPartialTick().getGameTimeDeltaPartialTick(false)); }

        @SubscribeEvent
        public static void distance(CalculateDetachedCameraDistanceEvent e) {
            if (e.getCamera().getEntity() != null && e.getCamera().getEntity().getVehicle() instanceof CarEntity) e.setDistance(Math.max(e.getDistance(), 6.5F));
        }

        /** За рулём рука не закрывает приборы. */
        @SubscribeEvent
        public static void hand(RenderHandEvent e) {
            CarEntity c = car();
            if (c != null && (c.driver() == Minecraft.getInstance().player || e.getItemStack().isEmpty())) e.setCanceled(true);
        }

        @SubscribeEvent
        public static void out(ClientPlayerNetworkEvent.LoggingOut e) {
            Deck.clear();
            Songs.clear();
        }
    }

    private ClientSetup() {}
}

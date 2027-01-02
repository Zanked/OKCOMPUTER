package com.citygarage.client;

import com.citygarage.CityGarage;
import com.citygarage.client.mesh.Mesh;
import com.citygarage.entity.CarEntity;
import com.citygarage.net.Net;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class ClientSetup {
    /** Кнопки машины работают только в машине и не спорят с кнопками других модов. */
    private static final IKeyConflictContext IN_CAR = new IKeyConflictContext() {
        @Override public boolean isActive() { return Minecraft.getInstance().screen == null && car() != null; }
        @Override public boolean conflicts(IKeyConflictContext o) { return o == this; }
    };
    static final KeyMapping RADIO = key("radio", GLFW.GLFW_KEY_R), HORN = key("horn", GLFW.GLFW_KEY_H), LIGHTS = key("lights", GLFW.GLFW_KEY_V),
            NEXT = key("next", GLFW.GLFW_KEY_RIGHT), PREV = key("prev", GLFW.GLFW_KEY_LEFT), LOUDER = key("louder", GLFW.GLFW_KEY_UP), QUIETER = key("quieter", GLFW.GLFW_KEY_DOWN), FUEL = key("fuel", GLFW.GLFW_KEY_G);

    private static KeyMapping key(String name, int k) { return new KeyMapping("key.city_garage." + name, IN_CAR, InputConstants.Type.KEYSYM, k, "key.categories.city_garage"); }

    /** Машина, в которой сидит игрок. */
    static CarEntity car() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getVehicle() instanceof CarEntity c ? c : null;
    }

    /** На велосипеде и мотоцикле радио нет, а с задних мест до магнитолы не дотянуться. */
    static boolean radio(CarEntity c) { return c != null && c.kind().bike == null && (Minecraft.getInstance().player == null || c.place(Minecraft.getInstance().player) < 2); }

    static void send(CarEntity c, int what, int arg, String s) { PacketDistributor.sendToServer(new Net.Key(c.getId(), what, arg, s)); }

    static void tap(float pitch) { Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(CityGarage.TAP.get(), pitch, 0.5F)); }

    /** Шорох между станциями, пока крутят ручку. */
    static void tune() { Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(CityGarage.TUNE.get(), 0.9F + (float) Math.random() * 0.25F, 0.3F)); }

    /** Те же кнопки, пока камера у магнитолы. */
    static void pressed(CarEntity c, int key, int scan) {
        if (HORN.matches(key, scan)) send(c, Net.HORN, 0, "");
        else if (LIGHTS.matches(key, scan)) send(c, Net.LIGHTS, 0, "");
        else if (NEXT.matches(key, scan)) Dash.next(c, false);
        else if (PREV.matches(key, scan)) Dash.next(c, true);
        else if (LOUDER.matches(key, scan)) Dash.turnVolume(c, 5);
        else if (QUIETER.matches(key, scan)) Dash.turnVolume(c, -5);
    }

    @SuppressWarnings("removal")                                         // старым версиям NeoForge нужно явное указание
    @EventBusSubscriber(modid = CityGarage.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Mod {
        @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerBlockEntityRenderer(CityGarage.PUMP_ENTITY.get(), c -> new PumpRenderer());
            for (com.citygarage.Kind k : com.citygarage.Kind.values()) e.registerEntityRenderer(k.type(), c -> new CarRenderer(c, k));
        }
        @SubscribeEvent public static void layers(EntityRenderersEvent.AddLayers e) { Arrival.models(e.getEntityModels()); }
        @SubscribeEvent public static void setup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) { e.enqueueWork(() -> CityGarage.CAR_ITEMS.values().forEach(it -> net.minecraft.client.renderer.item.ItemProperties.register(it.get(), CityGarage.id("paint"), (s, l, p, i) -> com.citygarage.item.CarItem.paint(s) / 16F))); }
        @SubscribeEvent public static void atlas(TextureAtlasStitchedEvent e) { Mesh.forget(); }
        @SubscribeEvent public static void screens(RegisterMenuScreensEvent e) {
            e.register(CityGarage.TRUNK.get(), TrunkScreen::new);
            e.register(CityGarage.BASKET.get(), TrunkScreen::new);
        }

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            for (KeyMapping k : new KeyMapping[]{RADIO, HORN, LIGHTS, NEXT, PREV, LOUDER, QUIETER, FUEL}) e.register(k);
        }
    }

    @EventBusSubscriber(modid = CityGarage.ID, value = Dist.CLIENT)
    public static final class Game {
        @SubscribeEvent
        public static void before(ClientTickEvent.Pre e) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) Cam.tick(mc, car());
        }

        @SubscribeEvent
        public static void tick(ClientTickEvent.Post e) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            CarEntity c = car();
            while (RADIO.consumeClick()) if (radio(c) && mc.screen == null) mc.setScreen(new RadioView(c));
            while (HORN.consumeClick()) if (c != null) send(c, Net.HORN, 0, "");
            while (LIGHTS.consumeClick()) if (c != null) send(c, Net.LIGHTS, 0, "");
            while (FUEL.consumeClick()) if (c != null && c.driver() == mc.player && !Scene.on()) send(c, Net.FUEL, 0, "");
            while (NEXT.consumeClick()) if (radio(c)) Dash.next(c, false);
            while (PREV.consumeClick()) if (radio(c)) Dash.next(c, true);
            while (LOUDER.consumeClick()) if (radio(c)) Dash.turnVolume(c, 5);
            while (QUIETER.consumeClick()) if (radio(c)) Dash.turnVolume(c, -5);
            Dash.tick(c != null && c.kind().bike == null ? c : null);
            Deck.sweep();
            Songs.tick();
            Hud.tick(c);
            Scene.watch();
        }

        @SubscribeEvent public static void hud(RenderGuiEvent.Post e) {
            float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
            if (!Scene.on()) Hud.draw(e.getGuiGraphics(), pt);
            Scene.draw(e.getGuiGraphics(), pt);
        }

        /** Пока идёт сценка, игрок не ходит, не бьёт и не ставит блоки, а на экране только кадр и чат. */
        @SubscribeEvent public static void walk(net.neoforged.neoforge.client.event.MovementInputUpdateEvent e) { Scene.input(e.getInput()); }
        @SubscribeEvent
        public static void click(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered e) {
            if (!Scene.on()) return;
            e.setCanceled(true);
            e.setSwingHand(false);
        }
        private static final java.util.Set<String> KEEP = java.util.Set.of("chat", "subtitle_overlay", "debug_overlay", "tab_list");

        @SubscribeEvent public static void frame(RenderFrameEvent.Pre e) { if (Minecraft.getInstance().level != null) Dash.frame(); }
        @SubscribeEvent public static void fov(ViewportEvent.ComputeFov e) { if (e.usedConfiguredFov()) e.setFOV(Cam.fov(e.getFOV())); }
        /** На двух колёсах в повороте наклоняется и взгляд. */
        @SubscribeEvent public static void angles(ViewportEvent.ComputeCameraAngles e) { if (Cam.roll != 0) e.setRoll(e.getRoll() + Cam.roll); }
        /** Имя того, кто сидит вплотную впереди, закрывало бы пассажиру дорогу. */
        @SubscribeEvent
        public static void name(net.neoforged.neoforge.client.event.RenderNameTagEvent e) {
            if (Cam.inside() && car() != null && car().kind().bike != null && e.getEntity().getVehicle() == car()) e.setCanRender(net.neoforged.neoforge.common.util.TriState.FALSE);
        }

        /** На двух колёсах не видно прицела — рамка вокруг блока под колёсами тоже лишняя. */
        @SubscribeEvent public static void outline(net.neoforged.neoforge.client.event.RenderHighlightEvent.Block e) { if (Scene.on() || car() != null && car().kind().bike != null) e.setCanceled(true); }
        /** Прицел в машине ни к чему. */
        @SubscribeEvent
        public static void layer(RenderGuiLayerEvent.Pre e) {
            if (Scene.on()) {
                if (!KEEP.contains(e.getName().getPath())) e.setCanceled(true);
                return;
            }
            if (car() == null || !e.getName().getNamespace().equals("minecraft")) return;
            if (e.getName().equals(VanillaGuiLayers.CROSSHAIR) || Cam.leaning() && LOW.contains(e.getName().getPath())) e.setCanceled(true);
        }

        /** Полоска предметов и сердечки закрывали бы магнитолу, пока камера у неё. */
        private static final java.util.Set<String> LOW = java.util.Set.of("hotbar", "player_health", "armor_level", "food_level", "vehicle_health", "air_level", "selected_item_name", "jump_meter", "experience_bar", "experience_level");

        /** В салоне видны руки самой фигурки, а не рука с предметом поверх экрана. */
        @SubscribeEvent
        public static void hand(RenderHandEvent e) {
            if (car() != null || Scene.on()) e.setCanceled(true);
        }

        @SubscribeEvent
        public static void out(ClientPlayerNetworkEvent.LoggingOut e) {
            Scene.end();
            Deck.clear();
            Songs.clear();
        }
    }

    private ClientSetup() {}
}

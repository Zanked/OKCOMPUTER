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
            NEXT = key("next", GLFW.GLFW_KEY_RIGHT), PREV = key("prev", GLFW.GLFW_KEY_LEFT), LOUDER = key("louder", GLFW.GLFW_KEY_UP), QUIETER = key("quieter", GLFW.GLFW_KEY_DOWN);

    private static KeyMapping key(String name, int k) { return new KeyMapping("key.garage." + name, IN_CAR, InputConstants.Type.KEYSYM, k, "key.categories.garage"); }

    /** Машина, в которой сидит игрок. */
    static CarEntity car() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getVehicle() instanceof CarEntity c ? c : null;
    }

    /** На велосипеде и мотоцикле радио нет, а с задних мест до магнитолы не дотянуться. */
    static boolean radio(CarEntity c) { return c != null && c.kind().bike == null && (Minecraft.getInstance().player == null || c.place(Minecraft.getInstance().player) < 2); }

    static void send(CarEntity c, int what, int arg, String s) { PacketDistributor.sendToServer(new Net.Key(c.getId(), what, arg, s)); }

    static void tap(float pitch) { Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(Garage.TAP.get(), pitch, 0.5F)); }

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
    @EventBusSubscriber(modid = Garage.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Mod {
        @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerBlockEntityRenderer(Garage.PUMP_ENTITY.get(), c -> new PumpRenderer());
            for (com.garage.Kind k : com.garage.Kind.values()) e.registerEntityRenderer(k.type(), c -> new CarRenderer(c, k));
        }
        @SubscribeEvent public static void layers(EntityRenderersEvent.AddLayers e) { Arrival.models(e.getEntityModels()); }
        @SubscribeEvent public static void setup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) { e.enqueueWork(() -> Garage.CAR_ITEMS.values().forEach(it -> net.minecraft.client.renderer.item.ItemProperties.register(it.get(), Garage.id("paint"), (s, l, p, i) -> com.garage.item.CarItem.paint(s) / 16F))); }
        @SubscribeEvent public static void atlas(TextureAtlasStitchedEvent e) { Mesh.forget(); }
        @SubscribeEvent public static void screens(RegisterMenuScreensEvent e) {
            e.register(Garage.TRUNK.get(), TrunkScreen::new);
            e.register(Garage.BASKET.get(), TrunkScreen::new);
        }

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            for (KeyMapping k : new KeyMapping[]{RADIO, HORN, LIGHTS, NEXT, PREV, LOUDER, QUIETER}) e.register(k);
        }
    }

    @EventBusSubscriber(modid = Garage.ID, value = Dist.CLIENT)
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
            while (NEXT.consumeClick()) if (radio(c)) Dash.next(c, false);
            while (PREV.consumeClick()) if (radio(c)) Dash.next(c, true);
            while (LOUDER.consumeClick()) if (radio(c)) Dash.turnVolume(c, 5);
            while (QUIETER.consumeClick()) if (radio(c)) Dash.turnVolume(c, -5);
            Dash.tick(c != null && c.kind().bike == null ? c : null);
            Deck.sweep();
            Songs.tick();
            Hud.tick(c);
        }

        @SubscribeEvent public static void hud(RenderGuiEvent.Post e) { Hud.draw(e.getGuiGraphics(), e.getPartialTick().getGameTimeDeltaPartialTick(false)); }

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
        @SubscribeEvent public static void outline(net.neoforged.neoforge.client.event.RenderHighlightEvent.Block e) { if (car() != null && car().kind().bike != null) e.setCanceled(true); }
        /** Прицел в машине ни к чему. */
        @SubscribeEvent
        public static void layer(RenderGuiLayerEvent.Pre e) {
            if (car() == null || !e.getName().getNamespace().equals("minecraft")) return;
            if (e.getName().equals(VanillaGuiLayers.CROSSHAIR) || Cam.leaning() && LOW.contains(e.getName().getPath())) e.setCanceled(true);
        }

        /** Полоска предметов и сердечки закрывали бы магнитолу, пока камера у неё. */
        private static final java.util.Set<String> LOW = java.util.Set.of("hotbar", "player_health", "armor_level", "food_level", "vehicle_health", "air_level", "selected_item_name", "jump_meter", "experience_bar", "experience_level");

        /** В салоне видны руки самой фигурки, а не рука с предметом поверх экрана. */
        @SubscribeEvent
        public static void hand(RenderHandEvent e) {
            Minecraft mc = Minecraft.getInstance();
            if (System.nanoTime() - PumpRenderer.inHand < 200_000_000L && mc.player != null) {        // в руке пистолет: предмет на это время не виден
                if (e.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND && e.getItemStack().isEmpty()) return;
                e.setCanceled(true);
                if (e.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) ((com.garage.mixin.HandInvoker) mc.gameRenderer.itemInHandRenderer).garage$arm(mc.player, e.getPartialTick(), e.getInterpolatedPitch(), e.getHand(), e.getSwingProgress(), net.minecraft.world.item.ItemStack.EMPTY, 0, e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight());
                return;
            }
            CarEntity c = car();
            if (c != null) e.setCanceled(true);
        }

        @SubscribeEvent
        public static void out(ClientPlayerNetworkEvent.LoggingOut e) {
            Deck.clear();
            Songs.clear();
        }
    }

    private ClientSetup() {}
}

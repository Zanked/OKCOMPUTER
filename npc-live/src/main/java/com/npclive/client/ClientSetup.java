package com.npclive.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.npclive.NpcLive;
import com.npclive.client.ui.Album;
import com.npclive.client.ui.TownScreen;
import com.npclive.entity.Anim;
import com.npclive.entity.Resident;
import com.npclive.net.Net;
import com.npclive.talk.Bio;
import com.npclive.talk.Line;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Клиент: рисование, камера, окна и клавиши. */
@Mod(value = NpcLive.ID, dist = Dist.CLIENT)
public final class ClientSetup {
    static final KeyMapping NOTES = new KeyMapping("key.npc_live.notes", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "key.categories.npc_live");
    private static final Set<String> KEEP = Set.of("chat", "subtitle_overlay", "debug_overlay", "tab_list");
    /** Страница пришла раньше самого жителя: подождать, пока он появится. */
    private static CompoundTag page;
    private static int pageFor, pageWait;
    private static Set<Integer> marked = new HashSet<>();
    private static boolean enter;

    public ClientSetup(IEventBus bus) {
        NpcLive.CLIENT = new Hands();
        bus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(NpcLive.RESIDENT.get(), ResidentRenderer::new));
        bus.addListener((RegisterKeyMappingsEvent e) -> e.register(NOTES));
        bus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) m -> Skins.clear()));
        var b = NeoForge.EVENT_BUS;
        b.addListener((RenderFrameEvent.Pre e) -> Skins.frame());
        b.addListener((ClientTickEvent.Post e) -> tick());
        b.addListener((ViewportEvent.ComputeFov e) -> { if (e.usedConfiguredFov()) e.setFOV(Cam.fov(e.getFOV())); });
        b.addListener((RenderHandEvent e) -> { if (Cam.on() || Cam.bars() > 0) e.setCanceled(true); });
        b.addListener((RenderPlayerEvent.Pre e) -> { if (e.getEntity() == Minecraft.getInstance().player && Cam.hides(Minecraft.getInstance().player)) e.setCanceled(true); });
        b.addListener((RenderGuiLayerEvent.Pre e) -> { if (Cam.on() && !KEEP.contains(e.getName().getPath())) e.setCanceled(true); });
        b.addListener((RenderGuiEvent.Post e) -> {
            float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
            if (RouteTool.on() && Minecraft.getInstance().screen == null) RouteTool.hud(e.getGuiGraphics());
            else Hud.draw(e.getGuiGraphics(), pt);
        });
        b.addListener((RenderLevelStageEvent e) -> { if (RouteTool.on() && e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) RouteTool.world(e.getPoseStack(), e.getCamera()); });
        b.addListener((InputEvent.InteractionKeyMappingTriggered e) -> {
            if (!RouteTool.on() || e.isPickBlock()) return;
            e.setCanceled(true);
            e.setSwingHand(false);
            if (e.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) RouteTool.click(e.isUseItem());
        });
        b.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            Cam.end();
            Hud.clear();
            RouteTool.cancel();
            Dolls.clear();
            marked = new HashSet<>();
            page = null;
        });
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        while (NOTES.consumeClick()) if (mc.screen == null) mc.setScreen(new NotesScreen());
        if (RouteTool.on() && mc.screen == null) {
            long w = mc.getWindow().getWindow();
            boolean now = InputConstants.isKeyDown(w, GLFW.GLFW_KEY_ENTER) || InputConstants.isKeyDown(w, GLFW.GLFW_KEY_KP_ENTER);
            if (now && !enter) RouteTool.stop();
            enter = now;
        } else enter = true;
        if (page != null) {
            if (mc.level.getEntity(pageFor) instanceof Resident r) {
                mc.setScreen(new Album(r, Bio.load(page, mc.level.registryAccess())));
                page = null;
            } else if (--pageWait < 0) page = null;
        }
        if (Cam.on() && !(mc.screen instanceof TalkScreen)) Cam.end();
    }

    private static final class Hands implements NpcLive.Side {
        @Override
        public void talk(Net.Talk v) {
            Minecraft mc = Minecraft.getInstance();
            if (v.entity() < 0) {
                if (mc.screen instanceof TalkScreen t) t.finish();
                return;
            }
            if (!(mc.level.getEntity(v.entity()) instanceof Resident r)) return;
            Line.Cam[] all = Line.Cam.values();
            Cam.line(r, all[Mth.clamp(v.cam(), 0, all.length - 1)]);
            if (mc.screen instanceof TalkScreen t && t.npc() == r) t.line(v);
            else mc.setScreen(new TalkScreen(r, v));
        }

        @Override
        public void bubble(Net.Bubble v) {
            if (!(Minecraft.getInstance().level.getEntity(v.entity()) instanceof Resident r)) return;
            r.show.bubble = Say.local(v.text());
            r.show.bubbleStart = r.tickCount;
            r.show.bubbleEnd = r.tickCount + v.ticks();
        }

        @Override public void tasks(CompoundTag t) { Hud.take(t); }
        @Override public void marks(List<Integer> ids) { marked = new HashSet<>(ids); }
        @Override
        public void town(Net.Town v) {
            TownScreen.take(v.data());
            if (v.open()) Minecraft.getInstance().setScreen(new TownScreen());
        }

        @Override
        public void edit(int entity, CompoundTag t) {
            page = t;
            pageFor = entity;
            pageWait = 60;
        }

        /** Куда житель смотрит: на того, кто рядом, а если никого — изредка по сторонам. */
        @Override
        public void gaze(Resident r) {
            r.show.mark = marked.contains(r.getId());
            LocalPlayer p = Minecraft.getInstance().player;
            float yaw = 0, pitch = 0;
            if (p != null) {
                double d = p.distanceToSqr(r);
                if (d > 40 * 40) return;
                Anim a = r.anim();
                if (r.flag(Resident.WATCH) && d < 7 * 7 && a != Anim.SLEEP && !p.isSpectator()) {
                    Vec3 v = p.getEyePosition().subtract(Cam.head(r));
                    float y = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-v.x, v.z)) - r.getYRot());
                    if (Math.abs(y) < 105) {
                        yaw = Mth.clamp(y, -68, 68);
                        pitch = Mth.clamp((float) -Math.toDegrees(Math.atan2(v.y, v.horizontalDistance())), -32, 34);
                    }
                }
                if (yaw == 0 && pitch == 0 && a == Anim.STAND) {
                    int n = (r.tickCount + r.getId() * 29) / 70, h = n * 0x9E3779B1 ^ r.getId() * 0x5BD1E995;
                    h ^= h >>> 15;
                    if ((h & 3) == 0) {
                        yaw = (h >> 4 & 63) - 32;
                        pitch = (h >> 10 & 15) - 6;
                    }
                }
            }
            r.show.headYaw += (yaw - r.show.headYaw) * 0.22F;
            r.show.headPitch += (pitch - r.show.headPitch) * 0.22F;
        }
    }
}

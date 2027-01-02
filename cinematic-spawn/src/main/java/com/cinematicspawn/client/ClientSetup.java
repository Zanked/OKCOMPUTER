package com.cinematicspawn.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.cinematicspawn.Kind;
import com.cinematicspawn.CinematicSpawn;
import com.cinematicspawn.mixin.DeathAccessor;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import org.lwjgl.glfw.GLFW;

/** Клиент: сценки, камера, окна и клавиша настроек. */
@Mod(value = CinematicSpawn.ID, dist = Dist.CLIENT)
public final class ClientSetup {
    static final KeyMapping OPEN = new KeyMapping("key.cinematic_spawn.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.cinematic_spawn");
    private static final Set<String> KEEP = Set.of("chat", "subtitle_overlay", "debug_overlay", "tab_list");
    /** После показа вернуть окно настроек. */
    static boolean reopen;

    public ClientSetup(IEventBus bus, ModContainer box) {
        CinematicSpawn.CLIENT = Scenes::show;
        box.registerExtensionPoint(IConfigScreenFactory.class, (c, parent) -> new Tickets(parent));
        bus.addListener((RegisterKeyMappingsEvent e) -> e.register(OPEN));
        var b = NeoForge.EVENT_BUS;
        b.addListener((ClientTickEvent.Post e) -> tick());
        b.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> Settings.tell());
        b.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            Scenes.clear();
            Title.clear();
            reopen = false;
        });
        b.addListener((EntityLeaveLevelEvent e) -> { if (e.getLevel().isClientSide()) Scenes.left(e.getEntity()); });
        b.addListener((RenderLevelStageEvent e) -> { if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) Scenes.draw(e); });
        b.addListener((ViewportEvent.ComputeFov e) -> { if (e.usedConfiguredFov()) e.setFOV(Film.fov(e.getFOV())); });
        b.addListener((RenderHandEvent e) -> { if (Film.busy()) e.setCanceled(true); });
        b.addListener((RenderHighlightEvent.Block e) -> { if (Film.busy()) e.setCanceled(true); });
        b.addListener((RenderBlockScreenEffectEvent e) -> { if (Film.busy()) e.setCanceled(true); });
        b.addListener((RenderNameTagEvent e) -> { if (Puppet.busy) e.setCanRender(TriState.FALSE); });
        b.addListener((RenderGuiLayerEvent.Pre e) -> { if (Film.on() && !KEEP.contains(e.getName().getPath())) e.setCanceled(true); });
        b.addListener((RenderGuiEvent.Post e) -> Title.draw(e.getGuiGraphics(), e.getPartialTick().getGameTimeDeltaPartialTick(false)));
        b.addListener((MovementInputUpdateEvent e) -> Film.input(e.getInput()));
        b.addListener((InputEvent.InteractionKeyMappingTriggered e) -> {
            if (!Film.on()) return;
            e.setCanceled(true);
            e.setSwingHand(false);
        });
        b.addListener((ScreenEvent.Opening e) -> {
            if (!(e.getNewScreen() instanceof DeathScreen d) || !Settings.on(Kind.DEATH)) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.level.getLevelData().isHardcore()) return;                  // в хардкоре — обычный экран
            if (e.getCurrentScreen() instanceof DeathCard c) {
                c.cause(((DeathAccessor) d).cinematic_spawn$cause());
                e.setCanceled(true);
            } else e.setNewScreen(new DeathCard(((DeathAccessor) d).cinematic_spawn$cause()));
        });
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        while (OPEN.consumeClick()) if (mc.screen == null && !Film.on() && mc.player != null) mc.setScreen(new Tickets(null));
        if (!mc.isPaused()) Scenes.tick();
        if (reopen && !Film.busy() && mc.player != null) {
            reopen = false;
            if (mc.screen == null && !mc.player.isDeadOrDying()) mc.setScreen(new Tickets(null));
        }
    }
}

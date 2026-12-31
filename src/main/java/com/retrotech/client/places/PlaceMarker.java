package com.retrotech.client.places;

import com.retrotech.RetroTech;
import com.retrotech.client.os.OsDraw;
import com.retrotech.places.Place;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Отметить помещение самому: первый щелчок — угол, второй — противоположный. Потолок находится сам, Esc — отмена. */
@EventBusSubscriber(modid = RetroTech.MODID, value = Dist.CLIENT)
public final class PlaceMarker {
    private static Place place, draft;
    private static BlockPos first;
    private static Runnable done;

    public static boolean on() { return place != null; }

    /** then — что открыть, когда отметили (или передумали). */
    public static void start(Place p, Runnable then) {
        place = p;
        draft = p.copy();
        draft.dim = Minecraft.getInstance().level.dimension().location();
        first = null;
        done = then;
    }

    static void cancel() {
        place = null;
        first = null;
        done = null;
    }

    private static BlockPos aim(Minecraft mc) {
        Vec3 e = mc.player.getEyePosition(), d = mc.player.getViewVector(1);
        BlockHitResult h = mc.level.clip(new ClipContext(e, e.add(d.scale(48)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        return h.getType() == HitResult.Type.MISS ? null : h.getBlockPos().relative(h.getDirection());
    }

    private static void box(Minecraft mc, BlockPos a, BlockPos b) {
        draft.room = true;
        draft.x = Math.min(a.getX(), b.getX());
        draft.y = Math.min(a.getY(), b.getY());
        draft.z = Math.min(a.getZ(), b.getZ());
        draft.x2 = Math.max(a.getX(), b.getX());
        draft.y2 = Math.max(a.getY(), b.getY());
        draft.z2 = Math.max(a.getZ(), b.getZ());
        if (draft.y2 - draft.y < 2) draft.y2 = RoomFinder.ceiling(mc.level, draft);
    }

    static void tick(Minecraft mc) {
        if (place == null) return;
        if (ClientPlaces.get(place.id) == null || mc.player.isDeadOrDying()) {
            cancel();
            return;
        }
        BlockPos at = aim(mc);
        if (at != null) box(mc, first == null ? at : first, at);
        if (at != null || first != null) PlaceBorder.show(draft);
    }

    private static void click(Minecraft mc) {
        BlockPos at = aim(mc);
        if (at == null) return;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), first == null ? 1.3F : 1.6F, 0.25F));
        if (first == null) {
            first = at;
            return;
        }
        box(mc, first, at);
        Place p = ClientPlaces.get(place.id);
        if (p != null) {
            p.room = true;
            p.dim = draft.dim;
            p.x = draft.x;
            p.y = draft.y;
            p.z = draft.z;
            p.x2 = draft.x2;
            p.y2 = draft.y2;
            p.z2 = draft.z2;
            ClientPlaces.touch(p);
            PlaceBorder.show(p);
        }
        Runnable r = done;
        cancel();
        if (r != null) r.run();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onClick(InputEvent.InteractionKeyMappingTriggered e) {
        if (place == null || e.isPickBlock()) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        if (e.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND && !held) click(Minecraft.getInstance());
        held = true;
        heldAt = net.minecraft.Util.getMillis();
    }

    /** Зажатая кнопка щёлкает каждый такт — считаем один раз. */
    private static boolean held;
    private static long heldAt;

    @SubscribeEvent
    public static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (held && !mc.options.keyAttack.isDown() && !mc.options.keyUse.isDown() && net.minecraft.Util.getMillis() - heldAt > 120) held = false;
    }

    @SubscribeEvent
    public static void onEsc(ScreenEvent.Opening e) {
        if (place == null || !(e.getNewScreen() instanceof PauseScreen)) return;
        e.setCanceled(true);
        Runnable r = done;
        cancel();
        if (r != null) r.run();
    }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (place == null || mc.screen != null || mc.options.hideGui) return;
        GuiGraphics g = e.getGuiGraphics();
        String t = OsDraw.tr(first == null ? "os.retrotech.places.mark1" : "os.retrotech.places.mark2"), s = OsDraw.tr("os.retrotech.places.mark_esc");
        String size = draft.room ? (draft.x2 - draft.x + 1) + " × " + (draft.z2 - draft.z + 1) + " × " + (draft.y2 - draft.y + 1) : "";
        int w = Math.max(OsDraw.width(t, true), OsDraw.width(s, false) + OsDraw.width(size, true) + 14) + 22, x = g.guiWidth() / 2 - w / 2, y = g.guiHeight() - 82;
        OsDraw.rect(g, x, y + 1, w, 28, 7, 0x40000000);
        OsDraw.rect(g, x, y, w, 28, 7, 0xF5F6F6F9);
        OsDraw.text(g, t, x + 11, y + 6, 0xFF1D1D1F, true, w);
        OsDraw.text(g, s, x + 11, y + 17, 0xFF86868B, false, w);
        OsDraw.textRight(g, size, x + w - 11, y + 17, place.color | 0xFF000000, true, 90);
        OsDraw.sync(g);
    }

    private PlaceMarker() {}
}

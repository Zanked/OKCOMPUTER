package com.marshrut.client;

import com.marshrut.Marshrut;
import com.marshrut.entity.BusEntity;
import com.marshrut.ride.Rides;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** Поверх игры: киношные полосы с названием остановки, затемнение, отсчёт до отправления и подсказки записи пути. */
@EventBusSubscriber(modid = Marshrut.ID, value = Dist.CLIENT)
public final class RideHud {
    private static float bars;
    private static long last;

    /** В поездке обычные полоски и предметы не мешают; чат, список игроков и F3 остаются. */
    @SubscribeEvent
    public static void layer(RenderGuiLayerEvent.Pre e) {
        ResourceLocation id = e.getName();
        if (TaxiPhone.showing() && id.equals(VanillaGuiLayers.OVERLAY_MESSAGE)) e.setCanceled(true);     // то же самое написано в приложении, а строка вылезала бы на рамку телефона
        if (RideCam.boardLeft >= 0 && id.equals(VanillaGuiLayers.OVERLAY_MESSAGE)) e.setCanceled(true);   // «Shift, чтобы спешиться» уже есть в нашей подсказке
        if (!RideCam.active()) return;
        if (!id.equals(VanillaGuiLayers.CHAT) && !id.equals(VanillaGuiLayers.DEBUG_OVERLAY) && !id.equals(VanillaGuiLayers.TAB_LIST)) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void draw(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = e.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        long now = Util.getMillis();
        float dt = Math.min(0.1F, (now - last) / 1000F), pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        last = now;
        bars = Mth.clamp(bars + (RideCam.active() ? dt * 2.2F : -dt * 3), 0, 1);
        float black = Mth.lerp(pt, RideCam.blackO, RideCam.black);
        g.pose().pushPose();
        g.pose().translate(0, 0, 6000);                                     // выше всех слоёв игры: чат лежит на 4400
        if (bars > 0.001F) bars(g, w, h, bars * bars * (3 - 2 * bars));
        else if (RideCam.boardLeft >= 0) board(g, w, h);
        else if (RideCam.aboard != null && mc.screen == null) choose(g, w, h);
        else if (SheetClient.recording && mc.screen == null) recording(g, w);
        if (black > 0.004F) black(g, w, h, black);
        speech(g, w, h, now);
        g.pose().popPose();
    }

    private static void bars(GuiGraphics g, int w, int h, float t) {
        int bh = Math.max(22, Math.round(h * 0.105F)), top = Math.round(bh * t), c = 0xFF100E16;
        g.fill(0, 0, w, top, c);
        g.fill(0, h - top, w, h, c);
        if (t < 0.98F || !RideCam.active()) return;
        int y = h - bh / 2 - 4, x = 12;
        BusEntity b = RideCam.bus();
        x += Ui.chip(g, x, y - 2, RideCam.number, Marshrut.color(RideCam.color)) + 6;
        int third = w / 3 - 24;
        Ui.squeeze(g, RideCam.title, x, y, 0xFFFFF6E0, 0, third);
        // подсказки справа
        String skip = RideCam.of > 1 && RideCam.skip > 0 ? Ui.tr("hud.marshrut.skip.many", RideCam.skip, RideCam.of) : Ui.tr("hud.marshrut.skip");
        String view = Ui.tr(RideCam.outside() ? "hud.marshrut.film" : RideCam.seat ? "hud.marshrut.outside" : "hud.marshrut.seat");
        if (Ui.font().width(skip + "   " + view) <= third) Ui.txt(g, skip + "   " + view, w - 12, y, 0xFF9A93A6, 2, third);
        else {                                                               // крупный интерфейс: в две строки, а не с многоточием
            Ui.squeeze(g, skip, w - 12, y - 5, 0xFF9A93A6, 2, third);
            Ui.squeeze(g, view, w - 12, y + 5, 0xFF9A93A6, 2, third);
        }
        // полоска пути с автобусом
        float at = progress(b);
        int lx = w / 3 + 12, lw = w / 3 - 24;
        if (lw < 40) return;
        g.fill(lx, y + 5, lx + lw, y + 7, 0xFF3A3644);
        g.fill(lx, y + 5, lx + Math.round(lw * at), y + 7, 0xFF000000 | Marshrut.color(RideCam.color));
        g.fill(lx - 1, y + 3, lx + 2, y + 9, 0xFFFFF6E0);
        g.fill(lx + lw - 2, y + 3, lx + lw + 1, y + 9, 0xFFFFF6E0);
        Ui.car(g, lx + Math.round((lw - Ui.BUS_W) * at), y - 5, Marshrut.color(RideCam.color), 1);
    }

    private static float progress(BusEntity b) {
        if (b == null) return 0;
        double s = b.s();
        return (float) Mth.clamp(switch (RideCam.stage) {
            case Rides.S_WHOLE -> 1 - (RideCam.stop - s) / Math.max(1, wholeFrom(b));
            case Rides.S_DEPART -> 0.02 + Math.max(0, s - RideCam.stop) / 60 * 0.28;
            case Rides.S_MID -> 0.42 + s / 60 * 0.16;
            default -> 0.70 + 0.30 * (1 - Math.min(1, (RideCam.stop - s) / 56));
        }, 0, 1);
    }

    private static double whole;
    private static int wholeBus;

    /** Сколько было ехать, когда короткая поездка началась. */
    private static double wholeFrom(BusEntity b) {
        if (wholeBus != b.getId()) {
            wholeBus = b.getId();
            whole = RideCam.stop - b.s();
        }
        return whole;
    }

    private static void board(GuiGraphics g, int w, int h) {
        String a = Ui.tr("hud.marshrut.leaving", RideCam.boardLeft), b = Ui.tr(RideCam.of > 1 && RideCam.skip > 0 ? "hud.marshrut.go.many" : "hud.marshrut.go", RideCam.skip, RideCam.of);
        int pw = Math.min(w - 16, Math.max(170, Math.max(Ui.font().width(b) + 24, Ui.font().width(a) + 60))), x = (w - pw) / 2, y = h - 96;
        Ui.rr(g, x, y + 1, pw, 38, 6, 0x50000000);
        Ui.rr(g, x, y, pw, 38, 6, 0xF0FAF6EC);
        g.fill(x + 6, y, x + pw - 6, y + 2, 0xFF000000 | Marshrut.color(RideCam.color));
        int cw = Ui.chip(g, x + 10, y + 7, RideCam.number, Marshrut.color(RideCam.color));
        Ui.squeeze(g, a, x + 16 + cw, y + 9, Ui.INK, 0, pw - 26 - cw);
        Ui.squeeze(g, b, x + pw / 2, y + 24, Ui.SUB, 1, pw - 16);
    }

    /** Стоим в салоне: какое место выбрать. */
    private static void choose(GuiGraphics g, int w, int h) {
        String a = Ui.tr(RideCam.aim >= 0 ? "hud.marshrut.sit" : "hud.marshrut.choose");
        int pw = Math.min(w - 16, Ui.font().width(a) + 24), x = (w - pw) / 2, y = h - 90;
        Ui.rr(g, x, y + 1, pw, 20, 6, 0x50000000);
        Ui.rr(g, x, y, pw, 20, 6, 0xF0FAF6EC);
        g.fill(x + 6, y, x + pw - 6, y + 2, 0xFF000000 | Marshrut.color(RideCam.aboard.color()));
        Ui.squeeze(g, a, x + pw / 2, y + 7, Ui.INK, 1, pw - 14);
    }

    private static String words = "";
    private static long wordsAt;

    static void say(String s) {
        if (!s.isEmpty()) TaxiPhone.hear(s);
        words = s;
        wordsAt = Util.getMillis();
    }

    /** Что говорит водитель: облачко над нижней полосой. */
    private static void speech(GuiGraphics g, int w, int h, long now) {
        long age = now - wordsAt, life = 2600 + words.length() * 55L;
        if (words.isEmpty() || age > life) return;
        var screen = Minecraft.getInstance().screen;
        if (screen != null && screen.getClass().getName().startsWith("com.retrotech.client.phone")) return;   // открыт телефон: слова покажет приложение, внутри своего экрана
        float a = Mth.clamp(Math.min(age / 180F, (life - age) / 260F), 0, 1);
        if (a < 0.05F) return;
        int max = Math.min(230, w - 24);
        java.util.List<net.minecraft.util.FormattedCharSequence> l = Ui.font().split(net.minecraft.network.chat.FormattedText.of(words), max - 20);
        int tw = 0;
        for (var s : l) tw = Math.max(tw, Ui.font().width(s));
        int pw = tw + 20, ph = l.size() * 10 + 10, x = (w - pw) / 2, y = h - Math.max(22, Math.round(h * 0.105F)) - ph - 12 - (RideCam.active() ? 0 : 40) + Math.round((1 - a) * 5);
        if (RideCam.boardLeft >= 0) y = 14 - Math.round((1 - a) * 5);         // на посадке — сверху: внизу отсчёт, а посередине сама машина
        Ui.rr(g, x, y + 1, pw, ph, 6, Ui.alpha(0x50000000, a));
        Ui.rr(g, x, y, pw, ph, 6, Ui.alpha(0xF6FFFDF7, a));
        for (int i = 0; i < 4; i++) g.fill(x + 22 + i, y + ph + i, x + 30 - i, y + ph + i + 1, Ui.alpha(0xF6FFFDF7, a));
        g.fill(x + 4, y + 4, x + 6, y + ph - 4, Ui.alpha(0xFFF6B23C, a));
        for (int i = 0; i < l.size(); i++) g.drawString(Ui.font(), l.get(i), x + 11, y + 6 + i * 10, Ui.alpha(Ui.INK, a), false);
    }

    private static void recording(GuiGraphics g, int w) {
        String a = Ui.tr("hud.marshrut.rec", SheetClient.from, (int) SheetClient.length), b = Ui.tr("hud.marshrut.rec.how");
        int pw = Math.min(w - 16, Math.max(Ui.font().width(a) + 34, Ui.font().width(b) + 20)), x = (w - pw) / 2, y = 8;
        Ui.rr(g, x, y + 1, pw, 32, 6, 0x50000000);
        Ui.rr(g, x, y, pw, 32, 6, 0xF0FAF6EC);
        if (Util.getMillis() / 500 % 2 == 0) Ui.rr(g, x + 9, y + 7, 7, 7, 3, Ui.BAD);
        Ui.squeeze(g, a, x + 21, y + 7, Ui.INK, 0, pw - 30);
        Ui.squeeze(g, b, x + pw / 2, y + 19, Ui.SUB, 1, pw - 14);
    }

    private static void black(GuiGraphics g, int w, int h, float a) {
        g.fill(0, 0, w, h, (int) (a * 255) << 24 | 0x100E16);
        if (a < 0.35F || !RideCam.active()) return;
        float t = (a - 0.35F) / 0.65F;
        int cy = h / 2, c = Marshrut.color(RideCam.color);
        // автобус едет по ниточке дороги, под ним название
        int lw = Math.min(180, w - 40), lx = (w - lw) / 2, bx = lx + Math.round((lw - Ui.BUS_W * 2) * (Util.getMillis() % 2600 / 2600F));
        for (int x = lx; x < lx + lw; x += 10) g.fill(x, cy - 2, Math.min(lx + lw, x + 6), cy - 1, Ui.alpha(0xFF5A5466, t));
        g.pose().pushPose();
        g.pose().translate(bx, cy - 22, 0);
        g.pose().scale(2, 2, 1);
        Ui.car(g, 0, 0, c, t);
        g.pose().popPose();
        if (t < 0.1F) return;
        String s = RideCam.title;
        float k = Math.min(2F, (w - 40) / (float) Math.max(1, Ui.font().width(s)));
        g.pose().pushPose();
        g.pose().translate(w / 2F, cy + 10, 0);
        g.pose().scale(k, k, 1);
        g.drawString(Ui.font(), s, -Ui.font().width(s) / 2, 0, Ui.alpha(0xFFFFF6E0, t), false);
        g.pose().popPose();
    }

    private RideHud() {}
}

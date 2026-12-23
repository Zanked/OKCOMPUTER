package com.retrotech.client.camera;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.math.Axis;
import com.retrotech.RetroTech;
import com.retrotech.item.CameraItem;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Фотоаппарат на клиенте: подъём к глазу (по часам, плавно на любом FPS), видоискатель, зум колесом, снимок ЛКМ.
 * Снимок берётся из кадра мира сразу после его отрисовки — до руки и интерфейса, в полном разрешении окна,
 * обрезается по окошку видоискателя и пишется PNG в папку photos в фоне. Потом выезжает «полароид» с превью.
 */
public final class PhotoCam {
    private static final float RAISE_S = 0.42F, LOWER_S = 0.3F, MAX_ZOOM = 4F;
    /** Рамка видоискателя (корпус) и чёрный кант экрана, в единицах интерфейса. */
    private static final int B = 5;
    private static final SoundEvent SHUTTER = SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "camera_shutter"));
    private static final SoundEvent FOCUS = SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "camera_focus"));
    private static final ResourceLocation THUMB = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "camera/last_photo");

    private static float t, zoom = 1, zoomTarget = 1;
    private static long last, focusAt, shotAt, thumbAt;
    private static boolean aiming, focused, pending, busy, aimer, selfie;
    private static net.minecraft.client.CameraType viewBefore;
    private static InteractionHand hand = InteractionHand.MAIN_HAND;
    private static String color = "sky";
    private static int thumbW, thumbH;
    private static boolean thumbReady;
    private static String thumbCaption = "";

    // ------------------------------------------------------------------ состояние
    /** Каждый кадр, до мира: подъём/опускание, плавный зум. */
    public static void frame() {
        long now = System.nanoTime();
        float dt = last == 0 ? 0 : Math.min(0.1F, (now - last) / 1e9F);
        last = now;
        aimer = false;                                                  // на случай, если чужой мод отменил отрисовку сущности
        var mc = Minecraft.getInstance();
        Player p = mc.player;
        boolean using = p != null && p.isUsingItem() && p.getUseItem().getItem() instanceof CameraItem;
        if (using) {
            hand = p.getUsedItemHand();
            color = CameraRenderer.colorOf(p.getUseItem());
        }
        if (using && !aiming) {
            sound(SoundEvents.SPYGLASS_USE, 1.25F, 0.7F);
            zoom = zoomTarget = 1;
        }
        if (!using && aiming) {
            sound(SoundEvents.SPYGLASS_STOP_USING, 1.25F, 0.6F);
            focused = false;
            pending = false;
            if (selfie) setSelfie(false);
        }
        aiming = using;
        // фотоаппарат убрали из руки — без анимации
        if (!using && (p == null || !(p.getItemInHand(hand).getItem() instanceof CameraItem))) t = 0;
        t = using ? Math.min(1, t + dt / RAISE_S) : Math.max(0, t - dt / LOWER_S);
        if (t >= 1 && using && !focused) {
            focused = true;
            focusAt = now;
            sound(FOCUS, 1F, 0.35F);
        }
        if (!using) zoomTarget = 1;
        zoom += (zoomTarget - zoom) * Math.min(1, dt * 12);
        if (Math.abs(zoom - zoomTarget) < 0.001F) zoom = zoomTarget;
    }

    /** 0 — в руке, 1 — у глаза. */
    public static float t() {
        return t;
    }

    public static InteractionHand hand() {
        return hand;
    }

    public static String color() {
        return color;
    }

    /** Видоискатель закрыл экран — значки игры не нужны. */
    public static boolean hudHidden() {
        return t > 0.45F;
    }

    /** Множитель угла обзора: у глаза — чуть ближе, плюс зум. */
    public static double fovScale() {
        float e = ease(t);
        return 1 / (1 + e * (0.1F + (zoom - 1) * 1.1F));
    }

    /** Чувствительность мыши при зуме: поворот медленнее во столько же раз, во сколько ближе картинка. */
    public static double sensitivity(double s) {
        double k = Math.cbrt(1 / fovScale());
        return ((s * 0.6 + 0.2) / k - 0.2) / 0.6;
    }

    /** Колесо мыши у глаза — зум. true — событие съедено. */
    public static boolean scroll(double delta) {
        if (!aiming || t < 0.5F || delta == 0) return false;
        float z = Math.max(1, Math.min(MAX_ZOOM, zoomTarget * (delta > 0 ? 1.25F : 0.8F)));
        if (z > MAX_ZOOM - 0.05F) z = MAX_ZOOM;
        if (z < 1.05F) z = 1;
        if (z != zoomTarget) sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.6F + z * 0.1F, 0.12F);
        zoomTarget = z;
        return true;
    }

    /** ЛКМ: у глаза — снимок; пока поднимается — просто не даём ломать блоки. */
    public static boolean click() {
        if (!aiming) return false;
        if (t >= 0.98F && !pending && !busy && (System.nanoTime() - shotAt) / 1e9F > 0.45F) pending = true;
        return true;
    }

    /** Средняя кнопка у глаза — селфи: вид спереди, фотоаппарат развёрнут к себе. */
    public static boolean middle() {
        if (!aiming || t < 0.5F) return false;
        setSelfie(!selfie);
        sound(SoundEvents.UI_BUTTON_CLICK.value(), selfie ? 1.8F : 1.5F, 0.2F);
        return true;
    }

    private static void setSelfie(boolean on) {
        var o = Minecraft.getInstance().options;
        if (on && !selfie) {
            viewBefore = o.getCameraType();
            o.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        } else if (!on && selfie) {
            o.setCameraType(viewBefore != null ? viewBefore : net.minecraft.client.CameraType.FIRST_PERSON);
        }
        selfie = on;
    }

    public static boolean selfie() {
        return selfie;
    }

    // ------------------------------------------------------------------ третье лицо
    public static void renderingEntity(LivingEntity e) {
        aimer = e != null && e.isUsingItem() && e.getUseItem().getItem() instanceof CameraItem;
    }

    static boolean renderingAimer() {
        return aimer;
    }

    // ------------------------------------------------------------------ снимок
    /** Сразу после мира, до руки и интерфейса: если нажат затвор — забрать кадр. */
    public static void capture() {
        if (!pending) return;
        pending = false;
        var mc = Minecraft.getInstance();
        shotAt = System.nanoTime();
        sound(SHUTTER, 1F, 0.8F);
        NativeImage full;
        try {
            full = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        } catch (RuntimeException e) {
            System.err.println("[RetroTech] camera capture failed: " + e);
            return;
        }
        // окошко видоискателя в пикселях кадра
        int gw = mc.getWindow().getGuiScaledWidth(), gh = mc.getWindow().getGuiScaledHeight();
        int fw = full.getWidth(), fh = full.getHeight();
        int x0 = Math.round((B + 1) * fw / (float) gw), y0 = Math.round((B + 1) * fh / (float) gh);
        int cw = Math.max(1, fw - 2 * x0), ch = Math.max(1, fh - 2 * y0);
        File dir = Photos.photosDir();
        Photos.Meta meta = Photos.here(selfie);
        busy = true;
        Util.ioPool().execute(() -> {
            NativeImage photo = null, thumb = null;
            File file = null;
            try {
                photo = new NativeImage(NativeImage.Format.RGBA, cw, ch, false);
                for (int y = 0; y < ch; y++) for (int x = 0; x < cw; x++) photo.setPixelRGBA(x, y, full.getPixelRGBA(x0 + x, y0 + y));
                dir.mkdirs();
                file = freeName(dir);
                photo.writeToFile(file);
                thumb = downscale(photo, 256);
            } catch (Exception e) {
                System.err.println("[RetroTech] camera save failed: " + e);
                file = null;
            } finally {
                full.close();
                if (photo != null) photo.close();
            }
            File saved = file;
            NativeImage th = thumb;
            mc.execute(() -> {
                busy = false;
                if (saved != null) Photos.putMeta(saved.getName(), meta);
                if (saved == null) {
                    if (th != null) th.close();
                    mc.gui.getChat().addMessage(Component.translatable("hud.retrotech.camera.failed").withStyle(ChatFormatting.RED));
                    return;
                }
                Component link = Component.literal(saved.getName()).withStyle(ChatFormatting.UNDERLINE)
                        .withStyle(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, saved.getAbsolutePath())));
                mc.gui.getChat().addMessage(Component.translatable("hud.retrotech.camera.saved", link));
                if (th != null) {
                    mc.getTextureManager().release(THUMB);
                    mc.getTextureManager().register(THUMB, new DynamicTexture(th));
                    thumbW = th.getWidth();
                    thumbH = th.getHeight();
                    thumbReady = true;
                    thumbAt = System.nanoTime();
                    thumbCaption = new SimpleDateFormat("dd.MM  HH:mm").format(new Date());
                }
            });
        });
    }

    private static File freeName(File dir) {
        String base = "photo_" + new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss").format(new Date());
        File f = new File(dir, base + ".png");
        for (int i = 2; f.exists(); i++) f = new File(dir, base + "_" + i + ".png");
        return f;
    }

    /** Уменьшение усреднением блоков — превью без «лесенок». */
    private static NativeImage downscale(NativeImage src, int maxW) {
        int k = Math.max(1, (src.getWidth() + maxW - 1) / maxW);
        int w = Math.max(1, src.getWidth() / k), h = Math.max(1, src.getHeight() / k);
        NativeImage out = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                long c0 = 0, c1 = 0, c2 = 0;
                for (int j = 0; j < k; j++) {
                    for (int i = 0; i < k; i++) {
                        int c = src.getPixelRGBA(x * k + i, y * k + j);
                        c0 += c & 0xFF;
                        c1 += (c >> 8) & 0xFF;
                        c2 += (c >> 16) & 0xFF;
                    }
                }
                int n = k * k;
                out.setPixelRGBA(x, y, 0xFF000000 | (int) (c2 / n) << 16 | (int) (c1 / n) << 8 | (int) (c0 / n));
            }
        }
        return out;
    }

    private static int photoCount() {
        return Photos.cameraCount();
    }

    // ------------------------------------------------------------------ интерфейс
    /** Поверх всего: видоискатель (пока у глаза) и полароид с последним снимком. */
    public static void hud(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        int w = g.guiWidth(), h = g.guiHeight();
        if (t > 0.6F) viewfinder(g, mc.font, w, h, smooth((t - 0.6F) / 0.4F));
        polaroid(g, mc.font, w, h);
    }

    private static void viewfinder(GuiGraphics g, Font font, int w, int h, float a) {
        long now = System.nanoTime();
        int body = bodyColor(color);
        int ix = B + 1, iy = B + 1, iw = w - 2 * ix, ih = h - 2 * iy;
        // корпус вокруг экрана: блик сверху, тень снизу, чёрный кант с круглыми углами
        fill(g, 0, 0, w, B, body, a);
        fill(g, 0, h - B, w, B, body, a);
        fill(g, 0, B, B, h - 2 * B, body, a);
        fill(g, w - B, B, B, h - 2 * B, body, a);
        fill(g, 1, 0, w - 2, 1, mix(body, 0xFFFFFFFF, 0.35F), a);
        fill(g, 1, h - 1, w - 2, 1, mix(body, 0xFF000000, 0.25F), a);
        int edge = 0xFF24282E;
        fill(g, B, B, w - 2 * B, 1, edge, a);
        fill(g, B, h - B - 1, w - 2 * B, 1, edge, a);
        fill(g, B, B, 1, h - 2 * B, edge, a);
        fill(g, w - B - 1, B, 1, h - 2 * B, edge, a);
        for (int i = 0; i < 3; i++) {                                    // скругление ступеньками 3-2-1, залитое кантом
            int len = 3 - i;
            fill(g, ix, iy + i, len, 1, edge, a);
            fill(g, ix + iw - len, iy + i, len, 1, edge, a);
            fill(g, ix, iy + ih - 1 - i, len, 1, edge, a);
            fill(g, ix + iw - len, iy + ih - 1 - i, len, 1, edge, a);
        }
        // корпус: рифление-пиксели по краю, винтики в углах, огонёк затвора
        int hi = mix(body, 0xFFFFFFFF, 0.5F), lo = mix(body, 0xFF000000, 0.18F);
        for (int x = 8; x < w - 8; x += 4) {
            fill(g, x, 2, 1, 1, lo, a);
            fill(g, x + 2, h - 3, 1, 1, lo, a);
        }
        for (int y = 8; y < h - 8; y += 4) {
            fill(g, 2, y, 1, 1, lo, a);
            fill(g, w - 3, y + 2, 1, 1, lo, a);
        }
        for (int k = 0; k < 4; k++) {
            int sx = k % 2 == 0 ? 1 : w - 4, sy = k < 2 ? 1 : h - 4;
            fill(g, sx, sy, 3, 3, 0xFF24282E, a);
            fill(g, sx, sy, 1, 1, hi, a);
            fill(g, sx + 1, sy + 1, 1, 1, 0xFF8A93A0, a);
        }
        // виньетка: тёмные ступенчатые уголки, как у плёночного объектива
        for (int i = 0; i < 3; i++) {
            int len = 16 - i * 5;
            for (int r = 0; r < len; r++) {
                int run = Math.max(0, len - r - (r * r) / (len + 2));
                if (run <= 0) continue;
                fill(g, ix, iy + r, run, 1, 0x1E000000, a);
                fill(g, ix + iw - run, iy + r, run, 1, 0x1E000000, a);
                fill(g, ix, iy + ih - 1 - r, run, 1, 0x1E000000, a);
                fill(g, ix + iw - run, iy + ih - 1 - r, run, 1, 0x1E000000, a);
            }
        }
        // сетка третей — еле заметно
        int grid = 0x2EFFFFFF;
        fill(g, ix + iw / 3, iy, 1, ih, grid, a);
        fill(g, ix + 2 * iw / 3, iy, 1, ih, grid, a);
        fill(g, ix, iy + ih / 3, iw, 1, grid, a);
        fill(g, ix, iy + 2 * ih / 3, iw, 1, grid, a);
        // лисичка сверху по центру — как на корпусе
        fox(g, w / 2 - 5, iy + 4, a);
        // рамка фокуса: сжимается и мигает мятным, когда навелась
        float f = focused ? Math.min(1, (now - focusAt) / 1e9F / 0.18F) : 0;
        float sinceFocus = focused ? (now - focusAt) / 1e9F : 9;
        boolean mint = focused && (sinceFocus > 0.36F || ((int) (sinceFocus / 0.09F)) % 2 == 0);
        int fw = Math.round(lerp(smooth(f), 40, 28)), fh = Math.round(fw * 0.7F);
        int fx = w / 2 - fw / 2, fy = h / 2 - fh / 2, fc = mint ? 0xFF8CF0B4 : 0xFFFFFFFF;
        corner(g, fx, fy, 5, 4, 1, 1, fc, a);
        corner(g, fx + fw - 1, fy, 5, 4, -1, 1, fc, a);
        corner(g, fx, fy + fh - 1, 5, 4, 1, -1, fc, a);
        corner(g, fx + fw - 1, fy + fh - 1, 5, 4, -1, -1, fc, a);
        fill(g, w / 2, h / 2, 1, 1, fc, a);
        if (focused) {                                                   // «AF» над рамкой и пиксельная волна при наведении
            String af = sinceFocus > 0.4F ? "AF  OK" : "AF";
            text(g, font, af, w / 2 - font.width(af) / 2, fy - 11, mint ? 0xFF8CF0B4 : 0xFFFFFFFF, a);
            if (sinceFocus < 0.45F) {
                int rr = Math.round(sinceFocus / 0.45F * 14);
                int ra = Math.round((1 - sinceFocus / 0.45F) * 120);
                int wc = (ra << 24) | 0x8CF0B4;
                fill(g, w / 2 - fw / 2 - rr, h / 2 - fh / 2 - rr, fw + 2 * rr, 1, wc, a);
                fill(g, w / 2 - fw / 2 - rr, h / 2 + fh / 2 + rr, fw + 2 * rr, 1, wc, a);
                fill(g, w / 2 - fw / 2 - rr, h / 2 - fh / 2 - rr, 1, fh + 2 * rr, wc, a);
                fill(g, w / 2 + fw / 2 + rr, h / 2 - fh / 2 - rr, 1, fh + 2 * rr + 1, wc, a);
            }
        }
        exposure(g, font, ix, iy, iw, ih, a);
        // сверху: значок фотоаппарата и число снимков, справа — батарейка
        int ty = iy + 5;
        String cnt = String.valueOf(photoCount());
        chip(g, ix + 4, ty - 3, 22 + font.width(cnt), 14, a);
        cameraIcon(g, ix + 8, ty + 1, a);
        text(g, font, cnt, ix + 20, ty, 0xFFFFFFFF, a);
        chip(g, ix + iw - 25, ty - 3, 21, 14, a);
        battery(g, ix + iw - 21, ty + 1, a);
        boolean blink = ((int) (now / 500_000_000L)) % 2 == 0;           // огонёк: красный — ждёт, мятный — навелась
        fill(g, ix + 4 + 22 + font.width(cnt) + 4, ty + 1, 3, 3, focused ? 0xFF8CF0B4 : blink ? 0xFFFF5A5A : 0xFF7A2E2E, a);
        if (selfie) {                                                    // значок «Селфи» под лисичкой
            String sl = Component.translatable("hud.retrotech.camera.selfie").getString();
            int sw0 = font.width(sl) + 8, sx = w / 2 - sw0 / 2, sy = iy + 15;
            fill(g, sx + 1, sy, sw0 - 2, 11, 0xF2F29A3F, a);
            fill(g, sx, sy + 1, sw0, 9, 0xF2F29A3F, a);
            fill(g, sx + 1, sy, sw0 - 2, 1, 0xFFFFC27A, a);
            text(g, font, sl, sx + 4, sy + 2, 0xFFFFFFFF, a);
        }
        // снизу: шкала зума и подсказка
        int by = iy + ih - 13;
        int segs = 8, sw = 4, bw = segs * (sw + 1) - 1, bx = w / 2 - bw / 2;
        float zf = (zoom - 1) / (MAX_ZOOM - 1);
        String zs = String.format(java.util.Locale.ROOT, "×%.1f", zoom);
        chip(g, bx - 4, by - 4, bw + 12 + font.width(zs), 12, a);
        for (int i = 0; i < segs; i++) {
            boolean on = i <= Math.round(zf * (segs - 1));
            fill(g, bx + i * (sw + 1), by, sw, 3, on ? 0xFF8CF0B4 : 0x59FFFFFF, a);
            if (on) fill(g, bx + i * (sw + 1), by, sw, 1, 0xFFD6FFE6, a);
            if (i % 2 == 0) fill(g, bx + i * (sw + 1), by + 4, 1, 1, 0x99FFFFFF, a);
        }
        text(g, font, zs, bx + bw + 5, by - 3, 0xFFFFFFFF, a);
        // подсказки: сколько влезает слева от шкалы
        int room = bx - (ix + 6) - 8;
        String hint = "";
        for (String k : new String[] {"shoot", "zoom", "selfie_hint"}) {
            String part = Component.translatable("hud.retrotech.camera." + k).getString();
            String next = hint.isEmpty() ? part : hint + "  ·  " + part;
            if (font.width(next) > room) break;
            hint = next;
        }
        if (!hint.isEmpty()) {
            chip(g, ix + 4, by - 4, font.width(hint) + 8, 12, a);
            text(g, font, hint, ix + 8, by - 3, 0xDDFFFFFF, a);
        }
        // затвор: шторки сходятся и расходятся, лёгкая вспышка
        float since = (now - shotAt) / 1e9F;
        if (shotAt != 0 && since < 0.3F) {
            float k = since < 0.06F ? since / 0.06F : Math.max(0, 1 - (since - 0.06F) / 0.1F);
            int bar = Math.round(ih / 2F * k);
            if (bar > 0) {
                fill(g, ix, iy, iw, bar, 0xFF15161A, 1);
                fill(g, ix, iy + ih - bar, iw, bar, 0xFF15161A, 1);
            }
            fill(g, ix, iy, iw, ih, 0xFFFFFFFF, (1 - since / 0.3F) * 0.3F);
        }
    }

    /** Подпись экспозиции по свету вокруг (ISO и выдержка) и вертикальный «уровень» по наклону камеры. */
    private static void exposure(GuiGraphics g, Font font, int ix, int iy, int iw, int ih, float a) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        int light = Math.max(mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, mc.player.blockPosition()) - mc.level.getSkyDarken(),
                mc.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, mc.player.blockPosition()));
        light = Math.max(0, Math.min(15, light));
        int iso = 100 + (15 - light) * 100;
        int[] speeds = {30, 60, 125, 250, 500, 1000};
        int sp = speeds[Math.min(5, light * 6 / 16)];
        String info = "ISO " + iso + "  1/" + sp;
        int cw = font.width(info) + 8, cx = ix + iw - cw - 4, cy = iy + 21;
        chip(g, cx, cy, cw, 12, a);
        text(g, font, info, cx + 4, cy + 2, 0xFFFFFFFF, a);
        // уровень: шкала слева, метка ходит по наклону взгляда (±45°)
        float pitch = Math.max(-45F, Math.min(45F, mc.player.getXRot()));
        int lx = ix + 6, mid = iy + ih / 2, half = Math.min(36, ih / 3);
        chip(g, lx - 3, mid - half - 3, 12, half * 2 + 7, a);
        for (int i = -4; i <= 4; i++) fill(g, lx + (i == 0 ? 0 : 1), mid + i * half / 4, i == 0 ? 6 : 3, 1, i == 0 ? 0xFFFFFFFF : 0x99FFFFFF, a);
        int my = mid + Math.round(pitch / 45F * half);
        boolean flat = Math.abs(pitch) < 3;
        int mc2 = flat ? 0xFF8CF0B4 : 0xFFF29A3F;
        fill(g, lx + 6, my - 1, 3, 3, mc2, a);
        fill(g, lx + 8, my, 1, 1, mc2, a);
    }

    private static void polaroid(GuiGraphics g, Font font, int w, int h) {
        if (!thumbReady) return;
        float s = (System.nanoTime() - thumbAt) / 1e9F;
        if (s > 4.4F) return;
        int pw = Math.max(48, Math.min(110, Math.round(w * 0.26F))), ph = Math.round(pw * thumbH / (float) thumbW);
        int m = 4, bot = 14, cw = pw + 2 * m, chh = ph + m + bot;
        // появление в центре → полёт в правый нижний угол → уезжает вправо
        float cx, cy, sc, rot;
        float endX = w - cw * 0.55F / 2 - 10, endY = h - chh * 0.55F / 2 - 10;
        if (s < 0.3F) {
            float e = backOut(s / 0.3F);
            cx = w / 2F;
            cy = h / 2F;
            sc = 0.6F + 0.4F * e;
            rot = 0;
        } else if (s < 0.75F) {
            cx = w / 2F;
            cy = h / 2F;
            sc = 1;
            rot = 0;
        } else if (s < 1.2F) {
            float e = smooth((s - 0.75F) / 0.45F);
            cx = lerp(e, w / 2F, endX);
            cy = lerp(e, h / 2F, endY);
            sc = lerp(e, 1, 0.55F);
            rot = 0;
        } else {
            float e = s < 3.8F ? 0 : smooth((s - 3.8F) / 0.6F);
            cx = endX + e * (cw + 20);
            cy = endY;
            sc = 0.55F;
            rot = 0;
        }
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, 400);
        pose.mulPose(Axis.ZP.rotationDegrees(rot));
        pose.scale(sc, sc, 1);
        int x = -cw / 2, y = -chh / 2;
        g.fill(x + 2, y + 2, x + cw + 2, y + chh + 2, 0x55000000);
        g.fill(x, y, x + cw, y + chh, 0xFF24282E);                       // тёмный пиксельный кант
        g.fill(x + 1, y + 1, x + cw - 1, y + chh - 1, 0xFFFFFDF7);
        g.fill(x + cw / 2 - 7, y - 3, x + cw / 2 + 7, y + 3, 0xCCF2C94C);   // кусочек скотча
        g.fill(x + cw / 2 - 7, y - 3, x + cw / 2 + 7, y - 2, 0xCCFFE8A0);
        g.fill(x + m - 1, y + m - 1, x + m + pw + 1, y + m + ph + 1, 0xFFE6E0D6);
        g.blit(THUMB, x + m, y + m, pw, ph, 0, 0, thumbW, thumbH, thumbW, thumbH);
        if (font.width(thumbCaption) <= pw) g.drawString(font, thumbCaption, x + m + 1, y + m + ph + 3, 0xFF9A8FAF, false);
        // проявка: первые полсекунды снимок светлеет из белого
        if (s < 0.6F) g.fill(x + m, y + m, x + m + pw, y + m + ph, argb(0xFFFFFDF7, 1 - s / 0.6F));
        pose.popPose();
    }

    private static final String[] FOX = {
            "O.........O",
            "OO.......OO",
            "OOOOOOOOOOO",
            "OOKOOOOOKOO",
            "OWWWOOOWWWO",
            ".WWWWKWWWW.",
            "..WWWWWWW.."};

    private static void fox(GuiGraphics g, int x, int y, float a) {
        for (int pass = 0; pass < 2; pass++) {
            for (int r = 0; r < FOX.length; r++) {
                for (int c = 0; c < FOX[r].length(); c++) {
                    char ch = FOX[r].charAt(c);
                    if (ch == '.') continue;
                    if (pass == 0) fill(g, x + c + 1, y + r + 1, 1, 1, 0x55000000, a);
                    else fill(g, x + c, y + r, 1, 1, ch == 'O' ? 0xFFF29A3F : ch == 'W' ? 0xFFFFFFFF : 0xFF24282E, a);
                }
            }
        }
    }

    /** Тёмная плашка под значки видоискателя: пиксельные срезанные углы и светлая верхняя грань. */
    private static void chip(GuiGraphics g, int x, int y, int w, int h, float a) {
        fill(g, x + 1, y + 1, w, h, 0x44000000, a);
        fill(g, x + 1, y, w - 2, h, 0xB3171A20, a);
        fill(g, x, y + 1, w, h - 2, 0xB3171A20, a);
        fill(g, x + 1, y, w - 2, 1, 0x33FFFFFF, a);
    }

    private static void cameraIcon(GuiGraphics g, int x, int y, float a) {
        fill(g, x + 1, y + 1, 10, 7, 0x66000000, a);
        fill(g, x, y + 1, 10, 6, 0xFFFFFFFF, a);
        fill(g, x + 2, y, 3, 1, 0xFFFFFFFF, a);
        fill(g, x + 3, y + 2, 4, 4, 0xFF24282E, a);
        fill(g, x + 4, y + 3, 2, 2, 0xFFFFFFFF, a);
    }

    private static void battery(GuiGraphics g, int x, int y, float a) {
        fill(g, x + 1, y + 1, 13, 7, 0x66000000, a);
        fill(g, x, y, 12, 7, 0xFFFFFFFF, a);
        fill(g, x + 12, y + 2, 1, 3, 0xFFFFFFFF, a);
        fill(g, x + 1, y + 1, 10, 5, 0xFF24282E, a);
        for (int i = 0; i < 3; i++) fill(g, x + 2 + i * 3, y + 2, 2, 3, 0xFF8CF0B4, a);
    }

    /** Уголок: точка (x, y), лучи длиной lx и ly в стороны dx, dy, с тенью. */
    private static void corner(GuiGraphics g, int x, int y, int lx, int ly, int dx, int dy, int c, float a) {
        int hx = dx > 0 ? x : x - lx + 1, vy = dy > 0 ? y : y - ly + 1;
        fill(g, hx + 1, y + 1, lx, 1, 0x66000000, a);
        fill(g, x + 1, vy + 1, 1, ly, 0x66000000, a);
        fill(g, hx, y, lx, 1, c, a);
        fill(g, x, vy, 1, ly, c, a);
    }

    private static void text(GuiGraphics g, Font font, String s, int x, int y, int c, float a) {
        if (a < 0.05F) return;
        g.drawString(font, s, x + 1, y + 1, argb(0x66000000, a), false);
        g.drawString(font, s, x, y, argb(c, a), false);
    }

    private static void fill(GuiGraphics g, int x, int y, int w, int h, int c, float a) {
        int col = argb(c, a);
        if ((col >>> 24) == 0 || w <= 0 || h <= 0) return;
        g.fill(x, y, x + w, y + h, col);
    }

    private static int argb(int c, float a) {
        int al = Math.round(((c >>> 24) & 0xFF) * Math.max(0, Math.min(1, a)));
        return (al << 24) | (c & 0xFFFFFF);
    }

    static int bodyColor(String c) {
        return switch (c) {
            case "sakura" -> 0xFFE59BB5;
            case "honey" -> 0xFFE8C66E;
            case "cream" -> 0xFFE9DFCF;
            case "mint" -> 0xFF86D0BC;
            default -> 0xFF5FB8DC;
        };
    }

    private static int mix(int a, int b, float k) {
        int r = Math.round(((a >> 16) & 0xFF) * (1 - k) + ((b >> 16) & 0xFF) * k);
        int gg = Math.round(((a >> 8) & 0xFF) * (1 - k) + ((b >> 8) & 0xFF) * k);
        int bb = Math.round((a & 0xFF) * (1 - k) + (b & 0xFF) * k);
        return 0xFF000000 | r << 16 | gg << 8 | bb;
    }

    private static void sound(SoundEvent s, float pitch, float vol) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, vol));
    }

    static float ease(float x) {
        return x * x * (3 - 2 * x);
    }

    private static float smooth(float x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    private static float backOut(float x) {
        float c = 1.70158F, u = x - 1;
        return 1 + (c + 1) * u * u * u + c * u * u;
    }

    private static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }

    /** Свой предмет в руке игрока (нужной руки)? */
    public static boolean holding(Player p) {
        ItemStack s = p.getItemInHand(hand);
        return s.getItem() instanceof CameraItem;
    }

    private PhotoCam() {}
}

package com.retrotech.client.camera;

import com.mojang.blaze3d.platform.NativeImage;
import com.retrotech.RetroTech;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.WeatherModel;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.item.CameraItem;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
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
 * обрезается по окошку видоискателя и пишется PNG в папку photos в фоне. Готовый снимок улетает в угол экрана камеры.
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
        var guest = com.retrotech.api.OsGuests.photo();
        java.util.function.Consumer<NativeImage> extra = null;
        try {
            if (guest != null) extra = guest.paint(x0, y0, fw, fh, selfie);
        } catch (RuntimeException e) {                                    // без поправки снимок всё равно сохранится
            System.err.println("[RetroTech] camera guest failed: " + e);
        }
        final java.util.function.Consumer<NativeImage> paint = extra;
        File dir = Photos.photosDir();
        Photos.Meta meta = Photos.here(selfie);
        busy = true;
        Util.ioPool().execute(() -> {
            NativeImage photo = null, thumb = null;
            File file = null;
            try {
                photo = new NativeImage(NativeImage.Format.RGBA, cw, ch, false);
                for (int y = 0; y < ch; y++) for (int x = 0; x < cw; x++) photo.setPixelRGBA(x, y, full.getPixelRGBA(x0 + x, y0 + y));
                if (paint != null) paint.accept(photo);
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
    private static final int GOLD = 0xFFFFD60A, GLASS = 0x73101014;

    /** Поверх всего: видоискатель (пока у глаза) и плашка «Фото сохранено», если фотоаппарат уже опущен. */
    public static void hud(GuiGraphics g) {
        int w = g.guiWidth(), h = g.guiHeight();
        try {
            if (t > 0.6F) {
                OsDraw.fade = smooth((t - 0.6F) / 0.4F);
                viewfinder(g, w, h);
            } else saved(g, w);
            OsDraw.sync(g);
        } finally {
            OsDraw.fade = 1;
        }
    }

    /** Экран как у камеры телефона: чёрная рамка с прямыми углами, сверху строка состояния, снизу зум, снимок и селфи. */
    private static void viewfinder(GuiGraphics g, int w, int h) {
        long now = System.nanoTime();
        var mc = Minecraft.getInstance();
        int body = bodyColor(color), in = B + 1, iw = w - 2 * in, ih = h - 2 * in;
        frame(g, 0, 0, w, h, 3, body);
        frame(g, 3, 3, w - 6, h - 6, in - 3, 0xFF101014);
        // сетка третей — еле заметно
        int grid = 0x26FFFFFF;
        OsDraw.fill(g, in + iw / 3, in, 1, ih, grid);
        OsDraw.fill(g, in + 2 * iw / 3, in, 1, ih, grid);
        OsDraw.fill(g, in, in + ih / 3, iw, 1, grid);
        OsDraw.fill(g, in, in + 2 * ih / 3, iw, 1, grid);

        // строка состояния: огонёк, часы мира и свет; справа — сколько снимков и батарея
        int ty = in + 5;
        String clock = mc.level != null ? WeatherModel.clockAt(mc.level.getDayTime()) : "", light = exposure();
        int cw = OsDraw.width(clock, true), lw = OsDraw.width(light, false);
        OsDraw.pill(g, in + 5, ty, cw + lw + 28, 14, GLASS);
        OsDraw.disc(g, in + 10, ty + 5, 5, focused ? 0xFF34C759 : 0xFFFF453A);
        OsDraw.text(g, clock, in + 18, ty + 4, 0xFFFFFFFF, true, 80);
        OsDraw.text(g, light, in + 23 + cw, ty + 4, 0xB3FFFFFF, false, 120);
        String cnt = String.valueOf(photoCount());
        int nw = OsDraw.width(cnt, true), rw = nw + 43, rx = in + iw - 5 - rw;
        OsDraw.pill(g, rx, ty, rw, 14, GLASS);
        OsDraw.glyph(g, OsAtlas.G_IMAGE, rx + 6, ty + 4, 0xFFFFFFFF);
        OsDraw.text(g, cnt, rx + 18, ty + 4, 0xFFFFFFFF, true, 60);
        int bx = rx + rw - 20;
        OsDraw.outline(g, bx, ty + 4, 13, 6, 2, 0xCCFFFFFF);
        OsDraw.fill(g, bx + 13, ty + 6, 1, 2, 0xCCFFFFFF);
        OsDraw.fill(g, bx + 2, ty + 6, 9, 2, 0xFFFFFFFF);
        if (selfie) {
            String sl = OsDraw.tr("hud.retrotech.camera.selfie");
            int sw = OsDraw.width(sl, true) + 14;
            OsDraw.pill(g, w / 2 - sw / 2, ty, sw, 14, GOLD);
            OsDraw.textCentered(g, sl, w / 2, ty + 4, 0xFF1D1D1F, true, sw);
        }

        // фокус: жёлтый квадрат сжимается, потом становится тише
        float since = focused ? (now - focusAt) / 1e9F : 9, f = focused ? smooth(since / 0.2F) : 0;
        int d = Math.round(lerp(f, 52, 36)), fx = w / 2 - d / 2, fy = h / 2 - d / 2;
        int fc = !focused ? 0x99FFFFFF : since < 0.5F && (int) (since / 0.1F) % 2 == 1 ? 0x99FFD60A : since < 1.5F ? GOLD : 0x99FFD60A;
        frame(g, fx, fy, d, d, 1, fc);
        OsDraw.fill(g, w / 2 - 1, fy + 1, 1, 3, fc);
        OsDraw.fill(g, w / 2 - 1, fy + d - 4, 1, 3, fc);
        OsDraw.fill(g, fx + 1, h / 2 - 1, 3, 1, fc);
        OsDraw.fill(g, fx + d - 4, h / 2 - 1, 3, 1, fc);

        // низ: последний снимок, кнопка снимка, селфи; над ними — зум
        int s = 30, cy = in + ih - 10 - s / 2, cx = w / 2;
        float press = shotAt == 0 ? 0 : Math.max(0, 1 - (now - shotAt) / 1e9F / 0.25F);
        OsDraw.disc(g, cx - s / 2, cy - s / 2, s, 0xFFFFFFFF);
        OsDraw.disc(g, cx - s / 2 + 2, cy - s / 2 + 2, s - 4, 0xFF101014);
        int k = s - 8 - 2 * Math.round(press * 3);
        OsDraw.disc(g, cx - k / 2, cy - k / 2, k, busy ? 0xFFC7C7CC : 0xFFFFFFFF);
        int side = 22, lx = cx - 62 - side / 2, qx = cx + 62 - side / 2, sy = cy - side / 2;
        OsDraw.rect(g, lx, sy, side, side, 4, GLASS);
        float age = (now - thumbAt) / 1e9F;
        if (thumbReady && age > FLY) photo(g, lx + 1, sy + 1, side - 2, side - 2);
        else OsDraw.glyphCentered(g, OsAtlas.G_IMAGE, lx + side / 2, cy, 0x99FFFFFF);
        OsDraw.disc(g, qx, sy, side, selfie ? 0xFFFFFFFF : GLASS);
        OsDraw.glyphCentered(g, OsAtlas.G_REPEAT, qx + side / 2, cy, selfie ? 0xFF1D1D1F : 0xFFFFFFFF);
        String zs = zoom >= MAX_ZOOM ? "4×" : zoom <= 1.001F ? "1×" : String.format(java.util.Locale.ROOT, "%.1f×", zoom);
        int zw = 76, zx = cx - zw / 2, zy = cy - s / 2 - 22;
        OsDraw.pill(g, zx, zy, zw, 15, GLASS);
        int track = zw - 40;
        OsDraw.fill(g, zx + 8, zy + 7, track, 1, 0x66FFFFFF);
        int at = Math.round(track * (zoom - 1) / (MAX_ZOOM - 1));
        OsDraw.fill(g, zx + 8, zy + 7, at, 1, GOLD);
        OsDraw.disc(g, zx + 5 + at, zy + 4, 7, GOLD);
        OsDraw.textCentered(g, zs, zx + zw - 15, zy + 4, GOLD, true, 28);

        // подсказки — столбиком в углу, если не задевают кнопки
        String[] keys = {"shoot", "zoom", "selfie_hint"};
        int hw = 0;
        for (String n : keys) hw = Math.max(hw, OsDraw.width(OsDraw.tr("hud.retrotech.camera." + n), false));
        if (in + 5 + hw + 14 < lx - 6) {
            int hh = 3 * 11 + 5, hy = in + ih - 5 - hh;
            OsDraw.rect(g, in + 5, hy, hw + 14, hh, 5, GLASS);
            for (int i = 0; i < 3; i++) OsDraw.text(g, OsDraw.tr("hud.retrotech.camera." + keys[i]), in + 12, hy + 5 + i * 11, 0xD9FFFFFF);
        }

        // затвор: экран на миг темнеет; снимок уменьшается и улетает на своё место в углу
        float shot = (now - shotAt) / 1e9F;
        if (shotAt != 0 && shot < 0.16F) OsDraw.fill(g, in, in, iw, ih, (int) (0xE6 * (1 - shot / 0.16F)) << 24);
        if (thumbReady && age < FLY) {
            float e = smooth(age / FLY);
            int pw = Math.round(lerp(e, iw * 0.5F, side - 2)), ph = Math.round(lerp(e, iw * 0.5F * thumbH / thumbW, side - 2));
            int px = Math.round(lerp(e, cx, lx + side / 2F)) - pw / 2, py = Math.round(lerp(e, h / 2F, cy)) - ph / 2;
            OsDraw.rect(g, px - 1, py - 1, pw + 2, ph + 2, 2, 0xFFFFFFFF);
            photo(g, px, py, pw, ph);
        }
    }

    private static final float FLY = 0.55F;

    /** Рамка с прямыми углами. */
    private static void frame(GuiGraphics g, int x, int y, int w, int h, int d, int c) {
        OsDraw.fill(g, x, y, w, d, c);
        OsDraw.fill(g, x, y + h - d, w, d, c);
        OsDraw.fill(g, x, y + d, d, h - 2 * d, c);
        OsDraw.fill(g, x + w - d, y + d, d, h - 2 * d, c);
    }

    /** Последний снимок: заполняет место целиком, лишнее по краям обрезано. */
    private static void photo(GuiGraphics g, int x, int y, int w, int h) {
        int uw = Math.min(thumbW, Math.max(1, Math.round(thumbH * w / (float) h))), vh = Math.min(thumbH, Math.max(1, Math.round(thumbW * h / (float) w)));
        OsDraw.blit(g, THUMB, x, y, w, h, (thumbW - uw) / 2, (thumbH - vh) / 2, uw, vh, thumbW, thumbH);
    }

    private static int seenLight = -1;
    private static String exposure = "";

    /** «ISO 400  1/125» по свету вокруг. */
    private static String exposure() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return "";
        var at = mc.player.blockPosition();
        int light = Math.max(0, Math.min(15, Math.max(mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, at) - mc.level.getSkyDarken(),
                mc.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, at))));
        if (light != seenLight) {
            seenLight = light;
            exposure = "ISO " + (100 + (15 - light) * 100) + "  1/" + new int[] {30, 60, 125, 250, 500, 1000}[Math.min(5, light * 6 / 16)];
        }
        return exposure;
    }

    /** Фотоаппарат опустили: уведомление, как на компьютере и в телефоне. */
    private static void saved(GuiGraphics g, int w) {
        float s = (System.nanoTime() - thumbAt) / 1e9F;
        if (!thumbReady || s > 4) return;
        float in = Math.min(smooth(s / 0.3F), 1 - smooth((s - 3.6F) / 0.4F));
        String a = OsDraw.tr("hud.retrotech.camera.done");
        int bw = Math.max(OsDraw.width(a, true), OsDraw.width(thumbCaption, false)) + 46, x = w - Math.round((bw + 6) * in), y = 6;
        OsDraw.rect(g, x, y + 1, bw, 30, 7, 0x40000000);
        OsDraw.rect(g, x, y, bw, 30, 7, 0xF5F6F6F9);
        photo(g, x + 5, y + 4, 30, 22);
        OsDraw.text(g, a, x + 40, y + 6, 0xFF1D1D1F, true, bw);
        OsDraw.text(g, thumbCaption, x + 40, y + 17, 0xFF6E6E73, false, bw);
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

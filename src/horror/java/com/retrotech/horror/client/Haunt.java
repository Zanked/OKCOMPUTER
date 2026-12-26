package com.retrotech.horror.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.retrotech.api.OsGuests;
import com.retrotech.client.chat.ClientChat;
import com.retrotech.client.apps.ClientApps;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.phone.PhoneScreen;
import com.retrotech.horror.HorrorMod;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LightLayer;
import org.lwjgl.opengl.GL11;

/**
 * Режиссёр: решает, когда случится следующая странность. Только после первого запуска игры с диска, редко, в темноте и
 * никогда две подряд. Всё происходит на клиенте; файлы, деньги и мир не трогаются.
 */
final class Haunt implements OsGuests.Overlay {
    private static final int[] EVERY = {0, 24000, 13000, 7000};
    private static final ResourceLocation HIM = HorrorMod.id("textures/gui/him.png"), FACE = HorrorMod.id("textures/gui/noface.png"), OWN = HorrorMod.id("dynamic/noface");

    final Stranger stranger = new Stranger();
    final Letters letters = new Letters();
    final Ringer ringer = new Ringer();
    final Figure figure = new Figure(stranger);
    private final Random rnd = new Random();
    private boolean joined;
    private int faceIn, saveIn;
    /** Помехи: через сколько тиков начнутся (−1 — не ждём) и до какого времени идут. */
    private int hissIn = -1;
    private long hissFrom, hissTo;

    void plug() {
        OsGuests.chatter(stranger);
        OsGuests.mail(letters);
        OsGuests.photo(figure);
        OsGuests.overlay(this);
        OsGuests.face(Stranger.ID, FACE);
    }

    void tick() {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            if (joined) {
                joined = false;
                stranger.reset();
                Tale.forget();
                hissIn = -1;
                hissTo = 0;
            }
            return;
        }
        if (!joined) {
            if (!ClientChat.synced()) return;
            joined = true;
            faceIn = 60;
            Tale.get();
            ClientChat.guestChanged(Tale.get().unread);
            ClientApps.guestMail(null);
        }
        if (mc.isPaused()) return;
        if (faceIn > 0 && --faceIn == 0) face();
        stranger.tick();
        ringer.tick();
        Tale t = Tale.get();
        boolean os = mc.screen instanceof OsScreen s && !s.programRunning(), phone = mc.screen instanceof PhoneScreen;
        if (hissIn >= 0 && (os || phone) && hissIn-- == 0) hiss(550 + rnd.nextInt(700));
        if (!t.awake() || mc.player.isDeadOrDying() || mc.screen instanceof OsScreen s && s.programRunning()) return;
        t.wait--;
        if (++saveIn >= 1200) {
            saveIn = 0;
            t.save();
        }
        if (t.wait > 0 || !dark() && t.wait > -9000) return;           // днём и на свету — ждём темноты, но не вечно
        if (event(t, os || phone)) {
            int e = EVERY[t.haunt];
            t.wait = (int) (e * (0.65F + rnd.nextFloat() * 0.7F));
        } else t.wait = 600;
        t.save();
    }

    private static boolean dark() {
        var mc = Minecraft.getInstance();
        long time = Math.floorMod(mc.level.getDayTime(), 24000L);
        var at = mc.player.blockPosition();
        return time > 12800 && time < 23400 || mc.level.getBrightness(LightLayer.SKY, at) < 3;
    }

    /** Одно из того, чего давно не было. */
    private boolean event(Tale t, boolean watching) {
        String[] all = {"chat", "mail", "call", "hiss"};
        for (int i = all.length - 1; i > 0; i--) {
            int k = rnd.nextInt(i + 1);
            String s = all[i];
            all[i] = all[k];
            all[k] = s;
        }
        for (int again = 0; again < 2; again++) for (String s : all) {
            if (s.equals(t.before) == (again == 0)) continue;
            if (!happen(s)) continue;
            t.before = s;
            return true;
        }
        return false;
    }

    boolean happen(String what) {
        switch (what) {
            case "chat":
                return stranger.speak();
            case "mail":
                return letters.send();
            case "call":
                return Minecraft.getInstance().screen == null && ringer.start();
            default:
                if (hissIn >= 0) return false;
                hissIn = 60 + rnd.nextInt(200);                            // начнутся, когда будут смотреть на экран
                return true;
        }
    }

    void hiss(int ms) {
        hissIn = -1;
        hissFrom = System.nanoTime();
        hissTo = hissFrom + ms * 1_000_000L;
        Sounds.play("burst", 0.4F * Sounds.loudness(), 0.95F);
    }

    @Override
    public void draw(GuiGraphics g, int w, int h, boolean phone) {
        long now = System.nanoTime();
        if (now >= hissTo) return;
        float k = (now - hissFrom) / (float) (hissTo - hissFrom), a = k < 0.12F ? k / 0.12F : 1 - (k - 0.12F) / 0.88F;
        // на мгновение за помехами видно, что там кто-то стоит
        if (k > 0.10F && k < 0.26F && Tale.get().run >= 2) {
            OsDraw.rawFill(g, 0, 0, w, h, 0xC0060708);
            int s = Math.min(w, h);
            OsDraw.tint(1, 1, 1, 0.85F);
            OsDraw.image(g, HIM, (w - s) / 2, h - s, s, s);
            OsDraw.untint();
        }
        Static.draw(g, w, h, 0.15F + a * 0.65F, rnd);
    }

    // ------------------------------------------------------------------ лицо
    /** Лицо собеседника: скин игрока, на котором лицо затянуто кожей. Не вышло прочитать — остаётся нарисованное. */
    private void face() {
        var mc = Minecraft.getInstance();
        try {
            mc.getTextureManager().getTexture(mc.player.getSkin().texture()).bind();
            if (GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH) != 64 || GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT) != 64) return;
            NativeImage img = new NativeImage(64, 64, false);
            img.downloadTexture(0, false);
            blank(img);
            mc.getTextureManager().register(OWN, new DynamicTexture(img));
            OsGuests.face(Stranger.ID, OWN);
        } catch (RuntimeException e) {
            LogUtils.getLogger().warn("retrotech_horror: skin not read", e);
        }
    }

    static void blank(NativeImage img) {
        // кожа — самый частый цвет нижней половины лица
        java.util.Map<Integer, Integer> n = new java.util.HashMap<>();
        for (int y = 11; y < 16; y++) for (int x = 8; x < 16; x++) if ((img.getPixelRGBA(x, y) >>> 24) > 200) n.merge(img.getPixelRGBA(x, y), 1, Integer::sum);
        int skin = n.entrySet().stream().max(java.util.Map.Entry.comparingByValue()).map(java.util.Map.Entry::getKey).orElse(0xFF7A92B8);
        for (int y = 10; y < 16; y++) for (int x = 8; x < 16; x++) {       // волосы сверху остаются — видно, чьё это лицо
            if (y == 10 && (x == 8 || x == 15)) continue;
            float k = 0.86F - 0.025F * (y - 10) + (x == 8 || x == 15 ? -0.06F : 0) + (x * 7 + y * 13) % 3 * 0.015F;
            int r = (int) ((skin & 255) * k), gr = (int) ((skin >> 8 & 255) * k), b = (int) ((skin >> 16 & 255) * k);
            img.setPixelRGBA(x, y, 0xFF000000 | b << 16 | gr << 8 | r);
            img.setPixelRGBA(x + 32, y, 0);
        }
    }
}

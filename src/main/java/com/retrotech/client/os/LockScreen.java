package com.retrotech.client.os;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.InputConstants;
import com.retrotech.client.music.Library;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.client.os.Notifs.Notif;
import com.retrotech.client.os.apps.MusicApp;
import com.retrotech.client.os.apps.Wrap;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.config.OsConfig;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;

/**
 * Экран блокировки в духе macOS: размытые обои, большие часы и дата, свежие уведомления стеклянными карточками,
 * «сейчас играет», аватар и пароль. Неверный пароль — поле трясётся; после пяти ошибок — пауза. Снимается плавно:
 * экран уезжает вверх и тает, под ним — рабочий стол.
 */
final class LockScreen {
    private static final int FIELD_W = 112, MAX_PIN = 8;

    private final OsScreen os;
    private boolean locked;
    private long changedAt;
    private final StringBuilder pin = new StringBuilder();
    private long shakeAt = -1;
    private int fails;
    private long lockoutUntil;
    private String message;
    private Runnable afterUnlock;
    long lastInput = System.nanoTime();

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>();

    LockScreen(OsScreen os) {
        this.os = os;
    }

    /** Заблокировать (сразу, без анимации — при входе за компьютер). */
    void lockNow() {
        locked = true;
        changedAt = System.nanoTime() - 1_000_000_000L;
        reset();
    }

    void lock() {
        if (locked) return;
        locked = true;
        changedAt = System.nanoTime();
        reset();
        os.shell.closePopover();
        os.launchpad.close();
        os.click();
    }

    private void reset() {
        pin.setLength(0);
        message = null;
        afterUnlock = null;
    }

    boolean locked() {
        return locked;
    }

    /** Полностью закрывает стол (можно не рисовать ничего под ним). */
    boolean opaque() {
        return locked && age() >= 0.3F;
    }

    boolean visible() {
        return locked || age() < 0.4F;
    }

    private float age() {
        return (System.nanoTime() - changedAt) / 1e9F;
    }

    static boolean hasPin() {
        return !OsConfig.LOCK_PIN.get().isEmpty();
    }

    static String hash(String pin) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(("retrotech:" + pin).getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (byte x : d) b.append(String.format("%02x", x));
            return b.toString();
        } catch (Exception e) {
            return pin;
        }
    }

    private void unlock() {
        locked = false;
        changedAt = System.nanoTime();
        pin.setLength(0);
        fails = 0;
        message = null;
        os.click();
        Runnable a = afterUnlock;
        afterUnlock = null;
        if (a != null) a.run();
    }

    private void tryUnlock() {
        if (!hasPin()) {
            unlock();
            return;
        }
        if (System.currentTimeMillis() < lockoutUntil) return;
        if (pin.isEmpty()) return;
        if (hash(pin.toString()).equals(OsConfig.LOCK_PIN.get())) {
            unlock();
            return;
        }
        fails++;
        pin.setLength(0);
        shakeAt = System.nanoTime();
        if (fails >= 5) {
            lockoutUntil = System.currentTimeMillis() + 15_000;
            fails = 0;
        }
        message = "os.retrotech.lock.wrong";
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F, 0.6F));
    }

    // ------------------------------------------------------------------ отрисовка
    void render(GuiGraphics g, int mx, int my) {
        hits.clear();
        float a = age();
        float k = locked ? Math.min(1, a / 0.25F) : 1 - Anim.easeOut(Math.min(1, a / 0.38F));
        if (k <= 0.005F) return;
        int lift = locked ? 0 : Math.round((1 - k) * -40);
        OsDraw.fade = k;
        g.pose().pushPose();
        g.pose().translate(0, lift, 0);
        try {
            body(g, locked ? mx : -999, locked ? my : -999);
        } finally {
            g.pose().popPose();
            OsDraw.fade = 1;
        }
    }

    private void body(GuiGraphics g, int mx, int my) {
        // размытые обои и лёгкое затемнение
        image(g, Glass.blurTexture(), 0, 0, W, H);
        fill(g, 0, 0, W, H, 0x38000000);
        for (int y = 0; y < 60; y++) fill(g, 0, y, W, 1, Theme.alpha(0xFF000000, (int) (40 * (1 - y / 60F))));
        // строка состояния справа: мир и «не беспокоить»
        var level = Minecraft.getInstance().level;
        int sx = W - 8;
        if (level != null) {
            String s = tr("os.retrotech.shell.day", WorldInfo.time(level)[2]) + "  " + WorldInfo.clock(level);
            textRight(g, s, sx, 4, 0xE6FFFFFF, false, 160);
            sx -= width(s, false) + 8;
        }
        if (Notifs.dnd()) glyph(g, OsAtlas.G_MOON, sx - 7, 3, 0xE6FFFFFF);
        // дата и большие часы
        LocalDate d = LocalDate.now();
        String[] wd = tr("os.retrotech.wg.wd_full").split(",");
        String[] mg = tr("os.retrotech.cal.months_gen").split(",");
        String date = (wd.length == 7 ? wd[d.getDayOfWeek().getValue() - 1] : "") + ", " + d.getDayOfMonth() + " "
                + (mg.length == 12 ? mg[d.getMonthValue() - 1] : "");
        textCentered(g, date, W / 2, 34, 0xF0FFFFFF, true, W - 40);
        LocalTime t = LocalTime.now();
        boolean h24 = OsConfig.CLOCK_24H.get();
        int hour = h24 ? t.getHour() : (t.getHour() + 11) % 12 + 1;
        String time = String.format(Locale.ROOT, h24 ? "%02d:%02d" : "%d:%02d", hour, t.getMinute());
        int scale = 6, tw = width(time, true) * scale;
        textBig(g, time, W / 2 - tw / 2 + 1, 47 + 2, 0x30000000, scale, true, W);         // мягкая тень
        textBig(g, time, W / 2 - tw / 2, 47, 0xFAFFFFFF, scale, true, W);
        int y = 100;
        // сейчас играет
        Library.Track cur = MusicPlayer.current();
        if (cur != null) y = nowPlaying(g, cur, y, mx, my) + 6;
        // уведомления
        if (OsConfig.LOCK_NOTES.get()) y = notes(g, y, mx, my);
        // пользователь и пароль
        user(g, mx, my);
        // выключить — слева внизу
        int px = 14, py = H - 30;
        boolean op = in(px, py, 18, 18, mx, my);
        disc(g, px, py, 18, op ? 0x55FFFFFF : 0x30FFFFFF);
        glyph(g, OsAtlas.G_POWER, px + 5, py + 5, Theme.WHITE);
        if (op) textCentered(g, tr("os.retrotech.lock.power"), px + 9, py - 10, 0xE6FFFFFF, false, 120);
        hits.add(new Hit(px, py, 18, 18, os::shutdown));
    }

    private int nowPlaying(GuiGraphics g, Library.Track cur, int y, int mx, int my) {
        int w = 220, x = (W - w) / 2, h = 38;
        glassCard(g, x, y, w, h);
        MusicApp.cover(g, cur.cover(), x + 6, y + 6, 26);
        int tx = x + 38, tw = w - 38 - 66;
        text(g, cur.title(), tx, y + 9, Theme.WHITE, true, tw);
        text(g, cur.artist() != null ? cur.artist() : tr("os.retrotech.music.unknown"), tx, y + 20, 0xCCFFFFFF, false, tw);
        int bx = x + w - 62;
        com.retrotech.client.os.Sprite[] ic = {OsAtlas.G_PREV, MusicPlayer.playing() ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, OsAtlas.G_NEXT};
        Runnable[] act = {MusicPlayer::prev, MusicPlayer::toggle, MusicPlayer::next};
        for (int i = 0; i < 3; i++) {
            int ix = bx + i * 19, iy = y + 12;
            boolean o = in(ix, iy, 15, 14, mx, my);
            if (o) rect(g, ix, iy, 15, 14, 4, 0x30FFFFFF);
            glyph(g, ic[i], ix + 7 - ic[i].w() / 2, iy + 7 - ic[i].h() / 2, Theme.WHITE);
            Runnable r = act[i];
            hits.add(new Hit(ix, iy, 15, 14, () -> {
                os.click();
                r.run();
            }));
        }
        return y + h;
    }

    private int notes(GuiGraphics g, int y, int mx, int my) {
        List<Notif> all = Notifs.all();
        if (all.isEmpty()) return y;
        int w = 220, x = (W - w) / 2;
        int room = H - 92 - y;                                           // до аватара
        int shown = 0;
        for (Notif n : all) {
            int lines = n.body.isEmpty() ? 0 : Wrap.clamp(n.body, w - 40, false, 1).size();
            int h = 24 + lines * 9;
            if (room < h + 4 || shown >= 3) break;
            boolean over = in(x, y, w, h, mx, my);
            glassCard(g, x, y, w, h);
            if (over) rect(g, x, y, w, h, 6, 0x14FFFFFF);
            Glass.appIcon(g, n.icon, x + 6, y + 6, 18 / 28F);
            String ago = Notifs.ago(n.at);
            int aw = width(ago, false);
            text(g, n.title, x + 30, y + 6, Theme.WHITE, true, w - 40 - aw);
            text(g, ago, x + w - 7 - aw, y + 6, 0xB0FFFFFF, false, aw + 2);
            if (lines > 0) text(g, Wrap.clamp(n.body, w - 40, false, 1).get(0), x + 30, y + 16, 0xD8FFFFFF, false, w - 38);
            hits.add(new Hit(x, y, w, h, () -> {
                afterUnlock = () -> {
                    if (n.action != null) n.action.run();
                    else os.openByIcon(n.icon);
                    Notifs.remove(n);
                };
                if (!hasPin()) unlock();
                else message = "os.retrotech.lock.enter";
            }));
            y += h + 4;
            room -= h + 4;
            shown++;
        }
        int more = all.size() - shown;
        if (more > 0 && room > 14) {
            String s = tr("os.retrotech.lock.more", more);
            int sw = width(s, false) + 14;
            pill(g, (W - sw) / 2, y, sw, 12, 0x30FFFFFF);
            textCentered(g, s, W / 2, y + 2, 0xE6FFFFFF, false, sw);
            y += 16;
        }
        return y;
    }

    private static void glassCard(GuiGraphics g, int x, int y, int w, int h) {
        rect(g, x, y, w, h, 6, 0x40000000);
        rect(g, x, y, w, h, 6, 0x22FFFFFF);
        Glass.rim(g, x, y, w, h, 6);
    }

    private void user(GuiGraphics g, int mx, int my) {
        var player = Minecraft.getInstance().player;
        int cy = H - 86;
        // аватар в светлом кольце
        disc(g, W / 2 - 16, cy - 2, 32, 0x55FFFFFF);
        if (player != null) {
            PlayerFaceRenderer.draw(g, player.getSkin(), W / 2 - 12, cy + 2, 24);
            textCentered(g, player.getGameProfile().getName(), W / 2, cy + 34, Theme.WHITE, true, 200);
        }
        int fy = cy + 47;
        long now = System.currentTimeMillis();
        if (hasPin()) {
            float sh = shakeAt < 0 ? 1 : (System.nanoTime() - shakeAt) / 4e8F;
            int dx = sh < 1 ? (int) Math.round(Math.sin(sh * Math.PI * 7) * 6 * (1 - sh)) : 0;
            int fx = (W - FIELD_W) / 2 + dx;
            pill(g, fx, fy, FIELD_W, 14, 0x40FFFFFF);
            outline(g, fx, fy, FIELD_W, 14, 7, 0x50FFFFFF);
            if (now < lockoutUntil) {
                textCentered(g, tr("os.retrotech.lock.wait", (lockoutUntil - now) / 1000 + 1), fx + FIELD_W / 2, fy + 3, 0xE6FFFFFF, false, FIELD_W - 6);
            } else if (pin.isEmpty()) {
                text(g, tr("os.retrotech.lock.password"), fx + 8, fy + 3, 0xA0FFFFFF, false, FIELD_W - 26);
                if ((System.nanoTime() / 530_000_000L) % 2 == 0) fill(g, fx + 7, fy + 3, 1, 8, Theme.WHITE);
            } else {
                for (int i = 0; i < pin.length(); i++) disc(g, fx + 9 + i * 9, fy + 4, 6, Theme.WHITE);
            }
            // кнопка «→»
            int bx = fx + FIELD_W - 13;
            boolean ob = in(bx, fy + 1, 12, 12, mx, my);
            disc(g, bx, fy + 1, 12, pin.isEmpty() ? 0x30FFFFFF : ob ? 0xE6FFFFFF : 0xB0FFFFFF);
            glyph(g, OsAtlas.G_CHEV_R, bx + 4, fy + 4, pin.isEmpty() ? 0x80FFFFFF : 0xFF303036);
            hits.add(new Hit(bx, fy + 1, 12, 12, this::tryUnlock));
            String msg = message != null ? tr(message) : tr("os.retrotech.lock.hint_pin");
            textCentered(g, msg, W / 2, fy + 19, message != null && message.endsWith("wrong") ? 0xFFFF8A80 : 0xB0FFFFFF, false, 260);
        } else {
            float pulse = 0.6F + 0.4F * (float) Math.sin(System.nanoTime() / 4.5e8);
            textCentered(g, tr("os.retrotech.lock.hint"), W / 2, fy + 4, Theme.alpha(0xFFFFFFFF, (int) (200 * pulse)), false, 260);
        }
    }

    // ------------------------------------------------------------------ ввод
    void click(int mx, int my) {
        lastInput = System.nanoTime();
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (in(h.x(), h.y(), h.w(), h.h(), mx, my)) {
                h.action().run();
                return;
            }
        }
        if (!hasPin()) unlock();
    }

    /** true — клавиша съедена экраном блокировки. */
    boolean key(int key) {
        lastInput = System.nanoTime();
        switch (key) {
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER, InputConstants.KEY_SPACE -> {
                if (key == InputConstants.KEY_SPACE && hasPin()) return true;
                tryUnlock();
                return true;
            }
            case InputConstants.KEY_BACKSPACE -> {
                if (!pin.isEmpty()) pin.setLength(pin.length() - 1);
                return true;
            }
            case InputConstants.KEY_ESCAPE -> {
                if (!pin.isEmpty()) {
                    pin.setLength(0);
                    return true;
                }
                return false;                                      // пусть Esc выводит из-за компьютера
            }
            default -> {
                return true;
            }
        }
    }

    void typed(char c) {
        lastInput = System.nanoTime();
        if (!hasPin() || System.currentTimeMillis() < lockoutUntil) return;
        if (c >= '0' && c <= '9' && pin.length() < MAX_PIN) {
            pin.append(c);
            message = null;
        }
    }
}

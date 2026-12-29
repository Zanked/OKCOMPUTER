package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.calls.CallNet;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Notifs;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.apps.Wrap;
import com.retrotech.client.os.gen.OsAtlas;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;

/** «Телефон»: недавние вызовы, контакты (кто в сети) и экран вызова — входящий, гудки, разговор с сообщениями. */
final class PhoneCalls implements PhoneApp {
    private static final int W = PhoneView.W, H = PhoneView.H, TOP = 13;
    private static final int GREEN = 0xFF34C759, RED = 0xFFFF3B30;

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private final List<Hit> hits = new ArrayList<>();
    private boolean contacts;
    private float scroll, target, max;
    private int pressX, pressY;
    private float scrollStart;
    private boolean pressed, moved;
    private final StringBuilder input = new StringBuilder();

    @Override
    public boolean lightStatus() {
        return !Theme.dark && !ClientCalls.showing();
    }

    @Override
    public boolean wantsText() {
        return ClientCalls.state == CallNet.ACTIVE;
    }

    // ------------------------------------------------------------------ кадр
    @Override
    public void render(GuiGraphics g, int mx, int my) {
        hits.clear();
        if (ClientCalls.showing()) {
            callScreen(g, mx, my);
            return;
        }
        fill(g, 0, 0, W, H, Theme.BG);
        scroll += (target - scroll) * 0.35F;
        if (Math.abs(target - scroll) < 0.05F) scroll = target;
        int y = TOP + 1 - Math.round(scroll), start = y;
        String title = tr(contacts ? "os.retrotech.call.contacts" : "os.retrotech.call.recents");
        text(g, title, 7, y + 3, Theme.TEXT, true, W - 14);
        fill(g, 7, y + 13, Math.min(width(title, true), W - 14), 1, Theme.alpha(GREEN, 0xA0));
        y += 18;
        int bottom = H - 21, barY = my;
        if (my >= bottom) my = -999;
        y = contacts ? contactList(g, y, mx, my, bottom) : recentList(g, y, mx, my, bottom);
        max = Math.max(0, y - start - (bottom - TOP - 4));
        target = Math.max(0, Math.min(max, target));
        fill(g, 0, 0, W, TOP, Theme.BG);
        if (scroll > 2) fill(g, 0, TOP, W, 1, Theme.SEP);
        hits.add(new Hit(0, bottom, W, H - bottom, () -> {}));          // под вкладками строки видны, но не нажимаются
        tabs(g, mx, barY);
    }

    private boolean visible(int y, int h, int bottom) {
        return y + h > TOP && y < H;
    }

    private int recentList(GuiGraphics g, int y, int mx, int my, int bottom) {
        List<ClientCalls.Recent> list = ClientCalls.recents();
        if (list.isEmpty()) {
            glyphCentered(g, OsAtlas.G_PHONE, W / 2, y + 18, Theme.TEXT3);
            textCentered(g, tr("os.retrotech.call.none_recent"), W / 2, y + 28, Theme.TEXT2, false, W - 12);
            return y + 44;
        }
        for (ClientCalls.Recent r : list) {
            int rh = 20;
            if (visible(y, rh, bottom)) {
                boolean over = in(0, y, W, rh, mx, my);
                if (over) fill(g, 0, y, W, rh, Theme.HOVER);
                face(g, r.name(), 7, y + 3, 14);
                String ago = Notifs.agoShort(r.at());
                int aw = width(ago, false), room = W - 37 - aw;
                text(g, r.name(), 26, y + 2, r.kind() == 2 ? RED : Theme.TEXT, true, W - 33);
                String kind = tr("os.retrotech.call.k." + (r.kind() == 0 ? "out" : r.kind() == 1 ? "in" : "missed"));
                String talk = r.secs() > 0 ? kind + " · " + ClientCalls.clock(r.secs()) : kind;
                text(g, width(talk, false) <= room ? talk : kind, 26, y + 11, Theme.TEXT2, false, room);       // длительность — только если влезает целиком
                if (!ago.isEmpty()) textRight(g, ago, W - 7, y + 11, Theme.TEXT3, false, aw + 2);
                fill(g, 26, y + rh - 1, W - 26, 1, Theme.SEP);
                String n = r.name();
                hits.add(new Hit(0, y, W, rh, () -> call(n)));
            }
            y += rh;
        }
        return y;
    }

    private int contactList(GuiGraphics g, int y, int mx, int my, int bottom) {
        var mc = Minecraft.getInstance();
        List<PlayerInfo> online = new ArrayList<>();
        if (mc.getConnection() != null && mc.player != null) {
            for (PlayerInfo p : mc.getConnection().getOnlinePlayers()) if (!p.getProfile().getId().equals(mc.player.getUUID())) online.add(p);
            online.sort((a, b) -> a.getProfile().getName().compareToIgnoreCase(b.getProfile().getName()));
        }
        if (online.isEmpty()) {
            glyphCentered(g, OsAtlas.G_PEOPLE, W / 2, y + 18, Theme.TEXT3);
            textCentered(g, tr("os.retrotech.call.none_online"), W / 2, y + 28, Theme.TEXT2, false, W - 12);
            return y + 44;
        }
        for (PlayerInfo p : online) {
            int rh = 20;
            if (visible(y, rh, bottom)) {
                boolean over = in(0, y, W, rh, mx, my);
                if (over) fill(g, 0, y, W, rh, Theme.HOVER);
                playerFace(g, p.getSkin(), 7, y + 3, 14);
                text(g, p.getProfile().getName(), 26, y + 6, Theme.TEXT, false, W - 50);
                disc(g, W - 21, y + 3, 14, GREEN);
                glyphCentered(g, OsAtlas.G_PHONE, W - 14, y + 10, Theme.WHITE);
                fill(g, 26, y + rh - 1, W - 26, 1, Theme.SEP);
                String n = p.getProfile().getName();
                hits.add(new Hit(0, y, W, rh, () -> call(n)));
            }
            y += rh;
        }
        return y;
    }

    /** Лицо игрока из списка в сети, иначе цветной кружок с буквой. */
    private static void face(GuiGraphics g, String name, int x, int y, int size) {
        var mc = Minecraft.getInstance();
        PlayerInfo info = mc.getConnection() != null ? mc.getConnection().getPlayerInfo(name) : null;
        if (info != null) {
            playerFace(g, info.getSkin(), x, y, size);
            return;
        }
        int c = 0xFF000000 | (java.util.Objects.hashCode(name) * 0x9E3779B1 & 0x7F7F7F) + 0x404040;
        disc(g, x, y, size, c);
        textCentered(g, name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(java.util.Locale.ROOT), x + size / 2, y + size / 2 - 3, Theme.WHITE, true, size);
    }

    private void tabs(GuiGraphics g, int mx, int my) {
        int y = H - 19, h = 15, pw = W - 12;
        fill(g, 0, y - 2, W, H - y + 2, Theme.alpha(Theme.BG, 0xC0));
        rect(g, 6, y + 1, pw, h, 8, 0x1A000000);
        rect(g, 6, y, pw, h, 8, Theme.dark ? 0xF02C2C30 : 0xF2FFFFFF);
        outline(g, 6, y, pw, h, 8, Theme.dark ? 0x22FFFFFF : 0x14000000);
        Sprite[] icons = {OsAtlas.G_CLOCK, OsAtlas.G_PEOPLE};
        int tw = (pw - 4) / 2;
        for (int i = 0; i < 2; i++) {
            int x = 8 + i * tw;
            boolean sel = contacts == (i == 1);
            if (sel) rect(g, x, y + 2, tw, h - 4, 6, Theme.alpha(GREEN, 0x2E));
            glyphCentered(g, icons[i], x + tw / 2, y + h / 2, sel ? GREEN : Theme.TEXT2);
            boolean c = i == 1;
            hits.add(new Hit(x, y, tw, h, () -> {
                if (contacts != c) {
                    contacts = c;
                    scroll = target = 0;
                    PhoneOs.click(1.2F);
                }
            }));
        }
    }

    private void call(String name) {
        PhoneOs.click(1.4F);
        input.setLength(0);
        ClientCalls.call(name);
    }

    // ------------------------------------------------------------------ экран вызова
    private void callScreen(GuiGraphics g, int mx, int my) {
        for (int y = 0; y < H; y += 2) fill(g, 0, y, W, 2, Theme.mix(0xFF2A2140, 0xFF101018, y / (float) H));
        int st = ClientCalls.state;
        boolean talk = st == CallNet.ACTIVE;
        int fs = talk ? 24 : 36, fy = talk ? 17 : 26;
        // кольца «звонит», пока не ответили
        if (st == CallNet.OUTGOING || st == CallNet.INCOMING) {
            float t = (System.nanoTime() / 1e9F) % 1.4F / 1.4F;
            int r = Math.round(fs + 14 * t);
            disc(g, W / 2 - r / 2, fy + fs / 2 - r / 2, r, alphaOf(0xFFFFFFFF, (int) (60 * (1 - t))));
        }
        face(g, ClientCalls.name, W / 2 - fs / 2, fy, fs);
        int y = fy + fs + 5;
        textCentered(g, ClientCalls.name, W / 2, y, Theme.WHITE, true, W - 12);
        String status = switch (st) {
            case CallNet.OUTGOING -> tr("os.retrotech.call.calling");
            case CallNet.INCOMING -> tr("os.retrotech.call.incoming");
            case CallNet.ACTIVE -> ClientCalls.clock(ClientCalls.seconds());
            default -> tr(reasonKey(ClientCalls.reason));
        };
        textCentered(g, status, W / 2, y + 10, st == CallNet.ENDED ? 0xFFFF8A80 : 0xB3FFFFFF, false, W - 12);
        if (talk) {
            Sprite s = ClientCalls.voice ? OsAtlas.G_SPEAKER : OsAtlas.G_COMMENT;
            String mode = tr(ClientCalls.voice ? "os.retrotech.call.voice" : "os.retrotech.call.text_mode");
            int tw = width(mode, false) + 11;
            glyph(g, s, W / 2 - tw / 2, y + 20, GREEN);
            text(g, mode, W / 2 - tw / 2 + 11, y + 20, GREEN, false, W - 24);
            messages(g, y + 31);
            quick(g, mx, my);
            field(g);
            round(g, W / 2 - 8, H - 20, 16, RED, OsAtlas.G_PHONE, mx, my, ClientCalls::hangUp);
        } else if (st == CallNet.INCOMING) {
            round(g, W / 4 - 11, H - 44, 22, RED, OsAtlas.G_X, mx, my, ClientCalls::hangUp);
            round(g, W * 3 / 4 - 11, H - 44, 22, GREEN, OsAtlas.G_PHONE, mx, my, () -> {
                input.setLength(0);
                ClientCalls.answer();
            });
            textCentered(g, tr("os.retrotech.call.decline"), W / 4, H - 19, 0xB3FFFFFF, false, 56);
            textCentered(g, tr("os.retrotech.call.answer"), W * 3 / 4, H - 19, 0xB3FFFFFF, false, 56);
        } else if (st == CallNet.OUTGOING) {
            round(g, W / 2 - 11, H - 40, 22, RED, OsAtlas.G_PHONE, mx, my, ClientCalls::hangUp);
        }
    }

    private static String reasonKey(int r) {
        return "os.retrotech.call.r." + switch (r) {
            case CallNet.R_DECLINED -> "declined";
            case CallNet.R_NO_ANSWER -> "no_answer";
            case CallNet.R_OFFLINE -> "offline";
            case CallNet.R_BUSY -> "busy";
            case CallNet.R_NO_PHONE -> "no_phone";
            case CallNet.R_SELF -> "self";
            case CallNet.R_MISSED -> "missed";
            default -> "hung";
        };
    }

    /** Последние сообщения пузырями: свои справа (зелёные), собеседника слева. */
    private void messages(GuiGraphics g, int top) {
        int bottom = H - 50, y = bottom;
        List<ClientCalls.Msg> list = ClientCalls.MSGS;
        for (int i = list.size() - 1; i >= 0 && y > top; i--) {
            ClientCalls.Msg m = list.get(i);
            List<String> lines = Wrap.clamp(m.text(), W - 40, false, 2);
            int bw = 0;
            for (String l : lines) bw = Math.max(bw, width(l, false));
            bw += 8;
            int bh = lines.size() * 9 + 3;
            y -= bh + 2;
            if (y < top) break;
            int x = m.mine() ? W - 6 - bw : 6;
            rect(g, x, y, bw, bh, 4, m.mine() ? GREEN : 0x33FFFFFF);
            for (int k = 0; k < lines.size(); k++) text(g, lines.get(k), x + 4, y + 2 + k * 9, Theme.WHITE, false, bw - 6);
        }
    }

    private void quick(GuiGraphics g, int mx, int my) {
        int y = H - 47, x = 6;
        for (String key : new String[] {"os.retrotech.call.q1", "os.retrotech.call.q2"}) {
            String s = tr(key);
            int w = width(s, false) + 10;
            boolean over = in(x, y, w, 11, mx, my);
            pill(g, x, y, w, 11, over ? 0x55FFFFFF : 0x33FFFFFF);
            text(g, s, x + 5, y + 2, Theme.WHITE, false, w - 8);
            hits.add(new Hit(x, y, w, 11, () -> {
                PhoneOs.click(1.3F);
                ClientCalls.send(s);
            }));
            x += w + 4;
        }
    }

    private void field(GuiGraphics g) {
        int y = H - 34;
        rect(g, 6, y, W - 12, 12, 5, 0x26FFFFFF);
        String q = input.toString();
        if (q.isEmpty()) text(g, tr("os.retrotech.call.hint"), 10, y + 2, 0x80FFFFFF, false, W - 20);
        else {
            String vis = q;
            while (width(vis, false) > W - 24 && vis.length() > 1) vis = vis.substring(1);
            int e = text(g, vis, 10, y + 2, Theme.WHITE, false, W - 20);
            if ((System.nanoTime() / 500_000_000L) % 2 == 0) fill(g, 10 + e + 1, y + 2, 1, 8, GREEN);
        }
    }

    private void round(GuiGraphics g, int x, int y, int d, int color, Sprite s, int mx, int my, Runnable r) {
        boolean over = in(x, y, d, d, mx, my);
        disc(g, x, y, d, over ? Theme.mix(color, 0xFFFFFFFF, 0.15F) : color);
        glyphCentered(g, s, x + d / 2, y + d / 2, Theme.WHITE);
        hits.add(new Hit(x, y, d, d, () -> {
            PhoneOs.click(1.3F);
            r.run();
        }));
    }

    private static int alphaOf(int c, int a) {
        return (Math.max(0, Math.min(255, a)) << 24) | (c & 0xFFFFFF);
    }

    // ------------------------------------------------------------------ ввод
    @Override
    public void press(int x, int y) {
        pressX = x;
        pressY = y;
        pressed = true;
        moved = false;
        scrollStart = target;
    }

    @Override
    public void drag(int x, int y) {
        if (!pressed || ClientCalls.showing()) return;
        if (Math.abs(y - pressY) > 3) moved = true;
        if (moved) target = Math.max(0, Math.min(max, scrollStart - (y - pressY)));
    }

    @Override
    public void release(int x, int y) {
        if (pressed && !moved && y >= TOP) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (in(h.x, h.y, h.w, h.h, x, y)) {
                    h.run.run();
                    break;
                }
            }
        }
        pressed = false;
    }

    @Override
    public void scroll(double delta) {
        if (!ClientCalls.showing()) target = Math.max(0, Math.min(max, target - (float) delta * 14));
    }

    @Override
    public boolean key(int key) {
        if (ClientCalls.state != CallNet.ACTIVE) return false;
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE) {
            if (input.length() > 0) input.setLength(input.length() - 1);
            return true;
        }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER) {
            ClientCalls.send(input.toString());
            input.setLength(0);
            return true;
        }
        return false;
    }

    @Override
    public void typed(char c) {
        if (ClientCalls.state == CallNet.ACTIVE && c >= ' ' && input.length() < 120) input.append(c);
    }

    @Override
    public boolean back() {
        return ClientCalls.busy();                                       // во время вызова «назад» не уводит с экрана
    }
}

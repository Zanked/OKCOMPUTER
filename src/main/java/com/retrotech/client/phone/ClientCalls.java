package com.retrotech.client.phone;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.retrotech.calls.CallNet;
import com.retrotech.client.os.Notifs;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.gen.OsAtlas;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.network.PacketDistributor;

/** Звонки на клиенте: текущий вызов, сообщения в нём, история (paranoid/calls.json), рингтон и плашка поверх игры. */
public final class ClientCalls {
    public record Msg(boolean mine, String text) {}

    /** kind: 0 — исходящий, 1 — входящий, 2 — пропущенный. */
    public record Recent(String name, String id, int kind, long at, int secs) {}

    public static int state = CallNet.IDLE, reason;
    public static UUID other;
    public static String name = "";
    public static boolean voice;
    private static boolean caller;
    private static long activeAt, changedAt;
    public static final List<Msg> MSGS = new ArrayList<>();
    private static List<Recent> recents;
    public static int version;
    private static int tick;

    // ------------------------------------------------------------------ из сети
    public static void state(CallNet.CallStateP p) {
        int prev = state;
        long now = System.currentTimeMillis();
        switch (p.state()) {
            case CallNet.OUTGOING -> {
                caller = true;
                MSGS.clear();
            }
            case CallNet.INCOMING -> {
                caller = false;
                MSGS.clear();
            }
            case CallNet.ACTIVE -> activeAt = now;
            case CallNet.ENDED -> {
                String n = p.name();
                if (prev == CallNet.ACTIVE) add(n, p.other(), caller ? 0 : 1, (int) ((now - activeAt) / 1000));
                else if (prev == CallNet.OUTGOING || prev == CallNet.IDLE || prev == CallNet.ENDED) add(n, p.other(), 0, 0);
                else if (prev == CallNet.INCOMING) {
                    boolean missed = p.reason() == CallNet.R_MISSED;
                    add(n, p.other(), missed ? 2 : 1, 0);
                    if (missed) Notifs.add(OsAtlas.APP_PHONE, OsDraw.tr("os.retrotech.phone.app.phone"),
                            OsDraw.tr("os.retrotech.call.r.missed"), n, null);
                }
            }
            default -> {}
        }
        state = p.state();
        other = p.other();
        name = p.name();
        reason = p.reason();
        voice = p.voice();
        changedAt = now;
        version++;
    }

    public static void text(CallNet.CallTextP p) {
        MSGS.add(new Msg(p.mine(), p.text()));
        while (MSGS.size() > 30) MSGS.remove(0);
        version++;
        if (!p.mine()) play(SoundEvents.NOTE_BLOCK_PLING.value(), 1.6F, 0.35F);
    }

    // ------------------------------------------------------------------ действия
    public static void call(String who) {
        if (busy()) return;
        PacketDistributor.sendToServer(new CallNet.CallOpP(CallNet.OP_START, who));
        name = who;
    }

    public static void answer() {
        PacketDistributor.sendToServer(new CallNet.CallOpP(CallNet.OP_ANSWER, ""));
    }

    public static void hangUp() {
        PacketDistributor.sendToServer(new CallNet.CallOpP(CallNet.OP_END, ""));
    }

    public static void send(String text) {
        if (state == CallNet.ACTIVE && !text.isBlank()) PacketDistributor.sendToServer(new CallNet.CallOpP(CallNet.OP_TEXT, text));
    }

    /** Идёт вызов (гудки, входящий или разговор) или только что закончился (экран итога ещё виден). */
    public static boolean busy() {
        return state == CallNet.OUTGOING || state == CallNet.INCOMING || state == CallNet.ACTIVE;
    }

    public static boolean showing() {
        return busy() || state == CallNet.ENDED;
    }

    public static int seconds() {
        return state == CallNet.ACTIVE ? (int) ((System.currentTimeMillis() - activeAt) / 1000) : 0;
    }

    public static String clock(int s) {
        return String.format(java.util.Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    // ------------------------------------------------------------------ тик: рингтон, гудки
    public static void tick() {
        var mc = Minecraft.getInstance();
        if (mc.level == null) {
            if (state != CallNet.IDLE) reset();
            return;
        }
        tick++;
        if (state == CallNet.INCOMING) {
            int t = tick % 34;                                             // мелодия: три ноты, пауза
            if (t == 0) play(SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, 0.7F);
            else if (t == 4) play(SoundEvents.NOTE_BLOCK_BELL.value(), 1.26F, 0.7F);
            else if (t == 8) play(SoundEvents.NOTE_BLOCK_BELL.value(), 1.5F, 0.7F);
        } else if (state == CallNet.OUTGOING) {
            int t = tick % 60;                                             // длинные гудки
            if (t == 0 || t == 6) play(SoundEvents.NOTE_BLOCK_BIT.value(), 0.6F, 0.25F);
        } else if (state == CallNet.ENDED && System.currentTimeMillis() - changedAt > 2500) {
            state = CallNet.IDLE;
            version++;
        }
    }

    private static void play(net.minecraft.sounds.SoundEvent s, float pitch, float vol) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, vol));
    }

    public static void reset() {
        state = CallNet.IDLE;
        MSGS.clear();
        version++;
    }

    // ------------------------------------------------------------------ плашка поверх игры
    /** Входящий — плашка сверху; разговор при закрытом телефоне — зелёная таблетка с таймером. */
    public static void hud(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof PhoneScreen || mc.options.hideGui) return;
        var font = mc.font;
        int sw = mc.getWindow().getGuiScaledWidth();
        if (state == CallNet.INCOMING) {
            String title = OsDraw.tr("os.retrotech.call.hud.incoming", name), hint = OsDraw.tr("os.retrotech.call.hud.hint");
            int w = Math.max(font.width(title), font.width(hint)) + 36, x = sw / 2 - w / 2;
            int shake = (tick % 34) < 10 ? (int) Math.round(Math.sin(tick * 2.1) * 1.5) : 0;   // «вибрация» в такт звонку
            x += shake;
            g.fill(x + 2, 6, x + w - 2, 34, 0xE6141418);
            g.fill(x, 8, x + w, 32, 0xE6141418);
            var info = mc.getConnection() != null && other != null ? mc.getConnection().getPlayerInfo(other) : null;
            if (info != null) net.minecraft.client.gui.components.PlayerFaceRenderer.draw(g, info.getSkin(), x + 7, 11, 18);
            g.drawString(font, Component.literal(title).withStyle(net.minecraft.ChatFormatting.BOLD), x + 30, 11, 0xFFFFFFFF, false);
            g.drawString(font, hint, x + 30, 22, 0xFF9AE6A8, false);
        } else if (state == CallNet.ACTIVE) {
            String s = clock(seconds()) + "  " + name;
            int w = font.width(s) + 16;
            g.fill(6, 6, 6 + w, 18, 0xE634C759);
            g.drawString(font, s, 14, 8, 0xFFFFFFFF, false);
        }
    }

    // ------------------------------------------------------------------ история
    private static final Gson GSON = new Gson();

    private static Path file() {
        return com.retrotech.client.Profile.file("calls.json");
    }

    public static void reload() {
        recents = null;
    }

    public static List<Recent> recents() {
        if (recents != null) return recents;
        recents = new ArrayList<>();
        try {
            Path f = file();
            if (Files.exists(f)) {
                List<Recent> l = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), new TypeToken<List<Recent>>() {}.getType());
                if (l != null) recents.addAll(l);
            }
        } catch (Exception ignored) {
            // испорченная история — с чистого листа
        }
        return recents;
    }

    private static void add(String n, UUID id, int kind, int secs) {
        if (n == null || n.isEmpty()) return;
        List<Recent> l = recents();
        l.add(0, new Recent(n, id != null ? id.toString() : "", kind, System.currentTimeMillis(), secs));
        while (l.size() > 50) l.remove(l.size() - 1);
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.writeString(f, GSON.toJson(l), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            // не записалось — останется до выхода
        }
    }

    private ClientCalls() {}
}

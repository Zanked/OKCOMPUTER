package com.retrotech.horror.client;

import com.retrotech.api.OsGuests;
import com.retrotech.client.phone.ClientCalls;
import com.retrotech.item.PhoneItem;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;

/** Телефон звонит, на экране — свой же номер. Четыре разных звонка; не взял трубку — перезвонит в другой раз. */
final class Ringer implements OsGuests.Caller {
    static final int COUNT = 4;
    private static final int RING = 220;

    /** Что происходит после ответа: тик, звук (или null), слова (или null). */
    private record Beat(int at, String sound, String text) {}

    private static final List<List<Beat>> CALLS = List.of(
            List.of(new Beat(10, "line_steps", null), new Beat(40, null, "call.0.0"), new Beat(100, null, "call.0.1"), new Beat(150, null, "call.0.2"), new Beat(185, null, null)),
            List.of(new Beat(10, "line_breath", null), new Beat(70, null, "call.1.0"), new Beat(130, null, "call.1.1"), new Beat(178, null, "call.1.2"), new Beat(205, null, null)),
            List.of(new Beat(10, "voice_back", null), new Beat(24, null, "call.2.0"), new Beat(84, "voice_no", "call.2.1"), new Beat(140, null, "call.2.2"), new Beat(180, null, null)),
            List.of(new Beat(12, "voice_allo", "call.3.0"), new Beat(56, "voice_who", "call.3.1"), new Beat(110, "voice_you", "call.3.2"), new Beat(170, null, "call.3.3"), new Beat(210, null, null)));

    private int call, t = -1, answers;
    private final List<SoundInstance> playing = new ArrayList<>();

    private static boolean hasPhone() {
        var p = Minecraft.getInstance().player;
        return p != null && p.getInventory().hasAnyMatching(s -> s.getItem() instanceof PhoneItem);
    }

    /** Позвонить; false — нет телефона, линия занята или всё уже сказано. */
    boolean start() {
        Tale tale = Tale.get();
        if (tale.calls >= COUNT || tale.calls >= tale.run || !hasPhone()) return false;
        call = tale.calls;
        t = -1;
        answers = 0;
        return ClientCalls.ring(this);
    }

    @Override
    public String name() {
        var p = Minecraft.getInstance().player;
        return p != null ? p.getGameProfile().getName() : "?";
    }

    @Override
    public UUID face() {
        var p = Minecraft.getInstance().player;
        return p != null ? p.getUUID() : Stranger.ID;
    }

    private void sound(String n, float v) {
        playing.add(Sounds.play(n, v * Sounds.loudness(), 1));
    }

    private void hush() {
        for (SoundInstance s : playing) Minecraft.getInstance().getSoundManager().stop(s);
        playing.clear();
    }

    @Override
    public void ring(int tick) {
        if (tick % 96 == 0) sound("ring_you", 0.55F);
        if (tick > RING) ClientCalls.guestEnds();
    }

    @Override
    public void answered() {
        hush();
        sound("pickup", 0.4F);
        t = 0;
    }

    @Override
    public void said(String text) {
        if (answers++ == 0) reply = t + 26;                            // на первые слова игрока отвечает его же словами
        said = text;
    }

    private int reply = -1;
    private String said = "";

    @Override
    public void ended(boolean talked) {
        hush();
        t = -1;
        reply = -1;
        Tale tale = Tale.get();
        if (talked) {
            tale.calls = Math.max(tale.calls, call + 1);
            Sounds.play("beep", 0.3F * Sounds.loudness(), 1);
        }
        tale.save();
    }

    void tick() {
        if (t < 0) return;
        t++;
        if (reply > 0 && t == reply) ClientCalls.guestSays(said);
        for (Beat b : CALLS.get(call)) {
            if (b.at != t) continue;
            if (b.sound != null) sound(b.sound, 0.8F);
            if (b.text != null) ClientCalls.guestSays(Game.tr(b.text));
            if (b.sound == null && b.text == null) {
                ClientCalls.guestEnds();
                return;
            }
        }
    }
}

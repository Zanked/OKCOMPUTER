package com.retrotech.horror.client;

import com.retrotech.config.OsConfig;
import com.retrotech.horror.HorrorMod;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Свои звуки аддона (их делает tools/horror/sounds.py): разовые и те, что идут по кругу. */
final class Sounds {
    /** Идёт по кругу, громкость плавно догоняет нужную. */
    private static final class Loop extends AbstractTickableSoundInstance {
        private float want;
        private boolean leaving;

        Loop(String name) {
            super(event(name), SoundSource.MASTER, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            relative = true;
            attenuation = Attenuation.NONE;
            volume = 0.01F;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            volume += (want - volume) * (leaving ? 0.35F : 0.16F);
            if (leaving && volume < 0.015F) stop();
        }
    }

    private final Map<String, Loop> loops = new HashMap<>();
    /** Общая громкость этой игры, 0..1. */
    float master = 1;

    private static SoundEvent event(String name) {
        return SoundEvent.createVariableRangeEvent(HorrorMod.id(name));
    }

    static float loudness() {
        return Math.min(1.25F, OsConfig.VOLUME.get() / 80F);
    }

    /** Разовый звук вне игры на диске. */
    static SoundInstance play(String name, float volume, float pitch) {
        var s = SimpleSoundInstance.forUI(event(name), pitch, volume);
        if (volume > 0.005F) Minecraft.getInstance().getSoundManager().play(s);
        return s;
    }

    SoundInstance one(String name, float volume, float pitch) {
        return play(name, volume * master * loudness(), pitch);
    }

    /** Фон: звать каждый кадр с нужной громкостью; 0 — затихнуть. */
    void loop(String name, float volume) {
        Loop l = loops.get(name);
        if (l == null || l.isStopped()) {
            if (volume <= 0.003F) return;
            l = new Loop(name);
            loops.put(name, l);
            Minecraft.getInstance().getSoundManager().play(l);
        }
        l.want = volume * master * loudness();
    }

    /** Всё стихает; now — сразу. */
    void quiet(boolean now) {
        for (Loop l : loops.values()) {
            l.want = 0;
            if (now) l.leaving = true;
        }
        if (now) loops.clear();
    }
}

package com.retrotech.games.client;

import com.retrotech.games.RetroGames;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Музыка игры или гул мотора: играет по кругу, плавно появляется и плавно уходит. */
final class LoopSound extends AbstractTickableSoundInstance {
    private float want, tone = 1;
    private boolean leaving;

    LoopSound(String name, SoundSource source) {
        super(SoundEvent.createVariableRangeEvent(RetroGames.id(name)), source, SoundInstance.createUnseededRandom());
        looping = true;
        delay = 0;
        relative = true;
        attenuation = Attenuation.NONE;
        volume = 0.01F;
    }

    void want(float volume) {
        if (!leaving) want = volume;
    }

    /** Высота звука: мотор на скорости поёт выше. */
    void tone(float pitch) {
        tone = pitch;
    }

    void leave() {
        leaving = true;
        want = 0;
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        volume += (want - volume) * (leaving ? 0.45F : 0.2F);
        pitch += (tone - pitch) * 0.45F;
        if (leaving && volume < 0.02F) stop();
    }
}

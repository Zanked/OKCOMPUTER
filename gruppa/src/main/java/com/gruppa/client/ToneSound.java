package com.gruppa.client;

import com.gruppa.Gruppa;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Одна звучащая нота: её можно мягко заглушить и покачать по высоте. */
final class ToneSound extends AbstractTickableSoundInstance {
    private final float base, basePitch;
    private final long end;
    private float left = 1;
    private boolean cut;
    /** Дрожание струны: 0 — нет. */
    float vibrato;

    /** @param endMs когда заглушить (мс, как у Util.getMillis), 0 — пусть дозвучит */
    ToneSound(String sound, Vec3 at, float volume, float pitch, long endMs) {
        super(SoundEvent.createVariableRangeEvent(Gruppa.id(sound)), SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        x = at.x;
        y = at.y;
        z = at.z;
        base = this.volume = volume;
        basePitch = this.pitch = pitch;
        end = endMs;
    }

    void cut() { cut = true; }

    @Override
    public void tick() {
        long now = net.minecraft.Util.getMillis();
        if (end > 0 && now + 25 >= end) cut = true;
        if (cut) {
            left -= 0.5F;
            if (left <= 0) {
                stop();
                volume = 0;
                return;
            }
            volume = base * left;
        }
        pitch = vibrato > 0 ? basePitch * (1 + Mth.sin(now * 0.036F) * 0.018F * vibrato) : basePitch;
    }
}

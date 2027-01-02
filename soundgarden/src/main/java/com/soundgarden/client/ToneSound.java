package com.soundgarden.client;

import com.soundgarden.Soundgarden;
import com.soundgarden.block.DeskBlockEntity;
import com.mojang.blaze3d.audio.Channel;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Один звук инструмента: его можно мягко заглушить, ввести и тянуть по высоте плавно, каждый кадр. */
final class ToneSound extends AbstractTickableSoundInstance {
    private final String name;
    private final Vec3 at;
    private final float base, basePitch;
    private long end;
    final long born = Util.getMillis();
    private boolean wah;
    private DeskBlockEntity amp;
    private float pan;
    private float left = 1, fade, in = 1, rise;
    /** Струну отпустили, и она затихает сама. */
    private boolean ringing;

    /** @param endMs когда заглушить (мс, как у Util.getMillis), 0 — пусть дозвучит */
    ToneSound(String sound, Vec3 at, float volume, float pitch, long endMs) {
        super(SoundEvent.createVariableRangeEvent(Soundgarden.id(sound)), SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        name = sound;
        this.at = at;
        move();
        base = this.volume = volume;
        basePitch = this.pitch = pitch;
        end = endMs;
    }

    /** Встать туда, откуда звук слышно от всех колонок; колонок нет — там, где играют. */
    private void move() {
        Vec3 p = Speakers.place(at, pan);
        x = p.x;
        y = p.y;
        z = p.z;
    }

    /** Левее (-1) или правее (1), если колонок хотя бы две. */
    ToneSound pan(float p) {
        pan = p;
        move();
        return this;
    }

    float pan() { return pan; }

    /** Звучит по кругу, пока не заглушат; steps — за сколько тактов набирает громкость (0 — сразу). */
    ToneSound endless(int steps) {
        looping = true;
        delay = 0;
        if (steps > 0) {
            in = 0;
            rise = 1F / steps;
            volume = 0.0001F;
        }
        return this;
    }

    /** Через педаль «вау». */
    ToneSound wah(boolean on) {
        wah = on;
        return this;
    }

    private int tail;

    /** Держать до этого мига, а потом мягко отпустить. */
    void till(long ms, int release) {
        end = ms;
        tail = release;
    }

    /** Повтор эха: то же самое, но тише. */
    ToneSound again(float quieter, int delay) {
        ToneSound t = new ToneSound(name, at, base * quieter, basePitch, end == 0 ? 0 : end + delay).wah(wah).pan(pan);
        if (looping) t.endless(0);
        return t;
    }

    @Override
    public WeighedSoundEvents resolve(SoundManager m) {
        WeighedSoundEvents w = super.resolve(m);
        if (wah && w != null && sound != SoundManager.EMPTY_SOUND) sound = Fx.wah(sound, looping);
        if (w != null && sound != SoundManager.EMPTY_SOUND) Band.used(sound.getPath().getPath());
        return w;
    }

    @Override public boolean canStartSilent() { return true; }

    /** Цельное соло слушается ручки громкости, пока звучит. */
    ToneSound from(DeskBlockEntity a) {
        amp = a;
        return this;
    }

    void cut() { fade = 0.5F; }
    /** Дозвучать и затихнуть за столько мс. */
    void release(int ms) {
        if (fade == 0) {
            fade = 50F / ms;
            ringing = true;
        }
    }
    /** Уйти тише, уступая место кольцу. */
    void yield() { if (fade == 0 || ringing) fade = 0.2F; }

    @Override
    public void tick() {
        if (end > 0 && Util.getMillis() + 25 >= end) {
            if (tail > 0) release(tail);
            else cut();
        }
        in = Math.min(1, in + rise);
        move();
        left -= fade;
        if (left <= 0) {
            stop();
            volume = 0;
            return;
        }
        volume = base * (ringing ? left * left : left) * in * (amp == null ? 1 : amp.volume());
    }

    void bend(float semi) {
        float p = basePitch * (float) Math.pow(2, semi / 12);
        if (Math.abs(p - pitch) < 0.0004F) return;
        pitch = p;
        ChannelAccess.ChannelHandle h = Minecraft.getInstance().getSoundManager().soundEngine.instanceToChannel.get(this);
        if (h != null) h.execute((Channel c) -> c.setPitch(p));           // не ждать такта игры: иначе подтяжка шла бы ступеньками
    }
}

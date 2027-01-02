package com.citygarage.client;

import com.citygarage.CityGarage;
import com.citygarage.Kind;
import com.citygarage.block.PumpBlockEntity;
import com.citygarage.entity.CarEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/** Тихие звуки, которые длятся: шины, цепь и трещотка велосипеда, насос колонки. */
final class Loop extends AbstractTickableSoundInstance {
    static final int TYRES = 0, CHAIN = 1, CLICKS = 2, PUMP = 3;
    private final CarEntity car;
    private final PumpBlockEntity pump;
    private final int what;

    private Loop(SoundEvent s, SoundSource src, CarEntity car, PumpBlockEntity pump, int what) {
        super(s, src, SoundInstance.createUnseededRandom());
        this.car = car;
        this.pump = pump;
        this.what = what;
        looping = true;
        delay = 0;
        volume = 0.001F;
        if (car != null) {
            relative = true;
            place();
        } else {
            x = pump.getBlockPos().getX() + 0.5;
            y = pump.getBlockPos().getY() + 1;
            z = pump.getBlockPos().getZ() + 0.5;
        }
    }

    /** Велосипед едет — три негромкие дорожки; стоит или далеко — ни одной. */
    static void bike(CarEntity c) {
        Minecraft mc = Minecraft.getInstance();
        Loop[] l = (Loop[]) c.engine;
        boolean on = (c.driver() != null || c.arrives()) && Math.abs(c.speed()) > 0.01F && mc.player != null && c.distanceToSqr(mc.player) < 26 * 26;
        if (!on) {
            c.engine = null;
            return;
        }
        if (l != null && (c.tickCount % 40 != 0 || mc.getSoundManager().isActive(l[0]))) return;
        if (l != null) for (Loop s : l) s.stop();
        c.engine = l = new Loop[]{new Loop(CityGarage.ROLL.get(), SoundSource.NEUTRAL, c, null, TYRES), new Loop(CityGarage.CHAIN.get(), SoundSource.NEUTRAL, c, null, CHAIN), new Loop(CityGarage.CLICKS.get(), SoundSource.NEUTRAL, c, null, CLICKS)};
        for (Loop s : l) mc.getSoundManager().play(s);
    }

    static void pump(PumpBlockEntity b) {
        if (b.sound instanceof Loop l && !l.isStopped()) return;
        Loop l = new Loop(CityGarage.PUMP_RUN.get(), SoundSource.BLOCKS, null, b, PUMP);
        b.sound = l;
        Minecraft.getInstance().getSoundManager().play(l);
    }

    private void place() {
        var p = Deck.place(car, 0.4, 0);
        x = p.x;
        y = p.y;
        z = p.z;
    }

    @Override
    public void tick() {
        float want, tone;
        if (car == null) {
            if (pump.isRemoved() || !pump.flowing()) {
                volume *= 0.6F;
                pitch *= 0.93F;
                if (volume < 0.02F || pump.isRemoved()) stop();
                return;
            }
            want = 0.45F;
            tone = 1;
        } else {
            if (car.isRemoved() || !(car.engine instanceof Loop[] l) || l[what] != this) {
                volume *= 0.6F;
                if (volume < 0.02F || car.isRemoved()) stop();
                return;
            }
            place();
            float k = Mth.clamp(Math.abs(car.speed()) / (float) Kind.BICYCLE.ride.max(), 0, 1.2F);
            boolean pedals = car.flag(CarEntity.GAS) || car.arrives();
            want = what == TYRES ? 0.05F + 0.34F * k : what == CHAIN ? pedals ? 0.12F + 0.14F * k : 0 : pedals ? 0 : 0.08F + 0.20F * k;
            tone = what == TYRES ? 0.75F + 0.45F * k : 0.55F + 0.75F * k;
        }
        volume += (want - volume) * 0.3F;
        if (volume < 0.001F) volume = 0.001F;
        pitch += (tone - pitch) * 0.3F;
    }

    @Override public boolean canStartSilent() { return true; }
}

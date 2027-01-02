package com.cityvehicles.client;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.entity.BusEntity;
import com.cityvehicles.entity.Gate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;

/** Мотор: громче и выше на ходу, тихо урчит на остановке. */
public final class BusSound extends AbstractTickableSoundInstance {
    private final BusEntity bus;

    private BusSound(BusEntity bus) {
        super(bus.metro() ? CityVehicles.TRAIN_RUN.get() : CityVehicles.ENGINE.get(), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
        this.bus = bus;
        looping = true;
        delay = 0;
        volume = 0.01F;
        pitch = 0.7F;
        place();
    }

    public static void start(BusEntity bus) { Minecraft.getInstance().getSoundManager().queueTickingSound(new BusSound(bus)); }

    private void place() {
        x = bus.getX();
        y = bus.getY() + 0.8;
        z = bus.getZ();
    }

    @Override
    public void tick() {
        if (bus.isRemoved() || bus.hidden) {
            stop();
            return;
        }
        place();
        float v = (float) bus.speed(), black = RideCam.black;
        Gate g = Gate.of(bus, 1);
        if (g != null) black = Math.max(black, (1 - g.part(bus, 1)) * 1.1F);      // за рамкой мотор почти не слышно
        if (bus.metro()) {                                                   // электричка: стоит почти молча, на ходу гудит выше
            volume += ((0.10F + v * 0.95F) * (1 - black * 0.8F) - volume) * 0.15F;
            pitch += (0.62F + v * 0.85F - pitch) * 0.12F;
            return;
        }
        volume += (((bus.taxi() ? 0.22F : 0.32F) + v * 0.75F) * (1 - black * 0.8F) - volume) * 0.15F;
        pitch += ((bus.taxi() ? 1.02F : 0.72F) + v * 0.85F - pitch) * 0.12F;
    }

    @Override public boolean canStartSilent() { return true; }
}

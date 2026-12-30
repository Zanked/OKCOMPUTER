package com.garage.client;

import com.garage.Garage;
import com.garage.entity.CarEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/** Мотор: две записи, тихая и громкая, плавно меняются с оборотами. */
final class EngineSound extends AbstractTickableSoundInstance {
    private final CarEntity car;
    private final boolean high;

    private EngineSound(CarEntity car, boolean high) {
        super(car.kind().bike != null ? high ? Garage.MOTO_HIGH.get() : Garage.MOTO.get() : high ? Garage.ENGINE_HIGH.get() : Garage.ENGINE.get(), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
        this.car = car;
        this.high = high;
        looping = true;
        relative = true;
        delay = 0;
        volume = 0.001F;
        pitch = 0.8F;
        place();
    }

    /** Мотор работает, пока за рулём кто-то есть. */
    static void keep(CarEntity c) {
        if (c.kind() == com.garage.Kind.VELO) return;                         // на велосипеде тихо
        Minecraft mc = Minecraft.getInstance();
        EngineSound[] e = (EngineSound[]) c.engine;
        if (c.driver() == null && !c.arrives() || mc.player == null || c.distanceToSqr(mc.player) > 60 * 60) {
            c.engine = null;
            return;
        }
        if (e == null || c.tickCount % 40 == 0 && !(mc.getSoundManager().isActive(e[0]) && mc.getSoundManager().isActive(e[1]))) {
            if (e != null) for (EngineSound s : e) s.stop();
            c.engine = e = new EngineSound[]{new EngineSound(c, false), new EngineSound(c, true)};
            for (EngineSound s : e) mc.getSoundManager().play(s);
        }
    }

    private void place() {
        var p = Deck.place(car, 0.7, 1.2);
        x = p.x;
        y = p.y;
        z = p.z;
    }

    @Override
    public void tick() {
        if (car.isRemoved() || !(car.engine instanceof EngineSound[] e) || e[high ? 1 : 0] != this) {
            volume *= 0.7F;                                                  // мотор глохнет, а не обрывается
            pitch *= 0.95F;
            if (volume < 0.02F || car.isRemoved()) stop();
            return;
        }
        place();
        float r = car.rpm, mix = Mth.clamp((r - 0.25F) / 0.45F, 0, 1);
        boolean in = Minecraft.getInstance().player != null && Minecraft.getInstance().player.getVehicle() == car;
        float v = high ? mix * (0.35F + 0.3F * r) : (1 - mix) * 0.5F + 0.12F;
        volume += (v * (in ? 0.6F : 1F) - volume) * 0.35F;
        pitch = (high ? 0.62F + r * 0.62F : 0.82F + r * 0.9F) * car.kind().engine;
    }

    @Override public boolean canStartSilent() { return true; }
}

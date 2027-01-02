package com.soundgarden.orchestra;

import com.soundgarden.Orchestra;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/** Аддон Soundgarden: Philharmonic — приносит модели, звуки, ноты и рецепты и включает оркестр в основном моде. */
@Mod(Philharmonic.ID)
public final class Philharmonic {
    public static final String ID = "soundgarden_philharmonic";

    public Philharmonic(IEventBus bus) { Orchestra.join(bus, Philharmonic.class); }
}

package com.gruppa.orkestr;

import com.gruppa.Orchestra;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/** Аддон «Группа: Оркестр»: приносит модели, звуки, ноты и рецепты и включает оркестр в основном моде. */
@Mod(Orkestr.ID)
public final class Orkestr {
    public static final String ID = "gruppa_orkestr";

    public Orkestr(IEventBus bus) { Orchestra.join(bus, Orkestr.class); }
}

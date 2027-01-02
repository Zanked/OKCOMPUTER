package com.cityvehicles.mixin;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Счётчик «парит в воздухе»: на крыше автобуса игрок не летает. */
@Mixin(ServerGamePacketListenerImpl.class)
public interface FloatAccessor {
    @Accessor("aboveGroundTickCount")
    void city_vehicles$floating(int ticks);
}

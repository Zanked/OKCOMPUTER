package com.cinematicspawn;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class Net {
    static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1").optional();                                  // без мода на той стороне игра просто идёт как обычно
        r.playToClient(Show.TYPE, Show.CODEC, (v, c) -> c.enqueueWork(() -> CinematicSpawn.CLIENT.show(v)));
        r.playToServer(Prefs.TYPE, Prefs.CODEC, (v, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer p) Stage.prefs(p, v); }));
        r.playToServer(Done.TYPE, Done.CODEC, (v, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer p) Stage.done(p); }));
    }

    private Net() {}
}

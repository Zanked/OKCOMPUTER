package com.gruppa.net;

import com.gruppa.Gruppa;
import com.gruppa.Stage;
import io.netty.buffer.ByteBuf;
import java.util.function.Consumer;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Живая игра по сети: каждый удар — несколько байт. Песни группы по сети не ходят вовсе. */
public final class Net {
    /** Встал в стойку, убрал инструмент, переключил режим. */
    public record Stance(boolean on, boolean real) implements CustomPacketPayload {
        public static final Type<Stance> TYPE = type("stance");
        static final StreamCodec<ByteBuf, Stance> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Stance::on, ByteBufCodecs.BOOL, Stance::real, Stance::new);
        @Override public Type<Stance> type() { return TYPE; }
    }

    /** Удар: чем, что и когда по часам играющего (мс) — чтобы у других сохранился его ритм. */
    public record Strike(int inst, int hit, int ms) implements CustomPacketPayload {
        public static final Type<Strike> TYPE = type("strike");
        static final StreamCodec<ByteBuf, Strike> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Strike::inst, ByteBufCodecs.VAR_INT, Strike::hit, ByteBufCodecs.INT, Strike::ms, Strike::new);
        @Override public Type<Strike> type() { return TYPE; }
    }

    public record StanceOf(int who, int inst, boolean real) implements CustomPacketPayload {
        public static final Type<StanceOf> TYPE = type("stance_of");
        static final StreamCodec<ByteBuf, StanceOf> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, StanceOf::who, ByteBufCodecs.VAR_INT, StanceOf::inst, ByteBufCodecs.BOOL, StanceOf::real, StanceOf::new);
        @Override public Type<StanceOf> type() { return TYPE; }
    }

    public record StrikeOf(int who, int inst, int hit, int ms) implements CustomPacketPayload {
        public static final Type<StrikeOf> TYPE = type("strike_of");
        static final StreamCodec<ByteBuf, StrikeOf> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, StrikeOf::who, ByteBufCodecs.VAR_INT, StrikeOf::inst, ByteBufCodecs.VAR_INT, StrikeOf::hit, ByteBufCodecs.INT, StrikeOf::ms, StrikeOf::new);
        @Override public Type<StrikeOf> type() { return TYPE; }
    }

    /** Приёмники клиента; ставит ClientSetup. */
    public static Consumer<StanceOf> onStance = s -> {};
    public static Consumer<StrikeOf> onStrike = s -> {};

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String n) { return new CustomPacketPayload.Type<>(Gruppa.id(n)); }

    public static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        r.playToServer(Stance.TYPE, Stance.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) Stage.stance(p, m.on(), m.real()); });
        r.playToServer(Strike.TYPE, Strike.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) Stage.strike(p, m); });
        r.playToClient(StanceOf.TYPE, StanceOf.CODEC, (m, c) -> onStance.accept(m));
        r.playToClient(StrikeOf.TYPE, StrikeOf.CODEC, (m, c) -> onStrike.accept(m));
    }

    private Net() {}
}

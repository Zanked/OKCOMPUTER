package com.gruppa.net;

import com.gruppa.Gruppa;
import com.gruppa.Stage;
import com.gruppa.block.AmpBlock;
import com.gruppa.block.AmpBlockEntity;
import io.netty.buffer.ByteBuf;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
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
        public static final Type<Stance> TYPE = kind("stance");
        static final StreamCodec<ByteBuf, Stance> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Stance::on, ByteBufCodecs.BOOL, Stance::real, Stance::new);
        @Override public Type<Stance> type() { return TYPE; }
    }

    /** Удар: чем, что и когда по часам играющего (мс) — чтобы у других сохранился его ритм. */
    public record Strike(int inst, int hit, int ms) implements CustomPacketPayload {
        public static final Type<Strike> TYPE = kind("strike");
        static final StreamCodec<ByteBuf, Strike> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Strike::inst, ByteBufCodecs.VAR_INT, Strike::hit, ByteBufCodecs.INT, Strike::ms, Strike::new);
        @Override public Type<Strike> type() { return TYPE; }
    }

    public record StanceOf(int who, int inst, boolean real) implements CustomPacketPayload {
        public static final Type<StanceOf> TYPE = kind("stance_of");
        static final StreamCodec<ByteBuf, StanceOf> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, StanceOf::who, ByteBufCodecs.VAR_INT, StanceOf::inst, ByteBufCodecs.BOOL, StanceOf::real, StanceOf::new);
        @Override public Type<StanceOf> type() { return TYPE; }
    }

    public record StrikeOf(int who, int inst, int hit, int ms) implements CustomPacketPayload {
        public static final Type<StrikeOf> TYPE = kind("strike_of");
        static final StreamCodec<ByteBuf, StrikeOf> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, StrikeOf::who, ByteBufCodecs.VAR_INT, StrikeOf::inst, ByteBufCodecs.VAR_INT, StrikeOf::hit, ByteBufCodecs.INT, StrikeOf::ms, StrikeOf::new);
        @Override public Type<StrikeOf> type() { return TYPE; }
    }

    /** Ручку усилителя покрутили колесом. */
    public record Turn(BlockPos at, int part, int dir) implements CustomPacketPayload {
        public static final Type<Turn> TYPE = kind("turn");
        static final StreamCodec<ByteBuf, Turn> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Turn::at, ByteBufCodecs.VAR_INT, Turn::part, ByteBufCodecs.VAR_INT, Turn::dir, Turn::new);
        @Override public Type<Turn> type() { return TYPE; }
    }

    /** Сменить характер барабанов, сидя за установкой. */
    public record KitSound() implements CustomPacketPayload {
        public static final Type<KitSound> TYPE = kind("kit_sound");
        static final StreamCodec<ByteBuf, KitSound> CODEC = StreamCodec.unit(new KitSound());
        @Override public Type<KitSound> type() { return TYPE; }
    }

    /** Сменить звук ближнего усилителя, не выпуская гитару из рук. */
    public record Sound(int dir) implements CustomPacketPayload {
        public static final Type<Sound> TYPE = kind("sound");
        static final StreamCodec<ByteBuf, Sound> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Sound::dir, Sound::new);
        @Override public Type<Sound> type() { return TYPE; }
    }

    /** Партия для портастудии: инструмент, темп, сколько тактов, сколько мс круга уже прошло, подряд «когда — что». */
    public record Tape(BlockPos at, int inst, int tempo, int bars, int phase, java.util.List<Integer> data) implements CustomPacketPayload {
        public static final Type<Tape> TYPE = kind("tape");
        static final StreamCodec<ByteBuf, Tape> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Tape::at, ByteBufCodecs.VAR_INT, Tape::inst, ByteBufCodecs.VAR_INT, Tape::tempo, ByteBufCodecs.VAR_INT, Tape::bars, ByteBufCodecs.VAR_INT, Tape::phase,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(com.gruppa.block.StudioBlockEntity.MAX_HITS * 2)), Tape::data, Tape::new);
        @Override public Type<Tape> type() { return TYPE; }
    }

    /** Пустить плёнку, не отходя от инструмента: новую партию пишут поверх. */
    public record Roll(BlockPos at) implements CustomPacketPayload {
        public static final Type<Roll> TYPE = kind("roll");
        static final StreamCodec<ByteBuf, Roll> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Roll::at, Roll::new);
        @Override public Type<Roll> type() { return TYPE; }
    }

    private static com.gruppa.block.StudioBlockEntity studio(ServerPlayer p, BlockPos at) {
        double far = com.gruppa.block.StudioBlockEntity.RANGE + 4;
        return !p.isSpectator() && p.position().distanceToSqr(at.getCenter()) < far * far && p.level().isLoaded(at) && p.level().getBlockEntity(at) instanceof com.gruppa.block.StudioBlockEntity t ? t : null;
    }

    private static void sound(ServerPlayer p, Sound m) {
        if (Math.abs(m.dir()) != 1 || !Stage.strings(p)) return;
        AmpBlockEntity a = Stage.amp(p.serverLevel(), p.position(), AmpBlockEntity.RANGE, false);
        if (a != null) a.use(AmpBlock.TONE, m.dir(), p);
    }

    private static void turn(ServerPlayer p, Turn m) {
        if (m.part() < AmpBlock.SONG || m.part() > AmpBlock.VOLUME || Math.abs(m.dir()) != 1 || p.isSpectator() || !p.canInteractWithBlock(m.at(), 1) || !p.level().isLoaded(m.at())) return;
        if (p.level().getBlockEntity(m.at()) instanceof AmpBlockEntity a) a.use(m.part(), m.dir(), p);
    }

    /** Приёмники клиента; ставит ClientSetup. */
    public static Consumer<StanceOf> onStance = s -> {};
    public static Consumer<StrikeOf> onStrike = s -> {};

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> kind(String n) { return new CustomPacketPayload.Type<>(Gruppa.id(n)); }

    public static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("6");
        r.playToServer(Stance.TYPE, Stance.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) Stage.stance(p, m.on(), m.real()); });
        r.playToServer(Strike.TYPE, Strike.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) Stage.strike(p, m); });
        r.playToServer(Turn.TYPE, Turn.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) turn(p, m); });
        r.playToServer(Sound.TYPE, Sound.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) sound(p, m); });
        r.playToServer(KitSound.TYPE, KitSound.CODEC, (m, c) -> { if (c.player().getVehicle() instanceof com.gruppa.entity.DrumKit k) k.nextSound(); });
        r.playToServer(Tape.TYPE, Tape.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p && studio(p, m.at()) instanceof com.gruppa.block.StudioBlockEntity t) t.store(m, p); });
        r.playToServer(Roll.TYPE, Roll.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p && studio(p, m.at()) instanceof com.gruppa.block.StudioBlockEntity t) t.roll(true); });
        r.playToClient(StanceOf.TYPE, StanceOf.CODEC, (m, c) -> onStance.accept(m));
        r.playToClient(StrikeOf.TYPE, StrikeOf.CODEC, (m, c) -> onStrike.accept(m));
    }

    private Net() {}
}

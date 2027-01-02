package com.soundgarden.net;

import com.soundgarden.Soundgarden;
import com.soundgarden.Stage;
import com.soundgarden.block.AmpBlock;
import com.soundgarden.block.AmpBlockEntity;
import com.soundgarden.block.DeskBlockEntity;
import com.soundgarden.block.PodiumBlock;
import com.soundgarden.block.PodiumBlockEntity;
import com.soundgarden.item.InstrumentItem;
import com.soundgarden.music.Hit;
import com.soundgarden.music.Tune;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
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

    /** Трюк на сцене: какой и насколько растянут под темп, проценты. */
    public record Trick(int what, int pace) implements CustomPacketPayload {
        public static final Type<Trick> TYPE = kind("trick");
        static final StreamCodec<ByteBuf, Trick> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Trick::what, ByteBufCodecs.VAR_INT, Trick::pace, Trick::new);
        @Override public Type<Trick> type() { return TYPE; }
    }

    public record TrickOf(int who, int what, int pace) implements CustomPacketPayload {
        public static final Type<TrickOf> TYPE = kind("trick_of");
        static final StreamCodec<ByteBuf, TrickOf> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, TrickOf::who, ByteBufCodecs.VAR_INT, TrickOf::what, ByteBufCodecs.VAR_INT, TrickOf::pace, TrickOf::new);
        @Override public Type<TrickOf> type() { return TYPE; }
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

    /** Начать или остановить ближний пульт взмахом палочки. */
    public record Conduct() implements CustomPacketPayload {
        public static final Type<Conduct> TYPE = kind("conduct");
        static final StreamCodec<ByteBuf, Conduct> CODEC = StreamCodec.unit(new Conduct());
        @Override public Type<Conduct> type() { return TYPE; }
    }

    /** Партия для портастудии: инструмент, темп, сколько тактов, сколько мс круга уже прошло, подряд «когда — что». */
    public record Tape(BlockPos at, int inst, int tempo, int bars, int phase, java.util.List<Integer> data) implements CustomPacketPayload {
        public static final Type<Tape> TYPE = kind("tape");
        static final StreamCodec<ByteBuf, Tape> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Tape::at, ByteBufCodecs.VAR_INT, Tape::inst, ByteBufCodecs.VAR_INT, Tape::tempo, ByteBufCodecs.VAR_INT, Tape::bars, ByteBufCodecs.VAR_INT, Tape::phase,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(com.soundgarden.block.StudioBlockEntity.MAX_HITS * 2)), Tape::data, Tape::new);
        @Override public Type<Tape> type() { return TYPE; }
    }

    /** Пустить плёнку, не отходя от инструмента: новую партию пишут поверх. */
    public record Roll(BlockPos at) implements CustomPacketPayload {
        public static final Type<Roll> TYPE = kind("roll");
        static final StreamCodec<ByteBuf, Roll> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Roll::at, Roll::new);
        @Override public Type<Roll> type() { return TYPE; }
    }

    // ---------------------------------------------------------------- своя музыка
    private static final StreamCodec<ByteBuf, Tune> TUNE = StreamCodec.composite(ByteBufCodecs.stringUtf8(40), Tune::id, ByteBufCodecs.stringUtf8(64), Tune::title, ByteBufCodecs.VAR_INT, Tune::ms, ByteBufCodecs.BOOL, Tune::notes, Tune::new);

    /** Сервер спрашивает игрока: какая у тебя следующая музыка после этой? enter — только подошли к его полке. */
    public record Ask(BlockPos at, String now, int dir, boolean enter) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = kind("ask");
        static final StreamCodec<ByteBuf, Ask> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Ask::at, ByteBufCodecs.stringUtf8(40), Ask::now, ByteBufCodecs.VAR_INT, Ask::dir, ByteBufCodecs.BOOL, Ask::enter, Ask::new);
        @Override public Type<Ask> type() { return TYPE; }
    }

    /** Ответ: вот эта; пусто — больше нет. */
    public record Pick(BlockPos at, int dir, Optional<Tune> tune) implements CustomPacketPayload {
        public static final Type<Pick> TYPE = kind("pick");
        static final StreamCodec<ByteBuf, Pick> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Pick::at, ByteBufCodecs.VAR_INT, Pick::dir, ByteBufCodecs.optional(TUNE), Pick::tune, Pick::new);
        @Override public Type<Pick> type() { return TYPE; }
    }

    /** Выбор из списка: что играть (см. DeskBlockEntity.choose), что потом и какая своя музыка. */
    public record Choose(BlockPos at, int what, int order, Optional<Tune> tune) implements CustomPacketPayload {
        public static final Type<Choose> TYPE = kind("choose");
        static final StreamCodec<ByteBuf, Choose> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Choose::at, ByteBufCodecs.VAR_INT, Choose::what, ByteBufCodecs.VAR_INT, Choose::order, ByteBufCodecs.optional(TUNE), Choose::tune, Choose::new);
        @Override public Type<Choose> type() { return TYPE; }
    }

    /** Нужен файл: игроку — от сервера, серверу — от хозяина. */
    public record Want(String id, boolean notes) implements CustomPacketPayload {
        public static final Type<Want> TYPE = kind("want");
        static final StreamCodec<ByteBuf, Want> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(40), Want::id, ByteBufCodecs.BOOL, Want::notes, Want::new);
        @Override public Type<Want> type() { return TYPE; }
    }

    /** Кусок файла; total 0 — такого файла нет. */
    public record Chunk(String id, int total, int from, byte[] data) implements CustomPacketPayload {
        public static final int SIZE = 24000;
        public static final Type<Chunk> TYPE = kind("chunk");
        static final StreamCodec<ByteBuf, Chunk> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(40), Chunk::id, ByteBufCodecs.VAR_INT, Chunk::total, ByteBufCodecs.VAR_INT, Chunk::from, ByteBufCodecs.byteArray(SIZE), Chunk::data, Chunk::new);
        @Override public Type<Chunk> type() { return TYPE; }

        public static Chunk of(String id, byte[] all, int from) { return new Chunk(id, all.length, from, java.util.Arrays.copyOfRange(all, from, Math.min(all.length, from + SIZE))); }
    }

    private static com.soundgarden.block.StudioBlockEntity studio(ServerPlayer p, BlockPos at) {
        double far = com.soundgarden.block.StudioBlockEntity.RANGE + 4;
        return !p.isSpectator() && p.position().distanceToSqr(at.getCenter()) < far * far && p.level().isLoaded(at) && p.level().getBlockEntity(at) instanceof com.soundgarden.block.StudioBlockEntity t ? t : null;
    }

    private static void sound(ServerPlayer p, Sound m) {
        if (Math.abs(m.dir()) != 1 || !Stage.strings(p)) return;
        AmpBlockEntity a = Stage.amp(p.serverLevel(), p.position(), AmpBlockEntity.RANGE, false);
        if (a != null) a.use(AmpBlock.TONE, m.dir(), p);
    }

    /** Усилитель или пульт, до которого игрок дотягивается. */
    private static DeskBlockEntity desk(ServerPlayer p, BlockPos at, double more) {
        return !p.isSpectator() && p.level().isLoaded(at) && p.level().getBlockEntity(at) instanceof DeskBlockEntity d && (p.canInteractWithBlock(at, more) || more > 1 && Stage.remote(p, at)) ? d : null;
    }

    private static void turn(ServerPlayer p, Turn m) {
        if (Math.abs(m.dir()) != 1) return;
        DeskBlockEntity d = desk(p, m.at(), 1);
        if (d instanceof AmpBlockEntity a && m.part() == AmpBlock.VOLUME) a.loud(m.dir(), p);
        else if (d instanceof AmpBlockEntity a && m.part() >= AmpBlock.SONG && m.part() < AmpBlock.VOLUME) a.use(m.part(), m.dir(), p);
        else if (d instanceof com.soundgarden.block.SpeakerBlockEntity s && m.part() == AmpBlock.VOLUME) s.loud(m.dir(), p);
        else if (d instanceof PodiumBlockEntity a && m.part() == PodiumBlock.NEXT) a.use(PodiumBlock.NEXT, m.dir(), p);
    }

    /** Дирижёр взмахнул палочкой: ближний пульт начинает или замолкает. */
    private static void conduct(ServerPlayer p) {
        if (InstrumentItem.kind(p.getMainHandItem()) != Hit.BATON || p.isSpectator()) return;
        if (Stage.desk(p.serverLevel(), p.position(), false, true) instanceof PodiumBlockEntity a) a.use(PodiumBlock.PLAY, 1, p);
        else p.displayClientMessage(Component.translatable("msg.soundgarden.no_podium"), true);
    }

    private static void choose(ServerPlayer p, Choose m) {
        Tune t = m.tune().orElse(null);
        DeskBlockEntity d = desk(p, m.at(), 6);
        if (d == null || t != null && !t.ok()) return;
        if (t != null) Files.owns(p, t);
        d.choose(m.what(), t, m.order(), p);
    }

    private static void pick(ServerPlayer p, Pick m) {
        Tune t = m.tune().orElse(null);
        DeskBlockEntity d = desk(p, m.at(), 24);                            // следующую песню спрашивают и у того, кто отошёл
        if (d == null || Math.abs(m.dir()) > 1 || t != null && !t.ok()) return;
        if (t != null) Files.owns(p, t);
        d.pick(t, m.dir());
    }

    /** Приёмники клиента; ставит ClientSetup. */
    public static Consumer<StanceOf> onStance = s -> {};
    public static Consumer<StrikeOf> onStrike = s -> {};
    public static Consumer<TrickOf> onTrick = s -> {};
    public static Consumer<Ask> onAsk = s -> {};
    public static Consumer<Want> onWant = s -> {};
    public static Consumer<Chunk> onChunk = s -> {};

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> kind(String n) { return new CustomPacketPayload.Type<>(Soundgarden.id(n)); }

    public static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("11");
        r.playToServer(Stance.TYPE, Stance.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) Stage.stance(p, m.on(), m.real()); });
        r.playToServer(Strike.TYPE, Strike.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) Stage.strike(p, m); });
        r.playToServer(Turn.TYPE, Turn.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) turn(p, m); });
        r.playToServer(Sound.TYPE, Sound.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) sound(p, m); });
        r.playToServer(KitSound.TYPE, KitSound.CODEC, (m, c) -> { if (c.player().getVehicle() instanceof com.soundgarden.entity.DrumKit k) k.nextSound(); });
        r.playToServer(Tape.TYPE, Tape.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p && studio(p, m.at()) instanceof com.soundgarden.block.StudioBlockEntity t) t.store(m, p); });
        r.playToServer(Roll.TYPE, Roll.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p && studio(p, m.at()) instanceof com.soundgarden.block.StudioBlockEntity t) t.roll(true); });
        r.playToServer(Conduct.TYPE, Conduct.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) conduct(p); });
        r.playToServer(Pick.TYPE, Pick.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) pick(p, m); });
        r.playToServer(Choose.TYPE, Choose.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) choose(p, m); });
        r.playBidirectional(Want.TYPE, Want.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) Files.want(p, m.id()); else onWant.accept(m); });
        r.playBidirectional(Chunk.TYPE, Chunk.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) Files.take(p, m); else onChunk.accept(m); });
        r.playToServer(Trick.TYPE, Trick.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) Stage.trick(p, m); });
        r.playToClient(TrickOf.TYPE, TrickOf.CODEC, (m, c) -> onTrick.accept(m));
        r.playToClient(Ask.TYPE, Ask.CODEC, (m, c) -> onAsk.accept(m));
        r.playToClient(StanceOf.TYPE, StanceOf.CODEC, (m, c) -> onStance.accept(m));
        r.playToClient(StrikeOf.TYPE, StrikeOf.CODEC, (m, c) -> onStrike.accept(m));
    }

    private Net() {}
}

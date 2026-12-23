package com.zanked.dancearcade.network;

import com.zanked.dancearcade.DanceArcadeMod;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Короткое сообщение о движении (шайба, клешня): десятки байт тем, кто рядом, — вместо полного состояния блока
 * всем вокруг двадцать раз в секунду.
 */
public record LivePayload(BlockPos pos, byte[] data) implements CustomPacketPayload {
    public static final Type<LivePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "live"));
    public static final StreamCodec<ByteBuf, LivePayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, LivePayload::pos,
            ByteBufCodecs.byteArray(256), LivePayload::data,
            LivePayload::new);
    private static final double RANGE = 48;

    /** Блок, у которого что-то плавно движется. */
    public interface Live {
        void writeLive(FriendlyByteBuf out);
        void readLive(FriendlyByteBuf in);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    /** Отправляет движение, если с прошлого раза что-то изменилось; возвращает то, что считать «прошлым разом». */
    public static <T extends BlockEntity & Live> byte[] send(T be, byte[] last) {
        if (!(be.getLevel() instanceof ServerLevel level)) return last;
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer(48));
        be.writeLive(buf);
        byte[] now = new byte[buf.readableBytes()];
        buf.readBytes(now);
        buf.release();
        if (java.util.Arrays.equals(now, last)) return last;
        BlockPos p = be.getBlockPos();
        PacketDistributor.sendToPlayersNear(level, null, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, RANGE, new LivePayload(p, now));
        return now;
    }

    public static void handleOnClient(LivePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            var level = context.player().level();
            if (level.isLoaded(payload.pos()) && level.getBlockEntity(payload.pos()) instanceof Live live)
                live.readLive(new FriendlyByteBuf(Unpooled.wrappedBuffer(payload.data())));
        });
    }
}

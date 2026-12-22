package com.retrotech.games;

import com.retrotech.block.ComputerBlockEntity;
import com.retrotech.games.bombers.Rooms;
import com.retrotech.net.ModNetwork;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** «Бомберы» по сети: почта между игрой на компьютере и комнатами на сервере. Что внутри сообщений, знают только {@link Rooms} и сама игра. */
public final class BombersNet {
    /** От игрока: компьютер, за которым он сидит, и сообщение игры. */
    public record Up(BlockPos pos, byte[] data) implements CustomPacketPayload {
        public static final Type<Up> TYPE = new Type<>(RetroGames.id("bombers_up"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Up> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Up::pos, ByteBufCodecs.byteArray(64), Up::data, Up::new);

        @Override
        public Type<Up> type() {
            return TYPE;
        }
    }

    /** Игроку от сервера. */
    public record Down(byte[] data) implements CustomPacketPayload {
        public static final Type<Down> TYPE = new Type<>(RetroGames.id("bombers_down"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Down> CODEC = StreamCodec.composite(ByteBufCodecs.byteArray(1 << 19), Down::data, Down::new);

        @Override
        public Type<Down> type() {
            return TYPE;
        }
    }

    /** Почта клиента: игра забирает её каждый кадр. Пока игра закрыта, письма не копятся. */
    private static final Queue<byte[]> INBOX = new ConcurrentLinkedQueue<>();
    private static volatile boolean open;

    private static final Map<MinecraftServer, Rooms> ROOMS = new WeakHashMap<>();

    static void register(PayloadRegistrar r) {
        r.playToServer(Up.TYPE, Up.CODEC, (p, ctx) -> ctx.enqueueWork(() -> receive(p, ctx)));
        r.playToClient(Down.TYPE, Down.CODEC, (p, ctx) -> {
            if (open) INBOX.add(p.data());
        });
    }

    static void events() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            Rooms r = ROOMS.get(e.getServer());
            if (r != null) r.tick();
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            Rooms r = e.getEntity().getServer() == null ? null : ROOMS.get(e.getEntity().getServer());
            if (r != null) r.gone(e.getEntity().getUUID());
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> ROOMS.remove(e.getServer()));
    }

    // ------------------------------------------------------------------ сервер
    private static void receive(Up p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player) || player.getServer() == null) return;
        if (Rooms.needsComputer(p.data) && !atGame(ctx, p.pos)) return;
        ROOMS.computeIfAbsent(player.getServer(), BombersNet::rooms).receive(player.getUUID(), player.getGameProfile().getName(), p.data);
    }

    /** Сидит ли игрок за компьютером, в дисководе которого лежит эта игра. */
    private static boolean atGame(IPayloadContext ctx, BlockPos pos) {
        return ModNetwork.nearComputer(ctx, pos) != null && ctx.player().level().getBlockEntity(pos) instanceof ComputerBlockEntity be
                && be.disc().getItem() instanceof DiscItem disc && disc.program(be.disc()).equals(RetroGames.BOMBERS);
    }

    private static Rooms rooms(MinecraftServer server) {
        return new Rooms(new Rooms.Wire() {
            @Override
            public void send(UUID to, byte[] msg) {
                ServerPlayer p = server.getPlayerList().getPlayer(to);
                if (p != null) PacketDistributor.sendToPlayer(p, new Down(msg));
            }

            @Override
            public void invite(UUID from, int mode) {
                ServerPlayer p = server.getPlayerList().getPlayer(from);
                if (p != null) server.getPlayerList().broadcastSystemMessage(Component.translatable("retrotech_games.invite.bombers", p.getDisplayName(),
                        Component.translatable("retrotech_games.bombers.mode." + mode)).withStyle(ChatFormatting.GOLD), false);
            }
        }, System.nanoTime());
    }

    // ------------------------------------------------------------------ клиент
    /** Игра открылась или закрылась. */
    public static void open(boolean on) {
        open = on;
        INBOX.clear();
    }

    public static byte[] poll() {
        return INBOX.poll();
    }

    private BombersNet() {}
}

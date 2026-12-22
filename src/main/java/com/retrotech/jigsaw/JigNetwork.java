package com.retrotech.jigsaw;

import com.retrotech.RetroTech;
import com.retrotech.client.ClientAccess;
import com.retrotech.registry.ModItems;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * «Пазлы» по сети: столы друзей, времена пазла дня, свои картинки и картины на стену. Сервер ничему не верит на слово:
 * проверяет картинку, длины и частоту; сами ходы считает {@link JigRooms}.
 */
@EventBusSubscriber(modid = RetroTech.MODID)
public final class JigNetwork {
    public static final int LIST = 0, JOIN = 1, LEAVE = 2, LIFT = 3, MOVE = 4, DROP = 5, TRAY = 6, DAY = 7, DAY_DONE = 8, WANT = 9, CREATE = 10, HANG = 11;
    public static final int CHUNK = 28_000;
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, name));
    }

    // ------------------------------------------------------------------ клиент → сервер
    /** Любое действие: числа и строки по смыслу op. */
    public record OpP(int op, int a, int b, int c, int d, long e, String s, String t, String u) implements CustomPacketPayload {
        public static final Type<OpP> TYPE = id("jig_op");
        public static final StreamCodec<FriendlyByteBuf, OpP> CODEC = StreamCodec.of((b, p) -> {
            b.writeByte(p.op);
            b.writeVarInt(p.a);
            b.writeVarInt(p.b);
            b.writeVarInt(p.c);
            b.writeVarInt(p.d);
            b.writeLong(p.e);
            b.writeUtf(p.s, 64);
            b.writeUtf(p.t, 80);
            b.writeUtf(p.u, 4096);
        }, b -> new OpP(b.readByte(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readLong(), b.readUtf(64), b.readUtf(80), b.readUtf(4096)));
        @Override public Type<OpP> type() { return TYPE; }

        public static OpP of(int op, int a, int b, int c, int d) {
            return new OpP(op, a, b, c, d, 0, "", "", "");
        }
    }

    /** Кусок файла картинки; parts = 0 — такой картинки нет. */
    private static void writePic(FriendlyByteBuf b, String hash, int part, int parts, byte[] data) {
        b.writeUtf(hash, 32);
        b.writeVarInt(part);
        b.writeVarInt(parts);
        b.writeByteArray(data);
    }

    public record UpP(String hash, int part, int parts, byte[] data) implements CustomPacketPayload {
        public static final Type<UpP> TYPE = id("jig_up");
        public static final StreamCodec<FriendlyByteBuf, UpP> CODEC = StreamCodec.of((b, p) -> writePic(b, p.hash, p.part, p.parts, p.data),
                b -> new UpP(b.readUtf(32), b.readVarInt(), b.readVarInt(), b.readByteArray(CHUNK)));
        @Override public Type<UpP> type() { return TYPE; }
    }

    // ------------------------------------------------------------------ сервер → клиент
    public record DownP(String hash, int part, int parts, byte[] data) implements CustomPacketPayload {
        public static final Type<DownP> TYPE = id("jig_down");
        public static final StreamCodec<FriendlyByteBuf, DownP> CODEC = StreamCodec.of((b, p) -> writePic(b, p.hash, p.part, p.parts, p.data),
                b -> new DownP(b.readUtf(32), b.readVarInt(), b.readVarInt(), b.readByteArray(CHUNK)));
        @Override public Type<DownP> type() { return TYPE; }
    }

    public record RoomsP(List<JigRooms.Info> list) implements CustomPacketPayload {
        public static final Type<RoomsP> TYPE = id("jig_rooms");
        public static final StreamCodec<FriendlyByteBuf, RoomsP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.list.size());
            for (JigRooms.Info i : p.list) {
                b.writeVarInt(i.id());
                b.writeUtf(i.pic(), 64);
                b.writeUtf(i.title(), 80);
                b.writeUtf(i.host(), 64);
                b.writeByte(i.size());
                b.writeVarInt(i.placed());
                b.writeVarInt(i.players());
                b.writeBoolean(i.mine());
            }
        }, b -> {
            int n = Math.min(b.readVarInt(), 64);
            List<JigRooms.Info> l = new ArrayList<>(n);
            for (int i = 0; i < n; i++) l.add(new JigRooms.Info(b.readVarInt(), b.readUtf(64), b.readUtf(80), b.readUtf(64), b.readByte(), b.readVarInt(), b.readVarInt(), b.readBoolean()));
            return new RoomsP(l);
        });
        @Override public Type<RoomsP> type() { return TYPE; }
    }

    public record StateP(JigRooms.State s) implements CustomPacketPayload {
        public static final Type<StateP> TYPE = id("jig_state");
        public static final StreamCodec<FriendlyByteBuf, StateP> CODEC = StreamCodec.of((b, p) -> {
            JigRooms.State s = p.s;
            b.writeVarInt(s.room());
            b.writeUtf(s.pic(), 64);
            b.writeUtf(s.title(), 80);
            b.writeByte(s.size());
            b.writeLong(s.seed());
            b.writeUtf(s.board(), 4096);
            b.writeVarLong(s.ms());
            b.writeVarInt(s.ack());
            b.writeVarInt(s.who().size());
            for (JigRooms.Who w : s.who()) {
                b.writeUUID(w.id());
                b.writeUtf(w.name(), 64);
                b.writeVarInt(w.put());
                b.writeVarInt(w.hold() + 1);
            }
        }, b -> {
            int room = b.readVarInt();
            String pic = b.readUtf(64), title = b.readUtf(80);
            int size = b.readByte();
            long seed = b.readLong();
            String board = b.readUtf(4096);
            long ms = b.readVarLong();
            int ack = b.readVarInt(), n = Math.min(b.readVarInt(), JigRooms.MAX_PLAYERS);
            List<JigRooms.Who> l = new ArrayList<>(n);
            for (int i = 0; i < n; i++) l.add(new JigRooms.Who(b.readUUID(), b.readUtf(64), b.readVarInt(), b.readVarInt() - 1));
            return new StateP(new JigRooms.State(room, pic, title, size, seed, board, ms, ack, l));
        });
        @Override public Type<StateP> type() { return TYPE; }
    }

    public record MovesP(int room, List<JigRooms.Move> list) implements CustomPacketPayload {
        public static final Type<MovesP> TYPE = id("jig_moves");
        public static final StreamCodec<FriendlyByteBuf, MovesP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.room);
            b.writeVarInt(p.list.size());
            for (JigRooms.Move m : p.list) {
                b.writeUUID(m.id());
                b.writeShort(m.x());
                b.writeShort(m.y());
                b.writeShort(m.piece());
                b.writeShort(m.ox());
                b.writeShort(m.oy());
            }
        }, b -> {
            int room = b.readVarInt(), n = Math.min(b.readVarInt(), JigRooms.MAX_PLAYERS);
            List<JigRooms.Move> l = new ArrayList<>(n);
            for (int i = 0; i < n; i++) l.add(new JigRooms.Move(b.readUUID(), b.readShort(), b.readShort(), b.readShort(), b.readShort(), b.readShort()));
            return new MovesP(room, l);
        });
        @Override public Type<MovesP> type() { return TYPE; }
    }

    /** Короткие ответы: 0 — стола нет, 1 — картина готова, 2 — картину не напечатать. */
    public record NoteP(int code) implements CustomPacketPayload {
        public static final Type<NoteP> TYPE = id("jig_note");
        public static final StreamCodec<FriendlyByteBuf, NoteP> CODEC = StreamCodec.of((b, p) -> b.writeByte(p.code), b -> new NoteP(b.readByte()));
        @Override public Type<NoteP> type() { return TYPE; }
    }

    /** Кто-то зовёт к своему столу. */
    public record InviteP(String name, String pic, String title) implements CustomPacketPayload {
        public static final Type<InviteP> TYPE = id("jig_invite");
        public static final StreamCodec<FriendlyByteBuf, InviteP> CODEC = StreamCodec.of((b, p) -> {
            b.writeUtf(p.name, 64);
            b.writeUtf(p.pic, 64);
            b.writeUtf(p.title, 80);
        }, b -> new InviteP(b.readUtf(64), b.readUtf(64), b.readUtf(80)));
        @Override public Type<InviteP> type() { return TYPE; }
    }

    public record DayP(long day, List<JigStore.Time> list) implements CustomPacketPayload {
        public static final Type<DayP> TYPE = id("jig_day");
        public static final StreamCodec<FriendlyByteBuf, DayP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarLong(p.day);
            b.writeVarInt(p.list.size());
            for (JigStore.Time t : p.list) {
                b.writeUUID(t.id());
                b.writeUtf(t.name(), 64);
                b.writeVarLong(t.ms());
            }
        }, b -> {
            long day = b.readVarLong();
            int n = Math.min(b.readVarInt(), 16);
            List<JigStore.Time> l = new ArrayList<>(n);
            for (int i = 0; i < n; i++) l.add(new JigStore.Time(b.readUUID(), b.readUtf(64), b.readVarLong()));
            return new DayP(day, l);
        });
        @Override public Type<DayP> type() { return TYPE; }
    }

    public static void register(PayloadRegistrar r) {
        r.playToServer(OpP.TYPE, OpP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onOp(p, ctx)));
        r.playToServer(UpP.TYPE, UpP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onUp(p, ctx)));
        r.playToClient(DownP.TYPE, DownP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> ClientAccess.jigsaw(p)));
        r.playToClient(RoomsP.TYPE, RoomsP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> ClientAccess.jigsaw(p)));
        r.playToClient(StateP.TYPE, StateP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> ClientAccess.jigsaw(p)));
        r.playToClient(MovesP.TYPE, MovesP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> ClientAccess.jigsaw(p)));
        r.playToClient(NoteP.TYPE, NoteP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> ClientAccess.jigsaw(p)));
        r.playToClient(InviteP.TYPE, InviteP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> ClientAccess.jigsaw(p)));
        r.playToClient(DayP.TYPE, DayP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> ClientAccess.jigsaw(p)));
    }

    // ------------------------------------------------------------------ сервер
    private static MinecraftServer server;
    private static JigRooms rooms;
    private static final Map<UUID, Limit> LIMITS = new HashMap<>();

    /** Сколько игрок шлёт за последнюю секунду и файл, который он сейчас загружает. */
    private static final class Limit {
        int tick, ops, hangAt = -999, wants;
        String hash = "";
        int next;
        ByteArrayOutputStream buf;
    }

    private static JigRooms rooms(MinecraftServer s) {
        if (rooms == null || server != s) {
            server = s;
            LIMITS.clear();
            rooms = new JigRooms(new JigRooms.Wire() {
                private void send(UUID to, CustomPacketPayload p) {
                    ServerPlayer q = s.getPlayerList().getPlayer(to);
                    if (q != null) PacketDistributor.sendToPlayer(q, p);
                }

                @Override public void rooms(UUID to, List<JigRooms.Info> list) { send(to, new RoomsP(list)); }
                @Override public void state(UUID to, JigRooms.State q) { send(to, new StateP(q)); }
                @Override public void moves(UUID to, int room, List<JigRooms.Move> l) { send(to, new MovesP(room, l)); }
                @Override public void gone(UUID to) { send(to, new NoteP(0)); }
            });
        }
        return rooms;
    }

    private static Limit limit(ServerPlayer p) {
        Limit l = LIMITS.computeIfAbsent(p.getUUID(), u -> new Limit());
        int now = p.server.getTickCount();
        if (now - l.tick >= 20 || now < l.tick) {
            l.tick = now;
            l.ops = l.wants = 0;
        }
        return l;
    }

    private static String clean(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) if (c >= ' ' && c != '§' && b.length() < 40) b.append(c);
        return b.toString().strip();
    }

    private static void onOp(OpP p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer me)) return;
        JigRooms r = rooms(me.server);
        Limit l = limit(me);
        if (++l.ops > 200) return;                                          // мышь столько не наделает
        UUID id = me.getUUID();
        String name = me.getGameProfile().getName();
        switch (p.op) {
            case LIST -> r.list(id);
            case JOIN -> r.join(id, name, p.a);
            case LEAVE -> r.leave(id);
            case LIFT -> r.lift(id, p.a, p.b, p.c, p.d);
            case MOVE -> r.move(id, p.a, p.b, p.c, p.d);
            case DROP -> r.drop(id, p.a, p.b, p.c);
            case TRAY -> r.tray(id, p.a, p.b);
            case DAY, DAY_DONE -> {
                JigStore st = JigStore.get(me.server);
                if (p.op == DAY_DONE) st.done(id, name, p.e, p.a);
                PacketDistributor.sendToPlayer(me, new DayP(p.e, st.top(p.e)));
            }
            case WANT -> {
                if (++l.wants <= 40) send(me, p.s);
            }
            case CREATE -> {
                if (p.a < 0 || p.a >= JigBoard.SIZES.length || !known(me.server, p.s)) {
                    PacketDistributor.sendToPlayer(me, new NoteP(0));
                    return;
                }
                String title = clean(p.t);
                if (r.create(id, name, p.s, title, p.a, p.e, p.u, p.b) < 0) return;
                for (ServerPlayer q : me.server.getPlayerList().getPlayers()) if (q != me) PacketDistributor.sendToPlayer(q, new InviteP(name, p.s, title));
            }
            case HANG -> {
                int now = me.server.getTickCount();
                boolean ok = p.a >= 0 && p.a < JigBoard.SIZES.length && known(me.server, p.s) && Math.abs(now - l.hangAt) > 30;
                if (ok) {
                    l.hangAt = now;
                    ItemStack st = PictureItem.of(ModItems.PICTURE.get(), new Picture(p.s, clean(p.t), p.a, p.e));
                    if (!me.getInventory().add(st)) me.drop(st, false);
                }
                PacketDistributor.sendToPlayer(me, new NoteP(ok ? 1 : 2));
            }
            default -> {}
        }
    }

    // ------------------------------------------------------------------ картинки игроков
    private static Path dir(MinecraftServer s) {
        return s.getWorldPath(LevelResource.ROOT).resolve("retrotech_jigsaw");
    }

    private static boolean known(MinecraftServer s, String pic) {
        return JigBoard.isPic(pic) && (pic.startsWith("b:") || Files.exists(dir(s).resolve(pic.substring(2) + ".png")));
    }

    private static void onUp(UpP p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer me) || !JigBoard.isHash(p.hash)) return;
        Limit l = limit(me);
        if (++l.ops > 200) return;
        if (p.part == 0) {
            l.hash = p.hash;
            l.next = 0;
            l.buf = new ByteArrayOutputStream();
        }
        if (l.buf == null || !p.hash.equals(l.hash) || p.part != l.next || p.parts > JigBoard.MAX_BYTES / CHUNK + 1) {
            l.buf = null;
            return;
        }
        l.next++;
        l.buf.writeBytes(p.data);
        if (l.buf.size() > JigBoard.MAX_BYTES) l.buf = null;
        if (l.buf == null || l.next < p.parts) return;
        byte[] d = l.buf.toByteArray();
        l.buf = null;
        if (!JigBoard.good(d) || !JigBoard.hash(d).equals(p.hash)) return;
        try {
            Path f = dir(me.server).resolve(p.hash + ".png");
            if (Files.exists(f)) return;
            Files.createDirectories(f.getParent());
            Files.write(f, d);
        } catch (Exception e) {
            LOG.warn("jigsaw picture of {} not saved: {}", me.getGameProfile().getName(), e.toString());
        }
    }

    private static void send(ServerPlayer to, String hash) {
        byte[] d = null;
        try {
            if (JigBoard.isHash(hash)) d = Files.readAllBytes(dir(to.server).resolve(hash + ".png"));
        } catch (Exception e) {
            // нет такой — так и скажем
        }
        if (d == null) {
            PacketDistributor.sendToPlayer(to, new DownP(hash.length() > 32 ? "" : hash, 0, 0, new byte[0]));
            return;
        }
        List<byte[]> l = split(d);
        for (int i = 0; i < l.size(); i++) PacketDistributor.sendToPlayer(to, new DownP(hash, i, l.size(), l.get(i)));
    }

    public static List<byte[]> split(byte[] d) {
        List<byte[]> l = new ArrayList<>();
        for (int i = 0; i < d.length; i += CHUNK) l.add(java.util.Arrays.copyOfRange(d, i, Math.min(d.length, i + CHUNK)));
        return l;
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (rooms != null && server == event.getServer()) rooms.tick();
    }

    @SubscribeEvent
    public static void onLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (rooms != null) rooms.leave(event.getEntity().getUUID());
        LIMITS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent event) {
        rooms = null;
        server = null;
        LIMITS.clear();
    }

    private JigNetwork() {}
}

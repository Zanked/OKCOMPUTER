package com.retrotech.apps;

import com.retrotech.RetroTech;
import com.retrotech.apps.AppData.Letter;
import com.retrotech.apps.AppData.Txn;
import com.retrotech.block.ComputerBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Пакеты банка, почты и погоды. Сервер проверяет всё сам: расстояние до компьютера, суммы, предметы, частоту. */
@EventBusSubscriber(modid = RetroTech.MODID)
public final class AppsNet {
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> key(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, name));
    }

    private static final UUID NONE = new UUID(0, 0);
    private static final double MAX_DIST_SQ = 8 * 8;

    // ================================================================== банк
    public record BankOpP(int op, long amount, UUID to, String note, BlockPos pos) implements CustomPacketPayload {
        public static final int SYNC = AppData.B_SYNC, DEPOSIT = AppData.B_DEPOSIT, WITHDRAW = AppData.B_WITHDRAW, SEND = AppData.B_SEND,
                TO_SAVINGS = AppData.B_TO_SAVINGS, FROM_SAVINGS = AppData.B_FROM_SAVINGS;
        public static final Type<BankOpP> TYPE = key("bank_op");
        public static final StreamCodec<FriendlyByteBuf, BankOpP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.op);
            b.writeVarLong(p.amount);
            b.writeUUID(p.to != null ? p.to : NONE);
            b.writeUtf(p.note != null ? p.note : "", 256);
            b.writeBlockPos(p.pos);
        }, b -> {
            int op = b.readVarInt();
            long amount = b.readVarLong();
            UUID to = b.readUUID();
            return new BankOpP(op, amount, to.equals(NONE) ? null : to, b.readUtf(256), b.readBlockPos());
        });
        @Override public Type<BankOpP> type() { return TYPE; }
    }

    /** Счёт; result/op — ответ на последнее действие (−1 — просто обновление). */
    public record BankSyncP(AppData.Bank bank, int result, int op) implements CustomPacketPayload {
        public static final Type<BankSyncP> TYPE = key("bank_sync");
        public static final StreamCodec<FriendlyByteBuf, BankSyncP> CODEC = StreamCodec.of((b, p) -> {
            AppData.Bank k = p.bank;
            b.writeVarLong(k.balance());
            b.writeVarLong(k.savings());
            b.writeVarLong(k.earned());
            b.writeVarInt(k.card());
            b.writeVarLong(k.since());
            b.writeVarLong(k.day());
            b.writeVarInt(k.txns().size());
            for (Txn t : k.txns()) {
                b.writeVarLong(t.id());
                b.writeVarInt(t.kind());
                b.writeVarLong(t.amount());
                b.writeVarLong(t.balance());
                b.writeUUID(t.other() != null ? t.other() : NONE);
                b.writeUtf(t.otherName() != null ? t.otherName() : "", 32);
                b.writeUtf(t.note() != null ? t.note() : "", 256);
                b.writeVarLong(t.day());
                b.writeVarInt(t.tod());
                b.writeVarInt(t.stage());
            }
            b.writeVarInt(p.result + 1);
            b.writeVarInt(p.op + 1);
        }, b -> {
            long bal = b.readVarLong(), sav = b.readVarLong(), earned = b.readVarLong();
            int card = b.readVarInt();
            long since = b.readVarLong(), day = b.readVarLong();
            int n = Math.min(b.readVarInt(), 64);
            List<Txn> l = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                long id = b.readVarLong();
                int kind = b.readVarInt();
                long amount = b.readVarLong(), balance = b.readVarLong();
                UUID other = b.readUUID();
                String on = b.readUtf(32), note = b.readUtf(256);
                long d = b.readVarLong();
                int tod = b.readVarInt(), stage = b.readVarInt();
                l.add(new Txn(id, kind, amount, balance, other.equals(NONE) ? null : other, on, note, d, tod, stage));
            }
            return new BankSyncP(new AppData.Bank(bal, sav, earned, card, since, day, l), b.readVarInt() - 1, b.readVarInt() - 1);
        });
        @Override public Type<BankSyncP> type() { return TYPE; }
    }

    // ================================================================== почта
    public record MailSendP(List<String> to, String subject, String body, long replyTo, List<Integer> slots) implements CustomPacketPayload {
        public static final Type<MailSendP> TYPE = key("mail_send");
        public static final StreamCodec<FriendlyByteBuf, MailSendP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.to.size());
            for (String s : p.to) b.writeUtf(s, 32);
            b.writeUtf(p.subject, 256);
            b.writeUtf(p.body, 4096);
            b.writeVarLong(p.replyTo);
            b.writeVarInt(p.slots.size());
            for (int v : p.slots) b.writeVarInt(v);
        }, b -> {
            int n = Math.min(b.readVarInt(), AppData.MAX_TO + 1);
            List<String> to = new ArrayList<>(n);
            for (int i = 0; i < n; i++) to.add(b.readUtf(32));
            String subject = b.readUtf(256), body = b.readUtf(4096);
            long reply = b.readVarLong();
            int m = Math.min(b.readVarInt(), AppData.MAX_ITEMS * 2);
            List<Integer> slots = new ArrayList<>(m);
            for (int i = 0; i < m; i++) slots.add(b.readVarInt());
            return new MailSendP(to, subject, body, reply, slots);
        });
        @Override public Type<MailSendP> type() { return TYPE; }
    }

    /** op — MailStore.OP_*, 0 — обновить; sent — над своей копией в «Отправленных». */
    public record MailOpP(long id, int op, int arg, boolean sent) implements CustomPacketPayload {
        public static final Type<MailOpP> TYPE = key("mail_op");
        public static final StreamCodec<FriendlyByteBuf, MailOpP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarLong(p.id);
            b.writeVarInt(p.op);
            b.writeVarInt(p.arg);
            b.writeBoolean(p.sent);
        }, b -> new MailOpP(b.readVarLong(), b.readVarInt(), b.readVarInt(), b.readBoolean()));
        @Override public Type<MailOpP> type() { return TYPE; }
    }

    /** Письма игрока; result/arg — ответ на отправку (−1 — просто обновление). */
    public record MailSyncP(List<Letter> letters, int result, String arg) implements CustomPacketPayload {
        public static final Type<MailSyncP> TYPE = key("mail_sync");
        public static final StreamCodec<RegistryFriendlyByteBuf, MailSyncP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.letters.size());
            for (Letter l : p.letters) {
                b.writeVarLong(l.id());
                b.writeUUID(l.from());
                b.writeUtf(l.fromName(), 32);
                b.writeVarInt(l.to().size());
                for (String s : l.to()) b.writeUtf(s, 32);
                b.writeUtf(l.subject(), 256);
                b.writeUtf(l.body(), 4096);
                b.writeVarLong(l.time());
                b.writeVarLong(l.day());
                b.writeVarInt(l.tod());
                b.writeVarLong(l.replyTo());
                b.writeVarInt(l.box());
                b.writeBoolean(l.mine());
                b.writeBoolean(l.read());
                b.writeBoolean(l.starred());
                b.writeVarInt(l.items().size());
                for (ItemStack s : l.items()) ItemStack.OPTIONAL_STREAM_CODEC.encode(b, s);
                b.writeBoolean(l.claimed());
            }
            b.writeVarInt(p.result + 1);
            b.writeUtf(p.arg, 64);
        }, b -> {
            int n = Math.min(b.readVarInt(), 200);
            List<Letter> out = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                long id = b.readVarLong();
                UUID from = b.readUUID();
                String fromName = b.readUtf(32);
                int tn = Math.min(b.readVarInt(), AppData.MAX_TO);
                List<String> to = new ArrayList<>(tn);
                for (int k = 0; k < tn; k++) to.add(b.readUtf(32));
                String subject = b.readUtf(256), body = b.readUtf(4096);
                long time = b.readVarLong(), day = b.readVarLong();
                int tod = b.readVarInt();
                long reply = b.readVarLong();
                int box = b.readVarInt();
                boolean mine = b.readBoolean(), read = b.readBoolean(), star = b.readBoolean();
                int in = Math.min(b.readVarInt(), AppData.MAX_ITEMS);
                List<ItemStack> items = new ArrayList<>(in);
                for (int k = 0; k < in; k++) items.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(b));
                boolean claimed = b.readBoolean();
                out.add(new Letter(id, from, fromName, to, subject, body, time, day, tod, reply, box, mine, read, star, items, claimed));
            }
            return new MailSyncP(out, b.readVarInt() - 1, b.readUtf(64));
        });
        @Override public Type<MailSyncP> type() { return TYPE; }
    }

    // ================================================================== погода
    public record SkyAskP() implements CustomPacketPayload {
        public static final Type<SkyAskP> TYPE = key("sky_ask");
        public static final StreamCodec<FriendlyByteBuf, SkyAskP> CODEC = StreamCodec.unit(new SkyAskP());
        @Override public Type<SkyAskP> type() { return TYPE; }
    }

    public record SkyP(AppData.Sky sky) implements CustomPacketPayload {
        public static final Type<SkyP> TYPE = key("sky");
        public static final StreamCodec<FriendlyByteBuf, SkyP> CODEC = StreamCodec.of((b, p) -> {
            AppData.Sky s = p.sky;
            b.writeBoolean(s.raining());
            b.writeBoolean(s.thundering());
            b.writeVarInt(s.clear());
            b.writeVarInt(s.rain());
            b.writeVarInt(s.thunder());
            b.writeBoolean(s.cycle());
            b.writeVarLong(s.dayTime());
        }, b -> new SkyP(new AppData.Sky(b.readBoolean(), b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readVarLong())));
        @Override public Type<SkyP> type() { return TYPE; }
    }

    // ================================================================== регистрация
    public static void register(PayloadRegistrar r) {
        r.playToServer(BankOpP.TYPE, BankOpP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onBank(p, ctx)));
        r.playToClient(BankSyncP.TYPE, BankSyncP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.retrotech.client.ClientAccess.bank(p)));
        r.playToServer(MailSendP.TYPE, MailSendP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onMailSend(p, ctx)));
        r.playToServer(MailOpP.TYPE, MailOpP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onMailOp(p, ctx)));
        r.playToClient(MailSyncP.TYPE, MailSyncP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.retrotech.client.ClientAccess.mail(p)));
        r.playToServer(SkyAskP.TYPE, SkyAskP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onSky(ctx)));
        r.playToClient(SkyP.TYPE, SkyP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.retrotech.client.ClientAccess.sky(p)));
    }

    // ================================================================== сервер
    public static void bankSync(ServerPlayer p, int result, int op) {
        PacketDistributor.sendToPlayer(p, new BankSyncP(BankStore.get(p.server).view(p.server, p.getUUID()), result, op));
    }

    public static void mailSync(ServerPlayer p, int result, String arg) {
        PacketDistributor.sendToPlayer(p, new MailSyncP(MailStore.get(p.server).view(p), result, arg));
    }

    private static boolean nearComputer(ServerPlayer p, BlockPos pos) {
        if (pos == null || !p.level().isLoaded(pos)) return false;
        if (p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > MAX_DIST_SQ) return false;
        return p.level().getBlockState(pos).getBlock() instanceof ComputerBlock;
    }

    private static void onBank(BankOpP p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp)) return;
        BankStore bank = BankStore.get(sp.server);
        int old = bank.returnOld(sp);
        if (old > 0) sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.retrotech.bank.old", old), false);
        int res = switch (p.op()) {
            case BankOpP.SYNC -> -1;
            case BankOpP.DEPOSIT -> nearComputer(sp, p.pos()) ? bank.deposit(sp, p.amount()) : AppData.FAR;
            case BankOpP.WITHDRAW -> nearComputer(sp, p.pos()) ? bank.withdraw(sp, p.amount()) : AppData.FAR;
            case BankOpP.SEND -> bank.send(sp, p.to(), p.amount(), p.note());
            case BankOpP.TO_SAVINGS -> bank.toSavings(sp, p.amount());
            case BankOpP.FROM_SAVINGS -> bank.fromSavings(sp, p.amount());
            default -> -1;
        };
        bankSync(sp, res, p.op() == BankOpP.SYNC ? -1 : p.op());
    }

    private static void onMailSend(MailSendP p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp)) return;
        MailStore.Sent r = MailStore.get(sp.server).send(sp, p.to(), p.subject(), p.body(), p.replyTo(), p.slots());
        mailSync(sp, r.code(), r.arg());
    }

    private static void onMailOp(MailOpP p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp)) return;
        if (p.op() != 0) MailStore.get(sp.server).op(sp, p.id(), p.op(), p.arg(), p.sent());
        mailSync(sp, -1, "");
    }

    private static void onSky(IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp)) return;
        PacketDistributor.sendToPlayer(sp, new SkyP(sky(sp.serverLevel())));
    }

    static AppData.Sky sky(ServerLevel level) {
        boolean cycle = level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE);
        if (level.getLevelData() instanceof ServerLevelData d) {
            return new AppData.Sky(d.isRaining(), d.isThundering(), d.getClearWeatherTime(), d.getRainTime(), d.getThunderTime(), cycle, level.getDayTime());
        }
        return new AppData.Sky(level.isRaining(), level.isThundering(), 0, 0, 0, cycle, level.getDayTime());
    }

    // ================================================================== события
    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        BankStore.get(event.getServer()).tick(event.getServer());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        bankSync(p, -1, -1);
        mailSync(p, -1, "");
    }

    private AppsNet() {}
}

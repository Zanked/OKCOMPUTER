package com.retrotech.chat;

import com.retrotech.RetroTech;
import com.retrotech.chat.ChatData.Conv;
import com.retrotech.chat.ChatData.Msg;
import com.retrotech.chat.ChatData.Person;
import com.retrotech.delivery.Deliveries;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Пакеты «Чирика». Сервер ничего не принимает на веру: участие в беседе, длины, частоту, предметы проверяет сам. */
public final class ChatNet {
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, name));
    }

    private static final UUID NONE = new UUID(0, 0);

    // ------------------------------------------------------------------ сервер → клиент
    public record SyncP(List<Conv> convs, List<Person> people) implements CustomPacketPayload {
        public static final Type<SyncP> TYPE = id("chat_sync");
        public static final StreamCodec<FriendlyByteBuf, SyncP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.convs.size());
            for (Conv c : p.convs) c.write(b);
            b.writeVarInt(p.people.size());
            for (Person x : p.people) x.write(b);
        }, b -> {
            int n = Math.min(b.readVarInt(), 512);
            List<Conv> cs = new ArrayList<>(n);
            for (int i = 0; i < n; i++) cs.add(Conv.read(b));
            int m = Math.min(b.readVarInt(), 512);
            List<Person> ps = new ArrayList<>(m);
            for (int i = 0; i < m; i++) ps.add(Person.read(b));
            return new SyncP(cs, ps);
        });
        @Override public Type<SyncP> type() { return TYPE; }
    }

    /** Страница истории; fresh — первая (самые новые), иначе более старые. */
    public record PageP(int conv, List<Msg> msgs, boolean more, boolean fresh) implements CustomPacketPayload {
        public static final Type<PageP> TYPE = id("chat_page");
        public static final StreamCodec<FriendlyByteBuf, PageP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.conv);
            b.writeVarInt(p.msgs.size());
            for (Msg m : p.msgs) m.write(b);
            b.writeBoolean(p.more);
            b.writeBoolean(p.fresh);
        }, b -> {
            int conv = b.readVarInt();
            int n = Math.min(b.readVarInt(), 128);
            List<Msg> ms = new ArrayList<>(n);
            for (int i = 0; i < n; i++) ms.add(Msg.read(b));
            return new PageP(conv, ms, b.readBoolean(), b.readBoolean());
        });
        @Override public Type<PageP> type() { return TYPE; }
    }

    /** Новое сообщение или новая версия старого (реакции, статус посылки). */
    public record PushP(int conv, Msg msg) implements CustomPacketPayload {
        public static final Type<PushP> TYPE = id("chat_push");
        public static final StreamCodec<FriendlyByteBuf, PushP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.conv);
            p.msg.write(b);
        }, b -> new PushP(b.readVarInt(), Msg.read(b)));
        @Override public Type<PushP> type() { return TYPE; }
    }

    /** Кто-то печатает / прочитал до сообщения arg. */
    public record EventP(int conv, int kind, UUID who, long arg) implements CustomPacketPayload {
        public static final int TYPING = 0, READ = 1;
        public static final Type<EventP> TYPE = id("chat_event");
        public static final StreamCodec<FriendlyByteBuf, EventP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.conv);
            b.writeVarInt(p.kind);
            b.writeUUID(p.who);
            b.writeVarLong(p.arg);
        }, b -> new EventP(b.readVarInt(), b.readVarInt(), b.readUUID(), b.readVarLong()));
        @Override public Type<EventP> type() { return TYPE; }
    }

    // ------------------------------------------------------------------ клиент → сервер
    /** Простые действия: обновить список, история, прочитано, печатает, реакция, выйти из группы, отменить посылку. */
    public record OpP(int op, int conv, long a, int b) implements CustomPacketPayload {
        public static final int SYNC = 0, HISTORY = 1, READ = 2, TYPING = 3, REACT = 4, LEAVE = 5, CANCEL_PARCEL = 6;
        public static final Type<OpP> TYPE = id("chat_op");
        public static final StreamCodec<FriendlyByteBuf, OpP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.op);
            b.writeVarInt(p.conv);
            b.writeVarLong(p.a);
            b.writeVarInt(p.b);
        }, b -> new OpP(b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readVarInt()));
        @Override public Type<OpP> type() { return TYPE; }
    }

    /** Сообщение. conv &lt; 0 — первое личное сообщение игроку to. */
    public record SendP(int conv, UUID to, int kind, String text, List<Integer> ints, List<String> strs) implements CustomPacketPayload {
        public static final Type<SendP> TYPE = id("chat_send");
        public static final StreamCodec<FriendlyByteBuf, SendP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.conv + 1);
            b.writeUUID(p.to != null ? p.to : NONE);
            b.writeVarInt(p.kind);
            b.writeUtf(p.text, 1024);
            b.writeVarInt(p.ints.size());
            for (int v : p.ints) b.writeVarInt(v);
            b.writeVarInt(p.strs.size());
            for (String s : p.strs) b.writeUtf(s, 256);
        }, b -> {
            int conv = b.readVarInt() - 1;
            UUID to = b.readUUID();
            int kind = b.readVarInt();
            String text = b.readUtf(1024);
            int n = Math.min(b.readVarInt(), 8);
            List<Integer> ints = new ArrayList<>(n);
            for (int i = 0; i < n; i++) ints.add(b.readVarInt());
            int m = Math.min(b.readVarInt(), 4);
            List<String> strs = new ArrayList<>(m);
            for (int i = 0; i < m; i++) strs.add(b.readUtf(256));
            return new SendP(conv, to.equals(NONE) ? null : to, kind, text, ints, strs);
        });
        @Override public Type<SendP> type() { return TYPE; }
    }

    /** Группы: создать, переименовать/перекрасить, добавить участников. */
    public record GroupP(int op, int conv, String name, int color, List<UUID> members) implements CustomPacketPayload {
        public static final int CREATE = 0, EDIT = 1, ADD = 2;
        public static final Type<GroupP> TYPE = id("chat_group");
        public static final StreamCodec<FriendlyByteBuf, GroupP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.op);
            b.writeVarInt(p.conv);
            b.writeUtf(p.name, 128);
            b.writeVarInt(p.color);
            b.writeVarInt(p.members.size());
            for (UUID u : p.members) b.writeUUID(u);
        }, b -> {
            int op = b.readVarInt(), conv = b.readVarInt();
            String name = b.readUtf(128);
            int color = b.readVarInt();
            int n = Math.min(b.readVarInt(), ChatData.MAX_MEMBERS);
            List<UUID> ms = new ArrayList<>(n);
            for (int i = 0; i < n; i++) ms.add(b.readUUID());
            return new GroupP(op, conv, name, color, ms);
        });
        @Override public Type<GroupP> type() { return TYPE; }
    }

    /** Посылка: какие слоты инвентаря отправить (номер слота, сколько). */
    public record ParcelP(int conv, UUID to, List<Integer> slots) implements CustomPacketPayload {
        public static final int MAX_STACKS = 9;
        public static final Type<ParcelP> TYPE = id("chat_parcel");
        public static final StreamCodec<FriendlyByteBuf, ParcelP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.conv + 1);
            b.writeUUID(p.to != null ? p.to : NONE);
            b.writeVarInt(p.slots.size());
            for (int v : p.slots) b.writeVarInt(v);
        }, b -> {
            int conv = b.readVarInt() - 1;
            UUID to = b.readUUID();
            int n = Math.min(b.readVarInt(), MAX_STACKS * 2);
            List<Integer> s = new ArrayList<>(n);
            for (int i = 0; i < n; i++) s.add(b.readVarInt());
            return new ParcelP(conv, to.equals(NONE) ? null : to, s);
        });
        @Override public Type<ParcelP> type() { return TYPE; }
    }

    // ------------------------------------------------------------------ регистрация и обработка
    public static void register(PayloadRegistrar r) {
        r.playToClient(SyncP.TYPE, SyncP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.retrotech.client.ClientAccess.chatSync(p)));
        r.playToClient(PageP.TYPE, PageP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.retrotech.client.ClientAccess.chatPage(p)));
        r.playToClient(PushP.TYPE, PushP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.retrotech.client.ClientAccess.chatPush(p)));
        r.playToClient(EventP.TYPE, EventP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.retrotech.client.ClientAccess.chatEvent(p)));
        r.playToServer(OpP.TYPE, OpP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onOp(p, ctx)));
        r.playToServer(SendP.TYPE, SendP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onSend(p, ctx)));
        r.playToServer(GroupP.TYPE, GroupP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onGroup(p, ctx)));
        r.playToServer(ParcelP.TYPE, ParcelP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onParcel(p, ctx)));
    }

    private static void onOp(OpP p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp)) return;
        Chats c = Chats.get(sp.server);
        switch (p.op()) {
            case OpP.SYNC -> c.sync(sp);
            case OpP.HISTORY -> c.history(sp, p.conv(), p.a());
            case OpP.READ -> c.read(sp, p.conv(), p.a());
            case OpP.TYPING -> c.typing(sp, p.conv());
            case OpP.REACT -> c.react(sp, p.conv(), p.a(), p.b());
            case OpP.LEAVE -> c.leave(sp, p.conv());
            case OpP.CANCEL_PARCEL -> {
                int order = c.parcelOrder(sp, p.conv(), p.a());
                if (order >= 0) Deliveries.get(sp.server).cancelGift(sp, order);
            }
            default -> {}
        }
    }

    private static void onSend(SendP p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp)) return;
        int[] ints = new int[p.ints().size()];
        for (int i = 0; i < ints.length; i++) ints[i] = p.ints().get(i);
        Chats.get(sp.server).send(sp, p.conv(), p.to(), p.kind(), p.text(), ints, p.strs().toArray(new String[0]));
    }

    private static void onGroup(GroupP p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp)) return;
        Chats c = Chats.get(sp.server);
        switch (p.op()) {
            case GroupP.CREATE -> c.createGroup(sp, p.name(), p.color(), p.members());
            case GroupP.EDIT -> c.editGroup(sp, p.conv(), p.name(), p.color());
            case GroupP.ADD -> c.addMembers(sp, p.conv(), p.members());
            default -> {}
        }
    }

    /** Посылка в личной беседе: предметы списываются сразу, котик везёт их получателю, когда тот в игре. */
    private static void onParcel(ParcelP p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp) || sp.isSpectator()) return;
        Chats chats = Chats.get(sp.server);
        Chats.Conversation cv = chats.target(sp, p.conv(), p.to());
        if (cv == null || cv.kind != ChatData.K_DM) return;
        UUID to = null;
        for (UUID u : cv.members) if (!u.equals(sp.getUUID())) to = u;
        if (to == null) return;
        Deliveries d = Deliveries.get(sp.server);
        if (d.giftsSent(sp.getUUID()) >= Deliveries.MAX_GIFTS) {
            sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.retrotech.gift.busy"), true);
            return;
        }
        List<Integer> s = p.slots();
        List<ItemStack> items = new ArrayList<>();
        java.util.Set<Integer> used = new java.util.HashSet<>();
        var inv = sp.getInventory();
        // сначала проверяем всё, потом списываем — чтобы не забрать половину
        for (int i = 0; i + 1 < s.size(); i += 2) {
            int slot = s.get(i), n = s.get(i + 1);
            if (slot < 0 || slot >= inv.items.size() || !used.add(slot) || n < 1) return;
            ItemStack st = inv.items.get(slot);
            if (st.isEmpty() || n > st.getCount()) return;
            if (st.getItem() instanceof net.minecraft.world.item.BlockItem bi && bi.getBlock() instanceof net.minecraft.world.level.block.ShulkerBoxBlock) return;
        }
        if (used.isEmpty()) return;
        for (int i = 0; i + 1 < s.size(); i += 2) items.add(inv.removeItem(s.get(i), s.get(i + 1)));
        sp.containerMenu.broadcastChanges();
        String toName = chats.name(to);
        d.gift(sp, to, toName, items, cv.id, chats, sp.server);
    }

    private ChatNet() {}
}

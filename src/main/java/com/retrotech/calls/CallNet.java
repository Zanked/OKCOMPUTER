package com.retrotech.calls;

import com.retrotech.RetroTech;
import com.retrotech.item.PhoneItem;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Звонки с телефона на телефон. Сервер ведёт вызовы: гудки до 30 секунд, ответ, сброс, пропущенные. Позвонить
 * можно игроку в сети, у которого в инвентаре есть телефон. Голос — через Simple Voice Chat, если он стоит у
 * обоих; иначе разговор идёт сообщениями на экране звонка.
 */
@EventBusSubscriber(modid = RetroTech.MODID)
public final class CallNet {
    /** Состояния у клиента. */
    public static final int IDLE = 0, OUTGOING = 1, INCOMING = 2, ACTIVE = 3, ENDED = 4;
    /** Почему закончился (или не начался) вызов. */
    public static final int R_NONE = 0, R_HUNG_UP = 1, R_DECLINED = 2, R_NO_ANSWER = 3, R_OFFLINE = 4, R_BUSY = 5, R_NO_PHONE = 6,
            R_SELF = 7, R_MISSED = 8, R_YOU = 9;
    /** Действия клиента. */
    public static final int OP_START = 0, OP_ANSWER = 1, OP_END = 2, OP_TEXT = 3;
    private static final int RING_TICKS = 30 * 20, MAX_TEXT = 120;

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> key(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, name));
    }

    private static final UUID NONE = new UUID(0, 0);

    public record CallOpP(int op, String arg) implements CustomPacketPayload {
        public static final Type<CallOpP> TYPE = key("call_op");
        public static final StreamCodec<FriendlyByteBuf, CallOpP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.op);
            b.writeUtf(p.arg != null ? p.arg : "", 256);
        }, b -> new CallOpP(b.readVarInt(), b.readUtf(256)));
        @Override public Type<CallOpP> type() { return TYPE; }
    }

    public record CallStateP(int state, UUID other, String name, int reason, boolean voice) implements CustomPacketPayload {
        public static final Type<CallStateP> TYPE = key("call_state");
        public static final StreamCodec<FriendlyByteBuf, CallStateP> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.state);
            b.writeUUID(p.other != null ? p.other : NONE);
            b.writeUtf(p.name != null ? p.name : "", 64);
            b.writeVarInt(p.reason);
            b.writeBoolean(p.voice);
        }, b -> {
            int s = b.readVarInt();
            UUID o = b.readUUID();
            return new CallStateP(s, o.equals(NONE) ? null : o, b.readUtf(64), b.readVarInt(), b.readBoolean());
        });
        @Override public Type<CallStateP> type() { return TYPE; }
    }

    public record CallTextP(boolean mine, String text) implements CustomPacketPayload {
        public static final Type<CallTextP> TYPE = key("call_text");
        public static final StreamCodec<FriendlyByteBuf, CallTextP> CODEC = StreamCodec.of((b, p) -> {
            b.writeBoolean(p.mine);
            b.writeUtf(p.text, 256);
        }, b -> new CallTextP(b.readBoolean(), b.readUtf(256)));
        @Override public Type<CallTextP> type() { return TYPE; }
    }

    public static void register(PayloadRegistrar r) {
        r.playToServer(CallOpP.TYPE, CallOpP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onOp(p, ctx)));
        r.playToClient(CallStateP.TYPE, CallStateP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.retrotech.client.ClientAccess.callState(p)));
        r.playToClient(CallTextP.TYPE, CallTextP.CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.retrotech.client.ClientAccess.callText(p)));
    }

    // ================================================================== вызовы
    private static final class Call {
        final UUID id = UUID.randomUUID();
        final UUID caller, callee;
        final String callerName, calleeName;
        final long createdAt;
        boolean active, voice;

        Call(ServerPlayer a, ServerPlayer b, long now) {
            caller = a.getUUID();
            callee = b.getUUID();
            callerName = a.getGameProfile().getName();
            calleeName = b.getGameProfile().getName();
            createdAt = now;
        }

        UUID other(UUID me) {
            return me.equals(caller) ? callee : caller;
        }

        String otherName(UUID me) {
            return me.equals(caller) ? calleeName : callerName;
        }
    }

    private static final Map<UUID, Call> BY_PLAYER = new HashMap<>();
    private static final Map<UUID, Long> LAST_TEXT = new HashMap<>();

    private static boolean hasPhone(ServerPlayer p) {
        return p.getInventory().hasAnyMatching(s -> s.getItem() instanceof PhoneItem);
    }

    private static void state(ServerPlayer p, int state, UUID other, String name, int reason, boolean voice) {
        if (p != null) PacketDistributor.sendToPlayer(p, new CallStateP(state, other, name, reason, voice));
    }

    private static void onOp(CallOpP p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sp)) return;
        MinecraftServer server = sp.server;
        Call c = BY_PLAYER.get(sp.getUUID());
        switch (p.op()) {
            case OP_START -> {
                if (c != null) return;
                String name = p.arg().trim();
                ServerPlayer to = server.getPlayerList().getPlayerByName(name);
                int fail = to == null ? R_OFFLINE : to == sp ? R_SELF : BY_PLAYER.containsKey(to.getUUID()) ? R_BUSY : !hasPhone(to) ? R_NO_PHONE : R_NONE;
                if (fail != R_NONE) {
                    state(sp, ENDED, to != null ? to.getUUID() : null, to != null ? to.getGameProfile().getName() : name, fail, false);
                    return;
                }
                Call call = new Call(sp, to, server.getTickCount());
                BY_PLAYER.put(sp.getUUID(), call);
                BY_PLAYER.put(to.getUUID(), call);
                state(sp, OUTGOING, to.getUUID(), call.calleeName, R_NONE, false);
                state(to, INCOMING, sp.getUUID(), call.callerName, R_NONE, false);
            }
            case OP_ANSWER -> {
                if (c == null || c.active || !c.callee.equals(sp.getUUID())) return;
                c.active = true;
                ServerPlayer a = server.getPlayerList().getPlayer(c.caller);
                if (a == null) {
                    end(server, c, sp.getUUID(), R_HUNG_UP);
                    return;
                }
                Voice v = Voice.get();
                try {
                    c.voice = v != null && v.connect(c.id, a, sp);
                } catch (Throwable t) {
                    c.voice = false;                                       // голосовой мод другой версии — говорим текстом
                }
                state(a, ACTIVE, c.callee, c.calleeName, R_NONE, c.voice);
                state(sp, ACTIVE, c.caller, c.callerName, R_NONE, c.voice);
            }
            case OP_END -> {
                if (c != null) end(server, c, sp.getUUID(), c.active ? R_HUNG_UP : R_DECLINED);
            }
            case OP_TEXT -> {
                if (c == null || !c.active) return;
                long now = System.currentTimeMillis();
                Long last = LAST_TEXT.get(sp.getUUID());
                if (last != null && now - last < 300) return;
                LAST_TEXT.put(sp.getUUID(), now);
                String t = p.arg().replaceAll("\\p{Cntrl}", "").trim();
                if (t.isEmpty()) return;
                if (t.length() > MAX_TEXT) t = t.substring(0, MAX_TEXT);
                PacketDistributor.sendToPlayer(sp, new CallTextP(true, t));
                ServerPlayer o = server.getPlayerList().getPlayer(c.other(sp.getUUID()));
                if (o != null) PacketDistributor.sendToPlayer(o, new CallTextP(false, t));
            }
            default -> {}
        }
    }

    /** Закончить вызов: by — кто положил трубку (или null — само), reason — для того, кто остался. */
    private static void end(MinecraftServer server, Call c, UUID by, int reason) {
        BY_PLAYER.remove(c.caller, c);
        BY_PLAYER.remove(c.callee, c);
        ServerPlayer a = server.getPlayerList().getPlayer(c.caller), b = server.getPlayerList().getPlayer(c.callee);
        if (c.voice) {
            Voice v = Voice.get();
            try {
                if (v != null) v.disconnect(c.id, a, b);
            } catch (Throwable ignored) {
                // голосовой мод — как получится
            }
        }
        if (!c.active) {
            // не ответили: звонившему — «нет ответа»/«отклонён», тому, кому звонили, — «пропущенный»
            if (c.callee.equals(by)) {
                state(a, ENDED, c.callee, c.calleeName, R_DECLINED, false);
                state(b, ENDED, c.caller, c.callerName, R_YOU, false);
            } else {
                state(a, ENDED, c.callee, c.calleeName, c.caller.equals(by) ? R_YOU : R_NO_ANSWER, false);
                state(b, ENDED, c.caller, c.callerName, R_MISSED, false);
            }
            return;
        }
        state(a, ENDED, c.callee, c.calleeName, c.caller.equals(by) ? R_YOU : reason, false);
        state(b, ENDED, c.caller, c.callerName, c.callee.equals(by) ? R_YOU : reason, false);
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (BY_PLAYER.isEmpty()) return;
        MinecraftServer server = event.getServer();
        long now = server.getTickCount();
        for (Call c : java.util.Set.copyOf(BY_PLAYER.values())) {
            if (!c.active && now - c.createdAt > RING_TICKS) end(server, c, null, R_NO_ANSWER);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Call c = BY_PLAYER.get(p.getUUID());
        if (c != null) end(p.server, c, p.getUUID(), c.active ? R_HUNG_UP : R_NO_ANSWER);
        LAST_TEXT.remove(p.getUUID());
    }

    @SubscribeEvent
    public static void onStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        BY_PLAYER.clear();
        LAST_TEXT.clear();
    }

    private CallNet() {}
}

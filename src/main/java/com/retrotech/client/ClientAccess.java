package com.retrotech.client;

import com.retrotech.client.os.OsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Точка входа из общего кода в клиентский (вызывается только на клиенте). */
public final class ClientAccess {
    /** disc — в дисковод только что вставили диск: ОС сразу покажет его карточку. */
    public static void openComputer(BlockPos pos, boolean boot, boolean disc) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof OsScreen) return;
        if (!Account.ready(() -> openComputer(pos, boot, disc), pos)) return;
        OsScreen os = new OsScreen(pos, boot);
        if (disc) os.discInserted();
        mc.setScreen(os);
    }

    public static void openPhone(net.minecraft.world.InteractionHand hand) {
        if (!Account.ready(() -> openPhone(hand), null)) return;
        com.retrotech.client.phone.Phone.open(hand);
    }

    public static void carResult(String code) {
        com.retrotech.client.cars.CarLink.result(code);
    }

    public static void account(net.minecraft.network.protocol.common.custom.CustomPacketPayload p) {
        Account.on(p);
    }

    public static void speaker(net.minecraft.network.protocol.common.custom.CustomPacketPayload p) {
        com.retrotech.client.music.Loud.on(p);
    }

    public static void place(net.minecraft.network.protocol.common.custom.CustomPacketPayload p) {
        com.retrotech.client.places.ClientPlaces.on(p);
    }

    public static void callState(com.retrotech.calls.CallNet.CallStateP p) {
        com.retrotech.client.phone.ClientCalls.state(p);
    }

    public static void callText(com.retrotech.calls.CallNet.CallTextP p) {
        com.retrotech.client.phone.ClientCalls.text(p);
    }

    public static void checkoutResult(int code) {
        if (Minecraft.getInstance().screen instanceof OsScreen s) s.checkoutResult(code);
    }

    public static void orders(java.util.List<com.retrotech.net.ModNetwork.OrderView> orders) {
        ClientOrders.update(orders);
    }

    public static void chatSync(com.retrotech.chat.ChatNet.SyncP p) {
        com.retrotech.client.chat.ClientChat.sync(p);
    }

    public static void chatPage(com.retrotech.chat.ChatNet.PageP p) {
        com.retrotech.client.chat.ClientChat.page(p);
    }

    public static void chatPush(com.retrotech.chat.ChatNet.PushP p) {
        com.retrotech.client.chat.ClientChat.push(p);
    }

    public static void chatEvent(com.retrotech.chat.ChatNet.EventP p) {
        com.retrotech.client.chat.ClientChat.event(p);
    }

    public static void bank(com.retrotech.apps.AppsNet.BankSyncP p) {
        com.retrotech.client.apps.ClientApps.bank(p.bank(), p.result(), p.op());
    }

    public static void mail(com.retrotech.apps.AppsNet.MailSyncP p) {
        com.retrotech.client.apps.ClientApps.mail(p.letters(), p.result(), p.arg());
    }

    public static void sky(com.retrotech.apps.AppsNet.SkyP p) {
        com.retrotech.client.apps.ClientApps.sky(p.sky());
    }

    public static void jigsaw(net.minecraft.network.protocol.common.custom.CustomPacketPayload p) {
        com.retrotech.client.jigsaw.JigNet.on(p);
    }

    private ClientAccess() {}
}

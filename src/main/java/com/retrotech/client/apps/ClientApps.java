package com.retrotech.client.apps;

import com.retrotech.apps.AppData;
import com.retrotech.apps.AppsNet;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Клиентская сторона банка, почты и погоды: последние данные с сервера, отправка действий, уведомления о новом
 * (перевод пришёл, проценты, письмо). Всё вызывается из потока игры.
 */
public final class ClientApps {
    private ClientApps() {}

    // ================================================================== банк
    private static AppData.Bank bank = AppData.Bank.EMPTY;
    private static boolean bankSynced;
    private static long bankSeen = -1;
    /** Ответ на последнее действие: код, какое действие, когда пришёл. */
    private static int bankResult = -1, bankOp = -1;
    private static long bankResultAt;
    public static int bankVersion;

    public static void bank(AppData.Bank b, int result, int op) {
        long maxSeen = bankSeen;
        if (bankSynced) {
            for (AppData.Txn t : b.txns()) {
                if (t.id() <= bankSeen) break;
                if (t.kind() == AppData.RECEIVE)
                    notifyApp("bank", OsDraw.tr("os.retrotech.bank.n.in_title", "+" + sum(t.amount())), OsDraw.tr("os.retrotech.bank.n.in", t.otherName()));
                else if (t.kind() == AppData.INTEREST)
                    notifyApp("bank", OsDraw.tr("os.retrotech.bank.n.int_title", "+" + sum(t.amount())), OsDraw.tr("os.retrotech.bank.n.int"));
            }
        }
        for (AppData.Txn t : b.txns()) maxSeen = Math.max(maxSeen, t.id());
        bankSeen = maxSeen;
        bank = b;
        bankSynced = true;
        if (result >= 0) {
            bankResult = result;
            bankOp = op;
            bankResultAt = System.currentTimeMillis();
        }
        bankVersion++;
    }

    private static String sum(long n) {
        return com.retrotech.money.Dollars.on() ? com.retrotech.money.Dollars.text(n) : Long.toString(n);
    }

    /** Сколько потрачено за последние семь дней: [6] — сегодня. Для графика в банке. */
    public static long[] spent(AppData.Bank b) {
        long[] d = new long[7];
        for (AppData.Txn t : b.txns()) {
            long ago = b.day() - t.day();
            if (ago >= 0 && ago < 7 && (t.kind() == AppData.SHOP || t.kind() == AppData.SEND)) d[6 - (int) ago] += t.amount();
        }
        return d;
    }

    private static long bankAsked;

    /** Счёт. С модом на деньги он меняется и мимо компьютера (банкомат, такси, автомат), поэтому, пока на него смотрят, обновляется сам. */
    public static AppData.Bank bank() {
        long now = System.currentTimeMillis();
        if (now - bankAsked > 3000 && com.retrotech.money.Dollars.on()) {
            bankAsked = now;
            bankOp(AppData.B_SYNC, 0, null, "", BlockPos.ZERO);
        }
        return bank;
    }

    public static boolean bankSynced() {
        return bankSynced;
    }

    /** Ответ на действие op (или −1, если ответа не было / прошло больше 4 с). */
    public static int bankResult(int op) {
        return bankOp == op && System.currentTimeMillis() - bankResultAt < 4000 ? bankResult : -1;
    }

    public static long bankResultAt() {
        return bankResultAt;
    }

    public static void bankOp(int op, long amount, UUID to, String note, BlockPos pos) {
        if (Minecraft.getInstance().getConnection() == null) return;
        PacketDistributor.sendToServer(new AppsNet.BankOpP(op, amount, to, note, pos));
    }

    // ================================================================== почта
    private static List<AppData.Letter> letters = List.of();
    private static boolean mailSynced;
    private static long mailSeen = -1;
    private static int mailResult = -1;
    private static String mailArg = "";
    private static long mailResultAt;
    public static int mailVersion;

    public static void mail(List<AppData.Letter> list, int result, String arg) {
        long max = mailSeen;
        if (mailSynced) {
            int fresh = 0;
            AppData.Letter last = null;
            for (AppData.Letter l : list) {
                if (l.mine() || l.box() != AppData.INBOX || l.read() || l.id() <= mailSeen) continue;
                fresh++;
                if (last == null) last = l;
            }
            if (fresh == 1) notifyApp("mail", last.system() ? "ParanoidOS" : last.fromName(), subject(last));
            else if (fresh > 1) notifyApp("mail", OsDraw.tr("os.retrotech.mail.n.many", fresh), subject(last));
        }
        for (AppData.Letter l : list) max = Math.max(max, l.id());
        mailSeen = max;
        fromServer = List.copyOf(list);
        merge();
        mailSynced = true;
        if (result >= 0) {
            mailResult = result;
            mailArg = arg;
            mailResultAt = System.currentTimeMillis();
        }
        mailVersion++;
    }

    private static List<AppData.Letter> fromServer = List.of();

    /** Письма с сервера и письма гостя аддона одним списком, новые — первые. */
    private static void merge() {
        var guest = com.retrotech.api.OsGuests.mail();
        List<AppData.Letter> extra = guest == null ? List.of() : guest.letters();
        if (extra.isEmpty()) {
            letters = fromServer;
            return;
        }
        List<AppData.Letter> all = new java.util.ArrayList<>(fromServer);
        all.addAll(extra);
        all.sort((a, b) -> Long.compare(b.time(), a.time()));
        letters = List.copyOf(all);
    }

    /** Письма гостя поменялись; fresh — только что пришедшее (или null). */
    public static void guestMail(AppData.Letter fresh) {
        merge();
        mailVersion++;
        if (fresh != null) notifyApp("mail", fresh.fromName(), subject(fresh));
    }

    public static String subject(AppData.Letter l) {
        String s = l.keyed() ? OsDraw.tr(l.subject()) : l.subject();
        return s.isEmpty() ? OsDraw.tr("os.retrotech.mail.no_subject") : s;
    }

    public static String body(AppData.Letter l) {
        return l.keyed() ? OsDraw.tr(l.body()) : l.body();
    }

    public static List<AppData.Letter> letters() {
        return letters;
    }

    public static boolean mailSynced() {
        return mailSynced;
    }

    public static int unreadMail() {
        int n = 0;
        for (AppData.Letter l : letters) if (!l.mine() && l.box() == AppData.INBOX && !l.read()) n++;
        return n;
    }

    /** Ответ на отправку (или −1 через 5 с), имя для «нет такого игрока». */
    public static int mailResult() {
        return System.currentTimeMillis() - mailResultAt < 5000 ? mailResult : -1;
    }

    public static long mailResultAt() {
        return mailResultAt;
    }

    public static String mailArg() {
        return mailArg;
    }

    public static void mailSend(List<String> to, String subject, String body, long replyTo, List<Integer> slots) {
        if (Minecraft.getInstance().getConnection() == null) return;
        PacketDistributor.sendToServer(new AppsNet.MailSendP(to, subject, body, replyTo, slots));
    }

    public static void mailOp(long id, int op, int arg, boolean sent) {
        var guest = com.retrotech.api.OsGuests.mail();
        if (guest != null && (id < 0 || op == AppData.M_EMPTY_TRASH)) guest.op(id, op, arg);
        if (id < 0) return;
        if (Minecraft.getInstance().getConnection() == null) return;
        PacketDistributor.sendToServer(new AppsNet.MailOpP(id, op, arg, sent));
    }

    // ================================================================== погода
    private static AppData.Sky sky;
    private static long skyAt, skyAskedAt;

    public static void sky(AppData.Sky s) {
        sky = s;
        skyAt = System.currentTimeMillis();
    }

    /** Таймеры погоды (с поправкой на время, прошедшее с ответа сервера) или null, если ещё не пришли. */
    public static AppData.Sky sky() {
        long now = System.currentTimeMillis();
        if (now - skyAskedAt > 5000 && Minecraft.getInstance().getConnection() != null) {
            skyAskedAt = now;
            PacketDistributor.sendToServer(new AppsNet.SkyAskP());
        }
        if (sky == null) return null;
        int passed = (int) Math.min(Integer.MAX_VALUE, (now - skyAt) / 50);
        if (!sky.cycle() || passed <= 0) return sky;
        return new AppData.Sky(sky.raining(), sky.thundering(), Math.max(0, sky.clear() - passed),
                sky.clear() > 0 ? sky.rain() : Math.max(0, sky.rain() - passed), sky.clear() > 0 ? sky.thunder() : Math.max(0, sky.thunder() - passed),
                true, sky.dayTime() + passed);
    }

    // ================================================================== общее
    private static void notifyApp(String id, String title, String body) {
        if (Minecraft.getInstance().screen instanceof OsScreen s && s.installed(id) && s.app(id) != null) s.notify(s.app(id), title, body);
    }

    /** Выход из мира: всё забываем. */
    public static void reset() {
        bank = AppData.Bank.EMPTY;
        bankSynced = false;
        bankSeen = -1;
        letters = fromServer = List.of();
        mailSynced = false;
        mailSeen = -1;
        sky = null;
    }
}

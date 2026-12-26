package com.retrotech.client.jigsaw;

import com.retrotech.client.os.Notifs;
import com.retrotech.client.os.OsDraw;
import com.retrotech.jigsaw.JigNetwork;
import com.retrotech.jigsaw.JigRooms;
import com.retrotech.jigsaw.JigStore;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;

/** Связь «Пазлов» с сервером. Стол один на игрока, поэтому и здесь всё в одном экземпляре. */
public final class JigNet {
    record Top(String name, long ms, boolean me) {}

    static JigRooms.State state;
    /** Растёт с каждым новым снимком стола. */
    static long stateAt;
    static boolean lost;
    private static List<JigRooms.Info> rooms = List.of();
    private static final List<JigRooms.Move> MOVES = new ArrayList<>();
    private static long day = -1;
    private static List<Top> top = List.of();
    private static Consumer<Boolean> hang;

    private static final class Want {
        final List<Consumer<byte[]>> to = new ArrayList<>();
        final ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int next;
    }

    private static final Map<String, Want> WANTS = new HashMap<>();

    static UUID me() {
        var p = Minecraft.getInstance().player;
        return p != null ? p.getUUID() : new UUID(0, 0);
    }

    static boolean online() {
        var mc = Minecraft.getInstance();
        return mc.getConnection() != null && mc.player != null;
    }

    static boolean canHang() {
        return online();
    }

    private static void send(CustomPacketPayload p) {
        if (online()) PacketDistributor.sendToServer(p);
    }

    private static void op(int op, int a, int b, int c, int d) {
        send(JigNetwork.OpP.of(op, a, b, c, d));
    }

    // ------------------------------------------------------------------ столы
    static List<JigRooms.Info> rooms() {
        return rooms;
    }

    static List<JigRooms.Move> moves() {
        if (MOVES.isEmpty()) return List.of();
        List<JigRooms.Move> l = new ArrayList<>(MOVES);
        MOVES.clear();
        return l;
    }

    static void list() {
        op(JigNetwork.LIST, 0, 0, 0, 0);
    }

    static void create(String pic, String title, int size, long seed, String board, long ms) {
        upload(pic);
        send(new JigNetwork.OpP(JigNetwork.CREATE, size, (int) Math.min(Integer.MAX_VALUE, ms), 0, 0, seed, pic, cut(title), board));
    }

    static void join(int id) {
        op(JigNetwork.JOIN, id, 0, 0, 0);
    }

    static void leave() {
        op(JigNetwork.LEAVE, 0, 0, 0, 0);
        state = null;
        MOVES.clear();
    }

    static void lift(int seq, int p, int x, int y) {
        op(JigNetwork.LIFT, seq, p, x, y);
    }

    static void move(int cx, int cy, int x, int y) {
        op(JigNetwork.MOVE, cx, cy, x, y);
    }

    static void drop(int seq, int x, int y) {
        op(JigNetwork.DROP, seq, x, y, 0);
    }

    static void tray(int seq, int p) {
        op(JigNetwork.TRAY, seq, p, 0, 0);
    }

    // ------------------------------------------------------------------ пазл дня
    static void askDay(long d) {
        send(new JigNetwork.OpP(JigNetwork.DAY, 0, 0, 0, 0, d, "", "", ""));
    }

    static void daily(long d, long ms) {
        send(new JigNetwork.OpP(JigNetwork.DAY_DONE, (int) Math.min(Integer.MAX_VALUE, ms), 0, 0, 0, d, "", "", ""));
    }

    static List<Top> top(long d) {
        return d == day ? top : List.of();
    }

    // ------------------------------------------------------------------ картинки
    private static String cut(String s) {
        return s.length() > 40 ? s.substring(0, 40) : s;
    }

    private static void upload(String pic) {
        if (!pic.startsWith("m:")) return;
        byte[] d = JigArt.bytes(pic.substring(2));
        if (d == null) return;
        List<byte[]> l = JigNetwork.split(d);
        for (int i = 0; i < l.size(); i++) send(new JigNetwork.UpP(pic.substring(2), i, l.size(), l.get(i)));
    }

    /** Картинка с сервера; null — её там нет. */
    static void want(String hash, Consumer<byte[]> then) {
        Want w = WANTS.get(hash);
        if (w != null) {
            w.to.add(then);
            return;
        }
        w = new Want();
        w.to.add(then);
        WANTS.put(hash, w);
        send(new JigNetwork.OpP(JigNetwork.WANT, 0, 0, 0, 0, 0, hash, "", ""));
    }

    /** Напечатать картину: предмет окажется в рюкзаке. */
    static void hang(String pic, String title, int size, long seed, Consumer<Boolean> then) {
        if (!online()) {
            then.accept(false);
            return;
        }
        hang = then;
        upload(pic);
        send(new JigNetwork.OpP(JigNetwork.HANG, size, 0, 0, 0, seed, pic, cut(title), ""));
    }

    // ------------------------------------------------------------------ ответы сервера
    public static void on(CustomPacketPayload q) {
        if (q instanceof JigNetwork.StateP p) {
            state = p.s();
            stateAt++;
            lost = false;
        } else if (q instanceof JigNetwork.MovesP p) {
            if (state != null && state.room() == p.room() && MOVES.size() < 200) MOVES.addAll(p.list());
        } else if (q instanceof JigNetwork.RoomsP p) rooms = p.list();
        else if (q instanceof JigNetwork.DayP p) {
            day = p.day();
            List<Top> l = new ArrayList<>();
            for (JigStore.Time t : p.list()) l.add(new Top(t.name(), t.ms(), t.id().equals(me())));
            top = l;
        } else if (q instanceof JigNetwork.NoteP p) {
            if (p.code() == 0) lost = true;
            else if (hang != null) {
                Consumer<Boolean> h = hang;
                hang = null;
                h.accept(p.code() == 1);
            }
        } else if (q instanceof JigNetwork.InviteP p) {
            Shelf.Pic s = Shelf.get(p.pic());
            Notifs.here().add(com.retrotech.client.os.gen.OsAtlas.APP_JIGSAW, OsDraw.tr("os.retrotech.app.jigsaw"), p.name(),
                    Kit.tr("зовёт собирать: ", "invites you: ") + (s != null ? s.name() : p.title()), null);
        } else if (q instanceof JigNetwork.DownP p) {
            Want w = WANTS.get(p.hash());
            if (w == null) return;
            if (p.parts() > 0) {
                if (p.part() != w.next) return;
                w.next++;
                w.buf.writeBytes(p.data());
                if (w.next < p.parts()) return;
            }
            WANTS.remove(p.hash());
            byte[] d = p.parts() == 0 ? null : w.buf.toByteArray();
            for (Consumer<byte[]> c : w.to) c.accept(d);
        }
    }

    /** Вышли из мира. */
    public static void reset() {
        lost = state != null;
        state = null;
        rooms = List.of();
        MOVES.clear();
        top = List.of();
        day = -1;
        if (hang != null) hang.accept(false);
        hang = null;
        List<Want> l = new ArrayList<>(WANTS.values());
        WANTS.clear();
        for (Want w : l) for (Consumer<byte[]> c : w.to) c.accept(null);
        WallArt.clear();
    }

    private JigNet() {}
}

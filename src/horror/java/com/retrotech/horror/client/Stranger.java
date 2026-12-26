package com.retrotech.horror.client;

import com.retrotech.api.OsGuests;
import com.retrotech.chat.ChatData;
import com.retrotech.client.chat.ClientChat;
import com.retrotech.client.os.WeatherModel;
import com.retrotech.horror.client.Tale.Say;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

/**
 * Аккаунт в «Чирике» с ником самого игрока и его лицом, на котором ничего нет. Пишет редко и по делу: что игрок держит,
 * где стоит, который час. Ему можно ответить — он отвечает. Попросят перестать — замолкает надолго.
 */
final class Stranger implements OsGuests.Chatter {
    static final UUID ID = new UUID(0, 13);
    private static final int KEEP = 200;

    /** Что собирается написать: text пустой — просто печатает и передумывает. */
    private record Next(int typing, int kind, String text, int[] ints, String[] strs) {}

    private final Deque<Next> queue = new ArrayDeque<>();
    private final Random rnd = new Random();
    private int left, pauseLeft;
    private List<ChatData.Msg> cache = List.of();
    private int cached = -1;

    // ------------------------------------------------------------------ для «Чирика»
    @Override
    public UUID id() {
        return ID;
    }

    @Override
    public String name() {
        var p = Minecraft.getInstance().player;
        return p != null ? p.getGameProfile().getName() : "?";
    }

    @Override
    public boolean online() {
        return true;
    }

    @Override
    public boolean typing() {
        return !queue.isEmpty() && pauseLeft <= 0;
    }

    private static ChatData.Msg msg(Say s) {
        List<ChatData.Reaction> r = s.react < 0 ? List.of() : List.of(new ChatData.Reaction(ClientChat.me(), s.react));
        return new ChatData.Msg(s.id, s.mine ? ClientChat.me() : ID, s.time, s.kind, s.text, s.ints, s.strs, r);
    }

    @Override
    public List<ChatData.Msg> history() {
        List<Say> all = Tale.get().chat;
        if (cached != all.size()) {
            cached = all.size();
            cache = all.stream().map(Stranger::msg).toList();
        }
        return cache;
    }

    private void add(boolean mine, int kind, String text, int[] ints, String[] strs) {
        Tale t = Tale.get();
        Say s = new Say();
        s.id = t.nextId++;
        s.time = System.currentTimeMillis();
        s.mine = mine;
        s.kind = kind;
        s.text = text;
        s.ints = ints;
        s.strs = strs;
        t.chat.add(s);
        while (t.chat.size() > KEEP) t.chat.remove(0);
        cached = -1;
        ClientChat.guestSays(msg(s));
        var room = ClientChat.room(OsGuests.ROOM);
        t.unread = room != null ? room.unread : 0;
        t.save();
    }

    @Override
    public void react(long id, int kind) {
        for (Say s : Tale.get().chat) if (s.id == id) {
            s.react = s.react == kind ? -1 : kind;
            cached = -1;
            ClientChat.guestSays(msg(s));
            Tale.get().save();
        }
    }

    @Override
    public void read() {
        if (Tale.get().unread == 0) return;
        Tale.get().unread = 0;
        Tale.get().save();
    }

    @Override
    public void chime() {
        Sounds.play("msg", 0.6F * Sounds.loudness(), 1);
    }

    // ------------------------------------------------------------------ он пишет
    private static boolean has(String key) {
        return I18n.exists("retrotech_horror." + key);
    }

    private void type(String text) {
        queue.add(new Next(26 + Math.min(80, text.length() * 2) + rnd.nextInt(20), ChatData.TEXT, text, new int[0], new String[0]));
    }

    /** Реплика из файла переводов. */
    private void line(String key, Object... args) {
        type(Game.tr(key, args));
    }

    /** Вещь в руке, как её называет игра. */
    private static String held() {
        var p = Minecraft.getInstance().player;
        if (p == null || p.getMainHandItem().isEmpty()) return "";
        return p.getMainHandItem().getHoverName().getString().toLowerCase(Locale.ROOT);
    }

    private static String clock() {
        var l = Minecraft.getInstance().level;
        return l == null ? "3:33" : WeatherModel.clockAt(l.getDayTime());
    }

    boolean busy() {
        return !queue.isEmpty();
    }

    /** Следующее из того, что он хотел сказать; false — пока нечего. */
    boolean speak() {
        Tale t = Tale.get();
        int n = t.talks;
        var p = Minecraft.getInstance().player;
        if (p == null || busy() || n > 6 || n >= t.run) return false;
        t.talks++;
        pauseLeft = 10;
        switch (n) {
            case 2 -> {
                line("chat.2.0");
                queue.add(new Next(50, ChatData.COORDS, Game.tr("chat.2.here"), new int[] {p.getBlockX(), p.getBlockY(), p.getBlockZ()}, new String[] {p.level().dimension().location().toString()}));
                line("chat.2.1");
            }
            case 3 -> {
                String h = held();
                if (h.isEmpty()) line("chat.3.empty");
                else line("chat.3.0", h);
                line("chat.3.1");
            }
            case 5 -> {
                Say mine = null;
                for (Say s : t.chat) if (s.mine && s.kind == ChatData.TEXT) mine = s;
                line("chat.5.0");
                if (mine != null) type(mine.text);
                line("chat.5.1");
            }
            default -> {
                for (int i = 0; has("chat." + n + "." + i); i++) line("chat." + n + "." + i, clock());
            }
        }
        return true;
    }

    /** Игрок только что сфотографировал его. */
    void photographed() {
        if (busy()) return;
        pauseLeft = 160 + rnd.nextInt(300);
        int n = Math.min(2, Tale.get().photos - 1);
        line("chat.photo." + Math.max(0, n));
    }

    @Override
    public void said(int kind, String text, int[] ints, String[] strs) {
        add(true, kind, text, ints, strs);
        if (queue.size() > 2) return;
        Tale t = Tale.get();
        pauseLeft = 24 + rnd.nextInt(40);
        String s = text.toLowerCase(Locale.ROOT);
        if (kind != ChatData.TEXT) {
            line("re.other");
            return;
        }
        if (any(s, "отстань", "хватит", "уйди", "уходи", "прекрати", "перестань", "не пиши", "отвали", "stop", "leave me", "go away", "enough")) {
            line("re.stop");                                          // просили — значит, просили
            t.wait = Math.max(t.wait, 48000);
        } else if (any(s, "кто ты", "ты кто", "кто это", "who are", "who is", "who r")) pick("re.who", 3);
        else if (any(s, "где ты", "ты где", "where are", "where r")) pick("re.where", 3);
        else if (any(s, "почему", "зачем", "что тебе", "чего ты", "why", "what do you want")) pick("re.why", 2);
        else if (any(s, "привет", "здрав", "хай", "hello", "hi ", "hey") || s.equals("hi") || s.equals("ку")) pick("re.hi", 2);
        else if (any(s, "страш", "боюсь", "жутк", "scar", "afraid", "creepy")) pick("re.fear", 2);
        else if (any(s, "хах", "ахах", "лол", "lol", "haha", "xd", "ахп")) pick("re.laugh", 2);
        else if (any(s, "выключ", "turn it off", "turn off", "удал", "delete")) line("re.off");
        else if (s.endsWith("?")) pick("re.ask", 3);
        else {
            int r = rnd.nextInt(5);
            if (r == 0) type(text);                                   // просто повторит
            else if (r == 1) type(new StringBuilder(text).reverse().toString());
            else if (r == 2) queue.add(new Next(110, ChatData.TEXT, "", new int[0], new String[0]));      // долго печатал и передумал
            else pick("re.any", 4);
        }
    }

    private void pick(String key, int n) {
        line(key + "." + rnd.nextInt(n), clock());
    }

    private static boolean any(String s, String... keys) {
        for (String k : keys) if (s.contains(k)) return true;
        return false;
    }

    void tick() {
        if (queue.isEmpty()) return;
        if (pauseLeft > 0) {
            if (--pauseLeft == 0) left = queue.peek().typing;
            return;
        }
        if (--left > 0) return;
        Next n = queue.poll();
        if (n.kind != ChatData.TEXT || !n.text.isEmpty()) add(false, n.kind, ChatData.clean(n.text, ChatData.MAX_TEXT), n.ints, n.strs);
        if (!queue.isEmpty()) pauseLeft = 14 + rnd.nextInt(16);
    }

    void reset() {
        queue.clear();
        pauseLeft = left = 0;
        cached = -1;
        cache = new ArrayList<>();
    }
}

package com.retrotech.client.tube;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.retrotech.tube.Tube;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * Свои данные «Груши.Видео» без аккаунта YouTube: подписки, «Смотреть позже», история (с местом, где
 * остановились). Хранится в .minecraft/paranoid/tube.json.
 */
public final class TubeStore {
    public record Sub(String url, String name, String avatar) {}

    public record Seen(Tube.Vid vid, long posMs, long at) {}

    /** Свой плейлист. */
    public static final class Own {
        public String id, name;
        public List<Tube.Vid> vids = new ArrayList<>();

        Own() {}

        Own(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private static final class Data {
        List<Sub> subs = new ArrayList<>();
        List<Tube.Vid> later = new ArrayList<>();
        List<Seen> history = new ArrayList<>();
        int quality = 720;
        List<Own> playlists = new ArrayList<>();
        List<Tube.Plist> savedLists = new ArrayList<>();
        String captionLang;
        int volume = 100;
        boolean muted;
        List<Tube.Vid> songs = new ArrayList<>();
        /** «Для вас»: похожие видео из того, что смотрели (свежие — в начале). */
        List<Tube.Vid> recs = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Data data;
    private static boolean dirty;
    private static long dirtyAt;

    private TubeStore() {}

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("paranoid").resolve("tube.json");
    }

    private static Data d() {
        if (data == null) {
            try {
                Path f = file();
                data = Files.exists(f) ? GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), Data.class) : null;
            } catch (Exception e) {
                data = null;
            }
            if (data == null) data = new Data();
            if (data.subs == null) data.subs = new ArrayList<>();
            if (data.later == null) data.later = new ArrayList<>();
            if (data.history == null) data.history = new ArrayList<>();
            data.history.removeIf(s -> s == null || s.vid() == null);
            data.later.removeIf(v -> v == null);
            if (data.playlists == null) data.playlists = new ArrayList<>();
            if (data.savedLists == null) data.savedLists = new ArrayList<>();
            data.playlists.removeIf(o -> o == null || o.id == null);
            for (Own o : data.playlists) {
                if (o.vids == null) o.vids = new ArrayList<>();
                o.vids.removeIf(v -> v == null || v.id() == null);
                if (o.name == null) o.name = "?";
            }
            data.savedLists.removeIf(p -> p == null || p.url() == null);
            if (data.songs == null) data.songs = new ArrayList<>();
            data.songs.removeIf(v -> v == null || v.id() == null || v.url() == null);
            data.volume = Math.max(0, Math.min(100, data.volume));
            if (data.recs == null) data.recs = new ArrayList<>();
            data.recs.removeIf(v -> v == null || v.id() == null || v.url() == null);
            data.subs.removeIf(x -> x == null || x.url() == null);
        }
        return data;
    }

    private static void changed() {
        dirty = true;
        dirtyAt = System.currentTimeMillis();
    }

    /** Сохранить, если что-то поменялось (не чаще раза в пару секунд; и при закрытии ОС). */
    public static void flush(boolean force) {
        if (!dirty || (!force && System.currentTimeMillis() - dirtyAt < 2000)) return;
        dirty = false;
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.writeString(f, GSON.toJson(d()), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // не записалось — попробуем в следующий раз
        }
    }

    // ------------------------------------------------------------------ подписки
    public static List<Sub> subs() {
        return d().subs;
    }

    public static boolean subscribed(String url) {
        if (url == null) return false;
        for (Sub s : d().subs) if (s.url().equals(url)) return true;
        return false;
    }

    public static void toggleSub(String url, String name, String avatar) {
        if (url == null) return;
        if (!d().subs.removeIf(s -> s.url().equals(url))) d().subs.add(0, new Sub(url, name, avatar));
        changed();
    }

    /** Канал открыли — обновить имя и аватарку подписки (у импортированных их не было). */
    public static void refreshSub(String url, String name, String avatar) {
        if (url == null) return;
        List<Sub> subs = d().subs;
        for (int i = 0; i < subs.size(); i++) {
            Sub x = subs.get(i);
            if (!x.url().equals(url)) continue;
            String n = name != null && !name.isEmpty() ? name : x.name();
            String a = avatar != null ? avatar : x.avatar();
            if (java.util.Objects.equals(n, x.name()) && java.util.Objects.equals(a, x.avatar())) return;
            subs.set(i, new Sub(x.url(), n, a));
            changed();
            return;
        }
    }

    // ------------------------------------------------------------------ «Для вас»
    private static final int RECS_MAX = 80;

    /** Похожие видео со страницы просмотренного: попадают в «Для вас» на главной. */
    public static void addRecs(List<Tube.Vid> related) {
        if (related == null || related.isEmpty()) return;
        List<Tube.Vid> recs = d().recs;
        int added = 0;
        for (int i = Math.min(related.size(), 10) - 1; i >= 0; i--) {     // первые похожие — самые подходящие
            Tube.Vid v = related.get(i);
            if (v == null || v.id() == null || v.url() == null || v.live() || v.shorts()) continue;
            recs.removeIf(x -> x.id().equals(v.id()));
            recs.add(0, v);
            added++;
        }
        while (recs.size() > RECS_MAX) recs.remove(recs.size() - 1);
        if (added > 0) changed();
    }

    /** До n рекомендаций: без уже просмотренных, по одному-два видео с канала подряд. */
    public static List<Tube.Vid> recs(int n) {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Seen s : d().history) seen.add(s.vid().id());
        List<Tube.Vid> out = new ArrayList<>();
        java.util.Map<String, Integer> perChannel = new java.util.HashMap<>();
        for (Tube.Vid v : d().recs) {
            if (out.size() >= n) break;
            if (seen.contains(v.id())) continue;
            String ch = v.channel() != null ? v.channel() : "";
            int c = perChannel.getOrDefault(ch, 0);
            if (c >= 2) continue;
            perChannel.put(ch, c + 1);
            out.add(v);
        }
        return out;
    }

    public static void clearRecs() {
        d().recs.clear();
        changed();
    }

    // ------------------------------------------------------------------ импорт (Google Takeout, NewPipe)
    /** Сколько добавилось при импорте. */
    public record Added(int subs, int lists, int vids, int later, int history) {
        public boolean any() {
            return subs + lists + vids + later + history > 0;
        }
    }

    /** Влить импортированное, не трогая того, что уже есть. Только из потока игры. */
    public static Added merge(TubeImport.Result r) {
        Data d = d();
        int subs = 0, lists = 0, vids = 0, later = 0, hist = 0;
        for (Sub x : r.subs()) {
            if (x.url() == null || subscribed(x.url())) continue;
            d.subs.add(x);
            subs++;
        }
        for (var e : r.playlists().entrySet()) {
            Own o = null;
            for (Own x : d.playlists) if (x.name.equalsIgnoreCase(e.getKey())) o = x;
            boolean fresh = o == null;
            if (fresh) {
                o = new Own(Long.toString(System.nanoTime(), 36), e.getKey());
                d.playlists.add(o);
            }
            int before = o.vids.size();
            for (Tube.Vid v : e.getValue()) {
                String id = v.id();
                if (o.vids.stream().noneMatch(x -> x.id().equals(id))) o.vids.add(v);
            }
            vids += o.vids.size() - before;
            if (fresh || o.vids.size() > before) lists++;
        }
        for (Tube.Vid v : r.later()) {
            if (inLater(v.id())) continue;
            d.later.add(v);
            later++;
        }
        java.util.Set<String> have = new java.util.HashSet<>();
        for (Seen x : d.history) have.add(x.vid().id());
        for (Seen x : r.history()) {
            if (!have.add(x.vid().id())) continue;
            d.history.add(x);
            hist++;
        }
        d.history.sort((a, b) -> Long.compare(b.at(), a.at()));
        while (d.history.size() > 200) d.history.remove(d.history.size() - 1);
        Added a = new Added(subs, lists, vids, later, Math.min(hist, 200));
        if (a.any()) {
            changed();
            flush(true);
        }
        return a;
    }

    /** Подставить название (и канал), когда оно пришло: во всех списках, где лежит это видео. */
    public static void retitle(String id, String title, String channel, String channelUrl) {
        boolean ch = false;
        for (Own o : d().playlists) ch |= retitle(o.vids, id, title, channel, channelUrl);
        ch |= retitle(d().later, id, title, channel, channelUrl);
        List<Seen> h = d().history;
        for (int i = 0; i < h.size(); i++) {
            Seen x = h.get(i);
            if (!x.vid().id().equals(id)) continue;
            Tube.Vid nv = retitled(x.vid(), title, channel, channelUrl);
            if (nv != x.vid()) {
                h.set(i, new Seen(nv, x.posMs(), x.at()));
                ch = true;
            }
        }
        if (ch) changed();
    }

    private static boolean retitle(List<Tube.Vid> list, String id, String title, String channel, String channelUrl) {
        boolean ch = false;
        for (int i = 0; i < list.size(); i++) {
            Tube.Vid v = list.get(i);
            if (!v.id().equals(id)) continue;
            Tube.Vid nv = retitled(v, title, channel, channelUrl);
            if (nv != v) {
                list.set(i, nv);
                ch = true;
            }
        }
        return ch;
    }

    private static Tube.Vid retitled(Tube.Vid v, String title, String channel, String channelUrl) {
        if (v.title() != null && !v.title().isEmpty()) return v;
        return new Tube.Vid(v.id(), v.url(), title, v.channel() != null ? v.channel() : channel,
                v.channelUrl() != null ? v.channelUrl() : channelUrl, v.seconds(), v.views(), v.ago(), v.thumb(), v.live(), v.avatar(), v.shorts());
    }

    /** Видео без названия (из Takeout): для фоновой подгрузки. */
    public static List<String> untitled(int max) {
        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>();
        for (Own o : d().playlists) for (Tube.Vid v : o.vids) if (v.title() == null || v.title().isEmpty()) ids.add(v.id());
        for (Tube.Vid v : d().later) if (v.title() == null || v.title().isEmpty()) ids.add(v.id());
        for (Seen x : d().history) if (x.vid().title() == null || x.vid().title().isEmpty()) ids.add(x.vid().id());
        List<String> out = new ArrayList<>(ids);
        return out.size() > max ? out.subList(0, max) : out;
    }

    // ------------------------------------------------------------------ смотреть позже
    public static List<Tube.Vid> later() {
        return d().later;
    }

    public static boolean inLater(String id) {
        for (Tube.Vid v : d().later) if (v.id().equals(id)) return true;
        return false;
    }

    public static void toggleLater(Tube.Vid v) {
        if (!d().later.removeIf(x -> x.id().equals(v.id()))) d().later.add(0, v);
        changed();
    }

    // ------------------------------------------------------------------ история
    public static List<Seen> history() {
        return d().history;
    }

    /** Отметить просмотр (и место, где остановились). */
    public static void watched(Tube.Vid v, long posMs) {
        d().history.removeIf(s -> s.vid().id().equals(v.id()));
        d().history.add(0, new Seen(v, posMs, System.currentTimeMillis()));
        while (d().history.size() > 200) d().history.remove(d().history.size() - 1);
        changed();
    }

    public static long resumeMs(String id) {
        for (Seen s : d().history) {
            if (s.vid().id().equals(id)) {
                long total = s.vid().seconds() * 1000;
                // почти досмотрели (или в самом начале) — начинаем сначала
                return total > 0 && (s.posMs() > total - 15_000 || s.posMs() < 10_000) ? 0 : s.posMs();
            }
        }
        return 0;
    }

    public static void forget(String id) {
        d().history.removeIf(s -> s.vid().id().equals(id));
        changed();
    }

    public static void clearHistory() {
        d().history.clear();
        changed();
    }

    // ------------------------------------------------------------------ свои и сохранённые плейлисты
    public static List<Own> playlists() {
        return d().playlists;
    }

    public static Own playlist(String id) {
        for (Own o : d().playlists) if (o.id.equals(id)) return o;
        return null;
    }

    public static Own createPlaylist(String name) {
        Own o = new Own(Long.toString(System.currentTimeMillis(), 36), name);
        d().playlists.add(0, o);
        changed();
        return o;
    }

    public static void renamePlaylist(String id, String name) {
        Own o = playlist(id);
        if (o != null) {
            o.name = name;
            changed();
        }
    }

    public static void deletePlaylist(String id) {
        d().playlists.removeIf(o -> o.id.equals(id));
        changed();
    }

    public static boolean inPlaylist(String listId, String videoId) {
        Own o = playlist(listId);
        if (o == null) return false;
        for (Tube.Vid v : o.vids) if (v.id().equals(videoId)) return true;
        return false;
    }

    public static void togglePlaylist(String listId, Tube.Vid v) {
        Own o = playlist(listId);
        if (o == null) return;
        if (!o.vids.removeIf(x -> x.id().equals(v.id()))) o.vids.add(v);
        changed();
    }

    public static List<Tube.Plist> savedLists() {
        return d().savedLists;
    }

    public static boolean listSaved(String url) {
        for (Tube.Plist p : d().savedLists) if (p.url().equals(url)) return true;
        return false;
    }

    public static void toggleSavedList(Tube.Plist p) {
        if (!d().savedLists.removeIf(x -> x.url().equals(p.url()))) d().savedLists.add(0, p);
        changed();
    }

    // ------------------------------------------------------------------ субтитры
    public static String captionLang() {
        return d().captionLang;
    }

    public static void captionLang(String lang) {
        d().captionLang = lang;
        changed();
    }

    // ------------------------------------------------------------------ качество
    // ------------------------------------------------------------------ громкость видео
    /** Громкость PearTube 0..100 (поверх общей громкости ОС). */
    public static int volume() {
        return d().volume;
    }

    public static void volume(int v) {
        v = Math.max(0, Math.min(100, v));
        if (d().volume == v && !d().muted) return;
        d().volume = v;
        d().muted = false;
        changed();
    }

    public static boolean muted() {
        return d().muted || d().volume == 0;
    }

    public static void muted(boolean m) {
        if (!m && d().volume == 0) d().volume = 50;      // со звуком на нуле «включить звук» = половина
        d().muted = m;
        changed();
    }

    /** Множитель для звука видео 0..1. */
    public static double gain() {
        return muted() ? 0 : d().volume / 100.0;
    }

    // ------------------------------------------------------------------ любимые песни («Музыка»)
    public static List<Tube.Vid> songs() {
        return d().songs;
    }

    public static boolean songLiked(String id) {
        for (Tube.Vid v : d().songs) if (v.id().equals(id)) return true;
        return false;
    }

    public static void toggleSong(Tube.Vid v) {
        if (!d().songs.removeIf(x -> x.id().equals(v.id()))) d().songs.add(0, v);
        changed();
    }

    public static int quality() {
        return d().quality <= 0 ? 720 : d().quality;
    }

    public static void quality(int q) {
        d().quality = q;
        changed();
    }
}

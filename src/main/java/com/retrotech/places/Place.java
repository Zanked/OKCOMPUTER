package com.retrotech.places;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Музыкальное место: круг или помещение, где сама играет музыка. Блоков в мире нет. Что звучит в эту секунду, каждый
 * считает сам по общим часам, поэтому серверу не нужно ничего рассылать, а все внутри слышат одно и то же.
 */
public final class Place {
    public static final int MIN_R = 3, MAX_R = 100, MAX_SOFT = 16, MAX_SONGS = 40, MAX_NAME = 28, MAX_SIDE = 256;
    /** Тишина между песнями, мс. */
    private static final int GAP = 700;

    /** key — отпечаток файла; ready — файл уже лежит на сервере. */
    public record Song(String key, int size, String title, String artist, int seconds, boolean ready) {
        long length() { return seconds * 1000L + GAP; }
        public Song ready(boolean r) { return new Song(key, size, title, artist, seconds, r); }

        void write(FriendlyByteBuf b) {
            b.writeUtf(key, 32);
            b.writeVarInt(size);
            b.writeUtf(title, 100);
            b.writeUtf(artist, 100);
            b.writeVarInt(seconds);
            b.writeBoolean(ready);
        }

        static Song read(FriendlyByteBuf b) { return new Song(b.readUtf(32), b.readVarInt(), b.readUtf(100), b.readUtf(100), b.readVarInt(), b.readBoolean()); }
    }

    /** Что звучит: song, с какого места (мс) и номер запуска — чтобы отличать повторы. */
    public record Now(Song song, long ms, long run) {}

    public int id;
    public String name = "";
    public ResourceLocation dim;
    public boolean room, shuffle, on = true;
    /** Круг: блок в середине и радиус. Помещение: углы включительно. */
    public int x, y, z, r = 16, x2, y2, z2;
    public int volume = 60, soft = 4, from, to, color = 0xFFFA2D48;
    public UUID owner = new UUID(0, 0);
    public String ownerName = "";
    public List<Song> songs = List.of();
    /** Точка отсчёта по часам сервера, мс. */
    public long base;

    public Place copy() {
        Place p = new Place();
        p.id = id;
        p.name = name;
        p.dim = dim;
        p.room = room;
        p.shuffle = shuffle;
        p.on = on;
        p.x = x;
        p.y = y;
        p.z = z;
        p.r = r;
        p.x2 = x2;
        p.y2 = y2;
        p.z2 = z2;
        p.volume = volume;
        p.soft = soft;
        p.from = from;
        p.to = to;
        p.color = color;
        p.owner = owner;
        p.ownerName = ownerName;
        p.songs = songs;
        p.base = base;
        return p;
    }

    // ---------------------------------------------------------------- где
    public double cx() { return room ? (x + x2 + 1) / 2.0 : x + 0.5; }
    public double cy() { return room ? (y + y2 + 1) / 2.0 : y + 0.5; }
    public double cz() { return room ? (z + z2 + 1) / 2.0 : z + 0.5; }

    /** Чем меньше место, тем оно важнее: церковь внутри площади слышна сама. */
    public double size() { return room ? (x2 - x + 1.0) * (y2 - y + 1.0) * (z2 - z + 1.0) : 4.18879 * r * r * r; }

    /** Расстояние до границы: внутри отрицательное. */
    public double edge(double px, double py, double pz) {
        if (!room) return Math.sqrt((px - cx()) * (px - cx()) + (py - cy()) * (py - cy()) + (pz - cz()) * (pz - cz())) - r;
        double dx = Math.max(x - px, px - x2 - 1), dy = Math.max(y - py, py - y2 - 1), dz = Math.max(z - pz, pz - z2 - 1), in = Math.max(dx, Math.max(dy, dz));
        if (in <= 0) return in;
        dx = Math.max(0, dx);
        dy = Math.max(0, dy);
        dz = Math.max(0, dz);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Насколько слышно, 0..1. Круг стихает к краю внутри себя; помещение внутри звучит ровно, а у стен снаружи — приглушённо. */
    public float level(double px, double py, double pz) {
        double d = edge(px, py, pz);
        if (room) return d <= 0 ? 1 : soft > 0 && d < soft ? (float) (0.4 * (1 - d / soft)) : 0;
        if (d >= 0) return 0;
        return soft == 0 ? 1 : (float) Math.min(1, -d / Math.min(soft, r));
    }

    // ---------------------------------------------------------------- когда
    public boolean always() { return from == to; }

    /** dayTime — время мира в тактах. */
    public boolean open(long dayTime) {
        if (from == to) return true;
        int h = (int) (Math.floorMod(dayTime + 6000, 24000L) / 1000);
        return from < to ? h >= from && h < to : h >= from || h < to;
    }

    private List<Song> ready() {
        List<Song> l = new ArrayList<>();
        for (Song s : songs) if (s.ready && s.seconds > 0) l.add(s);
        return l;
    }

    private int[] order(int n, long turn) {
        int[] o = new int[n];
        for (int i = 0; i < n; i++) o[i] = i;
        if (!shuffle || n < 2) return o;
        Random q = new Random(id * 31L + turn * 0x9E3779B97F4A7C15L);
        for (int i = n - 1; i > 0; i--) {
            int j = q.nextInt(i + 1), t = o[i];
            o[i] = o[j];
            o[j] = t;
        }
        return o;
    }

    /** Что играет в момент clock (часы сервера, мс); null — играть нечего. */
    public Now now(long clock) {
        List<Song> l = ready();
        long all = 0;
        for (Song s : l) all += s.length();
        if (all == 0) return null;
        long t = clock - base, turn = Math.floorDiv(t, all), at = Math.floorMod(t, all);
        int[] o = order(l.size(), turn);
        for (int i = 0; i < o.length; i++) {
            Song s = l.get(o[i]);
            if (at < s.length()) return new Now(s, at, turn * o.length + i);
            at -= s.length();
        }
        return null;
    }

    /** Подвинуть отсчёт так, чтобы сейчас играла песня key с места ms: список поменялся, а песня не сбилась. */
    public void seat(long clock, String key, long ms) {
        List<Song> l = ready();
        int[] o = order(l.size(), 0);
        long at = 0;
        for (int i : o) {
            if (l.get(i).key.equals(key)) {
                base = clock - at - ms;
                return;
            }
            at += l.get(i).length();
        }
        base = clock;
    }

    // ---------------------------------------------------------------- проверка и запись
    static boolean goodKey(String k) { return k.length() >= 3 && k.length() <= 30 && k.matches("[0-9a-f]+-[0-9a-f]+"); }

    /** Чужим числам не верим: всё в разумных пределах. */
    void clean() {
        name = name.strip();
        if (name.length() > MAX_NAME) name = name.substring(0, MAX_NAME);
        r = Mth.clamp(r, MIN_R, MAX_R);
        soft = Mth.clamp(soft, 0, MAX_SOFT);
        volume = Mth.clamp(volume, 0, 100);
        from = Math.floorMod(from, 24);
        to = Math.floorMod(to, 24);
        color |= 0xFF000000;
        if (room) {
            int a = Math.min(x, x2), b = Math.max(x, x2), c = Math.min(y, y2), d = Math.max(y, y2), e = Math.min(z, z2), f = Math.max(z, z2);
            x = a;
            x2 = Math.min(b, a + MAX_SIDE);
            y = c;
            y2 = Math.min(d, c + MAX_SIDE);
            z = e;
            z2 = Math.min(f, e + MAX_SIDE);
        }
        List<Song> l = new ArrayList<>();
        for (Song s : songs) if (goodKey(s.key) && s.size > 0 && s.size <= PlaceNet.MAX_FILE && s.seconds > 0 && s.seconds < 36000 && l.size() < MAX_SONGS && l.stream().noneMatch(o -> o.key.equals(s.key))) l.add(s);
        songs = l;
    }

    void write(FriendlyByteBuf b) {
        b.writeVarInt(id);
        b.writeUtf(name, 64);
        b.writeResourceLocation(dim);
        b.writeByte((room ? 1 : 0) | (shuffle ? 2 : 0) | (on ? 4 : 0));
        b.writeInt(x);
        b.writeInt(y);
        b.writeInt(z);
        b.writeVarInt(r);
        if (room) {
            b.writeInt(x2);
            b.writeInt(y2);
            b.writeInt(z2);
        }
        b.writeByte(volume);
        b.writeByte(soft);
        b.writeByte(from);
        b.writeByte(to);
        b.writeInt(color);
        b.writeUUID(owner);
        b.writeUtf(ownerName, 32);
        b.writeVarInt(songs.size());
        for (Song s : songs) s.write(b);
        b.writeLong(base);
    }

    static Place read(FriendlyByteBuf b) {
        Place p = new Place();
        p.id = b.readVarInt();
        p.name = b.readUtf(64);
        p.dim = b.readResourceLocation();
        int f = b.readByte();
        p.room = (f & 1) != 0;
        p.shuffle = (f & 2) != 0;
        p.on = (f & 4) != 0;
        p.x = b.readInt();
        p.y = b.readInt();
        p.z = b.readInt();
        p.r = b.readVarInt();
        if (p.room) {
            p.x2 = b.readInt();
            p.y2 = b.readInt();
            p.z2 = b.readInt();
        }
        p.volume = b.readByte();
        p.soft = b.readByte();
        p.from = b.readByte();
        p.to = b.readByte();
        p.color = b.readInt();
        p.owner = b.readUUID();
        p.ownerName = b.readUtf(32);
        int n = b.readVarInt();
        if (n < 0 || n > MAX_SONGS) throw new io.netty.handler.codec.DecoderException("too many songs: " + n);
        List<Song> l = new ArrayList<>(n);
        for (int i = 0; i < n; i++) l.add(Song.read(b));
        p.songs = l;
        p.base = b.readLong();
        return p;
    }

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("id", id);
        t.putString("name", name);
        t.putString("dim", dim.toString());
        t.putBoolean("room", room);
        t.putBoolean("shuffle", shuffle);
        t.putBoolean("on", on);
        t.putIntArray("box", new int[] {x, y, z, r, x2, y2, z2});
        t.putIntArray("set", new int[] {volume, soft, from, to, color});
        t.putUUID("owner", owner);
        t.putString("ownerName", ownerName);
        ListTag l = new ListTag();
        for (Song s : songs) {
            CompoundTag q = new CompoundTag();
            q.putString("key", s.key);
            q.putInt("size", s.size);
            q.putString("title", s.title);
            q.putString("artist", s.artist);
            q.putInt("seconds", s.seconds);
            l.add(q);
        }
        t.put("songs", l);
        return t;
    }

    static Place load(CompoundTag t) {
        Place p = new Place();
        p.id = t.getInt("id");
        p.name = t.getString("name");
        p.dim = ResourceLocation.tryParse(t.getString("dim"));
        int[] b = t.getIntArray("box"), s = t.getIntArray("set");
        if (p.dim == null || b.length < 7 || s.length < 5) return null;
        p.room = t.getBoolean("room");
        p.shuffle = t.getBoolean("shuffle");
        p.on = t.getBoolean("on");
        p.x = b[0];
        p.y = b[1];
        p.z = b[2];
        p.r = b[3];
        p.x2 = b[4];
        p.y2 = b[5];
        p.z2 = b[6];
        p.volume = s[0];
        p.soft = s[1];
        p.from = s[2];
        p.to = s[3];
        p.color = s[4];
        if (t.hasUUID("owner")) p.owner = t.getUUID("owner");
        p.ownerName = t.getString("ownerName");
        List<Song> l = new ArrayList<>();
        ListTag q = t.getList("songs", Tag.TAG_COMPOUND);
        for (int i = 0; i < q.size(); i++) {
            CompoundTag o = q.getCompound(i);
            l.add(new Song(o.getString("key"), o.getInt("size"), o.getString("title"), o.getString("artist"), o.getInt("seconds"), false));
        }
        p.songs = l;
        p.clean();
        return p;
    }
}

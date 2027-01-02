package com.citygarage.radio;

import com.citygarage.net.Net;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Эфир встроенных станций. Он один на весь сервер и идёт сам по себе: кто настроился на волну, попадает в середину песни,
 * и во всех машинах на этой волне играет одно и то же. Пока волну никто не слушает, ничего не считается.
 */
public final class Air {
    /** Начало имени встроенной станции; дальше — её буква из radio.json. */
    public static final String FM = "fm:";
    public static final List<String> STATIONS = List.of(FM + "c", FM + "r", FM + "n", FM + "o");
    private static final Random RND = new Random();
    private static final Map<String, Air> ALL = new HashMap<>();
    private static final int GAP = 120, LONG_AGO = 600_000;
    /** Часы эфира: стоят, когда игра на паузе. */
    private static long clock, seen;

    private final char letter;
    private final Map<String, List<Clips.Clip>> bags = new HashMap<>();
    /** Последняя запись каждого вида: новая колода не начнётся с неё же. */
    private final Map<String, Clips.Clip> last = new HashMap<>();
    private Net.Item now = Net.Item.NONE;
    private long start;
    private int number, songs, talks;

    private Air(char letter) { this.letter = letter; }

    public static boolean is(String station) { return STATIONS.contains(station); }
    static Air of(String station) { return ALL.computeIfAbsent(station, s -> new Air(s.charAt(FM.length()))); }

    /** Соседняя волна. */
    static String beside(String station, int d) { return STATIONS.get(Math.floorMod(STATIONS.indexOf(station) + d, STATIONS.size())); }

    public static void tick() {
        long t = Util.getMillis(), d = t - seen;
        seen = t;
        clock += d > 2000 ? 50 : d;
    }

    public static void clear() { ALL.clear(); }

    /** Что в эфире сейчас. Номер меняется с каждой новой записью. */
    Net.Item now(MinecraftServer s) {
        if (now.kind() == 0 || clock - start - now.ms() > LONG_AGO) {        // включили впервые или давно не слушали: эфир уже идёт
            play(music());
            start = clock - (long) (now.ms() * RND.nextFloat() * 0.6F);
        }
        while (now.kind() != 0 && clock >= start + now.ms() + GAP) {
            long end = start + now.ms() + GAP;
            play(pick(s));
            start = end;
        }
        return now;
    }

    int at() { return (int) Math.max(0, clock - start); }
    int number() { return number; }

    private void play(Clips.Clip c) {
        now = c == null ? Net.Item.NONE : Clips.item(c);
        number++;
        if (c == null || c.music()) {
            songs++;
            talks = 0;
        } else {
            talks++;
            songs = 0;
        }
    }

    /** Одна-две песни, потом пара слов: позывной или ведущий, за ним реклама, новости или погода. */
    private Clips.Clip pick(MinecraftServer s) {
        Clips.Clip c = null;
        if (songs > 0 && RND.nextFloat() < (songs == 1 ? 0.45F : 0.9F)) c = any(RND.nextFloat() < 0.35F ? "jingle" : "host", "jingle");
        else if (talks == 1 && RND.nextFloat() < 0.7F) c = RND.nextFloat() < 0.55F ? any("ad") : other(s);
        return c != null ? c : music();
    }

    private Clips.Clip other(MinecraftServer s) {
        float f = RND.nextFloat();
        return f < 0.3F ? weather(s) : f < 0.8F ? any("news", "ad") : any("traffic", "ad");
    }

    /** Прогноз только про настоящую погоду. */
    private Clips.Clip weather(MinecraftServer s) {
        ServerLevel l = s.overworld();
        long t = l.getDayTime() % 24000;
        Clips.Clip c = Clips.ALL.get(l.isThundering() ? "w_thunder" : l.isRaining() ? "w_rain" : t > 13000 && t < 23000 ? "w_night" : "w_clear");
        return c != null && c.on(letter) ? c : any("ad");
    }

    private Clips.Clip music() { return any(Clips.MUSIC); }

    /** Случайная запись нужного вида: пока не прозвучат все, повторов нет. */
    private Clips.Clip any(String... kinds) {
        for (String k : kinds) {
            List<Clips.Clip> bag = bags.computeIfAbsent(k, q -> new ArrayList<>());
            if (bag.isEmpty()) {
                for (Clips.Clip c : Clips.ALL.values()) if (c.kind().equals(k) && c.on(letter)) bag.add(c);
                Collections.shuffle(bag, RND);
                if (bag.size() > 1 && bag.get(bag.size() - 1).equals(last.get(k))) Collections.swap(bag, 0, bag.size() - 1);
            }
            if (!bag.isEmpty()) {
                last.put(k, bag.remove(bag.size() - 1));
                return last.get(k);
            }
        }
        return null;
    }
}

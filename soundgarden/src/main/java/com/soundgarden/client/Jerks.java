package com.soundgarden.client;

import com.soundgarden.Soundgarden;
import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;

/**
 * Ловушка рывков: если кадр завис, записывает в soundgarden/jerks.txt, чем в этот миг была занята игра. Пока всё плавно, не делает ничего:
 * отдельный поток раз в несколько миллисекунд смотрит на часы.
 */
final class Jerks {
    /** Кадр длиннее — рывок, мс; за игру пишем не больше стольких. */
    private static final int LONG = 70, MOST = 300, LOOK = 10, SAMPLES = 24;
    private static final Pattern MIXIN = Pattern.compile("^(?:handler|redirect|modify|wrapOperation|localvar|constant|inject)[A-Za-z]*\\$[a-z0-9]+\\$([a-z0-9_]+)\\$");
    /** Под этими именами живут разные моды: нужна и следующая часть. */
    private static final java.util.Set<String> SHARED = java.util.Set.of("github", "gitlab", "zanked", "minecraftforge", "fabricmc");
    private static volatile long began;
    private static volatile boolean watch;
    private static volatile long garbage;
    /** Когда наблюдатель просыпался в последний раз и сколько самое большее проспал за этот кадр, нс. */
    private static volatile long looked, slept;
    private static final List<StackTraceElement[]> SEEN = new ArrayList<>();
    private static Thread render;
    private static long last, calm;
    private static double usual = 16;
    private static int count;
    private static boolean started;

    private static long gc() {
        long t = 0;
        for (GarbageCollectorMXBean b : ManagementFactory.getGarbageCollectorMXBeans()) t += Math.max(0, b.getCollectionTime());
        return t;
    }

    /** Начало каждого кадра. */
    static void frame() {
        long now = System.nanoTime(), was = last;
        last = now;
        Minecraft mc = Minecraft.getInstance();
        boolean on = DrumHints.jerks() && count < MOST && mc.level != null && mc.getOverlay() == null && !mc.isPaused() && mc.isWindowActive();
        if (!on) {
            watch = false;
            calm = now;
            return;
        }
        if (!started) start();
        double ms = (now - was) / 1e6;
        if (watch && now - calm > 5e9) {                                   // первые секунды мира не считаем: он ещё загружается
            if (ms > limit()) caught(ms);
            else usual += (ms - usual) * 0.02;
        }
        synchronized (SEEN) { SEEN.clear(); }
        slept = 0;
        began = now;
        watch = true;
    }

    private static double limit() { return Math.max(LONG, usual * 3); }

    private static void start() {
        started = true;
        render = Thread.currentThread();
        garbage = gc();
        looked = System.nanoTime();
        Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("soundgarden");
        try {
            Files.createDirectories(dir);
            if (Files.exists(dir.resolve("jerks.txt"))) Files.move(dir.resolve("jerks.txt"), dir.resolve("jerks-old.txt"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Soundgarden.LOG.debug("Soundgarden: old jerks stay", e);
        }
        Thread t = new Thread(Jerks::look, "soundgarden-jerks");
        t.setDaemon(true);
        t.start();
    }

    private static void look() {
        while (true) {
            try {
                Thread.sleep(LOOK);
            } catch (InterruptedException e) {
                return;
            }
            long t = System.nanoTime();
            slept = Math.max(slept, t - looked);
            looked = t;
            if (!watch) continue;
            long at = began;
            if (System.nanoTime() - at < 45e6) {
                garbage = gc();
                continue;
            }
            StackTraceElement[] s = render.getStackTrace();
            synchronized (SEEN) { if (began == at && SEEN.size() < SAMPLES) SEEN.add(s); }
        }
    }

    private static void caught(double ms) {
        count++;
        List<StackTraceElement[]> l;
        synchronized (SEEN) { l = List.copyOf(SEEN); }
        long trash = gc() - garbage;
        double was = usual, still = Math.min(ms, Math.max(slept, System.nanoTime() - looked) / 1e6);
        Util.ioPool().execute(() -> write(ms, was, trash, still, l));
    }

    private static boolean plain(StackTraceElement e) {
        String c = e.getClassName();
        return c.startsWith("java.") || c.startsWith("jdk.") || c.startsWith("sun.") || c.startsWith("org.lwjgl.system");
    }

    /** Чей это мод: метод, вставленный миксином, носит его имя; иначе — по пакету. null — сама игра. */
    private static String mod(StackTraceElement e) {
        Matcher m = MIXIN.matcher(e.getMethodName());
        if (m.find()) return m.group(1);
        String c = e.getClassName();
        for (String own : new String[]{"net.minecraft.", "org.apache.logging.", "com.mojang.", "net.neoforged.", "org.lwjgl.", "java.", "jdk.", "sun.", "it.unimi.", "cpw.mods.", "io.netty.", "org.joml.", "org.spongepowered.", "com.llamalad7."}) if (c.startsWith(own)) return null;
        String[] p = c.split("\\.");
        return p.length < 3 ? p[0] : SHARED.contains(p[1]) ? p[0] + "." + p[1] + "." + p[2] : p[0] + "." + p[1];
    }

    private static String line(StackTraceElement e) { return e.getClassName().substring(e.getClassName().lastIndexOf('.') + 1) + "." + e.getMethodName(); }

    private static void write(double ms, double was, long trash, double still, List<StackTraceElement[]> seen) {
        Map<String, Integer> who = new HashMap<>();
        Map<String, Integer> where = new HashMap<>();
        Map<String, StackTraceElement[]> sample = new HashMap<>();
        int logs = 0;
        for (StackTraceElement[] s : seen) {
            String mod = null, top = "";
            boolean log = false;
            for (StackTraceElement e : s) {
                log |= e.getClassName().startsWith("org.apache.logging.");
                if (top.isEmpty() && !plain(e)) top = line(e);
                if (mod == null) mod = mod(e);
            }
            if (log) logs++;
            who.merge(mod == null ? "the game" : mod, 1, Integer::sum);
            where.merge(top, 1, Integer::sum);
            sample.putIfAbsent(top, s);
        }
        StringBuilder b = new StringBuilder();
        b.append(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))).append(String.format("  frame %.0f ms instead of %.0f", ms, was));
        if (trash > 0) b.append(", garbage collection ").append(trash).append(" ms");
        b.append('\n');
        if (still > Math.max(60, ms * 0.6) && trash < still / 2) b.append(String.format("  everything stood still for %.0f ms, even this watcher: most likely Windows, the disk or another program, not a mod%n", still));
        if (logs * 5 >= seen.size() && logs > 0) b.append("  writing to the log: ").append(Math.round(100F * logs / seen.size())).append("%\n");
        if (!who.isEmpty()) b.append("  whose code: ").append(top(who, 3, seen.size())).append('\n');
        where.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(2).forEach(w -> {
            b.append("  ").append(w.getValue()).append(" of ").append(seen.size()).append(": ");
            int n = 0;
            for (StackTraceElement e : sample.get(w.getKey())) {
                if (plain(e)) continue;
                if (n++ > 0) b.append(" < ");
                b.append(line(e));
                if (n >= 14) break;
            }
            b.append('\n');
        });
        b.append('\n');
        try {
            Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve("soundgarden/jerks.txt"), b, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            Soundgarden.LOG.debug("Soundgarden: cannot write jerks", e);
        }
    }

    private static String top(Map<String, Integer> m, int n, int all) {
        return m.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(n).map(e -> e.getKey() + " " + Math.round(100F * e.getValue() / all) + "%").collect(java.util.stream.Collectors.joining(", "));
    }

    private Jerks() {}
}

package com.retrotech.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Личные данные ОС и телефона — свои для каждого мира и сервера: paranoid/worlds/&lt;мир&gt;/. Это рабочая копия:
 * сам аккаунт лежит в мире (см. {@link Account}), сюда приезжает и отсюда отправляются изменения. В первый раз в мире берётся копия прежних общих файлов из paranoid/ — ничего не теряется;
 * только приложения в каждом мире ставят заново.
 * Фото, музыка и аккаунт PearTube остаются общими.
 */
public final class Profile {
    private static String key;
    private static boolean checked;
    /** Меняется при смене мира/сервера — хранилища перечитывают свои файлы. */
    public static int version;

    private static Path root() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("paranoid");
    }

    /** Имя папки текущего мира/сервера или null (главное меню). */
    private static String compute() {
        var mc = Minecraft.getInstance();
        try {
            if (mc.getSingleplayerServer() != null) {
                Path p = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
                return p == null ? null : "world_" + clean(p.toString());
            }
            if (mc.getCurrentServer() != null && mc.getCurrentServer().ip != null) return "server_" + clean(mc.getCurrentServer().ip);
        } catch (Exception ignored) {
            // мир ещё не готов — спросим в следующий тик
        }
        return null;
    }

    private static String clean(String s) {
        String c = s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
        if (c.length() > 60) c = c.substring(0, 60) + "_" + Integer.toHexString(s.hashCode());
        return c.isEmpty() ? "_" : c;
    }

    public static String key() {
        if (!checked) {
            checked = true;
            key = compute();
        }
        return key;
    }

    private static Object lastServer, lastData;

    /** Каждый тик клиента: зашли в другой мир — дописать старое и перечитать новое. */
    public static void tick() {
        var mc = Minecraft.getInstance();
        Object srv = mc.getSingleplayerServer(), data = mc.getCurrentServer();
        if (checked && srv == lastServer && data == lastData) return;      // тот же мир — ничего не считаем
        lastServer = srv;
        lastData = data;
        String k = compute();
        if (!checked) {
            checked = true;
            key = k;
            return;
        }
        if (Objects.equals(k, key)) return;
        guest = false;
        flushAll();                                                   // ещё в папку прежнего мира
        key = k;
        version++;
        reloadAll();
    }

    /** Папка текущего мира или null (главное меню). */
    static Path dir() {
        String k = key();
        return k == null ? null : root().resolve("worlds").resolve(k);
    }

    static Path worlds() {
        return root().resolve("worlds");
    }

    // ---- гость за чужим компьютером: чистый стол, после ухода всё стирается (телефон остаётся своим)
    private static boolean guest;

    public static boolean guest() {
        return guest;
    }

    private static boolean guestFile(String name) {
        return guest && !name.startsWith("phone") && !name.equals("calls.json") && !name.equals("horror.json");
    }

    public static void guest(boolean on) {
        if (guest == on) return;
        flushAll();
        SaveIo.drain();
        guest = on;
        wipeGuest();
        version++;
        reloadAll();
    }

    private static Path guestDir() {
        return root().resolve("guest");
    }

    private static void wipeGuest() {
        Path d = guestDir();
        if (!Files.isDirectory(d)) return;
        try (var s = Files.list(d)) {
            for (Path p : s.toList()) Files.deleteIfExists(p);
        } catch (Exception ignored) {
            // не стёрлось — сотрём в следующий раз
        }
    }

    /** Файлы аккаунта сменились: забыть прочитанное. */
    static void reload() {
        version++;
        reloadAll();
    }

    /** Файл name текущего мира; если его ещё нет — копия прежнего общего файла (один раз). */
    public static Path file(String name) {
        String k = key();
        if (k == null) return root().resolve(name);
        if (guestFile(name)) return guestDir().resolve(name);
        Path f = root().resolve("worlds").resolve(k).resolve(name);
        if (!Account.fresh() && !Files.exists(f)) {
            Path legacy = root().resolve(name);
            try {
                if (Files.isRegularFile(legacy)) {
                    Files.createDirectories(f.getParent());
                    String bare = bare(name, legacy);
                    if (bare != null) Files.writeString(f, bare);
                    else Files.copy(legacy, f, StandardCopyOption.COPY_ATTRIBUTES);
                }
            } catch (Exception ignored) {
                // не скопировалось — начнём с чистого файла
            }
        }
        return f;
    }

    /** Списки приложений в новый мир не переносятся: на компьютере и телефоне сначала только PearStore и «Настройки». */
    private static String bare(String name, Path legacy) throws java.io.IOException {
        boolean phone = name.equals("phone.json");
        if (!phone && !name.equals("apps.json")) return null;
        try {
            JsonObject o = JsonParser.parseString(Files.readString(legacy)).getAsJsonObject();
            if (!phone) o.add("installed", new JsonArray());
            else if (o.has("phones")) for (var e : o.getAsJsonObject("phones").entrySet()) e.getValue().getAsJsonObject().add("installed", new JsonArray());
            return o.toString();
        } catch (RuntimeException e) {
            return "{}";                                              // прежний файл испорчен — начнём с чистого
        }
    }

    /** Файл, общий для всех миров и серверов. */
    public static Path shared(String name) {
        return root().resolve(name);
    }

    static void flushAll() {
        com.retrotech.client.english.Progress.flush();
        com.retrotech.client.jigsaw.JigSave.flush();
        com.retrotech.client.os.apps.Events.flushForSwitch();
        com.retrotech.client.phone.Phone.flushForSwitch();
        com.retrotech.client.puzzle.PuzzleStore.saveAll();
    }

    private static void reloadAll() {
        SaveIo.drain();                                               // данные прежнего мира уже на диске — можно читать новые
        com.retrotech.client.os.Installed.reload();
        com.retrotech.client.os.Desk.reload();
        com.retrotech.client.os.apps.Events.reload();
        com.retrotech.client.phone.ClientCalls.reload();
        com.retrotech.client.phone.Phone.reloadForSwitch();
        com.retrotech.client.puzzle.PuzzleStore.reload();
    }

    private Profile() {}
}

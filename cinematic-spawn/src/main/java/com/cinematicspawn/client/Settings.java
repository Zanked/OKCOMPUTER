package com.cinematicspawn.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.cinematicspawn.Kind;
import com.cinematicspawn.Prefs;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;

/** Выбор игрока лежит у него в config/cinematic_spawn.json и при входе уходит на сервер. */
final class Settings {
    private static Prefs now;

    private static Path file() { return FMLPaths.CONFIGDIR.get().resolve("cinematic_spawn.json"); }

    static Prefs prefs() {
        if (now != null) return now;
        now = Prefs.USUAL;
        try {
            if (Files.exists(file())) {
                JsonObject o = JsonParser.parseString(Files.readString(file())).getAsJsonObject();
                now = new Prefs(o.get("style").getAsInt(), o.get("moments").getAsInt(), o.get("speed").getAsInt(), o.get("color").getAsInt()).fixed();
            }
        } catch (IOException | RuntimeException e) {                          // испорченный файл — просто обычные настройки
            LogUtils.getLogger().warn("Could not read {}", file(), e);
        }
        return now;
    }

    static void set(Prefs v) {
        now = v.fixed();
        JsonObject o = new JsonObject();
        o.addProperty("style", now.style());
        o.addProperty("moments", now.mask());
        o.addProperty("speed", now.speed());
        o.addProperty("color", now.color());
        try {
            Files.writeString(file(), o.toString());
        } catch (IOException e) {
            LogUtils.getLogger().warn("Could not save {}", file(), e);
        }
        tell();
    }

    static void tell() {
        var net = Minecraft.getInstance().getConnection();
        if (net != null && net.hasChannel(Prefs.TYPE)) PacketDistributor.sendToServer(prefs());
    }

    static boolean on(Kind k) { return prefs().on(k); }

    private Settings() {}
}

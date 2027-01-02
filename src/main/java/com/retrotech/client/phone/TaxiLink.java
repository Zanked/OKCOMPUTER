package com.retrotech.client.phone;

import com.mojang.logging.LogUtils;
import com.retrotech.client.music.Library;
import com.retrotech.client.music.Library.Track;
import com.retrotech.client.music.MusicPlayer;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.fml.ModList;

/** Связь с модом City Vehicles. Мягкая: без него приложения «Такси» просто нет, а телефон работает как раньше. */
public final class TaxiLink {
    private static Boolean on;
    private static Method state, send, version, riding, words, wordsId, shown;
    private static boolean rode, ours;

    public static boolean on() {
        if (on == null) on = link();
        return on;
    }

    private static boolean link() {
        if (!com.retrotech.Neighbours.here(com.retrotech.Neighbours.VEHICLES)) return false;
        try {
            Class<?> c = com.retrotech.Neighbours.type(com.retrotech.Neighbours.VEHICLES, "client.TaxiPhone");
            state = c.getMethod("state");
            send = c.getMethod("send", CompoundTag.class);
            version = c.getMethod("version");
            riding = c.getMethod("riding");
            try {
                words = c.getMethod("words");
                wordsId = c.getMethod("wordsId");
                shown = c.getMethod("shown");
            } catch (NoSuchMethodException e) {                       // «Транспорт» чуть старше: слова водителя он рисует сам
                words = null;
            }
            return true;
        } catch (ReflectiveOperationException | LinkageError e) {      // старая версия «Транспорта»: такси в нём ещё нет
            LogUtils.getLogger().info("OK COMPUTER: no taxi in this version of City Vehicles");
            return false;
        }
    }

    private static Object call(Method m, Object... args) {
        try {
            return m.invoke(null, args);
        } catch (ReflectiveOperationException e) {
            LogUtils.getLogger().warn("OK COMPUTER: taxi link", e);
            return null;
        }
    }

    static CompoundTag state() {
        return on() && call(state) instanceof CompoundTag t ? t : new CompoundTag();
    }

    private static long heard = -1;

    /** Приложение на экране; новая реплика водителя или null. */
    static String words() {
        if (!on() || words == null) return null;
        call(shown);
        long id = call(wordsId) instanceof Long l ? l : 0;
        boolean fresh = heard >= 0 && id != heard;
        heard = id;
        return fresh && call(words) instanceof String s ? s : null;
    }

    static long version() {
        return on() && call(version) instanceof Long l ? l : 0;
    }

    /** Просьба такси: пары «имя, значение». */
    static void send(Object... kv) {
        if (!on()) return;
        CompoundTag t = new CompoundTag();
        for (int i = 0; i < kv.length; i += 2) {
            String k = (String) kv[i];
            if (kv[i + 1] instanceof Integer n) t.putInt(k, n);
            else if (kv[i + 1] instanceof Boolean b) t.putBoolean(k, b);
            else t.putString(k, String.valueOf(kv[i + 1]));
        }
        call(send, t);
    }

    /** Поехали — телефон убирается и, если просили, включает музыку; приехали — выключает то, что включил сам. */
    public static void tick() {
        if (on == null || !on) return;
        boolean now = call(riding) instanceof Boolean b && b;
        if (now == rode) return;
        rode = now;
        if (now) {
            if (Minecraft.getInstance().screen instanceof PhoneScreen) Phone.close();
            if (!PhoneTaxi.radio || MusicPlayer.playing()) return;
            List<Track> all = new ArrayList<>(Library.get().tracks);
            if (all.isEmpty()) return;
            Collections.shuffle(all);
            Tunes.play(all, 0);
            ours = true;
        } else if (ours) {
            ours = false;
            if (Tunes.playing()) MusicPlayer.pause();
        }
    }

    private TaxiLink() {}
}

package com.gruppa.client;

import com.gruppa.Gruppa;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Мостик к плееру RetroTech (компьютер и телефон): играет ли музыка и насколько громко звучат низ, середина и верх. Мода нет — мостик просто молчит. */
final class RetroBridge {
    private static MethodHandle playing, position, meter, current, next, path, url;
    private static boolean tried;

    static boolean installed() {
        if (!tried) {
            tried = true;
            try {
                MethodHandles.Lookup l = MethodHandles.publicLookup();
                Class<?> p = Class.forName("com.retrotech.client.music.MusicPlayer"), m = Class.forName("com.retrotech.client.music.Meter");
                playing = l.findStatic(p, "playing", MethodType.methodType(boolean.class));
                position = l.findStatic(p, "positionMs", MethodType.methodType(long.class, float.class));
                Class<?> t = Class.forName("com.retrotech.client.music.Library$Track");
                MethodType any = MethodType.methodType(Object.class);
                current = l.findStatic(p, "current", MethodType.methodType(t)).asType(any);
                next = l.findStatic(p, "upNext", MethodType.methodType(java.util.List.class, int.class));
                path = l.findVirtual(t, "path", MethodType.methodType(java.nio.file.Path.class)).asType(MethodType.methodType(java.nio.file.Path.class, Object.class));
                url = l.findVirtual(t, "url", MethodType.methodType(String.class)).asType(MethodType.methodType(String.class, Object.class));
                meter = l.findStatic(m, "at", MethodType.methodType(void.class, long.class, float[].class));
            } catch (ClassNotFoundException e) {
                meter = null;
            } catch (ReflectiveOperationException e) {
                Gruppa.LOG.warn("Gruppa: RetroTech player has changed, computer music is off", e);
                meter = null;
            }
        }
        return meter != null;
    }

    static boolean levels(float[] out) {
        if (!installed()) return false;
        try {
            if (!(boolean) playing.invokeExact()) return false;
            meter.invokeExact((long) position.invokeExact(1F), out);
            return true;
        } catch (Throwable t) {
            Gruppa.LOG.warn("Gruppa: cannot read RetroTech player", t);
            meter = null;
            return false;
        }
    }

    private static java.nio.file.Path file(Object track) throws Throwable { return track == null || (String) url.invokeExact(track) != null ? null : (java.nio.file.Path) path.invokeExact(track); }

    /** Файл песни, которая сейчас включена; null — ничего или песня идёт из сети. */
    static java.nio.file.Path song() {
        if (!installed()) return null;
        try {
            return file((Object) current.invokeExact());
        } catch (Throwable t) {
            return broken(t);
        }
    }

    /** Файл следующей песни в очереди. */
    static java.nio.file.Path nextSong() {
        if (!installed()) return null;
        try {
            java.util.List<?> l = (java.util.List<?>) next.invokeExact(1);
            return l.isEmpty() ? null : file(l.getFirst());
        } catch (Throwable t) {
            return broken(t);
        }
    }

    /** Место в песне, мс; меньше нуля — музыка стоит. */
    static double position() {
        if (!installed()) return -1;
        try {
            return (boolean) playing.invokeExact() ? (long) position.invokeExact(1F) : -1;
        } catch (Throwable t) {
            broken(t);
            return -1;
        }
    }

    private static java.nio.file.Path broken(Throwable t) {
        Gruppa.LOG.warn("Gruppa: cannot read RetroTech player", t);
        meter = null;
        return null;
    }

    private RetroBridge() {}
}

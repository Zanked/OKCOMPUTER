package com.gruppa.client;

import com.gruppa.Gruppa;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Мостик к плееру RetroTech (компьютер и телефон): играет ли музыка и насколько громко звучат низ, середина и верх. Мода нет — мостик просто молчит. */
final class RetroBridge {
    private static MethodHandle playing, position, meter;
    private static boolean tried;

    static boolean installed() {
        if (!tried) {
            tried = true;
            try {
                MethodHandles.Lookup l = MethodHandles.publicLookup();
                Class<?> p = Class.forName("com.retrotech.client.music.MusicPlayer"), m = Class.forName("com.retrotech.client.music.Meter");
                playing = l.findStatic(p, "playing", MethodType.methodType(boolean.class));
                position = l.findStatic(p, "positionMs", MethodType.methodType(long.class, float.class));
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

    private RetroBridge() {}
}

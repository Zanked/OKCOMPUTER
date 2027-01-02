package com.soundgarden.music;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Репертуар пульта: произведения, чьи авторы умерли больше ста лет назад. Ноты лежат в моде файлами .mid. */
public final class Classics {
    public static final List<String> ALL = List.of("king", "nacht", "fate", "napoli", "anitra", "canon", "air", "dies", "bald", "blitz", "brindisi", "queen", "ave", "toccata", "turca", "elise", "clair", "gymno", "rag");
    /** Чей jar держит ноты: их приносит аддон. */
    public static Class<?> home = Classics.class;
    private static final Map<String, Piece> READY = new ConcurrentHashMap<>();

    public static Piece get(int i) { return get(ALL.get(Math.floorMod(i, ALL.size()))); }

    public static Piece get(String id) {
        return READY.computeIfAbsent(id, k -> {
            try (InputStream in = home.getResourceAsStream("/soundgarden_pieces/" + k + ".mid")) {
                if (in == null) throw new IOException("нет нот " + k);
                return Piece.read(in.readAllBytes());
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private Classics() {}
}

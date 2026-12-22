package com.retrotech.client.english;

/** Заглушка: запоминает, что просили сказать. */
final class Voice {
    static final java.util.Map<String, java.util.Set<String>> ASKED = new java.util.TreeMap<>();

    static void play(Course.Unit unit, String text, boolean slow) {
        Course.Word w = Course.get().byName.get(text.toLowerCase(java.util.Locale.ROOT));
        ASKED.computeIfAbsent(w != null && w.en().equals(text) ? w.unit().id : unit.id, k -> new java.util.TreeSet<>()).add(text);
    }

    static void stop() {}

    static int length(Course.Unit u, String s) throws java.io.IOException {
        return 1000;
    }
}

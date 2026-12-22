package com.retrotech.client.puzzle;

/** Без звука. Считает вызовы. */
final class PzSound {
    static int calls;
    static boolean on() { return PuzzleStore.on("sound", true); }
    static void dig(int theme) { calls++; }
    static void sweep(int cells) {}
    static void flag(boolean on) { calls++; }
    static void boom() { calls++; }
    static void pop(int k) { calls++; }
    static void win() { calls++; }
    static void put() { calls++; }
    static void note() { calls++; }
    static void line() { calls++; }
    static void wrong() { calls++; }
    static void hint() { calls++; }
    static void click() { calls++; }
    static void slide() { calls++; }
    static void merge(int v) { calls++; }
    static void eat(int c) { calls++; }
    static void fish() { calls++; }
    static void cake() { calls++; }
    static void zap(int k) { calls++; }
    static void special() { calls++; }
    static void meow() { calls++; }
    static void crack() { calls++; }
    static void swap(boolean ok) { calls++; }
    static void card() { calls++; }
    static void home(int r) { calls++; }
    static void shuffle() { calls++; }
    static void tick() {}
}

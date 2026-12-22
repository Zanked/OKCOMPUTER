package com.retrotech.config;

public class OsConfig {
    public static class Int {
        public int v;

        public Integer get() {
            return v;
        }
    }

    public static final Int APPEARANCE = new Int(), ACCENT = new Int();
}

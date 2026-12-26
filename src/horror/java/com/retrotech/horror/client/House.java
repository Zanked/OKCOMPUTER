package com.retrotech.horror.client;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Дом: детали (вершины, где стоят, чем освещены) и стены для ходьбы. Файл пишет tools/horror/house.py. */
final class House {
    static final int HALL = 0, KITCHEN = 1, STUDY = 2, BEDROOM = 3, LONG = 4, CLOSET = 5, GLOW = 6, VOID = 7, SCREEN = 8, SKIN = 9;

    static final class Part {
        final String name;
        final int group, first, count;
        /** Точка, вокруг которой деталь крутится. */
        float x, y, z, scale = 1;
        /** Рисуется ли сейчас; поворот вокруг вертикали. */
        boolean on = true;
        float turn;
        /** Длинный коридор стоит отдельно от дома. */
        boolean away;
        final boolean bedroom;

        Part(String name, int group, int first, int count, float x, float y, float z) {
            this.name = name;
            this.group = group;
            this.first = first;
            this.count = count;
            this.x = x;
            this.y = y;
            this.z = z;
            bedroom = group == BEDROOM || name.endsWith("_bed") || name.equals("nightlamp");
        }
    }

    final List<Part> parts = new ArrayList<>();
    private final Map<String, Part> byName = new HashMap<>();
    /** Вершины: x, y, z, u, v. */
    final float[] data;
    /** Стены и мебель сверху: x0, z0, x1, z1. */
    final float[] walls;

    House(InputStream raw) throws IOException {
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(raw, 1 << 16))) {
            if (in.readInt() != 0x484F5553) throw new IOException("not a house");
            int n = in.readInt(), at = 0;
            float[] d = new float[1 << 16];
            for (int i = 0; i < n; i++) {
                byte[] name = new byte[in.readUnsignedShort()];
                in.readFully(name);
                int group = in.readByte();
                float x = in.readFloat(), y = in.readFloat(), z = in.readFloat();
                int count = in.readInt();
                if (at + count * 5 > d.length) d = java.util.Arrays.copyOf(d, Math.max(d.length * 2, at + count * 5));
                for (int k = 0; k < count * 5; k++) d[at + k] = in.readFloat();
                Part p = new Part(new String(name, java.nio.charset.StandardCharsets.UTF_8), group, at / 5, count, x, y, z);
                if (group == SCREEN) whole(d, at, count);
                p.away = count > 0 && x + d[at] > 10;
                at += count * 5;
                parts.add(p);
                byName.put(p.name, p);
            }
            data = java.util.Arrays.copyOf(d, at);
            walls = new float[in.readInt() * 4];
            for (int i = 0; i < walls.length; i++) walls[i] = in.readFloat();
        }
    }

    /** Экрану монитора нужна вся картинка целиком, а не кусок общего листа. */
    private static void whole(float[] d, int at, int count) {
        for (int k = 3; k < 5; k++) {
            float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
            for (int i = 0; i < count; i++) {
                lo = Math.min(lo, d[at + i * 5 + k]);
                hi = Math.max(hi, d[at + i * 5 + k]);
            }
            for (int i = 0; i < count; i++) d[at + i * 5 + k] = (d[at + i * 5 + k] - lo) / (hi - lo);
        }
    }

    Part part(String name) {
        Part p = byName.get(name);
        if (p == null) throw new IllegalStateException("no part " + name);
        return p;
    }

    void show(boolean on, String... names) {
        for (String n : names) part(n).on = on;
    }
}

package com.retrotech.games.engine;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Все детали цеха: один общий список вершин (x, y, z, u, v). Свет и тени уже запечены в текстуру, поэтому в игре
 * ничего не считается — детали просто рисуются. Файл делает tools/games/gen_cakes_mesh.py.
 */
public final class Model {
    public static final int FLOATS = 5;
    public final float[] data;
    /** По две записи на деталь: непрозрачная часть и полупрозрачная (первая вершина и число вершин). */
    public final int[] first, count;
    /** Где деталь стоит в цеху. */
    public final float[] pivot;
    private final Map<String, Integer> ids = new HashMap<>();

    private Model(ByteBuffer b) throws IOException {
        if (b.getInt() != 0x314D5452) throw new IOException("not a cakes model");
        int n = b.getInt();
        b.getInt();
        b.getInt();
        first = new int[n * 2];
        count = new int[n * 2];
        pivot = new float[n * 3];
        float[] d = new float[b.remaining() / 4];
        int at = 0;
        for (int i = 0; i < n; i++) {
            byte[] name = new byte[b.getShort() & 0xFFFF];
            b.get(name);
            ids.put(new String(name, StandardCharsets.UTF_8), i);
            for (int k = 0; k < 3; k++) pivot[i * 3 + k] = b.getFloat();
            for (int k = 0; k < 2; k++) {
                int c = b.getInt();
                first[i * 2 + k] = at / FLOATS;
                count[i * 2 + k] = c;
                for (int j = 0; j < c * FLOATS; j++) d[at++] = b.getFloat();
            }
        }
        data = java.util.Arrays.copyOf(d, at);
    }

    public static Model read(InputStream in) throws IOException {
        return new Model(ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN));
    }

    public int id(String name) {
        Integer i = ids.get(name);
        if (i == null) throw new IllegalStateException("no part " + name);
        return i;
    }

    public int[] all(String prefix, String... names) {
        int[] o = new int[names.length];
        for (int i = 0; i < o.length; i++) o[i] = id(prefix + names[i]);
        return o;
    }
}

package com.neonandwood.studio;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Значки 32x32: силуэты (сама картинка — в текстуре studio_icons). Файл пишет tools/gen_studio.py. */
public final class SignIcons {
    private static final List<String> NAMES = new ArrayList<>();
    private static final List<int[]> ROWS = new ArrayList<>();
    /** Значков в ряду листа текстуры. */
    public static final int PER_ROW = 8;

    static {
        try (InputStream raw = SignIcons.class.getResourceAsStream("/assets/neon_and_wood/studio/icons.bin");
             DataInputStream in = new DataInputStream(java.util.Objects.requireNonNull(raw, "icons.bin"))) {
            int n = in.readUnsignedByte();
            for (int i = 0; i < n; i++) {
                NAMES.add(in.readUTF());
                int[] r = new int[32];
                for (int y = 0; y < 32; y++) r[y] = in.readInt();
                ROWS.add(r);
            }
        } catch (IOException e) {
            throw new IllegalStateException("icons.bin", e);
        }
    }

    public static List<String> names() {
        return java.util.Collections.unmodifiableList(NAMES);
    }

    static boolean solid(int icon, int x, int y) {
        return x >= 0 && y >= 0 && x < 32 && y < 32 && (ROWS.get(icon)[y] >>> x & 1) != 0;
    }

    private SignIcons() {}
}

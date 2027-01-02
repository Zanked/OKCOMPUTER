package com.soundgarden.music;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Своя музыка игрока: отпечаток файла, название, длина и что внутри — ноты или запись. Сам файл сюда не входит. */
public record Tune(String id, String title, int ms, boolean notes) {
    public static final int MAX_NOTES = Piece.MAX_BYTES, MAX_OGG = 16 << 20, MAX_MS = 20 * 60 * 1000;

    public boolean ok() { return hex(id) && !title.isBlank() && title.length() <= 64 && ms >= 1000 && ms <= MAX_MS; }

    /** Отпечаток годится и в имя файла: одни цифры и буквы a-f. */
    public static boolean hex(String s) { return s != null && s.length() == 40 && s.chars().allMatch(c -> c >= '0' && c <= '9' || c >= 'a' && c <= 'f'); }

    public static int limit(boolean notes) { return notes ? MAX_NOTES : MAX_OGG; }

    public static String print(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(b));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Похоже ли содержимое на то, чем назвалось. */
    public static boolean real(byte[] b, boolean notes) {
        if (b.length < 32 || b.length > limit(notes)) return false;
        if (!notes) return b[0] == 'O' && b[1] == 'g' && b[2] == 'g' && b[3] == 'S';
        for (int i = 0; i + 4 < 64 && i + 4 < b.length; i++) if (b[i] == 'M' && b[i + 1] == 'T' && b[i + 2] == 'h' && b[i + 3] == 'd') return true;
        return false;
    }

    /** Длина .ogg, мс: по отметке времени на последней странице, без расшифровки. */
    public static int oggMs(byte[] b) throws IOException {
        int rate = 0;
        for (int i = 0; i + 16 < Math.min(b.length, 4096); i++) if (b[i] == 1 && b[i + 1] == 'v' && b[i + 2] == 'o' && b[i + 3] == 'r' && b[i + 4] == 'b' && b[i + 5] == 'i' && b[i + 6] == 's') {
            rate = b[i + 12] & 255 | (b[i + 13] & 255) << 8 | (b[i + 14] & 255) << 16;
            break;
        }
        if (rate < 8000 || rate > 192000) throw new IOException("не Vorbis");
        for (int i = b.length - 27; i >= 0; i--) if (b[i] == 'O' && b[i + 1] == 'g' && b[i + 2] == 'g' && b[i + 3] == 'S') {
            long n = 0;
            for (int k = 7; k >= 0; k--) n = n << 8 | b[i + 6 + k] & 255;
            if (n > 0) return (int) Math.min(Integer.MAX_VALUE, n * 1000 / rate);
        }
        throw new IOException("файл оборван");
    }
}

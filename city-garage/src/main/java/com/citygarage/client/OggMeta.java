package com.citygarage.client;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Locale;

/** Читает теги Vorbis-комментариев, длительность и встроенную обложку из .ogg без декодирования звука. */
public final class OggMeta {
    private static final int MAX_COMMENT = 24 << 20;

    public String title, artist, album, year;
    public int number, disc;
    public int sampleRate, channels;
    public long seconds, ms;
    public byte[] picture;

    public static OggMeta read(Path file) throws IOException {
        OggMeta m = tags(file);
        m.ms = m.sampleRate > 0 ? Math.max(0, lastGranule(file)) * 1000 / m.sampleRate : 0;
        m.seconds = m.ms / 1000;
        return m;
    }

    /** Только теги и обложка, без длительности. */
    public static OggMeta tags(Path file) throws IOException {
        try (InputStream in = new BufferedInputStream(Files.newInputStream(file), 1 << 16)) {
            return tags(in);
        }
    }

    public static OggMeta tags(InputStream in) throws IOException {
        OggMeta m = new OggMeta();
        Packets p = new Packets(in);
        byte[] id = p.next(1 << 16);
        if (id == null || id.length < 16 || id[0] != 1 || !isVorbis(id)) throw new IOException("not an Ogg Vorbis file");
        m.channels = id[11] & 0xFF;
        m.sampleRate = le32(id, 12);
        byte[] comment = p.next(MAX_COMMENT);
        if (comment != null && comment.length > 7 && comment[0] == 3 && isVorbis(comment)) m.parseComments(comment);
        return m;
    }

    private static boolean isVorbis(byte[] b) {
        return b.length >= 7 && b[1] == 'v' && b[2] == 'o' && b[3] == 'r' && b[4] == 'b' && b[5] == 'i' && b[6] == 's';
    }

    private void parseComments(byte[] b) {
        int o = 7;
        if (o + 4 > b.length) return;
        int vendor = le32(b, o);
        o += 4;
        if (vendor < 0 || o + vendor > b.length) return;
        o += vendor;
        if (o + 4 > b.length) return;
        int count = le32(b, o);
        o += 4;
        for (int i = 0; i < count && o + 4 <= b.length; i++) {
            int len = le32(b, o);
            o += 4;
            if (len < 0 || o + len > b.length) return;
            int eq = -1;
            for (int k = o; k < o + len && k < o + 64; k++) if (b[k] == '=') { eq = k; break; }
            if (eq > o) {
                String key = new String(b, o, eq - o, StandardCharsets.US_ASCII).toUpperCase(Locale.ROOT);
                int vo = eq + 1, vl = o + len - vo;
                switch (key) {
                    case "TITLE" -> title = text(b, vo, vl, title);
                    case "ARTIST" -> artist = text(b, vo, vl, artist);
                    case "ALBUMARTIST" -> { if (artist == null) artist = text(b, vo, vl, null); }
                    case "ALBUM" -> album = text(b, vo, vl, album);
                    case "DATE", "YEAR" -> { String d = text(b, vo, vl, null); if (d != null && year == null) year = d.length() > 4 ? d.substring(0, 4) : d; }
                    case "DISCNUMBER", "DISC" -> { String t = text(b, vo, vl, null); if (t != null && disc == 0) disc = Math.min(99, leadingInt(t)); }
                    case "TRACKNUMBER" -> { String t = text(b, vo, vl, null); if (t != null && number == 0) number = leadingInt(t); }
                    case "METADATA_BLOCK_PICTURE" -> { if (picture == null) picture = flacPicture(base64(b, vo, vl)); }
                    case "COVERART" -> { if (picture == null) picture = base64(b, vo, vl); }
                    default -> {}
                }
            }
            o += len;
        }
    }

    /** Первое значение тега; пустые строки и управляющие символы отбрасываются. */
    private static String text(byte[] b, int o, int len, String prev) {
        if (prev != null) return prev;
        String s = new String(b, o, len, StandardCharsets.UTF_8).replaceAll("\\p{Cntrl}", " ").strip();
        return s.isEmpty() ? null : s;
    }

    private static int leadingInt(String s) {
        int v = 0, i = 0;
        while (i < s.length() && Character.isDigit(s.charAt(i)) && i < 6) v = v * 10 + (s.charAt(i++) - '0');
        return v;
    }

    private static byte[] base64(byte[] b, int o, int len) {
        try {
            return Base64.getMimeDecoder().decode(new String(b, o, len, StandardCharsets.US_ASCII));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** FLAC METADATA_BLOCK_PICTURE: тип, mime, описание, размеры, данные (big-endian). */
    private static byte[] flacPicture(byte[] p) {
        if (p == null || p.length < 32) return null;
        int o = 4;
        int mime = be32(p, o); o += 4;
        if (mime < 0 || o + mime > p.length) return null;
        o += mime;
        int desc = be32(p, o); o += 4;
        if (desc < 0 || o + desc + 20 > p.length) return null;
        o += desc + 16;
        int len = be32(p, o); o += 4;
        if (len <= 0 || o + len > p.length) return null;
        byte[] out = new byte[len];
        System.arraycopy(p, o, out, 0, len);
        return out;
    }

    /** Позиция (в сэмплах) последней страницы Ogg = длительность трека. */
    private static long lastGranule(Path file) throws IOException {
        try (RandomAccessFile f = new RandomAccessFile(file.toFile(), "r")) {
            long size = f.length();
            int n = (int) Math.min(size, 1 << 16);
            byte[] tail = new byte[n];
            f.seek(size - n);
            f.readFully(tail);
            for (int i = n - 14; i >= 0; i--) {
                if (tail[i] == 'O' && tail[i + 1] == 'g' && tail[i + 2] == 'g' && tail[i + 3] == 'S' && tail[i + 4] == 0) {
                    long g = le64(tail, i + 6);
                    if (g >= 0) return g;
                }
            }
            return 0;
        }
    }

    static int le32(byte[] b, int o) {
        return (b[o] & 0xFF) | (b[o + 1] & 0xFF) << 8 | (b[o + 2] & 0xFF) << 16 | (b[o + 3] & 0xFF) << 24;
    }

    static int be32(byte[] b, int o) {
        return (b[o] & 0xFF) << 24 | (b[o + 1] & 0xFF) << 16 | (b[o + 2] & 0xFF) << 8 | (b[o + 3] & 0xFF);
    }

    static long le64(byte[] b, int o) {
        return (le32(b, o) & 0xFFFFFFFFL) | (long) le32(b, o + 4) << 32;
    }

    /** Собирает пакеты из страниц Ogg (только первый логический поток). */
    private static final class Packets {
        private final InputStream in;
        private final byte[] header = new byte[27];
        private final byte[] lacing = new byte[255];
        private int segCount, segIndex;
        private int serial;
        private boolean first = true;

        Packets(InputStream in) {
            this.in = in;
        }

        byte[] next(int max) throws IOException {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            while (true) {
                if (segIndex >= segCount && !readPage()) return null;
                while (segIndex < segCount) {
                    int len = lacing[segIndex++] & 0xFF;
                    if (out.size() + len > max) {
                        skip(len);
                        out.reset();
                        max = -1;          // слишком большой пакет: пропустить до конца
                    } else if (max >= 0) {
                        out.write(in.readNBytes(len));
                    } else {
                        skip(len);
                    }
                    if (len < 255) {
                        if (max < 0) return null;
                        return out.toByteArray();
                    }
                }
            }
        }

        private boolean readPage() throws IOException {
            while (true) {
                if (in.readNBytes(header, 0, 27) < 27) return false;
                if (header[0] != 'O' || header[1] != 'g' || header[2] != 'g' || header[3] != 'S') throw new IOException("bad Ogg page");
                int s = le32(header, 14);
                segCount = header[26] & 0xFF;
                segIndex = 0;
                if (in.readNBytes(lacing, 0, segCount) < segCount) return false;
                if (first) { serial = s; first = false; }
                if (s == serial) return true;
                int body = 0;
                for (int i = 0; i < segCount; i++) body += lacing[i] & 0xFF;
                skip(body);
            }
        }

        private void skip(long n) throws IOException {
            while (n > 0) {
                long k = in.skip(n);
                if (k <= 0) {
                    if (in.read() < 0) throw new IOException("unexpected end of Ogg file");
                    k = 1;
                }
                n -= k;
            }
        }
    }
}

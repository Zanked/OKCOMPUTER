package com.retrotech.games.net;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** Сообщение между игроком и сервером: числа и строки подряд. Читает осторожно — чужим данным верить нельзя. */
public final class Pack {
    /** Сообщение оборвано или испорчено. */
    public static final class Broken extends RuntimeException {
        Broken() {
            super("bad message", null, false, false);
        }
    }

    private byte[] b;
    private int at, end;

    public Pack(int type) {
        b = new byte[32];
        u8(type);
    }

    public Pack(byte[] from) {
        b = from;
        end = from.length;
    }

    private void room(int n) {
        if (at + n > b.length) b = Arrays.copyOf(b, Math.max(b.length * 2, at + n));
    }

    public Pack u8(int v) {
        room(1);
        b[at++] = (byte) v;
        return this;
    }

    public Pack i32(int v) {
        return u8(v >>> 24).u8(v >>> 16).u8(v >>> 8).u8(v);
    }

    public Pack i64(long v) {
        return i32((int) (v >>> 32)).i32((int) v);
    }

    public Pack text(String s) {
        byte[] t = (s.length() > 32 ? s.substring(0, 32) : s).getBytes(StandardCharsets.UTF_8);
        return u8(t.length).raw(t);
    }

    public Pack raw(byte[] t) {
        room(t.length);
        System.arraycopy(t, 0, b, at, t.length);
        at += t.length;
        return this;
    }

    public byte[] done() {
        return Arrays.copyOf(b, at);
    }

    public int u8() {
        if (at >= end) throw new Broken();
        return b[at++] & 255;
    }

    public int i32() {
        return u8() << 24 | u8() << 16 | u8() << 8 | u8();
    }

    public long i64() {
        return (long) i32() << 32 | i32() & 0xFFFFFFFFL;
    }

    public String text() {
        return new String(raw(u8()), StandardCharsets.UTF_8);
    }

    public byte[] raw(int n) {
        if (n < 0 || at + n > end) throw new Broken();
        at += n;
        return Arrays.copyOfRange(b, at - n, at);
    }

    public int left() {
        return end - at;
    }

    // ------------------------------------------------------------------ сжатие
    public static byte[] squeeze(byte[] t, int n) {
        Deflater d = new Deflater(Deflater.BEST_SPEED);
        try {
            d.setInput(t, 0, n);
            d.finish();
            ByteArrayOutputStream o = new ByteArrayOutputStream(n / 4 + 64);
            byte[] k = new byte[4096];
            while (!d.finished()) o.write(k, 0, d.deflate(k));
            return o.toByteArray();
        } finally {
            d.end();
        }
    }

    public static byte[] expand(byte[] t, int n) {
        Inflater f = new Inflater();
        try {
            f.setInput(t);
            byte[] o = new byte[n];
            int k = 0;
            while (k < n) {
                int r = f.inflate(o, k, n - k);
                if (r == 0) throw new Broken();
                k += r;
            }
            return o;
        } catch (DataFormatException e) {
            throw new Broken();
        } finally {
            f.end();
        }
    }
}

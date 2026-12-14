package com.retrotech.client.music;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Быстрая перемотка .ogg без декодирования всего начала трека. Ogg разбит на страницы, у каждой — номер последнего
 * сэмпла (granule). Берём заголовочные страницы Vorbis, затем сразу страницу с нужным местом; номера страниц
 * перенумеровываются и контрольные суммы пересчитываются, чтобы декодер принял склейку как цельный поток.
 * Оставшиеся доли секунды до точного места пропускаются обычным декодированием.
 */
final class OggSeek {
    /** Поток с нужного места и сколько миллисекунд ещё пропустить декодированием. */
    record Result(ByteArrayInputStream stream, long skipMs) {}

    private static final int[] CRC = new int[256];
    static {
        for (int i = 0; i < 256; i++) {
            int r = i << 24;
            for (int k = 0; k < 8; k++) r = (r & 0x80000000) != 0 ? (r << 1) ^ 0x04C11DB7 : r << 1;
            CRC[i] = r;
        }
    }

    private record Page(int start, int length, int headerLen, long granule, int flags) {}

    /** null — файл не похож на обычный Vorbis в Ogg (тогда перематываем по-старому). */
    static Result open(Path file, long ms) throws IOException {
        byte[] data = Files.readAllBytes(file);
        java.util.List<Page> pages = new java.util.ArrayList<>();
        int p = 0;
        while (p + 27 <= data.length) {
            if (data[p] != 'O' || data[p + 1] != 'g' || data[p + 2] != 'g' || data[p + 3] != 'S') return null;
            int segs = data[p + 26] & 0xFF;
            if (p + 27 + segs > data.length) break;
            int body = 0;
            for (int i = 0; i < segs; i++) body += data[p + 27 + i] & 0xFF;
            int len = 27 + segs + body;
            if (p + len > data.length) break;
            pages.add(new Page(p, len, 27 + segs, le64(data, p + 6), data[p + 5] & 0xFF));
            p += len;
        }
        if (pages.size() < 3) return null;
        // частота дискретизации — из идентификационного заголовка Vorbis (первая страница)
        Page first = pages.get(0);
        int b = first.start + first.headerLen;
        if (first.length - first.headerLen < 16 || data[b] != 1) return null;
        long rate = le32(data, b + 12) & 0xFFFFFFFFL;
        if (rate <= 0) return null;
        long target = ms * rate / 1000;

        int headers = 0;
        while (headers < pages.size() && pages.get(headers).granule == 0) headers++;
        if (headers == 0 || headers >= pages.size()) return null;
        // страница, на которой кончается последнее место до цели: дальше начинаем с следующей
        int from = headers;
        long startSample = 0;
        for (int i = headers; i < pages.size(); i++) {
            long g = pages.get(i).granule;
            if (g < 0) continue;
            if (g <= target) {
                from = i + 1;
                startSample = g;
            } else break;
        }
        if (from >= pages.size()) return null;

        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length - pages.get(from).start + 8192);
        for (int i = 0; i < headers; i++) out.write(data, pages.get(i).start, pages.get(i).length);
        int seq = headers;
        boolean firstData = true;
        for (int i = from; i < pages.size(); i++) {
            Page pg = pages.get(i);
            byte[] page = java.util.Arrays.copyOfRange(data, pg.start, pg.start + pg.length);
            if (firstData && (pg.flags & 1) != 0) {
                page = dropContinued(page);                // хвост пакета с прошлой страницы — выбрасываем
                if (page == null) continue;
            }
            firstData = false;
            page[18] = (byte) seq;
            page[19] = (byte) (seq >> 8);
            page[20] = (byte) (seq >> 16);
            page[21] = (byte) (seq >> 24);
            seq++;
            page[22] = page[23] = page[24] = page[25] = 0;
            int crc = crc(page);
            page[22] = (byte) crc;
            page[23] = (byte) (crc >> 8);
            page[24] = (byte) (crc >> 16);
            page[25] = (byte) (crc >> 24);
            out.write(page, 0, page.length);
        }
        long rest = Math.max(0, (target - startSample) * 1000 / rate);
        return new Result(new ByteArrayInputStream(out.toByteArray()), rest);
    }

    /** Убирает начальные сегменты продолжения пакета; null — вся страница была продолжением. */
    private static byte[] dropContinued(byte[] page) {
        int segs = page[26] & 0xFF;
        int drop = 0, bytes = 0;
        while (drop < segs) {
            int v = page[27 + drop] & 0xFF;
            bytes += v;
            drop++;
            if (v < 255) break;
        }
        if (drop >= segs && (page[27 + segs - 1] & 0xFF) == 255) return null;
        int nsegs = segs - drop;
        if (nsegs <= 0) return null;
        int bodyStart = 27 + segs;
        byte[] out = new byte[27 + nsegs + (page.length - bodyStart - bytes)];
        System.arraycopy(page, 0, out, 0, 27);
        out[5] = (byte) (page[5] & ~1);
        out[26] = (byte) nsegs;
        System.arraycopy(page, 27 + drop, out, 27, nsegs);
        System.arraycopy(page, bodyStart + bytes, out, 27 + nsegs, page.length - bodyStart - bytes);
        // granule остаётся прежним: страница по-прежнему заканчивается на том же сэмпле
        return out;
    }

    private static int crc(byte[] b) {
        int r = 0;
        for (byte x : b) r = (r << 8) ^ CRC[((r >>> 24) ^ (x & 0xFF)) & 0xFF];
        return r;
    }

    private static long le64(byte[] d, int o) {
        long v = 0;
        for (int i = 7; i >= 0; i--) v = v << 8 | (d[o + i] & 0xFF);
        return v;
    }

    private static int le32(byte[] d, int o) {
        return (d[o] & 0xFF) | (d[o + 1] & 0xFF) << 8 | (d[o + 2] & 0xFF) << 16 | (d[o + 3] & 0xFF) << 24;
    }

    private OggSeek() {}
}

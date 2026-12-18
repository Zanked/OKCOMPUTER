package com.retrotech.tube;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Файл видео по сети как поток с перемоткой: читается кусками (параметр {@code range=} — так YouTube не режет
 * скорость), следующие куски подгружаются заранее в фоне. Ничего не пишется на диск: держим в памяти несколько
 * последних кусков. Для декодера (FFmpeg) это обычный InputStream с mark/reset/skip — поэтому работает перемотка.
 */
public final class RangeStream extends InputStream {
    private static final ExecutorService FETCH = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "PearTube-fetch");
        t.setDaemon(true);
        return t;
    });

    private final String url, ua;
    private volatile long length;
    private boolean verified;
    private final int chunk;
    private final int ahead;
    private long pos;
    private int requests;
    private volatile boolean closed;
    private volatile IOException failure;
    /** Загруженные и загружающиеся куски (последние по использованию). */
    private final Map<Long, CompletableFuture<byte[]>> chunks = new LinkedHashMap<>(16, 0.75F, true);
    /** Сколько байт пришло по сети (для индикатора) и ждём ли мы сейчас сеть. */
    public volatile long received;
    public volatile boolean waiting;

    public RangeStream(String url, long length, String userAgent, int chunkSize, int readAhead) throws IOException {
        this.url = url;
        this.ua = userAgent;
        this.chunk = chunkSize;
        this.ahead = readAhead;
        this.length = length > 0 ? length : probeLength();
    }

    public long length() {
        return length;
    }

    /** Длина, если в ссылке нет clen: просим первый байт и читаем общий размер из Content-Range. */
    private long probeLength() throws IOException {
        java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url))
                .header("User-Agent", ua).header("Range", "bytes=0-0").GET().build();
        try {
            var r = java.net.http.HttpClient.newHttpClient().send(req, java.net.http.HttpResponse.BodyHandlers.discarding());
            String cr = r.headers().firstValue("Content-Range").orElse("");
            int slash = cr.lastIndexOf('/');
            if (slash >= 0) return Long.parseLong(cr.substring(slash + 1).trim());
            return r.headers().firstValueAsLong("Content-Length").orElse(0);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        } catch (NumberFormatException e) {
            throw new IOException("no length", e);
        }
    }

    private synchronized CompletableFuture<byte[]> chunkFuture(long index) {
        CompletableFuture<byte[]> f = chunks.get(index);
        if (f == null) {
            long start = index * chunk;
            long end = Math.min(length, start + chunk) - 1;
            int rn = ++requests;
            f = CompletableFuture.supplyAsync(() -> fetch(start, end, rn), FETCH);
            chunks.put(index, f);
            // держим в памяти не больше ~12 кусков: старые выкидываем
            while (chunks.size() > Math.max(12, ahead + 4)) {
                Long eldest = chunks.keySet().iterator().next();
                if (eldest == index) break;
                chunks.remove(eldest);
            }
        }
        return f;
    }

    private byte[] fetch(long start, long end, int rn) {
        boolean yt = url.contains("googlevideo.com");
        String sep = url.indexOf('?') >= 0 ? "&" : "?";
        String u = yt ? url + sep + "range=" + start + "-" + end + "&rn=" + rn : url;
        String header = yt ? null : "bytes=" + start + "-" + end;
        IOException last = null;
        for (int attempt = 0; attempt < 4 && !closed; attempt++) {
            try {
                byte[] b = Http.bytes(u, ua, 20, header);
                if (b.length < end - start + 1) throw new IOException("short chunk " + b.length + "/" + (end - start + 1));   // сервер оборвал — ещё раз
                received += b.length;
                return b;
            } catch (Http.HttpStatus e) {
                last = e;
                if (e.code == 403 || e.code == 404 || e.code == 410) break;   // ссылка устарела — повторять бессмысленно
            } catch (IOException e) {
                last = e;
            }
            try {
                TimeUnit.MILLISECONDS.sleep(300L << attempt);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        failure = last != null ? last : new IOException("closed");
        throw new java.util.concurrent.CompletionException(failure);
    }

    private byte[] chunkAt(long index) throws IOException {
        if (closed) throw new IOException("closed");
        CompletableFuture<byte[]> f = chunkFuture(index);
        long last = (length - 1) / chunk;
        for (int i = 1; i <= ahead && index + i <= last; i++) chunkFuture(index + i);   // подгрузка вперёд
        if (!f.isDone()) waiting = true;
        try {
            return f.get(45, TimeUnit.SECONDS);
        } catch (Exception e) {
            synchronized (this) {
                chunks.remove(index);            // при следующем чтении попробуем заново
            }
            Throwable c = e.getCause() != null ? e.getCause() : e;
            if (c instanceof java.util.concurrent.CompletionException && c.getCause() != null) c = c.getCause();
            throw c instanceof IOException io ? io : new IOException(c);
        } finally {
            waiting = false;
        }
    }

    /** Последняя ошибка сети (403 — ссылка устарела). */
    public IOException failure() {
        return failure;
    }

    @Override
    public int read() throws IOException {
        byte[] one = new byte[1];
        int n = read(one, 0, 1);
        return n <= 0 ? -1 : one[0] & 0xFF;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        if (len == 0) return 0;
        if (pos >= length && !grow()) return -1;
        long index = pos / chunk;
        byte[] c = chunkAt(index);
        int inChunk = (int) (pos - index * chunk);
        int n = Math.min(len, c.length - inChunk);
        if (n <= 0) return -1;
        System.arraycopy(c, inChunk, b, off, n);
        pos += n;
        return n;
    }

    /**
     * Дошли до «конца» по размеру из ссылки: один раз спрашиваем у сервера настоящий размер. Если файл больше
     * (размер в ссылке бывает неверным) — читаем дальше, иначе песня оборвалась бы на одной и той же минуте.
     */
    private boolean grow() {
        if (verified || closed) return false;
        verified = true;
        try {
            long real = probeLength();
            if (real <= length) return false;
            long oldLast = (length - 1) / chunk;
            synchronized (this) {
                chunks.keySet().removeIf(i -> i >= oldLast);     // последний кусок был обрезан по старому размеру
            }
            length = real;
            return pos < length;
        } catch (IOException e) {
            return false;
        }
    }

    @Override
    public long skip(long n) {
        long k = Math.max(0, Math.min(n, length - pos));
        pos += k;
        return k;
    }

    @Override
    public int available() {
        return (int) Math.min(Integer.MAX_VALUE, length - pos);
    }

    @Override
    public boolean markSupported() {
        return true;
    }

    /** mark всегда в начале: reset + skip = перемотка в любое место (так FFmpeg ищет по файлу). */
    @Override
    public synchronized void mark(int limit) {}

    @Override
    public synchronized void reset() {
        pos = 0;
    }

    @Override
    public void close() {
        closed = true;
        synchronized (this) {
            chunks.clear();
        }
    }
}

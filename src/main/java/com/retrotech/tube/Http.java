package com.retrotech.tube;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Простые HTTP-загрузки (обложки, превью, куски видео) на JDK {@link HttpClient}.
 * Без внешних библиотек: класс работает и тогда, когда библиотеки видео не установлено.
 */
public final class Http {
    public static final String BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0";

    static final HttpClient CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10))
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    private Http() {
    }

    /** Байты по адресу (обложки, куски видео). Бросает IOException с кодом ответа при ошибке. */
    public static byte[] bytes(String url, String userAgent, int timeoutSec) throws IOException {
        return bytes(url, userAgent, timeoutSec, null);
    }

    /** То же с заголовком Range (для обычных серверов; у YouTube кусок задаётся параметром ссылки). */
    public static byte[] bytes(String url, String userAgent, int timeoutSec, String range) throws IOException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(timeoutSec))
                .header("User-Agent", userAgent != null ? userAgent : BROWSER_UA);
        if (range != null) b.header("Range", range);
        HttpRequest req = b.GET().build();
        try {
            HttpResponse<byte[]> r = CLIENT.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (r.statusCode() / 100 != 2) throw new HttpStatus(r.statusCode(), url);
            return r.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }
    }

    /** Ошибка HTTP с кодом (403 у видео значит «ссылка устарела — нужно получить заново»). */
    public static final class HttpStatus extends IOException {
        public final int code;

        HttpStatus(int code, String url) {
            super("HTTP " + code);
            this.code = code;
        }
    }
}

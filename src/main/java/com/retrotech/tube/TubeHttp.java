package com.retrotech.tube;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;

/**
 * Сеть для «Груши.Видео»: запросы NewPipe Extractor к YouTube и загрузка байтов (обложки, куски видео).
 * Обычный {@link HttpClient} из JDK — никаких внешних библиотек и нативного кода.
 */
public final class TubeHttp extends Downloader {
    public static final String BROWSER_UA = Http.BROWSER_UA;
    private static final HttpClient CLIENT = Http.CLIENT;

    @Override
    public Response execute(Request request) throws IOException, ReCaptchaException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(request.url())).timeout(Duration.ofSeconds(20));
        boolean ua = false;
        Map<String, List<String>> headers = request.headers();
        if (headers != null) {
            for (Map.Entry<String, List<String>> e : headers.entrySet()) {
                String name = e.getKey();
                if (restricted(name)) continue;
                if (name.equalsIgnoreCase("User-Agent")) ua = true;
                for (String v : e.getValue()) b.header(name, v);
            }
        }
        if (!ua) b.header("User-Agent", BROWSER_UA);
        byte[] body = request.dataToSend();
        switch (request.httpMethod()) {
            case "POST" -> b.POST(body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body));
            case "HEAD" -> b.method("HEAD", HttpRequest.BodyPublishers.noBody());
            default -> b.GET();
        }
        HttpResponse<byte[]> r;
        try {
            r = CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }
        if (r.statusCode() == 429) throw new ReCaptchaException("reCaptcha Challenge requested", request.url());
        Map<String, List<String>> out = new HashMap<>(r.headers().map());
        return new Response(r.statusCode(), "", out, new String(r.body(), StandardCharsets.UTF_8), r.uri().toString());
    }

    /** Заголовки, которые HttpClient выставляет сам и запрещает задавать. */
    private static boolean restricted(String name) {
        String n = name.toLowerCase();
        return n.equals("host") || n.equals("connection") || n.equals("content-length") || n.equals("expect") || n.equals("upgrade");
    }
}

package com.retrotech.tubesmoke;

import com.retrotech.tube.Player;
import com.retrotech.tube.Tube;
import java.nio.ShortBuffer;
import java.util.concurrent.TimeUnit;

/** Проверка конвейера на CI: поиск → страница видео → декодирование кадров и звука (без Minecraft). */
public final class TubeSmoke {
    public static void main(String[] args) throws Exception {
        long t0 = System.nanoTime();
        Tube.Feed feed = Tube.search("minecraft", false, null).get(60, TimeUnit.SECONDS);
        System.out.printf("search: %d videos in %d ms, more=%s%n", feed.vids().size(), ms(t0), feed.more() != null);
        for (int i = 0; i < Math.min(3, feed.vids().size()); i++) {
            Tube.Vid v = feed.vids().get(i);
            System.out.printf("  %s | %s | %ds | %d views | %s%n", v.title(), v.channel(), v.seconds(), v.views(), v.ago());
        }
        if (feed.more() != null) {
            Tube.Feed more = Tube.search("minecraft", false, feed.more()).get(60, TimeUnit.SECONDS);
            System.out.printf("page 2: %d videos%n", more.vids().size());
        }
        System.out.println("suggest: " + Tube.suggest("майнкр").get(30, TimeUnit.SECONDS));

        // новое: shorts, плейлисты, каналы с вкладками, комментарии, субтитры
        try {
            long ts = System.nanoTime();
            Tube.Feed sh = Tube.shorts("minecraft", null).get(120, TimeUnit.SECONDS);
            System.out.printf("  shorts feed in %d ms, more=%s%n", ms(ts), sh.more() != null);
            System.out.printf("  shorts: %d (first shorts=%s)%n", sh.vids().size(), sh.vids().isEmpty() ? "-" : sh.vids().get(0).shorts());
            Tube.Feed all = Tube.search("minecraft redstone tutorial", true, null).get(60, TimeUnit.SECONDS);
            System.out.printf("search all: vids=%d chans=%d lists=%d%n", all.vids().size(), all.chans().size(), all.lists().size());
            System.out.println("  lists: " + all.lists().size());
            if (!all.lists().isEmpty()) {
                Tube.PlaylistPage pl = Tube.playlist(all.lists().get(0).url(), null).get(60, TimeUnit.SECONDS);
                System.out.printf("  playlist: %s by %s, %d items, more=%s%n", pl.name(), pl.channel(), pl.vids().size(), pl.more() != null);
            }
            String chUrl = feed.vids().get(0).channelUrl();
            Tube.Channel ch = Tube.channel(chUrl, null).get(60, TimeUnit.SECONDS);
            System.out.printf("channel: %s subs=%d vids=%d tabs=%s%n", ch.name(), ch.subs(), ch.vids().size(),
                    ch.tabs().stream().map(Tube.Tab::kind).toList());
            for (Tube.Tab t : ch.tabs()) {
                if (t.kind().equals("videos")) continue;
                Tube.TabPage tp = Tube.channelTab(t.handler(), null).get(60, TimeUnit.SECONDS);
                System.out.printf("  tab %s: vids=%d lists=%d%n", t.kind(), tp.vids().size(), tp.lists().size());
            }
            Tube.Comments cm = Tube.comments(feed.vids().get(0).url(), null).get(60, TimeUnit.SECONDS);
            System.out.printf("  comments: %d (count=%d, disabled=%s, more=%s)%n", cm.items().size(), cm.count(), cm.disabled(), cm.more() != null);
            for (Tube.Comment c : cm.items()) {
                if (c.replies() > 0 && c.repliesPage() != null) {
                    Tube.Comments rp = Tube.comments(feed.vids().get(0).url(), c.repliesPage()).get(60, TimeUnit.SECONDS);
                    System.out.printf("  replies of %s: %d/%d%n", c.author(), rp.items().size(), c.replies());
                    break;
                }
            }
            // музыка
            long tm = System.nanoTime();
            Tube.Feed mu = Tube.music("c418 sweden", null).get(60, TimeUnit.SECONDS);
            System.out.printf("music: %d songs in %d ms, more=%s%n", mu.vids().size(), ms(tm), mu.more() != null);
            for (int i = 0; i < Math.min(3, mu.vids().size()); i++) {
                Tube.Vid v = mu.vids().get(i);
                System.out.printf("  song %s | %s | %ds | art=%s%n", v.title(), v.channel(), v.seconds(),
                        v.thumb() != null ? v.thumb().substring(0, Math.min(70, v.thumb().length())) : null);
            }
            if (mu.more() != null) System.out.printf("  music page 2: %d%n", Tube.music("c418 sweden", mu.more()).get(60, TimeUnit.SECONDS).vids().size());
            try {
                Tube.Audio au = Tube.audio(mu.vids().get(0).url()).get(60, TimeUnit.SECONDS);
                System.out.printf("  audio: len=%d related=%d%n", au.source().audioLength(), au.related().size());
            } catch (Exception e) {
                System.out.println("  audio page failed (" + e.getCause() + ")");
            }
        } catch (Exception e) {
            System.out.println("extras failed: " + e);
        }
        // браузер «Компас»: страница, поиск, подсказки, WebP
        try {
            long tw = System.nanoTime();
            com.retrotech.web.WebPage wp = com.retrotech.web.Web.load("https://ru.wikipedia.org/wiki/Minecraft").get(60, TimeUnit.SECONDS);
            java.util.Map<com.retrotech.web.WebPage.Kind, Integer> kinds = new java.util.TreeMap<>();
            for (com.retrotech.web.WebPage.Block b : wp.blocks) kinds.merge(b.kind, 1, Integer::sum);
            System.out.printf("web page: '%s' %d blocks %s, %d KB in %d ms%n", wp.title, wp.blocks.size(), kinds, wp.bytes / 1024, ms(tw));
            for (int i = 0; i < Math.min(4, wp.blocks.size()); i++) {
                String t = wp.blocks.get(i).text();
                System.out.println("  web block " + wp.blocks.get(i).kind + ": " + t.substring(0, Math.min(80, t.length())));
            }
            com.retrotech.web.WebPage mw = com.retrotech.web.Web.load("https://minecraft.wiki/w/Creeper").get(60, TimeUnit.SECONDS);
            System.out.printf("web page 2: '%s' %d blocks%n", mw.title, mw.blocks.size());
            com.retrotech.web.WebPage sr = com.retrotech.web.Web.load(com.retrotech.web.Web.searchUrl("minecraft beacon")).get(60, TimeUnit.SECONDS);
            System.out.printf("web search: %d results, first %s%n", sr.blocks.size(), sr.blocks.isEmpty() ? "-" : sr.blocks.get(0).src);
            System.out.println("web suggest: " + com.retrotech.web.Web.suggest("minecraft be").get(30, TimeUnit.SECONDS));
            byte[] webp = com.retrotech.tube.TubeHttp.bytes("https://www.gstatic.com/webp/gallery/1.webp", null, 20);
            java.awt.image.BufferedImage im = com.retrotech.web.ImageDecode.decode(webp);
            System.out.println("web webp: " + (im == null ? "null" : im.getWidth() + "x" + im.getHeight()));
        } catch (Exception e) {
            System.out.println("web failed: " + e);
            e.printStackTrace(System.out);
        }
        // диагностика: какие сайты пускают простой HTTP-клиент
        for (String u : new String[] {"https://minecraft.wiki/w/Creeper", "https://ru.minecraft.wiki/w/Крипер", "https://minecraft.wiki/api.php?action=parse&page=Creeper&format=json&prop=text",
                "https://en.wikipedia.org/wiki/Creeper_(Minecraft)", "https://html.duckduckgo.com/html/?q=minecraft", "https://text.npr.org/", "https://lite.cnn.com/", "https://habr.com/ru/articles/"}) {
            for (String ua : new String[] {com.retrotech.tube.TubeHttp.BROWSER_UA, "Mozilla/5.0 (compatible; ParanoidOS-Compass/1.0)"}) {
                try {
                    var c = java.net.http.HttpClient.newBuilder().followRedirects(java.net.http.HttpClient.Redirect.NORMAL).build();
                    var r = c.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(u)).header("User-Agent", ua).header("Accept", "text/html").GET().build(),
                            java.net.http.HttpResponse.BodyHandlers.ofByteArray());
                    System.out.printf("web probe %d %6d B %s [%s]%n", r.statusCode(), r.body().length, u, ua.startsWith("Mozilla/5.0 (Win") ? "ff" : "bot");
                } catch (Exception e) {
                    System.out.println("web probe fail " + u + " " + e);
                }
            }
        }

        Tube.Vid pick = feed.vids().stream().filter(v -> !v.live() && v.seconds() > 60).findFirst().orElseThrow();
        t0 = System.nanoTime();
        Tube.Source s;
        try {
            Tube.Video video = Tube.video(pick.url(), 720).get(90, TimeUnit.SECONDS);
            s = video.source();
            System.out.printf("video page in %d ms: likes=%d subs=%d related=%d heights=%s%n", ms(t0), video.likes(), video.subs(),
                    video.related().size(), s.heights());
        } catch (Exception e) {
            // серверы CI YouTube часто не пускает («подтвердите, что вы не робот») — проверяем декодер на открытом ролике
            System.out.println("video page failed (" + e.getCause() + "), decoding a public sample instead");
            String sample = "https://raw.githubusercontent.com/mediaelement/mediaelement-files/master/big_buck_bunny.mp4";
            s = new Tube.Source(sample, 0, 640, 360, 24, "avc1", sample, 0, com.retrotech.tube.TubeHttp.BROWSER_UA, null, java.util.List.of(720), 360);
        }
        System.out.printf("  video %dx%d %s fps=%d len=%d url=%s%n", s.width(), s.height(), s.codec(), s.fps(), s.videoLength(),
                s.videoUrl() != null ? s.videoUrl().substring(0, Math.min(60, s.videoUrl().length())) : null);
        System.out.printf("  audio len=%d same=%s%n", s.audioLength(), s.audioUrl() != null && s.audioUrl().equals(s.videoUrl()));

        int[] samples = {0};
        Player.AudioSink sink = new Player.AudioSink() {
            long start = -1;

            @Override public void open(int rate, int ch) {}

            @Override public void write(ShortBuffer pcm, int n) throws InterruptedException {
                if (start < 0) start = System.nanoTime();
                samples[0] += n;
                // держимся не дальше 0.4 с впереди реального времени
                while ((samples[0] / 48.0) - (System.nanoTime() - start) / 1e6 > 400) TimeUnit.MILLISECONDS.sleep(5);
            }

            @Override public long playedUs() {
                return start < 0 ? 0 : Math.min((System.nanoTime() - start) / 1000, samples[0] * 1000L / 48);
            }

            @Override public void pause(boolean p) {}

            @Override public void close() {}
        };
        for (long startMs : new long[] {0, 20_000}) {
            t0 = System.nanoTime();
            Player p = new Player(s, sink, 1280, 720, startMs);
            p.start();
            int frames = 0;
            long first = -1, lastPts = -1;
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
            while (System.nanoTime() < end && p.state() != Player.State.ERROR && p.state() != Player.State.ENDED) {
                Player.VideoFrame f = p.frame(p.positionUs());
                if (f != null && f.ptsUs != lastPts) {
                    if (first < 0) first = ms(t0);
                    lastPts = f.ptsUs;
                    frames++;
                }
                TimeUnit.MILLISECONDS.sleep(8);
            }
            System.out.printf("play from %d ms: state=%s err=%s out=%dx%d first frame %d ms, frames shown=%d, pos=%d ms, audio samples=%d%n",
                    startMs, p.state(), p.error(), p.width(), p.height(), first, frames, p.positionUs() / 1000, samples[0]);
            p.stop();
        }
        // только звук (как песни в «Музыке»): картинка не декодируется, часы идут по звуку
        {
            String au = s.audioUrl() != null ? s.audioUrl() : s.videoUrl();
            Tube.Source as = new Tube.Source(null, 0, 0, 0, 0, null, au, s.audioLength(), s.userAgent(), null, java.util.List.of(), 0);
            samples[0] = 0;
            t0 = System.nanoTime();
            Player p = new Player(as, sink, 16, 16, 5_000);
            p.start();
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(6);
            while (System.nanoTime() < end && p.state() != Player.State.ERROR) {
                if (p.frame(p.positionUs()) != null) System.out.println("  !! audio-only produced a frame");
                TimeUnit.MILLISECONDS.sleep(20);
            }
            System.out.printf("audio only from 5000 ms: state=%s err=%s pos=%d ms, samples=%d, dur=%d ms%n", p.state(), p.error(),
                    p.positionUs() / 1000, samples[0], p.durationUs() / 1000);
            p.stop();
        }
        System.exit(0);
    }

    private static long ms(long t0) {
        return (System.nanoTime() - t0) / 1_000_000;
    }
}

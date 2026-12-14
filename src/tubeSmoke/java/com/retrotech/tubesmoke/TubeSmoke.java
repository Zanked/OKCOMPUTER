package com.retrotech.tubesmoke;

import com.retrotech.tube.Player;
import com.retrotech.tube.Tube;
import java.nio.ShortBuffer;
import java.util.concurrent.TimeUnit;

/** Проверка конвейера на CI: поиск → страница видео → декодирование кадров и звука (без Minecraft). */
public final class TubeSmoke {
    public static void main(String[] args) throws Exception {
        // разбор «не играющих» видео: мультики и т.п.
        for (String q : new String[] {"губка боб квадратные штаны", "барбоскины", "spongebob full episode"}) {
            try {
                Tube.Feed f = Tube.search(q, false, null).get(60, TimeUnit.SECONDS);
                int n = 0;
                for (Tube.Vid v : f.vids()) {
                    if (v.live() || n >= 3) continue;
                    n++;
                    diag(v);
                }
            } catch (Exception e) {
                System.out.println("diag search " + q + " failed: " + chain(e));
            }
        }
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
            e.printStackTrace(System.out);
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

    private static String chain(Throwable e) {
        StringBuilder b = new StringBuilder();
        for (Throwable c = e; c != null && b.length() < 600; c = c.getCause() == c ? null : c.getCause()) b.append(" <- ").append(c);
        return b.toString();
    }

    private static void diag(Tube.Vid v) {
        System.out.println("diag video: " + v.title() + " | " + v.url() + " | " + v.seconds() + "s");
        try {
            org.schabi.newpipe.extractor.stream.StreamInfo info = org.schabi.newpipe.extractor.stream.StreamInfo.getInfo(
                    org.schabi.newpipe.extractor.ServiceList.YouTube, v.url());
            System.out.printf("  diag streams: videoOnly=%d muxed=%d audio=%d hls=%s dash=%s age=%d%n", info.getVideoOnlyStreams().size(),
                    info.getVideoStreams().size(), info.getAudioStreams().size(), info.getHlsUrl() != null && !info.getHlsUrl().isEmpty(),
                    info.getDashMpdUrl() != null && !info.getDashMpdUrl().isEmpty(), info.getAgeLimit());
            for (var s : info.getVideoOnlyStreams()) System.out.printf("    vo %s %s %s %s%n", s.getResolution(), s.getCodec(), s.getDeliveryMethod(), s.isUrl());
            for (var s : info.getVideoStreams()) System.out.printf("    mx %s %s %s%n", s.getResolution(), s.getCodec(), s.getDeliveryMethod());
            for (var s : info.getAudioStreams()) System.out.printf("    au %s %d %s %s%n", s.getCodec(), s.getAverageBitrate(), s.getDeliveryMethod(), s.getAudioTrackType());
        } catch (Exception e) {
            System.out.println("  diag info error" + chain(e));
            return;
        }
        try {
            Tube.Video video = Tube.video(v.url(), 360).get(90, TimeUnit.SECONDS);
            Tube.Source s = video.source();
            System.out.printf("  diag source %dx%d %s video=%s audio=%s hls=%s%n", s.width(), s.height(), s.codec(), s.videoUrl() != null,
                    s.audioUrl() != null, s.hlsUrl() != null);
            Player.AudioSink sink = new Player.AudioSink() {
                @Override public void open(int rate, int ch) {}
                @Override public void write(ShortBuffer pcm, int n) {}
                @Override public long playedUs() { return 0; }
                @Override public void pause(boolean p) {}
                @Override public void close() {}
            };
            Player p = new Player(s, sink, 640, 360, 0);
            p.start();
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
            int frames = 0;
            while (System.nanoTime() < end && p.state() != Player.State.ERROR) {
                if (p.frame(Long.MAX_VALUE / 4) != null) frames++;
                TimeUnit.MILLISECONDS.sleep(50);
            }
            System.out.printf("  diag play: state=%s err=%s frames=%d%n", p.state(), p.error(), frames);
            p.stop();
        } catch (Exception e) {
            System.out.println("  diag video error" + chain(e));
        }
    }

    private static long ms(long t0) {
        return (System.nanoTime() - t0) / 1_000_000;
    }
}

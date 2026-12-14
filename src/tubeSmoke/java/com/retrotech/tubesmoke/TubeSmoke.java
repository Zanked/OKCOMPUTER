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
        System.exit(0);
    }

    private static long ms(long t0) {
        return (System.nanoTime() - t0) / 1_000_000;
    }
}

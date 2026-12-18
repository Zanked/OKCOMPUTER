package com.retrotech.client.tube;

import com.retrotech.tube.Player;
import com.retrotech.tube.Tube;
import com.retrotech.tube.VideoLib;

/**
 * Прогрев видео в фоне, пока человек ещё на рабочем столе: запуск NewPipe (все его сервисы), загрузка нативного
 * FFmpeg, ImageIO для обложек. Раньше всё это случалось в потоке игры при первом заходе в PearTube — был рывок.
 */
public final class VideoWarm {
    private static volatile Thread thread;
    private static volatile boolean done;

    private VideoWarm() {}

    /** Запустить прогрев (один раз за игру). Без библиотеки видео ничего не делает. */
    public static void start() {
        if (thread != null || done || !VideoLib.ok()) return;
        synchronized (VideoWarm.class) {
            if (thread != null || done) return;
            Thread t = new Thread(VideoWarm::run, "PearTube-warmup");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY + 1);
            thread = t;
            t.start();
        }
    }

    private static void run() {
        try {
            Tube.init();
        } catch (Throwable ignored) {
            // не вышло — Tube попробует ещё раз при первом запросе
        }
        try {
            Player.warm();
        } catch (Throwable ignored) {
            // то же
        }
        try {
            javax.imageio.ImageIO.getReaderFormatNames();
        } catch (Throwable ignored) {
            // обложки всё равно загрузятся
        }
        done = true;
    }

    /** Можно создавать проигрыватель, не рискуя подвесить игру загрузкой FFmpeg. Сам запускает прогрев. */
    public static boolean ready() {
        if (done) return true;
        start();
        return done || !VideoLib.ok();
    }
}

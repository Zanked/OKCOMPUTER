package com.retrotech.tube;

/**
 * Библиотека видео (NewPipe Extractor + JavaCV/FFmpeg) ставится отдельным модом «retrotech-video».
 * Без неё PearTube и музыка из YouTube показывают экран «Нужна библиотека видео», а остальная ОС работает.
 * Классы {@link Tube}, {@link TubeHttp} и {@link Player} трогаются только после проверки {@link #ok()}.
 */
public final class VideoLib {
    public static final String MOD_ID = "retrotech_video";
    public static final String FILE = "retrotech-video";

    private static volatile Boolean ok;

    private VideoLib() {
    }

    /** Библиотека на месте (проверяется один раз, без загрузки нативного кода). */
    public static boolean ok() {
        Boolean v = ok;
        if (v == null) ok = v = probe();
        return v;
    }

    private static boolean probe() {
        ClassLoader cl = VideoLib.class.getClassLoader();
        try {
            Class.forName("org.schabi.newpipe.extractor.NewPipe", false, cl);
            Class.forName("org.bytedeco.javacv.FFmpegFrameGrabber", false, cl);
            Class.forName("org.bytedeco.ffmpeg.global.avutil", false, cl);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}

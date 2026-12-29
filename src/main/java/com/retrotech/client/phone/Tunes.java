package com.retrotech.client.phone;

import com.retrotech.client.music.Library;
import com.retrotech.client.music.Library.Track;
import com.retrotech.client.music.MusicPlayer;
import java.util.List;

/**
 * Плеер глазами телефона. Песня, которая сейчас играет с компьютера, на телефоне не показывается; а остановленную
 * телефон продолжает с того же места — как и компьютер ту, что слушали с телефона.
 */
final class Tunes {
    static boolean mine() {
        return MusicPlayer.phone;
    }

    /** Песня наша или стоит на паузе — её можно продолжить. */
    private static boolean free() {
        return mine() || !MusicPlayer.playing();
    }

    static Track current() {
        return free() ? MusicPlayer.current() : null;
    }

    static boolean playing() {
        return mine() && MusicPlayer.playing();
    }

    static long positionMs(float partialTick) {
        return free() ? MusicPlayer.positionMs(partialTick) : 0;
    }

    static void play(List<Track> list, int start) {
        if (list.isEmpty()) return;
        MusicPlayer.play(list, start);
        MusicPlayer.phone = true;
    }

    static void toggle() {
        if (!free() || MusicPlayer.current() == null) {
            List<Track> all = Library.get().tracks;
            if (!all.isEmpty()) play(all, 0);
            return;
        }
        MusicPlayer.toggle();
        MusicPlayer.phone = true;
    }

    /** Телефон убрали — его музыка встаёт на паузу; достали снова — продолжается кнопкой с того же места. С колонкой играет и в кармане. */
    static void putAway() {
        if (playing() && !(com.retrotech.client.music.Loud.on() && com.retrotech.client.music.Loud.available())) MusicPlayer.pause();
    }

    static void next() {
        if (!free()) return;
        MusicPlayer.next();
        MusicPlayer.phone = true;
    }

    static void prev() {
        if (!free()) return;
        MusicPlayer.prev();
        MusicPlayer.phone = true;
    }

    static void seek(double fraction) {
        if (free()) MusicPlayer.seek(fraction);
    }

    static void setShuffle(boolean on) {
        MusicPlayer.setShuffle(on);
    }

    private Tunes() {}
}

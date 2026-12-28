package com.retrotech.client.phone;

import com.retrotech.client.music.Library;
import com.retrotech.client.music.Library.Track;
import com.retrotech.client.music.MusicPlayer;
import java.util.List;

/**
 * Плеер глазами телефона: телефон видит и трогает только ту музыку, которую включил сам. Песня, играющая с
 * компьютера, на телефоне не показывается, а «Play» на телефоне начинает своё (и компьютер её не выключит).
 */
final class Tunes {
    static boolean mine() {
        return MusicPlayer.phone;
    }

    static Track current() {
        return mine() ? MusicPlayer.current() : null;
    }

    static boolean playing() {
        return mine() && MusicPlayer.playing();
    }

    static long positionMs(float partialTick) {
        return mine() ? MusicPlayer.positionMs(partialTick) : 0;
    }

    static void play(List<Track> list, int start) {
        if (list.isEmpty()) return;
        MusicPlayer.play(list, start);
        MusicPlayer.phone = true;
    }

    static void toggle() {
        if (!mine() || MusicPlayer.current() == null) {
            List<Track> all = Library.get().tracks;
            if (!all.isEmpty()) play(all, 0);
            return;
        }
        MusicPlayer.toggle();
    }

    /** Телефон убрали — его музыка встаёт на паузу; достали снова — продолжается кнопкой с того же места. */
    static void putAway() {
        if (playing()) MusicPlayer.pause();
    }

    static void next() {
        if (mine()) MusicPlayer.next();
    }

    static void prev() {
        if (mine()) MusicPlayer.prev();
    }

    static void seek(double fraction) {
        if (mine()) MusicPlayer.seek(fraction);
    }

    static void setShuffle(boolean on) {
        MusicPlayer.setShuffle(on);
    }

    private Tunes() {}
}

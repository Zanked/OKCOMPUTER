package com.zanked.dancearcade.game;

import com.zanked.dancearcade.DanceArcadeMod;
import net.minecraft.sounds.SoundEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class SongRegistry {
    public record Note(float beat, int lane) {}
    public record Song(String name, String difficulty, int bpm, Supplier<SoundEvent> sound, List<Note> notes, float totalBeats) {}

    public static final List<Song> SONGS = List.of(
            new Song("Neon Starlight", "EASY",   100, DanceArcadeMod.SONG_NEON_PULSE, buildChart(44, 0), 48f),
            new Song("Cyber Groove",   "MEDIUM", 112, DanceArcadeMod.SONG_CYBER_RUSH, buildChart(48, 1), 52f),
            new Song("Dance Live Mix", "PRO",    120, DanceArcadeMod.SONG_HYPER_STEP, buildChart(52, 2), 56f)
    );

    private static List<Note> buildChart(int beats, int style) {
        List<Note> list = new ArrayList<>();
        // Fun, readable, non-spammy dance step choreography!
        int[] patEasy   = {0, 3, 2, 1, 0, 2, 3, 1};
        int[] patMedium = {0, 1, 2, 3, 2, 1, 0, 3};
        int[] patPro    = {0, 2, 3, 1, 3, 2, 0, 1, 2, 3, 1, 0};

        int[] pat = switch (style) {
            case 1 -> patMedium;
            case 2 -> patPro;
            default -> patEasy;
        };

        // Generous comfortable spacing: 1.5 beats on Easy, 1.25 on Medium, 1.0 on Pro!
        float stepSize = switch (style) {
            case 0 -> 1.5f;
            case 1 -> 1.25f;
            default -> 1.0f;
        };

        int idx = 0;
        for (float b = 4.0f; b < beats; b += stepSize) {
            list.add(new Note(b, pat[idx % pat.length]));
            idx++;
        }
        return list;
    }

    public static Song get(int index) {
        return SONGS.get(Math.floorMod(index, SONGS.size()));
    }
}

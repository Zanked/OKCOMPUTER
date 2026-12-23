package com.zanked.dancearcade.client;

import com.zanked.dancearcade.game.SongRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import java.util.HashMap;
import java.util.Map;

public final class DanceSoundManager {
    private static final Map<BlockPos, DanceSongSoundInstance> ACTIVE = new HashMap<>();

    public static void play(BlockPos pos, int songIndex) {
        stop(pos);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        SongRegistry.Song song = SongRegistry.get(songIndex);
        DanceSongSoundInstance inst = new DanceSongSoundInstance(pos, song.sound().get());
        ACTIVE.put(pos.immutable(), inst);
        mc.getSoundManager().play(inst);
    }

    public static void stop(BlockPos pos) {
        DanceSongSoundInstance prev = ACTIVE.remove(pos.immutable());
        if (prev != null) {
            prev.forceStop();
            Minecraft.getInstance().getSoundManager().stop(prev);
        }
    }

    public static void removeIfSame(BlockPos pos, DanceSongSoundInstance inst) {
        ACTIVE.remove(pos.immutable(), inst);
    }

    public static void stopAll() {
        Minecraft mc = Minecraft.getInstance();
        for (DanceSongSoundInstance inst : ACTIVE.values()) {
            inst.forceStop();
            mc.getSoundManager().stop(inst);
        }
        ACTIVE.clear();
    }
}

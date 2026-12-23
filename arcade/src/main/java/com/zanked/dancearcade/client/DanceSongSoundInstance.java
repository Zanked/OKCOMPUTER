package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.ArcadeMachineBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * Tickable sound instance bound to a specific Dance Live arcade block.
 * Automatically stops immediately on the very tick the block is broken, unloaded, or stopped!
 */
public class DanceSongSoundInstance extends AbstractTickableSoundInstance {
    private final BlockPos pos;

    public DanceSongSoundInstance(BlockPos pos, SoundEvent soundEvent) {
        super(soundEvent, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        this.pos = pos.immutable();
        this.looping = false;
        this.delay = 0;
        this.volume = 1.0f;
        this.pitch = 1.0f;
        this.x = pos.getX() + 0.5;
        this.y = pos.getY() + 1.4;
        this.z = pos.getZ() + 0.5;
        this.attenuation = Attenuation.LINEAR;
    }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null
                || !(mc.level.getBlockEntity(pos) instanceof ArcadeMachineBlockEntity be)
                || !be.isPlaying()) {
            this.stop();
            DanceSoundManager.removeIfSame(pos, this);
        }
    }

    public void forceStop() {
        this.stop();
    }
}

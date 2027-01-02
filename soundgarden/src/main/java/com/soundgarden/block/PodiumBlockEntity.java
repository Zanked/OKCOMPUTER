package com.soundgarden.block;

import com.soundgarden.Orchestra;
import com.soundgarden.music.Classics;
import com.soundgarden.music.Key;
import com.soundgarden.music.Piece;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/** Пульт дирижёра: ноты для оркестра. Чьи ноты лежат — написано на странице. */
public class PodiumBlockEntity extends DeskBlockEntity {
    public static final double RANGE = 22;

    public PodiumBlockEntity(BlockPos p, BlockState s) { super(Orchestra.PODIUM_BE.get(), p, s); }

    @Override protected int count() { return Classics.ALL.size(); }
    @Override protected String id(int i) { return Classics.ALL.get(i); }
    @Override protected int lengthMs(int i) { return Classics.get(i).lengthMs; }
    @Override public double range() { return RANGE; }
    @Override public Piece piece() { return playing() && !isOwn() ? Classics.get(song) : null; }
    @Override public Key key() { return piece() == null ? Key.KNOB[0] : piece().key; }
    @Override public boolean classic() { return true; }

    public Component describe(int part) {
        if (part == PodiumBlock.NEXT || part == PodiumBlock.BACK) return Component.translatable(part == PodiumBlock.NEXT ? "podium.soundgarden.next" : "podium.soundgarden.back", brief(title()));
        return playing() ? Component.translatable("podium.soundgarden.stop", brief(now())) : isOwn() && tune == null ? Component.translatable("msg.soundgarden.drop") : Component.translatable("podium.soundgarden.play", brief(title()));
    }

    public void use(int part, int dir, Player who) {
        if (part == PodiumBlock.PLAY) toggle(who);
        else {
            turn(part == PodiumBlock.BACK ? -dir : dir, who);
            level.playSound(null, worldPosition, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.9F, 1);
        }
        sync();
    }

    /** Две палочки по пюпитру: внимание. */
    @Override protected void begun() { level.playSound(null, worldPosition, Orchestra.BATON_TAP.get(), SoundSource.BLOCKS, 0.9F, 1); }
}

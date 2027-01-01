package com.gruppa.block;

import com.gruppa.Orchestra;
import com.gruppa.music.Classics;
import com.gruppa.music.Key;
import com.gruppa.music.Piece;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/** Пульт дирижёра: ноты для оркестра. Чьи ноты лежат — написано на странице. */
public class PultBlockEntity extends DeskBlockEntity {
    public static final double RANGE = 22;

    public PultBlockEntity(BlockPos p, BlockState s) { super(Orchestra.PULT_BE.get(), p, s); }

    @Override protected int count() { return Classics.ALL.size(); }
    @Override protected String id(int i) { return Classics.ALL.get(i); }
    @Override protected int lengthMs(int i) { return Classics.get(i).lengthMs; }
    @Override public double range() { return RANGE; }
    @Override public Piece piece() { return playing() && !isOwn() ? Classics.get(song) : null; }
    @Override public Key key() { return piece() == null ? Key.KNOB[0] : piece().key; }
    @Override public boolean classic() { return true; }

    public Component describe(int part) {
        if (part == PultBlock.NEXT || part == PultBlock.BACK) return Component.translatable(part == PultBlock.NEXT ? "pult.gruppa.next" : "pult.gruppa.back", brief(title()));
        return playing() ? Component.translatable("pult.gruppa.stop", brief(now())) : isOwn() && tune == null ? Component.translatable("msg.gruppa.drop") : Component.translatable("pult.gruppa.play", brief(title()));
    }

    public void use(int part, int dir, Player who) {
        if (part == PultBlock.PLAY) toggle(who);
        else {
            turn(part == PultBlock.BACK ? -dir : dir, who);
            level.playSound(null, worldPosition, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.9F, 1);
        }
        sync();
    }

    /** Две палочки по пюпитру: внимание. */
    @Override protected void begun() { level.playSound(null, worldPosition, Orchestra.BATON_TAP.get(), SoundSource.BLOCKS, 0.9F, 1); }
}

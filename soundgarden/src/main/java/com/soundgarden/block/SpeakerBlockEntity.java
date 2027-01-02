package com.soundgarden.block;

import com.soundgarden.Soundgarden;
import com.soundgarden.Stage;
import com.soundgarden.music.Key;
import com.soundgarden.music.Song;
import com.soundgarden.music.Songs;
import com.soundgarden.music.Tone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Колонка. Сама подключается к усилителю, пульту или портастудии рядом и звучит вместе с ними; а если их нет, играет сама:
 * та же полка с музыкой, только без музыкантов.
 */
public class SpeakerBlockEntity extends DeskBlockEntity {
    /** Как далеко тянется провод. */
    public static final double LINK = 32;
    private int volume = 8;
    /** Память клиента: как сейчас ходит диффузор. */
    public Object view;

    public SpeakerBlockEntity(BlockPos p, BlockState s) { super(Soundgarden.SPEAKER_BE.get(), p, s); }

    @Override protected int count() { return Songs.ALL.size(); }
    @Override protected String id(int i) { return Songs.get(i).id; }
    @Override protected int lengthMs(int i) { return Songs.get(i).lengthMs; }
    @Override public double range() { return 16; }
    @Override public int tone() { return Tone.HARD.ordinal(); }
    @Override public float volume() { return volume / 10F; }
    @Override public Song song() { return playing() && !isOwn() ? Songs.get(song) : null; }
    @Override public Key key() { return playing() && !isOwn() ? Songs.get(song).key : Key.KNOB[0]; }
    public int kind() { return getBlockState().getBlock() instanceof SpeakerBlock b ? b.kind : 0; }

    /** Кто ведёт музыку для этой колонки: то, что играет рядом, иначе ближний усилитель или пульт, иначе она сама. */
    public DeskBlockEntity host() {
        DeskBlockEntity best = this;
        double far = 1e18;
        for (DeskBlockEntity d : level instanceof ServerLevel s ? Stage.desks(s, worldPosition.getCenter(), LINK) : CLIENT) {
            if (d == this && !playing() || d.isRemoved() || d.getLevel() != level || d instanceof SpeakerBlockEntity && !d.playing()) continue;
            double q = d.getBlockPos().distSqr(worldPosition);
            if (q > LINK * LINK) continue;
            q += d instanceof SpeakerBlockEntity ? 1e6 : d.playing() ? 0 : 1e9;      // усилитель с группой важнее соседней колонки
            if (q < far) {
                far = q;
                best = d;
            }
        }
        return best;
    }

    public Component describe() {
        DeskBlockEntity h = host();
        Component what = h.isOwn() && h.tune() == null ? Component.translatable("msg.soundgarden.drop") : brief(h.now());
        return h.playing() ? Component.translatable("speaker.soundgarden.on", what, Math.round(h.volume() * 10)) : Component.translatable(h == this ? "speaker.soundgarden.off" : "speaker.soundgarden.linked", what);
    }

    /** Пуск и стоп: того, к чему подключена. */
    void press(Player who) {
        DeskBlockEntity h = host();
        h.toggle(who);
        h.sync();
        if (who != null && h.playing()) who.displayClientMessage(describe(), true);
    }

    /** Замолчать самой. */
    void hush() {
        if (!playing()) return;
        stop();
        sync();
    }

    /** Громче или тише. */
    public void loud(int dir, Player who) {
        DeskBlockEntity h = host();
        if (h instanceof AmpBlockEntity a) {
            a.loud(dir, who);
            who.displayClientMessage(a.describe(AmpBlock.VOLUME), true);
        } else if (h instanceof SpeakerBlockEntity s) {
            s.volume = Mth.clamp(s.volume + dir, 1, 10);
            level.playSound(null, worldPosition, Soundgarden.KNOB.get(), SoundSource.BLOCKS, 0.6F, 0.8F + s.volume * 0.05F);
            s.sync();
            who.displayClientMessage(Component.translatable("amp.soundgarden.volume", s.volume), true);
        }
    }

    @Override protected void begun() { level.playSound(null, worldPosition, Soundgarden.PLUG.get(), SoundSource.BLOCKS, 0.5F, 1.2F); }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        t.putByte("volume", (byte) volume);
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        if (t.contains("volume")) volume = Mth.clamp(t.getByte("volume"), 1, 10);
    }
}

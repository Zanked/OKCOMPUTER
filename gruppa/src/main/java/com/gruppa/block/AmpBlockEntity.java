package com.gruppa.block;

import com.gruppa.Gruppa;
import com.gruppa.music.Key;
import com.gruppa.music.Song;
import com.gruppa.music.Songs;
import com.gruppa.music.Tone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/** Усилитель: через него звучат гитары рядом, и он же ведёт группу. */
public class AmpBlockEntity extends DeskBlockEntity {
    /** Кого слышно через усилитель. */
    public static final double RANGE = 16;

    private int tone = Tone.HARD.ordinal(), key, volume = 8;

    public AmpBlockEntity(BlockPos p, BlockState s) { super(Gruppa.AMP_BE.get(), p, s); }

    @Override protected int count() { return Songs.ALL.size(); }
    @Override protected String id(int i) { return Songs.get(i).id; }
    @Override protected int lengthMs(int i) { return Songs.get(i).lengthMs; }
    @Override public double range() { return RANGE; }
    /** Номер звука в Tone. */
    @Override public int tone() { return tone; }
    @Override public float volume() { return volume / 10F; }
    @Override public Song song() { return playing() && !isOwn() ? Songs.get(song) : null; }
    /** Тональность, в которой играть рядом: песни или с ручки. */
    @Override public Key key() { return playing() && !isOwn() ? Songs.get(song).key : Key.KNOB[key]; }

    public Component describe(int part) {
        return switch (part) {
            case AmpBlock.SONG -> Component.translatable("amp.gruppa.song", brief(title()));
            case AmpBlock.TONE -> Component.translatable("amp.gruppa.tone", Component.translatable("tone.gruppa." + Tone.of(tone).id));
            case AmpBlock.KEY -> Component.translatable("amp.gruppa.key", key().name());
            case AmpBlock.VOLUME -> Component.translatable("amp.gruppa.volume", volume);
            default -> playing() ? Component.translatable("amp.gruppa.lamp_on") : isOwn() && tune == null ? Component.translatable("msg.gruppa.drop") : Component.translatable("amp.gruppa.lamp_off", brief(title()));
        };
    }

    public void use(int part, int dir, Player who) {
        switch (part) {
            case AmpBlock.SONG -> turn(dir, who);
            case AmpBlock.TONE -> tone = Math.floorMod(tone + dir, Tone.ALL.length);
            case AmpBlock.KEY -> key = Math.floorMod(key + dir, Key.KNOB.length);
            case AmpBlock.VOLUME -> volume = volume + dir > 10 ? 1 : volume + dir < 1 ? 10 : volume + dir;
            default -> toggle(who);
        }
        if (part != AmpBlock.LAMP) level.playSound(null, worldPosition, Gruppa.KNOB.get(), SoundSource.BLOCKS, 0.7F, 0.9F + part * 0.05F);
        sync();
    }

    /** Колесом — до упора, а не по кругу: после самого громкого вдруг не станет тихо. */
    public void loud(int dir, Player who) { if (volume + dir >= 1 && volume + dir <= 10) use(AmpBlock.VOLUME, dir, who); }

    @Override protected void begun() { level.playSound(null, worldPosition, Gruppa.PLUG.get(), SoundSource.BLOCKS, 0.8F, 1); }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        t.putString("sound", Tone.of(tone).id);
        t.putByte("key", (byte) key);
        t.putByte("volume", (byte) volume);
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        int three = Mth.clamp(t.getByte("tone"), 0, 2);                      // до версии 1.3 звуков было три
        tone = t.contains("sound") ? Tone.find(t.getString("sound"), Tone.HARD.ordinal()) : t.contains("tone") ? new int[]{Tone.CLEAN.ordinal(), Tone.ALT.ordinal(), Tone.METAL.ordinal()}[three] : tone;
        key = Math.floorMod(t.getByte("key"), Key.KNOB.length);
        volume = Mth.clamp(t.getByte("volume"), 1, 10);
        if (!t.contains("pick")) {                                         // мир версии 1.0: было шесть песен, потом концерт и компьютер
            int old = t.getByte("choice");
            choice = old == 6 ? concert() : old == 7 ? own() : Math.floorMod(old, 6);
        }
    }
}

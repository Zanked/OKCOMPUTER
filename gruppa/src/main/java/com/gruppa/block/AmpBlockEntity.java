package com.gruppa.block;

import com.gruppa.Gruppa;
import com.gruppa.Stage;
import com.gruppa.entity.Person;
import com.gruppa.music.Key;
import com.gruppa.music.Song;
import com.gruppa.music.Songs;
import com.gruppa.music.Tone;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Усилитель: через него звучат гитары рядом и он же ведёт группу. По сети ходит только «какая песня и с какого такта
 * игрового времени»: ноты каждый игрок собирает у себя.
 */
public class AmpBlockEntity extends BlockEntity {
    /** Кого слышно через усилитель. */
    public static final double RANGE = 16;
    public static final int CONCERT = Songs.ALL.size(), PC = CONCERT + 1, CHOICES = PC + 1;
    /** Загруженные усилители у клиента. */
    public static final Set<AmpBlockEntity> CLIENT = Collections.newSetFromMap(new WeakHashMap<>());

    private int tone = Tone.HARD.ordinal(), key, volume = 8, choice, song;
    private long start;
    private Stage.Focus focus;

    public AmpBlockEntity(BlockPos p, BlockState s) { super(Gruppa.AMP_BE.get(), p, s); }

    public boolean playing() { return getBlockState().getValue(AmpBlock.ON); }
    public boolean pc() { return choice == PC; }
    /** Номер звука в Tone. */
    public int tone() { return tone; }
    public float volume() { return volume / 10F; }
    public long start() { return start; }
    public int choice() { return choice; }
    /** Что играет сейчас; null — тишина или музыка с компьютера. */
    public Song song() { return playing() && !pc() ? Songs.get(song) : null; }
    /** Тональность, в которой играть рядом: песни или с ручки. */
    public Key key() { return playing() && !pc() ? Songs.get(song).key : Key.KNOB[key]; }
    public String choiceName() { return choice >= CHOICES ? "" : choice == CONCERT ? "song.gruppa.concert" : choice == PC ? "song.gruppa.pc" : "song.gruppa." + Songs.get(choice).id; }

    public Component describe(int part) {
        return switch (part) {
            case AmpBlock.SONG -> Component.translatable("amp.gruppa.song", Component.translatable(choiceName()), choice + 1, CHOICES);
            case AmpBlock.TONE -> Component.translatable("amp.gruppa.tone", Component.translatable("tone.gruppa." + Tone.of(tone).id));
            case AmpBlock.KEY -> Component.translatable("amp.gruppa.key", key().name());
            case AmpBlock.VOLUME -> Component.translatable("amp.gruppa.volume", volume);
            default -> playing() ? Component.translatable("amp.gruppa.lamp_on") : Component.translatable("amp.gruppa.lamp_off", Component.translatable(choiceName()));
        };
    }

    // ---------------------------------------------------------------- ручки
    public void use(int part, int dir, Player who) {
        switch (part) {
            case AmpBlock.SONG -> {
                choice = Math.floorMod(choice + dir, CHOICES);
                if (playing()) begin(false);
            }
            case AmpBlock.TONE -> tone = Math.floorMod(tone + dir, Tone.ALL.length);
            case AmpBlock.KEY -> key = Math.floorMod(key + dir, Key.KNOB.length);
            case AmpBlock.VOLUME -> volume = volume + dir > 10 ? 1 : volume + dir < 1 ? 10 : volume + dir;
            default -> {
                if (playing()) stop();
                else {
                    begin(true);
                    if (who != null && musicians().isEmpty()) who.displayClientMessage(Component.translatable("amp.gruppa.none"), true);
                }
            }
        }
        if (part != AmpBlock.LAMP) level.playSound(null, worldPosition, Gruppa.KNOB.get(), SoundSource.BLOCKS, 0.7F, 0.9F + part * 0.05F);
        sync();
    }

    private void begin(boolean plug) {
        song = choice >= CONCERT ? 0 : choice;
        start = level.getGameTime() + (plug ? 24 : 14);
        focus = null;
        if (plug) level.playSound(null, worldPosition, Gruppa.PLUG.get(), SoundSource.BLOCKS, 0.8F, 1);
        if (!playing()) level.setBlock(worldPosition, getBlockState().setValue(AmpBlock.ON, true), 3);
        if (plug && !pc()) Stage.cheer((ServerLevel) level, Vec3.atCenterOf(worldPosition));
    }

    private void stop() {
        level.playSound(null, worldPosition, Gruppa.KNOB.get(), SoundSource.BLOCKS, 0.8F, 0.8F);
        level.setBlock(worldPosition, getBlockState().setValue(AmpBlock.ON, false), 3);
        focus = null;
    }

    private void sync() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    // ---------------------------------------------------------------- ход песни (сервер, только пока включён)
    static void tick(Level l, BlockPos p, BlockState s, AmpBlockEntity a) {
        long t = l.getGameTime();
        if (a.pc()) return;
        long end = a.start + Songs.get(a.song).lengthMs / 50;
        if (a.focus != null) a.focus.resting = t >= end || t < a.start;
        if (t == end && a.choice == CONCERT && a.focus != null && a.focus.size() > 0) Stage.applaud((ServerLevel) l, a.focus.center.add(-Math.sin(Math.toRadians(a.focus.yaw)) * 6, 0, Math.cos(Math.toRadians(a.focus.yaw)) * 6), a.focus.size());
        if (a.choice == CONCERT) {
            if (t < end + 90) return;
            if (a.song + 1 >= Songs.ALL.size()) {
                a.stop();
                a.sync();
                return;
            }
            a.song++;
            a.start = t + 10;
            a.sync();
            Stage.cheer((ServerLevel) l, Vec3.atCenterOf(p));
        } else if (t >= end) {
            a.stop();
            a.sync();
        }
    }

    public List<Person> musicians() { return level.getEntitiesOfClass(Person.class, new AABB(worldPosition).inflate(RANGE), e -> e.artist() && (e.playing() >= 0 || e.hasSticks())); }

    /** Сцена для публики: середина между музыкантами, лицом туда же, куда усилитель. */
    public Stage.Focus focus(ServerLevel l) {
        if (focus == null) {
            Vec3 c = Vec3.ZERO;
            int n = 0;
            for (Person p : musicians()) {
                c = c.add(p.position());
                n++;
            }
            Vec3 me = Vec3.atBottomCenterOf(worldPosition);
            c = n == 0 ? me : c.scale(1.0 / n);
            focus = new Stage.Focus(new Vec3(c.x, n == 0 ? me.y : c.y, c.z), getBlockState().getValue(AmpBlock.FACING).toYRot());
        }
        return focus;
    }

    // ---------------------------------------------------------------- хранение
    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        t.putString("sound", Tone.of(tone).id);
        t.putByte("key", (byte) key);
        t.putByte("volume", (byte) volume);
        t.putString("pick", choiceName());                                // именем, а не номером: новые песни не собьют ручку
        t.putByte("song", (byte) song);
        t.putLong("start", start);
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        int three = Mth.clamp(t.getByte("tone"), 0, 2);                      // до версии 1.3 звуков было три
        tone = t.contains("sound") ? Tone.find(t.getString("sound"), Tone.HARD.ordinal()) : t.contains("tone") ? new int[]{Tone.CLEAN.ordinal(), Tone.ALT.ordinal(), Tone.METAL.ordinal()}[three] : tone;
        key = Math.floorMod(t.getByte("key"), Key.KNOB.length);
        volume = Mth.clamp(t.getByte("volume"), 1, 10);
        String pick = t.getString("pick");
        if (pick.isEmpty()) {                                              // мир версии 1.0: было шесть песен, потом концерт и компьютер
            int old = t.getByte("choice");
            choice = old == 6 ? CONCERT : old == 7 ? PC : Math.floorMod(old, 6);
        } else {
            int now = choice;
            for (choice = 0; choice < CHOICES && !choiceName().equals(pick); choice++) { }
            if (choice >= CHOICES) choice = now;
        }
        song = Math.floorMod(t.getByte("song"), Songs.ALL.size());
        start = t.getLong("start");
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level.isClientSide) CLIENT.add(this);
        else Stage.addAmp(level, worldPosition);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level == null) return;
        if (level.isClientSide) CLIENT.remove(this);
        else Stage.removeAmp(level, worldPosition);
    }

}

package com.soundgarden.block;

import com.soundgarden.Soundgarden;
import com.soundgarden.Stage;
import com.soundgarden.entity.Person;
import com.soundgarden.music.Hit;
import com.soundgarden.net.Net;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Записи портастудии: что сыграно на каждой дорожке и с какого такта мира крутится плёнка. Ноты играет клиент. */
public class StudioBlockEntity extends BlockEntity {
    public static final double RANGE = 16;
    public static final int MAX_BARS = 16, MAX_HITS = 1500;
    /** Загруженные портастудии у клиента. */
    public static final Set<StudioBlockEntity> CLIENT = Collections.newSetFromMap(new WeakHashMap<>());

    private int tempo = 120, bars, muted, version;
    private long start;
    private boolean playing;
    /** Дорожки по номеру инструмента: подряд «мс от начала круга, касание». */
    private int[][] tracks = new int[Hit.TRACKS][0];
    private Stage.Focus focus;

    public StudioBlockEntity(BlockPos p, BlockState s) { super(Soundgarden.STUDIO_BE.get(), p, s); }

    public int tempo() { return tempo; }
    public int bars() { return bars; }
    public long start() { return start; }
    public boolean playing() { return playing && any(); }
    public int[] track(int inst) { return tracks[inst]; }
    public boolean muted(int inst) { return (muted >> inst & 1) != 0; }
    /** Меняется с каждой правкой: клиенту видно, что дорожки другие. */
    public int version() { return version; }
    public double stepMs() { return 15000.0 / tempo; }
    public double loopMs() { return bars * 16 * stepMs(); }

    public int count() {
        int n = 0;
        for (int i = 0; i < tracks.length; i++) if (tracks[i].length > 0 && !muted(i)) n++;
        return n;
    }

    public boolean any() {
        for (int[] t : tracks) if (t.length > 0) return true;
        return false;
    }

    public Component describe(int part) {
        if (part == StudioBlock.PLAY) return Component.translatable(!any() ? "studio.soundgarden.empty" : playing ? "studio.soundgarden.stop" : "studio.soundgarden.play", bars, tempo);
        if (part == StudioBlock.REC) return Component.translatable("studio.soundgarden.how");
        int i = part - StudioBlock.TRACK;
        return Component.translatable(tracks[i].length == 0 ? "studio.soundgarden.track_empty" : muted(i) ? "studio.soundgarden.track_off" : "studio.soundgarden.track_on", Component.translatable("inst.soundgarden." + i));
    }

    void use(int part, Player who) {
        boolean shift = who.isSecondaryUseActive();
        if (part == StudioBlock.REC) who.displayClientMessage(describe(part), true);
        else if (part == StudioBlock.PLAY) {
            if (!any()) who.displayClientMessage(describe(part), true);
            else roll(!playing);
        } else {
            int i = part - StudioBlock.TRACK;
            if (tracks[i].length > 0) {
                if (shift) {
                    tracks[i] = new int[0];
                    muted &= ~(1 << i);
                    if (!any()) {
                        playing = false;
                        bars = 0;
                    }
                } else muted ^= 1 << i;
                changed();
            }
            who.displayClientMessage(describe(part), true);
        }
        level.playSound(null, worldPosition, Soundgarden.KNOB.get(), SoundSource.BLOCKS, 0.7F, 0.95F + part * 0.05F);
    }

    /** Пустить или остановить плёнку. */
    public void roll(boolean on) {
        if (on == playing || on && !any()) return;
        playing = on;
        start = level.getGameTime() + 10;
        focus = null;
        changed();
    }

    /** Плёнка смотана: в предмете она не крутится. */
    StudioBlockEntity rolled() {
        playing = false;
        return this;
    }

    /** Записанная партия от игрока: проверить каждое касание и положить на дорожку. Темп и длину задаёт первая. */
    public void store(Net.Tape m, Player who) {
        int inst = m.inst();
        List<Integer> d = m.data();
        if (inst < 0 || inst >= Hit.TRACKS || d.size() < 2 || d.size() % 2 != 0 || d.size() > MAX_HITS * 2 || m.bars() < 1 || m.bars() > MAX_BARS || m.tempo() < 40 || m.tempo() > 260) return;
        boolean first = !any();
        if (!first && (m.bars() != bars || m.tempo() != tempo)) return;
        double loop = m.bars() * 16 * 15000.0 / m.tempo();
        int last = 0;
        int[] t = new int[d.size()];
        for (int i = 0; i < t.length; i += 2) {
            t[i] = d.get(i);
            t[i + 1] = d.get(i + 1);
            if (t[i] < last || t[i] >= loop || !Hit.ok(inst, t[i + 1])) return;
            last = t[i];
        }
        tracks[inst] = t;
        muted &= ~(1 << inst);
        if (first) {
            tempo = m.tempo();
            bars = m.bars();
        }
        if (!playing) {
            playing = true;
            start = level.getGameTime() - Mth.clamp(m.phase(), 0, 4000) / 50;
            focus = null;
        }
        changed();
    }

    private void changed() {
        version++;
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    /** Место для публики: перед музыкантами, а если их нет — перед самой портастудией. */
    public Stage.Focus focus(ServerLevel l) {
        if (focus == null) {
            List<Person> who = l.getEntitiesOfClass(Person.class, new AABB(worldPosition).inflate(RANGE), e -> e.artist() && e.playing() >= 0);
            Vec3 c = Vec3.ZERO;
            for (Person p : who) c = c.add(p.position());
            focus = new Stage.Focus(who.isEmpty() ? Vec3.atBottomCenterOf(worldPosition) : c.scale(1.0 / who.size()), who.isEmpty() ? getBlockState().getValue(StudioBlock.FACING).toYRot() : who.getFirst().getYRot(), false);
        }
        return focus;
    }

    // ---------------------------------------------------------------- хранение
    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        t.putShort("tempo", (short) tempo);
        t.putByte("bars", (byte) bars);
        t.putByte("muted", (byte) muted);
        t.putInt("version", version);
        t.putLong("start", start);
        t.putBoolean("playing", playing);
        for (int i = 0; i < tracks.length; i++) if (tracks[i].length > 0) t.putIntArray("track" + i, tracks[i]);
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        tempo = Mth.clamp(t.getShort("tempo"), 40, 260);
        bars = Mth.clamp(t.getByte("bars"), 0, MAX_BARS);
        muted = t.getByte("muted");
        version = t.getInt("version");
        start = t.getLong("start");
        playing = t.getBoolean("playing");
        for (int i = 0; i < tracks.length; i++) {
            int[] d = t.getIntArray("track" + i);
            boolean good = bars > 0 && d.length % 2 == 0 && d.length <= MAX_HITS * 2;
            for (int k = 1; good && k < d.length; k += 2) good = Hit.ok(i, d[k]);
            tracks[i] = good ? d : new int[0];
        }
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level.isClientSide) CLIENT.add(this);
        else Stage.addStudio(level, worldPosition);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level == null) return;
        if (level.isClientSide) CLIENT.remove(this);
        else Stage.removeStudio(level, worldPosition);
    }
}

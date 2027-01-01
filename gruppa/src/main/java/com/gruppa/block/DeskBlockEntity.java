package com.gruppa.block;

import com.gruppa.Gruppa;
import com.gruppa.Stage;
import com.gruppa.entity.Person;
import com.gruppa.music.Key;
import com.gruppa.music.Piece;
import com.gruppa.music.Song;
import com.gruppa.music.Tune;
import com.gruppa.net.Files;
import com.gruppa.net.Net;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * То, что ведёт музыку: усилитель рок-группы или пульт дирижёра. По сети ходит только «что играть и с какого такта мира»:
 * ноты каждый игрок собирает у себя.
 */
public abstract class DeskBlockEntity extends BlockEntity {
    public static final BooleanProperty ON = BooleanProperty.create("on");
    /** Загруженные усилители и пульты у клиента. */
    public static final Set<DeskBlockEntity> CLIENT = Collections.newSetFromMap(new WeakHashMap<>());

    protected int choice, song;
    protected long start;
    /** Своя музыка игрока; null — полка пуста. */
    protected Tune tune;
    private Stage.Focus focus;

    protected DeskBlockEntity(BlockEntityType<?> t, BlockPos p, BlockState s) { super(t, p, s); }

    // ---------------------------------------------------------------- что на пюпитре
    /** Сколько произведений в репертуаре; за ними — весь концерт подряд и своя музыка. */
    protected abstract int count();
    protected abstract String id(int i);
    protected abstract int lengthMs(int i);
    public abstract double range();
    public int concert() { return count(); }
    public int own() { return count() + 1; }
    public int choices() { return count() + 2; }

    public boolean playing() { return getBlockState().getValue(ON); }
    public boolean isOwn() { return choice == own(); }
    public int choice() { return choice; }
    public long start() { return start; }
    public Tune tune() { return isOwn() ? tune : null; }
    /** Песня рок-группы, которая идёт сейчас. */
    public Song song() { return null; }
    /** Ноты для оркестра, которые идут сейчас; свои ноты игрока знает только клиент. */
    public Piece piece() { return null; }
    public Key key() { return Key.KNOB[0]; }
    public int tone() { return 0; }
    public float volume() { return 1; }
    /** Серьёзная музыка: публика сидит тихо и хлопает в конце. */
    public boolean classic() { return false; }
    public String choiceId() { return choice == concert() ? "concert" : isOwn() ? "own" : id(choice); }

    public Component title() { return isOwn() ? tune == null ? Component.translatable("song.gruppa.own") : Component.literal(tune.title()) : Component.translatable("song.gruppa." + choiceId()); }
    /** Что звучит прямо сейчас: в концерте — то, до чего дошли. */
    public Component now() { return playing() && choice == concert() ? Component.translatable("song.gruppa." + id(song)) : title(); }

    private int length() { return isOwn() ? tune == null ? 0 : tune.ms() : lengthMs(song); }

    // ---------------------------------------------------------------- управление (сервер)
    protected void turn(int dir, Player who) {
        if (isOwn()) {
            if (who instanceof ServerPlayer p) Files.ask(p, worldPosition, tune == null ? "" : tune.id(), dir, false);
            return;
        }
        choice = Math.floorMod(choice + dir, choices());
        if (isOwn()) {
            if (playing()) stop();
            tune = null;
            if (who instanceof ServerPlayer p) Files.ask(p, worldPosition, "", dir, true);
        } else if (playing()) begin(false);
    }

    /** Игрок выбрал свою музыку; null — его полка кончилась, дальше снова репертуар. */
    public void pick(Tune t, int dir) {
        boolean on = playing();
        if (t == null) {
            if (!isOwn() || dir == 0) return;
            choice = dir > 0 ? 0 : concert();
            tune = null;
        } else {
            choice = own();
            tune = t;
        }
        if (on) begin(false);
        sync();
    }

    protected void toggle(Player who) {
        if (playing()) stop();
        else if (isOwn() && tune == null) {
            if (who != null) who.displayClientMessage(Component.translatable("msg.gruppa.drop"), true);
        } else {
            begin(true);
            if (who != null && musicians().isEmpty() && (tune() == null || tune.notes())) who.displayClientMessage(Component.translatable(classic() ? "msg.gruppa.no_orchestra" : "amp.gruppa.none"), true);
        }
    }

    private void begin(boolean plug) {
        song = choice >= concert() ? 0 : choice;
        start = level.getGameTime() + (plug ? 24 : 14);
        focus = null;
        if (plug) begun();
        if (!playing()) level.setBlock(worldPosition, getBlockState().setValue(ON, true), 3);
        if (plug && !classic()) Stage.cheer((ServerLevel) level, Vec3.atCenterOf(worldPosition));
    }

    protected void begun() {}

    private void stop() {
        level.playSound(null, worldPosition, Gruppa.KNOB.get(), SoundSource.BLOCKS, 0.8F, 0.8F);
        level.setBlock(worldPosition, getBlockState().setValue(ON, false), 3);
        focus = null;
    }

    protected void sync() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    // ---------------------------------------------------------------- ход концерта (сервер, только пока играет)
    public static void tick(Level l, BlockPos p, BlockState s, DeskBlockEntity a) {
        long t = l.getGameTime(), end = a.start + a.length() / 50;
        Stage.Focus f = a.focus;
        if (f != null) f.resting = t >= end || t < a.start;
        if (a.choice == a.concert()) {
            if (t == end && f != null && f.size() > 0) Stage.applaud((ServerLevel) l, f.center.add(-Math.sin(Math.toRadians(f.yaw)) * 6, 0, Math.cos(Math.toRadians(f.yaw)) * 6), f.size());
            if (t < end + 90) return;
            if (a.song + 1 >= a.count()) {
                a.stop();
                a.sync();
                return;
            }
            a.song++;
            a.start = t + 10;
            a.sync();
            if (!a.classic()) Stage.cheer((ServerLevel) l, Vec3.atCenterOf(p));
        } else if (t >= end) {
            a.stop();
            a.sync();
        }
    }

    public List<Person> musicians() { return level.getEntitiesOfClass(Person.class, new AABB(worldPosition).inflate(range()), e -> e.artist() && (e.playing() >= 0 || e.hasSticks())); }

    /** Сцена для публики: середина между музыкантами, лицом в зал. */
    public Stage.Focus focus() {
        if (focus == null) {
            Vec3 c = Vec3.ZERO;
            int n = 0;
            for (Person p : musicians()) {
                c = c.add(p.position());
                n++;
            }
            Vec3 me = Vec3.atBottomCenterOf(worldPosition);
            c = n == 0 ? me : c.scale(1.0 / n);
            focus = new Stage.Focus(new Vec3(c.x, n == 0 ? me.y : c.y, c.z), getBlockState().getValue(HorizontalDirectionalBlock.FACING).toYRot(), classic());
            if (classic()) {                                               // зал начинается за спиной дирижёра и за последним пультом
                Vec3 hall = Vec3.directionFromRotation(0, focus.yaw);
                focus.wide(me.subtract(focus.center).dot(hall) + 0.5);
                for (Person p : musicians()) focus.wide(p.position().subtract(focus.center).dot(hall) - 1);
            }
        }
        return focus;
    }

    // ---------------------------------------------------------------- хранение
    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        t.putString("pick", "song.gruppa." + choiceId());                  // именем, а не номером: новые песни не собьют выбор
        t.putByte("song", (byte) song);
        t.putLong("start", start);
        if (tune == null) return;
        t.putString("tune", tune.id());
        t.putString("title", tune.title());
        t.putInt("ms", tune.ms());
        t.putBoolean("notes", tune.notes());
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        tune = new Tune(t.getString("tune"), t.getString("title"), t.getInt("ms"), t.getBoolean("notes"));
        if (!tune.ok()) tune = null;
        String pick = t.getString("pick");
        if (pick.equals("song.gruppa.pc")) pick = "song.gruppa.own";        // до версии 2.0 здесь была музыка с компьютера
        int was = choice;
        if (!pick.isEmpty()) {
            for (choice = 0; choice < choices() && !("song.gruppa." + choiceId()).equals(pick); choice++) { }
            if (choice >= choices()) choice = was;
        }
        song = Math.floorMod(t.getByte("song"), count());
        start = t.getLong("start");
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level.isClientSide) CLIENT.add(this);
        else Stage.addDesk(level, worldPosition);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level == null) return;
        if (level.isClientSide) CLIENT.remove(this);
        else Stage.removeDesk(level, worldPosition);
    }
}

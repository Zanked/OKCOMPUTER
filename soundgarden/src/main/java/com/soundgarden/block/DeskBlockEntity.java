package com.soundgarden.block;

import com.soundgarden.Soundgarden;
import com.soundgarden.Stage;
import com.soundgarden.entity.Person;
import com.soundgarden.music.Key;
import com.soundgarden.music.Piece;
import com.soundgarden.music.Song;
import com.soundgarden.music.Tune;
import com.soundgarden.net.Files;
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
    /** Что после песни: тишина, следующая, та же, случайная. */
    public static final int STOP = 0, NEXT = 1, LOOP = 2, SHUFFLE = 3;
    public static final String[] ORDERS = {"stop", "next", "loop", "shuffle"};
    private int order;
    /** Чья музыка играет: у него спросим следующую. asked — когда спросили. */
    private java.util.UUID owner;
    private long asked;
    /** Открыть список песен; ставит клиентская часть. */
    public static java.util.function.Consumer<DeskBlockEntity> OPEN = d -> {};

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

    public int order() { return order; }

    /** Длинное название одной строкой внизу экрана не помещается. */
    public static Component brief(Component c) {
        String s = c.getString();
        return s.length() <= 26 ? c : Component.literal(s.substring(0, 25).strip() + "…");
    }

    public Component title() { return isOwn() ? tune == null ? Component.translatable("song.soundgarden.own") : Component.literal(tune.title()) : Component.translatable("song.soundgarden." + choiceId()); }
    /** Что звучит прямо сейчас: в концерте — то, до чего дошли. */
    public Component now() { return playing() && choice == concert() ? Component.translatable("song.soundgarden." + id(song)) : title(); }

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
        asked = 0;
        if (on) begin(false);
        sync();
    }

    /** Выбрали в списке. what: номер из репертуара, own() — своя музыка t, -1 — остановить, -2 — только порядок. */
    public void choose(int what, Tune t, int order, Player who) {
        this.order = Math.floorMod(order, ORDERS.length);
        owner = who.getUUID();
        asked = 0;
        if (what == -1) {
            if (playing()) stop();
        } else if (what == own() && t != null || what >= 0 && what < own()) {
            choice = what;
            tune = what == own() ? t : tune;
            boolean on = playing();
            begin(!on);
            if (!on && nobody()) who.displayClientMessage(Component.translatable(classic() ? "msg.soundgarden.no_orchestra" : "amp.soundgarden.none"), true);
        }
        sync();
    }

    protected void toggle(Player who) {
        if (playing()) stop();
        else if (isOwn() && tune == null) {
            if (who != null) who.displayClientMessage(Component.translatable("msg.soundgarden.drop"), true);
        } else {
            begin(true);
            if (who != null && nobody()) who.displayClientMessage(Component.translatable(classic() ? "msg.soundgarden.no_orchestra" : "amp.soundgarden.none"), true);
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

    /** Играть некому: ни музыкантов, ни колонок, которые сыграют за них. */
    private boolean nobody() { return (tune() == null || tune.notes()) && !(this instanceof SpeakerBlockEntity) && musicians().isEmpty() && !Stage.speakers((ServerLevel) level, worldPosition.getCenter(), SpeakerBlockEntity.LINK); }

    protected void begun() {}

    protected void stop() {
        level.playSound(null, worldPosition, Soundgarden.KNOB.get(), SoundSource.BLOCKS, 0.8F, 0.8F);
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
        } else if (t >= end) a.after(t - end);
    }

    /** Песня кончилась: по выбранному порядку дальше, с паузой на хлопки. */
    private void after(long rest) {
        if (order == STOP) {
            stop();
            sync();
            return;
        }
        if (rest < 50) return;
        if (order == LOOP) begin(false);
        else if (!isOwn()) {
            int n = count();
            choice = order == NEXT ? (choice + 1) % n : n < 2 ? 0 : (choice + 1 + level.random.nextInt(n - 1)) % n;
            begin(false);
        } else if (asked == 0) {
            if (!(owner != null && level.getPlayerByUUID(owner) instanceof ServerPlayer p)) {     // хозяин ушёл — его полки больше нет
                stop();
                sync();
                return;
            }
            asked = level.getGameTime();
            Files.ask(p, worldPosition, tune == null ? "" : tune.id(), order == SHUFFLE ? 2 : 3, false);
            return;
        } else if (level.getGameTime() - asked < 100) return;
        else {
            asked = 0;
            stop();
        }
        sync();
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
        t.putString("pick", "song.soundgarden." + choiceId());                  // именем, а не номером: новые песни не собьют выбор
        t.putByte("song", (byte) song);
        t.putLong("start", start);
        t.putByte("order", (byte) order);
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
        String pick = t.getString("pick").replace("song.gruppa.", "song.soundgarden.");
        if (pick.equals("song.soundgarden.pc")) pick = "song.soundgarden.own";        // до версии 2.0 здесь была музыка с компьютера
        int was = choice;
        if (!pick.isEmpty()) {
            for (choice = 0; choice < choices() && !("song.soundgarden." + choiceId()).equals(pick); choice++) { }
            if (choice >= choices()) choice = was;
        }
        song = Math.floorMod(t.getByte("song"), count());
        start = t.getLong("start");
        order = Math.floorMod(t.getByte("order"), ORDERS.length);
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

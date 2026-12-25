package com.marshrut.entity;

import com.marshrut.Marshrut;
import com.marshrut.world.Track;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * Поезд метро: два одинаковых вагона спиной друг к другу. Голова едет как автобус, хвост стоит на той же дороге на
 * постоянном расстоянии за ней, поэтому на поворотах каждый вагон идёт по рельсам сам.
 */
public final class TrainEntity extends BusEntity {
    /** Между серединами вагонов; от середины до передней и задней тележки. */
    public static final double GAP = 296 / 32.0, FRONT = 88 / 32.0, REAR = 92 / 32.0, CRUISE = 0.6;
    private static final float[][] SEATS = {{31.5F, 49, -67}, {31.5F, 49, -48}, {-31.5F, 49, -67}, {-31.5F, 49, -48}, {31.5F, 49, 14}, {31.5F, 49, 33}, {-31.5F, 49, 14}, {-31.5F, 49, 33}};
    /** Проход между диванами и три площадки у дверей; двери при x меньше нуля. */
    private static final double[][] ROOM = {{-0.42, 0.42, -3.98, 2.92}, {-0.93, 0.93, -3.98, -2.68}, {-0.93, 0.93, -0.92, -0.14}, {-0.93, 0.93, 1.62, 2.92},
            {-1.9, -0.9, -3.40, -2.72}, {-1.9, -0.9, -0.87, -0.19}, {-1.9, -0.9, 1.66, 2.34}};
    /** Номер головы; 0 — это она и есть. */
    private int leadId;
    private TrainEntity tail;

    public TrainEntity(EntityType<? extends BusEntity> type, Level level) { super(type, level); }

    /** Голова поезда; хвост цепляется сам, когда её добавляют в мир. */
    public static TrainEntity create(ServerLevel lv, Track track, double s, double v, int number, int color, String title) {
        return setup(new TrainEntity(Marshrut.TRAIN.get(), lv), track.axles(FRONT, REAR), s, v, number, color, title);
    }

    /** Добавляет поезд в мир вместе с хвостом. */
    public void spawn(ServerLevel lv) {
        lv.addFreshEntity(this);
        TrainEntity t = new TrainEntity(Marshrut.TRAIN.get(), lv);
        t.leadId = getId();
        tail = t;
        setup(t, track.copy().axles(REAR, FRONT), s - GAP, v, number(), color(), title());
        t.mirror(!mirror());
        if (isSoft()) t.soft();
        lv.addFreshEntity(t);
    }

    public boolean isTail() { return leadId != 0; }

    @Override
    public BusEntity lead() {
        if (leadId == 0) return this;
        return level().getEntity(leadId) instanceof TrainEntity t ? t : this;
    }

    private TrainEntity second() {
        if (tail != null && !tail.isRemoved()) return tail;
        if (level().isClientSide) for (TrainEntity t : level().getEntitiesOfClass(TrainEntity.class, getBoundingBox().inflate(12))) if (t.leadId == getId()) return tail = t;
        return null;
    }

    @Override
    public List<BusEntity> cars() {
        if (isTail()) return lead() == this ? List.of(this) : lead().cars();
        TrainEntity t = second();
        return t == null ? List.of(this) : List.of(this, t);
    }

    @Override public double wide() { return 1.39; }
    @Override public double length() { return 4.6; }
    @Override public double high() { return 3.55; }
    @Override public boolean metro() { return true; }
    @Override public int lamps() { return 14; }
    @Override protected double cruise() { return CRUISE; }
    @Override protected double doorZ() { return isTail() ? -98 / 32.0 : -17 / 32.0; }
    @Override public double stopZ() { return 0; }
    @Override public double tail() { return GAP + FRONT + 2.2; }
    @Override protected float[][] places() { return SEATS; }
    @Override protected double[][] rooms() { return ROOM; }
    @Override protected double floor() { return 34 / 32.0; }
    @Override protected double step() { return 34 / 32.0; }
    @Override protected double ceiling() { return 3.2; }
    @Override protected double entry() { return 0.6; }
    @Override public float seatYaw(int i) { return SEATS[Math.min(i, SEATS.length - 1)][0] > 0 ? 90 : -90; }

    @Override
    public AABB seatBox(int i) {
        float[] t = SEATS[i];
        double a = t[0] > 0 ? 22 : -40;
        return new AABB(a / 32, 34 / 32.0, (t[2] - 9.4) / 32, (a + 18) / 32, 68.5 / 32, (t[2] + 9.4) / 32);
    }

    /** Хвост стоит задом наперёд. */
    @Override
    public Track.Pose poseAt(double at) {
        Track.Pose p = super.poseAt(at);
        return isTail() ? new Track.Pose(p.pos(), p.yaw() + 180, -p.pitch()) : p;
    }

    @Override
    public void extend(Track t) {
        super.extend(t.axles(FRONT, REAR));
        if (tail != null) {
            tail.track = t.copy().axles(REAR, FRONT);
            com.marshrut.net.Net.track(tail);
        }
    }

    @Override public void clientTrack(Track t) { super.clientTrack(isTail() ? t.axles(REAR, FRONT) : t.axles(FRONT, REAR)); }

    @Override
    public void doors(boolean open) {
        super.doors(open);
        if (tail != null) tail.doors(open);
    }

    @Override
    public void boarding(boolean on) {
        super.boarding(on);
        if (tail != null) tail.boarding(on);
    }

    @Override
    public BusEntity mirror(boolean on) {
        super.mirror(on);
        if (tail != null) tail.mirror(!on);
        return this;
    }

    @Override
    public void tick() {
        if (isTail() && !level().isClientSide) {
            baseTick();
            if (!(lead() instanceof TrainEntity t) || t == this || t.isRemoved()) {
                discard();
                return;
            }
            s = t.s - GAP;
            v = t.v;
            place(s);
            share();
            return;
        }
        if (!level().isClientSide) {
            if (last && leaveIn == 0) {                                      // конечная: дальше рельсов нет, поэтому не едет, а плавно исчезает на месте
                leaveIn = -1;
                doors(false);
                boarding(false);
                level().playSound(null, getX(), getY() + 1, getZ(), Marshrut.SLIDE_CLOSE.get(), net.minecraft.sounds.SoundSource.NEUTRAL, 1F, 1F);
                off = 34;
            }
            if (off > 0 && --off == 18) fade();
            if (off == 0 && last && fading()) {
                discard();
                return;
            }
            if (ghost && !fading() && s > track.length() - 5 - v * 18) fade();
        }
        super.tick();
        if (!level().isClientSide && tail != null && !tail.isRemoved()) {
            tail.s = s - GAP;
            tail.place(tail.s);
        }
    }

    private boolean last;
    private int off;

    private void fade() {
        fadeOut();
        if (tail != null) tail.fadeOut();
    }

    /** Конечная: дальше ехать некуда. */
    public void last() { last = true; }


    @Override public boolean ready() { return super.ready() && (!isTail() || lead() instanceof TrainEntity t && t != this && t.ready()); }

    /** Вагоны проявляются и исчезают вместе. */
    @Override
    protected void sameAlpha() {
        if (isTail() && lead() instanceof TrainEntity t && t != this && t.ready()) {
            alpha = t.alpha;
            alphaO = t.alphaO;
        }
    }

    @Override protected double clientS(double own) { return isTail() && lead() instanceof TrainEntity t && t != this ? t.cs - GAP : own; }

    @Override
    public void remove(RemovalReason why) {
        super.remove(why);
        if (!level().isClientSide && tail != null && !tail.isRemoved()) tail.discard();
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf b) {
        super.writeSpawnData(b);
        b.writeVarInt(leadId);
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf b) {
        super.readSpawnData(b);
        leadId = b.readVarInt();
        clientTrack(track);
    }
}

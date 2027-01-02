package com.cityvehicles.entity;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.ride.Taxis;
import com.cityvehicles.world.Track;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Такси: та же езда по готовой дороге, что у автобуса, только машина меньше и быстрее, а садятся в неё сразу, нажатием. */
public final class TaxiEntity extends BusEntity {
    public static final double CRUISE = 0.58, FRONT = 47 / 32.0, REAR = 46 / 32.0;
    /** Два места сзади и одно рядом с водителем. */
    private static final float[][] SEATS = {{-13.5F, 20, -43}, {13.5F, 20, -43}, {-15.5F, 20, 1}};

    public TaxiEntity(EntityType<? extends BusEntity> type, Level level) { super(type, level); }

    public static TaxiEntity create(ServerLevel lv, Track track, double s, double v, String title) {
        return setup(new TaxiEntity(CityVehicles.TAXI.get(), lv), track.axles(FRONT, REAR), s, v, 0, 4, title);
    }

    @Override public double wide() { return 1.12; }
    @Override public double length() { return 2.34; }
    @Override public double high() { return 2.03; }
    @Override public double size() { return 0.7; }
    @Override public boolean taxi() { return true; }
    @Override public int lamps() { return 11; }
    @Override public boolean open() { return false; }                        // внутрь не заходят — садятся
    @Override protected double cruise() { return CRUISE; }
    @Override protected double doorZ() { return -0.45; }
    /** Чуть ниже, чем в автобусе: иначе снаружи лицо закрывает крыша. */
    @Override
    protected net.minecraft.world.phys.Vec3 getPassengerAttachmentPoint(net.minecraft.world.entity.Entity e, net.minecraft.world.entity.EntityDimensions dim, float scale) {
        return super.getPassengerAttachmentPoint(e, dim, scale).add(0, -0.11, 0);
    }

    @Override protected float[][] places() { return SEATS; }

    @Override
    public void extend(Track t) { super.extend(t.axles(FRONT, REAR)); }

    @Override
    public void clientTrack(Track t) { super.clientTrack(t.axles(FRONT, REAR)); }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf b) {
        super.readSpawnData(b);
        track.axles(FRONT, REAR);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !isBoarding()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) Taxis.board(sp, this);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
}

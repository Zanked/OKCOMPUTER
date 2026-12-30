package com.garage;

import com.garage.entity.CarEntity;
import com.garage.entity.Spot;
import com.garage.item.Paint;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Автосалон: цены, доставка и перекраска. Само приложение живёт в моде на компьютеры и телефон и зовёт эти методы по
 * именам, поэтому здесь только простые типы. Деньги снимает оно же — уже после проверки места.
 */
public final class Showroom {
    /** Цена в центах, а без мода на деньги — в изумрудах. */
    private static int[] price(Kind k) {
        return switch (k) {
            case VELO -> new int[]{14900, 4};
            case MOTO -> new int[]{149000, 20};
            case VISHENKA -> new int[]{199000, 28};
            case SHMEL -> new int[]{299000, 40};
            case FLAMINGO -> new int[]{349000, 48};
            case BIZON -> new int[]{449000, 60};
            case BARON -> new int[]{499000, 64};
        };
    }

    private static final Kind[] ORDER = {Kind.VISHENKA, Kind.SHMEL, Kind.FLAMINGO, Kind.BIZON, Kind.BARON, Kind.MOTO, Kind.VELO};

    /** Что продаётся: cars — список {id, cents, emeralds, seats, kmh, bike, paint, paints, bodies}; cents и emeralds — цена перекраски. */
    public static CompoundTag catalog() {
        CompoundTag out = new CompoundTag();
        ListTag l = new ListTag();
        for (Kind k : ORDER) {
            CompoundTag t = new CompoundTag();
            t.putString("id", k.id);
            t.putInt("cents", price(k)[0]);
            t.putInt("emeralds", price(k)[1]);
            t.putInt("seats", k.seats());
            t.putInt("kmh", k == Kind.VELO ? 29 : (int) Math.round(k.ride.max() * 115));
            t.putInt("trunk", k == Kind.MOTO ? 0 : 27);
            t.putBoolean("bike", k.bike != null);
            t.putBoolean("rough", k.rough);
            t.putInt("paint", k.paint);
            int[] all = Paint.all(k), rgb = new int[all.length];
            for (int i = 0; i < all.length; i++) rgb[i] = 0xFF000000 | Paint.body(k, all[i]);
            t.putIntArray("paints", all);
            t.putIntArray("bodies", rgb);
            l.add(t);
        }
        out.put("cars", l);
        out.putInt("cents", 9900);
        out.putInt("emeralds", 2);
        return out;
    }

    private static Kind kind(String id) {
        for (Kind k : Kind.values()) if (k.id.equals(id)) return k;
        return null;
    }

    /** Цена машины: [центы, изумруды]; null — такой нет или нет такой краски. */
    public static int[] price(String id, int paint) {
        Kind k = kind(id);
        return k == null || !sold(k, paint) ? null : price(k);
    }

    private static boolean sold(Kind k, int paint) {
        for (int i : Paint.all(k)) if (i == paint) return true;
        return false;
    }

    /** Можно ли привезти сюда. "" — да, иначе почему нет. */
    public static String check(ServerPlayer p, String id, double x, double y, double z, float yaw) {
        Kind k = kind(id);
        if (k == null || !Double.isFinite(x + y + z) || !Float.isFinite(yaw)) return "room";
        if (p.distanceToSqr(x, y, z) > Spot.REACH * Spot.REACH) return "far";
        return Spot.check(p.serverLevel(), k, x, y, z, yaw);
    }

    /** Машина выезжает к игроку. */
    public static boolean deliver(ServerPlayer p, String id, int paint, double x, double y, double z, float yaw) {
        Kind k = kind(id);
        if (k == null || !sold(k, paint)) return false;
        ServerLevel l = p.serverLevel();
        double h = Spot.stand(l, k, x, y, z, yaw);
        if (h != h) return false;
        CarEntity c = new CarEntity(k.type(), l);
        c.paint(paint);
        c.arrive(x, h, z, yaw, Spot.road(l, k, x, h, z, yaw));
        return l.addFreshEntity(c);
    }

    /** Можно ли перекрасить эту машину: "" — да. */
    public static String paintable(ServerPlayer p, UUID car, int paint) {
        CarEntity c = near(p, car);
        if (c == null) return "far";
        return !sold(c.kind(), paint) ? "far" : c.paint() == paint ? "same" : "";
    }

    public static boolean paint(ServerPlayer p, UUID car, int paint) {
        CarEntity c = near(p, car);
        if (c == null) return false;
        c.repaint(paint);
        return true;
    }

    private static CarEntity near(ServerPlayer p, UUID id) {
        return p.serverLevel().getEntity(id) instanceof CarEntity c && !c.isRemoved() && p.distanceToSqr(c) < Spot.REACH * Spot.REACH ? c : null;
    }

    private Showroom() {}
}

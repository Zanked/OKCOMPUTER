package com.cityvehicles.world;

import com.cityvehicles.CityVehicles;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/** Что знает такси: какие блоки — асфальт, сохранённые места и оценки водителя. */
public final class TaxiData extends SavedData {
    public static final int MINE = 24, SHARED = 200, ICONS = 6;
    /** Дорога у места: ещё не смотрели, нет, есть. */
    public static final int UNKNOWN = -2, NONE = -1;
    private static final Factory<TaxiData> FACTORY = new Factory<>(TaxiData::new, TaxiData::load, null);

    public static final class Place {
        public final int id;
        public final UUID owner;
        public final String by;
        public final ResourceKey<Level> dim;
        public final BlockPos pos;
        /** Место от таблички: пропадает вместе с ней. */
        public final boolean sign;
        public String name;
        public int icon;
        public boolean shared;
        /** Сколько блоков от остановки такси до места, либо UNKNOWN / NONE. */
        public int road = UNKNOWN;

        Place(int id, UUID owner, String by, ResourceKey<Level> dim, BlockPos pos, boolean sign, String name, int icon, boolean shared) {
            this.id = id;
            this.owner = owner;
            this.by = by;
            this.dim = dim;
            this.pos = pos.immutable();
            this.sign = sign;
            this.name = name;
            this.icon = icon;
            this.shared = shared;
        }
    }

    private final Map<Integer, Place> places = new LinkedHashMap<>();
    private final Set<ResourceLocation> asphalt = new HashSet<>();
    private int next = 1;
    public int stars, votes, trips;
    /** У каждого водителя свои оценки: сумма и число. */
    public static final int DRIVERS = 16;
    private final int[] sum = new int[DRIVERS], count = new int[DRIVERS];

    /** Оценка водителя в десятых; новичок начинает с пятёрки. */
    public int rating(int driver) { return count[driver] == 0 ? 50 : Math.round(sum[driver] * 10F / count[driver]); }
    /** Кому должны вернуть деньги, когда он зайдёт: способ и сумма. */
    private final Map<UUID, long[]> owed = new HashMap<>();

    public static TaxiData get(MinecraftServer s) { return s.overworld().getDataStorage().computeIfAbsent(FACTORY, "city_vehicles_taxi"); }

    public Collection<Place> places() { return places.values(); }
    public Place place(int id) { return places.get(id); }

    public Place add(UUID owner, String by, ServerLevel lv, BlockPos pos, boolean sign, String name, int icon, boolean shared) {
        int mine = 0;
        for (Place p : places.values()) if (p.owner.equals(owner) && !p.sign) mine++;
        if (!sign && mine >= MINE || places.size() >= 4000) return null;
        Place p = new Place(next++, owner, by, lv.dimension(), pos, sign, name, Math.floorMod(icon, ICONS), shared);
        places.put(p.id, p);
        setDirty();
        return p;
    }

    public void remove(int id) { if (places.remove(id) != null) setDirty(); }

    public Place sign(ResourceKey<Level> dim, BlockPos pos) {
        for (Place p : places.values()) if (p.sign && p.dim == dim && p.pos.equals(pos)) return p;
        return null;
    }

    // ---------------------------------------------------------------- асфальт
    public Set<Block> blocks() {
        Set<Block> o = new HashSet<>();
        for (ResourceLocation r : asphalt) BuiltInRegistries.BLOCK.getOptional(r).ifPresent(o::add);
        o.remove(Blocks.AIR);
        return o;
    }

    public boolean marked() { return !asphalt.isEmpty(); }

    /** Отметить блок асфальтом или снять отметку; возвращает, асфальт ли он теперь. */
    public boolean toggle(Block b) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(b);
        boolean on = asphalt.add(id);
        if (!on) asphalt.remove(id);
        setDirty();
        return on;
    }

    private static boolean wild(BlockState s) {
        return s.isAir() || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.ICE) || s.is(BlockTags.SNOW)
                || !s.getFluidState().isEmpty() || s.is(Blocks.GRAVEL) || s.is(Blocks.FARMLAND) || s.is(Blocks.DIRT_PATH) || s.is(BlockTags.WOOL_CARPETS);
    }

    /** Асфальт ещё не отмечали, но есть дороги автобусов: узнаём блок по ним сами. */
    public Block guess(ServerLevel lv, Network net) {
        if (marked()) return null;
        Map<Block, Integer> n = new HashMap<>();
        int all = 0;
        for (Network.Route r : net.routes()) {
            if (r.metro()) continue;
            List<Vec3> p = r.pts;
            for (int i = 0; i < p.size(); i += 4) {
                BlockPos b = BlockPos.containing(p.get(i).add(0, -0.4, 0));
                if (!lv.isLoaded(b)) continue;
                BlockState s = lv.getBlockState(b);
                all++;
                if (!wild(s)) n.merge(s.getBlock(), 1, Integer::sum);
            }
        }
        for (var e : n.entrySet()) if (all >= 6 && e.getValue() * 2 > all) {
            toggle(e.getKey());
            return e.getKey();
        }
        return null;
    }

    public void owe(UUID who, int pay, long sum) {
        long[] o = owed.get(who);
        owed.put(who, new long[]{pay, sum + (o == null ? 0 : o[1])});
        setDirty();
    }

    public void settle(net.minecraft.server.level.ServerPlayer p) {
        long[] o = owed.remove(p.getUUID());
        if (o == null) return;
        com.cityvehicles.money.Money.back(p, (int) o[0], o[1], net.minecraft.network.chat.Component.translatable("taxi.city_vehicles.refund").getString());
        setDirty();
    }

    public void vote(int driver, int s) {
        sum[driver] += s;
        count[driver]++;
        stars += s;
        votes++;
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
        ListTag l = new ListTag(), a = new ListTag();
        for (Place p : places.values()) {
            CompoundTag c = new CompoundTag();
            c.putInt("id", p.id);
            c.putUUID("owner", p.owner);
            c.putString("by", p.by);
            c.putString("dim", p.dim.location().toString());
            c.putLong("pos", p.pos.asLong());
            c.putBoolean("sign", p.sign);
            c.putString("name", p.name);
            c.putInt("icon", p.icon);
            c.putBoolean("shared", p.shared);
            c.putInt("road", p.road);
            l.add(c);
        }
        for (ResourceLocation b : asphalt) a.add(StringTag.valueOf(b.toString()));
        ListTag w = new ListTag();
        owed.forEach((who, o) -> {
            CompoundTag c = new CompoundTag();
            c.putUUID("who", who);
            c.putLong("pay", o[0]);
            c.putLong("sum", o[1]);
            w.add(c);
        });
        t.put("owed", w);
        t.put("places", l);
        t.put("asphalt", a);
        t.putInt("next", next);
        t.putInt("stars", stars);
        t.putInt("votes", votes);
        t.putInt("trips", trips);
        t.putIntArray("sum", sum);
        t.putIntArray("count", count);
        return t;
    }

    private static TaxiData load(CompoundTag t, HolderLookup.Provider r) {
        TaxiData d = new TaxiData();
        ListTag l = t.getList("places", Tag.TAG_COMPOUND), a = t.getList("asphalt", Tag.TAG_STRING);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag c = l.getCompound(i);
            ResourceLocation dim = ResourceLocation.tryParse(c.getString("dim"));
            if (dim == null || !c.hasUUID("owner")) continue;
            Place p = new Place(c.getInt("id"), c.getUUID("owner"), c.getString("by"), ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(c.getLong("pos")), c.getBoolean("sign"), c.getString("name"), c.getInt("icon"), c.getBoolean("shared"));
            p.road = c.getInt("road");
            d.places.put(p.id, p);
            d.next = Math.max(d.next, p.id + 1);
        }
        for (int i = 0; i < a.size(); i++) {
            ResourceLocation b = ResourceLocation.tryParse(a.getString(i));
            if (b != null) d.asphalt.add(com.cityvehicles.Legacy.block(b));
        }
        ListTag w = t.getList("owed", Tag.TAG_COMPOUND);
        for (int i = 0; i < w.size(); i++) if (w.getCompound(i).hasUUID("who")) d.owed.put(w.getCompound(i).getUUID("who"), new long[]{w.getCompound(i).getLong("pay"), w.getCompound(i).getLong("sum")});
        d.next = Math.max(d.next, t.getInt("next"));
        d.stars = t.getInt("stars");
        d.votes = t.getInt("votes");
        d.trips = t.getInt("trips");
        int[] s = t.getIntArray("sum"), n = t.getIntArray("count");
        for (int i = 0; i < DRIVERS && i < s.length && i < n.length; i++) {
            d.sum[i] = s[i];
            d.count[i] = n[i];
        }
        return d;
    }
}

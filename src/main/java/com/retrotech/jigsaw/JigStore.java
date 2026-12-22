package com.retrotech.jigsaw;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Кто за сколько собрал пазл дня в этом мире; хранятся последние дни. */
public final class JigStore extends SavedData {
    private static final String NAME = "retrotech_jigsaw";
    private static final int KEEP = 4, SHOW = 8;

    public record Time(UUID id, String name, long ms) {}

    private final TreeMap<Long, Map<UUID, Time>> days = new TreeMap<>();

    public static JigStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(JigStore::new, JigStore::load, null), NAME);
    }

    void done(UUID id, String name, long day, long ms) {
        // у игрока может быть другой часовой пояс, но не другая неделя; быстрее четверти минуты 54 кусочка не поставить
        if (Math.abs(day - LocalDate.now().toEpochDay()) > 1 || ms < 15_000 || ms > 360_000_000L) return;
        Map<UUID, Time> m = days.computeIfAbsent(day, d -> new LinkedHashMap<>());
        Time was = m.get(id);
        if (was != null && was.ms <= ms) return;
        m.put(id, new Time(id, name, ms));
        while (days.size() > KEEP) days.pollFirstEntry();
        setDirty();
    }

    List<Time> top(long day) {
        List<Time> l = new ArrayList<>(days.getOrDefault(day, Map.of()).values());
        l.sort((a, b) -> Long.compare(a.ms, b.ms));
        return l.size() > SHOW ? new ArrayList<>(l.subList(0, SHOW)) : l;
    }

    private static JigStore load(CompoundTag tag, HolderLookup.Provider registries) {
        JigStore s = new JigStore();
        for (String k : tag.getAllKeys()) {
            try {
                Map<UUID, Time> m = new LinkedHashMap<>();
                for (Tag t : tag.getList(k, Tag.TAG_COMPOUND)) {
                    CompoundTag c = (CompoundTag) t;
                    m.put(c.getUUID("Id"), new Time(c.getUUID("Id"), c.getString("Name"), c.getLong("Ms")));
                }
                s.days.put(Long.parseLong(k), m);
            } catch (RuntimeException e) {
                // испорченный день пропускаем
            }
        }
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        for (Map.Entry<Long, Map<UUID, Time>> d : days.entrySet()) {
            ListTag l = new ListTag();
            for (Time t : d.getValue().values()) {
                CompoundTag c = new CompoundTag();
                c.putUUID("Id", t.id);
                c.putString("Name", t.name);
                c.putLong("Ms", t.ms);
                l.add(c);
            }
            tag.put(Long.toString(d.getKey()), l);
        }
        return tag;
    }
}

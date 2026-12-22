package com.retrotech.client.jigsaw;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Готовые картинки, разложенные по альбомам. Список — assets/retrotech/jigsaw/pics.txt. */
final class Shelf {
    /** Картинка: n — её номер, по нему — место на листе миниатюр. */
    record Pic(String id, String ru, String en, int n) {
        String key() {
            return "b:" + id;
        }

        String name() {
            return Kit.tr(ru, en);
        }
    }

    record Album(String ru, String en, List<Pic> pics) {
        String name() {
            return Kit.tr(ru, en);
        }
    }

    static final List<Album> ALBUMS = new ArrayList<>();
    static final List<Pic> ALL = new ArrayList<>();
    private static final Map<String, Pic> BY = new HashMap<>();

    static {
        for (String l : JigArt.text("pics.txt")) {
            String[] q = l.split("\\|");
            if (q.length < 3) continue;
            if (l.startsWith("#")) ALBUMS.add(new Album(q[1], q[2], new ArrayList<>()));
            else {
                Pic p = new Pic(q[0], q[1], q[2], ALL.size());
                ALL.add(p);
                BY.put(p.key(), p);
                ALBUMS.get(ALBUMS.size() - 1).pics.add(p);
            }
        }
    }

    static Pic get(String key) {
        return BY.get(key);
    }

    /** Пазл дня: одна картинка и одна нарезка на всех; соседние дни не повторяются. */
    static Pic daily(long day) {
        int n = ALL.size();
        return ALL.get((int) Math.floorMod(day * 13 + day / n * 5, (long) n));
    }

    static final int DAY_SIZE = 2;

    private Shelf() {}
}

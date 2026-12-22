package com.retrotech.client.english;

import com.retrotech.client.os.gen.EnglishArt;
import java.util.Map;

/** Наряды Мурра: даются за пройденные темы или покупаются за рыбок. */
final class Looks {
    private static final Map<String, Object[]> ALL = new java.util.LinkedHashMap<>();

    static {
        String[] s = {"bow|Бабочка|0", "cup|Чашка чая|60", "umbrella|Зонтик|60", "hat|Шляпа|80", "map|Карта туриста|80", "paper|Свежая газета|80", "book|Любимая книга|100", "bag|Сумка|100", "suitcase|Чемодан|120", "chef|Колпак повара|120",
                "paint|Берет и кисть|140", "camera|Фотоаппарат|140", "party|Колпачок|150", "guitar|Гитара|160", "gamepad|Геймпад|160", "headset|Наушники|160", "film|Хлопушка|180", "doctor|Доктор|180", "tie|Галстук и очки|180", "helmet|Каска|180",
                "cap|Шапка учёного|200", "pick|Алмазная кирка|220", "megaphone|Рупор|220", "coin|Монета|240", "heart|Сердце|240", "lab|Колба|260", "brain|Идея!|280", "robot|Робот|300", "space|Скафандр|350", "crown|Корона|500"};
        for (String q : s) {
            String[] a = q.split("\\|");
            ALL.put(a[0], new Object[] {a[1], Integer.parseInt(a[2])});
        }
    }

    static java.util.List<String> ids() {
        return new java.util.ArrayList<>(ALL.keySet());
    }

    static String name(String id) {
        return (String) ALL.get(id)[0];
    }

    static int price(String id) {
        return (Integer) ALL.get(id)[1];
    }

    static int index(String id) {
        for (int i = 0; i < EnglishArt.LOOK_IDS.length; i++) if (EnglishArt.LOOK_IDS[i].equals(id)) return i;
        return 0;
    }

    /** Что надето: выбранный наряд или, если выбрано «по теме», — наряд темы. */
    static String worn(Course.Unit u) {
        String s = Progress.get("wear");
        return s.isEmpty() ? u.look : s;
    }

    private Looks() {}
}

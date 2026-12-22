package com.retrotech.client.english;

import java.util.ArrayDeque;
import java.util.function.IntSupplier;

/** Награды: за каждую — рыбки, новые показываются всплывающей карточкой. */
final class Awards {
    record Award(String id, String name, String text, int goal, int fish, String[] icon, int color, IntSupplier have) {
        boolean done() {
            return Progress.num("aw." + id, 0) > 0;
        }
    }

    static final Award[] ALL = {
            new Award("first", "Первый шаг", "Пройди первый урок", 1, 20, Glyphs.FLAG, 0xFF34C759, Progress::lessonsDone),
            new Award("unit1", "Глава закрыта", "Пройди тему целиком", 1, 30, Glyphs.BOOK, 0xFF0A7AFF, Progress::unitsDone),
            new Award("unit8", "Книжный кот", "Пройди 8 тем", 8, 100, Glyphs.BOOK, 0xFF9F5FD6, Progress::unitsDone),
            new Award("unit32", "Полиглот", "Пройди 32 темы", 32, 300, Glyphs.BOOK, 0xFFF0559E, Progress::unitsDone),
            new Award("unit96", "Свобода!", "Пройди все 96 тем", 96, 1000, Glyphs.CAP, 0xFFFFB400, Progress::unitsDone),
            new Award("w50", "Словарик", "Выучи 50 слов", 50, 30, Glyphs.LIST, 0xFF1FB8A6, () -> Progress.known),
            new Award("w300", "Богатая речь", "Выучи 300 слов", 300, 100, Glyphs.LIST, 0xFF4A9CF0, () -> Progress.known),
            new Award("w1000", "Тысяча слов", "Выучи 1000 слов", 1000, 300, Glyphs.LIST, 0xFFFF7A5C, () -> Progress.known),
            new Award("w2500", "Знаток слов", "Выучи 2500 слов", 2500, 800, Glyphs.LIST, 0xFFFFB400, () -> Progress.known),
            new Award("s3", "Клубок катится", "3 дня подряд", 3, 30, Glyphs.BOLT, 0xFFFF7A5C, () -> (int) Progress.num("best", 0)),
            new Award("s7", "Неделя подряд", "7 дней подряд", 7, 70, Glyphs.BOLT, 0xFFFF5F57, () -> (int) Progress.num("best", 0)),
            new Award("s30", "Железная лапа", "30 дней подряд", 30, 400, Glyphs.BOLT, 0xFFD8445C, () -> (int) Progress.num("best", 0)),
            new Award("perfect", "Без ошибок", "10 уроков на три звезды", 10, 80, Glyphs.STAR, 0xFFFFC23A, Awards::perfect),
            new Award("exam", "Экзамен сдан", "Сдай экзамен любого уровня", 1, 100, Glyphs.CUP, 0xFFF29A1F, Awards::exams),
            new Award("catch", "Ловкие лапы", "Поймай 25 слов за игру", 25, 50, Glyphs.GAME, 0xFF5CC45A, () -> (int) Progress.num("top.catch", 0)),
            new Award("blitz", "Молния", "20 верных ответов в «Блице»", 20, 50, Glyphs.GAME, 0xFF9F5FD6, () -> (int) Progress.num("top.blitz", 0)),
            new Award("looks", "Модник", "Собери 10 нарядов", 10, 60, Glyphs.CAT, 0xFFF0559E, () -> Progress.looks().size()),
    };

    static final ArrayDeque<Award> FRESH = new ArrayDeque<>();

    private static int perfect() {
        int n = 0;
        for (Course.Unit u : Course.get().units) for (int i = 0; i < Progress.LESSONS; i++) if (Progress.stars(u, i) == 3) n++;
        return n;
    }

    private static int exams() {
        int n = 0;
        for (int i = 0; i < 6; i++) if (Progress.exam(i)) n++;
        return n;
    }

    static int count() {
        int n = 0;
        for (Award a : ALL) if (a.done()) n++;
        return n;
    }

    static void check() {
        for (Award a : ALL) {
            if (a.done() || a.have.getAsInt() < a.goal) continue;
            Progress.put("aw." + a.id, 1);
            Progress.put("fish", Progress.fish() + a.fish);
            FRESH.add(a);
        }
    }

    private Awards() {}
}

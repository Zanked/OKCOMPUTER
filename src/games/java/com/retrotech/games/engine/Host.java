package com.retrotech.games.engine;

import java.util.List;

/** Что игре нужно от компьютера: тексты, звук, таблица рекордов на диске, настройки. */
public interface Host {
    record Score(String name, int coins, int shift) {}

    /** Текст по ключу (без приставки аддона) с подстановкой %s. */
    String tr(String key, Object... args);

    /** Русские подписи на машинах уже нарисованы; для остальных языков поверх кладутся английские. */
    boolean russian();

    void sound(Snd s, float volume, float pitch);

    /** Музыка: какую сейчас играть (null — тишина). Вызывается каждый кадр. */
    void music(Track t);

    /** Рекорды, записанные на диске, лучшие — первые. */
    List<Score> records();

    /** Смена окончена: записать результат на диск (место в таблице решит сервер). */
    void submit(int coins, int shift);

    String player();

    boolean flag(String name, boolean def);

    void flag(String name, boolean def, boolean value);

    enum Snd { CLICK, KEY, NOPE, PRESS, PUFF, CREAM, DROP, DING, WRONG, YUM, BOX, WHOOSH, COIN, BELT, ENGINE, HORN, TICK, STAR, FANFARE, LOSE, PAPER, SHUFFLE, GOLD, MEOW, ANGRY,
        LID, SHUT, GIGGLE, YELP, BELL, SIP, SWITCH, POP }

    enum Track { TITLE, PLAY, RUSH }
}

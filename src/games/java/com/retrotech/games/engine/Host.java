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

    /** Число, которое игра помнит между запусками (рыбки, покупки, лучшие заезды). */
    int number(String name, int def);

    void number(String name, int def, int value);

    /** Есть ли связь с сервером: игра с друзьями возможна. */
    default boolean online() {
        return false;
    }

    /** Сообщение этой игры серверу. */
    default void send(byte[] msg) {}

    /** Следующее сообщение от сервера или null. */
    default byte[] receive() {
        return null;
    }

    enum Snd { CLICK, KEY, NOPE, PRESS, PUFF, CREAM, DROP, DING, WRONG, YUM, BOX, WHOOSH, COIN, BELT, ENGINE, HORN, TICK, STAR, FANFARE, LOSE, PAPER, SHUFFLE, GOLD, MEOW, ANGRY,
        LID, SHUT, GIGGLE, YELP, BELL, SIP, SWITCH, POP,
        JUMP, LAND, SLIDE, CRASH, FISH, POWER, TURBO, PORTAL, BUBBLE, SERVE, NEAR, COUNT, GO,
        FUSE, BOOM, KICK, TOSS, BONK, THUD, OVEN, OUT, EMOTE }

    enum Track { TITLE, PLAY, RUSH, NEON, SPACE, SEA, SNOW }
}

package com.retrotech.apps;

import java.util.List;
import java.util.UUID;
import net.minecraft.world.item.ItemStack;

/**
 * Что банк, почта и погода передают между сервером и клиентом. Общий код (без клиентских классов);
 * запись и чтение — в {@link AppsNet}.
 */
public final class AppData {
    public static final UUID SYSTEM = new UUID(0, 0);

    // ================================================================== банк
    /** Виды операций. */
    public static final int DEPOSIT = 0, WITHDRAW = 1, SEND = 2, RECEIVE = 3, INTEREST = 4, SHOP = 5, TO_SAVINGS = 6, FROM_SAVINGS = 7, SALE = 8;
    /** Стадии перевода: отправлен, в пути, зачислен, возвращён. */
    public static final int ST_SENT = 0, ST_PENDING = 1, ST_DONE = 2, ST_RETURNED = 3;
    public static final int MAX_NOTE = 60;
    /** Процент копилки в игровой день и потолок начисления за день. */
    public static final int INTEREST_PCT = 2, INTEREST_CAP = 8;

    /** Потолок процентов за день и с какой суммы они идут: в изумрудах или, с модом на деньги, в центах ($25 и $10). */
    public static long interestCap() { return com.retrotech.money.Dollars.on() ? 2500 : INTEREST_CAP; }
    public static long interestFrom() { return com.retrotech.money.Dollars.on() ? 1000 : 10; }

    /** Операция: day/tod — игровой день и время суток (тики), когда случилась. */
    public record Txn(long id, int kind, long amount, long balance, UUID other, String otherName, String note, long day, int tod, int stage) {}

    /** Счёт игрока. card — номер карты (последние 4 цифры), since — день открытия, earned — проценты за всё время. */
    public record Bank(long balance, long savings, long earned, int card, long since, long day, List<Txn> txns) {
        public static final Bank EMPTY = new Bank(0, 0, 0, 0, 0, 0, List.of());
    }

    /** Действия с банком (клиент → сервер). */
    public static final int B_SYNC = 0, B_DEPOSIT = 1, B_WITHDRAW = 2, B_SEND = 3, B_TO_SAVINGS = 4, B_FROM_SAVINGS = 5;
    /** Ответ на действие в банке. */
    public static final int OK = 0, POOR = 1, NO_ITEMS = 2, FAR = 3, NO_PLAYER = 4, LIMIT = 5, SELF = 6;

    // ================================================================== почта
    /** Ящики. */
    public static final int INBOX = 0, SENT = 1, TRASH = 2;
    /** Действия с письмом (клиент → сервер); 0 — просто обновить. */
    public static final int M_SYNC = 0, M_READ = 1, M_STAR = 2, M_TRASH = 3, M_RESTORE = 4, M_DELETE = 5, M_CLAIM = 6, M_EMPTY_TRASH = 7;
    public static final int MAX_SUBJECT = 80, MAX_BODY = 1000, MAX_TO = 8, MAX_ITEMS = 3;

    /**
     * Письмо глазами игрока: box — где лежит у него, mine — отправил он сам. Если from == SYSTEM, тема и текст —
     * ключи перевода. items — вложения (только у писем одному получателю), claimed — уже забраны.
     */
    public record Letter(long id, UUID from, String fromName, List<String> to, String subject, String body, long time, long day,
                         int tod, long replyTo, int box, boolean mine, boolean read, boolean starred, List<ItemStack> items, boolean claimed) {
        public boolean system() {
            return SYSTEM.equals(from);
        }

        /** Тема и текст — ключи перевода: письма системы и аддонов (у них старшая половина номера отправителя — ноль). */
        public boolean keyed() {
            return from.getMostSignificantBits() == 0;
        }
    }

    // ================================================================== погода
    /**
     * Таймеры погоды сервера (в тиках): clear — сколько ещё точно ясно (после /weather clear), rain/thunder — через
     * сколько переключится дождь/гроза. cycle — меняется ли погода вообще (правило doWeatherCycle).
     */
    public record Sky(boolean raining, boolean thundering, int clear, int rain, int thunder, boolean cycle, long dayTime) {}

    private AppData() {}
}

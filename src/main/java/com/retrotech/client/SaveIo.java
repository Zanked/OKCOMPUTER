package com.retrotech.client;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Запись файлов ОС и телефона в фоне, по одному и по порядку. Раньше диск ждал поток игры — кадр замирал на каждой
 * записи (во время видео — раз в несколько секунд). Пишем во временный файл и подменяем: при сбое старый файл цел.
 */
public final class SaveIo {
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "RetroTech-save");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY + 1);
        return t;
    });

    static {
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(SaveIo::drain, "RetroTech-save-exit"));   // выход из игры — дописать
        } catch (IllegalStateException ignored) {
            // игра уже закрывается
        }
    }

    /** Записать готовый текст. Путь вычисляется до вызова — смена мира его уже не изменит. */
    public static void write(Path file, String text) {
        write(file, () -> text);
    }

    /** text считается в фоне: отдавайте снимок данных, который игра больше не меняет. */
    public static void write(Path file, Supplier<String> text) {
        try {
            POOL.execute(() -> save(file, text));
        } catch (RuntimeException e) {
            save(file, text);
        }
    }

    /** Сделать что-то с файлами в том же потоке, после всех начатых записей. */
    static void run(Runnable r) {
        try {
            POOL.execute(r);
        } catch (RuntimeException e) {
            r.run();
        }
    }

    private static void save(Path file, Supplier<String> text) {
        if (Account.held(file)) return;                      // свежая версия файла как раз едет из мира
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, text.get(), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (Exception e) {                          // файл занят или диск так не умеет — обычной заменой
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            Account.wrote(file);
        } catch (Exception e) {
            System.err.println("[RetroTech] save failed: " + file.getFileName() + ": " + e);
        }
    }

    /** Дождаться, пока всё запишется (смена мира, выход). */
    public static void drain() {
        try {
            POOL.submit(() -> {}).get(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
            // диск не отвечает — не вешаем игру
        }
    }

    private SaveIo() {}
}

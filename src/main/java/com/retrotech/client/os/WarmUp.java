package com.retrotech.client.os;

import com.retrotech.RetroTech;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;

/**
 * Прогрев ОС, чтобы приложения открывались без рывка. Первое открытие заставляло игру прямо в кадре загрузить сотни
 * классов, связать обработчики и подгрузить картинки — кадр растягивался на десятки миллисекунд. Теперь классы
 * загружаются в фоне ещё в меню, а на экране «Загрузка местности», где рывков не видно, каждое приложение один раз
 * рисуется в невидимый слой. Делается один раз за запуск игры.
 */
public final class WarmUp {
    /** Сколько времени кадра экрана загрузки можно занять. */
    private static final long SLICE = 100_000_000L;
    private static boolean loading;
    private static Deque<Consumer<GuiGraphics>> steps;
    private static GlLayer layer;

    /** Каждый тик клиента: в первый раз запускает фоновую загрузку классов. */
    public static void tick() {
        if (loading) return;
        loading = true;
        Thread t = new Thread(WarmUp::classes, "RetroTech-warmup");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static void classes() {
        try {
            ClassLoader loader = WarmUp.class.getClassLoader();
            var file = net.neoforged.fml.ModList.get().getModFileById(RetroTech.MODID).getFile();
            for (var c : file.getScanResult().getClasses()) {
                String n = c.clazz().getClassName();
                if (!n.startsWith("com.retrotech.client.") && !n.startsWith("com.retrotech.chat.")) continue;
                try {
                    // без инициализации: статические поля должны заполняться в потоке игры; список методов заставляет JVM проверить класс
                    Class.forName(n, false, loader).getDeclaredMethods();
                } catch (Throwable ignored) {
                    // необязательная библиотека не установлена — класс загрузится, когда понадобится
                }
            }
        } catch (Throwable e) {
            System.err.println("[RetroTech] warm-up skipped: " + e);
        }
    }

    /** Каждый кадр, до мира: пока на экране «Загрузка местности», понемногу рисуем приложения в невидимый слой. */
    public static void frame() {
        if (steps != null && steps.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (!(mc.screen instanceof ReceivingLevelScreen) || mc.level == null || mc.player == null || mc.getConnection() == null) return;
        long until = System.nanoTime() + SLICE;
        try {
            if (steps == null) {
                steps = new ArrayDeque<>();
                steps.addAll(OsScreen.warmSteps());
                steps.addAll(com.retrotech.client.phone.PhoneScreen.warmSteps());
                steps.add(g -> EmojiArt.big(g, 0, 0, 0, 1));
                layer = new GlLayer(OsDraw.W, OsDraw.H);
            }
        } catch (Throwable e) {
            System.err.println("[RetroTech] warm-up failed: " + e);
            steps = new ArrayDeque<>();
            return;
        }
        while (!steps.isEmpty() && System.nanoTime() < until) draw(steps.poll());
    }

    private static void draw(Consumer<GuiGraphics> step) {
        GuiGraphics g = layer.begin();
        try {
            Theme.update();
            Glass.update(0);
            g.drawManaged(() -> step.accept(g));
        } catch (Throwable e) {
            System.err.println("[RetroTech] warm-up step failed: " + e);
        } finally {
            OsDraw.fade = 1;
            OsDraw.untint();
            OsDraw.winR = 3;
            Anim.scope = 0;
            layer.end(g);
        }
    }

    private WarmUp() {}
}

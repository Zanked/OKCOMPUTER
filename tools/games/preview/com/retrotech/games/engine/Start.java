package com.retrotech.games.engine;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Запуск игры как в Minecraft: модель читается и игра репетирует в стороне, кадры идут по часам. Печатает самые долгие
 * кадры первых секунд (без видеокарты); упавшая репетиция — ошибка. Каждую игру лучше мерить своим запуском Java:
 * run.sh engine.Start [cakes|lids|granny|courier|bombers|race|tower|pinball] [0 — без репетиции]
 */
public final class Start {
    private interface Maker {
        Shell make(Model m, Host h, long seed);
    }

    private static final class Empty implements Stage {
        @Override
        public void begin(Cam cam) {}

        @Override
        public void part(int id, float[] m, int color, boolean blend) {}

        @Override
        public void quad(float[] p, Spr s, int color) {}

        @Override
        public void spark(float x, float y, float w, float h, float depth, Spr s, int color) {}

        @Override
        public void end() {}

        @Override
        public void glyph(int u, int v, int uw, int vh, float x, float y, float w, float h, int color) {}
    }

    private record Slow(double ms, double at, String what) {}

    private static Maker maker(String id) {
        return switch (id) {
            case "cakes" -> com.retrotech.games.cakes.Game::new;
            case "lids" -> com.retrotech.games.lids.Game::new;
            case "granny" -> com.retrotech.games.granny.Game::new;
            case "courier" -> com.retrotech.games.courier.Game::new;
            case "bombers" -> com.retrotech.games.bombers.Game::new;
            case "race" -> com.retrotech.games.race.Game::new;
            case "tower" -> com.retrotech.games.tower.Game::new;
            case "pinball" -> com.retrotech.games.pinball.Game::new;
            default -> throw new IllegalArgumentException(id);
        };
    }

    private static double ms(long from) {
        return (System.nanoTime() - from) / 1e6;
    }

    private static void start(String res, String id, boolean dry) throws Exception {
        FakeHost host = new FakeHost(new File(res + "/lang"), id, true);
        Maker maker = maker(id);
        Stage st = new Empty();                                  // настоящая сцена загружена раньше репетиции — как GlStage
        String.format(java.util.Locale.ROOT, "%.3f", 1.0);       // журнал FakeHost: в Minecraft его нет
        long begin = System.nanoTime();
        CompletableFuture<Model> reading = CompletableFuture.supplyAsync(() -> {
            try (FileInputStream in = new FileInputStream(res + "/" + id + "/" + id + ".bin")) {
                Model m = Model.read(in);
                if (dry) Rehearsal.play(h -> maker.make(m, h, 7), 12);
                return m;
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        while (!reading.isDone()) Thread.sleep(2);
        double dark = ms(begin);
        List<Slow> all = new ArrayList<>();
        long t = System.nanoTime();
        Shell g = maker.make(reading.join(), host, 7);
        all.add(new Slow(ms(t), 0, "запуск"));
        begin = System.nanoTime();
        double mx = 240, my = 200;
        for (int i = 0; i < 60 * 12; i++) {
            t = System.nanoTime();
            String what = String.valueOf(g.screen());
            if (i == 180) g.click(mx = 240, my = 248);                                        // «Играть»
            if (i == 260) g.click(mx = id.equals("race") ? 420 : id.equals("tower") || id.equals("pinball") ? 370 : 390, my = id.equals("tower") || id.equals("pinball") ? 266 : 288);
            if (i == 340) g.keyDown('E');
            if (i == 341) g.keyUp('E');
            g.frame(st, mx, my, 1 / 60F);
            all.add(new Slow(ms(t), (t - begin) / 1e9, what));
            long rest = 16_666_000L - (System.nanoTime() - t);
            if (rest > 0) Thread.sleep(rest / 1_000_000L);
        }
        all.sort((a, b) -> Double.compare(b.ms, a.ms));
        StringBuilder o = new StringBuilder(id + ": тёмный экран " + Math.round(dark) + " мс, самые долгие кадры");
        for (int i = 0; i < 5; i++) o.append(String.format("  %.1f мс (%.2f с, %s)", all.get(i).ms, all.get(i).at, all.get(i).what));
        System.out.println(o);
    }

    public static void main(String[] a) throws Exception {
        String[] all = {"cakes", "lids", "granny", "courier", "bombers", "race", "tower", "pinball"};
        boolean dry = a.length < 3 || !a[2].equals("0");
        for (String id : a.length > 1 ? new String[] {a[1]} : all) start(a[0], id, dry);
        System.exit(0);
    }
}

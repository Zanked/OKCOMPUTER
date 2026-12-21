package com.retrotech.games.engine;

import static com.retrotech.games.engine.Ui.*;

/** Плашка в правом верхнем углу: монеты (число догоняет настоящее) и три сердечка. */
public final class Purse {
    public static final int MAX = 3;
    private float coins, coinPop, heartPop;
    private int hearts = MAX;

    public void reset(int c, int h) {
        coins = c;
        hearts = h;
        coinPop = heartPop = 0;
    }

    /** Монета звякнула. */
    public void coin() {
        coinPop = 1;
    }

    /** Сердечко раскололось; осталось left. */
    public void heart(int left) {
        hearts = left;
        heartPop = 1;
    }

    public void update(float dt, int now) {
        coins += (now - coins) * Math.min(1, dt * 9);
        if (Math.abs(now - coins) < 0.6F) coins = now;
        coinPop = Math.max(0, coinPop - dt * 2.4F);
        heartPop = Math.max(0, heartPop - dt * 1.3F);
    }

    /** y — верх плашки; withHearts — рисовать ли сердечки. Возвращает левый край. */
    public int draw(Ui ui, int y, boolean withHearts) {
        String c = Integer.toString(Math.round(coins));
        int cw = width(c, true), rw = 16 + cw + (withHearts ? 9 + 39 : 7), rx = Cam.W - 6 - rw;
        ui.plate(rx, y, rw, 22);
        ui.sprite(Art.COIN[(int) (coinPop * 11) % 4], rx + 5, y + 5 - Math.round(3 * (float) Math.sin(coinPop * Math.PI)));
        ui.text(c, rx + 16, y + 7, mix(GOLD, WHITE, coinPop), SHADE, true);
        if (withHearts) for (int i = 0; i < MAX; i++) {
            int hx = rx + rw - 41 + i * 13;
            boolean on = i < hearts;
            if (i == hearts && heartPop > 0.35F) {                 // сердечко раскололось
                float k = (1 - heartPop) * 9;
                ui.sprite(Art.HEART_OFF, hx, y + 7);
                ui.sprite(Art.HEART_L, hx - k * 0.6F, y + 7 + k * k * 0.35F);
                ui.sprite(Art.HEART_R, hx + k * 0.6F, y + 7 + k * k * 0.35F);
            } else ui.sprite(on ? Art.HEART : Art.HEART_OFF, hx, on && hearts == 1 && ui.time * 2.2F % 1 < 0.25F ? y + 6 : y + 7);
        }
        return rx;
    }
}

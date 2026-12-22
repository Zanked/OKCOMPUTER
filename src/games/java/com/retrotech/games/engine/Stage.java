package com.retrotech.games.engine;

/** На чём рисует игра: в Minecraft — видеокарта, в проверках — программный растеризатор. Экран 480x320. */
public interface Stage {
    /** Начать 3D-кадр; дальше {@link #part}, {@link #quad}, {@link #spark} и в конце {@link #end}. */
    void begin(Cam cam);

    /** Деталь модели: матрица 4x4 столбцами, множитель цвета 0xAARRGGBB; blend — её полупрозрачная половина. */
    void part(int id, float[] m, int color, boolean blend);

    /** Для следующих деталей: доля тумана (0 — нет) и гнуть ли их вместе с миром. Работает, если у камеры есть {@link Air}. */
    default void air(float fog, boolean bend) {}

    /** Картинка на плоскости в мире: 4 угла (лево-верх, право-верх, право-низ, лево-низ). Светится сама. */
    void quad(float[] p, Spr s, int color);

    /** Картинка лицом к камере, пиксель в пиксель: x, y — место на экране, depth — расстояние (прячется за предметами). */
    void spark(float x, float y, float w, float h, float depth, Spr s, int color);

    /** 3D готово: дальше плоский интерфейс поверх. */
    void end();

    /** Кусок картинки интерфейса (u, v, uw, vh) в прямоугольник экрана. */
    void glyph(int u, int v, int uw, int vh, float x, float y, float w, float h, int color);

    default void sprite(Spr s, float x, float y, float w, float h, int color) {
        glyph(s.u(), s.v(), s.w(), s.h(), x, y, w, h, color);
    }
}

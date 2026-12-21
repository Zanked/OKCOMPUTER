package com.retrotech.games.engine;

/** Детали одного кадра. Каждая рисуется дважды: сперва непрозрачная часть, потом полупрозрачная. Память не выделяет. */
public final class Parts {
    private final Model md;
    private final int[] ids, tint;
    private final Mat[] mats;
    private int n;

    public Parts(Model md, int max) {
        this.md = md;
        ids = new int[max];
        tint = new int[max];
        mats = new Mat[max];
        for (int i = 0; i < max; i++) mats[i] = new Mat();
    }

    public void clear() {
        n = 0;
    }

    /** Добавить деталь; вернётся её матрица — пока в начале координат. color — множитель цвета. */
    public Mat put(int id, int color) {
        ids[n] = id;
        tint[n] = color;
        return mats[n++].id();
    }

    public Mat put(int id) {
        return put(id, 0xFFFFFFFF);
    }

    /** Сдвинуть туда, где деталь стоит в сцене. */
    public Mat home(Mat m, int id) {
        return m.move(md.pivot[id * 3], md.pivot[id * 3 + 1], md.pivot[id * 3 + 2]);
    }

    public Mat home(int id) {
        return home(put(id), id);
    }

    public Mat home(int id, int color) {
        return home(put(id, color), id);
    }

    public void draw(Stage st, boolean blend) {
        for (int i = 0; i < n; i++) st.part(ids[i], mats[i].m, tint[i], blend);
    }
}

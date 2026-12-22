package com.retrotech.games.race;

import com.retrotech.games.engine.Air;
import com.retrotech.games.engine.Cam;
import com.retrotech.games.engine.Host;
import com.retrotech.games.engine.Mat;
import com.retrotech.games.engine.Model;
import com.retrotech.games.engine.Stage;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Местность трассы: куски земли, полотна и ограждений. Деревья, дома и прочее в файле лежат по одному разу, а карта говорит,
 * где их поставить; при загрузке они складываются прямо в куски земли, поэтому лес рисуется теми же несколькими вызовами.
 * Каждый кадр рисуются только куски, которые видит камера.
 */
final class Scenery {
    private static final int GRID = 16;
    final int course;
    final Model model;
    final String sheet;
    final Air air = new Air();
    final float far;
    /** Каким светом залита трасса: множитель цвета для картов. */
    final float r, g, b;
    private final int[] ids;
    private final float[] cx, cy, cz, rad;
    final int sky;
    private final Mat still = new Mat().id();
    private final float[] order;
    private final int[] seen;

    /** Прочитать и собрать; занимает десятки миллисекунд — вызывать в стороне от кадра. */
    static Scenery load(Host host, int course) {
        String id = Course.IDS[course];
        try (InputStream mesh = host.open("race/" + id + ".bin"); InputStream map = host.open("race/" + id + ".map")) {
            return new Scenery(course, Model.read(mesh), new DataInputStream(new ByteArrayInputStream(map.readAllBytes())), host.russian());
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static final class Block {
        String name;
        float[] lo = {1e9F, 1e9F, 1e9F}, hi = {-1e9F, -1e9F, -1e9F};
        final List<float[]> solid = new ArrayList<>(), clear = new ArrayList<>();

        void add(float[] v, boolean blend) {
            if (v.length == 0) return;
            (blend ? clear : solid).add(v);
            for (int i = 0; i < v.length; i += Model.FLOATS) for (int k = 0; k < 3; k++) {
                lo[k] = Math.min(lo[k], v[i + k]);
                hi[k] = Math.max(hi[k], v[i + k]);
            }
        }

        static float[] join(List<float[]> l) {
            int n = 0;
            for (float[] f : l) n += f.length;
            float[] o = new float[n];
            n = 0;
            for (float[] f : l) {
                System.arraycopy(f, 0, o, n, f.length);
                n += f.length;
            }
            return o;
        }
    }

    private Scenery(int course, Model raw, DataInputStream in, boolean russian) throws IOException {
        this.course = course;
        sheet = "race/" + Course.IDS[course];
        if (in.readInt() != 0x52544731) throw new IOException("not a map");
        air.color = 0xFF000000 | in.readInt();
        air.near = in.readFloat();
        air.far = in.readFloat();
        air.max = in.readFloat();
        far = in.readFloat();
        r = in.readFloat();
        g = in.readFloat();
        b = in.readFloat();
        air.bendY = in.readFloat();
        List<Block> blocks = new ArrayList<>();
        Map<Long, Block> lands = new HashMap<>();
        for (int n = in.readInt(); n > 0; n--) {
            Block k = new Block();
            k.name = in.readUTF();
            float[] lo = {in.readFloat(), in.readFloat(), in.readFloat()}, hi = {in.readFloat(), in.readFloat(), in.readFloat()};
            int id = raw.id(k.name);
            k.add(raw.part(id, false), false);
            k.add(raw.part(id, true), true);
            if (k.name.startsWith("rail_")) {                        // ограждение — в ту же землю, на которой стоит
                Block to = lands.get(cell((lo[0] + hi[0]) / 2, (lo[2] + hi[2]) / 2));
                if (to != null) {
                    to.add(raw.part(id, false), false);
                    to.add(raw.part(id, true), true);
                    continue;
                }
            }
            blocks.add(k);
            if (k.name.startsWith("land_")) lands.put(cell((lo[0] + hi[0]) / 2, (lo[2] + hi[2]) / 2), k);
        }
        int[] props = new int[in.readInt()];
        float[][][] shape = new float[props.length][2][];
        for (int i = 0; i < props.length; i++) {
            String name = in.readUTF();
            if (!russian && raw.names().contains(name + "_en")) name += "_en";                  // вывески на своём языке
            props[i] = raw.id(name);
            shape[i][0] = raw.part(props[i], false);
            shape[i][1] = raw.part(props[i], true);
        }
        for (int n = in.readInt(); n > 0; n--) {
            int p = in.readInt();
            float x = in.readFloat(), y = in.readFloat(), z = in.readFloat(), yaw = in.readFloat(), k = in.readFloat();
            Block to = lands.get(cell(x, z));
            if (to == null || y > 14) {                              // над морем и в небе земли нет — отдельный кусок
                to = new Block();
                to.name = "free_" + n;
                blocks.add(to);
            }
            for (int q = 0; q < 2; q++) to.add(moved(shape[p][q], x, y, z, yaw, k), q == 1);
        }
        List<String> names = new ArrayList<>();
        List<float[]> solid = new ArrayList<>(), clear = new ArrayList<>();
        int n = blocks.size();
        ids = new int[n];
        cx = new float[n];
        cy = new float[n];
        cz = new float[n];
        rad = new float[n];
        order = new float[n];
        seen = new int[n];
        for (int i = 0; i < n; i++) {
            Block k = blocks.get(i);
            names.add(k.name);
            solid.add(Block.join(k.solid));
            clear.add(Block.join(k.clear));
            ids[i] = Stage.LAND + i;
            cx[i] = (k.lo[0] + k.hi[0]) / 2;
            cy[i] = (k.lo[1] + k.hi[1]) / 2;
            cz[i] = (k.lo[2] + k.hi[2]) / 2;
            float dx = k.hi[0] - k.lo[0], dy = k.hi[1] - k.lo[1], dz = k.hi[2] - k.lo[2];
            rad[i] = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) / 2;
        }
        for (String s : raw.names()) if (!s.startsWith("prop_") && !names.contains(s)) {        // небо, море, препятствия
            names.add(s);
            solid.add(raw.part(raw.id(s), false));
            clear.add(raw.part(raw.id(s), true));
        }
        model = new Model(names, solid, clear);
        sky = id("sky");
    }

    private static long cell(float x, float z) {
        return (long) Math.floor(x / GRID) << 32 ^ (long) Math.floor(z / GRID) & 0xFFFFFFFFL;
    }

    private static float[] moved(float[] v, float x, float y, float z, float yaw, float k) {
        float[] o = v.clone();
        float c = (float) Math.cos(yaw) * k, s = (float) Math.sin(yaw) * k;
        for (int i = 0; i < o.length; i += Model.FLOATS) {
            float a = v[i], b = v[i + 2];
            o[i] = x + a * c + b * s;
            o[i + 1] = y + v[i + 1] * k;
            o[i + 2] = z + b * c - a * s;
        }
        return o;
    }

    /** Номер детали местности по имени. */
    int id(String name) {
        return Stage.LAND + model.id(name);
    }

    boolean has(String name) {
        return model.names().contains(name);
    }

    int drawn;

    /** Непрозрачные части: небо и всё, что видно, — от ближнего к дальнему, чтобы видеокарта не красила лишнего. */
    void solid(Stage st, Cam cam) {
        st.air(0, false);
        Mat m = still.id().move(cam.x, cam.y, cam.z).scale(far * 0.92F);
        st.part(sky, m.m, 0xFFFFFFFF, false);
        still.id();
        st.air(1, true);
        drawn = 0;
        for (int i = 0; i < ids.length; i++) {
            if (!cam.sees(cx[i], cy[i], cz[i], rad[i])) continue;
            float dx = cx[i] - cam.x, dz = cz[i] - cam.z, d = (float) Math.sqrt(dx * dx + dz * dz) - rad[i];
            int j = drawn++;
            while (j > 0 && order[j - 1] > d) {
                order[j] = order[j - 1];
                seen[j] = seen[j - 1];
                j--;
            }
            order[j] = d;
            seen[j] = i;
        }
        for (int i = 0; i < drawn; i++) st.part(ids[seen[i]], still.m, 0xFFFFFFFF, false);
    }

    /** Полупрозрачные части — после всего непрозрачного, от дальних к ближним. */
    void clear(Stage st) {
        for (int i = drawn - 1; i >= 0; i--) if (model.count[seen[i] * 2 + 1] > 0) st.part(ids[seen[i]], still.m, 0xFFFFFFFF, true);
    }
}

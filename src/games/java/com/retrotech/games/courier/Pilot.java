package com.retrotech.games.courier;

import com.retrotech.games.courier.Rules.Kind;
import com.retrotech.games.courier.Rules.Thing;
import java.util.List;

/** Котик, который ездит сам: на заставке и в проверках. Смотрит вперёд на несколько рядов и выбирает самую спокойную дорожку. */
final class Pilot {
    private static final int ROWS = 7;
    private final double[] rowD = new double[ROWS];
    private final float[][] cost = new float[ROWS][3];
    private final float[] best = new float[3], nextBest = new float[3];
    private float hold;
    private int n;
    /** Заезжать ли к заказчикам или только выжить. */
    boolean greedy = true;

    void drive(Rules r, float dt) {
        hold -= dt;
        if (r.over() || r.falling || r.turbo > 0) return;
        int want = plan(r);
        if (want != r.lane && hold <= 0 && open(r, r.lane + Integer.signum(want - r.lane))) {
            r.steer(Integer.signum(want - r.lane));
            hold = 0.18F;
        }
        act(r);
    }

    /** Рядом на той дорожке не едет ли фургон (или мы на его высоте). */
    private static boolean open(Rules r, int l) {
        float x = Rules.laneX(l);
        for (Thing t : r.things) {
            if (t.hit || Math.abs(t.x - x) > 1.15F) continue;
            double a = t.d - r.way, b = a + Math.max(t.len, 0.4F);
            if (b < -0.4 || a > r.speed * 0.17F + 0.5F) continue;
            if (t.kind == Kind.GAP || t.kind == Kind.LONG && r.y > Rules.TOP - 0.4F) continue;
            if (t.kind == Kind.RAMP && a > 0) continue;
            return false;
        }
        return true;
    }

    private int plan(Rules r) {
        n = 0;
        for (int i = 0; i < ROWS; i++) {
            rowD[i] = 1e9;
            cost[i][0] = cost[i][1] = cost[i][2] = 0;
        }
        List<Thing> ts = r.things;
        for (int i = 0; i < ts.size(); i++) {                   // ряды по порядку
            Thing t = ts.get(i);
            double d = t.kind == Kind.CAR ? t.meet : t.d;
            if (t.hit || d + Math.max(0.5F, t.len) < r.way - 0.3 || d > r.way + 75 || t.kind == Kind.RAMP || t.kind == Kind.LONG && d < r.way) continue;
            int at = row(d);
            if (at < 0) continue;
            for (int l = 0; l < 3; l++) {
                float off = Math.abs(Rules.laneX(l) - (t.kind == Kind.SIDE ? Rules.sideX(t, 0) : t.x));
                if (off > 1.3F) continue;
                cost[at][l] += switch (t.kind) {
                    case LOW, SIDE -> 3;
                    case HIGH -> 2.5F;
                    case GAP -> 4;
                    case LONG -> onRoof(r, t) ? 0.5F : 900;
                    default -> 900;
                };
            }
        }
        if (greedy) for (Rules.Client c : r.clients) {           // заказчики — тоже ряд: на его дорожку очень хочется
            int at = c.state == 0 && c.d > r.way && c.d < r.way + 60 ? row(c.d) : -1;
            if (at >= 0) for (int l = 0; l < 3; l++) if (l != c.lane) cost[at][l] += 40;
        }
        for (int i = 0; i < ts.size(); i++) {                   // фургон закрывает дорожку на всю свою длину
            Thing t = ts.get(i);
            if (t.kind != Kind.LONG || t.d > r.way && onRoof(r, t)) continue;
            for (int k = 0; k < n; k++) if (rowD[k] > t.d + 1.6 && rowD[k] < t.d + t.len + 3) cost[k][t.lane] += 900;
        }
        best[0] = best[1] = best[2] = 0;
        for (int i = n - 1; i >= 0; i--) {
            double room = i == 0 ? rowD[0] - r.way : rowD[i] - rowD[i - 1];
            int reach = (int) Math.max(0, Math.min(2, room / Math.max(1, r.speed * 0.24F)));
            for (int l = 0; l < 3; l++) {
                float m = 1e9F;
                for (int k = 0; k < 3; k++) if (Math.abs(k - l) <= (i == 0 ? 9 : reach)) m = Math.min(m, cost[i][k] + best[k] + 0.6F * Math.abs(k - l));
                nextBest[l] = m;
            }
            if (i == 0) {                                       // с этой дорожки — куда?
                int to = r.lane;
                float m = 1e9F;
                for (int k = 0; k < 3; k++) {
                    if (Math.abs(k - r.lane) > Math.max(1, reach) || Math.abs(k - r.lane) > reach && cost[0][r.lane] < 100) continue;
                    float c = cost[0][k] + best[k] + 0.6F * Math.abs(k - r.lane);
                    if (c < m - 0.01F) {
                        m = c;
                        to = k;
                    }
                }
                return to;
            }
            System.arraycopy(nextBest, 0, best, 0, 3);
        }
        int to = r.lane;
        for (int k = 0; k < 3; k++) if (best[k] + 0.6F * Math.abs(k - r.lane) < best[to] + 0.6F * Math.abs(to - r.lane)) to = k;
        return to;
    }

    /** Номер ряда на расстоянии d (новый, если рядом такого нет); −1 — слишком далеко. */
    private int row(double d) {
        int at = 0;
        while (at < n && rowD[at] < d - 1.6) at++;
        if (at < n && rowD[at] <= d + 1.6) return at;
        if (at >= ROWS) return -1;
        for (int k = Math.min(n, ROWS - 1); k > at; k--) {
            rowD[k] = rowD[k - 1];
            System.arraycopy(cost[k - 1], 0, cost[k], 0, 3);
        }
        rowD[at] = d;
        cost[at][0] = cost[at][1] = cost[at][2] = 0;
        n = Math.min(ROWS, n + 1);
        return at;
    }

    /** На фургон заезжают по скату, а едущий уже наверху остаётся на крыше. */
    private static boolean onRoof(Rules r, Thing t) {
        if (r.y > Rules.TOP - 0.5F && Math.abs(r.x - t.x) < 1.2F) return true;
        for (Thing q : r.things) if (q.kind == Kind.RAMP && q.lane == t.lane && Math.abs(q.d + Rules.RAMP - t.d) < 30 && q.d < t.d && r.way < q.d + 0.6) return true;
        for (Thing q : r.things) if (q.kind == Kind.RAMP && q.lane == t.lane && r.way >= q.d && r.way < q.d + Rules.RAMP && r.lane == t.lane) return true;
        return false;
    }

    private void act(Rules r) {
        float x = Rules.laneX(r.lane), fly = Rules.airtime(r.world);
        boolean roof = r.y > Rules.TOP - 0.4F;
        for (Thing t : r.things) {
            if (t.hit) continue;
            double rest = (t.kind == Kind.CAR ? t.meet : t.d) - r.way;
            float tx = t.kind == Kind.SIDE ? Rules.sideX(t, 0) : t.x;
            if (Math.abs(tx - x) > 1.3F) continue;
            float s = (float) (rest / Math.max(4, r.speed));
            if (roof) {
                if (t.kind == Kind.LONG && r.ground && rest < 0 && rest + t.len > 0 && rest + t.len < r.speed * 0.09F + 0.3F && another(r, t)) r.jump();
                continue;
            }
            switch (t.kind) {
                case LOW, SIDE -> {
                    float lead = fly * 0.5F - 0.25F * (t.kind == Kind.SIDE ? 1.6F : 0.6F) / r.speed;
                    if (r.ground && s > 0 && s < Math.min(lead, 0.42F)) r.jump();
                }
                case GAP -> {
                    if (r.ground && rest > -0.3 && rest < r.speed * 0.10F + 0.4F) r.jump();
                }
                case HIGH -> {
                    if (s > -0.05F && s < 0.16F && r.slide < 0.25F) r.slide();
                }
                default -> {}
            }
        }
    }

    private static boolean another(Rules r, Thing t) {
        for (Thing q : r.things) if (q != t && q.kind == Kind.LONG && Math.abs(q.x - t.x) < 0.5F && q.d > t.d + t.len && q.d < t.d + t.len + 7) return true;
        return false;
    }
}

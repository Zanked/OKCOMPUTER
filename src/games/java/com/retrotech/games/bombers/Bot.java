package com.retrotech.games.bombers;

import static com.retrotech.games.bombers.Arena.*;

import com.retrotech.games.bombers.Arena.*;

/**
 * Бот. Строит карту опасности — когда и где будет гореть, с учётом цепочек, лент, печек и падающих блоков, — ищет путь во
 * времени и никогда не ставит бомбу, не проверив, что успеет уйти. Умный ещё и запирает соперников, кидает бомбы через
 * стены и ждёт, пока погаснет. Ум: 0 — новичок, 1 — обычный, 2 — хитрый.
 */
final class Bot {
    /** Время делится на отрезки по 4 шага; смотрим на 4 секунды вперёд. CARE — с каким запасом бот строит планы. */
    private static final int SLOT = 4, FAR = 62, CARE = 14;
    private static final long ALL = (1L << FAR) - 1;
    private final Arena a;
    private final Cat me;
    private final int wit;
    /** По клеткам: в какие отрезки времени там смертельно. */
    private final long[] danger = new long[N], trial = new long[N], other = new long[N];
    private final float[] note = new float[N], gain = new float[N];
    private final boolean[] box = new boolean[N];
    private final long[] reach = new long[N];
    private final int[] when = new int[N], mine = new int[N];
    /** Маршрут до цели, с конца: из какой клетки, в какую и в какой отрезок времени выходить. */
    private final long[] way = new long[N];
    private final int[] legFrom = new int[FAR], legTo = new int[FAR], legAt = new int[FAR];
    private int legs, sideTo, sideGo;
    private final int[] fuse = new int[40], cellOf = new int[40], rangeOf = new int[40], late = new int[40], shift = new int[40];
    private final Bomb[] ref = new Bomb[40];
    private final boolean[] megaOf = new boolean[40], done = new boolean[40];
    private final int[] steps = new int[N], queue = new int[N];
    private int think, dir, goal = -1, wait, panic, lastBomb = -999, planned, begin;
    private boolean press, grab;

    Bot(Arena a, Cat me, int wit) {
        this.a = a;
        this.me = me;
        this.wit = wit;
    }

    Arena arena() {
        return a;
    }

    int think() {
        int emote = me.streak >= 2 && a.rnd(400) == 0 ? IN_EMOTE * (1 + a.rnd(4)) : 0;
        if (me.respawn > 0 || !me.here) return 0;
        if (me.ghost) return ghost();
        press = grab = false;
        if (--think <= 0 || threat()) {
            think = wit == 0 ? 20 + a.rnd(16) : wit == 1 ? 11 + a.rnd(8) : 6 + a.rnd(4);
            plan();
        } else drive();
        int k = dir;
        if (me.dizzy > 0 && k > 0) k = wit == 0 && a.rnd(3) == 0 ? k : k == 1 ? 2 : k == 2 ? 1 : k == 3 ? 4 : 3;     // лапы путаются — жмёт наоборот
        return k | (press ? IN_BOMB : 0) | (grab ? IN_GRAB : 0) | emote;
    }

    /** Рядом стало опасно — думать сразу, не дожидаясь очереди. */
    private boolean threat() {
        if (wit == 0) return false;
        int n = 0;
        for (int i = 0; i < a.bombs.size(); i++) {
            Bomb b = a.bombs.get(i);
            n = n * 7 + b.id + (b.state == HELD ? 1000 : b.state == FLY ? 2000 : b.cell() * 5000);
        }
        n = n * 31 + (a.ovenT == OVEN_WARN ? 7 : 0) + (a.ovenT > 0 && a.ovenT < OVEN_WARN ? 1 : 0);
        boolean t = n != panic;
        panic = n;
        return t;
    }

    // ------------------------------------------------------------------ карта опасности
    private static long span(int t0, int t1) {
        int s0 = Math.max(0, t0 / SLOT), s1 = Math.min(FAR - 1, t1 / SLOT);
        return s1 < s0 ? 0 : (ALL >>> (FAR - 1 - s1)) & (ALL << s0);
    }

    /** Заполнить d: что и когда сгорит. extra — бомба, которую только собираемся поставить (клетка, радиус, через сколько рванёт). */
    void fear(long[] d, int extra, int range, int fuseT, boolean mega, int care) {
        int n = 0;
        for (int i = 0; i < N; i++) {
            d[i] = a.flame[i] > 5 ? span(0, a.flame[i] - 5 + (care > 0 ? 3 : 0)) : 0;
            box[i] = a.tile[i] == CRATE;
        }
        for (int i = 0; i < a.bombs.size() && n < 37; i++) {
            Bomb b = a.bombs.get(i);
            if (b.state == HELD) continue;
            if (wit == 0 && b.owner != me.seat && b.fuse > FUSE - 45) continue;      // новичок замечает чужую бомбу не сразу
            boolean go = b.state == SLIDE || b.state == SIT && a.belt[b.cell()] > 0 && b.inside == 0;
            for (int k = go ? -4 : 0; k <= 4; k += 8) {          // катится: на границе клеток — бояться обеих
                fuse[n] = b.state == FLY ? Math.max(45, b.fuse) + b.life - b.t : b.fuse;
                late[n] = b.state == FLY ? b.life - b.t : 0;
                cellOf[n] = b.state == FLY ? wrap(b.tx, b.ty) : b.cell();
                ref[n] = go ? b : null;
                shift[n] = k < 0 && blocked(b) ? -9999 : k;      // на пути стоит котик: может и не поехать
                rangeOf[n] = b.mega ? b.range + 3 : b.range;
                megaOf[n] = b.mega;
                done[n++] = false;
                if (!go) break;
            }
        }
        if (extra >= 0) {
            fuse[n] = fuseT;
            cellOf[n] = extra;
            ref[n] = null;
            late[n] = 0;
            rangeOf[n] = mega ? range + 3 : range;
            megaOf[n] = mega;
            done[n++] = false;
        }
        for (int k = 0; k < n; k++) {                            // по порядку взрывов: ранние открывают ящики и поджигают остальные
            int m = -1;
            for (int i = 0; i < n; i++) if (!done[i] && (m < 0 || fuse[i] < fuse[m])) m = i;
            done[m] = true;
            for (int i = 0; i < n; i++) if (ref[i] != null && (i == m || !done[i])) cellOf[i] = drift(ref[i], fuse[m] + shift[i]);
            int c = cellOf[m], x = c % W, y = c / W, t0 = fuse[m] - 1 - care, t1 = fuse[m] + FLAME - 5;
            long bits = span(t0, t1);
            d[c] |= bits;
            for (int q = 1; q <= 4; q++) for (int i = 1; i <= rangeOf[m]; i++) {
                int nx = x + DX[q] * i, ny = y + DY[q] * i;
                if (!in(nx, ny)) break;
                int z = at(nx, ny);
                if (a.tile[z] == PILLAR || a.tile[z] == BLOCK) break;
                d[z] |= bits;
                for (int j = 0; j < n; j++) if (!done[j] && cellOf[j] == z && fuse[m] >= late[j]) fuse[j] = Math.min(fuse[j], fuse[m] + 4);
                if (box[z]) {
                    box[z] = false;
                    if (!megaOf[m]) break;
                }
            }
        }
        if (a.ovenRow >= 0 && a.ovenT > -5) {
            long bits = span(Math.max(0, a.ovenT - 1 - care), Math.max(0, a.ovenT) + FLAME);
            for (int x = 0; x < W && a.tile[at(x, a.ovenRow)] != CRATE; x++) d[at(x, a.ovenRow)] |= bits;
            for (int x = W - 1; x >= 0 && a.tile[at(x, a.ovenRow)] != CRATE; x--) d[at(x, a.ovenRow)] |= bits;
        }
        if (a.tick > SHRINK - 400) for (int i = 0; i < N; i++) {
            int t = a.fallsIn(i);
            if (t < FAR * SLOT) d[i] |= span(Math.max(0, t - 8), FAR * SLOT);
        }
        for (int i = 0; i < a.bugs.size(); i++) crowd(d, a.bugs.get(i));
    }

    /** Куда враг может доползти: чем ближе клетка, тем раньше там опасно. */
    private void crowd(long[] d, Bug b) {
        int n = 0, start = b.cell(), step = (int) (HZ / b.pace(a.wave)), far = b.kind == 4 ? 3 : wit == 0 ? 1 : wit == 1 ? 2 : 3;
        java.util.Arrays.fill(steps, -1);
        steps[start] = 0;
        queue[n++] = start;
        for (int h = 0; h < n; h++) {
            int c = queue[h], k = steps[c];
            d[c] |= span(Math.max(0, k * step - 24), k * step + (k == 0 ? 30 : 34));
            if (k >= far) continue;
            for (int q = 1; q <= 4; q++) {
                int x = c % W + DX[q], y = c / W + DY[q];
                if (!a.way(b, x, y) || steps[at(x, y)] >= 0) continue;
                steps[at(x, y)] = k + 1;
                queue[n++] = at(x, y);
            }
        }
    }

    private boolean blocked(Bomb b) {
        int c = b.cell(), d = b.state == SLIDE ? b.dir : a.belt[c], x = c % W + DX[d], y = c / W + DY[d];
        for (Cat o : a.cats) if (o.here && o.alive && o.respawn == 0 && Math.round(o.x) == x && Math.round(o.y) == y) return true;
        return false;
    }

    /** Где окажется катящаяся бомба через t шагов. */
    private int drift(Bomb b, int t) {
        int x = clampX(Math.round(b.x)), y = clampY(Math.round(b.y)), d = b.state == SLIDE ? b.dir : a.belt[at(x, y)];
        float v = b.state == SLIDE ? b.speed : 2F / HZ;
        boolean fast = v > 0.05F;
        float left = t * v + (b.state == SLIDE ? (b.x - x) * DX[d] + (b.y - y) * DY[d] : 0);
        for (int i = 0; i < 14 && left >= 0.5F; i++) {
            int nx = x + DX[d], ny = y + DY[d];
            if (a.solid(nx, ny)) break;
            Bomb o = a.bombAt(at(nx, ny));
            if (o != null && o != b) break;
            x = nx;
            y = ny;
            left -= fast ? 1 : 1 + v;
            if (!fast && (d = a.belt[at(x, y)]) == 0) break;
        }
        return at(x, y);
    }

    // ------------------------------------------------------------------ путь во времени
    private boolean free(int c, Cat who, int extra) {
        if (a.tile[c] != FLOOR || c == extra) return false;
        Bomb b = a.bombAt(c);
        return b == null || (b.inside >> who.seat & 1) == 1;
    }

    /**
     * Куда можно дойти, не обжёгшись. reach[c] — в какие моменты там можно быть; when — первый такой момент (−1 — никак),
     * first — первый шаг пути. Возвращает, сколько клеток безопасны до конца (count — считать все) или есть ли хоть одна.
     */
    int flood(long[] d, Cat who, int start, int t0, int extra, boolean paths) {
        int hop = -1, hopGo = 0;
        for (int i = 0; i < N; i++) {
            reach[i] = 0;
            when[i] = -1;
        }
        int s = pace(who), safe = 0, in = (int) (0.5F / (who.speed() * SLOT)), out = Math.min(s - 1, in + 1);
        float off = who == me && t0 > 0 ? 0 : Math.abs(who.x - Math.round(who.x)) + Math.abs(who.y - Math.round(who.y));
        int late = Math.min(5, (int) Math.ceil(off / (who.speed() * SLOT) - 0.2F)) + (who.stun + SLOT - 1) / SLOT;      // сперва выйти на середину клетки
        if (off > 0.02F && who.stun == 0) {                      // уже шагнул в сторону соседней клетки — туда ближе
            float v = who.speed() * SLOT, ox = who.x - start % W, oy = who.y - start / W;
            int q = Math.abs(ox) > Math.abs(oy) ? ox < 0 ? 3 : 4 : oy < 0 ? 1 : 2, nx = start % W + DX[q], ny = start / W + DY[q];
            if (in(nx, ny) && free(at(nx, ny), who, extra)) {
                int z = at(nx, ny), go = Math.max(1, (int) Math.ceil((1 - off) / v - 0.05F)), step = (int) (Math.max(0, 0.5F - off) / v);
                if ((d[start] & (1L << step + 1) - 1) == 0 && (d[z] & ((1L << go - step + 1) - 1) << step) == 0) {
                    reach[z] = 1L << go;
                    when[z] = go;
                    hop = z;
                    hopGo = go;
                }
            }
        }
        for (int i = 1; i <= late && t0 < FAR - 1 && (d[start] >>> t0 + 1 & 1) == 0; i++) t0++;
        if (paths) begin = t0;
        reach[start] |= 1L << t0;
        when[start] = t0;
        for (int t = t0; t < FAR; t++) {
            long bit = 1L << t;
            for (int c = 0; c < N; c++) {
                if ((reach[c] & bit) == 0) continue;
                if (t + 1 < FAR && (d[c] & bit << 1) == 0) reach[c] |= bit << 1;       // подождать
                if (t + s >= FAR) continue;
                int x = c % W, y = c / W;
                for (int q = 1; q <= 4; q++) {
                    int nx = x + DX[q], ny = y + DY[q];
                    if (!in(nx, ny)) continue;
                    int z = at(nx, ny);
                    if (!free(z, who, extra)) continue;
                    long go = bit << s;
                    if ((reach[z] & go) != 0) continue;
                    long leave = ((1L << out + 1) - 1) << t, come = ((1L << s - in + 1) - 1) << t + in;
                    if ((d[c] & leave) != 0 || (d[z] & come) != 0) continue;
                    reach[z] |= go;
                    if (when[z] < 0 || when[z] > t + s) when[z] = t + s;
                }
            }
        }
        for (int c = 0; c < N; c++) if (when[c] >= 0 && calm(d, c, when[c])) safe++;
        if (paths) {
            for (int c = 0; c < N; c++) {
                mine[c] = when[c];
                way[c] = reach[c];
            }
            sideTo = hop;
            sideGo = hopGo;
        }
        return safe;
    }

    /** Восстановить маршрут до цели: идём от неё назад во времени по тем же правилам, по каким шли вперёд. */
    private void route(int start) {
        legs = 0;
        int c = goal, t = mine[goal], s = pace(me), in = (int) (0.5F / (me.speed() * SLOT)), out = Math.min(s - 1, in + 1);
        while (t > 0 && !(c == start && t <= begin)) {
            if (c == sideTo && t == sideGo && (way[c] >>> t - 1 & 1) == 0) {
                leg(start, c, 0);
                return;
            }
            boolean came = (way[c] >>> t - 1 & 1) != 0 && t - 1 >= (c == start ? begin : 0);      // лучше постоять, чем бродить
            if (came) {
                t--;
                continue;
            }
            for (int q = 1; q <= 4 && t >= s && !came; q++) {
                int px = c % W + DX[q], py = c / W + DY[q];
                if (!in(px, py)) continue;
                int p = at(px, py), t0 = t - s;
                if ((way[p] >>> t0 & 1) == 0) continue;
                long leave = ((1L << out + 1) - 1) << t0, come = ((1L << s - in + 1) - 1) << t0 + in;
                if ((danger[p] & leave) != 0 || (danger[c] & come) != 0) continue;
                leg(p, c, t0);
                c = p;
                t = t0;
                came = true;
            }
            if (!came) return;                                   // не должно случаться
        }
    }

    private void leg(int from, int to, int at) {
        if (legs >= legTo.length) return;
        legFrom[legs] = from;
        legTo[legs] = to;
        legAt[legs++] = at;
    }

    /** Отрезков времени на одну клетку, с запасом. */
    private static int pace(Cat c) {
        return Math.max(2, (int) Math.ceil(1 / (c.speed() * SLOT) - 0.05F));
    }

    /** С этого момента в клетке уже ничего не случится. */
    private static boolean calm(long[] d, int c, int t) {
        return (d[c] >>> t) == 0;
    }

    // ------------------------------------------------------------------ решение
    private void plan() {
        int here = me.cell();
        planned = a.tick;
        fear(danger, -1, 0, 0, false, wit == 0 ? 2 : CARE);
        if (wit == 0 && a.rnd(100) < 7) {                        // новичок иногда зевает
            dir = a.rnd(5);
            return;
        }
        if (flood(danger, me, here, 0, -1, true) == 0) {         // с запасом не выходит — считать впритык
            fear(danger, -1, 0, 0, false, 0);
            flood(danger, me, here, 0, -1, true);
        }
        Bomb held = a.holds(me);
        if (held != null) {
            aim(held);
            return;
        }
        boolean hot = !calm(danger, here, 0);
        if (!hot && placeable() && a.canPlace(me) && worth(here, 0) >= want() && escape(here, 0)) {
            press = true;
            lastBomb = a.tick;
            goal = -1;
            dir = 0;
            think = 1;
            return;
        }
        if (!hot && wit == 2 && trick()) return;
        int best = -1;
        float top = -1e9F;
        for (int c = 0; c < N; c++) {
            note[c] = -1e9F;
            gain[c] = 0;
            if (mine[c] < 0) continue;
            boolean ok = calm(danger, c, mine[c]);
            float v = -mine[c] * (wit == 2 && !hot ? 0.04F : 0.095F);
            if (!ok) v -= hot ? 40 : 1000;                       // лучше совсем безопасное место, но если такого нет — где дольше проживём
            if (!ok && hot) v += Long.numberOfTrailingZeros((danger[c] | 1L << FAR) >>> mine[c]) * 0.35F;
            if (!hot || ok) {
                float k = hot ? 0.4F : wit == 2 ? 16F / (16 + mine[c]) : 1;
                v += lure(c) * k;
                gain[c] *= k;
            }
            if (c == goal) v += hot ? 1.8F : 0.6F;               // не метаться
            note[c] = v;
            if (v > top) {
                top = v;
                best = c;
            }
        }
        for (int i = 0, traps = 0; i < 12 && best >= 0 && note[best] > -30; i++) {
            if (gain[best] > 0) {                                // шли бы туда ради бомбы — а уйти от неё успеем?
                if (escape(best, mine[best])) gain[best] = 0;
                else {
                    note[best] -= gain[best];
                    gain[best] = 0;
                    best = peak();
                    continue;
                }
            }
            if (wit < 2 || traps == 4 || !corner(best)) break;
            note[best] -= 5;                                     // там нас могут запереть — поискать другое место
            traps++;
            best = peak();
        }
        goal = best;
        if (goal >= 0) route(here);
        drive();
    }

    private int peak() {
        int best = -1;
        for (int c = 0; c < N; c++) if (note[c] > -1e8F && (best < 0 || note[c] > note[best])) best = c;
        return best;
    }

    /** Если соперник поставит бомбу там, где стоит, — останется ли нам выход из клетки c? */
    private boolean corner(int c) {
        for (Cat o : a.cats) {
            if (!foe(o) || o.placed >= o.bombs || Math.abs(o.x - c % W) + Math.abs(o.y - c / W) > 5.5F) continue;
            int z = o.cell();
            if (a.bombAt(z) != null || z == c) continue;
            fear(other, z, o.range, FUSE + mine[c] * SLOT, o.mega > 0, 4);
            if (flood(other, me, c, mine[c], z, false) == 0) return true;
        }
        return false;
    }

    private float want() {
        return a.mode == Mode.PAINT ? 1.6F : wit == 0 ? 0.8F : 1.0F;
    }

    private boolean placeable() {
        return a.tick > 40 && (wit < 2 ? a.tick - lastBomb > (wit == 0 ? 120 : 45) : true) && (me.dizzy == 0 || wit == 0);
    }

    /** Чем клетка манит: бонус, хорошее место для бомбы, соперник поблизости. */
    private float lure(int c) {
        float v = 0;
        int t = mine[c];
        if (a.item[c] > 0) v += prize(Item.values()[a.item[c] - 1]);
        if (placeable() && me.placed < me.bombs) {
            float w = worth(c, t);
            if (w >= want()) v += gain[c] = 1.4F + 0.8F * Math.min(a.mode == Mode.PAINT ? 9 : 5, w);
        }
        int near = 99;
        for (Cat o : a.cats) if (foe(o)) near = Math.min(near, Math.abs(Math.round(o.x) - c % W) + Math.abs(Math.round(o.y) - c / W));
        for (int i = 0; i < a.bugs.size(); i++) near = Math.min(near, Math.max(2, Math.abs(Math.round(a.bugs.get(i).x) - c % W) + Math.abs(Math.round(a.bugs.get(i).y) - c / W)));
        if (near < 99) v += (wit == 0 ? 0.05F : 0.16F) * -near;
        int exits = 0;                                           // в тупике стоять плохо
        for (int q = 1; q <= 4; q++) if (in(c % W + DX[q], c / W + DY[q]) && free(at(c % W + DX[q], c / W + DY[q]), me, -1)) exits++;
        if (wit > 0) v += 0.12F * Math.min(3, exits);
        if (a.tick > SHRINK - 420 && (a.mode == Mode.BATTLE || a.mode == Mode.TEAMS)) v -= 0.35F * (Math.abs(c % W - W / 2) + Math.abs(c / W - H / 2));
        return v;
    }

    private float prize(Item i) {
        return switch (i) {
            case BOMB -> me.bombs < 5 ? 4 : 1;
            case FIRE -> me.range < 6 ? 4 : 1;
            case SPEED -> me.skates < 4 ? 4 : 1;
            case SHIELD -> me.shield ? 0.5F : 5;
            case KICK -> me.kick ? 0.2F : 3;
            case MEGA -> 3;
            case FISH -> a.mode == Mode.FISH ? 6.5F : 1.5F;
            case CATNIP -> 3.5F;
        };
    }

    private boolean foe(Cat o) {
        return o != me && o.here && o.alive && !o.ghost && o.respawn == 0 && o.team != me.team && a.mode != Mode.RAID;
    }

    /** Чего стоит бомба в клетке c, поставленная через t отрезков. */
    private float worth(int c, int t) {
        if (a.tele[c] >= 0 || a.bombAt(c) != null) return 0;
        boolean mega = me.mega > 0;
        int x = c % W, y = c / W, r = mega ? me.range + 3 : me.range;
        float v = 0;
        int fresh = a.mode == Mode.PAINT && a.paint[c] != me.seat + 1 ? 1 : 0;
        for (int q = 1; q <= 4; q++) for (int i = 1; i <= r; i++) {
            int nx = x + DX[q] * i, ny = y + DY[q] * i;
            if (!in(nx, ny)) break;
            int z = at(nx, ny), k = a.tile[z];
            if (k == PILLAR || k == BLOCK) break;
            if (a.mode == Mode.PAINT && a.paint[z] != me.seat + 1) fresh++;
            if (k == CRATE) {
                if (danger[z] == 0) v += 1;                      // его ещё никто не взрывает
                if (!mega) break;
            } else if (a.item[z] > 0 && a.item[z] != Item.FISH.ordinal() + 1) v -= 0.8F;
        }
        if (a.mode == Mode.PAINT) v = v * 0.4F + fresh * 0.42F;
        for (Cat o : a.cats) if (foe(o)) {
            float dx = Math.abs(o.x - x), dy = Math.abs(o.y - y);
            boolean line = dx < 0.6F && dy <= r || dy < 0.6F && dx <= r;
            if (wit == 2 && t < 8 && dx + dy <= 5) v += trap(o, c, t, mega);
            if (!line || !clear(c, at(Math.round(o.x), Math.round(o.y)))) continue;
            v += 1.1F;
            if (wit > 0 && t < 12 && o.stun + o.dizzy > 40) v += 2;
        }
        for (int i = 0; i < a.bugs.size(); i++) {
            Bug b = a.bugs.get(i);
            float dx = Math.abs(b.x - x), dy = Math.abs(b.y - y);
            if (dx + dy < r + 2 && (dx < 1.2F || dy < 1.2F) && dx + dy > 0.8F) v += b.kind == 4 ? 2 : 1.3F;
        }
        return v;
    }

    /** Между клетками на одной линии нет стен. */
    private boolean clear(int p, int q) {
        int x = p % W, y = p / W, sx = Integer.signum(q % W - x), sy = Integer.signum(q / W - y);
        if (sx != 0 && sy != 0) return false;
        for (int i = 0; i < W && at(x, y) != q; i++) {
            x += sx;
            y += sy;
            if (!in(x, y) || a.tile[at(x, y)] != FLOOR) return false;
        }
        return true;
    }

    /** Сколько добавляет к ценности то, что соперник окажется заперт. */
    private float trap(Cat o, int c, int t, boolean mega) {
        fear(other, c, me.range, FUSE + t * SLOT, mega, 0);
        int left = flood(other, o, o.cell(), 0, c, false);
        return left == 0 ? 9 : left <= 2 ? 3 : left <= 5 ? 1 : 0;
    }

    /** Поставил бы бомбу здесь — успел бы уйти? */
    private boolean escape(int c, int t) {
        fear(trial, c, me.range, FUSE + t * SLOT, me.mega > 0, CARE);
        if (flood(trial, me, c, t, -1, false) == 0) return false;
        if (wit == 2) for (Cat o : a.cats) {                     // а если сосед заткнёт выход своей бомбой?
            if (!foe(o) || o.placed >= o.bombs || Math.abs(o.x - c % W) + Math.abs(o.y - c / W) > 6 || o.cell() == c) continue;
            if (flood(trial, me, c, t, o.cell(), false) == 0) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ броски
    /** Хитрость: стоя на своей бомбе или рядом с ней — перекинуть её сопернику за стену. */
    private boolean trick() {
        if (a.mode == Mode.RAID || a.mode == Mode.PAINT || me.stun > 0) return false;
        int x = Math.round(me.x), y = Math.round(me.y);
        Bomb b = a.bombAt(at(x, y));
        if (b == null) {
            if (!a.canPlace(me) || a.rnd(100) >= 9) return false;
            for (int q = 1; q <= 4; q++) if (target(x, y, q) > 0) {
                if (!escape(at(x, y), 0)) return false;
                press = true;                                    // сначала поставить, следующим ходом — поднять
                lastBomb = a.tick;
                dir = 0;
                think = 3;
                return true;
            }
            return false;
        }
        if (b.owner != me.seat || b.fuse < 60) return false;
        for (int q = 1; q <= 4; q++) if (target(x, y, q) > 0) {
            grab = true;
            dir = 0;
            think = 2;
            return true;
        }
        return false;
    }

    /** Есть ли смысл кидать в эту сторону: рядом с местом падения соперник, а не мы сами. */
    private int target(int x, int y, int q) {
        int c = wrap(x + DX[q] * 3, y + DY[q] * 3);
        for (int i = 0; i < 6 && (a.tile[c] != FLOOR || a.bombAt(c) != null || a.tele[c] >= 0); i++) c = wrap(c % W + DX[q], c / W + DY[q]);
        for (Cat o : a.cats) if (foe(o)) {
            float d = Math.abs(o.x - c % W) + Math.abs(o.y - c / W);
            if (d <= 1.6F) return Math.abs(x - c % W) + Math.abs(y - c / W) > me.range || x != c % W && y != c / W ? 1 : 0;
        }
        return 0;
    }

    private void aim(Bomb b) {
        int x = Math.round(me.x), y = Math.round(me.y);
        for (int q = 1; q <= 4; q++) if (target(x, y, q) > 0 || b.fuse < 50) {
            if (me.dir == q) {
                grab = true;
                dir = 0;
            } else dir = q;                                      // повернуться: на следующем шаге кинет
            think = 1;
            return;
        }
        grab = true;                                             // цель ушла — просто выбросить
        think = 1;
    }

    // ------------------------------------------------------------------ ход к цели
    private void drive() {
        int here = me.cell();
        while (legs > 0 && here == legTo[legs - 1]) {            // этот кусок пути пройден
            legs--;
            int t = a.tick - planned, due = legAt[legs] * SLOT;
            if (t < due && (danger[here] & span(t, due + SLOT * 3)) != 0) think = 0;      // занесло раньше времени — передумать
        }
        if (goal < 0 || legs == 0) {                             // дошёл — выровняться по клетке
            dir = settle(here);
            return;
        }
        int next = legTo[legs - 1], dx = next % W - here % W, dy = next / W - here / W;
        if (Math.abs(dx) + Math.abs(dy) != 1) {                  // сбился с пути (сдуло лентой, сбил телепорт)
            think = 0;
            dir = settle(here);
            return;
        }
        int go = dx > 0 ? 4 : dx < 0 ? 3 : dy > 0 ? 2 : 1;
        float v = me.speed(), px = next % W, py = next / W;      // когда на самом деле переступим в соседнюю клетку
        float side = go > 2 ? Math.abs(me.y - py) : Math.abs(me.x - px), ahead = (go > 2 ? Math.abs(me.x - px) : Math.abs(me.y - py)) - 0.5F;
        int now = a.tick - planned, in = now + (int) ((side + ahead) / v);
        int due = legAt[legs - 1] * SLOT;
        boolean stay = (danger[here] & span(now, Math.max(in, due) + SLOT)) == 0;
        if (stay && (danger[next] & span(in - 1, Math.max(in + (int) (0.5F / v), due + SLOT * 3))) != 0) {      // впереди горит или по плану подождать
            dir = settle(here);
            return;
        }
        dir = go;
    }

    /** Встать на середину клетки. */
    private int settle(int here) {
        float ox = me.x - here % W, oy = me.y - here / W;
        return Math.abs(ox) > 0.12F ? ox > 0 ? 3 : 4 : Math.abs(oy) > 0.12F ? oy > 0 ? 1 : 2 : 0;
    }

    // ------------------------------------------------------------------ за забором
    private int ghost() {
        if (a.mode == Mode.RAID && a.bugs.isEmpty()) return 0;
        float tx = 0, ty = 0, near = 1e9F;
        for (Cat o : a.cats) if (foe(o)) {
            float d = Math.abs(o.x - me.x) + Math.abs(o.y - me.y);
            if (d < near) {
                near = d;
                tx = o.x;
                ty = o.y;
            }
        }
        for (int i = 0; i < a.bugs.size(); i++) {
            Bug b = a.bugs.get(i);
            float d = Math.abs(b.x - me.x) + Math.abs(b.y - me.y);
            if (d < near) {
                near = d;
                tx = b.x;
                ty = b.y;
            }
        }
        if (near > 1e8F) return 0;
        int side = railDir(me.rail);
        boolean hor = side == 1 || side == 2;
        float off = hor ? tx - me.x : ty - me.y;
        if (Math.abs(off) < 0.6F && me.cool == 0 && a.rnd(wit == 0 ? 90 : 30) == 0) return IN_BOMB;
        if (Math.abs(off) < 0.4F) return 0;
        return hor ? off > 0 ? 4 : 3 : off > 0 ? 2 : 1;
    }
}

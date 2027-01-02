package com.soundgarden.motion;

import java.util.ArrayList;
import java.util.List;

/**
 * Руки ударника. Он знает свои удары немного наперёд: заранее переносит палочку, замахивается и приходит ровно в миг удара.
 * Удар, о котором не предупредили (так играет живой игрок), делается сразу с того места, где рука сейчас.
 */
public final class Sticks {
    private static final class Blow {
        int kind, hand;
        float x, y, z;
        long at, seen;
    }

    /** Короткий путь руки: откуда и когда вышла, куда и когда придёт. */
    private static final class Hand {
        final Spring[] tip = {new Spring(), new Spring(), new Spring()};
        final float[] from = new float[3], rest = new float[3], hold = new float[3];
        long left, landed = -100000;
        int kind = -1;
        boolean owed;
        float lift;
        Blow next;
    }

    private final Hand[] hands = {new Hand(), new Hand()};
    private final List<Blow> coming = new ArrayList<>();
    private final float high;
    private long last;
    private int lastHand, lastKind = -1;
    /** Рука в воздухе с палочкой (1 — правая, 2 — левая): всё играет другая. */
    public int busy;

    /** @param high на сколько поднимается палочка на просторном ударе */
    public Sticks(float high) { this.high = high; }

    public void rest(int hand, float x, float y, float z) {
        Hand h = hands[hand];
        h.rest[0] = x;
        h.rest[1] = y;
        h.rest[2] = z;
        if (last == 0) for (int i = 0; i < 3; i++) h.hold[i] = h.tip[i].set(h.rest[i]);
    }

    public float x(int hand) { return hands[hand].tip[0].x; }
    public float y(int hand) { return hands[hand].tip[1].x; }
    public float z(int hand) { return hands[hand].tip[2].x; }

    /** 1 — палочка у самого барабана, 0 — занесена. */
    public float low(int hand) { return Math.max(0, 1 - hands[hand].lift / (high * 0.72F)); }

    /** Какой рукой: обычной для этого барабана, дробь — по очереди, два барабана разом — двумя. */
    private int hand(int kind, int usual, long at, boolean swaps) {
        int h = usual;
        if (swaps && kind == lastKind && at - time(lastHand) < 190) h = 1 - lastHand;
        if (Math.abs(at - time(h)) < 55 && Math.abs(at - time(1 - h)) >= 55) h = 1 - h;
        if (busy == 1 || busy == 2) h = busy == 1 ? 1 : 0;
        lastHand = h;
        lastKind = kind;
        return h;
    }

    /** Когда у руки последний назначенный удар. */
    private long time(int hand) {
        long t = hands[hand].landed;
        for (Blow b : coming) if (b.hand == hand) t = Math.max(t, b.at);
        return t;
    }

    /** Скоро удар. Звать каждый кадр, по порядку. */
    public void soon(int kind, int usual, boolean swaps, float x, float y, float z, long at, long now) {
        for (Blow b : coming) if (b.kind == kind && Math.abs(b.at - at) < 45 && b.seen != now) {
            b.at = at;
            b.seen = now;
            return;
        }
        if (at <= now) return;
        add(kind, hand(kind, usual, at, swaps), x, y, z, at, now);
    }

    private Blow add(int kind, int hand, float x, float y, float z, long at, long now) {
        Blow b = new Blow();
        b.kind = kind;
        b.hand = hand;
        b.x = x;
        b.y = y;
        b.z = z;
        b.at = at;
        b.seen = now;
        coming.add(b);
        return b;
    }

    /** Удар прозвучал. Если его не ждали — рука бьёт немедленно. */
    public void hit(int kind, int usual, boolean swaps, float x, float y, float z, long now) {
        for (Blow b : coming) if (b.kind == kind && b.seen != Long.MAX_VALUE && Math.abs(b.at - now) < 130) return;
        for (Hand h : hands) if (h.owed && h.kind == kind && now - h.landed < 130) {   // уже ударила, звук догнал
            h.owed = false;
            return;
        }
        Blow b = add(kind, hand(kind, usual, now, swaps), x, y, z, now + 26, now);
        b.seen = Long.MAX_VALUE;
    }

    public void step(long now) {
        float dt = last == 0 ? 0 : now - last;
        last = now;
        coming.removeIf(b -> b.seen != Long.MAX_VALUE && now - b.seen > 120 && b.at > now);   // песню перемотали
        if (busy == 1 || busy == 2) for (Blow b : coming) if (b.hand == busy - 1 && b != hands[busy - 1].next) b.hand = 2 - busy;
        for (int k = 0; k < 2; k++) move(hands[k], k, now, dt);
    }

    private void move(Hand h, int k, long now, float dt) {
        if (h.next != null && (now >= h.next.at || !coming.contains(h.next))) {
            if (now >= h.next.at) {
                h.landed = h.next.at;
                h.kind = h.next.kind;
                h.owed = h.next.seen != Long.MAX_VALUE;
                h.hold[0] = h.next.x;
                h.hold[1] = h.next.y;
                h.hold[2] = h.next.z;
            }
            coming.remove(h.next);
            h.next = null;
        }
        coming.removeIf(b -> b.at < now - 60);
        if (h.next == null) {
            for (Blow b : coming) if (b.hand == k && (h.next == null || b.at < h.next.at)) h.next = b;
            if (h.next != null) {
                h.left = now;
                for (int i = 0; i < 3; i++) h.from[i] = now - h.landed < 40 ? h.hold[i] : h.tip[i].x;
            }
        }
        float gx, gy, gz;
        float ahead = Math.min(16, dt);                                    // пружина чуть отстаёт: цель берём вперёд
        if (h.next != null) {
            float d = Math.max(1, h.next.at - h.left), u = Math.max(0, Math.min(1, (now + ahead - h.left) / d)), go = Spring.ease((u - 0.04F) / 0.80F);
            float lift = Math.min(high, d * 0.021F) * (float) Math.sin(Math.PI * Math.pow(u, 1.45));
            h.lift = lift;
            gx = h.from[0] + (h.next.x - h.from[0]) * go;
            gy = h.from[1] + (h.next.y - h.from[1]) * go - lift;
            gz = h.from[2] + (h.next.z - h.from[2]) * go + lift * 0.25F;
        } else {                                                           // отскочила и висит; давно не били — отдыхает
            float since = now - h.landed;
            if (since > 1300) for (int i = 0; i < 3; i++) h.hold[i] += (h.rest[i] - h.hold[i]) * (1 - (float) Math.exp(-dt / 260));
            float up = high * 0.72F * (1 - (float) Math.exp(-Math.max(0, since) / 95F));
            h.lift = up;
            gx = h.hold[0];
            gy = h.hold[1] - up;
            gz = h.hold[2] + up * 0.25F;
        }
        float tau = h.next == null ? 55 : 15;
        h.tip[0].to(gx, dt, tau);
        h.tip[1].to(gy, dt, tau);
        h.tip[2].to(gz, dt, tau);
    }

    /** Насколько близок удар левой или правой, для наклона корпуса: -1..1. */
    public float side() { return Math.max(-1, Math.min(1, (x(0) + x(1)) / 14F)); }
}

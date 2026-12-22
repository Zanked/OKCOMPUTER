package com.retrotech.games.race;

import static com.retrotech.games.race.Race.*;

/** Идущая игра глазами игрока: кто ею управляет и как плавно её показать. Своя — считается сразу, по сети — через сервер. */
abstract class Session {
    Match match;
    /** Место, за которое играет этот игрок (в игре вдвоём — первый). */
    int seat;
    /** Какая доля следующего шага уже прошла: между шагами картинка плавная. */
    float part;
    /** Зажатые кнопки и короткие нажатия каждого места. */
    private final int[] held = new int[SEATS], tap = new int[SEATS];

    /** Где карт на картинке прямо сейчас. */
    static final class Pose {
        float x, y, z, h;
    }

    abstract void advance(float dt);

    /** Человек за этим экраном сидит на этом месте. */
    abstract boolean mine(int seat);

    boolean online() {
        return false;
    }

    /** Карт, каким его показывать: свой в сетевой игре — чуть впереди остальных. */
    Kart kart(int seat) {
        return match.race.karts[seat];
    }

    void pose(int seat, Pose o) {
        blend(kart(seat), part, o);
    }

    static void blend(Kart k, float t, Pose o) {
        o.x = k.x0 + (k.x - k.x0) * t;
        o.y = k.y0 + (k.y - k.y0) * t;
        o.z = k.z0 + (k.z - k.z0) * t;
        o.h = k.h0 + Trig.turn(k.h0, k.h) * t;
    }

    /** Шаг, который сейчас на картинке. */
    float now() {
        return match.race.tick - 1 + part;
    }

    /** Что сейчас зажато. */
    protected final int held(int seat) {
        return held[seat];
    }

    void hold(int seat, int bits) {
        held[seat] = bits & HELD;
        tap[seat] |= bits & HELD;
    }

    void press(int seat, int bits) {
        tap[seat] |= bits;
    }

    /** Ввод места для очередного шага: зажатое плюс то, что успели коротко нажать. */
    protected final byte input(int seat) {
        int i = held[seat] | tap[seat];
        tap[seat] = 0;
        return (byte) i;
    }

    /** Один против компьютера или вдвоём за одной клавиатурой: people — чьи места. */
    static final class Local extends Session {
        private final byte[] in = new byte[SEATS];
        private final int[] people;

        Local(Match.Setup set, int[] people, Race.Events ev) {
            match = new Match(set, ev);
            this.people = people;
            if (people.length > 0) seat = people[0];
        }

        @Override
        void advance(float dt) {
            part += dt * HZ;
            while (part >= 1) {
                part--;
                for (int i : people) in[i] = input(i);
                match.step(in, true);
            }
        }

        @Override
        boolean mine(int s) {
            for (int p : people) if (p == s) return true;
            return false;
        }
    }
}

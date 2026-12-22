package com.retrotech.games.bombers;

import com.retrotech.games.bombers.Arena.Cat;

/** Идущий матч глазами игрока: кто им управляет и как плавно его показать. Свой — считается сразу, по сети — {@link Link}. */
abstract class Session {
    Match match;
    /** Место, за которое играет этот игрок (в игре вдвоём — первый). */
    int seat;
    /** Какая доля следующего шага уже прошла: между шагами картинка плавная. */
    float part;
    /** Зажатое направление и нажатые кнопки каждого места. */
    protected final int[] dir = new int[Arena.SEATS], buttons = new int[Arena.SEATS];

    abstract void advance(float dt);

    /** Человек за этим экраном сидит на этом месте. */
    abstract boolean mine(int seat);

    boolean online() {
        return false;
    }

    private final int[] tap = new int[Arena.SEATS];

    void hold(int seat, int d) {
        dir[seat] = d;
        if (d > 0) tap[seat] = d;
    }

    /** Направление для очередного шага; короткое нажатие между шагами тоже считается. */
    protected final int heading(int seat) {
        int d = dir[seat] > 0 ? dir[seat] : tap[seat];
        tap[seat] = 0;
        return d;
    }

    void press(int seat, int bits) {
        buttons[seat] = bits >= Arena.IN_EMOTE ? buttons[seat] & 31 | bits : buttons[seat] | bits;
    }

    float x(Cat c) {
        return c.px + (c.x - c.px) * part;
    }

    float y(Cat c) {
        return c.py + (c.y - c.py) * part;
    }

    int facing(Cat c) {
        return c.dir;
    }

    boolean moving(Cat c) {
        return c.moving;
    }

    /** Один против компьютера или вдвоём за одной клавиатурой: people — чьи места. */
    static final class Local extends Session {
        private final byte[] in = new byte[Arena.SEATS];
        private final int[] people;

        Local(Match.Setup set, int[] people, Arena.Events ev) {
            match = new Match(set, ev);
            this.people = people;
            if (people.length > 0) seat = people[0];
        }

        @Override
        void advance(float dt) {
            part += dt * Arena.HZ;
            while (part >= 1) {
                part--;
                for (int i : people) {
                    in[i] = (byte) (heading(i) | buttons[i]);
                    buttons[i] = 0;
                }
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

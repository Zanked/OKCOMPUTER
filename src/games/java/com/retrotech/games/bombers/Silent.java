package com.retrotech.games.bombers;

import com.retrotech.games.bombers.Arena.Bomb;
import com.retrotech.games.bombers.Arena.Bug;
import com.retrotech.games.bombers.Arena.Cat;
import com.retrotech.games.bombers.Arena.Item;

/** Слушатель, которому всё равно: сервер и перемотка матча картинок и звуков не показывают. */
class Silent implements Arena.Events {
    static final Silent ALL = new Silent();

    @Override
    public void placed(Bomb b) {}

    @Override
    public void boom(int cell, int owner, boolean mega) {}

    @Override
    public void crate(int cell) {}

    @Override
    public void took(Cat c, Item i, int cell) {}

    @Override
    public void hurt(Cat c, int by, boolean dead) {}

    @Override
    public void kick(Bomb b) {}

    @Override
    public void grab(Cat c) {}

    @Override
    public void toss(Cat c) {}

    @Override
    public void bounce(Bomb b) {}

    @Override
    public void stun(Cat c) {}

    @Override
    public void teleport(Cat c, int from) {}

    @Override
    public void back(Cat c) {}

    @Override
    public void fall(int cell) {}

    @Override
    public void oven(int row, boolean fire) {}

    @Override
    public void bug(Bug b, boolean dead) {}

    @Override
    public void emote(Cat c, int kind) {}

    @Override
    public void hurry() {}

    @Override
    public void over() {}
}

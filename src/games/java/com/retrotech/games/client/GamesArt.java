package com.retrotech.games.client;

import com.retrotech.client.os.Sprite;
import com.retrotech.games.RetroGames;
import net.minecraft.resources.ResourceLocation;

/** Картинки в textures/gui/games.png. Файл создаёт tools/games/gen_games_gui.py — руками не править. */
final class GamesArt {
    static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RetroGames.MODID, "textures/gui/games.png");
    static final int SIZE = 512, DISC_SHELL = 0xF7A9C6;

    private static Sprite s(int u, int v, int w, int h) {
        return new Sprite(u, v, w, h, TEX, SIZE);
    }

    static final Sprite APP = s(0, 258, 28, 28);
    static final Sprite DISC = s(29, 258, 28, 28);
    static final Sprite COVER = s(211, 129, 132, 88);
    static final Sprite HERO = s(0, 0, 420, 128);
    static final Sprite THUMB = s(405, 243, 96, 56);
    static final Sprite SHADE = s(0, 129, 210, 128);
    /** Кадры будущих игр. */
    static final Sprite[] SOON = {s(344, 129, 96, 56), s(344, 186, 96, 56), s(211, 218, 96, 56), s(308, 243, 96, 56)};

    private GamesArt() {}
}

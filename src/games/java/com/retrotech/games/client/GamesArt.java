package com.retrotech.games.client;

import com.retrotech.client.os.Sprite;
import com.retrotech.games.RetroGames;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/** Картинки в textures/gui/games.png. Файл создаёт tools/games/gen_games_gui.py — руками не править. */
final class GamesArt {
    static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RetroGames.MODID, "textures/gui/games.png");
    static final int SIZE = 1024;

    private static Sprite s(int u, int v, int w, int h) {
        return new Sprite(u, v, w, h, TEX, SIZE);
    }

    static final Sprite APP = s(977, 0, 28, 28);
    /** По играм: значок на стол, цветная тень под текст баннера. */
    static final Sprite[] DISC = {s(977, 29, 28, 28), s(977, 58, 28, 28), s(977, 87, 28, 28), s(977, 116, 28, 28), s(977, 145, 28, 28), s(977, 174, 28, 28)};
    static final Sprite[] SHADE = {s(421, 387, 210, 128), s(632, 387, 210, 128), s(0, 516, 210, 128), s(211, 516, 210, 128), s(422, 516, 210, 128), s(633, 516, 210, 128)};
    /** 0 и 1 — «Фабрика» с русскими и с английскими надписями на машинах, дальше — остальные игры. */
    private static final Sprite[] COVER = {s(844, 0, 132, 88), s(844, 89, 132, 88), s(844, 178, 132, 88), s(844, 267, 132, 88), s(844, 356, 132, 88), s(844, 445, 132, 88), s(844, 534, 132, 88)};
    private static final Sprite[] HERO = {s(0, 0, 420, 128), s(421, 0, 420, 128), s(0, 129, 420, 128), s(421, 129, 420, 128), s(0, 258, 420, 128), s(421, 258, 420, 128), s(0, 387, 420, 128)};
    private static final Sprite[] THUMB = {s(844, 623, 96, 56), s(0, 645, 96, 56), s(97, 645, 96, 56), s(194, 645, 96, 56), s(291, 645, 96, 56), s(388, 645, 96, 56), s(485, 645, 96, 56)};

    static boolean russian() {
        return Minecraft.getInstance().getLanguageManager().getSelected().startsWith("ru");
    }

    private static int at(int game) {
        return game > 0 ? game + 1 : russian() ? 0 : 1;
    }

    static Sprite cover(int game) {
        return COVER[at(game)];
    }

    static Sprite hero(int game) {
        return HERO[at(game)];
    }

    static Sprite thumb(int game) {
        return THUMB[at(game)];
    }

    private GamesArt() {}
}

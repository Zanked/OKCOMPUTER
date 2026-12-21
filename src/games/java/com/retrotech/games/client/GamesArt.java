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

    static final Sprite APP = s(730, 347, 28, 28);
    /** Кадры будущих игр. */
    static final Sprite[] SOON = {s(766, 267, 156, 58), s(766, 326, 156, 58)};
    /** По играм: значок на стол, цветная тень под текст баннера. */
    static final Sprite[] DISC = {s(730, 376, 28, 28), s(759, 385, 28, 28), s(788, 385, 28, 28)};
    static final Sprite[] SHADE = {s(0, 258, 210, 128), s(211, 258, 210, 128), s(422, 258, 210, 128)};
    /** 0 и 1 — «Фабрика» с русскими и с английскими надписями на машинах, дальше — остальные игры. */
    private static final Sprite[] COVER = {s(842, 0, 132, 88), s(842, 89, 132, 88), s(842, 178, 132, 88), s(633, 258, 132, 88)};
    private static final Sprite[] HERO = {s(0, 0, 420, 128), s(421, 0, 420, 128), s(0, 129, 420, 128), s(421, 129, 420, 128)};
    private static final Sprite[] THUMB = {s(923, 267, 96, 56), s(923, 324, 96, 56), s(633, 347, 96, 56), s(923, 381, 96, 56)};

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

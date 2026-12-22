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

    static final Sprite APP = s(976, 0, 28, 28);
    /** Кадры будущих игр. */
    static final Sprite[] SOON = {s(422, 387, 156, 58), s(579, 387, 156, 58)};
    /** По играм: значок на стол, цветная тень под текст баннера. */
    static final Sprite[] DISC = {s(976, 29, 28, 28), s(976, 58, 28, 28), s(976, 87, 28, 28), s(976, 116, 28, 28)};
    static final Sprite[] SHADE = {s(421, 258, 210, 128), s(632, 258, 210, 128), s(0, 387, 210, 128), s(211, 387, 210, 128)};
    /** 0 и 1 — «Фабрика» с русскими и с английскими надписями на машинах, дальше — остальные игры. */
    private static final Sprite[] COVER = {s(843, 0, 132, 88), s(843, 89, 132, 88), s(843, 178, 132, 88), s(843, 267, 132, 88), s(843, 356, 132, 88)};
    private static final Sprite[] HERO = {s(0, 0, 420, 128), s(421, 0, 420, 128), s(0, 129, 420, 128), s(421, 129, 420, 128), s(0, 258, 420, 128)};
    private static final Sprite[] THUMB = {s(736, 387, 96, 56), s(736, 444, 96, 56), s(833, 445, 96, 56), s(422, 446, 96, 56), s(519, 446, 96, 56)};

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

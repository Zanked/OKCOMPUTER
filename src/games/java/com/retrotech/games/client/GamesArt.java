package com.retrotech.games.client;

import com.retrotech.client.os.Sprite;
import com.retrotech.games.RetroGames;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/** Картинки в textures/gui/games.png. Файл создаёт tools/games/gen_games_gui.py — руками не править. */
final class GamesArt {
    static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RetroGames.MODID, "textures/gui/games.png");
    static final int SIZE = 512, DISC_SHELL = 0xF7A9C6;

    private static Sprite s(int u, int v, int w, int h) {
        return new Sprite(u, v, w, h, TEX, SIZE);
    }

    static final Sprite APP = s(291, 404, 28, 28);
    static final Sprite DISC = s(320, 404, 28, 28);
    static final Sprite SHADE = s(0, 258, 210, 128);
    /** Кадры будущих игр. */
    static final Sprite[] SOON = {s(211, 347, 96, 56), s(308, 347, 96, 56), s(405, 347, 96, 56), s(0, 387, 96, 56)};
    /** С русскими и с английскими надписями на машинах. */
    private static final Sprite[] COVER = {s(211, 258, 132, 88), s(344, 258, 132, 88)};
    private static final Sprite[] HERO = {s(0, 0, 420, 128), s(0, 129, 420, 128)};
    private static final Sprite[] THUMB = {s(97, 387, 96, 56), s(194, 404, 96, 56)};

    static boolean russian() {
        return Minecraft.getInstance().getLanguageManager().getSelected().startsWith("ru");
    }

    static Sprite cover() {
        return COVER[russian() ? 0 : 1];
    }

    static Sprite hero() {
        return HERO[russian() ? 0 : 1];
    }

    static Sprite thumb() {
        return THUMB[russian() ? 0 : 1];
    }

    private GamesArt() {}
}

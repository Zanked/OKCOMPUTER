package com.npclive.client.ui;

import com.npclive.NpcLive;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** Рисунки окон и их размеры. Файл делает notes/g65/export.py. */
public final class Art {
    /** @param kx,ky ширина нерастягиваемых краёв; 0 — рисунок целиком */
    public record Pic(ResourceLocation file, int w, int h, int kx, int ky) {}

    private static final Map<String, Pic> ALL = new HashMap<>();

    static {
        put("cover", 48, 48, 8, 8);
        put("page", 48, 48, 6, 6);
        put("tab_sage", 26, 22, 4, 4);
        put("tab_rose", 26, 22, 4, 4);
        put("tab_sky", 26, 22, 4, 4);
        put("tab_must", 26, 22, 4, 4);
        put("tab_lav", 26, 22, 4, 4);
        put("tab_mint", 26, 22, 4, 4);
        put("tab_coral", 26, 22, 4, 4);
        put("tab_gray", 26, 22, 4, 4);
        put("sticker", 24, 24, 4, 4);
        put("sticker_on", 24, 24, 4, 4);
        put("sticker_hot", 24, 24, 4, 4);
        put("tag", 40, 24, 12, 11);
        put("tag_hot", 40, 24, 12, 11);
        put("tag_red", 40, 24, 12, 11);
        put("btn", 24, 18, 4, 4);
        put("btn_hot", 24, 18, 4, 4);
        put("btn_on", 24, 18, 4, 4);
        put("stamp", 40, 22, 6, 6);
        put("stamp_hot", 40, 22, 6, 6);
        put("field", 24, 16, 3, 3);
        put("field_on", 24, 16, 3, 3);
        put("bubble", 34, 26, 8, 12);
        put("bubble_on", 34, 26, 8, 12);
        put("photo", 40, 40, 8, 8);
        put("corner", 14, 14, 0, 0);
        put("tape", 40, 11, 0, 0);
        put("tape_sky", 40, 11, 0, 0);
        put("card", 64, 64, 16, 16);
        put("stampframe", 46, 54, 0, 0);
        put("postmark", 70, 42, 0, 0);
        put("note", 48, 48, 9, 9);
        put("tail", 20, 30, 4, 4);
        put("pin", 9, 11, 0, 0);
        put("pin_on", 9, 11, 0, 0);
        put("box", 13, 13, 0, 0);
        put("box_on", 13, 13, 0, 0);
        put("slot", 20, 20, 4, 4);
        put("dash", 12, 3, 0, 0);
        put("pencil", 20, 7, 0, 0);
        put("i_face", 12, 12, 0, 0);
        put("i_shirt", 12, 12, 0, 0);
        put("i_pose", 12, 12, 0, 0);
        put("i_path", 12, 12, 0, 0);
        put("i_talk", 12, 12, 0, 0);
        put("i_quest", 12, 12, 0, 0);
        put("i_when", 12, 12, 0, 0);
        put("i_voice", 12, 12, 0, 0);
        put("i_hand", 12, 12, 0, 0);
        put("i_dice", 12, 12, 0, 0);
        put("i_plus", 11, 9, 0, 0);
        put("i_cross", 9, 9, 0, 0);
        put("i_left", 5, 7, 0, 0);
        put("i_right", 5, 7, 0, 0);
        put("i_up", 7, 4, 0, 0);
        put("i_down", 7, 4, 0, 0);
        put("i_play", 8, 7, 0, 0);
        put("i_note", 8, 8, 0, 0);
        put("i_eye", 12, 6, 0, 0);
        put("i_door", 8, 9, 0, 0);
        put("i_bag", 10, 8, 0, 0);
        put("i_clock", 9, 9, 0, 0);
        put("i_star", 9, 9, 0, 0);
        put("i_copy", 9, 8, 0, 0);
        put("i_trash", 9, 8, 0, 0);
        put("i_bulb", 8, 8, 0, 0);
        put("nib", 10, 7, 0, 0);
        put("ruler", 20, 48, 4, 4);
        put("drop", 14, 14, 0, 0);
        put("arrow", 9, 9, 0, 0);
    }

    private static void put(String n, int w, int h, int kx, int ky) { ALL.put(n, new Pic(NpcLive.id("textures/gui/" + n + ".png"), w, h, kx, ky)); }

    public static Pic get(String n) {
        Pic p = ALL.get(n);
        if (p == null) throw new IllegalArgumentException("no picture " + n);
        return p;
    }

    private Art() {}
}

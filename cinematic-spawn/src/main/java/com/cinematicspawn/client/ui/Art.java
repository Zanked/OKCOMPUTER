package com.cinematicspawn.client.ui;

import com.cinematicspawn.CinematicSpawn;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** Рисунки окон и их размеры. Файл делает notes/g66/art66.py. */
public final class Art {
    /** @param kx,ky ширина нерастягиваемых краёв; 0 — рисунок целиком */
    public record Pic(ResourceLocation file, int w, int h, int kx, int ky) {}

    private static final Map<String, Pic> ALL = new HashMap<>();

    static {
        put("felt", 72, 72, 12, 12);
        put("strip", 16, 14, 1, 1);
        put("t_join", 226, 56, 0, 0);
        put("t_join_off", 226, 56, 0, 0);
        put("s_join", 58, 56, 0, 0);
        put("t_death", 226, 56, 0, 0);
        put("t_death_off", 226, 56, 0, 0);
        put("s_death", 58, 56, 0, 0);
        put("t_respawn", 226, 56, 0, 0);
        put("t_respawn_off", 226, 56, 0, 0);
        put("s_respawn", 58, 56, 0, 0);
        put("t_teleport", 226, 56, 0, 0);
        put("t_teleport_off", 226, 56, 0, 0);
        put("s_teleport", 58, 56, 0, 0);
        put("t_portal", 226, 56, 0, 0);
        put("t_portal_off", 226, 56, 0, 0);
        put("s_portal", 58, 56, 0, 0);
        put("t_wake", 226, 56, 0, 0);
        put("t_wake_off", 226, 56, 0, 0);
        put("s_wake", 58, 56, 0, 0);
        put("p_join", 40, 40, 0, 0);
        put("p_death", 40, 40, 0, 0);
        put("p_respawn", 40, 40, 0, 0);
        put("p_teleport", 40, 40, 0, 0);
        put("p_portal", 40, 40, 0, 0);
        put("p_wake", 40, 40, 0, 0);
        put("style0", 118, 70, 0, 0);
        put("style1", 118, 70, 0, 0);
        put("style2", 118, 70, 0, 0);
        put("lamp", 20, 20, 7, 7);
        put("dead", 318, 142, 0, 0);
        put("dead_stub", 96, 142, 0, 0);
        put("dead_stub_hot", 96, 142, 0, 0);
        put("play", 7, 7, 0, 0);
        put("pin", 7, 9, 0, 0);
        put("clock", 9, 9, 0, 0);
        put("tick", 9, 6, 0, 0);
        put("btn", 24, 18, 4, 4);
        put("btn_hot", 24, 18, 4, 4);
        put("btn_on", 24, 18, 4, 4);
    }

    private static void put(String n, int w, int h, int kx, int ky) { ALL.put(n, new Pic(CinematicSpawn.id("textures/gui/" + n + ".png"), w, h, kx, ky)); }
    public static Pic get(String n) {
        Pic p = ALL.get(n);
        if (p == null) throw new IllegalArgumentException("no picture " + n);
        return p;
    }

    private Art() {}
}

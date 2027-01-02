package com.soundgarden.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Вход для миксинов. */
public final class Hooks {
    /** Поза игрока с инструментом; рукава и куртку модель игрока скопирует сама сразу после этого. */
    public static void pose(HumanoidModel<?> m, LivingEntity e, float walk) {
        if (e instanceof Player) Poses.apply(m, e, walk);
    }

    /** Игрок в прыжке, на коленях или в развороте: сдвигается вся фигура вместе с инструментом. */
    public static void move(com.mojang.blaze3d.vertex.PoseStack pose, LivingEntity e, float pt) { Tricks.move(pose, e, pt); }

    /** Инструмент рисует свой слой, в кисти его второй раз не надо. */
    public static boolean handsBusy(LivingEntity e) { return Band.instrument(e) >= 0; }

    private Hooks() {}
}

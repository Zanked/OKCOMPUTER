package com.cash.block;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Геометрия банкомата. Модель нарисована в своих единицах (UNIT шестнадцатых блока), середина низа — начало, лицо — к +z;
 * числа те же, что у рамки экрана в модели (tools/machines/money.py: SCR и SCZ).
 */
public final class AtmGeo {
    public static final float UNIT = 0.3875F;
    /** Стекло: полширины, низ, высота и глубина его плоскости. */
    public static final float HALF_W = 13.6F, Y0 = 43.4F, H = 20.4F, Z = 2.7F;
    /** То же в 1/16 блока для модели, которая смотрит на север. */
    public static final float GX0 = 8 - HALF_W * UNIT, GX1 = 8 + HALF_W * UNIT, GT0 = Y0 * UNIT, GT1 = (Y0 + H) * UNIT, GZ = 0F;
    public static final double SCREEN_W = (GX1 - GX0) / 16.0, SCREEN_H = (GT1 - GT0) / 16.0;

    /** Точка в плоскости стекла: x и y в 1/16, dz — сдвиг по нормали в 1/16. Результат — блок модели (север), в блоках. */
    public static Vec3 local(double x, double y, double dz) {
        return new Vec3(x / 16, y / 16, (8 - Z * UNIT + dz) / 16);
    }

    /** Центр стекла относительно нижнего блока банкомата, в блоках, с учётом поворота. */
    public static Vec3 screenCenter(Direction facing) {
        Vec3 p = local((GX0 + GX1) / 2, (GT0 + GT1) / 2, GZ);
        return rotatePoint(p.x, p.y, p.z, facing);
    }

    /** Середина вида, где сразу видны и экран, и окошко с купюрами. */
    public static Vec3 cashCenter(Direction facing) {
        return rotatePoint(0.5, 38 * UNIT / 16, (8 - 8 * UNIT) / 16, facing);
    }

    /** Поворот точки блока (модель смотрит на север) так же, как y-rotation в blockstate. */
    public static Vec3 rotatePoint(double x, double y, double z, Direction to) {
        int times = Math.floorMod(to.get2DDataValue() - Direction.NORTH.get2DDataValue(), 4);
        for (int i = 0; i < times; i++) {
            double nx = 1 - z;
            z = x;
            x = nx;
        }
        return new Vec3(x, y, z);
    }

    private AtmGeo() {}
}

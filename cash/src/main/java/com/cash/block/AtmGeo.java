package com.cash.block;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Геометрия банкомата. Модель нарисована в своих единицах (UNIT шестнадцатых блока), середина низа — начало, лицо — к +z;
 * числа те же, что у экрана в модели (tools/machines/shop.py, atm3): стекло чуть откинуто назад.
 */
public final class AtmGeo {
    public static final float UNIT = 0.5F;
    /** Плоскость стекла начинается на высоте BASE_Y и глубине BASE_Z и откинута на TILT градусов. */
    public static final float BASE_Y = 31.9F, BASE_Z = 4.4F, TILT = 4.336F;
    /** Стекло на этой плоскости: полширины, низ и высота. */
    public static final float HALF_W = 10.4F, Y0 = 2.3F, H = 15.6F;
    private static final double SIN = Math.sin(Math.toRadians(TILT)), COS = Math.cos(Math.toRadians(TILT));
    /** То же в 1/16 блока для модели, которая смотрит на север; высота — вдоль стекла. */
    public static final float GX0 = 8 - HALF_W * UNIT, GX1 = 8 + HALF_W * UNIT, GT0 = Y0 * UNIT, GT1 = (Y0 + H) * UNIT, GZ = 0F;
    public static final double SCREEN_W = (GX1 - GX0) / 16.0, SCREEN_H = (GT1 - GT0) / 16.0;

    /** Точка стекла: x и y (вдоль стекла) в 1/16, dz — сдвиг внутрь в 1/16. Результат — блок модели (север), в блоках. */
    public static Vec3 local(double x, double y, double dz) {
        return new Vec3(x / 16, (BASE_Y * UNIT + y * COS - dz * SIN) / 16, (8 - BASE_Z * UNIT + y * SIN + dz * COS) / 16);
    }

    /** Центр стекла относительно нижнего блока банкомата, в блоках, с учётом поворота. */
    public static Vec3 screenCenter(Direction facing) {
        Vec3 p = local((GX0 + GX1) / 2, (GT0 + GT1) / 2, GZ);
        return rotatePoint(p.x, p.y, p.z, facing);
    }

    /** Середина вида, где сразу видны и экран, и окошко с купюрами. */
    public static Vec3 cashCenter(Direction facing) {
        return rotatePoint(0.5, 28 * UNIT / 16, (8 - 8 * UNIT) / 16, facing);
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

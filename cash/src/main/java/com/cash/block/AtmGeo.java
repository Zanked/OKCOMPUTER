package com.cash.block;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Геометрия банкомата — те же числа, что в tools/gen_atm.py (модель смотрит на север, вся модель в нижнем блоке, y 0..31).
 * Стекло наклонено назад на TILT вокруг оси (y = OY, z = OZ); вдоль наклона оно занимает GT0..GT1, по x — GX0..GX1.
 */
public final class AtmGeo {
    public static final float TILT = 22.5F;
    public static final float OY = 20.6F, OZ = 6.6F;
    public static final float GX0 = 4.675F, GX1 = 11.325F, GT0 = 0.5F, GT1 = 5.5F;
    /** Лицевая плоскость стекла относительно оси (к зрителю — минус). */
    public static final float GZ = -0.05F;
    public static final double SCREEN_W = (GX1 - GX0) / 16.0, SCREEN_H = (GT1 - GT0) / 16.0;
    /** Картридер (щель спереди) и щель выдачи наличных, в 1/16. */
    public static final float READER_X = 10.5F, READER_Y = 20.33F, READER_Z = 3.5F;
    public static final float CASH_X = 8.0F, CASH_Y = 12.65F, CASH_Z = 3.2F;

    /** Точка в плоскости стекла: x и t (вдоль наклона) в 1/16, dz — сдвиг по нормали в 1/16. Результат — блок модели (север), в блоках. */
    public static Vec3 local(double x, double t, double dz) {
        double a = Math.toRadians(TILT);
        double y = OY + t * Math.cos(a) - dz * Math.sin(a);
        double z = OZ + t * Math.sin(a) + dz * Math.cos(a);
        return new Vec3(x / 16, y / 16, z / 16);
    }

    /** Центр стекла относительно нижнего блока банкомата, в блоках, с учётом поворота. */
    public static Vec3 screenCenter(Direction facing) {
        Vec3 p = local((GX0 + GX1) / 2, (GT0 + GT1) / 2, GZ);
        return rotatePoint(p.x, p.y, p.z, facing);
    }

    /** Нормаль стекла (в сторону зрителя), единичный вектор. */
    public static Vec3 screenNormal(Direction facing) {
        double a = Math.toRadians(TILT);
        return rotateVec(0, Math.sin(a), -Math.cos(a), facing);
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

    public static Vec3 rotateVec(double x, double y, double z, Direction to) {
        int times = Math.floorMod(to.get2DDataValue() - Direction.NORTH.get2DDataValue(), 4);
        for (int i = 0; i < times; i++) {
            double nx = -z;
            z = x;
            x = nx;
        }
        return new Vec3(x, y, z);
    }

    private AtmGeo() {}
}

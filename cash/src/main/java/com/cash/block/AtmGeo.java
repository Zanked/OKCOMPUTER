package com.cash.block;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Геометрия экрана банкомата — те же числа, что в tools/gen_atm.py (модель смотрит на север, высота целого банкомата 0..28). */
public final class AtmGeo {
    public static final double TILT = 22.5;                    // наклон стекла назад, градусы
    public static final double SCREEN_W = 7.4 / 16, SCREEN_H = 5.4 / 16;     // стекло в блоках
    private static final double OX = 8.0, OY = 18.3, OZ = 7.6; // нижняя кромка стекла по центру (в 1/16)

    /** Центр стекла относительно нижней половины блока, в блоках, с учётом поворота банкомата. */
    public static Vec3 screenCenter(Direction facing) {
        double a = Math.toRadians(TILT);
        double y = OY + SCREEN_H * 16 / 2 * Math.cos(a);
        double z = OZ + SCREEN_H * 16 / 2 * Math.sin(a);
        return rotatePoint(OX / 16, y / 16, z / 16, facing);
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

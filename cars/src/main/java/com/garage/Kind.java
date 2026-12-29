package com.garage;

import com.garage.entity.CarEntity;
import com.garage.item.Paint;
import net.minecraft.world.entity.EntityType;

/** Машины мода и всё, чем они отличаются. Салон у всех один и тот же, только сдвинут на oy и oz. Размеры — блоки, колёса и сдвиг — 1/32 блока, как в модели. */
public enum Kind {
    SHMEL("shmel", "car", "far", Paint.YELLOW, new Wheels(37.4F, 38.6F, 47, -46, 12.9F), 0, 0, new Body(1.2, 2.48, 1.7, 1.3, 0.45, 1.1), new double[]{0.98, 2.3, -2.25, 1.06, 1.15}, 1.38, 1.05,
            new double[]{-0.96, 1.2, -1.9, 0.96, 1.7, 0.62, 1.32}, new double[]{1.35, -1.9, 0.9}, new Ride(1.35, 3.25, 2.2), new double[]{0.69, 0.28, -2.55, 1}, -1.3, 56, new double[]{1.35, 1.2, 5.6, 8.6, 1.36, 0.62, 1.72, 0.62, -0.55}, 1, 1, 1.7F),
    FLAMINGO("flamingo", "flamingo", "flamingo_far", Paint.PINK, new Wheels(37.6F, 38, 50, -50, 12.9F), 0, 0, new Body(1.2, 2.7, 1.15, 1.15, 0, 0), new double[]{0.98, 2.46, -2.62, 1.06, 1.3}, 1.55, 1.05,
            new double[]{-0.92, 1.0, 0.25, 0.92, 1.55, 0.75, 1.18}, null, new Ride(1.25, 3.6, 2.4), new double[]{0.69, 0.22, -2.76, 1}, -1.3, 52, new double[]{1.3, 1.2, 6.0, 9.0, 1.40, 0.82, 1.72, 0.62, -0.5}, 0.86F, 0.82F, 1.8F),
    VISHENKA("vishenka", "vishenka", "vishenka_far", Paint.RED, new Wheels(31.4F, 31.4F, 35.5F, -33.5F, 10.8F), 3, -2, new Body(1.05, 1.77, 2.18, 1.17, 0.41, 0.8), new double[]{0.84, 1.62, -1.54, 0.90, 0.8}, 0.75, 0.95,
            new double[]{-0.88, 1.1, -1.5, 0.88, 2.18, 0.62, 1.2}, new double[]{1.15, -1.5, 0.75}, new Ride(1.05, 2.45, 1.55), new double[]{-0.375, 0.2, -1.78, 0}, -0.95, 72, new double[]{1.5, 1.35, 4.9, 7.6, 1.44, 0.74, 1.5, 0.58, -0.45}, 1.22F, 1.25F, 1.35F);

    /** Середины колёс и радиус. */
    public record Wheels(float front, float rear, float zf, float zr, float r) {
        public double f() { return zf / 32.0; }
        public double b() { return zr / 32.0; }
        public double base() { return (zf - zr) / 32.0; }
    }

    /** Половины ширины и длины, верх крыши, верх капота, где крыша (середина назад и половина длины). */
    public record Body(double wide, double length, double high, double low, double roofAt, double roofHalf) {}

    /** Предел скорости, база в поворотах, где нос чует ступеньку. */
    public record Ride(double max, double base, double nose) {}

    public final String id, mesh, far;
    /** Краска новой машины. */
    public final int paint;
    public final Wheels wheels;
    /** Сдвиг салона, блоки. */
    public final float oy, oz;
    public final Body body;
    /** Точки, которыми машина упирается в стены. */
    public final double[][] edge;
    /** Шаг и радиус трёх кругов вдоль кузова: ими машины толкаются. */
    public final double step, round;
    /** Верхняя рамка для взгляда и высота нижней. */
    public final double[] top;
    /** Где не идёт дождь; null — крыши нет. */
    public final double[] dry;
    public final Ride ride;
    /** Выхлоп: x, y, z и есть ли вторая труба. */
    public final double[] pipe;
    public final double trunkFrom;
    public final float trunkOpen;
    /** Высота и расстояние камер сзади, камера с капота, камера у колеса. */
    public final double[] cams;
    public final float engine, horn, shadow;

    Kind(String id, String mesh, String far, int paint, Wheels wheels, float oy, float oz, Body body, double[] e, double step, double round, double[] top, double[] dry, Ride ride, double[] pipe, double trunkFrom, float trunkOpen, double[] cams, float engine, float horn, float shadow) {
        this.id = id;
        this.mesh = mesh;
        this.far = far;
        this.paint = paint;
        this.wheels = wheels;
        this.oy = oy / 32F;
        this.oz = oz / 32F;
        this.body = body;
        edge = new double[][]{{-e[0], e[1]}, {0, e[1] + 0.03}, {e[0], e[1]}, {-e[3], e[4]}, {e[3], e[4]}, {-e[3], 0}, {e[3], 0}, {-e[3], -e[4]}, {e[3], -e[4]}, {-e[0], e[2]}, {0, e[2] - 0.03}, {e[0], e[2]}};
        this.step = step;
        this.round = round;
        this.top = top;
        this.dry = dry;
        this.ride = ride;
        this.pipe = pipe;
        this.trunkFrom = trunkFrom;
        this.trunkOpen = trunkOpen;
        this.cams = cams;
        this.engine = engine;
        this.horn = horn;
        this.shadow = shadow;
    }

    /** Открытая машина: салон виден отовсюду. */
    public boolean open() { return dry == null; }
    public EntityType<CarEntity> type() { return Garage.CARS.get(this).get(); }

    public static Kind of(EntityType<?> t) {
        for (Kind k : values()) if (k.type() == t) return k;
        return SHMEL;
    }
}

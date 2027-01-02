package com.citygarage;

import com.citygarage.entity.CarEntity;
import com.citygarage.item.Paint;
import net.minecraft.world.entity.EntityType;

/** Машины мода и всё, чем они отличаются. oy и oz — сдвиг приборки. Размеры — блоки, колёса и сдвиг — 1/32 блока, как в модели. */
public enum Kind {
    BUMBLEBEE("bumblebee", "car", "far", Paint.YELLOW, new Wheels(37.8F, 39, 53, -51, 14), 2.6F, 0, new Body(1.2, 2.76, 1.7, 1.3, 0.35, 1.2), new double[]{1.0, 2.58, -2.58, 1.06, 1.3}, 1.6, 1.05,
            new double[]{-1.0, 1.2, -1.7, 1.0, 1.74, 0.85, 1.32}, new double[]{1.35, -1.9, 1.2}, new Ride(1.35, 3.25, 2.4), new double[]{0.55, 0.32, -2.85, 1}, -1.72, 56, new double[]{1.35, 1.2, 5.6, 8.6, 1.36, 0.62, 1.72, 0.62, -0.55}, 1, 1, 1.7F),
    BISON("bison", "bison", "bison_far", Paint.YELLOW, new Wheels(41.8F, 41.8F, 52, -54, 17), 12, 0, new Body(1.33, 2.66, 2.18, 1.54, 0.96, 1.43), new double[]{1.1, 2.5, -2.46, 1.18, 1.3}, 1.5, 1.16,
            new double[]{-1.1, 1.3, -2.45, 1.1, 2.16, 0.76, 1.46}, new double[]{1.4, -2.4, 0.95}, new Ride(1.18, 3.3, 2.5), new double[]{-0.78, 0.42, -2.72, 0}, -1.6, 60, new double[]{1.8, 1.65, 6.4, 9.4, 1.86, 0.75, 1.88, 0.78, -0.6}, 0.74F, 0.66F, 1.9F,
            null, new Rear(-1.185, -0.4, -0.7), true),
    BICYCLE("bicycle", "bicycle", "bicycle_far", Paint.MINT, new Wheels(0, 0, 18.72F, -18.72F, 10.8F), 0, 0, new Body(0.38, 1.0, 1.26, 1.2, 0, 0), new double[]{0.14, 0.86, -0.86, 0.19, 0.36}, 0.5, 0.38,
            new double[]{-0.4, 0.95, -0.66, 0.4, 1.3, 0.42, 1.17}, null, new Ride(0.40, 2.7, 1.1), new double[]{0, 0, 0, 0}, -9, 0, new double[]{1.6, 1.5, 3.8, 5.8, 1.62, 0.26, 0.9, 0.62, -1.35}, 1, 1, 0.65F,
            new Bike(true, new double[][]{{0.4, -0.402}}, 14.4F, 6, 17, new float[]{10.92F, 37.68F, 3.12F}, null, 0.55)),
    MOTORCYCLE("motorcycle", "motorcycle", "motorcycle_far", Paint.RED, new Wheels(0, 0, 24, -22.8F, 11.76F), 0, 0, new Body(0.45, 1.2, 1.5, 1.32, 0, 0), new double[]{0.19, 1.05, -1.05, 0.24, 0.42}, 0.6, 0.46,
            new double[]{-0.47, 0.95, -1.02, 0.47, 1.44, 0.6, 1.2}, null, new Ride(1.50, 3.2, 1.35), new double[]{0.23, 0.25, -1.1, 1}, -9, 0, new double[]{1.7, 1.6, 4.6, 7.0, 1.68, 0.38, 1.05, 0.62, -1.6}, 1, 1.35F, 0.85F,
            new Bike(false, new double[][]{{0.304, -0.276}, {0.337, -0.828}}, 14.4F, 4, 27, new float[]{12, 40.56F, 7.44F}, new float[][]{{9.12F, 11.28F, 1.44F}, {9.12F, 11.52F, -13.2F}}, 1.15));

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

    /**
     * Двухколёсные. Места — высота ног и где сидят (блоки), наклон рулевой колонки, наклон на подножке и в повороте (градусы),
     * ручка руля и подножки (1/32 блока от земли), сила разгона.
     */
    public record Bike(boolean pedals, double[][] seats, float tilt, float park, float lean, float[] grip, float[][] pegs, double pull) {}

    /** Задний ряд: где сидят, откуда начинается задняя дверь и её середина. */
    public record Rear(double seat, double from, double middle) {}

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
    /** null — машина на четырёх колёсах. */
    @org.jetbrains.annotations.Nullable public final Bike bike;
    /** null — задних мест нет. */
    @org.jetbrains.annotations.Nullable public final Rear rear;
    /** Внедорожник: земля, песок и снег его не замедляют. */
    public final boolean rough;

    Kind(String id, String mesh, String far, int paint, Wheels wheels, float oy, float oz, Body body, double[] e, double step, double round, double[] top, double[] dry, Ride ride, double[] pipe, double trunkFrom, float trunkOpen, double[] cams, float engine, float horn, float shadow) {
        this(id, mesh, far, paint, wheels, oy, oz, body, e, step, round, top, dry, ride, pipe, trunkFrom, trunkOpen, cams, engine, horn, shadow, null);
    }

    Kind(String id, String mesh, String far, int paint, Wheels wheels, float oy, float oz, Body body, double[] e, double step, double round, double[] top, double[] dry, Ride ride, double[] pipe, double trunkFrom, float trunkOpen, double[] cams, float engine, float horn, float shadow, Bike bike) {
        this(id, mesh, far, paint, wheels, oy, oz, body, e, step, round, top, dry, ride, pipe, trunkFrom, trunkOpen, cams, engine, horn, shadow, bike, null, false);
    }

    Kind(String id, String mesh, String far, int paint, Wheels wheels, float oy, float oz, Body body, double[] e, double step, double round, double[] top, double[] dry, Ride ride, double[] pipe, double trunkFrom, float trunkOpen, double[] cams, float engine, float horn, float shadow, Bike bike, Rear rear, boolean rough) {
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
        this.bike = bike;
        this.rear = rear;
        this.rough = rough;
    }

    /** Бак, литры; 0 — бензин не нужен. */
    public int tank() {
        return switch (this) {
            case BICYCLE -> 0;
            case MOTORCYCLE -> 15;
            case BUMBLEBEE -> 50;
            case BISON -> 70;
        };
    }

    /** Сколько блоков проезжает на полном баке. */
    public double range() { return this == MOTORCYCLE ? 30_000 : 40_000; }

    /** Крышка бака в осях машины, блоки. У машины баки нарисованы с двух сторон: x меняет знак. */
    public double[] cap() { return this == MOTORCYCLE ? new double[]{0, 1.225, 0.14} : this == BISON ? new double[]{1.244, 1.138, -2.23} : new double[]{1.187, 1.172, -2.06}; }

    /** Насколько сиденья выше, чем у «Шмеля», блоки. */
    public float lift() { return this == BISON ? oy - BUMBLEBEE.oy : 0; }

    public int seats() { return bike != null ? bike.seats.length : rear != null ? 4 : 2; }
    /** Верх, до которого стены мешают: на велосипеде и мотоцикле сидят выше, чем в машине. */
    public double tall() { return bike == null ? 1.5 : 1.88; }
    /** Насколько колёса разнесены вбок от середины. */
    public double track() { return bike == null ? body.wide - 0.25 : 0.05; }
    /** Открытая машина: салон виден отовсюду. */
    public boolean open() { return dry == null; }
    public EntityType<CarEntity> type() { return CityGarage.CARS.get(this).get(); }

    public static Kind of(EntityType<?> t) {
        for (Kind k : values()) if (k.type() == t) return k;
        return BUMBLEBEE;
    }
}

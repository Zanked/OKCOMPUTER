package com.gruppa.client;

import com.gruppa.music.Hit;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/** Как держат инструменты оркестра. Числа примерены в tools/look_pose.py и записаны оттуда: править там. Оси модели игрока, пиксели. */
final class Holds {
    /** scale — размер; o — начало инструмента; y, z — куда смотрят его оси; left, right — где на нём руки; touch, top — где смычок касается струн; bow — размер смычка; остальное — взгляд от первого лица. */
    record Hold(float scale, float[] o, float[] y, float[] z, float[] left, float[] right, boolean sits, float touch, float top, float bow, float look, float turn, float[] eye) {
        Vector3f at() { return new Vector3f(o); }
        Matrix3f frame() { return axes(new Vector3f(y), new Vector3f(z)); }
        Vector3f point(Matrix3f f, float[] p, float dy) { return f.transform(new Vector3f(p[0], p[1] + dy, p[2]).mul(scale)).add(o[0], o[1], o[2]); }
    }

    static Matrix3f axes(Vector3f y, Vector3f hint) {
        y.normalize();
        Vector3f z = new Vector3f(hint).sub(new Vector3f(y).mul(hint.dot(y))).normalize();
        return new Matrix3f(new Vector3f(y).cross(z), y, z);
    }

    private static final Hold[] ALL = {
        new Hold(0.620F, {4.600F, -0.200F, -5.800F}, {0.600F, 0.020F, -0.800F}, {-0.300F, -0.950F, 0.000F}, {0.000F, 12.000F, -2.600F}, {0.000F, 0.000F, 0.000F}, false, 1.50F, 2.2F, 0.62F, 6, -14, {0.000F, -2.500F, 1.000F}),
        new Hold(0.740F, {1.400F, 13.200F, -7.600F}, {0.170F, -0.950F, 0.240F}, {0.000F, -0.200F, -1.000F}, {1.600F, 11.500F, -1.600F}, {0.000F, 0.000F, 0.000F}, true, -0.30F, 3.2F, 0.72F, 25, 0, {0.000F, 0.000F, 3.000F}),
        new Hold(1.050F, {4.200F, 11.900F, -7.000F}, {0.100F, -0.970F, 0.200F}, {-0.250F, -0.200F, -1.000F}, {1.800F, 13.000F, -1.600F}, {0.000F, 0.000F, 0.000F}, false, -0.30F, 3.5F, 0.72F, 15, -8, {0.000F, 0.000F, 3.000F}),
        new Hold(0.700F, {0.000F, -1.800F, -5.200F}, {0.940F, -0.200F, 0.260F}, {0.000F, -0.700F, -0.700F}, {0.000F, -4.500F, -3.400F}, {0.000F, -11.500F, -3.000F}, false, 0.00F, 0F, 0F, 8, 10, {0.000F, -3.000F, 4.000F}),
        new Hold(0.720F, {0.000F, -1.300F, -4.500F}, {0.000F, -0.780F, 0.620F}, {0.000F, -0.620F, -0.780F}, {1.200F, -8.500F, -2.600F}, {-1.000F, -14.500F, -2.200F}, false, 0.00F, 0F, 0F, 29, 0, {0.000F, -1.000F, 3.000F}),
        new Hold(0.740F, {0.000F, -1.300F, -4.500F}, {0.000F, -0.820F, 0.570F}, {0.000F, -0.570F, -0.820F}, {1.200F, -8.500F, -2.600F}, {-1.000F, -14.500F, -2.200F}, false, 0.00F, 0F, 0F, 29, 0, {0.000F, -1.000F, 3.000F}),
        new Hold(0.800F, {-5.049F, 1.135F, -7.364F}, {0.340F, -0.940F, 0.050F}, {0.000F, 0.000F, 1.000F}, {-1.600F, 0.000F, 1.800F}, {0.800F, -9.500F, 2.400F}, true, 0.00F, 0F, 0F, 20, 14, {0.000F, 0.000F, 4.000F}),
        new Hold(0.800F, {0.000F, -1.200F, -5.400F}, {0.120F, -0.980F, 0.120F}, {0.000F, 0.000F, 1.000F}, {-0.600F, -8.000F, -2.200F}, {0.600F, -13.000F, -2.600F}, false, 0.00F, 0F, 0F, 31, 0, {0.000F, 0.000F, 3.000F}),
        new Hold(0.720F, {0.000F, -1.300F, -4.400F}, {0.000F, -1.000F, 0.050F}, {0.000F, 0.050F, -1.000F}, {1.600F, -4.200F, 6.600F}, {-2.400F, -3.400F, 6.600F}, false, 0.00F, 0F, 0F, 8, 0, {0.000F, -3.000F, 5.000F}),
        new Hold(0.800F, {0.000F, -1.300F, -4.400F}, {0.000F, -1.000F, 0.080F}, {0.000F, 0.080F, -1.000F}, {1.400F, -4.000F, 2.600F}, {-1.600F, -3.600F, 6.600F}, false, 0.00F, 0F, 0F, 8, 4, {-1.000F, -3.500F, 5.000F}),
        new Hold(0.920F, {0.000F, -1.300F, -4.400F}, {0.000F, -1.000F, 0.100F}, {0.120F, 0.100F, -1.000F}, {3.400F, -5.000F, 4.000F}, {-5.400F, -8.400F, 3.600F}, true, 0.00F, 0F, 0F, 20, 4, {0.000F, -1.000F, 4.000F}),
        new Hold(0.950F, {0.000F, -1.300F, -4.400F}, {0.050F, -1.000F, 0.000F}, {-0.750F, 0.000F, -0.660F}, {-3.800F, -8.000F, 5.600F}, {-0.400F, -4.400F, 2.400F}, true, 0.00F, 0F, 0F, 11, 20, {2.000F, -1.000F, 6.000F})
    };

    /** Инструмент, который держат в руках (от скрипки до тубы), или null. */
    static Hold of(int inst) { return inst >= Hit.VIOLIN && inst <= Hit.TUBA ? ALL[inst - Hit.VIOLIN] : null; }

    private Holds() {}
}

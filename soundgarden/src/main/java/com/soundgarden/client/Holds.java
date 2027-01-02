package com.soundgarden.client;

import com.soundgarden.music.Hit;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/** Как держат инструменты оркестра. Числа примерены в tools/look_pose.py и записаны оттуда: править там. Оси модели игрока, пиксели. */
final class Holds {
    /**
     * scale — размер; o — начало инструмента; y, z — куда смотрят его оси; left, right — где на нём руки; touch, top — где смычок касается струн; bow — размер смычка.
     * own… — то же глазами игрока: оси камеры (вправо, вверх, к себе), тоже пиксели.
     */
    record Hold(float scale, float[] o, float[] y, float[] z, float[] left, float[] right, boolean sits, float touch, float top, float bow, float ownScale, float[] ownO, float[] ownY, float[] ownZ) {
        Matrix3f frame(boolean own) { return axes(new Vector3f(own ? ownY : y), new Vector3f(own ? ownZ : z)); }
        float size(boolean own) { return own ? ownScale : scale; }
        Vector3f point(Matrix3f f, float[] p, float dy, boolean own) {
            float[] c = own ? ownO : o;
            return f.transform(new Vector3f(p[0], p[1] + dy, p[2]).mul(size(own))).add(c[0], c[1], c[2]);
        }
    }

    static Matrix3f axes(Vector3f y, Vector3f hint) {
        y.normalize();
        Vector3f z = new Vector3f(hint).sub(new Vector3f(y).mul(hint.dot(y))).normalize();
        return new Matrix3f(new Vector3f(y).cross(z), y, z);
    }

    private static float[] v(float... x) { return x; }

    private static final Hold[] ALL = {
        new Hold(0.620F, v(4.400F, -0.100F, -5.600F), v(0.600F, 0.020F, -0.800F), v(-0.300F, -0.950F, 0.000F), v(0.000F, 12.000F, -0.900F), v(0.000F, 0.000F, 0.000F), false, -0.90F, 2.5F, 0.62F,
            0.720F, v(-2.720F, -5.280F, -9.920F), v(-0.220F, 0.160F, -0.960F), v(0.120F, 0.960F, 0.200F)),
        new Hold(0.740F, v(0.900F, 12.400F, -7.800F), v(0.130F, -0.950F, 0.280F), v(0.000F, -0.200F, -1.000F), v(0.800F, 11.500F, -0.600F), v(0.000F, 0.000F, 0.000F), true, -0.90F, 3.5F, 0.7F,
            0.740F, v(-0.960F, -6.400F, -15.680F), v(-0.240F, 0.920F, -0.200F), v(0.100F, 0.300F, 0.950F)),
        new Hold(1.020F, v(2.800F, 12.600F, -7.400F), v(0.120F, -0.970F, 0.160F), v(-0.250F, -0.200F, -1.000F), v(1.000F, 12.400F, -0.600F), v(0.000F, 0.000F, 0.000F), false, -0.90F, 3.8F, 0.74F,
            0.860F, v(-1.280F, -6.720F, -17.920F), v(-0.240F, 0.930F, -0.180F), v(0.100F, 0.300F, 0.950F)),
        new Hold(0.660F, v(0.000F, -1.300F, -5.050F), v(0.950F, -0.100F, 0.280F), v(0.000F, -0.550F, -0.830F), v(0.000F, -4.900F, -0.500F), v(0.000F, -12.600F, -0.500F), false, 0.00F, 0F, 0F,
            0.740F, v(-4.320F, -4.000F, -10.880F), v(-0.970F, 0.080F, 0.200F), v(0.020F, 0.600F, 0.800F)),
        new Hold(0.700F, v(0.000F, -1.300F, -4.250F), v(0.000F, -0.740F, 0.670F), v(0.000F, -0.670F, -0.740F), v(0.300F, -7.000F, -0.800F), v(-0.300F, -13.200F, -0.800F), false, 0.00F, 0F, 0F,
            0.740F, v(5.760F, -2.240F, -11.200F), v(0.840F, 0.420F, 0.360F), v(-0.100F, 0.550F, 0.830F)),
        new Hold(0.720F, v(0.000F, -1.300F, -4.250F), v(0.000F, -0.760F, 0.650F), v(0.000F, -0.650F, -0.760F), v(0.300F, -7.000F, -0.800F), v(-0.300F, -13.200F, -0.800F), false, 0.00F, 0F, 0F,
            0.740F, v(5.760F, -2.240F, -11.200F), v(0.840F, 0.420F, 0.360F), v(-0.100F, 0.550F, 0.830F)),
        new Hold(0.740F, v(-4.671F, 0.687F, -7.262F), v(0.360F, -0.920F, 0.100F), v(0.000F, 0.000F, 1.000F), v(0.900F, -0.500F, 0.900F), v(0.800F, -11.500F, 0.900F), true, 0.00F, 0F, 0F,
            0.640F, v(0.640F, -1.600F, -14.720F), v(0.420F, 0.900F, 0.050F), v(0.050F, 0.000F, 1.000F)),
        new Hold(0.740F, v(0.000F, -1.200F, -5.150F), v(0.100F, -0.980F, 0.160F), v(0.000F, 0.000F, 1.000F), v(0.000F, -6.600F, -4.600F), v(0.000F, -11.500F, -5.000F), false, 0.00F, 0F, 0F,
            0.760F, v(2.560F, -1.120F, -10.560F), v(0.340F, 0.900F, 0.220F), v(0.620F, -0.100F, 0.780F)),
        new Hold(0.720F, v(0.000F, -1.300F, -4.150F), v(0.000F, -1.000F, 0.050F), v(0.000F, 0.050F, -1.000F), v(0.200F, -2.600F, 6.400F), v(-0.600F, -1.200F, 8.200F), false, 0.00F, 0F, 0F,
            0.840F, v(3.200F, -4.320F, -8.320F), v(0.000F, 0.980F, 0.100F), v(-0.620F, 0.120F, -0.780F)),
        new Hold(0.860F, v(0.000F, -1.300F, -4.150F), v(0.000F, -1.000F, 0.100F), v(0.100F, 0.120F, -1.000F), v(1.600F, -3.000F, 4.400F), v(-5.600F, -9.000F, 1.600F), true, 0.00F, 0F, 0F,
            0.780F, v(2.240F, -1.600F, -8.320F), v(0.000F, 0.970F, 0.160F), v(-0.340F, 0.050F, -0.930F)),
        new Hold(0.760F, v(0.000F, -1.300F, -4.150F), v(0.100F, -1.000F, 0.100F), v(-0.050F, 0.140F, -1.000F), v(0.400F, -1.100F, 3.600F), v(0.000F, -1.100F, 5.600F), false, 0.00F, 0F, 0F,
            0.720F, v(6.400F, -3.840F, -9.920F), v(-0.340F, 0.920F, 0.100F), v(-0.840F, -0.100F, -0.500F)),
        new Hold(0.920F, v(0.000F, -1.300F, -4.150F), v(0.040F, -1.000F, 0.000F), v(-0.420F, 0.000F, -0.900F), v(-3.200F, -6.500F, 5.600F), v(-0.300F, -4.000F, 3.200F), true, 0.00F, 0F, 0F,
            0.660F, v(1.920F, -3.200F, -8.000F), v(0.000F, 0.990F, 0.050F), v(-0.340F, 0.050F, -0.930F))
    };

    /** Инструмент, который держат в руках (от скрипки до тубы), или null. */
    static Hold of(int inst) { return inst >= Hit.VIOLIN && inst <= Hit.TUBA ? ALL[inst - Hit.VIOLIN] : null; }

    private Holds() {}
}

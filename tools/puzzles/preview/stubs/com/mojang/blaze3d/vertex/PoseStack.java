package com.mojang.blaze3d.vertex;

import java.util.ArrayDeque;

public class PoseStack {
    public float x, y, sx = 1, sy = 1;
    private final ArrayDeque<float[]> stack = new ArrayDeque<>();

    public void pushPose() {
        stack.push(new float[] {x, y, sx, sy});
    }

    public void popPose() {
        float[] p = stack.pop();
        x = p[0];
        y = p[1];
        sx = p[2];
        sy = p[3];
    }

    public void translate(double a, double b, double c) {
        x += (float) a * sx;
        y += (float) b * sy;
    }

    public void scale(float a, float b, float c) {
        sx *= a;
        sy *= b;
    }

    public int depth() {
        return stack.size();
    }
}

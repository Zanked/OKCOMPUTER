package com.soundgarden.client;

/** Доля такта для публики, когда нот наперёд не знаем: живая игра или музыка с компьютера. Ловит темп по ударам. */
final class Beat {
    private double phase, period = 500;
    private long at, lastOnset = -10000;
    float power;
    /** Играет инструмент оркестра. */
    boolean classic;
    /** Где играют. */
    net.minecraft.world.phys.Vec3 where = net.minecraft.world.phys.Vec3.ZERO;

    double ms() { return period; }

    void frame(long now) {
        double dt = Math.min(250, now - at);
        at = now;
        phase += dt / period;
        power *= (float) Math.exp(-dt / 5000);
    }

    void onset(long now, float strength) {
        long d = now - lastOnset;
        power = Math.min(3, power + strength * 0.35F);
        if (d < 230) return;
        lastOnset = now;
        if (d < 1600) {
            double p = d;
            while (p > 760) p /= 2;
            while (p < 330) p *= 2;
            period += (p - period) * 0.18;
        }
        double off = phase - Math.rint(phase);                              // подтянуть ближайшую долю к удару
        phase -= off * 0.35;
    }

    double beats() { return phase; }
}

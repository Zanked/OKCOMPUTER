package com.soundgarden.motion;

/** Левая рука на грифе: не скачет за каждой нотой, а стоит в позиции и едет, только когда до лада пальцем не достать. */
public final class Neck {
    public final Spring s;
    private float base;

    public Neck(float at) {
        s = new Spring(at);
        base = at;
    }

    public void set(float at) { base = s.set(at); }

    /** @param room на сколько пальцы достают в каждую сторону, не двигая кисть */
    public float step(float want, float room, float dt, float tau) {
        if (want > base + room) base = want - room * 0.5F;
        else if (want < base - room) base = want + room * 0.5F;
        return s.to(base + (want - base) * 0.35F, dt, tau);
    }
}

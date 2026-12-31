package com.gruppa.music;

/** Какой записью сыграть касание и насколько её подтянуть. */
public final class Bank {
    public record Pick(String sound, float pitch, float gain) {}

    private static final String[] TONES = {"clean", "crunch", "lead"};
    private static final String[] DRUM = {"kick", "snare", "hat", "open", "pedal", "tom1", "tom2", "tom3", "crash", "ride", "bell", "stick", "ghost"};

    public static Pick pick(int inst, int hit, int ampTone) {
        int k = Hit.kind(hit), v = Hit.value(hit), t = Hit.tone(hit) == Hit.AMP ? ampTone : Hit.tone(hit);
        float g = 0.35F + 0.65F * Hit.vel(hit) / 15F;
        if (inst == Hit.DRUMS) return new Pick("drums." + DRUM[Math.min(k, DRUM.length - 1)], 1, g);
        if (k == Hit.CUT) return null;
        String base = inst == Hit.BASS ? "bass." + (t == 0 ? "clean" : "drive") : "guitar." + TONES[Math.min(t, 2)];
        if (k <= Hit.CHUG) {
            int r = Math.max(40, Math.min(51, v)), s = r & ~1;
            String q = t == 2 || k == Hit.CHUG ? "pow" : Hit.q(hit) == 1 ? "min" : "maj";
            return new Pick(base + "." + (k == Hit.DOWN ? "d" : k == Hit.UP ? "u" : "c") + s + "_" + q, semi(r - s), g);
        }
        if (k == Hit.NOTE) {
            int s = inst == Hit.BASS ? Math.max(28, Math.min(62, v & ~1)) : Math.max(40, Math.min(86, v & ~1));
            return new Pick(base + ".n" + s, semi(v - s), g);
        }
        int lo = inst == Hit.BASS ? 28 : 40, hi = inst == Hit.BASS ? 60 : 76, s = Math.max(lo, Math.min(hi, lo + Math.round((v - lo) / 4F) * 4));
        return new Pick(base + ".m" + s, semi(v - s), g);
    }

    public static float semi(float n) { return (float) Math.pow(2, Math.max(-12, Math.min(12, n)) / 12); }

    private Bank() {}
}

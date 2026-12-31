package com.gruppa.music;

/** Какой записью сыграть касание и насколько её подтянуть. */
public final class Bank {
    public record Pick(String sound, float pitch, float gain) {}

    private static final String[] TONES = {"clean", "crunch", "lead"};
    private static final String[] DRUM = {"kick", "snare", "hat", "open", "pedal", "tom1", "tom2", "tom3", "crash", "ride", "bell", "stick", "snare", "kick2", "crash2", "china", "splash", "tom4", "half"};
    /** Сколько слоёв силы у каждого барабана: от тихого к сильному. */
    private static final int[] LAYERS = {2, 3, 2, 1, 1, 2, 2, 2, 1, 2, 1, 1, 3, 2, 1, 1, 1, 2, 1};
    /** Сколько записей подряд, прежде чем повториться. */
    private static final int[] TAKES = {4, 4, 4, 2, 2, 2, 2, 2, 2, 2, 2, 1, 4, 4, 2, 2, 2, 2, 2};
    public static final String[] KITS = {"metal", "raw"};

    /** Запись барабана: слой по силе удара, take — номер подряд, чтобы дробь не стучала одним и тем же звуком. */
    public static Pick drum(int hit, int kit, int take) {
        int k = Math.min(Hit.drumKind(hit), DRUM.length - 1), v = Hit.vel(hit), n = LAYERS[k];
        int layer = k == Hit.GHOST ? 1 : n == 1 ? 1 : n == 2 ? (v >= 10 ? 2 : 1) : v >= 12 ? 3 : v >= 8 ? 2 : 1;
        float g = n == 1 || k == Hit.GHOST ? 0.45F + 0.55F * v / 15F : n == 2 ? (layer == 2 ? 0.55F + 0.03F * v : 0.42F + 0.04F * v) : layer == 3 ? 0.55F + 0.03F * v : layer == 2 ? 0.45F + 0.04F * v : 0.4F + 0.05F * v;
        return new Pick("drums." + KITS[kit & 1] + "." + DRUM[k] + layer + "_" + (1 + Math.floorMod(take, TAKES[k])), 1, Math.min(1, g));
    }

    public static Pick pick(int inst, int hit, int ampTone) {
        int k = Hit.kind(hit), v = Hit.value(hit), t = Hit.tone(hit) == Hit.AMP ? ampTone : Hit.tone(hit);
        float g = 0.35F + 0.65F * Hit.vel(hit) / 15F;
        if (inst == Hit.DRUMS) return drum(hit, 0, 0);
        if (k == Hit.CUT || k == Hit.BEND) return null;
        String base = inst == Hit.BASS ? "bass." + (t == 0 ? "clean" : "drive") : "guitar." + TONES[Math.min(t, 2)];
        if (k <= Hit.CHUG) {
            int r = Math.max(40, Math.min(51, v)), s = r & ~1;
            String q = t == 2 || k == Hit.CHUG ? "pow" : Hit.q(hit) == 1 ? "min" : "maj";
            return new Pick(base + "." + (k == Hit.DOWN ? "d" : k == Hit.UP ? "u" : "c") + s + "_" + q, semi(r - s), g);
        }
        if (k == Hit.SQUEAL && inst == Hit.GUITAR) {
            int s = Math.max(40, Math.min(68, 40 + Math.round((v - 40) / 4F) * 4));
            return new Pick("guitar.lead.q" + s, semi(v - s), g);
        }
        if (k == Hit.LEGATO && inst == Hit.GUITAR && t > 0) return hold(v, t, g);
        if (k == Hit.NOTE || k == Hit.LEGATO || k == Hit.SQUEAL) {
            int s = inst == Hit.BASS ? Math.max(28, Math.min(62, v & ~1)) : Math.max(40, Math.min(86, v & ~1));
            return new Pick(base + ".n" + s, semi(v - s), g);
        }
        int lo = inst == Hit.BASS ? 28 : 40, hi = inst == Hit.BASS ? 60 : 76, s = Math.max(lo, Math.min(hi, lo + Math.round((v - lo) / 4F) * 4));
        return new Pick(base + ".m" + s, semi(v - s), g);
    }

    /** Тянущаяся нота без атаки, по кругу: для связной игры и бесконечного сустейна. */
    public static Pick hold(int v, int tone, float gain) {
        int s = Math.max(40, Math.min(84, 40 + Math.round((v - 40) / 4F) * 4));
        return new Pick("guitar." + (tone == 1 ? "crunch" : "lead") + ".s" + s, semi(v - s), gain);
    }

    public static float semi(float n) { return (float) Math.pow(2, Math.max(-12, Math.min(12, n)) / 12); }

    private Bank() {}
}

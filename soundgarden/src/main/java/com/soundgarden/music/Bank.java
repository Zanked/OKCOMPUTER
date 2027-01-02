package com.soundgarden.music;

/** Какой записью сыграть касание и насколько её подтянуть. */
public final class Bank {
    public record Pick(String sound, float pitch, float gain) {}

    private static final String[] DRUM = {"kick", "snare", "hat", "open", "pedal", "tom1", "tom2", "tom3", "crash", "ride", "bell", "stick", "snare", "kick2", "crash2", "china", "splash", "tom4", "half"};
    /** Сколько слоёв силы у каждого барабана: от тихого к сильному. */
    private static final int[] LAYERS = {2, 3, 2, 1, 1, 2, 2, 2, 1, 2, 1, 1, 3, 2, 1, 1, 1, 2, 1};
    /** Сколько записей подряд, прежде чем повториться. */
    private static final int[] TAKES = {4, 4, 4, 2, 2, 2, 2, 2, 2, 2, 2, 1, 4, 4, 2, 2, 2, 2, 2};
    private static final String[] SHOUTS = {"hey", "go", "scream"};
    public static final String[] KITS = {"metal", "raw"};

    /** Запись барабана: слой по силе удара, take — номер подряд, чтобы дробь не стучала одним и тем же звуком. */
    public static Pick drum(int hit, int kit, int take) {
        int k = Math.min(Hit.drumKind(hit), DRUM.length - 1), v = Hit.vel(hit), n = LAYERS[k];
        int layer = k == Hit.GHOST ? 1 : n == 1 ? 1 : n == 2 ? (v >= 10 ? 2 : 1) : v >= 12 ? 3 : v >= 8 ? 2 : 1;
        float g = n == 1 || k == Hit.GHOST ? 0.45F + 0.55F * v / 15F : n == 2 ? (layer == 2 ? 0.55F + 0.03F * v : 0.42F + 0.04F * v) : layer == 3 ? 0.55F + 0.03F * v : layer == 2 ? 0.45F + 0.04F * v : 0.4F + 0.05F * v;
        return new Pick("drums." + KITS[kit & 1] + "." + DRUM[k] + layer + "_" + (1 + Math.floorMod(take, TAKES[k])), 1, Math.min(1, g));
    }

    /** @param ampTone звук усилителя (номер в Tone); take — который по счёту удар, чтобы подряд не звучала одна и та же запись */
    public static Pick pick(int inst, int hit, int ampTone, int take) {
        if (inst == Hit.DRUMS) return drum(hit, 0, take);
        if (inst == Hit.KEYS) {
            Pick[] p = keys(hit);
            return p.length == 0 ? null : p[0];
        }
        int k = Hit.kind(hit), v = Hit.value(hit);
        if (k == Hit.CUT || k == Hit.BEND) return null;
        if (inst == Hit.VOICE) {
            float loud = 0.4F + 0.6F * Hit.vel(hit) / 15F;
            if (k == Hit.SQUEAL) return new Pick("voice." + SHOUTS[Math.min(v, SHOUTS.length - 1)] + (1 + Math.floorMod(take, 3)), 1, loud);
            return near(Hit.q(hit) == 1 ? "voice.ah" : "voice.oh", v, v, 48, 68, 2, loud);
        }
        float g = 0.35F + 0.65F * Hit.vel(hit) / 15F;
        Tone t = Tone.of(ampTone);
        if (inst == Hit.BASS) {
            int b = Hit.sound(hit) > 0 ? Hit.sound(hit) : BassTone.of(ampTone);
            if (k == Hit.LEGATO) g *= 0.8F;                                  // связно — без щелчка пальца, мягче
            return bass(b, k, v + (k == Hit.NOTE ? take & 1 : 0), v, g);
        }
        String base = "guitar." + t.id;
        if (k <= Hit.CHUG) {
            int r = Math.max(40, Math.min(51, v)), s = r & ~1;
            String q = k == Hit.CHUG ? "_" : !t.full ? "_pow" : Hit.q(hit) == 1 ? "_min" : "_maj";
            if (k != Hit.UP) q += 1 + (take & 1);
            return new Pick(base + "." + (k == Hit.DOWN ? "d" : k == Hit.UP ? "u" : "c") + s + q, semi(r - s), g);
        }
        if (k == Hit.SQUEAL && t.dirty) return near(base + ".q", v, v, 40, 68, 4, g);
        if (k == Hit.MUTE) return near(base + ".m", v + (take & 1) * 3, v, 40, 76, 4, g);
        if (k == Hit.LEGATO) return near(base + ".h", v, v, 40, 88, 4, g);
        return near(base + ".n", v + (take & 1) * 2, v, 40, 88, 2, g);           // через раз — соседняя запись: дробь не строчит, как пулемёт
    }

    /** Плотные звуки тише, чтобы все характеры стояли вровень. */
    private static final float[] BASS_GAIN = {1, 0.95F, 0.88F, 1, 0.84F, 0.86F, 0.86F, 1};

    /** Бас: q — у слэпа струну поддели, у остальных просто сильнее. */
    private static Pick bass(int b, int k, int like, int v, float g) {
        String base = "bass." + BassTone.IDS[b];
        g *= BASS_GAIN[b];
        boolean drive = b == BassTone.DRIVE;
        if (k == Hit.MUTE) return near(base + ".m", v, v, 28, 60, drive ? 4 : 8, g);
        if (k == Hit.SQUEAL && b == BassTone.SLAP) return near(base + ".p", v, v, 40, 67, 3, Math.min(1, g * 1.05F));
        return near(base + ".n", like, v, 28, drive ? 62 : 64, drive ? 2 : 3, g);
    }

    public static final String[] KEYS = {"piano", "rhodes", "organ", "synth"};

    /** Звуки одного касания клавиш: нота или аккорд — бас левой рукой и трезвучие правой. */
    public static Pick[] keys(int hit) { return keys(hit, false); }

    /** upright — звучит пианино, а не рояль. */
    public static Pick[] keys(int hit, boolean upright) {
        int k = Hit.kind(hit), v = Hit.value(hit), t = Hit.tone(hit), step = t == Hit.RHODES || upright ? 4 : 3;
        if (k == Hit.CUT || k == Hit.BEND) return new Pick[0];
        String b = "keys." + (upright ? "upright" : KEYS[t]) + ".";
        float g = 0.35F + 0.65F * Hit.vel(hit) / 15F;
        if (k > Hit.CHUG) return new Pick[]{near(b, v, v, 36, 84, step, g * 0.9F)};
        int[] notes = Key.triad(v % 12, Hit.q(hit));
        int low = k == Hit.UP ? 0 : 1;
        Pick[] p = new Pick[notes.length + low];
        if (low > 0) p[0] = near(b, v, v, 36, 84, step, g * 0.66F);
        for (int i = 0; i < notes.length; i++) p[i + low] = near(b, notes[i], notes[i], 36, 84, step, g * 0.5F);
        return p;
    }

    /** Октавер: что добавить к ноте. Гитаре и клавишам — октаву вниз, басу — вверх: ниже его уже не слышно. */
    public static Pick octave(int inst, int hit, int ampTone) {
        int k = Hit.kind(hit), v = Hit.value(hit) + (inst == Hit.BASS ? 12 : -12);
        float g = 0.35F + 0.65F * Hit.vel(hit) / 15F;
        if (k == Hit.CUT || k == Hit.BEND || inst == Hit.DRUMS || inst == Hit.VOICE) return null;
        if (inst == Hit.KEYS) {
            int t = Hit.tone(hit);
            while (v < 28) v += 12;
            return near("keys." + KEYS[t] + ".", v, v, 36, 84, t == Hit.RHODES ? 4 : 3, g * 0.6F);
        }
        if (inst == Hit.GUITAR && v > 62) return near("guitar." + Tone.of(ampTone).id + ".n", v, v, 40, 88, 2, g * 0.75F);
        return bass(inst == Hit.BASS && Hit.sound(hit) > 0 ? Hit.sound(hit) : BassTone.of(ampTone), k == Hit.CHUG ? Hit.MUTE : k, v, v, g * 0.8F);
    }

    // ---------------------------------------------------------------- оркестр
    /** Записи инструмента: протяжные, короткие и щипком — от какой ноты, до какой и через сколько. */
    private record Set(String id, int lo, int hi, int step, int shortHi, boolean pluck, float gain) {}

    private static final Set[] ORCH = {
        new Set("violin", 55, 103, 4, 103, true, 0.72F), new Set("cello", 36, 76, 4, 72, true, 0.80F), new Set("contrabass", 28, 56, 4, 52, true, 0.80F),
        new Set("flute", 60, 96, 4, 96, false, 0.74F), new Set("oboe", 58, 90, 4, 88, false, 0.66F), new Set("clarinet", 50, 90, 4, 86, false, 0.72F), new Set("bassoon", 34, 70, 4, 70, false, 0.74F), new Set("sax", 44, 80, 4, 80, false, 0.78F),
        new Set("trumpet", 53, 85, 4, 83, false, 0.84F), new Set("horn", 40, 76, 4, 76, false, 0.80F), new Set("trombone", 36, 72, 4, 72, false, 0.84F), new Set("tuba", 28, 60, 4, 58, false, 0.86F), new Set("harp", 28, 100, 6, 100, false, 0.74F)};
    private static final String[] PERC = {"bd", "sn", "cym", "sus", "tri", "tam", "gong"};
    public static final String VOWELS = "aeo";
    /** Дольше этого запись не тянется: нота возьмётся заново, мс. */
    public static final int LONGEST = 3300;

    public static Pick orch(int inst, int hit, int take) {
        int k = Hit.kind(hit), v = Hit.value(hit);
        if (k == Hit.CUT || k == Hit.BEND) return null;
        float g = 0.25F + 0.75F * Hit.vel(hit) / 15F;
        if (inst == Hit.PERCUSSION) return new Pick("orch.perc." + PERC[Math.min(v, PERC.length - 1)] + (v == Hit.GONG ? 1 : 1 + (take & 1)), 1, g);
        if (inst == Hit.TIMPANI) return near("orch.timpani.s", v, v, 40, 55, 3, g);
        if (inst == Hit.OPERA) {
            boolean male = Hit.q(hit) == 1;
            return near("orch.opera." + (male ? "m" : "f") + VOWELS.charAt(Math.min(2, Hit.tone(hit))), v, v, male ? 43 : 57, male ? 71 : 89, 4, Math.min(1, g * 1.15F));
        }
        Set s = ORCH[inst - Hit.VIOLIN];
        g *= s.gain;
        if (k == Hit.PLUCK && s.pluck) return near("orch." + s.id + ".p", v, v, s.lo, inst == Hit.VIOLIN ? 97 : s.shortHi, 6, Math.min(1, g * 1.1F));
        if (k == Hit.MUTE && inst != Hit.HARP) return near("orch." + s.id + ".t", v, v, s.lo, s.shortHi, 6, g);
        return near("orch." + s.id + ".s", v, v, s.lo, s.hi, s.step, g);
    }

    /** Крайние ноты инструмента. */
    public static int low(int inst, boolean male) { return inst == Hit.OPERA ? male ? 41 : 57 : inst == Hit.TIMPANI ? 38 : inst == Hit.PERCUSSION ? 0 : ORCH[inst - Hit.VIOLIN].lo; }
    public static int high(int inst, boolean male) { return inst == Hit.OPERA ? male ? 72 : 91 : inst == Hit.TIMPANI ? 57 : inst == Hit.PERCUSSION ? 6 : ORCH[inst - Hit.VIOLIN].hi + 2; }

    /** Ближайшая запись к ноте like, подогнанная под ноту v. */
    private static Pick near(String base, int like, int v, int lo, int hi, int step, float g) {
        int s = Math.max(lo, Math.min(hi, lo + Math.floorDiv(like - lo + (step - 1) / 2, step) * step));
        while (v - s > 12) v -= 12;                                        // выше некуда — октавой ниже, но не мимо ноты
        return new Pick(base + s, semi(v - s), g);
    }

    /** Тянущаяся нота без атаки, по кругу: для бесконечного сустейна. */
    public static Pick hold(int v, int tone, float gain) { return near("guitar." + Tone.of(tone).id + ".s", v, v, 40, 88, 4, gain); }

    public static float semi(float n) { return (float) Math.pow(2, Math.max(-12, Math.min(12, n)) / 12); }

    private Bank() {}
}

package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.apps.Wrap;
import com.retrotech.client.os.gen.OsAtlas;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/**
 * «Рыжик» — говорящий кот в 3D: живёт в уютной комнате, повторяет написанное смешным голоском, мурчит, когда
 * гладишь, обижается, если тыкать в голову, уши или хвост, ест рыбку. Сытость и радость понемногу убывают и
 * хранятся в настройках телефона. Окно с небом следует за временем суток в мире.
 */
final class PhoneCat implements PhoneApp {
    private static final int W = PhoneView.W, H = PhoneView.H, TOP = 13;
    private static final ItemStack FISH = new ItemStack(Items.COD);
    private static final float BLEND = 0.18F;
    /** Камера: чуть справа и сверху, смотрит на кота и угол комнаты. */
    private static final float[] CAM_EYE = {0.5F, -2.7F, 1.2F}, CAM_AT = {-0.12F, 0.4F, 0.62F};
    private static final float CAM_F = 178, CAM_Y = 68;

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private static final class Heart {
        float x, y, vx, born;
    }

    private final String color;
    private final List<Hit> hits = new ArrayList<>();
    private final Random rnd = new Random();
    private final List<Heart> hearts = new ArrayList<>();
    // анимации
    private int cur = CatModel.IDLE, prev = CatModel.IDLE;
    private float curStart, prevStart, blendStart = -10;
    private boolean curLoop = true, prevLoop = true;
    private float[] poseA, poseB, pose;
    private int exprOverride = -1;
    private float exprUntil;
    // речь
    private String say;
    private float sayStart, sayEnd;
    private boolean sayTyped;                       // печатается по мере голоса (за игроком), а не сразу
    private int sayMood;                            // настроение голоса: 0 обычный, 1 радостный, 2 сердитый
    private float micPulse;
    private final StringBuilder input = new StringBuilder();
    private boolean typing;
    // еда
    private float fishStart = -10;
    private boolean fishEat;
    private float chewUntil, nextChew;
    // касания
    private boolean pressed, moved;
    private int pressX, pressY, lastX, lastY, pressPart = -1;
    private float stroke, petUntil, nextPurr, joyTick;
    private float nextIdle = 6;
    private boolean greeted, micErrorShown;
    private long t0 = System.nanoTime();
    // экранные рамки деталей (для попадания пальцем)
    private float[] headBox, bodyBox, tailBox, earLBox, earRBox;
    private CatModel.View view;

    PhoneCat(String color) {
        this.color = color;
    }

    private float now() {
        return (System.nanoTime() - t0) / 1e9F;
    }

    private PhonePrefs.P prefs() {
        return PhonePrefs.get(color);
    }

    // ------------------------------------------------------------------ сытость и радость
    /** Убывание со временем: сытость −1 за 3 минуты, радость −1 за 2 минуты. */
    private void decay() {
        PhonePrefs.P p = prefs();
        long t = System.currentTimeMillis();
        if (p.catAt == 0) {
            p.catAt = t;
            return;
        }
        long passed = t - p.catAt;
        int food = (int) (passed / 180_000L), joy = (int) (passed / 120_000L);
        if (food == 0 && joy == 0) return;
        p.catFood = Math.max(0, p.catFood - food);
        p.catJoy = Math.max(0, p.catJoy - joy);
        p.catAt = t - passed % 120_000L;
        PhonePrefs.save();
    }

    private void addFood(int d) {
        PhonePrefs.P p = prefs();
        p.catFood = Math.max(0, Math.min(100, p.catFood + d));
        PhonePrefs.save();
    }

    private void addJoy(int d) {
        PhonePrefs.P p = prefs();
        p.catJoy = Math.max(0, Math.min(100, p.catJoy + d));
        PhonePrefs.save();
    }

    // ------------------------------------------------------------------ анимации и звуки
    private void play(int anim, boolean loop) {
        if (anim == cur && loop && curLoop) return;
        prev = cur;
        prevStart = curStart;
        prevLoop = curLoop;
        blendStart = now();
        cur = anim;
        curStart = now();
        curLoop = loop;
    }

    private void face(int expr, float seconds) {
        exprOverride = expr;
        exprUntil = now() + seconds;
    }

    private static void sound(SoundEvent e, float pitch, float vol) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, vol));
    }

    private float volume() {
        return PhonePrefs.volume() / 100F * CatGl.masterVolume();
    }

    /** Своя фраза: облачко и милый синтезированный голосок (mood: 0 обычный, 1 радостный, 2 сердитый). */
    private void speak(String text, float seconds, int mood) {
        say = text;
        sayStart = now();
        sayTyped = false;
        sayMood = mood;
        short[] v = CatAudio.voice(text, mood);
        CatAudio.play(v, volume());
        sayEnd = now() + Math.max(seconds, CatAudio.seconds(v) + 0.8F);
    }

    /** Облачко без голоса (мурлыканье поверх звука мурчания). */
    private void think(String text, float seconds) {
        say = text;
        sayStart = now();
        sayEnd = now() + seconds;
        sayTyped = false;
    }

    /** Повторить написанное: облачко печатается по мере голоса, губы двигаются в такт. */
    private void repeat(String text) {
        say = text;
        sayStart = now() + 0.06F;
        sayTyped = true;
        sayMood = 1;
        short[] v = CatAudio.voice(text, 1);
        CatAudio.play(v, volume());
        sayEnd = sayStart + CatAudio.seconds(v) + 1.2F;
        play(CatModel.TALK, true);
        addJoy(2);
    }

    /** Повторить услышанное в микрофон — ускоренным милым голосом. */
    private void repeatVoice(short[] pcm) {
        short[] v = CatAudio.chipmunk(pcm, 1.6F);
        if (v.length == 0) return;
        CatAudio.play(v, volume());
        say = null;
        sayMood = 1;
        play(CatModel.TALK, true);
        addJoy(2);
        nextIdle = Math.max(nextIdle, now() + 8);
    }

    // ------------------------------------------------------------------ кадр
    @Override
    public boolean lightStatus() {
        return !night();
    }

    private boolean night() {
        var lvl = Minecraft.getInstance().level;
        if (lvl == null) return false;
        long t = Math.floorMod(lvl.getDayTime(), 24000L);
        return t >= 13000 && t < 23000;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my) {
        hits.clear();
        float t = now();
        decay();
        PhonePrefs.P p = prefs();
        boolean n = night();
        fill(g, 0, 0, W, H, n ? 0xFF1E2040 : 0xFFFFDCC0);
        CatModel m = CatModel.get();
        if (view == null) view = new CatModel.View(W / 2F, CAM_Y, CAM_F, CAM_EYE, CAM_AT);
        if (m != null) {
            if (pose == null) {
                pose = new float[m.parts * 12];
                poseA = new float[pose.length];
                poseB = new float[pose.length];
            }
            update(m, t);
            CatGl.draw(g, CatRoom.get(), m, pose, expr(m, t), view, n, fade);
            headBox = m.box(pose, CatModel.HEAD, view);
            bodyBox = m.box(pose, CatModel.BODY, view);
            tailBox = union(m.box(pose, CatModel.TAIL_A, view), m.box(pose, CatModel.TAIL_B, view));
            earLBox = m.box(pose, CatModel.EAR_L, view);
            earRBox = m.box(pose, CatModel.EAR_R, view);
        } else {
            textCentered(g, "…", W / 2, H / 2, Theme.TEXT2, true, W - 20);
        }
        if (CatAudio.micError() != null && !micErrorShown) {
            micErrorShown = true;
            think(tr("os.retrotech.phone.cat.no_mic"), 3);
        }
        hearts(g, t);
        fishFlight(g, t);
        bubble(g, t);
        meters(g, p);
        if (typing) inputBar(g, mx, my);
        else buttons(g, mx, my);
        if (!greeted && m != null) {
            greeted = true;
            speak(tr("os.retrotech.phone.cat.hi"), 2.6F, 1);
        }
    }

    private static float[] union(float[] a, float[] b) {
        return new float[] {Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[2], b[2]), Math.max(a[3], b[3])};
    }

    private int expr(CatModel m, float t) {
        if (CatAudio.playing() && sayMood != 2) {                       // рот открывается в такт голосу
            if (CatAudio.level() > 0.18F) return CatModel.EXPR_TALK;
            return exprOverride == CatModel.EXPR_HAPPY && t < exprUntil ? CatModel.EXPR_HAPPY : CatModel.EXPR_NORMAL;
        }
        if (exprOverride >= 0 && t < exprUntil) return exprOverride;
        exprOverride = -1;
        return m.exprAt(cur, t - curStart, curLoop);
    }

    /** Ход анимаций, речи, еды и случайных «мяу». */
    private void update(CatModel m, float t) {
        // разовые анимации кончаются — назад к покою (или болтовня, пока говорит)
        if (!curLoop && t - curStart >= m.seconds(cur)) play(CatModel.IDLE, true);
        boolean talking = CatAudio.playing() && sayMood != 2;
        boolean chewing = t < chewUntil;
        if (cur == CatModel.TALK && curLoop && !talking && !chewing) play(CatModel.IDLE, true);
        if (pressPart >= 0 && pressed && t < petUntil && cur != CatModel.PET) play(CatModel.PET, true);
        if (cur == CatModel.PET && curLoop && t >= petUntil) play(CatModel.IDLE, true);
        if (talking && cur != CatModel.TALK && cur != CatModel.PET && curLoop) play(CatModel.TALK, true);
        // микрофон: услышали фразу — повторяем
        if (CatAudio.micOn()) {
            CatAudio.ping();
            short[] h = CatAudio.takeHeard();
            if (h != null) repeatVoice(h);
        }
        if (chewing && t >= nextChew) {
            sound(SoundEvents.CAT_EAT, 1.1F + rnd.nextFloat() * 0.2F, 0.6F);
            nextChew = t + 0.45F;
        }
        // мурлыканье и радость, пока гладят
        if (t < petUntil && t >= nextPurr) {
            sound(SoundEvents.CAT_PURR, 1.15F, 0.7F);
            nextPurr = t + 1.1F;
        }
        if (t < petUntil && t >= joyTick) {
            addJoy(1);
            joyTick = t + 0.5F;
            Heart h = new Heart();
            h.x = (headBox != null ? (headBox[0] + headBox[2]) / 2 : W / 2F) + rnd.nextInt(21) - 10;
            h.y = headBox != null ? headBox[1] + 4 : 50;
            h.vx = (rnd.nextFloat() - 0.5F) * 8;
            h.born = t;
            hearts.add(h);
        }
        // сам по себе: мяукнет и скажет, чего хочет
        if (t > nextIdle && (say == null || t > sayEnd) && !pressed && !typing && !CatAudio.playing() && !CatAudio.hearing()) {
            PhonePrefs.P p = prefs();
            String key = p.catFood < 30 ? "hungry" : p.catJoy < 30 ? "bored" : "idle" + rnd.nextInt(3);
            if (rnd.nextInt(3) == 0) sound(p.catFood < 30 ? SoundEvents.CAT_BEG_FOR_FOOD : SoundEvents.CAT_AMBIENT, 1.45F + rnd.nextFloat() * 0.2F, 0.5F);
            else speak(tr("os.retrotech.phone.cat." + key), 2.4F, p.catJoy < 30 ? 0 : 1);
            if (p.catJoy < 30 && rnd.nextBoolean()) play(CatModel.ANGRY_TAIL, false);
            nextIdle = t + 10 + rnd.nextInt(10);
        }
        // поза: текущая и плавный переход от прежней
        m.pose(cur, t - curStart, curLoop, poseB);
        float k = (t - blendStart) / BLEND;
        if (k < 1) {
            m.pose(prev, t - prevStart, prevLoop, poseA);
            CatModel.mix(poseA, poseB, Anim.easeOut(Math.max(0, k)), pose);
        } else System.arraycopy(poseB, 0, pose, 0, pose.length);
        for (int q = 0; q < pose.length; q += 12) {                       // кот стоит на коврике ближе к камере
            pose[q + 3] += CatRoom.CAT_X;
            pose[q + 7] += CatRoom.CAT_Y;
        }
    }

    // ------------------------------------------------------------------ интерфейс
    private void meters(GuiGraphics g, PhonePrefs.P p) {
        int y = TOP + 3;
        chip(g, 5, y, p.catFood, 0xFFFF9F0A, true);
        chip(g, 63, y, p.catJoy, 0xFFFF4F6B, false);
    }

    private static void chip(GuiGraphics g, int x, int y, int v, int color, boolean fish) {
        int w = 56;
        pill(g, x, y, w, 11, 0x99FFFFFF);
        if (fish) item(g, FISH, x + 2, y + 1, 9);
        else glyph(g, OsAtlas.G_HEART, x + 3, y + 2, color);
        int bx = x + 14, bw = w - 18;
        pill(g, bx, y + 4, bw, 3, 0x33000000);
        int f = Math.round(bw * v / 100F);
        if (f > 0) pill(g, bx, y + 4, Math.max(3, f), 3, v < 30 ? 0xFFFF3B30 : color);
    }

    private void buttons(GuiGraphics g, int mx, int my) {
        int y = H - 24;
        roundButton(g, W / 2 - 42, y, mx, my, () -> feed(), true);
        micButton(g, W / 2 - 12, y - 2, mx, my);
        roundButton(g, W / 2 + 22, y, mx, my, () -> {
            typing = true;
            input.setLength(0);
            PhoneOs.click(1.3F);
        }, false);
        // под котом: «слушаю», уровень голоса или ошибка микрофона
        if (CatAudio.micOn()) {
            boolean h = CatAudio.hearing();
            String s = tr(h ? "os.retrotech.phone.cat.hearing" : "os.retrotech.phone.cat.listening");
            int tw = width(s, false) + 22, x = W / 2 - tw / 2, cy = y - 15;
            pill(g, x, cy, tw, 11, 0xCC000000);
            disc(g, x + 4, cy + 3, 5, h ? 0xFFFF3B30 : 0xFF34C759);
            text(g, s, x + 12, cy + 2, 0xFFFFFFFF, false, tw - 14);
        }
    }

    private void micButton(GuiGraphics g, int x, int y, int mx, int my) {
        boolean on = CatAudio.micOn(), over = in(x, y, 24, 24, mx, my);
        float lvl = CatAudio.micLevel();
        micPulse += (lvl - micPulse) * 0.3F;
        if (on) disc(g, x - 2 - Math.round(micPulse * 3), y - 2 - Math.round(micPulse * 3), 28 + Math.round(micPulse * 6), 0x40FF3B30);
        disc(g, x, y + 1, 24, 0x33000000);
        disc(g, x, y, 24, on ? 0xFFFF3B30 : over ? 0xFFFFFFFF : 0xE6FFFFFF);
        glyphCentered(g, OsAtlas.G_MIC, x + 12, y + 12, on ? 0xFFFFFFFF : 0xFFFF8A3D);
        hits.add(new Hit(x - 2, y - 2, 28, 28, () -> {
            PhoneOs.click(1.3F);
            if (CatAudio.micOn()) CatAudio.stopMic();
            else {
                micErrorShown = false;
                CatAudio.startMic();
                think(tr("os.retrotech.phone.cat.say_hi"), 2.2F);
            }
        }));
    }

    private void roundButton(GuiGraphics g, int x, int y, int mx, int my, Runnable r, boolean fish) {
        boolean over = in(x, y, 20, 20, mx, my);
        disc(g, x, y + 1, 20, 0x33000000);
        disc(g, x, y, 20, over ? 0xFFFFFFFF : 0xE6FFFFFF);
        if (fish) item(g, FISH, x + 4, y + 4, 12);
        else glyphCentered(g, OsAtlas.G_COMMENT, x + 10, y + 10, 0xFFFF8A3D);
        hits.add(new Hit(x - 2, y - 2, 24, 24, r));
    }

    private void inputBar(GuiGraphics g, int mx, int my) {
        int y = H - 20;
        rect(g, 5, y, W - 10, 15, 7, 0xF2FFFFFF);
        boolean has = input.length() > 0;
        int tw = W - 10 - (has ? 22 : 10);
        if (!has) text(g, tr("os.retrotech.phone.cat.field"), 11, y + 4, 0xFF9A9AA0, false, tw);
        else {
            String s = input.toString();
            while (width(s, false) > tw - 2 && s.length() > 1) s = s.substring(1);
            text(g, s, 11, y + 4, 0xFF1D1D1F, false, tw);
            if (System.currentTimeMillis() / 500 % 2 == 0) fill(g, 12 + width(s, false), y + 4, 1, 7, 0xFFFF8A3D);
        }
        if (has) {
            int sx = W - 20, sy = y + 2;
            boolean os = in(sx, sy, 11, 11, mx, my);
            disc(g, sx, sy, 11, os ? 0xFFE0702A : 0xFFFF8A3D);
            glyphCentered(g, OsAtlas.G_CHEV_U, sx + 5, sy + 5, 0xFFFFFFFF);
            hits.add(new Hit(sx - 2, sy - 2, 15, 15, this::sendSay));
        }
    }

    private void sendSay() {
        String s = input.toString().strip();
        typing = false;
        input.setLength(0);
        if (!s.isEmpty()) repeat(s);
    }

    private void bubble(GuiGraphics g, float t) {
        if (say == null || t > sayEnd) return;
        float a = Math.min(1, (t - sayStart) / 0.15F) * Math.min(1, (sayEnd - t) / 0.25F);
        float voiceLen = Math.max(0.3F, sayEnd - sayStart - 1.2F);
        String shown = sayTyped ? say.substring(0, Math.min(say.length(), Math.max(1, Math.round(say.length() * Math.min(1, (t - sayStart) / voiceLen)) + 1))) : say;
        List<String> lines = Wrap.clamp(shown, W - 22, false, 3);
        int bw = 0;
        for (String l : Wrap.clamp(say, W - 22, false, 3)) bw = Math.max(bw, width(l, false));
        bw = Math.max(20, bw + 10);
        int bh = Wrap.clamp(say, W - 22, false, 3).size() * 9 + 5;
        float headTop = headBox != null ? headBox[1] : 50;
        int hx = headBox != null ? Math.round((headBox[0] + headBox[2]) / 2) : W / 2;
        int by = Math.max(TOP + 17, Math.round(headTop) - 6 - bh);
        int bx = Math.max(5, Math.min(W - 5 - bw, hx - bw / 2 + 8));
        float base = fade;
        fade = base * Math.max(0, a);
        try {
            rect(g, bx, by + 1, bw, bh, 6, 0x26000000);
            rect(g, bx, by, bw, bh, 6, 0xFFFFFFFF);
            int tx = Math.max(bx + 6, Math.min(bx + bw - 9, hx));
            fill(g, tx, by + bh, 4, 1, 0xFFFFFFFF);
            fill(g, tx, by + bh + 1, 3, 1, 0xFFFFFFFF);
            fill(g, tx, by + bh + 2, 1, 1, 0xFFFFFFFF);
            for (int i = 0; i < lines.size(); i++) text(g, lines.get(i), bx + 5, by + 3 + i * 9, 0xFF1D1D1F, false, bw - 8);
        } finally {
            fade = base;
        }
    }

    private void hearts(GuiGraphics g, float t) {
        hearts.removeIf(h -> t - h.born > 1.2F);
        float base = fade;
        for (Heart h : hearts) {
            float age = t - h.born;
            fade = base * Math.max(0, 1 - age / 1.2F);
            glyph(g, OsAtlas.G_HEART, Math.round(h.x + h.vx * age), Math.round(h.y - age * 22), 0xFFFF4F6B);
        }
        fade = base;
    }

    // ------------------------------------------------------------------ еда
    private void feed() {
        float t = now();
        if (t - fishStart < 1.6F) return;
        PhoneOs.click(1.3F);
        if (prefs().catFood >= 95) {                                    // сыт — фыркает
            play(CatModel.ANGRY_TAIL, false);
            speak(tr("os.retrotech.phone.cat.full"), 1.8F, 0);
            return;
        }
        fishStart = t;
        fishEat = false;
    }

    private void fishFlight(GuiGraphics g, float t) {
        float k = (t - fishStart) / 0.5F;
        if (k < 0 || k > 1) {
            if (k > 1 && !fishEat && fishStart > 0) {                  // долетела — ест
                fishEat = true;
                chewUntil = t + 1.4F;
                nextChew = t;
                play(CatModel.TALK, true);
                face(CatModel.EXPR_HAPPY, 1.6F);
                addFood(25);
                addJoy(3);
                speak(tr("os.retrotech.phone.cat.yum"), 1.6F, 1);
            }
            return;
        }
        float sx = W / 2F - 26, sy = H - 20;
        float tx = headBox != null ? (headBox[0] + headBox[2]) / 2 : W / 2F, ty = headBox != null ? headBox[1] + (headBox[3] - headBox[1]) * 0.7F : 70;
        float e = Anim.easeOut(k);
        float x = sx + (tx - sx) * e, y = sy + (ty - sy) * e - (float) Math.sin(k * Math.PI) * 18;
        float s = 12 - 4 * k;
        item(g, FISH, Math.round(x - s / 2), Math.round(y - s / 2), Math.round(s));
    }

    // ------------------------------------------------------------------ касания
    private static boolean inBox(float[] b, int x, int y, int pad) {
        return b != null && x >= b[0] - pad && x <= b[2] + pad && y >= b[1] - pad && y <= b[3] + pad;
    }

    /** Во что попал палец: 0 уши, 1 голова, 2 туловище, 3 хвост, −1 мимо. */
    private int partAt(int x, int y) {
        if (inBox(earLBox, x, y, 1) || inBox(earRBox, x, y, 1)) return 0;
        if (inBox(headBox, x, y, 0)) return 1;
        if (inBox(tailBox, x, y, 2)) return 3;
        if (inBox(bodyBox, x, y, 2)) return 2;
        return -1;
    }

    private void tapCat(int part) {
        float t = now();
        switch (part) {
            case 0 -> {
                play(CatModel.ANGRY_FACE, false);
                speak(tr("os.retrotech.phone.cat.ears"), 1.6F, 2);
                addJoy(-2);
            }
            case 1 -> {
                play(CatModel.ANGRY_FACE, false);
                speak(tr("os.retrotech.phone.cat.ouch"), 1.3F, 2);
                addJoy(-2);
            }
            case 3 -> {
                play(CatModel.ANGRY_TAIL, false);
                speak(tr("os.retrotech.phone.cat.tail"), 1.6F, 2);
                addJoy(-3);
            }
            default -> {
                play(CatModel.TALK, false);
                face(CatModel.EXPR_HAPPY, 1.2F);
                speak(tr("os.retrotech.phone.cat.giggle"), 1.3F, 1);
                addJoy(2);
            }
        }
        nextIdle = Math.max(nextIdle, t + 6);
    }

    @Override
    public void press(int x, int y) {
        pressed = true;
        moved = false;
        pressX = lastX = x;
        pressY = lastY = y;
        stroke = 0;
        pressPart = typing ? -1 : partAt(x, y);
    }

    @Override
    public void drag(int x, int y) {
        if (!pressed) return;
        if (Math.abs(x - pressX) > 3 || Math.abs(y - pressY) > 3) moved = true;
        if (pressPart >= 0 && pressPart <= 2 && partAt(x, y) >= 0) {   // гладим голову или спинку
            stroke += Math.abs(x - lastX) + Math.abs(y - lastY);
            if (stroke > 18) {
                float t = now();
                if (petUntil < t) {
                    face(CatModel.EXPR_HAPPY, 0.8F);
                    nextPurr = t;
                    joyTick = t + 0.3F;
                }
                petUntil = t + 0.7F;
                face(CatModel.EXPR_HAPPY, 0.8F);
                if (say == null || t > sayEnd) think(tr("os.retrotech.phone.cat.purr"), 1.2F);
                nextIdle = Math.max(nextIdle, t + 6);
            }
        }
        lastX = x;
        lastY = y;
    }

    @Override
    public void release(int x, int y) {
        if (pressed && !moved) {
            boolean hit = false;
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (in(h.x, h.y, h.w, h.h, x, y)) {
                    h.run.run();
                    hit = true;
                    break;
                }
            }
            if (!hit) {
                if (typing && y < H - 22) typing = false;
                else if (pressPart >= 0) tapCat(pressPart);
            }
        }
        pressed = false;
        pressPart = -1;
    }

    @Override
    public boolean back() {
        if (typing) {
            typing = false;
            return true;
        }
        return false;
    }

    @Override
    public boolean wantsText() {
        return typing;
    }

    @Override
    public boolean key(int key) {
        if (!typing) return false;
        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (input.length() > 0) input.setLength(input.offsetByCodePoints(input.length(), -1));
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            sendSay();
            return true;
        }
        return false;
    }

    @Override
    public void typed(char c) {
        if (typing && c >= ' ' && input.length() < 60) input.append(c);
    }

    @Override
    public void scroll(double delta) {}
}

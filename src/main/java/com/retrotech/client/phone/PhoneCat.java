package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Anim;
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

/**
 * «Рыжик» — говорящий 3D-кот в пастельной комнате. Скажи что-нибудь в микрофон — повторит милым голоском; ткни
 * в пол — пойдёт туда; гладь — замурчит; тыкать в голову, уши и хвост не надо — обидится; корми рыбкой. Сытость
 * и радость понемногу убывают и хранятся в настройках телефона. Окно и свет следуют за временем суток в мире.
 */
final class PhoneCat implements PhoneApp {
    private static final int W = PhoneView.W, H = PhoneView.H, TOP = 13;
    private static final ItemStack FISH = new ItemStack(Items.COD);
    private static final float BLEND = 0.18F, SPEED = 0.7F;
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
    // ходьба
    private float posX = CatRoom.CAT_X, posY = CatRoom.CAT_Y, yaw, walkX, walkY, walkPhase, walkAmt, lastT;
    private boolean walking;
    private float markX, markY, markAt = -10;
    private float nextWander = 18;
    // речь
    private String say;
    private float sayStart, sayEnd;
    private int sayMood;                            // настроение голоса: 0 обычный, 1 радостный, 2 сердитый
    private float micPulse;
    // еда
    private float fishStart = -10;
    private boolean fishEat;
    private float chewUntil, nextChew;
    // касания
    private boolean pressed, moved;
    private int pressX, pressY, lastX, lastY, pressPart = -1;
    private float stroke, petUntil, nextPurr, joyTick;
    private float nextIdle = 7;
    private boolean greeted, micErrorShown;
    private final long t0 = System.nanoTime();
    private float[] headBox, bodyBox, tailBox, earLBox, earRBox;
    private CatModel.View view;

    PhoneCat(String color) {
        this.color = color;
        this.yaw = yawTo(CAM_EYE[0] - posX, CAM_EYE[1] - posY);
    }

    private float now() {
        return (System.nanoTime() - t0) / 1e9F;
    }

    private PhonePrefs.P prefs() {
        return PhonePrefs.get(color);
    }

    private float volume() {
        return PhonePrefs.volume() / 100F * CatGl.masterVolume();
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

    private void pop(float pitch) {
        CatAudio.sfx(CatAudio.pop(pitch), volume() * 0.8F);
    }

    /** Фраза кота: облачко и милый голосок (mood: 0 обычный, 1 радостный, 2 сердитый). */
    private void speak(String text, float seconds, int mood) {
        say = text;
        sayStart = now();
        sayMood = mood;
        short[] v = CatAudio.voice(text, mood);
        CatAudio.play(v, volume());
        sayEnd = now() + Math.max(seconds, CatAudio.seconds(v) + 0.8F);
    }

    /** Облачко без голоса (мурлыканье поверх звука мурчания, подсказки). */
    private void think(String text, float seconds) {
        say = text;
        sayStart = now();
        sayEnd = now() + seconds;
    }

    /** Повторить услышанное в микрофон — ускоренным милым голосом. */
    private void repeatVoice(short[] pcm) {
        short[] v = CatAudio.chipmunk(pcm, 1.6F);
        if (v.length == 0) return;
        stopWalk();
        CatAudio.play(v, volume());
        say = null;
        sayMood = 1;
        play(CatModel.TALK, true);
        addJoy(2);
        nextIdle = Math.max(nextIdle, now() + 8);
    }

    // ------------------------------------------------------------------ ходьба
    private void walkTo(float x, float y) {
        float[] c = CatRoom.clampWalk(x, y);
        walkX = c[0];
        walkY = c[1];
        walking = true;
        markX = walkX;
        markY = walkY;
        markAt = now();
        if (cur != CatModel.IDLE) play(CatModel.IDLE, true);
    }

    private void stopWalk() {
        walking = false;
    }

    /** Угол, при котором кот смотрит по направлению (dx, dy) (в покое он смотрит на −y). */
    private static float yawTo(float dx, float dy) {
        return (float) Math.atan2(dx, -dy);
    }

    private static float angleDiff(float a, float b) {
        float d = (a - b) % (float) (Math.PI * 2);
        if (d > Math.PI) d -= (float) (Math.PI * 2);
        if (d < -Math.PI) d += (float) (Math.PI * 2);
        return d;
    }

    private void stepWalk(float t, float dt) {
        float target;
        if (walking) {
            float dx = walkX - posX, dy = walkY - posY, dist = (float) Math.sqrt(dx * dx + dy * dy);
            if (dist < 0.025F) {
                walking = false;
                target = yawTo(CAM_EYE[0] - posX, CAM_EYE[1] - posY);
            } else {
                target = yawTo(dx, dy);
                if (Math.abs(angleDiff(target, yaw)) < 0.6F) {                // повернулся — идёт
                    float step = Math.min(dist, SPEED * dt);
                    posX += dx / dist * step;
                    posY += dy / dist * step;
                    float before = walkPhase;
                    walkPhase += dt * 11;
                    if ((int) (before / Math.PI) != (int) (walkPhase / Math.PI))
                        CatAudio.sfx(CatAudio.pat(0.9F + rnd.nextFloat() * 0.25F), volume() * 0.5F);
                }
            }
        } else target = yawTo(CAM_EYE[0] - posX, CAM_EYE[1] - posY);        // стоит — смотрит на нас
        float d = angleDiff(target, yaw);
        float rate = walking ? 7 : 3.5F;
        yaw += Math.max(-rate * dt, Math.min(rate * dt, d));
        walkAmt += ((walking && Math.abs(d) < 0.6F ? 1 : 0) - walkAmt) * Math.min(1, dt * 10);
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
        float dt = Math.max(0, Math.min(0.1F, t - lastT));
        lastT = t;
        decay();
        PhonePrefs.P p = prefs();
        boolean n = night();
        fill(g, 0, 0, W, H, n ? 0xFF2A2650 : 0xFFFFEFE4);
        CatModel m = CatModel.get();
        if (view == null) view = new CatModel.View(W / 2F, CAM_Y, CAM_F, CAM_EYE, CAM_AT);
        if (m != null) {
            if (pose == null) {
                pose = new float[m.parts * 12];
                poseA = new float[pose.length];
                poseB = new float[pose.length];
            }
            stepWalk(t, dt);
            update(m, t);
            CatGl.draw(g, CatRoom.get(), m, pose, expr(m, t), view, n, fade);
            headBox = m.box(pose, CatModel.HEAD, view);
            bodyBox = m.box(pose, CatModel.BODY, view);
            tailBox = union(m.box(pose, CatModel.TAIL_A, view), m.box(pose, CatModel.TAIL_B, view));
            earLBox = m.box(pose, CatModel.EAR_L, view);
            earRBox = m.box(pose, CatModel.EAR_R, view);
        } else {
            textCentered(g, "…", W / 2, H / 2, 0xFF8A7A99, true, W - 20);
        }
        marker(g, t);
        if (CatAudio.micError() != null && !micErrorShown) {
            micErrorShown = true;
            think(tr("os.retrotech.phone.cat.no_mic"), 3);
        }
        hearts(g, t);
        fishFlight(g, t);
        bubble(g, t);
        meters(g, p);
        buttons(g, mx, my);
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

    /** Ход анимаций, речи, еды, ходьбы и случайных «мяу». */
    private void update(CatModel m, float t) {
        if (!curLoop && t - curStart >= m.seconds(cur)) play(CatModel.IDLE, true);
        boolean talking = CatAudio.playing() && sayMood != 2;
        boolean chewing = t < chewUntil;
        if (cur == CatModel.TALK && curLoop && !talking && !chewing) play(CatModel.IDLE, true);
        if (talking && !walking && cur != CatModel.TALK && cur != CatModel.PET && curLoop) play(CatModel.TALK, true);
        if (pressPart >= 0 && pressed && t < petUntil && cur != CatModel.PET) play(CatModel.PET, true);
        if (cur == CatModel.PET && curLoop && t >= petUntil) play(CatModel.IDLE, true);
        // микрофон: услышали фразу — повторяем
        if (CatAudio.micOn()) {
            CatAudio.ping();
            short[] h = CatAudio.takeHeard();
            if (h != null) repeatVoice(h);
        }
        if (chewing && t >= nextChew) {
            CatAudio.sfx(CatAudio.nom(), volume() * 0.7F);
            nextChew = t + 0.4F;
        }
        if (t < petUntil && t >= nextPurr) {
            sound(SoundEvents.CAT_PURR, 1.2F, 0.6F);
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
        boolean calm = (say == null || t > sayEnd) && !pressed && !walking && !CatAudio.playing() && !CatAudio.hearing() && t >= chewUntil;
        // сам по себе: мяукнет и скажет, чего хочет
        if (t > nextIdle && calm) {
            PhonePrefs.P p = prefs();
            String key = p.catFood < 30 ? "hungry" : p.catJoy < 30 ? "bored" : "idle" + rnd.nextInt(3);
            speak(tr("os.retrotech.phone.cat." + key), 2.4F, p.catJoy < 30 ? 0 : 1);
            if (p.catJoy < 30 && rnd.nextBoolean()) play(CatModel.ANGRY_TAIL, false);
            nextIdle = t + 11 + rnd.nextInt(10);
        }
        // иногда прогуливается по комнате
        if (t > nextWander && calm && !CatAudio.micOn()) {
            walkTo(CatRoom.WALK_X0 + rnd.nextFloat() * (CatRoom.WALK_X1 - CatRoom.WALK_X0),
                    CatRoom.WALK_Y0 + rnd.nextFloat() * (CatRoom.WALK_Y1 - CatRoom.WALK_Y0));
            markAt = -10;                                               // сам — без отметки на полу
            nextWander = t + 18 + rnd.nextInt(16);
        }
        // поза: запечённый кадр, плавный переход, шаги поверх и место в комнате
        m.pose(cur, t - curStart, curLoop, poseB);
        float k = (t - blendStart) / BLEND;
        if (k < 1) {
            m.pose(prev, t - prevStart, prevLoop, poseA);
            CatModel.mix(poseA, poseB, Anim.easeOut(Math.max(0, k)), pose);
        } else System.arraycopy(poseB, 0, pose, 0, pose.length);
        if (walkAmt > 0.01F) {
            float s = (float) Math.sin(walkPhase) * walkAmt;
            CatModel.swing(pose, CatModel.LEG_L, s * 0.55F);
            CatModel.swing(pose, CatModel.LEG_R, -s * 0.55F);
            CatModel.swing(pose, CatModel.ARM_L, -s * 0.45F);
            CatModel.swing(pose, CatModel.ARM_R, s * 0.45F);
            CatModel.move(pose, 0, 0, Math.abs((float) Math.cos(walkPhase)) * 0.025F * walkAmt);
        }
        CatModel.turn(pose, yaw);
        CatModel.move(pose, posX, posY, 0);
    }

    // ------------------------------------------------------------------ интерфейс
    private void meters(GuiGraphics g, PhonePrefs.P p) {
        int y = TOP + 3;
        chip(g, 5, y, p.catFood, 0xFFFFB347, true);
        chip(g, 63, y, p.catJoy, 0xFFFF8FB1, false);
    }

    private static void chip(GuiGraphics g, int x, int y, int v, int color, boolean fish) {
        int w = 56;
        pill(g, x, y + 1, w, 11, 0x1A6B5B7A);
        pill(g, x, y, w, 11, 0xE6FFFFFF);
        if (fish) item(g, FISH, x + 2, y + 1, 9);
        else glyph(g, OsAtlas.G_HEART, x + 3, y + 2, color);
        int bx = x + 14, bw = w - 18;
        pill(g, bx, y + 4, bw, 3, 0x26B9A8C9);
        int f = Math.round(bw * v / 100F);
        if (f > 0) pill(g, bx, y + 4, Math.max(3, f), 3, v < 30 ? 0xFFFF7A8A : color);
    }

    private void buttons(GuiGraphics g, int mx, int my) {
        int y = H - 25;
        roundButton(g, W / 2 - 32, y + 2, mx, my);
        micButton(g, W / 2 + 6, y, mx, my);
        if (CatAudio.micOn()) {
            boolean h = CatAudio.hearing();
            String s = tr(h ? "os.retrotech.phone.cat.hearing" : "os.retrotech.phone.cat.listening");
            int tw = width(s, false) + 22, x = W / 2 - tw / 2, cy = y - 15;
            pill(g, x, cy, tw, 11, 0xCC5A4E70);
            disc(g, x + 4, cy + 3, 5, h ? 0xFFFF8FA3 : 0xFF9BE3BF);
            text(g, s, x + 12, cy + 2, 0xFFFFFFFF, false, tw - 14);
        }
    }

    private void roundButton(GuiGraphics g, int x, int y, int mx, int my) {
        boolean over = in(x, y, 22, 22, mx, my);
        disc(g, x, y + 1, 22, 0x266B5B7A);
        disc(g, x, y, 22, over ? 0xFFFFFFFF : 0xF2FFFFFF);
        item(g, FISH, x + 4, y + 4, 14);
        hits.add(new Hit(x - 2, y - 2, 26, 26, this::feed));
    }

    private void micButton(GuiGraphics g, int x, int y, int mx, int my) {
        boolean on = CatAudio.micOn(), over = in(x, y, 26, 26, mx, my);
        micPulse += (CatAudio.micLevel() - micPulse) * 0.3F;
        if (on) {
            int r = Math.round(micPulse * 4);
            disc(g, x - 2 - r, y - 2 - r, 30 + r * 2, 0x40FF8FA3);
        }
        disc(g, x, y + 1, 26, 0x266B5B7A);
        disc(g, x, y, 26, on ? 0xFFFF8FA3 : over ? 0xFFFFFFFF : 0xF2FFFFFF);
        glyphCentered(g, OsAtlas.G_MIC, x + 13, y + 13, on ? 0xFFFFFFFF : 0xFFFF8FA3);
        hits.add(new Hit(x - 2, y - 2, 30, 30, () -> {
            pop(on ? 0.85F : 1.15F);
            if (CatAudio.micOn()) CatAudio.stopMic();
            else {
                micErrorShown = false;
                stopWalk();
                CatAudio.startMic();
                think(tr("os.retrotech.phone.cat.say_hi"), 2.2F);
            }
        }));
    }

    /** Отметка на полу, куда пошёл кот: пастельное колечко, тает. */
    private void marker(GuiGraphics g, float t) {
        float a = 1 - (t - markAt) / 0.9F;
        if (a <= 0 || view == null) return;
        float[] s = new float[3];
        view.project(markX, markY, 0.01F, s);
        int cx = Math.round(s[0]), cy = Math.round(s[1]);
        float base = fade;
        fade = base * a;
        int r = 3 + Math.round((1 - a) * 4);
        for (int j = -r / 2; j <= r / 2; j++) {
            int half = (int) Math.round(r * Math.sqrt(Math.max(0, 1 - (4F * j * j) / (r * r))));
            fill(g, cx - half, cy + j, 1, 1, 0xFFFF8FB1);
            fill(g, cx + half, cy + j, 1, 1, 0xFFFF8FB1);
        }
        fill(g, cx - r, cy, 1, 1, 0xFFFF8FB1);
        fill(g, cx + r, cy, 1, 1, 0xFFFF8FB1);
        fade = base;
    }

    private void bubble(GuiGraphics g, float t) {
        if (say == null || t > sayEnd) return;
        float a = Math.min(1, (t - sayStart) / 0.15F) * Math.min(1, (sayEnd - t) / 0.25F);
        List<String> lines = Wrap.clamp(say, W - 22, false, 3);
        int bw = 0;
        for (String l : lines) bw = Math.max(bw, width(l, false));
        bw = Math.max(20, bw + 10);
        int bh = lines.size() * 9 + 5;
        float headTop = headBox != null ? headBox[1] : 50;
        int hx = headBox != null ? Math.round((headBox[0] + headBox[2]) / 2) : W / 2;
        int by = Math.max(TOP + 17, Math.round(headTop) - 6 - bh);
        int bx = Math.max(5, Math.min(W - 5 - bw, hx - bw / 2 + 8));
        float base = fade;
        fade = base * Math.max(0, a);
        try {
            rect(g, bx, by + 1, bw, bh, 6, 0x1A6B5B7A);
            rect(g, bx, by, bw, bh, 6, 0xFFFFFFFF);
            int tx = Math.max(bx + 6, Math.min(bx + bw - 9, hx));
            fill(g, tx, by + bh, 4, 1, 0xFFFFFFFF);
            fill(g, tx, by + bh + 1, 3, 1, 0xFFFFFFFF);
            fill(g, tx, by + bh + 2, 1, 1, 0xFFFFFFFF);
            for (int i = 0; i < lines.size(); i++) text(g, lines.get(i), bx + 5, by + 3 + i * 9, 0xFF5A4E70, false, bw - 8);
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
            glyph(g, OsAtlas.G_HEART, Math.round(h.x + h.vx * age), Math.round(h.y - age * 22), 0xFFFF8FB1);
        }
        fade = base;
    }

    // ------------------------------------------------------------------ еда
    private void feed() {
        float t = now();
        if (t - fishStart < 1.6F) return;
        pop(1.0F);
        stopWalk();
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
                think(tr("os.retrotech.phone.cat.yum"), 1.6F);
            }
            return;
        }
        float sx = W / 2F - 21, sy = H - 21;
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
        stopWalk();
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
        nextWander = Math.max(nextWander, t + 12);
    }

    @Override
    public void press(int x, int y) {
        pressed = true;
        moved = false;
        pressX = lastX = x;
        pressY = lastY = y;
        stroke = 0;
        pressPart = partAt(x, y);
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
                    nextPurr = t;
                    joyTick = t + 0.3F;
                    stopWalk();
                }
                petUntil = t + 0.7F;
                face(CatModel.EXPR_HAPPY, 0.8F);
                if (say == null || t > sayEnd) think(tr("os.retrotech.phone.cat.purr"), 1.2F);
                nextIdle = Math.max(nextIdle, t + 6);
                nextWander = Math.max(nextWander, t + 12);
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
                if (pressPart >= 0) tapCat(pressPart);
                else if (view != null && y > TOP + 14) {                // тап по полу — идём туда
                    float[] f = view.floor(x, y);
                    if (f != null) {
                        walkTo(f[0], f[1]);
                        nextWander = now() + 25;
                    }
                }
            }
        }
        pressed = false;
        pressPart = -1;
    }

    @Override
    public void scroll(double delta) {}
}

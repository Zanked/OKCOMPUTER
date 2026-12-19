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
    private boolean sayTyped;                       // повторяет за игроком (голосок), а не своя фраза
    private float nextBabble;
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
    private boolean greeted;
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

    /** Своя фраза (облачко и «мяу»). */
    private void speak(String text, float seconds) {
        say = text;
        sayStart = now();
        sayEnd = now() + seconds;
        sayTyped = false;
    }

    /** Повторить за игроком: облачко печатается, кот болтает голоском (короткие писки на каждую букву). */
    private void repeat(String text) {
        say = text;
        sayStart = now();
        sayTyped = true;
        sayEnd = now() + 0.6F + text.length() * 0.06F + 1.2F;
        nextBabble = now();
        play(CatModel.TALK, true);
        sound(SoundEvents.CAT_AMBIENT, 1.55F, 0.5F);
        addJoy(2);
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
        room(g, t);
        CatModel m = CatModel.get();
        view = new CatModel.View(W / 2F, 130, 84);
        if (m != null) {
            if (pose == null) {
                pose = new float[m.parts * 12];
                poseA = new float[pose.length];
                poseB = new float[pose.length];
            }
            update(m, t);
            // тень и коврик под котом
            ellipse(g, W / 2, 131, 36, 6, night() ? 0x33000000 : 0x26000000);
            CatGl.draw(g, m, pose, expr(m, t), view, fade);
            headBox = m.box(pose, CatModel.HEAD, view);
            bodyBox = m.box(pose, CatModel.BODY, view);
            tailBox = union(m.box(pose, CatModel.TAIL_A, view), m.box(pose, CatModel.TAIL_B, view));
            earLBox = m.box(pose, CatModel.EAR_L, view);
            earRBox = m.box(pose, CatModel.EAR_R, view);
        } else {
            textCentered(g, "…", W / 2, H / 2, Theme.TEXT2, true, W - 20);
        }
        hearts(g, t);
        fishFlight(g, t);
        bubble(g, t);
        meters(g, p);
        if (typing) inputBar(g, mx, my);
        else buttons(g, mx, my);
        if (!greeted && m != null) {
            greeted = true;
            speak(tr("os.retrotech.phone.cat.hi"), 2.6F);
            sound(SoundEvents.CAT_AMBIENT, 1.3F, 0.6F);
        }
    }

    private static float[] union(float[] a, float[] b) {
        return new float[] {Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[2], b[2]), Math.max(a[3], b[3])};
    }

    private int expr(CatModel m, float t) {
        if (exprOverride >= 0 && t < exprUntil) {
            if (exprOverride == CatModel.EXPR_HAPPY && cur == CatModel.TALK && say != null && t < sayEnd && sayTyped)
                return m.exprAt(cur, t - curStart, curLoop);
            return exprOverride;
        }
        exprOverride = -1;
        return m.exprAt(cur, t - curStart, curLoop);
    }

    /** Ход анимаций, речи, еды и случайных «мяу». */
    private void update(CatModel m, float t) {
        // разовые анимации кончаются — назад к покою (или болтовня, пока говорит)
        if (!curLoop && t - curStart >= m.seconds(cur)) play(CatModel.IDLE, true);
        boolean talking = say != null && sayTyped && t < sayEnd - 0.9F;
        boolean chewing = t < chewUntil;
        if (cur == CatModel.TALK && curLoop && !talking && !chewing) play(CatModel.IDLE, true);
        if (pressPart >= 0 && pressed && t < petUntil && cur != CatModel.PET) play(CatModel.PET, true);
        if (cur == CatModel.PET && curLoop && t >= petUntil) play(CatModel.IDLE, true);
        // болтовня: писк на букву
        if (talking && t >= nextBabble) {
            int i = Math.min(say.length() - 1, (int) ((t - sayStart) / 0.06F));
            char c = say.charAt(Math.max(0, i));
            if (Character.isLetterOrDigit(c)) {
                boolean vowel = "аеёиоуыэюяaeiouy".indexOf(Character.toLowerCase(c)) >= 0;
                float pitch = (vowel ? 1.75F : 1.45F) + (Character.toLowerCase(c) % 7) * 0.04F;
                sound(SoundEvents.NOTE_BLOCK_BIT.value(), pitch, 0.32F);
            }
            nextBabble = t + 0.06F;
        }
        if (chewing && t >= nextChew) {
            sound(SoundEvents.CAT_EAT, 1.1F + rnd.nextFloat() * 0.2F, 0.6F);
            nextChew = t + 0.45F;
        }
        // мурлыканье и радость, пока гладят
        if (t < petUntil && t >= nextPurr) {
            sound(SoundEvents.CAT_PURR, 1.0F, 0.7F);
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
        if (t > nextIdle && (say == null || t > sayEnd) && !pressed && !typing) {
            PhonePrefs.P p = prefs();
            String key = p.catFood < 30 ? "hungry" : p.catJoy < 30 ? "bored" : "idle" + rnd.nextInt(3);
            speak(tr("os.retrotech.phone.cat." + key), 2.4F);
            sound(p.catFood < 30 ? SoundEvents.CAT_BEG_FOR_FOOD : SoundEvents.CAT_AMBIENT, 1.0F + rnd.nextFloat() * 0.3F, 0.55F);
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
    }

    // ------------------------------------------------------------------ комната
    private void room(GuiGraphics g, float t) {
        boolean n = night();
        int wallTop = n ? 0xFF2B2D52 : 0xFFFFE2C2, wallBot = n ? 0xFF3C3A66 : 0xFFFFCFA6;
        for (int y = 0; y < 118; y += 2) fill(g, 0, y, W, 2, Theme.mix(wallTop, wallBot, y / 118F));
        for (int x = 6; x < W; x += 14) fill(g, x, TOP, 1, 105, n ? 0x10FFFFFF : 0x14FFFFFF);       // обои в полоску
        // окно с небом
        int wx = 82, wy = 30, ww = 32, wh = 30;
        rect(g, wx - 2, wy - 2, ww + 4, wh + 4, 3, n ? 0xFF8C86B8 : 0xFFFFFFFF);
        int skyTop = n ? 0xFF101436 : 0xFF6EC1FF, skyBot = n ? 0xFF262C64 : 0xFFBFE6FF;
        for (int y = 0; y < wh; y++) fill(g, wx, wy + y, ww, 1, Theme.mix(skyTop, skyBot, y / (float) wh));
        if (n) {
            disc(g, wx + 20, wy + 5, 8, 0xFFFFF4C8);
            disc(g, wx + 22, wy + 4, 7, skyTop);
            for (int i = 0; i < 6; i++) fill(g, wx + 3 + (i * 11) % (ww - 5), wy + 4 + (i * 7) % (wh - 8), 1, 1, 0xCCFFFFFF);
        } else {
            disc(g, wx + 4, wy + 4, 8, 0xFFFFE070);
            int cx = (int) ((t * 3) % (ww + 20)) - 10;
            for (int i = 0; i < 3; i++) disc(g, wx + cx + i * 4, wy + 16 - (i % 2) * 2, 7, 0xE6FFFFFF);
        }
        fill(g, wx + ww / 2, wy, 1, wh, n ? 0xFF8C86B8 : 0xFFFFFFFF);
        fill(g, wx, wy + wh / 2, ww, 1, n ? 0xFF8C86B8 : 0xFFFFFFFF);
        fill(g, wx - 4, wy + wh + 2, ww + 8, 3, n ? 0xFF6B6596 : 0xFFE8C9A6);                      // подоконник
        // плинтус и пол из досок
        fill(g, 0, 116, W, 3, n ? 0xFF4E4A7A : 0xFFE8B98C);
        for (int y = 119; y < H; y++) fill(g, 0, y, W, 1, Theme.mix(n ? 0xFF5A4A44 : 0xFFC98A55, n ? 0xFF3E332F : 0xFFA86A3A, (y - 119) / 41F));
        for (int r = 0; r < 4; r++) {
            int y = 121 + r * 10;
            fill(g, 0, y, W, 1, 0x1A000000);
            for (int x = (r % 2) * 18; x < W; x += 36) fill(g, x, y + 1, 1, 9, 0x14000000);
        }
        // круглый коврик
        ellipse(g, W / 2, 131, 44, 9, n ? 0xFF8A4F7A : 0xFFFF8FA3);
        ellipse(g, W / 2, 131, 38, 7, n ? 0xFF9C5D8C : 0xFFFFA9B8);
        // лампа ночью
        if (n) {
            fill(g, 14, 70, 2, 46, 0xFF3A3550);
            rect(g, 7, 62, 16, 10, 3, 0xFFFFD98A);
            ellipse(g, 15, 72, 18, 12, 0x14FFE9A8);
        }
    }

    /** Закрашенный эллипс по строкам. */
    private static void ellipse(GuiGraphics g, int cx, int cy, int rx, int ry, int color) {
        for (int j = -ry; j <= ry; j++) {
            int half = (int) Math.round(rx * Math.sqrt(Math.max(0, 1 - (j * j) / (float) (ry * ry))));
            if (half > 0) fill(g, cx - half, cy + j, half * 2, 1, color);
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
        roundButton(g, W / 2 - 30, y, mx, my, () -> feed(), true);
        roundButton(g, W / 2 + 10, y, mx, my, () -> {
            typing = true;
            input.setLength(0);
            PhoneOs.click(1.3F);
        }, false);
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
        String shown = sayTyped ? say.substring(0, Math.min(say.length(), Math.max(1, (int) ((t - sayStart) / 0.06F) + 1))) : say;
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
            speak(tr("os.retrotech.phone.cat.full"), 1.8F);
            sound(SoundEvents.CAT_AMBIENT, 0.8F, 0.5F);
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
                speak(tr("os.retrotech.phone.cat.yum"), 1.6F);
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
                speak(tr("os.retrotech.phone.cat.ears"), 1.6F);
                sound(SoundEvents.CAT_HISS, 1.2F, 0.5F);
                addJoy(-2);
            }
            case 1 -> {
                play(CatModel.ANGRY_FACE, false);
                speak(tr("os.retrotech.phone.cat.ouch"), 1.3F);
                sound(SoundEvents.CAT_PURREOW, 1.3F, 0.6F);
                addJoy(-2);
            }
            case 3 -> {
                play(CatModel.ANGRY_TAIL, false);
                speak(tr("os.retrotech.phone.cat.tail"), 1.6F);
                sound(SoundEvents.CAT_HISS, 1.0F, 0.6F);
                addJoy(-3);
            }
            default -> {
                play(CatModel.TALK, false);
                face(CatModel.EXPR_HAPPY, 1.2F);
                speak(tr("os.retrotech.phone.cat.giggle"), 1.3F);
                sound(SoundEvents.CAT_AMBIENT, 1.7F, 0.5F);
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
                if (say == null || t > sayEnd) speak(tr("os.retrotech.phone.cat.purr"), 1.2F);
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

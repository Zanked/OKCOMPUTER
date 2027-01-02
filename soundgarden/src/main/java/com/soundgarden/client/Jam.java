package com.soundgarden.client;

import com.soundgarden.block.AmpBlock;
import com.soundgarden.block.AmpBlockEntity;
import com.soundgarden.block.DeskBlockEntity;
import com.soundgarden.block.PodiumBlock;
import com.soundgarden.block.PodiumBlockEntity;
import com.soundgarden.block.SpeakerBlockEntity;
import com.soundgarden.entity.DrumKit;
import com.soundgarden.entity.Stand;
import com.soundgarden.item.InstrumentItem;
import com.soundgarden.motion.Trick;
import com.soundgarden.music.Hit;
import com.soundgarden.music.BassTone;
import com.soundgarden.music.Key;
import com.soundgarden.music.Licks;
import com.soundgarden.net.Net;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Игра самого игрока: клавиши и мышь превращаются в удары. Никаких окон: стойка, руки и подписи прямо на грифе. */
public final class Jam {
    private static final int[] Z = {GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_B, GLFW.GLFW_KEY_N, GLFW.GLFW_KEY_M, GLFW.GLFW_KEY_COMMA, GLFW.GLFW_KEY_PERIOD, GLFW.GLFW_KEY_SLASH},
        A = {GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_F, GLFW.GLFW_KEY_G, GLFW.GLFW_KEY_H, GLFW.GLFW_KEY_J, GLFW.GLFW_KEY_K, GLFW.GLFW_KEY_L, GLFW.GLFW_KEY_SEMICOLON},
        Q = {GLFW.GLFW_KEY_Q, GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_E, GLFW.GLFW_KEY_R, GLFW.GLFW_KEY_T, GLFW.GLFW_KEY_Y, GLFW.GLFW_KEY_U, GLFW.GLFW_KEY_I, GLFW.GLFW_KEY_O, GLFW.GLFW_KEY_P},
        N = {GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_3, GLFW.GLFW_KEY_4, GLFW.GLFW_KEY_5, GLFW.GLFW_KEY_6, GLFW.GLFW_KEY_7, GLFW.GLFW_KEY_8, GLFW.GLFW_KEY_9, GLFW.GLFW_KEY_0};
    /** Четыре ряда клавиш — четыре струны, снизу вверх. */
    private static final int[][] ROWS = {Z, A, Q, N};
    private static final int[] GUITAR = {40, 45, 50, 55}, BASS = {28, 33, 38, 43};

    static final int CHORDS = 0, LICKS = 1, SOLO = 2, ALL = 3;
    /** Что делают клавиши: аккорды, готовые фразы, соло по гамме, все ноты грифа. */
    static int mode;
    static int chord, octave = 1, neck, scale, climb;
    private static boolean on, rmb, lmb, shift, drums;
    private static int inst, wait;
    private static long pressedAt;
    /** Зажатые ноты: клавиша -> удар. */
    static final Map<Integer, Integer> held = new LinkedHashMap<>();

    /** Клавиша 1-8, которую держат, и барабан под прицелом. */
    private static int digit;
    static int aimed = Hit.SNARE;
    private static int lastHint = -1, lastFx = -1;

    /** Стоит в стойке с гитарой, басом или микрофоном. */
    static boolean strings() { return on; }
    static boolean drums() { return drums; }
    static int inst() { return drums ? Hit.DRUMS : inst; }

    /** Звук клавиш игрока: рояль, электропиано, орган, синтезатор. */
    static int keys;
    private static boolean piano() { return on && inst == Hit.KEYS; }

    // ---------------------------------------------------------------- оркестр
    /** Сидит за роялем, арфой или стоит у литавр: инструмент не в руках, а перед игроком. */
    static boolean stand;
    /** Каким голосом поёт игрок; какая по счёту нота своей мелодии. */
    static boolean male;
    private static int tuneAt, tuneStep;
    private static double tuneNext;
    /** Когда отпустить каждый голос своей партии (0 — не держим) и когда взят зажатый. */
    private static final long[] OFF = new long[8];
    private static final Map<Integer, Long> TAKEN = new LinkedHashMap<>();

    /** На чём играет в ансамбле: этой партии ищут ноты. -1 — не играет. */
    static int playing() { return on && inst != Hit.BATON ? inst : -1; }
    private static boolean orchestra() { return on && Hit.orchestra(inst); }

    /** Под ноты с пульта можно играть свою партию. */
    private static boolean score() {
        LocalPlayer p = Minecraft.getInstance().player;
        Pit q = p == null || !on || !Hit.orchestra(inst) && inst != Hit.KEYS ? null : Show.pit(Band.desk(p.position()));
        return q != null && q.mine();
    }

    /** Очередная нота своей партии: звучит, пока зажата левая кнопка. */
    static void part(int h, int len) {
        if (!on || !lmb || inst == Hit.KEYS && mode != CHORDS || Minecraft.getInstance().screen != null) return;
        int v = Hit.voice(h);
        OFF[v] = Util.getMillis() + len;
        hit(h);
    }

    private static int low() {
        return switch (inst) {
            case Hit.VIOLIN -> 62;
            case Hit.CELLO -> 43;
            case Hit.CONTRABASS -> 31;
            case Hit.FLUTE -> 67;
            case Hit.OBOE -> 62;
            case Hit.CLARINET -> 57;
            case Hit.BASSOON -> 41;
            case Hit.SAX -> 52;
            case Hit.TRUMPET -> 58;
            case Hit.HORN, Hit.TROMBONE -> 45;
            case Hit.TUBA -> 31;
            case Hit.TIMPANI -> 40;
            case Hit.OPERA -> male ? 48 : 62;
            default -> 52;
        };
    }

    /** Ступень гаммы в удобном для инструмента месте, в его пределах. */
    private static int degree(int i) {
        int n = key().step(2, i, low()) + (inst == Hit.TIMPANI ? 0 : (octave - 1) * 12);
        return bounded(n);
    }

    private static int bounded(int n) {
        int lo = com.soundgarden.music.Bank.low(inst, male), hi = com.soundgarden.music.Bank.high(inst, male);
        while (n < lo) n += 12;
        while (n > hi) n -= 12;
        return n;
    }

    private static int touch(int kind, int note, int voice, int vel) {
        return inst == Hit.OPERA ? Hit.of(Hit.NOTE, note, male ? 1 : 0, voice, vel, kind == Hit.MUTE ? 1 : note % 3) : Hit.orch(kind, note, voice, vel);
    }

    private static int brief() { return Hit.bowed(inst) ? Hit.PLUCK : Hit.MUTE; }

    /** Своя мелодия, когда нот рядом нет: ходит по гамме, на сильной доле встаёт на ноту аккорда. */
    private static final int[] WALK = {0, 1, 2, 4, 3, 2, 1, 2, 4, 5, 4, 3, 2, 1, -1, 0}, LENGTH = {4, 2, 2, 4, 4, 2, 2, 8, 4, 2, 2, 4, 4, 2, 2, 8};

    private static void orchestraFrame(long now) {
        for (int v = 0; v < 8; v++) if (OFF[v] > 0 && (now >= OFF[v] || !lmb)) {
            OFF[v] = 0;
            hit(Hit.cut(v, true));
        }
        if (inst == Hit.KEYS) return;
        for (Map.Entry<Integer, Long> e : TAKEN.entrySet()) if (now - e.getValue() > com.soundgarden.music.Bank.LONGEST - 150 && held.containsKey(e.getKey())) {   // долгую ноту берём заново
            e.setValue(now);
            hit(held.get(e.getKey()));
        }
        if (!lmb && !rmb || lmb && score() || !held.isEmpty()) return;
        if (own(now, Band.desk(Minecraft.getInstance().player.position()))) return;
        if (now < tuneNext) return;
        double q = Groove.step(Band.desk(Minecraft.getInstance().player.position()));
        if (inst == Hit.PERCUSSION || inst == Hit.TIMPANI) {                // зажал — дробь
            hit(inst == Hit.TIMPANI ? Hit.orch(Hit.NOTE, degree(lmb ? 0 : 4), tuneStep % 2, 9 + tuneStep % 2) : Hit.orch(Hit.NOTE, lmb ? Hit.SMALL_DRUM : Hit.BIG_DRUM, tuneStep % 2, 8 + tuneStep % 3));
            tuneNext = now + (rmb && inst == Hit.PERCUSSION ? q * 4 : 88);
            tuneStep++;
            return;
        }
        int i = tuneStep % WALK.length, n = tuneNote(WALK[i] + (tuneAt % 3 == 1 ? 2 : tuneAt % 3 == 2 ? -2 : 0), i % 4 == 0);
        double len = rmb ? q * 2 : LENGTH[i] * q;
        hit(touch(rmb ? brief() : Hit.NOTE, n, 0, i % 4 == 0 ? 13 : 11));
        if (!rmb) OFF[0] = now + (long) (len * 0.94);
        tuneNext = tuneNext == 0 || now - tuneNext > 300 ? now + len : tuneNext + len;
        if (++tuneStep % WALK.length == 0) tuneAt++;
    }

    private static int tuneNote(int step, boolean strong) {
        int n = degree(step + 4), h = hint();
        if (!strong || h < 0) return n;
        Key k = key();
        int r = k.chordPitch(h), third = k.chordQ(h) == 1 ? 3 : 4;
        for (int d = 0; d < 4; d++) for (int s : new int[]{d, -d}) {
            int up = Math.floorMod(n + s - r, 12);
            if (up == 0 || up == 7 || up == third) return bounded(n + s);
        }
        return n;
    }

    /** Цифры — ступени гаммы (у ударника — его барабаны), в режиме «все ноты» — клавиши как у рояля. */
    private static boolean orchestraKey(int k, boolean down, boolean up) {
        if (k == GLFW.GLFW_KEY_LEFT_BRACKET || k == GLFW.GLFW_KEY_RIGHT_BRACKET) return true;
        if (k == GLFW.GLFW_KEY_TAB) {
            if (!down) return true;
            silence();
            if (inst == Hit.OPERA) male = !male;
            else if (inst != Hit.PERCUSSION && inst != Hit.TIMPANI) mode = mode == ALL ? CHORDS : ALL;
            Minecraft.getInstance().player.playSound(com.soundgarden.Soundgarden.KNOB.get(), 0.6F, 1);
            say(inst == Hit.OPERA ? male ? "mode.soundgarden.tenor" : "mode.soundgarden.soprano" : mode == ALL ? "hint.soundgarden.orch_all" : orchHint());
            return true;
        }
        int i = k >= GLFW.GLFW_KEY_1 && k <= GLFW.GLFW_KEY_8 ? k - GLFW.GLFW_KEY_1 : -1, n;
        if (mode == ALL) {
            n = pianoNote(k);
            if (n < 0) return k >= GLFW.GLFW_KEY_SPACE && k <= GLFW.GLFW_KEY_WORLD_2;
            n = bounded(n);
        } else if (i < 0) return false;
        else n = inst == Hit.PERCUSSION ? Math.min(i, Hit.PERC_KINDS - 1) : degree(i);
        if (up) {
            Integer h = held.remove(k);
            TAKEN.remove(k);
            if (h != null) hit(Hit.cut(Hit.voice(h), true));
        } else if (down) {
            int v = free(), h = touch(rmb && inst != Hit.PERCUSSION && inst != Hit.TIMPANI && inst != Hit.HARP ? brief() : Hit.NOTE, n, v, shift ? 15 : 12);
            held.remove(k);
            held.put(k, h);
            TAKEN.put(k, Util.getMillis());
            hit(h);
        }
        return true;
    }

    private static int free() {
        for (int i = 0; i < 7; i++) {
            int q = i;
            if (held.values().stream().noneMatch(h -> Hit.voice(h) == q)) return i;
        }
        return 0;
    }

    private static String orchHint() { return inst == Hit.BATON ? "hint.soundgarden.baton" : inst == Hit.OPERA ? "hint.soundgarden.opera" : inst == Hit.TIMPANI || inst == Hit.PERCUSSION || inst == Hit.HARP ? "hint.soundgarden." + Hit.KIND_NAMES[inst] : "hint.soundgarden.orch"; }

    /** Сел за рояль, арфу, встал к литаврам. */
    private static void sit(Stand t) {
        LocalPlayer p = Minecraft.getInstance().player;
        putDown();
        inst = t.inst();
        on = stand = true;
        mode = CHORDS;
        keys = 0;
        climb = octave = 1;
        fresh();
        Band.warm(inst, t.kind() == Stand.UPRIGHT ? Band.UPRIGHT : 0);
        sitHint = 3;
        if (p != null) Band.of(p);
    }

    private static int sitHint;

    private static void fresh() {
        rmb = lmb = shift = false;
        digit = 0;
        lastHint = -1;
        tuneNext = tuneStep = 0;
        wait = 12;
        held.clear();
        TAKEN.clear();
        java.util.Arrays.fill(OFF, 0);
        KeyMapping.releaseAll();
    }

    // ---------------------------------------------------------------- взять и убрать
    static void pickUp() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || on || drums) return;
        inst = InstrumentItem.kind(p.getMainHandItem());
        if (inst < 0) return;
        on = true;
        stand = false;
        mode = CHORDS;
        climb = inst == Hit.KEYS ? 1 : 0;
        octave = 1;
        fresh();
        Band.stance(p.getId(), inst, false);
        warm(p);
        say(inst > Hit.KEYS ? orchHint() : inst == Hit.VOICE ? "hint.soundgarden.mic" : inst == Hit.KEYS ? "hint.soundgarden.keys" : inst == Hit.BASS ? "hint.soundgarden.bass" : "hint.soundgarden.guitar");
    }

    static void putDown() {
        if (!on) return;
        Tape.stop();
        silence();
        pace(false);
        on = false;
        boolean was = stand;
        stand = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || was) return;
        Band.stance(mc.player.getId(), -1, false);
        if (mc.getConnection() != null) PacketDistributor.sendToServer(new Net.Stance(false, false));
    }

    /** Сервер сказал, что инструмента в руках нет. */
    static void refused() {
        if (on && !stand && wait <= 0) {
            Tape.stop();
            silence();
            pace(false);
            on = false;
        }
    }

    private static void silence() {
        held.clear();
        TAKEN.clear();
        java.util.Arrays.fill(OFF, 0);
        tuneNext = 0;
        lickOff();
        lmb = rmb = false;
        digit = 0;
        sungAt = 0;
        Groove.stop();
        pull = dive = diveTo = sent = 0;
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null) {
            PlayState s = Band.of(p);
            if (s != null && s.inst != Hit.DRUMS) hit(Hit.cut(7, false));
        }
    }

    private static void warm(LocalPlayer p) {
        DeskBlockEntity a = Band.desk(p.position());
        if (on && mode == LICKS && lickSound() > 0) Band.warm(inst, inst == Hit.BASS ? lickSound() : lickSound() - 1);
        if (inst() == Hit.BASS) Band.warm(Hit.BASS, bass(a));
        else Band.warm(inst(), piano() ? p.getVehicle() instanceof Stand t && t.kind() == Stand.UPRIGHT ? Band.UPRIGHT : keys : a == null ? 0 : a.tone());
    }

    /** Строчка сверху экрана, которая сама гаснет: внизу её закрывала бы гитара. */
    static void say(String key, Object... a) {
        lineFull = key.startsWith("hint");
        line = Component.translatable(key, a).getString();
        if ((key.equals("hint.soundgarden.guitar") || key.equals("hint.soundgarden.bass")) && Minecraft.getInstance().player != null && Show.real(Band.desk(Minecraft.getInstance().player.position())) != null) line = Component.translatable("hint.soundgarden.own").getString() + line.substring(Math.max(0, line.indexOf(" · ")));
        if (lineFull && !key.contains("tape") && inst() <= Hit.KEYS && Tape.near() != null) line = Component.translatable("hint.soundgarden.tape").getString() + " · " + line;
        if (lineFull && !stand && inst() <= Hit.KEYS && !key.contains("solo") && !key.contains("real") && !key.contains("tape")) line += " · " + Component.translatable(inst() <= Hit.BASS ? "hint.soundgarden.tricks2" : "hint.soundgarden.tricks").getString();
        lineEnd = Util.getMillis() + (lineFull ? key.contains("solo") || key.contains("big") ? 14000 : 9000 : 1600);
    }

    private static String line = "";
    private static boolean lineFull;
    private static long lineEnd;

    /** На крупном масштабе интерфейса подсказки рисуются мельче: иначе они закрывают пол-экрана и не влезают по ширине. */
    private static float hudScale = 1;
    static int wide() { return Math.round(Minecraft.getInstance().getWindow().getGuiScaledWidth() / hudScale); }
    static int high() { return Math.round(Minecraft.getInstance().getWindow().getGuiScaledHeight() / hudScale); }

    public static void hud(RenderGuiEvent.Post e) {
        if (!on && !drums) return;
        int w = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        hudScale = Math.max(0.4F, Math.min(1, w / 440F));
        e.getGuiGraphics().pose().pushPose();
        e.getGuiGraphics().pose().scale(hudScale, hudScale, 1);
        try {
            draw(e);
        } finally {
            e.getGuiGraphics().pose().popPose();
        }
    }

    private static void draw(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (drums && !mc.options.hideGui && mc.screen == null && mc.player != null) DrumHints.hud(e.getGuiGraphics(), mc);
        if ((on || drums) && !mc.options.hideGui && mc.screen == null) Tape.hud(e.getGuiGraphics(), mc, 6 + (drums ? DrumHints.height() : 0));
        long left = lineEnd - Util.getMillis();
        boolean notes = lmb && score();
        if ((notes || lmb && mode == CHORDS && digit == 0) && !mc.options.hideGui && mc.screen == null) {
            int rest = notes ? Show.pit(Band.desk(mc.player.position())).rest() : rest();
            if (rest > 900) {                                               // пауза в нотах — это не поломка
                String s = Component.translatable("msg.soundgarden.rest", rest / 1000 + 1).getString();
                e.getGuiGraphics().drawString(mc.font, s, (wide() - mc.font.width(s)) / 2, high() / 2 + 14, 0xFFFFC44A);
            }
        }
        if (left <= 0 && on && mode == LICKS && !orchestra() && !mc.options.hideGui && mc.screen == null) moods(e.getGuiGraphics(), mc);
        if (left <= 0 && orchestra() && mode != ALL && inst != Hit.PERCUSSION && !mc.options.hideGui && mc.screen == null) notes(e.getGuiGraphics(), mc);
        if (left <= 0 || !on && !drums || mc.options.hideGui || mc.screen != null) return;
        int al = (int) Math.min(255, left * 255 / 500);
        if (al < 12) return;
        List<String> rows = new ArrayList<>();
        StringBuilder row = new StringBuilder();
        int max = Math.min(330, wide() - 40);
        for (String part : line.split(" · ")) {
            if (!row.isEmpty() && mc.font.width(row + "  ·  " + part) > max) {
                rows.add(row.toString());
                row.setLength(0);
            }
            if (mc.font.width(part) > max) {                                // одна подсказка длиннее экрана — по словам
                for (String w : part.split(" ")) {
                    if (!row.isEmpty() && mc.font.width(row + " " + w) > max) {
                        rows.add(row.toString());
                        row.setLength(0);
                    }
                    row.append(row.isEmpty() ? "" : " ").append(w);
                }
                continue;
            }
            row.append(row.isEmpty() ? "" : "  ·  ").append(part);
        }
        rows.add(row.toString());
        int w = rows.stream().mapToInt(mc.font::width).max().orElse(0) + 16, h = rows.size() * 11 + 7, cx = wide() / 2, y = 8 + (drums ? DrumHints.height() : 0) + Tape.height(), bg = al * 7 / 10 << 24 | 0x241A1E;
        e.getGuiGraphics().fill(cx - w / 2, y, cx + w / 2, y + h, bg);
        e.getGuiGraphics().fill(cx - w / 2 + 1, y - 1, cx + w / 2 - 1, y, bg);
        e.getGuiGraphics().fill(cx - w / 2 + 1, y + h, cx + w / 2 - 1, y + h + 1, bg);
        for (int i = 0; i < rows.size(); i++) e.getGuiGraphics().drawString(mc.font, rows.get(i), cx - mc.font.width(rows.get(i)) / 2, y + 4 + i * 11, al << 24 | 0xF5E9CE, false);
    }

    /** Настроения соло в ряд, выбранное подсвечено; на узком экране — только оно. */
    private static void moods(net.minecraft.client.gui.GuiGraphics g, Minecraft mc) {
        int n = Licks.moods(inst).length, all = 0, room = wide() - 12, y = 8 + Tape.height();
        String[] s = new String[n];
        for (int i = 0; i < n; i++) all += mc.font.width(s[i] = Component.translatable(Licks.moodName(inst, i)).getString()) + 10;
        boolean wide = all <= room;
        if (!wide) all = mc.font.width(s[mood()]) + 10;
        int x = (wide() - all) / 2;
        for (int i = 0; i < n; i++) {
            boolean is = i == mood();
            if (!is && !wide) continue;
            int w = mc.font.width(s[i]) + 8;
            g.fill(x, y, x + w, y + 13, is ? 0xD0C8862A : 0xA0241A1E);
            g.drawString(mc.font, s[i], x + 4, y + 3, is ? 0xFFFFF4DC : 0xFFBFAF98, false);
            x += w + 2;
        }
    }

    /** Ступени гаммы под цифрами: зелёные — из аккорда, который звучит сейчас. */
    private static void notes(net.minecraft.client.gui.GuiGraphics g, Minecraft mc) {
        Key k = key();
        int h = hint(), x = wide() / 2 - 8 * 11;
        for (int i = 0; i < 8; i++, x += 22) {
            int n = degree(i), up = h < 0 ? -1 : Math.floorMod(n - k.chordPitch(h), 12), q = i;
            boolean in = up == 0 || up == 7 || up >= 0 && up == (k.chordQ(h) == 1 ? 3 : 4), now = held.containsKey(GLFW.GLFW_KEY_1 + q);
            g.fill(x, 8, x + 20, 29, now ? 0xC0C8862A : 0xA0241A1E);
            g.drawCenteredString(mc.font, String.valueOf(i + 1), x + 10, 10, 0xFFBFAF98);
            g.drawCenteredString(mc.font, Key.note(n), x + 10, 19, in ? 0xFFA6F08C : 0xFFF5E9CE);
        }
    }

    static void clear() {
        if (ownTempo > 0) Groove.tempo = ownTempo;
        ownTempo = 0;
        on = drums = stand = lmb = rmb = false;
        digit = 0;
        Groove.stop();
        Loop.stop();
        lickOff();
        rollFrom = 0;
        held.clear();
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) {
            clear();
            return;
        }
        if (wait > 0) wait--;
        if (p.getVehicle() instanceof Stand t) {
            if (!on || !stand) sit(t);
        } else if (stand) putDown();
        if (sitHint > 0 && --sitHint == 0 && on) say(inst == Hit.KEYS ? "hint.soundgarden.piano" : orchHint());
        boolean kit = p.getVehicle() instanceof DrumKit;
        if (kit && !drums) {
            putDown();
            drums = true;
            Band.warm(Hit.DRUMS, 0);
            wait = 3;
        } else if (!kit) {
            if (drums) {
                Tape.stop();
                Loop.stop();
                lmb = rmb = false;
            }
            drums = false;
            rollFrom = 0;
        }
        if (drums && wait == 1) say("hint.soundgarden.drums");
        if (on && (!stand && InstrumentItem.kind(p.getMainHandItem()) != inst || !p.isAlive() || p.isSpectator())) putDown();
        if (on && p.tickCount % 20 == 0) warm(p);
        if (mc.screen != null) {
            rollFrom = 0;
            if (!held.isEmpty() || lick >= 0 || Groove.on() || sungAt > 0 || lmb || rmb) silence();
        }
        if (!on && !drums && mc.screen == null && mc.hitResult instanceof BlockHitResult h && h.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && mc.level.getBlockEntity(h.getBlockPos()) instanceof com.soundgarden.block.StudioBlockEntity t) p.displayClientMessage(t.describe(com.soundgarden.block.StudioBlock.part(t.getBlockState(), h.getBlockPos(), h)), true);
        if (on && p.tickCount % 5 == 0) {                                  // наступил на педаль — видно, что теперь включено
            PlayState s = Band.of(p);
            int fx = s == null || inst == Hit.DRUMS || inst > Hit.KEYS || stand ? 0 : s.fx(p.position(), Util.getMillis());
            if (fx != lastFx) {
                if (lastFx >= 0) p.displayClientMessage(Fx.name(fx), true);
                lastFx = fx;
            }
        } else if (!on) lastFx = -1;
        if (!on && mc.screen == null && mc.hitResult instanceof BlockHitResult h && h.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && mc.level.getBlockEntity(h.getBlockPos()) instanceof DeskBlockEntity d) p.displayClientMessage(d instanceof PodiumBlockEntity a ? a.describe(PodiumBlock.part(a.getBlockState(), h.getBlockPos(), h)) : d instanceof SpeakerBlockEntity s ? s.describe() : ((AmpBlockEntity) d).describe(AmpBlock.part(d.getBlockState(), h.getBlockPos(), h)), true);
    }

    // ---------------------------------------------------------------- каждый кадр: подтяжка, рычаг, тремоло, дробь
    /** Подтяжка мышью, рычаг и куда он идёт, что уже услышали другие — в полутонах. */
    private static float pull, dive, diveTo, sent;
    private static long frameAt, sentAt;
    private static double rollFrom, rollNext, pickNext;
    private static boolean leftFoot;

    private static boolean bending() { return on && shift && (inst != Hit.KEYS || Hit.sustained(keys)) && (!held.isEmpty() || lick >= 0); }

    /** Пока тянешь струну, мышь двигает ноту, а не взгляд. */
    public static void turn(CalculatePlayerTurnEvent e) {
        if (!bending()) return;
        pull = Math.max(-0.4F, Math.min(3.6F, pull - (float) Minecraft.getInstance().mouseHandler.accumulatedDY * 0.011F));
        e.setMouseSensitivity(-1 / 3.0);
    }

    /** Возле целых полутонов подтяжка чуть «прилипает»: в ноту попасть легче, а вибрато остаётся. */
    private static float tuned(float x) { return x - (float) Math.sin(x * Math.PI * 2) * 0.085F; }

    static void frame() {
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis();
        float dt = Math.min(100, now - frameAt);
        frameAt = now;
        if (mc.player == null || mc.screen != null || !on && !drums) return;
        DeskBlockEntity amp = Band.desk(mc.player.position());
        if (ringing > 0 && now > ringing) {
            ringing = 0;
            if (on && inst == Hit.KEYS && !lmb && !rmb && held.isEmpty() && lick < 0 && digit == 0) hit(Hit.cut(7, true));
        }
        if (drums) {
            aimed = DrumHints.aim(mc, aimed);
            Loop.frame(now, amp);
            if (lmb) again(aimed, aimed == Hit.SNARE || aimed >= Hit.TOM1 && aimed <= Hit.TOM3 || aimed == Hit.TOM4 ? 1 : 2, 0, now, amp);
            if (rmb) again(Hit.KICK, 2, 1, now, amp);
            if (rollFrom > 0 && now - rollFrom > 170) {
                double step = Show.fast(amp);
                if (rollNext == 0) rollNext = now + Show.untilGrid(amp, step);
                for (int i = 0; i < 4 && now >= rollNext; i++, rollNext += step) {
                    leftFoot = !leftFoot;
                    hit(Hit.drum(leftFoot ? Hit.KICK2 : Hit.KICK, leftFoot ? 11 : 13));
                }
                if (now - rollNext > 400) rollNext = now;
            }
            return;
        }
        int h = hint();
        if (h != lastHint) {
            lastHint = h;
            if (h >= 0 && digit == 0) chord = h;                           // песня сменила аккорд — рука идёт за ней
        }
        if (inst == Hit.VOICE) {
            voiceFrame(now);
            return;
        }
        if (inst >= Hit.KEYS) orchestraFrame(now);
        if (inst > Hit.KEYS) return;
        if (mode == CHORDS && !(lmb && digit == 0 && score()) && !own(now, amp)) {
            char c = Groove.due(inst, inst == Hit.BASS ? bass(amp) - 1 : inst == Hit.KEYS ? keys : amp == null ? 0 : amp.tone(), now, amp);
            if (c != '-') play(c);
        }
        if (lick >= 0) lickFrame(now);
        if (lmb && grid() && !held.isEmpty() && now >= pickNext) {
            double step = Show.fast(amp);
            pickNext = pickNext == 0 || now - pickNext > 300 ? now + step : pickNext + step;
            repick();
        }
        if (!bending()) pull *= (float) Math.exp(-dt / 55);
        if (held.isEmpty() && lick < 0) diveTo = 0;
        dive += (diveTo - dive) * (1 - (float) Math.exp(-dt / 70));
        float want = Math.abs(pull) < 0.02F && Math.abs(dive) < 0.03F && lickBend == 0 ? 0 : tuned(pull) + dive + lickBend;
        if (Math.abs(want - sent) > 0.03F || want == 0 && sent != 0) {
            want = Math.max(-12, Math.min(3.8F, want));
            int bent = Hit.bend(7, want);
            Band.strike(mc.player, inst, bent, 0, true);
            PlayState s = Band.of(mc.player);
            if (s != null) s.bend(7, want);                                // себе — точно, другим — с шагом в восьмую
            if (now - sentAt > 45 || want == 0) {
                sentAt = now;
                sent = want;
                send(inst, bent, now);
            }
        }
    }

    // ---------------------------------------------------------------- готовые фразы
    /** Какая фраза звучит, -1 — никакая. */
    static int lick = -1;
    /** Настроение соло: [гитара и клавиши, бас]. К нему — свой звук, если его поменяли клавишами [ ]. */
    private static final int[] MOOD = new int[2];
    private static final int[][] SOUND = new int[2][16];
    /** Звук баса, 0 — сам под песню и усилитель. */
    static int bassTone;

    private static int side() { return inst == Hit.BASS ? 1 : 0; }
    static int mood() { return MOOD[side()]; }
    static Licks.Mood set() { return Licks.moods(inst)[mood()]; }
    /** Каким звуком играет соло: у гитары номер в Tone + 1, у баса BassTone; 0 — как на усилителе. */
    private static int lickSound() {
        int own = SOUND[side()][mood()];
        return inst == Hit.KEYS ? 0 : own > 0 ? own : set().sound();
    }

    static int bass(DeskBlockEntity a) { return bassTone > 0 ? bassTone : Band.bass(a); }

    /** Другое настроение; соло, которое играет, сразу продолжается в нём. */
    private static void mood(int dir) {
        int n = Licks.moods(inst).length;
        MOOD[side()] = Math.floorMod(mood() + dir, n);
        pace(true);
        warm(Minecraft.getInstance().player);
        Minecraft.getInstance().player.playSound(com.soundgarden.Soundgarden.KNOB.get(), 0.5F, 0.9F + mood() * 0.05F);
        lineEnd = 0;                                                       // подсказка уступает место ряду настроений
        if (lick < 0) return;
        boolean was = self;
        lickOn(was ? first() : lick, lickKey);
        self = was;
    }

    /** Темп игрока до готовых соло, 0 — не меняли. */
    private static int ownTempo;

    /** Без песни соло идёт в своём темпе, а когда они кончились, возвращается прежний. */
    private static void pace(boolean in) {
        if (ownTempo > 0) Groove.tempo = ownTempo;
        ownTempo = 0;
        if (!in || mood() == 0 && inst != Hit.BASS || Loop.on || Show.step(Band.desk(Minecraft.getInstance().player.position())) > 0) return;
        ownTempo = Groove.tempo;
        Groove.tempo = set().tempo();
    }

    private static int first() {
        selfAt = 0;
        return mood() == 0 && inst != Hit.BASS ? SELF[0] : 0;
    }

    /** Соло играет само, фраза за фразой. */
    private static boolean self;
    private static final int[] SELF = {0, 2, 5, 1, 3, 0, 6, 2, 4, 7};
    private static int selfAt;
    private static int lickKey, lickRound, lickBar;
    private static double lickZero, lickStep;
    private static float lickBend, lickUp;
    private static long lickBendAt, lickBendFor;
    private static final Deque<Licks.Note> LICK = new ArrayDeque<>();

    private static boolean grid() { return mode >= SOLO; }

    private static void lickOff() {
        lick = -1;
        self = false;
        lickBend = lickUp = 0;
        LICK.clear();
    }

    private static void lickOn(int which, int key) {
        if (lick >= 0) hit(Hit.cut(7, false));
        lickOff();
        dive = diveTo = pull = 0;
        lick = which;
        lickKey = key;
        lickRound = lickBar = 0;
        long now = Util.getMillis();
        // под песню соло встаёт в её такт (фраза гитары — в долю), и нота, которой пора звучать, берётся сразу
        double[] g = lickGrid(now, key == 0 || inst == Hit.BASS ? Licks.ROUND : 4);
        lickStep = g[1];
        lickZero = now - g[0];
        lickFill();
        Licks.Note due = null;
        while (!LICK.isEmpty() && LICK.peek().at() * lickStep <= g[0]) due = LICK.poll();
        if (due != null) LICK.addFirst(new Licks.Note(g[0] / lickStep, Math.max(0.5, due.at() + due.len() - g[0] / lickStep), due.hit(), due.bend(), due.fast(), due.dive()));
        PlayState s = Band.of(Minecraft.getInstance().player);
        if (s != null) s.neckTo = labelY(which);
    }

    /** Сколько мс прошло с начала такой доли (в шестнадцатых фразы) и шаг фразы: темп песни, но в характере настроения — вдвое быстрее или медленнее. */
    private static double[] lickGrid(long now, int unit) {
        DeskBlockEntity a = Band.desk(Minecraft.getInstance().player.position());
        double base = Groove.step(a), want = 15000.0 / set().tempo(), q = base;
        if (Show.step(a) <= 0 && !Loop.on) return new double[]{0, q};       // песни нет — темп задаёт сам игрок
        while (q > want * 1.42) q /= 2;
        while (q < want / 1.42) q *= 2;
        double at = Show.place(a);
        if (Double.isNaN(at)) {
            if (!Loop.on) return new double[]{0, q};
            at = (now - Loop.zero) / base;
        }
        double in = at * base % (q * unit);
        return new double[]{in < 0 ? in + q * unit : in, q};
    }

    private static void lickFill() {
        Key k = key(), own = set().key(k);
        int h = hint(), c = set().chord(own, lickBar);                     // без песни соло ведёт по своим аккордам
        LICK.addAll(Licks.phrase(inst, mood(), lick, lickRound, k, h < 0 ? own.chordPitch(c) : k.chordPitch(h), h < 0 ? own.chordQ(c) == 1 : k.chordQ(h) == 1));
    }

    private static void lickFrame(long now) {
        while (true) {
            if (LICK.isEmpty()) {
                lickRound++;
                lickBar++;
                boolean rock = mood() == 0 && inst != Hit.BASS;             // рок меняет фразу каждый такт, остальные доигрывают
                if (self && (rock || lickRound >= set().rounds(lick))) {
                    selfAt++;
                    lick = rock ? SELF[selfAt % SELF.length] : selfAt % 8;
                    if (!rock) lickRound = 0;
                    PlayState s = Band.of(Minecraft.getInstance().player);
                    if (s != null) s.neckTo = labelY(lick);
                }
                lickZero += Licks.ROUND * lickStep;
                double[] g = lickGrid(now, 1);
                if (g[0] > 0) {                                            // песня могла смениться или её перемотали: снова встать в долю
                    double off = (now - g[0] - lickZero) / g[1];
                    lickZero += (off - Math.rint(off)) * g[1];
                }
                lickStep = g[1];
                lickFill();
                if (LICK.isEmpty()) return;
            }
            Licks.Note n = LICK.peek();
            if (now < lickZero + n.at() * lickStep) break;
            LICK.poll();
            if (now - lickZero - n.at() * lickStep > 400) continue;        // игра подвисла — не выстреливать всё разом
            dive = diveTo = lickBend = 0;
            int own = lickSound();
            hit(own > 0 && Hit.kind(n.hit()) != Hit.CUT ? Hit.with(n.hit(), inst, own, Hit.fx(n.hit())) : n.hit());
            lickUp = n.bend();
            lickBendAt = now;
            lickBendFor = n.fast() ? 70 : (long) Math.min(230, n.len() * lickStep * 0.45);
            if (n.dive()) lickUp = -12;
            if (n.dive()) lickBendFor = -(long) (n.len() * lickStep);
        }
        if (lickUp == 0) return;
        float t = now - lickBendAt, all = Math.abs(lickBendFor);
        if (lickBendFor < 0) t -= all * 0.55F;                             // сначала нота поёт, потом падает
        t = Math.max(0, Math.min(1, t / (lickBendFor < 0 ? all * 0.42F : all)));
        lickBend = lickUp * t * t * (3 - 2 * t);
    }

    private static void repick() {
        if (mode == SOLO && inst != Hit.KEYS) {
            int last = 0;
            for (int h : held.values()) last = h;
            hit(Hit.of(rmb ? Hit.MUTE : Hit.NOTE, Hit.value(last), 0, SOLO_VOICE, 13, Hit.AMP));
        } else for (int h : held.values().stream().mapToInt(i -> i).toArray()) hit(rmb ? Hit.of(Hit.MUTE, Hit.value(h), 0, Hit.voice(h), 13, Hit.AMP) : h);
    }

    // ---------------------------------------------------------------- удар
    private static void hit(int h) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int i = inst();
        if (i == Hit.KEYS) h = Hit.keys(h, keys);
        else if (i == Hit.BASS && bassTone > 0 && Hit.sound(h) == 0 && Hit.kind(h) != Hit.CUT && Hit.kind(h) != Hit.BEND) h = Hit.with(h, i, bassTone, 0);
        PlayState s = Band.of(mc.player);
        if (s != null) s.ownAt = Util.getMillis();
        Band.strike(mc.player, i, h, Band.HELD, true);
        Show.live(mc.player, i, h);
        send(i, h, Util.getMillis());
    }

    /** Каждое касание уходит тем, кто рядом, и на плёнку, если идёт запись. */
    private static void send(int i, int h, long now) {
        Tape.heard(i, h, now);
        if (Minecraft.getInstance().getConnection() != null) PacketDistributor.sendToServer(new Net.Strike(i, h, (int) (now & 0x7FFFFFFF)));
    }

    /** Удар барабанного круга. */
    static void loop(int h) { if (drums) hit(h); }

    static Key key() {
        LocalPlayer p = Minecraft.getInstance().player;
        return Show.key(p == null ? null : Band.desk(p.position()));
    }

    /** Подсказка: какой аккорд играет группа сейчас, -1 — нет. */
    static int hint() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null ? -1 : Show.chord(Band.desk(p.position()));
    }

    private static void strum(int kind) {
        Key k = key();
        int c = k.chordPitch(chord);
        if (inst == Hit.KEYS) {
            hit(Hit.of(kind, Hit.KEYS_LOW + c, k.chordQ(chord), 0, kind == Hit.UP ? 12 : 14, keys));
            return;
        }
        if (inst == Hit.BASS) {
            int n = Key.bassRoot(c) + (shift ? 12 : 0);
            hit(Hit.of(kind == Hit.DOWN ? Hit.NOTE : Hit.MUTE, n, 0, 0, kind == Hit.DOWN ? 14 : 12, Hit.AMP));
        } else hit(Hit.of(kind, Key.guitarRoot(c), k.chordQ(chord), 0, kind == Hit.UP ? 11 : 14, Hit.AMP));
        PlayState s = Band.of(Minecraft.getInstance().player);
        if (s != null) s.neckTo = labelY(chord);                           // рука — к подписи, а не к настоящему ладу
    }

    /** Удар ритма, который играет сам. */
    private static void play(char c) {
        if (inst == Hit.KEYS) {
            if (c == 'C' || c == 't' || c == 'x') {
                strum(c == 'C' ? Hit.DOWN : c == 't' ? Hit.UP : Hit.CHUG);
                return;
            }
            Key k = key();
            int root = Hit.KEYS_LOW + k.chordPitch(chord), n = c - '1';
            int[] t = Key.triad(root % 12, k.chordQ(chord));
            if (c == 'b') hit(Hit.cut(7, true));
            hit(Hit.of(Hit.NOTE, c == 'b' ? root : n == 3 ? t[0] + 12 : t[n], 0, c == 'b' ? 4 : n, c == 'b' ? 13 : 12, keys));
            return;
        }
        if (inst != Hit.BASS) {
            strum(c == 'U' ? Hit.UP : c == 'x' ? Hit.CHUG : Hit.DOWN);
            return;
        }
        if (c == 'm') {
            strum(Hit.UP);
            return;
        }
        int n = Key.bassRoot(key().chordPitch(chord)) + (shift ? 12 : 0) + switch (c) {
            case '3' -> key().chordQ(chord) == 1 ? 3 : 4;
            case '4' -> 5;
            case '5' -> 7;
            case '6' -> 9;
            case '7' -> 10;
            case '8', 'p' -> 12;
            default -> 0;
        };
        hit(Hit.of(c == 'p' ? Hit.SQUEAL : Hit.NOTE, n, 0, 0, 13, Hit.AMP));
        PlayState s = Band.of(Minecraft.getInstance().player);
        if (s != null) s.neckTo = labelY(chord);
    }

    // ---------------------------------------------------------------- партия из записи игрока
    private static List<com.soundgarden.music.Song.Ev> line0 = List.of();
    private static int ownNext;
    private static double ownAt;

    /** Ноты моего инструмента, как их сыграли в самой песне; null — нечего играть или просили не это. */
    private static List<com.soundgarden.music.Song.Ev> mine(DeskBlockEntity amp) {
        if (!on || !lmb || rmb || digit != 0 || mode != CHORDS || inst == Hit.KEYS || inst == Hit.VOICE || inst == Hit.PERCUSSION || inst == Hit.TIMPANI || inst == Hit.BATON) return null;
        com.soundgarden.ears.Score s = Show.real(amp);
        if (s == null) return null;
        List<com.soundgarden.music.Song.Ev> l = inst == Hit.GUITAR ? s.guitar : inst == Hit.BASS || inst == Hit.CONTRABASS || inst == Hit.TUBA ? s.bass : s.melody;
        double at = Show.time(amp) + 12;
        if (l != line0 || at < ownAt - 40 || at > ownAt + 600) ownNext = Show.first(l, at - 30);   // другая песня, перемотали или только начал
        line0 = l;
        ownAt = at;
        return l;
    }

    /** Сыграть всё, чему пора; false — партии рядом нет, пусть идёт обычный ритм. */
    private static boolean own(long now, DeskBlockEntity amp) {
        List<com.soundgarden.music.Song.Ev> l = mine(amp);
        if (l == null || !close(l)) return false;
        for (; ownNext < l.size() && l.get(ownNext).ms() <= ownAt; ownNext++) if (ownAt - l.get(ownNext).ms() < 150) touch(l, ownNext, now);
        return true;
    }

    /** Партия звучит сейчас или вот-вот вступит. */
    private static boolean close(List<com.soundgarden.music.Song.Ev> l) {
        com.soundgarden.music.Song.Ev last = ownNext > 0 ? l.get(ownNext - 1) : null;
        return ownNext < l.size() && l.get(ownNext).ms() - ownAt < (inst > Hit.KEYS ? 1500 : 4000) || last != null && ownAt - last.ms() < Math.max(900, last.len());
    }

    private static void touch(List<com.soundgarden.music.Song.Ev> l, int i, long now) {
        com.soundgarden.music.Song.Ev e = l.get(i);
        if (inst > Hit.KEYS) {
            hit(touch(Hit.NOTE, bounded(Hit.value(e.hit()) + (octave - 1) * 12), 0, 12));
            OFF[0] = now + Math.max(140, e.len());
            tuneNext = now + Math.max(140, e.len());
            return;
        }
        hit(e.hit());
        PlayState s = Band.of(Minecraft.getInstance().player);
        if (s != null && Hit.kind(e.hit()) != Hit.NOTE) s.neckTo = labelY(chord);
        else if (s != null) hand(Hit.value(e.hit()) - (inst == Hit.BASS ? 33 : 45));
    }

    /** Нажал посреди ноты — она и звучит; true — сыграно. */
    private static boolean start(DeskBlockEntity amp) {
        List<com.soundgarden.music.Song.Ev> l = inst == Hit.KEYS ? null : mine(amp);
        if (l == null) return false;
        int i = ownNext - 1;
        if (ownNext < l.size() && l.get(ownNext).ms() - ownAt < 90) i = ownNext++;
        if (i < 0 || ownAt - l.get(i).ms() > Math.max(350, l.get(i).len())) return false;
        touch(l, i, Util.getMillis());
        return true;
    }

    /** Сколько мс до своей ноты, если партия молчит. */
    private static int rest() {
        return !lmb || Minecraft.getInstance().player == null || Show.real(Band.desk(Minecraft.getInstance().player.position())) == null || ownNext >= line0.size() || !close(line0) || ownNext > 0 && ownAt - line0.get(ownNext - 1).ms() < Math.max(600, line0.get(ownNext - 1).len()) ? 0 : (int) (line0.get(ownNext).ms() - ownAt);
    }

    /** Кто сейчас держит ритм: кнопки мыши или цифра. */
    private static void rhythm() {
        if (mode != CHORDS || !lmb && !rmb && digit == 0) {
            Groove.stop();
            if (inst == Hit.KEYS && mode == CHORDS) hit(Hit.cut(7, true));   // отпустил — клавиши поднялись
        }
        else Groove.hold(rmb ? Groove.MUTE : Groove.OPEN, Util.getMillis(), Band.desk(Minecraft.getInstance().player.position()));
    }

    // ---------------------------------------------------------------- голос
    /** Когда начата нота, которую сейчас тянет игрок (0 — молчит), и какая она. */
    private static long sungAt;
    private static int sung = 58, sungChord;
    private static boolean ah, go;

    /** Нота для голоса: цифра — ступень тональности, иначе ближайшая нота аккорда; breath — новый вдох, можно сменить ноту. */
    private static int voiceNote(boolean breath) {
        Key k = key();
        if (digit != 0) {
            int low = 52 + Math.floorMod(k.root() - 4, 12) > 57 ? -1 : 0;
            return k.degree(digit - GLFW.GLFW_KEY_1, low);
        }
        int r = k.chordPitch(chord), third = k.chordQ(chord) == 1 ? 3 : 4, best = 57, far = 99;
        for (int n = 52; n <= 66; n++) {
            int d = Math.floorMod(n - r, 12), q = Math.abs(n - sung) + (breath && n == sung ? 5 : 0);
            if ((d == 0 || d == 7 || d == third) && q < far) {
                far = q;
                best = n;
            }
        }
        return best;
    }

    private static void sing(boolean breath) {
        sung = voiceNote(breath);
        sungChord = chord;
        sungAt = Util.getMillis();
        hit(Hit.sing(sung, ah, 14));
    }

    private static void voiceFrame(long now) {
        if (!lmb && digit == 0) {
            if (sungAt > 0) hit(Hit.cut(0, true));
            sungAt = 0;
        } else if (sungAt == 0 || now - sungAt > 2150 || digit == 0 && chord != sungChord && now - sungAt > 250) sing(sungAt > 0 && now - sungAt > 2150);
    }

    /** Где на грифе подписан аккорд. */
    static float labelY(int i) { return 21.2F - i * 1.95F; }

    // ---------------------------------------------------------------- клавиши
    private static long keyAt = -10000;

    /**
     * Клавиша, пока в руках инструмент; true — дальше её никто не увидит: ни игра, ни другие моды. Так музыка не открывает
     * чужие инвентари, карты и меню. Мимо проходят Esc, F-клавиши, Ctrl, CapsLock и прочие не буквенные, а в аккордах — ходьба и чат.
     */
    public static boolean keyboard(int k, int scan, int action) {
        Minecraft mc = Minecraft.getInstance();
        if (!on && !drums || mc.screen != null || mc.player == null || mc.getOverlay() != null) return false;
        if (InputConstants.isKeyDown(mc.getWindow().getWindow(), GLFW.GLFW_KEY_F3)) return false;
        boolean down = action == GLFW.GLFW_PRESS, up = action == GLFW.GLFW_RELEASE;
        keyAt = Util.getMillis();
        if (k >= GLFW.GLFW_KEY_RIGHT && k <= GLFW.GLFW_KEY_UP && !stand && inst() <= Hit.KEYS && !walks(mc, k, scan)) {   // стрелки — трюки
            boolean two = InputConstants.isKeyDown(mc.getWindow().getWindow(), GLFW.GLFW_KEY_LEFT_SHIFT) || InputConstants.isKeyDown(mc.getWindow().getWindow(), GLFW.GLFW_KEY_RIGHT_SHIFT);
            if (down) Tricks.ask(k == GLFW.GLFW_KEY_UP ? 0 : k == GLFW.GLFW_KEY_LEFT ? 1 : k == GLFW.GLFW_KEY_RIGHT ? 2 : 3, two);
            return true;
        }
        if (drums ? drumKey(k, down, up) : stringKey(k, down, up)) return true;
        if ((k < GLFW.GLFW_KEY_SPACE || k > GLFW.GLFW_KEY_WORLD_2) && k != GLFW.GLFW_KEY_TAB) return false;
        InputConstants.Key key = InputConstants.getKey(k, scan);
        var o = mc.options;
        for (KeyMapping m : new KeyMapping[]{o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keySprint, o.keyChat, o.keyCommand}) if (m.getKey().equals(key)) {
            m.setDown(!up);
            if (down) m.clickCount++;
        }
        return true;
    }

    /** Ходит ли игрок стрелками: тогда это его ноги, а не трюки. */
    private static boolean walks(Minecraft mc, int k, int scan) {
        InputConstants.Key key = InputConstants.getKey(k, scan);
        for (KeyMapping m : new KeyMapping[]{mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight, mc.options.keyJump}) if (m.getKey().equals(key)) return true;
        return false;
    }

    /** Главный миг своего трюка: если сейчас ничего не играет, он сам звучит — аккордом или тарелкой. */
    static void accent(int kind) {
        Minecraft mc = Minecraft.getInstance();
        PlayState s = mc.player == null ? null : Band.of(mc.player);
        if (s == null || mc.screen != null || lmb || rmb || !held.isEmpty() || lick >= 0 || digit != 0 || Util.getMillis() - s.ownAt < 200) return;
        if (drums) {
            if (!Loop.on) hit(Hit.drum(Hit.CRASH, 14));
        } else if (on && !Groove.on() && (inst == Hit.GUITAR || inst == Hit.BASS) && (kind == Trick.MILL || kind == Trick.LEAP || kind == Trick.HERO) || on && inst == Hit.KEYS && kind == Trick.SLAM) {
            strum(Hit.DOWN);
            ringing = Util.getMillis() + 1500;
        }
    }

    /** Когда отпустить аккорд трюка: на органе и синтезаторе он сам не затихнет. */
    private static long ringing;

    /** Рука едет по клавишам: i-я нота из n — по ладу песни, снизу вверх. */
    static void slide(int i, int n) {
        if (!on || inst != Hit.KEYS || Minecraft.getInstance().screen != null) return;
        int note = Tricks.slide(key(), i);
        if (note == 0) return;
        hit(Hit.of(Hit.NOTE, note, 0, i % 7, 9 + i * 4 / n, keys));
        if (i == n - 1) ringing = Util.getMillis() + 350;
    }

    /** Запасной замок: мод, который следит за клавишами сам, мимо игры, тоже не откроет своё окно посреди песни. */
    private static boolean strange(net.minecraft.client.gui.screens.Screen s) {
        if (!on && !drums || s == null || Util.getMillis() - keyAt > 250) return false;
        if (s instanceof PauseScreen || s instanceof net.minecraft.client.gui.screens.ChatScreen || s instanceof net.minecraft.client.gui.screens.DeathScreen) return false;
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && p.containerMenu == p.inventoryMenu;             // сундук, который открыл сервер, трогать нельзя
    }

    private static final long[] LAST = new long[Hit.DRUM_KINDS];

    /** Быстрая дробь — удары чуть слабее через один, как у живых рук. */
    private static void drum(int kind, int vel) {
        long now = Util.getMillis();
        boolean fast = now - LAST[kind] < 170;
        LAST[kind] = fast ? 0 : now;
        hit(Hit.drum(kind, fast ? vel - 3 : vel));
        Loop.heard(kind, now, Band.desk(Minecraft.getInstance().player.position()));
    }

    private static final long[] slot = new long[2], downAt = new long[2];

    /** Кнопку держат — барабан повторяется по сетке: every шестнадцатых между ударами. */
    private static void again(int kind, int every, int button, long now, DeskBlockEntity a) {
        double step = Groove.step(a);
        while (step * every < 85) every *= 2;
        long n = (long) Math.floor(Groove.place(a, now, downAt[button]) / every);
        if (n == slot[button]) return;
        slot[button] = n;
        if (now - downAt[button] > 200) hit(Hit.drum(kind, Math.floorMod(n, 2) == 0 ? 13 : 11));
        if (now - downAt[button] > 200) Loop.heard(kind, now, a);
    }

    private static boolean drumKey(int k, boolean down, boolean up) {
        boolean big = Minecraft.getInstance().player.getVehicle() instanceof DrumKit kit && kit.big();
        if (k == GLFW.GLFW_KEY_TAB) {
            if (down && Minecraft.getInstance().player.getVehicle() instanceof DrumKit d) {
                PacketDistributor.sendToServer(new Net.KitSound());
                say("mode.soundgarden.kit" + (d.sound() + 1) % 3);
            }
            return true;
        }
        DeskBlockEntity amp = Band.desk(Minecraft.getInstance().player.position());
        if (k >= GLFW.GLFW_KEY_1 && k <= GLFW.GLFW_KEY_8) {
            if (down) Loop.kick(k - GLFW.GLFW_KEY_1, amp);
            return true;
        }
        if (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) {
            if (down && !Tape.record()) Loop.record(amp);
            return true;
        }
        if (k == GLFW.GLFW_KEY_BACKSPACE) {
            if (down) Loop.stop();
            return true;
        }
        if (k == GLFW.GLFW_KEY_LEFT_BRACKET || k == GLFW.GLFW_KEY_RIGHT_BRACKET) {
            if (!up) tempo(k == GLFW.GLFW_KEY_LEFT_BRACKET ? -1 : 1, amp);
            return true;
        }
        if (k == GLFW.GLFW_KEY_GRAVE_ACCENT) {
            if (down) say("mode.soundgarden.hints" + DrumHints.next());
            return true;
        }
        if (k == GLFW.GLFW_KEY_SPACE) {
            if (down) {
                hit(Hit.drum(Hit.KICK, 14));
                Loop.heard(Hit.KICK, Util.getMillis(), amp);
                rollFrom = big ? Util.getMillis() : 0;
                rollNext = 0;
                leftFoot = false;
            } else if (up) rollFrom = 0;
            return true;
        }
        int d = switch (k) {
            case GLFW.GLFW_KEY_V -> Hit.KICK2;
            case GLFW.GLFW_KEY_Q -> Hit.CHINA;
            case GLFW.GLFW_KEY_W -> Hit.CRASH2;
            case GLFW.GLFW_KEY_E -> Hit.SPLASH;
            case GLFW.GLFW_KEY_R -> Hit.GHOST;
            case GLFW.GLFW_KEY_X -> Hit.HALF;
            case GLFW.GLFW_KEY_C -> Hit.PEDAL;
            case GLFW.GLFW_KEY_N -> Hit.TOM4;
            case GLFW.GLFW_KEY_A -> Hit.CRASH;
            case GLFW.GLFW_KEY_S -> Hit.OPEN;
            case GLFW.GLFW_KEY_D -> Hit.HAT;
            case GLFW.GLFW_KEY_F -> Hit.SNARE;
            case GLFW.GLFW_KEY_G -> Hit.TOM1;
            case GLFW.GLFW_KEY_H -> Hit.TOM2;
            case GLFW.GLFW_KEY_J -> Hit.TOM3;
            case GLFW.GLFW_KEY_K -> Hit.RIDE;
            case GLFW.GLFW_KEY_L -> Hit.BELL;
            default -> -1;
        };
        if (d >= 0 && down) drum(d, 14);
        return d >= 0;
    }

    /** Темп без песни; с песней его ведёт она. */
    private static void tempo(int dir, DeskBlockEntity a) {
        if (Show.step(a) > 0) {
            say("mode.soundgarden.tempo_song");
            return;
        }
        double at = Loop.on ? Loop.place(a) : 0;
        Groove.tempo = Math.max(50, Math.min(230, Groove.tempo + dir * 4));
        if (Loop.on) Loop.zero = Util.getMillis() - Math.round(at * Groove.step(a));   // круг не перескакивает
        say("mode.soundgarden.tempo", Groove.tempo);
    }

    private static boolean stringKey(int k, boolean down, boolean up) {
        if (stand && (k == GLFW.GLFW_KEY_LEFT_SHIFT || k == GLFW.GLFW_KEY_RIGHT_SHIFT)) return false;   // Shift — встать
        if (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) {
            if (down && inst > Hit.KEYS) say("msg.soundgarden.no_tape_orch");
            else if (down && !Tape.record()) say("msg.soundgarden.no_tape");
            return true;
        }
        if (orchestra() && k != GLFW.GLFW_KEY_LEFT_SHIFT && k != GLFW.GLFW_KEY_RIGHT_SHIFT) return orchestraKey(k, down, up);
        if (inst == Hit.BATON) return false;
        if (inst == Hit.VOICE && (k == GLFW.GLFW_KEY_TAB || k >= GLFW.GLFW_KEY_1 && k <= GLFW.GLFW_KEY_8)) {
            if (k == GLFW.GLFW_KEY_TAB) {
                if (down) {
                    ah = !ah;
                    say(ah ? "mode.soundgarden.ah" : "mode.soundgarden.oh");
                }
            } else if (down) {
                digit = k;
                sing(false);
            } else if (up && digit == k) digit = 0;
            return true;
        }
        if (k == GLFW.GLFW_KEY_TAB) {
            if (down) {
                silence();
                mode = (mode + 1) % 4;
                pace(mode == LICKS);
                Minecraft mc = Minecraft.getInstance();
                Band.stance(mc.player.getId(), inst, mode == ALL);
                if (!stand) PacketDistributor.sendToServer(new Net.Stance(true, mode == ALL));
                mc.player.playSound(com.soundgarden.Soundgarden.KNOB.get(), 0.6F, 0.9F + mode * 0.12F);
                say(inst == Hit.KEYS ? mode == LICKS ? "hint.soundgarden.keys_licks" : mode == SOLO ? "hint.soundgarden.keys_solo" : mode == ALL ? "hint.soundgarden.keys_real" : "hint.soundgarden.keys" : mode == LICKS ? inst == Hit.BASS ? "hint.soundgarden.bass_licks" : "hint.soundgarden.licks" : mode == SOLO ? "hint.soundgarden.solo" : mode == ALL ? "hint.soundgarden.real" : inst == Hit.BASS ? "hint.soundgarden.bass" : "hint.soundgarden.guitar");
            }
            return true;
        }
        if (k == GLFW.GLFW_KEY_LEFT_SHIFT || k == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            if (down) {
                shift = true;
                pull = 0;
            }
            if (up) shift = false;
            return true;
        }
        if (inst == Hit.VOICE) return false;
        if (k == GLFW.GLFW_KEY_LEFT_BRACKET || k == GLFW.GLFW_KEY_RIGHT_BRACKET) {
            if (down) tone(k == GLFW.GLFW_KEY_LEFT_BRACKET ? -1 : 1);
            return true;
        }
        if (mode == LICKS && k == GLFW.GLFW_KEY_GRAVE_ACCENT) {
            if (down) mood(1);
            return true;
        }
        if (mode == SOLO && k == GLFW.GLFW_KEY_GRAVE_ACCENT) {
            if (down) {
                scale = (scale + 1) % Key.SCALES.length;
                say("mode.soundgarden.scale", Component.translatable("scale.soundgarden." + Key.SCALES[scale]));
            }
            return true;
        }
        if (grid()) return inst == Hit.KEYS ? pianoKey(k, down, up) : gridKey(k, down, up);
        int i = k >= GLFW.GLFW_KEY_1 && k <= GLFW.GLFW_KEY_8 ? k - GLFW.GLFW_KEY_1 : -1;
        if (i < 0) return false;
        if (mode == LICKS) {
            if (down) lickOn(i, k);
            else if (up && k == lickKey && lick >= 0) {
                lickOff();
                hit(Hit.cut(7, true));
            }
            return true;
        }
        if (down) {
            if (shift && inst != Hit.BASS) {
                int h = Hit.of(Hit.NOTE, key().solo(i, octave), 0, 0, 14, Hit.AMP);
                held.clear();
                held.put(k, h);
                hit(h);
            } else {
                chord = i;
                digit = k;
                pressedAt = Util.getMillis();
                strum(rmb ? Hit.CHUG : Hit.DOWN);
                rhythm();
            }
        } else if (up) {
            if (held.remove(k) != null) hit(Hit.cut(0, true));
            if (digit == k) {
                digit = 0;
                rhythm();
            }
        }
        return true;
    }

    /** Звук усилителя, не выпуская гитару: меняет сервер, слышат все. */
    private static void tone(int dir) {
        Minecraft mc = Minecraft.getInstance();
        if (stand) return;                                                 // у рояля звук один — свой
        if (inst == Hit.KEYS) {
            silence();
            keys = Math.floorMod(keys + dir, 4);
            Band.warm(Hit.KEYS, keys);
            mc.player.playSound(com.soundgarden.Soundgarden.KNOB.get(), 0.6F, 1.1F);
            say("amp.soundgarden.tone", Component.translatable("keys.soundgarden." + com.soundgarden.music.Bank.KEYS[keys]));
            return;
        }
        DeskBlockEntity a = Band.desk(mc.player.position());
        if (mode == LICKS && set().sound() > 0) {                          // у этого настроения звук свой — меняем только его
            int s = Math.floorMod(lickSound() - 1 + dir, 7) + 1;
            SOUND[side()][mood()] = s == set().sound() ? 0 : s;
            warm(mc.player);
            mc.player.playSound(com.soundgarden.Soundgarden.KNOB.get(), 0.6F, 1.1F);
            say("amp.soundgarden.tone", Component.translatable(inst == Hit.BASS ? "bass.soundgarden." + BassTone.IDS[s] : "tone.soundgarden." + com.soundgarden.music.Tone.of(s - 1).id));
            return;
        }
        if (inst == Hit.BASS) {
            bassTone = Math.floorMod(bassTone + dir, BassTone.IDS.length);
            warm(mc.player);
            mc.player.playSound(com.soundgarden.Soundgarden.KNOB.get(), 0.6F, 1.1F);
            Component now = Component.translatable("bass.soundgarden." + BassTone.IDS[bass(a)]);
            say("amp.soundgarden.tone", bassTone == 0 ? Component.translatable("bass.soundgarden.auto", now) : now);
            return;
        }
        if (a == null) {
            say("msg.soundgarden.no_amp");
            return;
        }
        com.soundgarden.music.Tone t = com.soundgarden.music.Tone.of(a.tone() + dir);
        Band.warm(inst, t.ordinal());
        PacketDistributor.sendToServer(new Net.Sound(dir));
        say("amp.soundgarden.tone", Component.translatable("tone.soundgarden." + t.id));
    }

    /** У соло одна струна на всех: новая нота сменяет прежнюю связно. */
    private static final int SOLO_VOICE = Licks.VOICE;

    static int open(int row) { return (inst == Hit.BASS ? BASS : GUITAR)[row]; }

    /** Нота под клавишей: ряд — струна, столбец — вправо по грифу. */
    static int note(int row, int col) {
        if (mode == ALL) return open(row) + neck + col;
        Key k = key();
        int n = k.step(scale, (row + climb) * k.perString(scale) + col, open(0));
        while (n > 96) n -= 12;
        return n;
    }

    /** Где клавиша: ряд * 10 + столбец или -1. */
    static int place(int k) {
        for (int r = 0; r < 4; r++) for (int c = 0; c < 10; c++) if (ROWS[r][c] == k) return r * 10 + c;
        return -1;
    }

    private static boolean gridKey(int k, boolean down, boolean up) {
        int at = place(k);
        if (at < 0) return k >= GLFW.GLFW_KEY_SPACE && k <= GLFW.GLFW_KEY_WORLD_2;    // остальные буквы не должны ничего открывать
        int row = at / 10, v = mode == SOLO ? SOLO_VOICE : row;
        if (down) {
            if (self) lickOff();
            boolean tie = mode == SOLO && !held.isEmpty() && !rmb && !lmb;  // прежняя клавиша ещё зажата — связно, без медиатора
            if (!shift || mode == SOLO) pull = 0;
            diveTo = 0;
            int n = note(row, at % 10);
            held.remove(k);
            held.put(k, Hit.of(Hit.NOTE, n, 0, v, 14, Hit.AMP));
            pickNext = Util.getMillis() + Show.fast(Band.desk(Minecraft.getInstance().player.position()));
            hit(Hit.of(rmb ? Hit.MUTE : tie ? Hit.LEGATO : Hit.NOTE, n, 0, v, tie ? 12 : 14, Hit.AMP));
            last = n;
            hand(n - open(row));
        } else if (up && held.containsKey(k)) {
            boolean top = true;
            for (int q : held.keySet()) top = q == k;                       // отпустили ту, что звучит?
            held.remove(k);
            if (mode == SOLO) {
                if (held.isEmpty()) hit(Hit.cut(v, true));
                else if (top) {
                    int back = 0, key = 0;
                    for (Map.Entry<Integer, Integer> e : held.entrySet()) {
                        back = Hit.value(e.getValue());
                        key = e.getKey();
                    }
                    if (!lmb) hit(Hit.of(Hit.LEGATO, back, 0, v, 11, Hit.AMP));
                    last = back;
                    hand(back - open(place(key) / 10));
                }
            } else if (held.values().stream().noneMatch(h -> Hit.voice(h) == v)) hit(Hit.cut(v, true));
        }
        return true;
    }

    /** Клавиши компьютера как клавиши рояля: Z S X D C… — нижняя октава, Q 2 W 3 E… — верхняя. */
    private static final int[] PIANO_LOW = {GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_G, GLFW.GLFW_KEY_B, GLFW.GLFW_KEY_H, GLFW.GLFW_KEY_N, GLFW.GLFW_KEY_J, GLFW.GLFW_KEY_M, GLFW.GLFW_KEY_COMMA, GLFW.GLFW_KEY_L, GLFW.GLFW_KEY_PERIOD, GLFW.GLFW_KEY_SEMICOLON, GLFW.GLFW_KEY_SLASH},
        PIANO_HIGH = {GLFW.GLFW_KEY_Q, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_3, GLFW.GLFW_KEY_E, GLFW.GLFW_KEY_R, GLFW.GLFW_KEY_5, GLFW.GLFW_KEY_T, GLFW.GLFW_KEY_6, GLFW.GLFW_KEY_Y, GLFW.GLFW_KEY_7, GLFW.GLFW_KEY_U, GLFW.GLFW_KEY_I, GLFW.GLFW_KEY_9, GLFW.GLFW_KEY_O, GLFW.GLFW_KEY_0, GLFW.GLFW_KEY_P};

    /** Нота под клавишей у клавишника или -1: в соло каждый ряд — гамма, ряд выше — октавой выше. */
    private static int pianoNote(int k) {
        int base = orchestra() ? (low() + 5) / 12 * 12 + (octave - 1) * 12 : 36 + climb * 12;
        if (mode == ALL) {
            for (int i = 0; i < PIANO_LOW.length; i++) if (PIANO_LOW[i] == k) return base + i;
            for (int i = 0; i < PIANO_HIGH.length; i++) if (PIANO_HIGH[i] == k) return base + 12 + i;
            return -1;
        }
        int at = place(k);
        if (at < 0) return -1;
        Key q = key();
        int n = q.step(scale, at % 10, 28) + at / 10 * 12 + climb * 12;
        while (n > 96) n -= 12;
        return n;
    }

    /** Сколько нот держишь — столько и звучит: у каждой свой голос. */
    private static boolean pianoKey(int k, boolean down, boolean up) {
        int n = pianoNote(k);
        if (n < 0) return k >= GLFW.GLFW_KEY_SPACE && k <= GLFW.GLFW_KEY_WORLD_2;
        if (down) {
            if (self) lickOff();
            int v = 0;
            for (int i = 0; i < 7; i++) {
                int q = i;
                if (held.values().stream().noneMatch(h -> Hit.voice(h) == q)) {
                    v = i;
                    break;
                }
            }
            int h = Hit.of(Hit.NOTE, n, 0, v, 13, keys);
            held.remove(k);
            held.put(k, h);
            hit(h);
        } else if (up) {
            Integer h = held.remove(k);
            if (h != null) hit(Hit.cut(Hit.voice(h), true));
        }
        return true;
    }

    private static int last = 64;

    private static void hand(int fret) {
        PlayState s = Band.of(Minecraft.getInstance().player);
        if (s != null) s.neckTo = PlayState.fretY(Math.max(0, Math.min(16, fret)));
    }

    // ---------------------------------------------------------------- мышь
    public static void mouse(InputEvent.MouseButton.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (!on && !drums || mc.screen != null || mc.player == null || e.getButton() > 2 || e.getButton() == 2 && !on) return;
        boolean down = e.getAction() == GLFW.GLFW_PRESS, left = e.getButton() == 0;
        if (e.getButton() == 1) rmb = down;
        if (left) lmb = down;
        if (!down) {                                                       // отпускание игре отдать, чтобы кнопка не «залипла»
            if (drums) return;
            if (left && self) {
                lickOff();
                hit(Hit.cut(7, true));
            }
            if (inst > Hit.KEYS) {
                if (left) tuneNext = 0;
                return;
            }
            if (inst != Hit.VOICE) rhythm();
            return;
        }
        e.setCanceled(true);
        long now = Util.getMillis();
        DeskBlockEntity amp = Band.desk(mc.player.position());
        if (drums) {
            int b = left ? 0 : 1, kind = left ? aimed : Hit.KICK;
            drum(kind, 14);
            downAt[b] = now;
            slot[b] = Long.MIN_VALUE;
            return;
        }
        if (inst == Hit.BATON) {
            if (left) {
                mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                PacketDistributor.sendToServer(new Net.Conduct());
            }
            return;
        }
        if (inst > Hit.KEYS) {
            tuneNext = 0;
            tuneStep = tuneStep / 4 * 4;
            return;
        }
        if (inst == Hit.KEYS && left && mode == CHORDS && digit == 0 && score()) return;   // дальше играет своя партия
        if (inst == Hit.VOICE) {
            if (e.getButton() == 1) {
                go = !go;
                hit(Hit.shout(shift ? Hit.SCREAM : go ? Hit.HEY : Hit.GO, 14));
                if (sungAt > 0) sungAt = now - 1500;                         // крикнул — и поёт дальше
            } else if (left) sing(false);
            return;
        }
        if (left && inst <= Hit.KEYS && lick < 0 && held.isEmpty() && (mode == LICKS || mode == SOLO)) {
            lickOn(first(), 0);
            self = true;
            return;
        }
        if (mode == LICKS || e.getButton() == 2 && !grid()) return;
        if (grid()) {
            if (e.getButton() == 2) {
                if (inst != Hit.KEYS) hit(Hit.of(Hit.SQUEAL, last, 0, SOLO_VOICE, 15, Hit.AMP));
                return;
            }
            if (left && !held.isEmpty()) {
                repick();
                pickNext = now + Show.fast(amp);
            }
            return;
        }
        if (now - pressedAt >= 70 && inst == Hit.KEYS) play(left ? 'C' : keys == Hit.ORGAN ? 'x' : 'b');
        else if (now - pressedAt >= 70 && !(left && start(amp))) strum(left ? rmb ? Hit.CHUG : Hit.DOWN : Hit.UP);   // цифру и мышь нажали разом — это один удар
        rhythm();
    }

    public static void wheel(InputEvent.MouseScrollingEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null) return;
        if (!on && !drums) {                                               // Shift + колесо крутит ручку, на которую смотришь
            if (!mc.player.isShiftKeyDown() || !(mc.hitResult instanceof BlockHitResult h) || h.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK || !(mc.level.getBlockEntity(h.getBlockPos()) instanceof DeskBlockEntity a)) return;
            int part = a instanceof PodiumBlockEntity ? PodiumBlock.NEXT : a instanceof SpeakerBlockEntity ? AmpBlock.VOLUME : AmpBlock.part(a.getBlockState(), h.getBlockPos(), h), dir = (int) Math.signum(e.getScrollDeltaY());
            e.setCanceled(true);
            if (part != AmpBlock.LAMP && dir != 0) PacketDistributor.sendToServer(new Net.Turn(h.getBlockPos(), part, !(a instanceof PodiumBlockEntity) && part == AmpBlock.VOLUME ? dir : -dir));
            return;
        }
        e.setCanceled(true);
        int d = (int) Math.signum(e.getScrollDeltaY());
        if (d == 0) return;
        if (drums) {
            Loop.turn(-d, Band.desk(mc.player.position()));
            say("loop.soundgarden.title", Component.translatable("loop.soundgarden." + Loop.name()));
            return;
        }
        if (inst == Hit.VOICE || inst == Hit.BATON || inst == Hit.PERCUSSION || inst == Hit.TIMPANI) return;
        if (inst > Hit.KEYS) {
            octave = Math.max(0, Math.min(2, octave + d));
            say("mode.soundgarden.octave", octave + 1);
            return;
        }
        if (mode == LICKS) {
            if (shift) tempo(d, Band.desk(mc.player.position()));
            else mood(-d);
            return;
        }
        if (grid() && !held.isEmpty()) {
            diveTo = Math.max(-12, Math.min(0, diveTo + d * 3));            // держишь ноту — колесо работает рычагом
        } else if (mode == ALL && inst != Hit.KEYS) {
            neck = Math.max(0, Math.min(12, neck + d));
            say("mode.soundgarden.neck", neck);
        } else if (grid()) {
            climb = Math.max(0, Math.min(inst == Hit.KEYS ? 2 : 3, climb + d));
            say("mode.soundgarden.octave", climb + 1);
        } else if (!shift || inst == Hit.BASS) tempo(d, Band.desk(mc.player.position()));
        else {
            octave = Math.max(0, Math.min(2, octave + d));
            say("mode.soundgarden.octave", octave + 1);
        }
    }

    /** Shift в стойке — это игра, а не присед. */
    public static void move(MovementInputUpdateEvent e) {
        if (!on || stand) return;
        var i = e.getInput();
        i.shiftKeyDown = false;
        if (Tricks.hop) {
            Tricks.hop = false;
            if (Minecraft.getInstance().player.onGround()) i.jumping = true;
        }
        if (Tricks.rooted()) {                                             // на коленях не ходят
            i.forwardImpulse = i.leftImpulse = 0;
            i.up = i.down = i.left = i.right = i.jumping = false;
        }
        if (inst != Hit.KEYS) return;                                      // клавиатура стоит на полу: с ней не ходят
        i.forwardImpulse = i.leftImpulse = 0;
        i.up = i.down = i.left = i.right = i.jumping = false;
    }

    /** Esc сначала убирает инструмент, а меню открывается только со второго раза. */
    public static void screen(ScreenEvent.Opening e) {
        if (strange(e.getNewScreen())) {
            e.setCanceled(true);
            return;
        }
        if (on && !stand && e.getNewScreen() instanceof PauseScreen && Minecraft.getInstance().isWindowActive()) {
            putDown();
            e.setCanceled(true);
        }
    }

    private Jam() {}
}

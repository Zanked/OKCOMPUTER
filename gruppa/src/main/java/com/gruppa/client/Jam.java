package com.gruppa.client;

import com.gruppa.block.AmpBlock;
import com.gruppa.block.AmpBlockEntity;
import com.gruppa.entity.DrumKit;
import com.gruppa.item.InstrumentItem;
import com.gruppa.music.Hit;
import com.gruppa.music.Key;
import com.gruppa.net.Net;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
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

    static boolean real;
    static int chord, octave = 1, neck;
    private static boolean on, rmb, shift, drums;
    private static int inst, wait;
    private static long pressedAt;
    /** Зажатые ноты: клавиша -> удар. */
    static final Map<Integer, Integer> held = new LinkedHashMap<>();

    /** Стоит в стойке с гитарой или басом. */
    static boolean strings() { return on; }
    static boolean drums() { return drums; }
    static int inst() { return drums ? Hit.DRUMS : inst; }

    // ---------------------------------------------------------------- взять и убрать
    static void pickUp() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || on || drums) return;
        inst = InstrumentItem.kind(p.getMainHandItem());
        if (inst < 0) return;
        on = true;
        real = false;
        rmb = shift = false;
        wait = 12;
        held.clear();
        KeyMapping.releaseAll();
        Band.stance(p.getId(), inst, false);
        warm(p);
        say(inst == Hit.BASS ? "hint.gruppa.bass" : "hint.gruppa.guitar");
    }

    static void putDown() {
        if (!on) return;
        on = false;
        silence();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Band.stance(mc.player.getId(), -1, false);
        if (mc.getConnection() != null) PacketDistributor.sendToServer(new Net.Stance(false, false));
    }

    /** Сервер сказал, что инструмента в руках нет. */
    static void refused() {
        if (on && wait <= 0) {
            on = false;
            silence();
        }
    }

    private static void silence() {
        held.clear();
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null) {
            PlayState s = Band.of(p);
            if (s != null) hit(Hit.of(Hit.CUT, 0, 0, 7, 0, 3));
        }
    }

    private static void warm(LocalPlayer p) {
        AmpBlockEntity a = Band.amp(p.position());
        Band.warm(inst(), a == null ? 0 : a.tone());
    }

    /** Строчка сверху экрана, которая сама гаснет: внизу её закрывала бы гитара. */
    private static void say(String key, Object... a) {
        line = Component.translatable(key, a).getString();
        lineEnd = Util.getMillis() + (key.startsWith("hint") ? 9000 : 1600);
    }

    private static String line = "";
    private static long lineEnd;

    public static void hud(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        long left = lineEnd - Util.getMillis();
        if (left <= 0 || !on && !drums || mc.options.hideGui || mc.screen != null) return;
        int al = (int) Math.min(255, left * 255 / 500);
        if (al < 12) return;
        List<String> rows = new ArrayList<>();
        StringBuilder row = new StringBuilder();
        int max = Math.min(330, mc.getWindow().getGuiScaledWidth() - 40);
        for (String part : line.split(" · ")) {
            if (!row.isEmpty() && mc.font.width(row + "  ·  " + part) > max) {
                rows.add(row.toString());
                row.setLength(0);
            }
            row.append(row.isEmpty() ? "" : "  ·  ").append(part);
        }
        rows.add(row.toString());
        int w = rows.stream().mapToInt(mc.font::width).max().orElse(0) + 16, h = rows.size() * 11 + 7, cx = mc.getWindow().getGuiScaledWidth() / 2, y = 8, bg = al * 7 / 10 << 24 | 0x241A1E;
        e.getGuiGraphics().fill(cx - w / 2, y, cx + w / 2, y + h, bg);
        e.getGuiGraphics().fill(cx - w / 2 + 1, y - 1, cx + w / 2 - 1, y, bg);
        e.getGuiGraphics().fill(cx - w / 2 + 1, y + h, cx + w / 2 - 1, y + h + 1, bg);
        for (int i = 0; i < rows.size(); i++) e.getGuiGraphics().drawString(mc.font, rows.get(i), cx - mc.font.width(rows.get(i)) / 2, y + 4 + i * 11, al << 24 | 0xF5E9CE, false);
    }

    static void clear() {
        on = drums = false;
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
        boolean kit = p.getVehicle() instanceof DrumKit;
        if (kit && !drums) {
            putDown();
            drums = true;
            Band.warm(Hit.DRUMS, 0);
            wait = 3;
        } else if (!kit) drums = false;
        if (drums && wait == 1) say("hint.gruppa.drums");
        if (on && (InstrumentItem.kind(p.getMainHandItem()) != inst || !p.isAlive() || p.isSpectator())) putDown();
        if (on && p.tickCount % 20 == 0) warm(p);
        if (mc.screen != null && !held.isEmpty()) silence();
        if (!on && mc.screen == null && mc.hitResult instanceof BlockHitResult h && h.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && mc.level.getBlockEntity(h.getBlockPos()) instanceof AmpBlockEntity a) p.displayClientMessage(a.describe(AmpBlock.part(a.getBlockState(), h.getBlockPos(), h)), true);
        if (on) {
            PlayState s = Band.of(p);
            if (s != null) for (ToneSound t : s.voice) if (t != null) t.vibrato = shift && (real || !held.isEmpty()) || rmb && shift ? 1 : 0;
        }
    }

    // ---------------------------------------------------------------- удар
    private static void hit(int h) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int i = inst();
        boolean mimed = Band.mimed(mc.player);
        if (!mimed) {
            Band.strike(mc.player, i, h, 0, true);
            Show.live(mc.player, i, h);
            if (mc.getConnection() != null) PacketDistributor.sendToServer(new Net.Strike(i, h, (int) (Util.getMillis() & 0x7FFFFFFF)));
        }
    }

    static Key key() {
        LocalPlayer p = Minecraft.getInstance().player;
        return Show.key(p == null ? null : Band.amp(p.position()));
    }

    /** Подсказка: какой аккорд играет группа сейчас, -1 — нет. */
    static int hint() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null ? -1 : Show.chord(Band.amp(p.position()));
    }

    private static void strum(int kind) {
        Key k = key();
        int c = k.chordPitch(chord);
        if (inst == Hit.BASS) {
            int n = Key.bassRoot(c) + (shift ? 12 : 0);
            hit(Hit.of(kind == Hit.DOWN ? Hit.NOTE : Hit.MUTE, n, 0, 0, kind == Hit.DOWN ? 14 : 12, Hit.AMP));
        } else hit(Hit.of(kind, Key.guitarRoot(c), k.chordQ(chord), 0, kind == Hit.UP ? 11 : 14, Hit.AMP));
        PlayState s = Band.of(Minecraft.getInstance().player);
        if (s != null) s.neckTo = labelY(chord);                           // рука — к подписи, а не к настоящему ладу
    }

    /** Где на грифе подписан аккорд. */
    static float labelY(int i) { return 21.2F - i * 1.95F; }

    // ---------------------------------------------------------------- клавиши
    public static void keys(InputEvent.Key e) {
        Minecraft mc = Minecraft.getInstance();
        if (!on && !drums || mc.screen != null || mc.player == null) return;
        boolean down = e.getAction() == GLFW.GLFW_PRESS, up = e.getAction() == GLFW.GLFW_RELEASE;
        if (drums ? drumKey(e.getKey(), down) : on && stringKey(e.getKey(), down, up)) swallow(InputConstants.getKey(e.getKey(), e.getScanCode()));
    }

    /** Клавиша уже сыграла — игра не должна ни шагать, ни менять слот, ни открывать инвентарь. */
    private static void swallow(InputConstants.Key k) {
        for (KeyMapping m : Minecraft.getInstance().options.keyMappings) if (m.getKey().equals(k)) {
            m.setDown(false);
            while (m.consumeClick()) { }
        }
    }

    private static boolean drumKey(int k, boolean down) {
        int d = switch (k) {
            case GLFW.GLFW_KEY_SPACE -> Hit.KICK;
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
        if (d >= 0 && down) hit(Hit.drum(d, 13));
        return d >= 0;
    }

    private static boolean stringKey(int k, boolean down, boolean up) {
        if (k == GLFW.GLFW_KEY_TAB) {
            if (down) {
                real = !real;
                silence();
                Minecraft mc = Minecraft.getInstance();
                Band.stance(mc.player.getId(), inst, real);
                PacketDistributor.sendToServer(new Net.Stance(true, real));
                mc.player.playSound(com.gruppa.Gruppa.KNOB.get(), 0.6F, real ? 1.2F : 0.9F);
                say(real ? "hint.gruppa.real" : inst == Hit.BASS ? "hint.gruppa.bass" : "hint.gruppa.guitar");
            }
            return true;
        }
        if (k == GLFW.GLFW_KEY_LEFT_SHIFT || k == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            if (down) shift = true;
            if (up) shift = false;
            return true;
        }
        if (real) return realKey(k, down, up);
        int i = k >= GLFW.GLFW_KEY_1 && k <= GLFW.GLFW_KEY_8 ? k - GLFW.GLFW_KEY_1 : -1;
        if (i < 0) return k == GLFW.GLFW_KEY_9 || k == GLFW.GLFW_KEY_Q || k == GLFW.GLFW_KEY_F;   // не выбросить гитару случайно
        if (down) {
            if (shift && inst == Hit.GUITAR) {
                int h = Hit.of(Hit.NOTE, key().solo(i, octave), 0, 0, 14, Hit.AMP);
                held.clear();
                held.put(k, h);
                hit(h);
            } else {
                chord = i;
                pressedAt = Util.getMillis();
                strum(rmb ? Hit.CHUG : Hit.DOWN);
            }
        } else if (up && held.remove(k) != null) hit(Hit.of(Hit.CUT, 0, 0, 0, 0, 3));
        return true;
    }

    private static boolean realKey(int k, boolean down, boolean up) {
        for (int r = 0; r < 4; r++) for (int c = 0; c < 10; c++) if (ROWS[r][c] == k) {
            int v = (inst == Hit.BASS ? BASS : GUITAR)[r] + neck + c;
            if (down) {
                int h = Hit.of(rmb ? Hit.MUTE : Hit.NOTE, v, 0, r, 14, Hit.AMP);
                held.put(k, h);
                hit(h);
                PlayState s = Band.of(Minecraft.getInstance().player);
                if (s != null) s.neckTo = PlayState.fretY(Math.min(16, neck + c));
            } else if (up) {
                held.remove(k);
                int row = r;
                boolean other = held.values().stream().anyMatch(h -> Hit.voice(h) == row);
                if (!other) hit(Hit.of(Hit.CUT, 0, 0, r, 0, 3));
            }
            return true;
        }
        // остальные буквы и знаки тоже не должны ничего открывать
        return k >= GLFW.GLFW_KEY_APOSTROPHE && k <= GLFW.GLFW_KEY_GRAVE_ACCENT || k == GLFW.GLFW_KEY_SPACE;
    }

    // ---------------------------------------------------------------- мышь
    public static void mouse(InputEvent.MouseButton.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (!on && !drums || mc.screen != null || mc.player == null || e.getButton() > 1) return;
        boolean down = e.getAction() == GLFW.GLFW_PRESS, left = e.getButton() == 0;
        if (!left) rmb = down;
        if (!down) return;                                                 // отпускание игре отдать, чтобы кнопка не «залипла»
        e.setCanceled(true);
        if (drums) {
            hit(Hit.drum(left ? Hit.SNARE : Hit.HAT, left ? 14 : 12));
            return;
        }
        if (real) {
            if (left) for (int h : held.values().stream().mapToInt(i -> i).toArray()) hit(rmb ? Hit.of(Hit.MUTE, Hit.value(h), 0, Hit.voice(h), 13, Hit.AMP) : h);
            return;
        }
        if (Util.getMillis() - pressedAt < 70) return;                     // цифру и мышь нажали разом — это один удар
        if (left) strum(rmb ? Hit.CHUG : Hit.DOWN);
        else strum(Hit.UP);
    }

    public static void wheel(InputEvent.MouseScrollingEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null) return;
        if (!on && !drums) {                                               // Shift + колесо крутит ручку, на которую смотришь
            if (!mc.player.isShiftKeyDown() || !(mc.hitResult instanceof BlockHitResult h) || h.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK || !(mc.level.getBlockEntity(h.getBlockPos()) instanceof AmpBlockEntity a)) return;
            int part = AmpBlock.part(a.getBlockState(), h.getBlockPos(), h), dir = (int) Math.signum(e.getScrollDeltaY());
            e.setCanceled(true);
            if (part != AmpBlock.LAMP && dir != 0) PacketDistributor.sendToServer(new Net.Turn(h.getBlockPos(), part, -dir));
            return;
        }
        e.setCanceled(true);
        int d = (int) Math.signum(e.getScrollDeltaY());
        if (!on || d == 0) return;
        if (real) {
            neck = Math.max(0, Math.min(12, neck + d));
            say("mode.gruppa.neck", neck);
        } else if (inst == Hit.GUITAR) {
            octave = Math.max(0, Math.min(2, octave + d));
            say("mode.gruppa.octave", octave + 1);
        }
    }

    /** Shift в стойке — это игра, а не присед. */
    public static void move(MovementInputUpdateEvent e) {
        if (on) e.getInput().shiftKeyDown = false;
    }

    /** Esc сначала убирает инструмент, а меню открывается только со второго раза. */
    public static void screen(ScreenEvent.Opening e) {
        if (on && e.getNewScreen() instanceof PauseScreen && Minecraft.getInstance().isWindowActive()) {
            putDown();
            e.setCanceled(true);
        }
    }

    private Jam() {}
}

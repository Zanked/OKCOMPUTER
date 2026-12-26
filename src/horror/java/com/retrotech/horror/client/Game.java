package com.retrotech.horror.client;

import com.retrotech.api.OsProgram;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.horror.HorrorMod;
import com.retrotech.horror.SignDisc;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Игра с диска без подписи: один и тот же дом, семь запусков, и с каждым в нём что-то не так. Оружия нет, проиграть
 * нельзя: самое худшее — оказаться снова в начале коридора. Всё, что делает игрок, — ходит, смотрит и трогает.
 */
final class Game implements OsProgram {
    enum Mode { MENU, SETTINGS, PLAY, PAUSE }

    static final int RUNS = 7;
    private static final int W = OsDraw.W, H = OsDraw.H;
    private static final ResourceLocation MENU = HorrorMod.id("textures/gui/menu.png"), WHO = HorrorMod.id("textures/gui/menu_who.png"), OFF = HorrorMod.id("textures/gui/menu_off.png"), EYE = HorrorMod.id("textures/gui/eye.png"), NOISE = HorrorMod.id("textures/gui/noise.png");
    private static final float EYES = 1.5F, BODY = 0.22F, FOV = 62;

    private final Minecraft mc = Minecraft.getInstance();
    private final OsScreen os;
    private final Tale tale = Tale.get();
    private final Sounds snd = new Sounds();
    private final Random rnd = new Random();
    private final CompletableFuture<House> reading;
    private final CompletableFuture<Void> pictures;
    private final long opened = System.nanoTime();
    private long last = opened;
    private House house;
    private Scene scene;

    Mode mode = Mode.MENU;
    private int menuAt, tries, chosen;
    private boolean over;
    private float menuT;
    private final Set<Integer> held = new HashSet<>();

    // ---- игрок
    float x, z, yaw, pitch;
    private float bob, stepAt, still;
    private boolean lock;
    // ---- запуск
    int run, step;
    private float t, total, idle, fade = 1, fadeTo, fadeIn = 1.2F, burst;
    private boolean ending;
    private final Map<String, Door> doors = new HashMap<>();
    private final List<Spot> spots = new ArrayList<>();
    private Spot aim;
    private final Deque<Line> lines = new ArrayDeque<>();
    private Line line;
    private float lineT;
    private int typed;
    private String hint;
    /** Сработавшие в этом шаге отметки времени. */
    private final Set<String> done = new HashSet<>();

    private record Line(String text, float hold, boolean voice) {}

    /** Дверь: насколько открыта и куда едет. */
    private static final class Door {
        final House.Part part;
        final float open;
        /** Поле двери: где петля и куда смотрит створка, пока закрыта (вдоль z или вдоль x). */
        final boolean along;
        float at, want;
        boolean locked, jam;

        Door(House.Part part, float open, boolean along) {
            this.part = part;
            this.open = open;
            this.along = along;
        }

        /** Середина створки сейчас. */
        float mx() {
            return part.x + (along ? (float) Math.sin(part.turn) : (float) Math.cos(part.turn)) * 0.45F;
        }

        float mz() {
            return part.z + (along ? (float) Math.cos(part.turn) : -(float) Math.sin(part.turn)) * 0.45F;
        }
    }

    /** То, что можно тронуть. */
    private static final class Spot {
        final String id, prompt;
        final float x, y, z, r;
        Runnable act;

        Spot(String id, String prompt, float x, float y, float z, float r, Runnable act) {
            this.id = id;
            this.prompt = prompt;
            this.x = x;
            this.y = y;
            this.z = z;
            this.r = r;
            this.act = act;
        }
    }

    /** Лампа: включена ли, сейчас и её цвет. */
    private static final class Lamp {
        float want, now, flick;
        float r, g, b;
        final float[] out;

        Lamp(float[] out) {
            this.out = out;
        }
    }

    private Lamp near, far, kitchen, fridge, study, crt, bed, night, l1, l2, l3;
    private Lamp[] lamps;
    private float moon;
    private static final float[] WARM = {2.3F, 1.62F, 0.95F}, COLD = {0.95F, 1.5F, 1.4F}, ICE = {0.75F, 0.98F, 1.08F}, EMBER = {3.4F, 1.25F, 0.55F}, TUBE = {0.35F, 0.75F, 0.6F};

    Game(OsScreen os) {
        this.os = os;
        chosen = Math.min(tale.run, RUNS - 1);
        snd.master = tale.volume;
        var tm = mc.getTextureManager();
        var pool = Util.backgroundExecutor();
        pictures = CompletableFuture.allOf(tm.preload(Scene.COLOR, pool), tm.preload(Scene.LIGHT, pool), tm.preload(MENU, pool), tm.preload(WHO, pool), tm.preload(OFF, pool));
        reading = CompletableFuture.supplyAsync(() -> {
            try (InputStream in = mc.getResourceManager().open(HorrorMod.id("house/house.bin"))) {
                return new House(in);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }, pool);
    }

    static String tr(String key, Object... args) {
        return I18n.get("retrotech_horror." + key, args);
    }

    // ================================================================== программа ОС
    @Override
    public void render(GuiGraphics g, double mx, double my) {
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - last) / 1e9F);
        last = now;
        if (scene == null) {
            if (!reading.isDone() || !pictures.isDone()) {
                OsDraw.rawFill(g, 0, 0, W, H, 0xFF000000);
                return;
            }
            house = reading.join();
            scene = new Scene(house);
            build();
        }
        if (mode == Mode.PLAY && !mc.isWindowActive() && !testing) mode = Mode.PAUSE;
        switch (mode) {
            case MENU, SETTINGS -> menu(g, mx, my, dt);
            case PLAY -> {
                update(dt);
                if (mode == Mode.PLAY || mode == Mode.PAUSE) world(g);
                else menu(g, mx, my, 0);
            }
            case PAUSE -> {
                snd.quiet(false);
                world(g);
                pause(g, mx, my);
            }
        }
    }

    /** Проверке не нужно, чтобы игра останавливалась без окна в фокусе. */
    static boolean testing;

    @Override
    public boolean grabs() {
        return mode == Mode.PLAY;
    }

    @Override
    public boolean ownCursor() {
        return mode == Mode.PLAY;
    }

    @Override
    public boolean finished() {
        return over;
    }

    @Override
    public void look(double dx, double dy) {
        if (mode != Mode.PLAY || lock || view != 0) return;
        float k = 0.0021F * tale.sense;
        yaw -= (float) dx * k;
        pitch = Math.max(-1.45F, Math.min(1.35F, pitch - (float) dy * k));
    }

    @Override
    public void press(double px, double py, int button) {
        if (mode == Mode.PLAY) {
            if (button == 0) use();
        } else if (button == 0) click(px, py);
    }

    @Override
    public boolean key(int key, int mods) {
        if (!held.add(key)) return true;
        if (mode == Mode.PLAY) {
            if (key == GLFW.GLFW_KEY_E || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_SPACE) use();
        } else keys(key);
        return true;
    }

    @Override
    public void keyUp(int key) {
        held.remove(key);
    }

    @Override
    public boolean escape() {
        switch (mode) {
            case PLAY -> mode = Mode.PAUSE;
            case PAUSE -> mode = Mode.PLAY;
            case SETTINGS -> {
                mode = Mode.MENU;
                menuAt = 1;
            }
            case MENU -> {
                return false;
            }
        }
        held.clear();
        return true;
    }

    @Override
    public void stop() {
        snd.quiet(true);
        tale.save();
        if (scene != null) scene.close();
        scene = null;
    }

    // ================================================================== меню
    private String[] items() {
        return switch (mode) {
            case SETTINGS -> new String[] {tr("menu.sound", Math.round(tale.volume * 100)), tr("menu.sense", Math.round(tale.sense * 100)), tr("menu.jumps", tr(tale.jumps ? "menu.yes" : "menu.no")), tr("menu.haunt", tr("menu.haunt." + tale.haunt)), tr("menu.back")};
            case PAUSE -> new String[] {tr("menu.resume"), tr("menu.leave")};
            default -> new String[] {tale.done ? tr("menu.enter_n", chosen + 1) : tr("menu.enter"), tr("menu.settings"), tr("menu.exit")};
        };
    }

    private int itemX() {
        return mode == Mode.PAUSE ? W / 2 - 40 : 34;
    }

    private int itemY(int i) {
        return (mode == Mode.PAUSE ? H / 2 - 10 : 42) + i * 20;
    }

    private void menu(GuiGraphics g, double mx, double my, float dt) {
        menuT += dt;
        snd.loop("wind", 0.55F);
        snd.loop("hum", 0);
        snd.loop("dark", tale.run >= 3 && !tale.done ? 0.25F : 0);
        OsDraw.image(g, MENU, 0, 0, W, H);
        // в окне кто-то есть — с третьего запуска и не всё время
        float who = tale.done ? 0 : tale.run >= 2 ? 1 : 0;
        if (tale.done) OsDraw.image(g, OFF, 0, 0, W, H);
        if (who > 0 && menuT % 23 > 4 + tale.run % 3) OsDraw.image(g, WHO, 0, 0, W, H);
        if (rnd.nextFloat() < 0.012F) burst = Math.max(burst, 0.10F);
        noise(g, 0.05F + burst);
        burst = Math.max(0, burst - dt);
        list(g, mx, my);
        if (mode == Mode.MENU) {
            String s = tale.done ? tr("menu.done") : tale.run > 0 ? tr("menu.run", tale.run + 1) : "";
            if (!s.isEmpty()) print(g, s, 34, H - 26, 0x8A90A4);
        }
    }

    private void pause(GuiGraphics g, double mx, double my) {
        OsDraw.rawFill(g, 0, 0, W, H, 0xA0000000);
        list(g, mx, my);
    }

    private void list(GuiGraphics g, double mx, double my) {
        String[] it = items();
        menuAt = Math.max(0, Math.min(menuAt, it.length - 1));
        for (int i = 0; i < it.length; i++) {
            int x = itemX(), y = itemY(i), w = OsDraw.width(it[i], false);
            if (mx >= x - 12 && mx < x + Math.max(90, w + 10) && my >= y - 6 && my < y + 14 && menuAt != i) {
                menuAt = i;
                snd.one("text", 0.6F, 0.8F);
            }
            boolean sel = menuAt == i, exit = mode == Mode.MENU && i == 2 && !tale.done;
            int shake = exit && sel && tries > 0 ? rnd.nextInt(3) - 1 : 0;
            if (sel) print(g, ">", x - 12, y, 0xECE8D6);
            print(g, exit && tries > 0 ? tr("menu.exit_no") : it[i], x + shake, y, exit ? 0x5A6072 : sel ? 0xECE8D6 : 0x969CAA);
            if (exit && tries == 0) OsDraw.rawFill(g, x - 1, y + 4, x + w + 1, y + 5, 0xFF782828);
        }
    }

    private void keys(int key) {
        int n = items().length;
        if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_W) menuAt = (menuAt + n - 1) % n;
        else if (key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_S) menuAt = (menuAt + 1) % n;
        else if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_A) change(-1);
        else if (key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_D) change(1);
        else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_E || key == GLFW.GLFW_KEY_KP_ENTER) pick();
        else return;
        snd.one("text", 0.6F, 0.8F);
    }

    private void click(double px, double py) {
        for (int i = 0; i < items().length; i++) {
            int x = itemX(), y = itemY(i);
            if (px >= x - 12 && px < x + Math.max(90, OsDraw.width(items()[i], false) + 10) && py >= y - 6 && py < y + 14) {
                menuAt = i;
                pick();
                return;
            }
        }
    }

    private void change(int d) {
        if (mode == Mode.MENU && menuAt == 0 && tale.done) chosen = Math.floorMod(chosen + d, RUNS);
        if (mode != Mode.SETTINGS) return;
        switch (menuAt) {
            case 0 -> tale.volume = Math.max(0, Math.min(1, Math.round(tale.volume * 10 + d) / 10F));
            case 1 -> tale.sense = Math.max(0.3F, Math.min(3, Math.round(tale.sense * 10 + d) / 10F));
            case 2 -> tale.jumps = !tale.jumps;
            case 3 -> tale.haunt = Math.floorMod(tale.haunt + d, 4);
            default -> {}
        }
        snd.master = tale.volume;
        tale.save();
    }

    private void pick() {
        snd.one("switch", 0.5F, 1);
        switch (mode) {
            case MENU -> {
                if (menuAt == 0) start(tale.done ? chosen : tale.run);
                else if (menuAt == 1) {
                    mode = Mode.SETTINGS;
                    menuAt = 0;
                } else if (tale.done || ++tries > 1) over = true;
                else {
                    burst = 0.3F;
                    snd.one("burst", 0.35F, 0.9F);
                }
            }
            case SETTINGS -> {
                if (menuAt == 0) {                                 // громкость и чувствительность щелчком идут по кругу
                    if (tale.volume >= 1) tale.volume = -0.1F;
                    change(1);
                } else if (menuAt == 1) {
                    if (tale.sense >= 2) tale.sense = 0.4F;
                    change(1);
                } else if (menuAt < 4) change(1);
                else {
                    mode = Mode.MENU;
                    menuAt = 1;
                }
            }
            case PAUSE -> {
                if (menuAt == 0) mode = Mode.PLAY;
                else toMenu();
            }
            default -> {}
        }
        held.clear();
    }

    private void toMenu() {
        mode = Mode.MENU;
        menuAt = 0;
        tries = 0;
        menuT = 0;
        chosen = Math.min(tale.run, RUNS - 1);
        snd.quiet(false);
        for (String s : new String[] {"radio", "static", "crt", "fridge", "whisper"}) snd.loop(s, 0);
        lines.clear();
        line = null;
    }

    // ================================================================== дом
    private void build() {
        // в комнатах створка ложится почти на стену, чтобы не перегораживать проход
        for (String n : new String[] {"d_kit", "d_bed"}) doors.put(n, new Door(house.part(n), -2.65F, true));
        doors.put("d_study", new Door(house.part("d_study"), 2.65F, true));
        doors.put("d_hide", new Door(house.part("d_hide"), -1.62F, true));
        doors.put("d_his", new Door(house.part("d_his"), 1.62F, true));
        doors.put("d_end", new Door(house.part("d_end"), -1.35F, false));
        doors.put("l_end", new Door(house.part("l_end"), -1.35F, false));
        doors.put("d_fridge", new Door(house.part("d_fridge"), -1.66F, false));
        near = new Lamp(scene.near);
        far = new Lamp(scene.far);
        kitchen = new Lamp(scene.kitchen);
        fridge = new Lamp(scene.fridge);
        study = new Lamp(scene.study);
        crt = new Lamp(scene.crt);
        bed = new Lamp(scene.bed);
        night = new Lamp(scene.night);
        l1 = new Lamp(scene.l1);
        l2 = new Lamp(scene.l2);
        l3 = new Lamp(scene.l3);
        lamps = new Lamp[] {near, far, kitchen, fridge, study, crt, bed, night, l1, l2, l3};
    }

    private static void color(float[] c, Lamp... all) {
        for (Lamp l : all) {
            l.r = c[0];
            l.g = c[1];
            l.b = c[2];
        }
    }

    private static void put(float on, Lamp... all) {
        for (Lamp l : all) l.want = on;
    }

    /** Дом как в первый вечер; дальше каждый запуск меняет в нём своё. */
    private void start(int n) {
        run = n;
        mode = Mode.PLAY;
        fade = 1;
        fadeTo = 0;
        fadeIn = 2.2F;
        ending = false;
        lock = false;
        view = 0;
        burst = 0;
        bob = stepAt = still = total = idle = 0;
        hint = null;
        lines.clear();
        line = null;
        aim = null;
        key = false;
        seenAt.clear();
        found = 0;
        stepsAt = 0;
        filmed = -1;
        x = 0;
        z = -0.75F;
        yaw = 0;
        pitch = -0.03F;
        for (House.Part p : house.parts) {
            p.on = p.group != House.SKIN;
            p.turn = 0;
            p.scale = 1;
        }
        house.part("key2").z = -4.2F;                             // на экране — ровно между игроком и тем, кто сзади
        house.part("chair2").x = -2.05F;
        house.show(false, "p1b", "p2b", "p3b", "handset_down", "steps", "endframe", "endblack", "d_end", "l_black", "key", "key2", "chain", "plate2");
        for (Door d : doors.values()) {
            d.at = d.want = 0;
            d.locked = d.jam = false;
        }
        for (Lamp l : lamps) l.want = l.now = l.flick = 0;
        color(WARM, near, far, kitchen, study, bed, night);
        color(ICE, fridge);
        color(TUBE, crt);
        color(COLD, l1, l2, l3);
        moon = 0.55F;
        scene.bright = 2.2F;
        scene.grain = 0.05F;
        set(scene.fog, 0, 0, 0, 0.02F);
        scene.screen = null;
        scene.screenGlow = 1;
        scene.man.on = scene.second.on = false;
        scene.man.light = scene.man.tilt = scene.man.nod = scene.man.walk = 0;
        scene.man.face = scene.man.window = false;
        scene.man.fade = scene.second.fade = 1;
        scene.second.sit = 0;
        spots.clear();
        spot("sw_kit", "light", -1.02F, 1.3F, -1.25F, 0.2F, () -> flip(kitchen));
        house.part("sw_kit").z = -1.25F;
        spot("sw_study", "light", 1.02F, 1.3F, -4.25F, 0.2F, () -> flip(study));
        spot("sw_hall", "light", 0.88F, 1.3F, -0.75F, 0.2F, () -> {
            flip(near);
            far.want = near.want;
        });
        spot("sw_bed", "light", -1.02F, 1.3F, -5.65F, 0.2F, () -> flip(bed));
        spot("phone", "phone", 0.72F, 0.9F, -1.6F, 0.28F, () -> say("busy", 2));
        spot("front", "door", 0.25F, 1.1F, -0.04F, 0.4F, () -> locked("front"));
        spot("bed", "bed", -3.0F, 0.6F, -6.7F, 0.75F, () -> say("not_yet", 2.5F));
        go(0);
        begin();
        for (Lamp l : lamps) l.now = l.want;
        for (Door d : doors.values()) d.part.turn = d.at * d.open;
    }

    private static void set(float[] a, float... v) {
        System.arraycopy(v, 0, a, 0, v.length);
    }

    private void spot(String id, String prompt, float sx, float sy, float sz, float r, Runnable act) {
        spots.removeIf(s -> s.id.equals(id));
        spots.add(new Spot(id, prompt, sx, sy, sz, r, act));
    }

    private void drop(String id) {
        spots.removeIf(s -> s.id.equals(id));
    }

    private void flip(Lamp l) {
        l.want = l.want > 0 ? 0 : 1;
        l.now = l.want;
        snd.one("switch", 0.8F, l.want > 0 ? 1 : 0.9F);
        idle = 0;
    }

    private void locked(String id) {
        snd.one("locked", 0.8F, 1);
        if (!"front".equals(id) || run != 0) say("locked", 1.8F);
        else say("r1.front", 3);
    }

    private Door door(String n) {
        return doors.get(n);
    }

    private void swing(String n, boolean open, String sound, float vol) {
        Door d = door(n);
        if ((d.want > 0) == open) return;
        d.want = open ? 1 : 0;
        if (sound != null) snd.one(sound, vol, 0.95F + rnd.nextFloat() * 0.1F);
    }

    private void slam(String n) {
        Door d = door(n);
        d.want = d.at = 0;
        snd.one("slam", 0.9F, 1);
        shake = 0.35F;
    }

    private float shake;

    // ================================================================== ход игры
    private void go(int s) {
        step = s;
        t = 0;
        idle = 0;
        done.clear();
    }

    /** Один раз за шаг, когда пройдёт столько секунд. */
    private boolean at(float sec) {
        return t >= sec && done.add("t" + sec);
    }

    private boolean once(String what) {
        return done.add(what);
    }

    private void say(String key, float hold) {
        lines.add(new Line(tr(key), hold, false));
    }

    /** Реплика голосом: своя или чужая. */
    private void voice(String key, String sound, float hold) {
        lines.clear();
        line = null;
        lines.add(new Line(tr(key), hold, true));
        if (sound != null) snd.one(sound, 0.8F, 1);
    }

    private void finish() {
        if (ending) return;
        ending = true;
        lock = true;
        fadeTo = 1;
        fadeIn = 1.6F;
    }

    private void update(float dt) {
        total += dt;
        t += dt;
        idle += dt;
        fade += Math.signum(fadeTo - fade) * Math.min(Math.abs(fadeTo - fade), dt / fadeIn);
        burst = Math.max(0, burst - dt);
        shake = Math.max(0, shake - dt);
        if (ending && fade >= 1 && t > 0) {
            if (run == RUNS - 1) {
                if (!tale.done && mc.getConnection() != null) PacketDistributor.sendToServer(new SignDisc(os.pos));
                tale.done = true;
                tale.run = RUNS;
            } else if (!tale.done && run >= tale.run) tale.run = run + 1;
            tale.played();
            tale.save();
            toMenu();
            return;
        }
        for (Door d : doors.values()) {
            float v = dt * (d == door("d_fridge") ? 2.6F : 1.5F);
            d.at += Math.signum(d.want - d.at) * Math.min(Math.abs(d.want - d.at), v);
            d.part.turn = d.at * d.at * (3 - 2 * d.at) * d.open + (d.jam ? (float) Math.sin(total * 70) * 0.012F : 0);
        }
        house.part("fridge_note").turn = door("d_fridge").part.turn;             // записка висит на дверце
        for (Lamp l : lamps) {
            l.now += (l.want - l.now) * Math.min(1, dt * 14);
            l.flick = Math.max(0, l.flick - dt);
            float k = l.now;
            if (l.flick > 0) k *= rnd.nextFloat() < 0.5F ? 0.08F : 0.8F;
            else if (l == crt) k *= 0.88F + 0.12F * rnd.nextFloat();
            set(l.out, l.r * k, l.g * k, l.b * k);
        }
        set(scene.moon, 0.085F * moon, 0.125F * moon, 0.215F * moon);
        if (!lock && view == 0 && !ending) move(dt);
        play();
        talk(dt);
        target();
        ambience();
        if (hint != null && idle > 38 && line == null && lines.isEmpty() && !lock) {
            say(hint, 4);
            idle = 12;
        }
    }

    // ---------------------------------------------------------------- ходьба
    private boolean down(int key, net.minecraft.client.KeyMapping own) {
        if (held.contains(key)) return true;
        for (int k : held) if (own.matches(k, 0)) return true;
        return false;
    }

    private void move(float dt) {
        float f = (down(GLFW.GLFW_KEY_W, mc.options.keyUp) ? 1 : 0) - (down(GLFW.GLFW_KEY_S, mc.options.keyDown) ? 1 : 0), s = (down(GLFW.GLFW_KEY_D, mc.options.keyRight) ? 1 : 0) - (down(GLFW.GLFW_KEY_A, mc.options.keyLeft) ? 1 : 0);
        if (held.contains(GLFW.GLFW_KEY_LEFT)) yaw += dt * 2;
        if (held.contains(GLFW.GLFW_KEY_RIGHT)) yaw -= dt * 2;
        if (held.contains(GLFW.GLFW_KEY_UP) && f == 0) f = 1;
        if (held.contains(GLFW.GLFW_KEY_DOWN) && f == 0) f = -1;
        if (f == 0 && s == 0) {
            still += dt;
            return;
        }
        float n = (float) Math.sqrt(f * f + s * s), v = (held.contains(GLFW.GLFW_KEY_LEFT_SHIFT) ? 2.5F : 1.65F) * dt / n;
        float sin = (float) Math.sin(yaw), cos = (float) Math.cos(yaw), dx = (-sin * f + cos * s) * v, dz = (-cos * f - sin * s) * v, x0 = x, z0 = z;
        if (free(x + dx, z)) x += dx;
        if (free(x, z + dz)) z += dz;
        float gone = (float) Math.hypot(x - x0, z - z0);
        if (gone < 1e-4F) return;
        still = 0;
        bob += gone;
        stepAt += gone;
        if (stepAt > 0.78F) {
            stepAt = 0;
            boolean soft = Math.abs(x) < 0.42F && z < -0.8F && z > -6.6F || Math.abs(x - 20) < 0.42F && z < -1.5F && z > -18.5F || room() == House.STUDY || room() == House.BEDROOM;
            snd.one(soft ? "rug" + (1 + rnd.nextInt(3)) : "step" + (1 + rnd.nextInt(4)), soft ? 0.5F : 0.42F, 0.94F + rnd.nextFloat() * 0.12F);
        }
    }

    private boolean hits(float px, float pz, float x0, float z0, float x1, float z1) {
        return px > x0 - BODY && px < x1 + BODY && pz > z0 - BODY && pz < z1 + BODY;
    }

    private boolean free(float px, float pz) {
        float[] w = house.walls;
        for (int i = 0; i < w.length; i += 4) if (hits(px, pz, w[i], w[i + 1], w[i + 2], w[i + 3])) return false;
        for (Map.Entry<String, Door> e : doors.entrySet()) {
            Door d = e.getValue();
            if (!d.part.on || e.getKey().equals("d_fridge")) continue;
            if (d.at > 0.5F && e.getKey().endsWith("_end")) continue;         // последние двери не мешают войти
            if (d.at > 0.12F && d.at < 0.95F) continue;                       // пока створка едет, она не толкается
            float ex = 2 * (d.mx() - d.part.x), ez = 2 * (d.mz() - d.part.z), x0 = d.part.x + Math.min(0, ex), x1 = d.part.x + Math.max(0, ex), z0 = d.part.z + Math.min(0, ez), z1 = d.part.z + Math.max(0, ez);
            // уже внутри створки (она закрылась на игроке) — не держим
            if (hits(px, pz, x0, z0, x1, z1) && !hits(x, z, x0, z0, x1, z1)) return false;
        }
        return true;
    }

    int room() {
        if (x > 10) return Math.abs(x - 20) < 0.97F ? House.LONG : House.CLOSET;
        if (Math.abs(x) < 0.97F) return House.HALL;
        return x > 0 ? House.STUDY : z > -4.57F ? House.KITCHEN : House.BEDROOM;
    }

    /** Смотрит ли игрок туда: не дальше dist и не больше angle (косинус) от середины экрана. */
    private boolean looks(float px, float py, float pz, float dist, float cos) {
        float dx = px - x, dy = py - EYES, dz = pz - z, d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d > dist) return false;
        float cp = (float) Math.cos(pitch);
        return (-Math.sin(yaw) * cp * dx + Math.sin(pitch) * dy - Math.cos(yaw) * cp * dz) / Math.max(0.01F, d) > cos;
    }

    /** Смотрит уже столько секунд подряд. */
    private boolean stares(String id, float px, float py, float pz, float dist, float cos, float sec) {
        if (!looks(px, py, pz, dist, cos)) {
            seenAt.remove(id);
            return false;
        }
        return total - seenAt.computeIfAbsent(id, k -> total) >= sec;
    }

    private final Map<String, Float> seenAt = new HashMap<>();

    private void target() {
        aim = null;
        if (lock || view != 0 || ending) return;
        float best = 0;
        for (Map.Entry<String, Door> e : doors.entrySet()) {
            Door d = e.getValue();
            String n = e.getKey();
            if (!d.part.on || n.equals("d_his") || n.equals("d_fridge") || n.equals("d_end") && d.want > 0) continue;
            float mx = d.mx(), mz = d.mz(), s = score(mx, 1.15F, mz, 0.55F);
            if (s > best) {
                best = s;
                aim = new Spot(n, d.want > 0 ? "close" : "open", mx, 1.15F, mz, 0.55F, () -> doorUsed(n, d));
            }
        }
        for (Spot s : spots) {
            float k = score(s.x, s.y, s.z, s.r);
            if (k > 0 && k + 0.05F > best) {
                best = k + 0.05F;
                aim = s;
            }
        }
    }

    private float score(float px, float py, float pz, float r) {
        float dx = px - x, dy = py - EYES, dz = pz - z, d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d > 1.95F) return 0;
        float cp = (float) Math.cos(pitch), dot = (float) (-Math.sin(yaw) * cp * dx + Math.sin(pitch) * dy - Math.cos(yaw) * cp * dz), off = (float) Math.sqrt(Math.max(0, d * d - dot * dot));
        return dot <= 0 || off > r ? 0 : 1 - off / r * 0.5F;
    }

    private void doorUsed(String n, Door d) {
        if (d.locked) {
            locked(n);
            return;
        }
        boolean open = d.want <= 0;
        swing(n, open, open ? "door_open" : "door_close", 0.75F);
        idle = 0;
    }

    private void use() {
        if (aim == null || lock || ending) return;
        Spot s = aim;
        s.act.run();
    }

    // ---------------------------------------------------------------- слова
    private void talk(float dt) {
        if (line == null) {
            line = lines.poll();
            lineT = 0;
            typed = 0;
            return;
        }
        lineT += dt;
        int n = Math.min(line.text.length(), (int) (lineT * 34));
        if (n > typed) {
            if (!line.voice && n % 3 == 0) snd.one("text", 0.45F, 0.9F + rnd.nextFloat() * 0.2F);
            typed = n;
        }
        if (lineT > line.text.length() / 34F + line.hold) line = null;
    }

    /** Фон: гул дома, радио, холодильник — по тому, где игрок. */
    private void ambience() {
        snd.loop("hum", 0.5F);
        snd.loop("wind", room() == House.HALL || room() == House.LONG ? 0.07F : 0.16F);
        float r = (float) Math.hypot(x + 4.0F, z + 4.0F);
        snd.loop("radio", radio ? Math.min(0.75F, 1.3F / (0.6F + r)) : 0);
        snd.loop("fridge", x < 5 && x > -6 ? 0.5F / (0.7F + (float) Math.hypot(x + 4.6F, z + 4.2F)) * (fridge.want > 0 ? 1.4F : 0.7F) : 0);
        snd.loop("crt", crt.want > 0 && x > 0 && x < 6 ? 0.55F / (0.6F + (float) Math.hypot(x - 3.1F, z + 6)) : 0);
        snd.loop("dark", dread);
        snd.loop("whisper", whisper);
        snd.loop("static", hiss);
        if (heart > 0 && total - beatAt > heart) {
            beatAt = total;
            snd.one("heart", Math.min(1, 0.95F / heart * 0.8F), 1);
        }
    }

    private boolean radio;
    private float dread, whisper, hiss, heart, beatAt;
    private boolean key;
    private float ringAt;

    /** Телефон звонит, пока не снимут трубку. */
    private void rings(String s) {
        if (total - ringAt < 3.1F) return;
        ringAt = total;
        snd.one(s, 0.9F / (0.8F + 0.25F * (float) Math.hypot(x - 0.7F, z + 1.6F)), 1);
    }

    // ================================================================== семь запусков
    /** Что в доме не так с самого начала. */
    private void begin() {
        radio = false;
        dread = whisper = hiss = heart = 0;
        ringAt = -9;
        switch (run) {
            case 0 -> {
                put(1, near, far, kitchen, study, night, crt);
                scene.screen = MENU;
                radio = true;
                open("d_kit");
                open("d_study");
                say("r1.start", 3);
                hint = "r1.h0";
            }
            case 1 -> {
                put(1, near, far);
                color(new float[] {1.7F, 1.35F, 0.85F}, near, far);
                moon = 0.7F;
                hint = "r2.h0";
                spot("phone", "phone", 0.72F, 0.9F, -1.6F, 0.28F, () -> {
                    lock = true;
                    house.show(false, "handset");
                    snd.one("pickup", 0.8F, 1);
                    go(1);
                });
            }
            case 2 -> {
                put(1, far);
                color(COLD, near, far);
                far.r = 1.2F;
                moon = 0.8F;
                dread = 0.35F;
                house.show(false, "p1a", "p2a", "p3a", "endpic", "handset", "coat", "plant");
                house.show(true, "p1b", "p2b", "p3b", "handset_down", "steps", "endframe", "endblack", "d_end");
                for (String d : new String[] {"d_kit", "d_study", "d_bed", "d_end"}) door(d).locked = true;
                drop("phone");
                drop("sw_hall");
                say("r3.start", 3);
                hint = "r3.h0";
            }
            case 3 -> {
                put(1, far, fridge);
                color(new float[] {0.75F, 0.62F, 0.42F}, far);
                moon = 0.9F;
                dread = 0.3F;
                open("d_kit");
                open("d_fridge");
                house.show(true, "key", "plate2");
                house.show(false, "coat");
                scene.man.x = -2.35F;
                scene.man.z = -5.15F;
                scene.man.yaw = 0;
                scene.man.tilt = 0.22F;
                scene.man.window = true;
                scene.man.skin = null;
                scene.man.on = true;
                drop("sw_kit");
                door("d_study").locked = door("d_bed").locked = true;
                spot("key", "take", -2.68F, 0.8F, -2.5F, 0.3F, () -> {
                    key = true;
                    house.show(false, "key");
                    drop("key");
                    snd.one("key", 0.9F, 1);
                    say("r4.two", 3);
                    go(2);
                });
                spot("front", "door", 0.25F, 1.1F, -0.04F, 0.4F, () -> {
                    if (!key) say("r4.nokey", 2.5F);
                    else if (step >= 5) go(6);
                    else say("r4.fridge", 2.5F);
                });
                say("r4.start", 3.5F);
                hint = "r4.h0";
            }
            case 4 -> {
                put(1, crt);
                moon = 0.75F;
                dread = 0.35F;
                open("d_study");
                door("d_kit").locked = door("d_bed").locked = true;
                for (String s : new String[] {"sw_kit", "sw_hall", "sw_study", "phone"}) drop(s);
                scene.screen = Scene.cameraPicture();
                say("r5.start", 3);
                hint = "r5.h0";
            }
            case 5 -> {
                put(1, near);
                color(COLD, near, far);
                moon = 0.75F;
                dread = 0.3F;
                house.show(false, "endpic", "plant", "p1a", "p2a", "p3a", "coat");
                house.show(true, "endframe", "endblack", "d_end", "p1b", "p2b", "p3b");
                for (String d : new String[] {"d_kit", "d_study", "d_bed", "d_end"}) door(d).locked = true;
                drop("sw_hall");
                spot("phone", "phone", 0.72F, 0.9F, -1.6F, 0.28F, () -> {
                    lock = true;
                    house.show(false, "handset");
                    snd.one("pickup", 0.8F, 1);
                    go(1);
                });
                say("r6.start", 3);
                hint = "r6.h0";
            }
            default -> {
                x = 20;
                z = -1;
                color(EMBER, l3);
                put(1, l3);
                moon = 0.45F;
                dread = 0.5F;
                spots.clear();
                door("d_hide").locked = door("l_end").locked = true;
                scene.man.x = 20;
                scene.man.z = -16.6F;
                scene.man.yaw = 0;
                scene.man.tilt = 0.32F;
                scene.man.on = true;
                self(scene.man);
                scene.man.face = false;
                hint = "r7.h0";
            }
        }
    }

    private void open(String n) {
        door(n).at = door(n).want = 1;
    }

    /** Скин игрока. */
    private void self(Scene.Man m) {
        if (mc.player == null) return;
        var s = mc.player.getSkin();
        m.skin = s.texture();
        m.slim = s.model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM;
    }

    private void play() {
        switch (run) {
            case 0 -> evening();
            case 1 -> call();
            case 2 -> differences();
            case 3 -> dinner();
            case 4 -> watched();
            case 5 -> mirror();
            default -> last();
        }
    }

    /** 1. Обычный вечер: погасить свет и лечь. */
    private void evening() {
        if (step == 0 && kitchen.want == 0 && study.want == 0) {
            radio = false;
            say("r1.hall", 3);
            hint = "r1.h1";
            go(1);
        } else if (step == 1 && near.want == 0) {
            moon = 1;
            dread = 0.25F;
            hint = "r1.h2";
            bedReady();
            go(2);
        } else if (step == 2 && (z < -3.2F && room() == House.HALL || t > 14)) {
            kitchen.want = kitchen.now = 1;                       // сам
            radio = true;
            open("d_kit");
            house.part("chair2").x = -1.55F;
            house.part("chair2").turn = 0.9F;
            snd.one("switch", 0.6F, 0.9F);
            say("r1.again", 3);
            go(3);
        } else if (step == 3 && room() == House.KITCHEN && once("chair")) {
            radio = false;
            say("r1.chair", 3);
        }
        if (step >= 1 && at(6)) snd.one("creak3", 0.35F, 1);
    }

    private void bedReady() {
        spot("bed", "bed", -3.0F, 0.6F, -6.7F, 0.75F, () -> {
            snd.one("bed", 0.8F, 1);
            if (run == 0) snd.one("line_steps", 0.35F, 0.8F);
            finish();
        });
    }

    /** 2. Звонок, глазок и ещё один звонок. */
    private void call() {
        switch (step) {
            case 0 -> {
                if (t > 1.2F) rings("ring");
                if (at(3)) say("r2.who", 3);
            }
            case 1 -> {
                if (at(0.7F)) snd.one("line_breath", 0.7F, 1);
                if (at(1.2F)) voice("r2.hello", "voice_allo", 1.2F);
                if (at(3.2F)) voice("r2.whois", "voice_who", 1.6F);
                if (at(6.4F)) voice("r2.dont", "voice_no", 2.2F);
                if (at(9.6F)) say("r2.imin", 2);
                if (t > 10.5F) hang(2);
            }
            case 2 -> {
                hint = "r2.h1";
                if (at(2.4F)) {
                    snd.one("knock", 0.7F, 1);
                    say("r2.knock", 2.5F);
                    spot("front", "peep", 0.25F, 1.2F, -0.04F, 0.4F, () -> {
                        view = 1;
                        go(3);
                    });
                }
                if (t > 14 && t % 14 < 0.02F) snd.one("knock", 0.6F, 1);
            }
            case 3 -> {
                Scene.Man m = scene.man;
                m.on = true;
                m.skin = null;
                m.x = 0;
                m.z = t < 5 ? -7.62F : -1.42F;                     // стоял спиной в конце — и сразу у самой двери
                m.tilt = t < 5 ? 0.12F : 0.42F;
                m.yaw = t < 5 ? (float) Math.PI : 0;
                if (at(1)) say("r2.eye", 3);
                if (at(4.4F)) snd.one("swell", 0.4F, 1.4F);
                if (at(5)) snd.one(tale.jumps ? "sting" : "creak1", tale.jumps ? 0.7F : 0.6F, 0.9F);
                if (t > 5.6F) {
                    burst = 0.5F;
                    snd.one("burst", 0.6F, 1);
                    m.on = false;
                    view = 0;
                    put(0, near, far);
                    near.now = far.now = 0;
                    moon = 1.05F;
                    dread = 0.4F;
                    drop("front");
                    house.show(true, "handset");
                    ringAt = total + 0.5F;
                    spot("phone", "phone", 0.72F, 0.9F, -1.6F, 0.28F, () -> {
                        lock = true;
                        house.show(false, "handset");
                        snd.one("pickup", 0.8F, 1);
                        go(5);
                    });
                    hint = "r2.h0";
                    go(4);
                }
            }
            case 4 -> rings("ring_low");
            case 5 -> {
                if (at(1.2F)) voice("r2.wrong", "voice_long", 3);
                if (at(5)) {
                    snd.one("door_open", 0.6F, 0.8F);
                    door("d_bed").want = 1;
                    night.want = 1;
                }
                if (t > 6) {
                    hang(6);
                    bedReady();
                    hint = "r2.h2";
                }
            }
            default -> {}
        }
    }

    private void hang(int next) {
        lock = false;
        house.show(true, "handset");
        snd.one("hangup", 0.7F, 1);
        drop("phone");
        go(next);
    }

    /** 3. Найти, что изменилось. */
    private static final String[] ODD = {"face", "phone", "steps", "coat", "door"};
    private int found;
    private float stepsAt;

    private void differences() {
        if (step == 0) {
            notice(0, stares("f1", -0.88F, 1.58F, -4.0F, 2.2F, 0.96F, 0.7F) || stares("f2", 0.88F, 1.58F, -3.1F, 2.2F, 0.96F, 0.7F) || stares("f3", 0.88F, 1.58F, -6.7F, 2.2F, 0.96F, 0.7F));
            notice(1, stares("ph", 0.62F, 0.6F, -1.4F, 2.2F, 0.94F, 0.7F));
            float down = pitch < -0.35F ? 1.5F / (float) Math.tan(-pitch) : 99, hx = x - (float) Math.sin(yaw) * down, hz = z - (float) Math.cos(yaw) * down;      // куда на полу он смотрит
            if (down > 4 || Math.abs(hx) > 0.45F || hz > -0.8F || hz < -7.2F) stepsAt = total;
            notice(2, total - stepsAt > 0.8F);
            notice(3, stares("co", -0.85F, 1.45F, -0.55F, 2.2F, 0.94F, 0.7F));
            notice(4, stares("dr", 0, 1.2F, -7.95F, 4.5F, 0.97F, 0.8F));
            if (Integer.bitCount(found) == ODD.length && line == null && lines.isEmpty()) {
                far.flick = 1.2F;
                near.want = 0;
                snd.one("flick", 0.7F, 1);
                snd.one("swell", 0.6F, 1);
                hint = "r3.h1";
                go(1);
            }
        } else if (step == 1) {
            if (at(1.6F)) {
                door("d_end").locked = false;
                swing("d_end", true, "door_open", 0.8F);
                snd.one("creak1", 0.6F, 0.8F);
                whisper = 0.35F;
            }
            if (door("d_end").at > 0.5F && z < -7.35F && Math.abs(x) < 0.5F) {
                snd.one("breath", 0.7F, 0.8F);
                finish();
            }
        }
    }

    private void notice(int i, boolean now) {
        if (!now || (found & 1 << i) != 0 || line != null || !lines.isEmpty()) return;
        found |= 1 << i;
        idle = 0;
        say("r3." + ODD[i], 2.4F);
        snd.one("swell", 0.28F, 1.3F + i * 0.05F);
        far.flick = 0.18F;
    }

    /** 4. Ужин на двоих. */
    private void dinner() {
        Scene.Man m = scene.man;
        switch (step) {
            case 0 -> {
                if (room() == House.KITCHEN) {
                    if (once("in")) hint = "r4.h1";
                    if (m.on && stares("man", m.x, 1.55F, -4.6F, 5, 0.93F, 0.9F)) {
                        say("r4.man", 2.2F);
                        snd.one("swell", 0.35F, 0.9F);
                        go(1);
                    }
                }
            }
            case 1 -> {
                if (!looks(m.x, 1.55F, -4.6F, 9, 0.80F) || t > 9) {
                    m.on = false;
                    if (once("tap")) snd.one("tap", 0.8F, 1);
                    if (t > 1.5F) go(0);
                    seenAt.clear();
                }
            }
            case 2 -> {
                m.on = false;
                hint = "r4.h2";
                if (once("fridge")) spot("fridge", "close", -4.55F, 1.1F, -3.8F, 0.6F, () -> {
                    swing("d_fridge", false, null, 0);
                    lines.clear();
                    line = null;
                    m.window = false;
                    drop("fridge");
                    turnFrom = yaw;
                    go(3);
                });
                if (at(3.6F)) say("r4.fridge", 2.5F);
            }
            case 3 -> {
                if (door("d_fridge").at < 0.05F && once("shut")) {
                    snd.one("fridge_close", 0.8F, 1);
                    fridge.want = fridge.now = 0;
                    far.want = far.now = 0;
                    dread = 0.55F;
                    heart = 0.95F;
                    moon = 0.6F;
                    t = 0;
                    turnFrom = yaw;
                }
                if (done.contains("shut") && (Math.abs(yaw - turnFrom) > 1.1F && t > 0.9F || t > 7)) {
                    float d = 1.25F;
                    for (; d > 0.6F; d -= 0.1F) if (free(x - (float) Math.sin(yaw) * d, z - (float) Math.cos(yaw) * d)) break;
                    if (!tale.jumps) {                                    // без резких испугов: просто стоит в дверях
                        m.x = -0.5F;
                        m.z = -1.9F;
                        m.yaw = -1.57F;
                    } else {
                        m.x = x - (float) Math.sin(yaw) * d;
                        m.z = z - (float) Math.cos(yaw) * d;
                        m.yaw = yaw;
                    }
                    m.tilt = 0.4F;
                    m.on = true;
                    lock = tale.jumps;
                    pitch = tale.jumps ? 0.06F : pitch;
                    color(ICE, kitchen);
                    kitchen.want = kitchen.now = tale.jumps ? 0.8F : 0.25F;
                    snd.one(tale.jumps ? "sting" : "creak3", tale.jumps ? 0.95F : 0.7F, 1);
                    shake = tale.jumps ? 0.5F : 0;
                    go(4);
                }
            }
            case 4 -> {
                if (t > (tale.jumps ? 0.42F : 1.2F) && once("gone")) {
                    m.on = false;
                    lock = false;
                    kitchen.want = kitchen.now = 0;
                    burst = 0.45F;
                    snd.one("burst", 0.6F, 0.9F);
                    moon = 1;
                }
                if (t > 2.2F) {
                    far.want = 0.7F;
                    say("r4.lock", 2.5F);
                    hint = "r4.h3";
                    go(5);
                }
            }
            case 5 -> {}
            case 6 -> {
                if (at(0)) {
                    snd.one("key", 0.8F, 0.9F);
                    snd.one("locked", 0.7F, 0.8F);
                    house.show(true, "chain");
                    drop("front");
                    heart = 0;
                    hint = null;
                    say("r4.shut", 2);
                }
                if (at(4)) snd.one("knock", 0.8F, 0.95F);
                if (at(7)) voice("r4.open", "voice_you", 2.6F);
                if (at(11)) {
                    far.flick = 0.5F;
                    snd.one("flick", 0.7F, 1);
                }
                if (at(11.6F)) {
                    far.want = far.now = 0;
                    whisper = 0.45F;
                    say("r4.side", 3);
                }
                if (t > 16.5F) finish();
            }
            default -> {}
        }
    }

    private float turnFrom;

    /** 5. Камера в углу. */
    private void watched() {
        Scene.Man m = scene.man;
        switch (step) {
            case 0 -> {
                if (x > 1.75F) {
                    slam("d_study");
                    door("d_study").locked = true;
                    say("r5.who", 2.5F);
                    hint = "r5.h1";
                    go(1);
                }
            }
            case 1 -> {
                if (stares("crt", 3.1F, 1.12F, -5.9F, 2.6F, 0.95F, 0.8F)) {
                    say("r5.me", 2.8F);
                    go(2);
                }
            }
            case 2 -> {
                if (at(4.5F)) {
                    say("r5.him", 3);
                    snd.one("swell", 0.4F, 0.8F);
                }
                hint = "r5.h2";
                if (t > 2 && once("key")) spot("key2", "feel", 2.0F, 0.1F, -4.2F, 0.5F, () -> {
                    snd.one("key", 0.9F, 1);
                    drop("key2");
                    burst = 0.5F;
                    snd.one("burst", 0.6F, 1);
                    scene.screen = NOISE;
                    hiss = 0.4F;
                    door("d_study").locked = false;
                    say("r5.key", 2.5F);
                    hint = "r5.h3";
                    key = true;
                    go(3);
                });
            }
            case 3 -> {
                if (at(6)) snd.one("breath", 0.6F, 0.85F);
                if (x < 0.8F) {
                    hiss = 0;
                    put(0, crt);
                    m.x = 0;
                    m.z = z < -4 ? -1.2F : -7.2F;
                    m.yaw = z < -4 ? (float) Math.PI : 0;
                    m.tilt = 0.28F;
                    m.skin = null;
                    m.on = true;
                    color(COLD, near, far);
                    put(1, z < -4 ? near : far);
                    hint = null;
                    snd.one("boom", 0.6F, 1);
                    go(4);
                }
            }
            case 4 -> {
                if (Math.hypot(m.x - x, m.z - z) < 2.6F || stares("m", m.x, 1.4F, m.z, 9, 0.92F, 1.1F) || t > 12) {
                    m.on = false;
                    put(0, near, far);
                    near.now = far.now = 0;
                    snd.one("slam", 0.9F, 1);
                    shake = 0.3F;
                    say("r5.first", 3);
                    go(5);
                }
            }
            default -> {
                if (t > 4.5F) finish();
            }
        }
    }

    /** 6. Он повторяет каждый шаг. */
    private void mirror() {
        Scene.Man m = scene.man;
        switch (step) {
            case 0 -> {}
            case 1 -> {
                if (at(0.8F)) snd.one("dial", 0.6F, 1);
                if (at(5.6F)) voice("r2.hello", "voice_allo", 1.2F);
                if (at(7.6F)) voice("r2.whois", "voice_who", 1.4F);
                if (at(10.2F)) voice("r6.dont", "voice_no", 2);
                if (at(13.6F)) say("r6.mine", 3);
                if (t > 15.5F) {
                    hang(2);
                    door("d_end").locked = false;
                    swing("d_end", true, "door_open", 0.8F);
                    hint = "r3.h1";
                }
            }
            case 2 -> {
                if (z < -7.35F && Math.abs(x) < 0.5F) {
                    fade = 1;
                    x = 20;
                    z = -1;
                    yaw = 0;
                    pitch = 0;
                    spots.clear();
                    put(0, near);
                    put(1, l1, l2, l3);
                    moon = 0.6F;
                    m.skin = null;
                    m.on = true;
                    hint = "r6.h1";
                    snd.one("slam", 0.7F, 0.9F);
                    go(3);
                }
            }
            case 3 -> {
                m.x = 40 - x;
                m.z = -20 - z;
                m.yaw = yaw;
                m.walk = bob;
                m.nod = -pitch * 0.7F;
                m.tilt = 0.2F;
                Door mine = door("d_hide"), his = door("d_his");
                his.want = mine.want;
                float d = (float) Math.hypot(m.x - x, m.z - z);
                heart = d < 9 ? 0.5F + d * 0.06F : 0;
                if (at(1.5F)) say("r6.there", 2.4F);
                if (z < -3.4F && once("same")) say("r6.same", 3);
                if (d < 1.5F) caught();
                else if (room() == House.CLOSET && x < 18.75F && mine.at < 0.05F && mine.want == 0) {
                    snd.one("slam", 0.6F, 0.9F);
                    his.locked = true;
                    his.at = his.want = 0;
                    m.on = false;
                    heart = 0;
                    say("r6.shut", 3);
                    hint = "r6.h2";
                    go(4);
                }
            }
            case 4 -> {
                Door his = door("d_his");
                boolean bang = t > 3 && (t - 3) % 4.2F < 1.5F;
                his.jam = bang;
                if (bang) {
                    if (once("k" + (int) ((t - 3) / 4.2F))) snd.one("knock", 0.95F / (1 + 0.16F * (float) Math.hypot(x - 20.9F, z + 15)), 1);
                }
                if (z < -14 && once("pass")) {
                    voice("r6.let", "voice_you", 2.4F);
                    l2.flick = 1;
                }
                if (z < -18.4F && room() == House.LONG) {
                    house.show(true, "l_black");
                    swing("l_end", true, "door_open", 0.8F);
                }
                if (z < -19.3F) finish();
            }
            default -> {}
        }
    }

    /** Дошёл до него: помехи — и снова начало коридора. */
    private void caught() {
        snd.one(tale.jumps ? "sting" : "boom", 0.7F, 1);
        snd.one("burst", 0.6F, 1);
        burst = 0.8F;
        shake = 0.4F;
        fade = 1;
        x = 20;
        z = -1;
        yaw = 0;
        heart = 0;
        door("d_hide").at = door("d_hide").want = 0;
        lines.clear();
        line = null;
        say("r6.no", 2.5F);
        go(3);
        done.add("t1.5");
    }

    /** 7. Он ждёт в конце. */
    private void last() {
        Scene.Man m = scene.man;
        float d = (float) Math.hypot(m.x - x, m.z - z);
        switch (step) {
            case 0 -> {
                heart = Math.max(0.55F, Math.min(1.5F, 0.4F + d * 0.07F));
                if (at(1.8F)) say("r7.waits", 2.6F);
                if (d < 9 && once("tall")) say("r7.tall", 3);
                float k = Math.max(0, Math.min(1, (4.4F - d) / 2.2F));
                m.light = k * k * 1.1F;
                m.tilt = 0.32F * (1 - k);
                l3.want = 1 + k * 0.4F;
                if (d < 2.0F) {
                    lock = true;
                    heart = 0;
                    hint = null;
                    go(1);
                }
            }
            case 1 -> {
                // взгляд сам поворачивается к нему
                float want = (float) Math.atan2(x - m.x, z - m.z), turn = (float) Math.IEEEremainder(want - yaw, 2 * Math.PI);
                yaw += turn * 0.06F;
                pitch += (0.02F - pitch) * 0.06F;
                if (at(1.2F)) voice("r7.came", "voice_you", 2.6F);
                if (at(5)) voice("r7.turn", "voice_long", 3);
                if (t > 9) {
                    burst = 0.7F;
                    snd.one("burst", 0.7F, 1);
                    m.on = false;
                    put(0, l3);
                    l3.now = 0;
                    put(1, crt);
                    scene.screen = MENU;
                    moon = 0.6F;
                    self(scene.second);
                    scene.second.on = true;
                    scene.second.face = true;
                    scene.second.light = 0.05F;
                    scene.second.x = 3.0F;
                    scene.second.z = -5.05F;
                    scene.second.yaw = (float) Math.PI;
                    scene.second.sit = 1;
                    view = 2;
                    dread = 0.6F;
                    go(2);
                }
            }
            case 2 -> {
                if (at(2)) say("r7.sit", 2.6F);
                if (at(6)) say("r7.back", 2.6F);
                if (t > 7) whisper = 0.3F;
                if (t > 11) {
                    snd.one("close", 0.8F, 1);
                    scene.screen = null;
                    put(0, crt);
                    crt.now = 0;
                    moon = 0;
                    dread = whisper = 0;
                    scene.second.on = false;
                    view = 3;
                    go(3);
                }
            }
            default -> {
                if (at(2)) say("r7.dont", 3.5F);
                if (t > 7.5F) {
                    fade = 1;
                    finish();
                }
            }
        }
    }

    // ================================================================== картинка
    /** 0 — глаза игрока, 1 — глазок, 2 — он смотрит на игрока, 3 — темно. */
    private int view;
    private float filmed;

    private void world(GuiGraphics g) {
        float sx = shake > 0 ? (rnd.nextFloat() - 0.5F) * 0.035F * shake : 0, sy = shake > 0 ? (rnd.nextFloat() - 0.5F) * 0.035F * shake : 0;
        if (run == 4 && step <= 2 && total - filmed > 0.12F && mode == Mode.PLAY) film();
        if (view == 3) OsDraw.rawFill(g, 0, 0, W, H, 0xFF000000);
        else if (view == 2) {
            float k = Math.min(1, t / 11), e = k * k * (3 - 2 * k), cx = 3.9F + (3.1F - 3.9F) * e, cz = -3.0F + (-4.2F + 3.0F) * e, cy = 1.72F - 0.12F * e + (float) Math.sin(t * 1.7F) * 0.012F;
            scene.draw(g, cx, cy, cz, (float) Math.atan2(cx - 3.08F, cz + 5.9F), -0.16F - 0.05F * e, 0, 52 - 8 * e, total);
        } else if (view == 1) {
            scene.draw(g, 0, 1.55F, -0.62F, 0, -0.02F, 0, 74, total);
            OsDraw.image(g, EYE, 0, 0, W, H);
        } else {
            float up = (float) Math.sin(bob * 4.05F) * 0.018F, side = (float) Math.cos(bob * 2.02F) * 0.008F;
            scene.draw(g, x + (float) Math.cos(yaw) * side, EYES + up + (float) Math.sin(total * 1.3F) * 0.004F, z - (float) Math.sin(yaw) * side, yaw + sx, pitch + sy, side * 0.35F, FOV, total);
        }
        if (burst > 0) noise(g, Math.min(0.9F, burst * 2));
        if (mode == Mode.PLAY) hud(g);
        if (fade > 0.003F && view != 3) OsDraw.rawFill(g, 0, 0, W, H, (int) (Math.min(1, fade) * 255) << 24);
        if (line != null && (fade < 0.6F || view == 3)) subtitle(g);
    }

    /** Кадр для монитора в кабинете: на нём видно то, чего в комнате нет. */
    private void film() {
        filmed = total;
        Scene.Man m = scene.man, me = scene.second;
        float back = Math.max(0.75F, 1.7F - (step == 2 ? t : 0) * 0.02F), bx = x + (float) Math.sin(yaw) * back, bz = z + (float) Math.cos(yaw) * back;
        m.x = Math.max(1.35F, Math.min(4.3F, bx));
        m.z = Math.max(-6.0F, Math.min(-3.0F, bz));
        m.yaw = yaw + (float) Math.PI;
        m.tilt = 0.3F;
        m.skin = null;
        m.on = step > 0;
        self(me);
        me.on = true;
        me.face = true;
        me.light = 0.10F;
        me.x = x;
        me.z = z;
        me.yaw = yaw + (float) Math.PI;
        me.walk = bob;
        house.show(true, "key2");
        ResourceLocation was = scene.screen;
        scene.screen = null;
        float r = scene.moon[0], b = scene.moon[1], c = scene.moon[2];
        set(scene.moon, 0.13F, 0.20F, 0.14F);                      // ночной режим: всё зеленоватое
        house.part("key2").scale = 3.2F;
        scene.film(4.5F, 2.22F, -3.0F, 1.0F, -0.50F, 78, total);
        house.part("key2").scale = 1;
        set(scene.moon, r, b, c);
        scene.screen = was;
        house.show(false, "key2");
        m.on = me.on = false;
    }

    private void hud(GuiGraphics g) {
        if (view != 0 || lock || ending) return;
        int cx = W / 2, cy = H / 2;
        OsDraw.rawFill(g, cx - 1, cy - 1, cx + 1, cy + 1, aim != null ? 0xFFECE8D6 : 0x70ECE8D6);
        if (aim != null) {
            String s = "E  " + tr("do." + aim.prompt);
            print(g, s, cx - OsDraw.width(s, false) / 2, cy + 12, 0xECE8D6);
        }
        if (run == 2 && step == 0) for (int i = 0; i < ODD.length; i++) {
            int px = cx - 22 + i * 10, on = Integer.bitCount(found) > i ? 0xFFECE8D6 : 0x50ECE8D6;
            OsDraw.rawFill(g, px, 12, px + 4, 16, on);
        }
        if (run == 0 && total < 9 && total > 1.5F) {
            String s = tr("hint.keys");
            print(g, s, cx - OsDraw.width(s, false) / 2, 14, 0x9AA0AE);
        }
    }

    private void subtitle(GuiGraphics g) {
        String all = line.text;
        List<String> rows = new ArrayList<>();
        StringBuilder b = new StringBuilder();
        for (String w : all.split(" ")) {
            if (b.length() > 0 && OsDraw.width(b + " " + w, false) > 380) {
                rows.add(b.toString());
                b.setLength(0);
            }
            if (b.length() > 0) b.append(' ');
            b.append(w);
        }
        rows.add(b.toString());
        int left = line.voice ? all.length() : typed, y = view == 3 ? H / 2 - 4 : H - 40 - (rows.size() - 1) * 6;
        for (String r : rows) {
            int n = Math.max(0, Math.min(r.length(), left));
            if (n > 0) print(g, r.substring(0, n), W / 2 - OsDraw.width(r, false) / 2, y, line.voice ? 0xF0C8B8 : 0xE6E2D4);
            left -= r.length() + 1;
            y += 12;
        }
    }

    private static void print(GuiGraphics g, String s, int x, int y, int rgb) {
        OsDraw.text(g, s, x + 1, y + 1, 0xE0000000, false, W);
        OsDraw.text(g, s, x, y, 0xFF000000 | rgb, false, W);
    }

    /** Помехи поверх кадра. */
    private void noise(GuiGraphics g, float k) {
        Static.draw(g, W, H, k, rnd);
    }
}

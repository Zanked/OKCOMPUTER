package com.retrotech.games.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.retrotech.api.OsProgram;
import com.retrotech.block.ComputerBlockEntity;
import com.retrotech.client.Profile;
import com.retrotech.client.SaveIo;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.client.os.OsScreen;
import com.retrotech.config.OsConfig;
import com.retrotech.games.RetroGames;
import com.retrotech.games.SaveScore;
import com.retrotech.games.Scores;
import com.retrotech.games.cakes.Game;
import com.retrotech.games.cakes.Host;
import com.retrotech.games.cakes.Model;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** «Фабрика тортов» как программа ParanoidOS: переводит ввод, звук, тексты и рекорды между игрой и Minecraft. */
final class CakeProgram implements OsProgram, Host {
    private static final int[] KEYS = {GLFW.GLFW_KEY_Q, GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_E, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_C};
    private static final int[] PAD = {GLFW.GLFW_KEY_KP_7, GLFW.GLFW_KEY_KP_8, GLFW.GLFW_KEY_KP_9, GLFW.GLFW_KEY_KP_4, GLFW.GLFW_KEY_KP_5, GLFW.GLFW_KEY_KP_6, GLFW.GLFW_KEY_KP_1, GLFW.GLFW_KEY_KP_2, GLFW.GLFW_KEY_KP_3};

    private final Minecraft mc = Minecraft.getInstance();
    private final OsScreen os;
    private final GlStage stage;
    private final Game game;
    private final JsonObject prefs;
    private final Path prefsFile;
    private final Set<Integer> held = new HashSet<>();
    private long last = System.nanoTime(), vanillaMusicAt;
    private LoopSound music;
    private Track playing;
    private Scores shown = Scores.EMPTY;
    private List<Score> list = List.of();

    CakeProgram(OsScreen os) {
        this.os = os;
        prefsFile = Profile.file("games.json");
        prefs = load(prefsFile);
        Model model;
        try (InputStream in = mc.getResourceManager().open(RetroGames.id("cakes/cakes.bin"))) {
            model = Model.read(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        stage = new GlStage(model);
        game = new Game(model, this, System.nanoTime());
    }

    private static JsonObject load(Path f) {
        try {
            if (Files.exists(f)) return JsonParser.parseString(Files.readString(f)).getAsJsonObject();
        } catch (Exception ignored) {
            // файл испорчен — начнём с настроек по умолчанию
        }
        return new JsonObject();
    }

    // ------------------------------------------------------------------ программа ОС
    @Override
    public void render(GuiGraphics g, double mx, double my) {
        long now = System.nanoTime();
        float dt = Math.min(0.25F, (now - last) / 1e9F);
        last = now;
        if (!mc.isWindowActive()) game.pause();
        stage.target(g);
        try {
            game.frame(stage, mx, my, dt);
        } catch (RuntimeException e) {
            stage.abort();
            throw e;
        }
    }

    @Override
    public void press(double x, double y, int button) {
        if (button == 0) game.click(x, y);
    }

    @Override
    public boolean key(int key, int mods) {
        if (!held.add(key)) return true;                         // автоповтор зажатой клавиши игре не нужен
        for (int i = 0; i < 9; i++)
            if (key == KEYS[i] || key == PAD[i] || key == GLFW.GLFW_KEY_1 + i) {
                game.key(i);
                return true;
            }
        switch (key) {
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_LEFT -> game.step(-1);
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_TAB -> game.step(1);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> game.enter();
            case GLFW.GLFW_KEY_P -> game.pauseKey();
            case GLFW.GLFW_KEY_M -> game.music();
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public void keyUp(int key) {
        held.remove(key);
    }

    @Override
    public boolean escape() {
        return game.escape();
    }

    @Override
    public boolean ownCursor() {
        return true;
    }

    @Override
    public boolean finished() {
        return game.finished();
    }

    @Override
    public void stop() {
        game.leave();
        if (music != null) music.leave();
        music = null;
        stage.close();
    }

    // ------------------------------------------------------------------ что нужно игре
    @Override
    public String tr(String key, Object... args) {
        return I18n.get("retrotech_games.cakes." + key, args);
    }

    @Override
    public boolean russian() {
        return GamesArt.russian();
    }

    private static float loudness() {
        return Math.min(1.25F, OsConfig.VOLUME.get() / 80F);
    }

    @Override
    public void sound(Snd s, float volume, float pitch) {
        if (!flag("sound", true)) return;
        float v = volume * loudness();
        if (v > 0.01F) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(RetroGames.id("cakes." + s.name().toLowerCase(Locale.ROOT))), pitch, v));
    }

    @Override
    public void music(Track t) {
        if (MusicPlayer.playing()) t = null;                     // играет плеер ОС или телефона — не перебиваем
        if (t != playing) {
            if (music != null) music.leave();
            music = null;
            playing = t;
            if (t != null) {
                music = new LoopSound("cakes.music_" + t.name().toLowerCase(Locale.ROOT));
                mc.getSoundManager().play(music);
            }
        }
        if (music != null) {
            music.want(0.55F * loudness());
            if (last - vanillaMusicAt > 2_000_000_000L) {        // фоновая музыка Minecraft поверх игры ни к чему
                vanillaMusicAt = last;
                mc.getMusicManager().stopPlaying();
            }
        }
    }

    private ItemStack disc() {
        return mc.level != null && mc.level.getBlockEntity(os.pos) instanceof ComputerBlockEntity be ? be.disc() : ItemStack.EMPTY;
    }

    @Override
    public List<Score> records() {
        Scores s = Scores.of(disc());
        if (s != shown) {
            shown = s;
            list = s.top().stream().map(e -> new Score(e.name(), e.coins(), e.shift())).toList();
        }
        return list;
    }

    @Override
    public void submit(int coins, int shift) {
        if (mc.getConnection() != null) PacketDistributor.sendToServer(new SaveScore(os.pos, coins, shift));      // вышли из мира — записывать уже некуда
    }

    @Override
    public String player() {
        return mc.getUser().getName();
    }

    @Override
    public boolean flag(String name, boolean def) {
        return prefs.has(name) ? prefs.get(name).getAsBoolean() : def;
    }

    @Override
    public void flag(String name, boolean def, boolean value) {
        prefs.addProperty(name, value);
        SaveIo.write(prefsFile, prefs.toString());
    }
}

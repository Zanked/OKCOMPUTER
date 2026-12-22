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
import com.retrotech.games.BombersNet;
import com.retrotech.games.RaceNet;
import com.retrotech.games.RetroGames;
import com.retrotech.games.SaveScore;
import com.retrotech.games.Scores;
import com.retrotech.games.engine.Host;
import com.retrotech.games.engine.Model;
import com.retrotech.games.engine.Shell;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Игра с диска как программа ParanoidOS: переводит ввод, звук, тексты и рекорды между игрой и Minecraft. */
final class GameProgram implements OsProgram, Host {
    /** Как собрать игру из её деталей. */
    interface Maker {
        Shell make(Model model, Host host, long seed);
    }


    private final Minecraft mc = Minecraft.getInstance();
    private final OsScreen os;
    private final GlStage stage;
    private final String id;
    private final Shell game;
    private final JsonObject prefs;
    private final Path prefsFile;
    private final Set<Integer> held = new HashSet<>();
    private long last = System.nanoTime(), vanillaMusicAt;
    private LoopSound music, motor;
    private Track playing;
    /** Картинки местности, прочитанные заранее; самая давняя — первая. */
    private final Map<String, CompletableFuture<Void>> sheets = new LinkedHashMap<>(4, 0.75F, true);
    private static final int SHEETS = 2;
    private final Map<String, byte[]> notes = new HashMap<>();
    private Scores shown = Scores.EMPTY;
    private List<Score> list = List.of();

    GameProgram(OsScreen os, String id, Maker maker) {
        this.os = os;
        this.id = id;
        prefsFile = Profile.file("games.json");
        prefs = load(prefsFile);
        Model model;
        try (InputStream in = mc.getResourceManager().open(RetroGames.id(id + "/" + id + ".bin"))) {
            model = Model.read(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        mail(true);
        stage = new GlStage(model, RetroGames.id("textures/" + id + "/scene.png"));
        game = maker.make(model, this, System.nanoTime());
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
        if (!mc.isWindowActive()) game.idle();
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
        if (held.add(key)) game.keyDown(key);                    // автоповтор зажатой клавиши игре не нужен
        return true;
    }

    @Override
    public void keyUp(int key) {
        held.remove(key);
        game.keyUp(key);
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
        mail(false);
        if (music != null) music.leave();
        if (motor != null) motor.leave();
        music = motor = null;
        stage.close();
        sheets.forEach((s, f) -> f.thenRunAsync(() -> mc.getTextureManager().release(sheet(s)), mc));     // какая ещё читается — уберём, как дочитает
        sheets.clear();
    }

    /** Игра с друзьями: пока она открыта, письма от сервера складываются в ящик. */
    private void mail(boolean on) {
        if (id.equals(RetroGames.BOMBERS)) BombersNet.open(on);
        if (id.equals(RetroGames.RACE)) RaceNet.open(on);
    }

    // ------------------------------------------------------------------ что нужно игре
    @Override
    public InputStream open(String path) throws IOException {
        return mc.getResourceManager().open(RetroGames.id(path));
    }

    private static ResourceLocation sheet(String name) {
        return RetroGames.id("textures/" + name + ".png");
    }

    /** Картинка читается в стороне, в кадре остаётся только отдать её видеокарте. Давно не нужные — убираем. */
    @Override
    public void prepare(String sheet) {
        if (sheets.get(sheet) != null) return;
        sheets.put(sheet, mc.getTextureManager().preload(sheet(sheet), Util.backgroundExecutor()));
        for (var it = sheets.entrySet().iterator(); sheets.size() > SHEETS && it.hasNext(); ) {
            var e = it.next();
            if (e.getKey().equals(sheet) || !e.getValue().isDone()) continue;
            mc.getTextureManager().release(sheet(e.getKey()));
            it.remove();
        }
    }

    @Override
    public boolean prepared(String sheet) {
        CompletableFuture<Void> f = sheets.get(sheet);
        if (f == null) prepare(sheet);
        return f != null && f.isDone();
    }

    private Path noteFile(String name) {
        return Profile.file("games_" + id + "_" + name + ".txt");
    }

    @Override
    public byte[] note(String name) {
        byte[] b = notes.get(name);
        if (b != null) return b;
        try {
            Path f = noteFile(name);
            if (Files.exists(f)) notes.put(name, b = Base64.getDecoder().decode(Files.readString(f).trim()));
        } catch (Exception ignored) {
            // записка испорчена — как будто её нет
        }
        return b;
    }

    @Override
    public void note(String name, byte[] data) {
        notes.put(name, data);
        SaveIo.write(noteFile(name), Base64.getEncoder().encodeToString(data));
    }

    @Override
    public String tr(String key, Object... args) {
        String own = "retrotech_games." + id + "." + key;        // сперва своё, потом общее для всех игр
        return I18n.get(I18n.exists(own) ? own : "retrotech_games.ui." + key, args);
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
        if (v > 0.01F) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(RetroGames.id("sfx." + s.name().toLowerCase(Locale.ROOT))), pitch, v));
    }

    @Override
    public void music(Track t) {
        if (MusicPlayer.playing()) t = null;                     // играет плеер ОС или телефона — не перебиваем
        if (t != playing) {
            if (music != null) music.leave();
            music = null;
            playing = t;
            if (t != null) {
                music = new LoopSound(id + ".music_" + t.name().toLowerCase(Locale.ROOT), SoundSource.RECORDS);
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

    @Override
    public void motor(float volume, float pitch) {
        if (!flag("sound", true)) volume = 0;
        if (motor == null) {
            if (volume <= 0) return;
            motor = new LoopSound(id + ".motor", SoundSource.MASTER);
            mc.getSoundManager().play(motor);
        }
        motor.want(volume * loudness());
        motor.tone(pitch);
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
    public boolean online() {
        return (id.equals(RetroGames.BOMBERS) || id.equals(RetroGames.RACE)) && mc.getConnection() != null;
    }

    @Override
    public void send(byte[] msg) {
        if (online()) PacketDistributor.sendToServer(id.equals(RetroGames.RACE) ? new RaceNet.Up(os.pos, msg) : new BombersNet.Up(os.pos, msg));
    }

    @Override
    public byte[] receive() {
        return id.equals(RetroGames.BOMBERS) ? BombersNet.poll() : id.equals(RetroGames.RACE) ? RaceNet.poll() : null;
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

    @Override
    public int number(String name, int def) {
        String key = id + "." + name;
        try {
            return prefs.has(key) ? prefs.get(key).getAsInt() : def;
        } catch (RuntimeException e) {                           // в файле не число — как будто пусто
            return def;
        }
    }

    @Override
    public void number(String name, int def, int value) {
        if (number(name, def) == value) return;
        prefs.addProperty(id + "." + name, value);
        SaveIo.write(prefsFile, prefs.toString());
    }
}

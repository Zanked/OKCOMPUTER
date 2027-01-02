package com.retrotech.shots;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.retrotech.block.ComputerBlock;
import com.retrotech.block.ComputerBlockEntity;
import com.retrotech.client.os.MonitorView;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.config.OsConfig;
import com.retrotech.games.RetroGames;
import com.retrotech.games.Scores;
import com.retrotech.registry.ModBlocks;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.slf4j.Logger;

/** Проверка в настоящей игре: создаёт мир, садится за компьютер, играет во все игры с дисков и сохраняет снимки экрана. */
@Mod(value = "retrotech_shots", dist = Dist.CLIENT)
public class ShotsMod {
    private static final Logger LOG = LogUtils.getLogger();

    private record Step(String name, BooleanSupplier when, double max, Runnable run) {}

    /** Проверка «с друзьями»: два клиента на одном сервере; 1 — хозяин комнаты, 2 — гость, 0 — обычный сценарий. */
    private static final int FRIEND = Integer.getInteger("shots.friend", 0);

    private final Minecraft mc = Minecraft.getInstance();
    private final Deque<Step> steps = new ArrayDeque<>();
    private long stepAt = System.nanoTime();
    private boolean failed, started;
    private int shots;
    private BlockPos pos = BlockPos.ZERO, box = BlockPos.ZERO;
    /** Бот: раз в сколько секунд нажимать и верно ли. */
    private double react;
    private long pressedAt;
    private boolean honest = true;

    public ShotsMod(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener(this::frame);
        if (FRIEND > 0) friend();
        else script();
    }

    // ------------------------------------------------------------------ сценарий
    private void script() {
        String lang = System.getProperty("shots.lang", "ru_ru");
        until("title screen", () -> mc.screen instanceof TitleScreen && mc.getOverlay() == null, 300, this::world);
        until("world", () -> mc.level != null && mc.player != null && mc.screen == null && mc.getSingleplayerServer() != null, 300, this::build);
        wait(4, () -> shot("world"));
        String only = System.getenv("SHOTS_ONLY");
        if ("race".equals(only)) {                                    // короткая проверка: только «Кото-ралли» и магазин
            rally();
            step("open again", this::use);
            until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
            until("card or desktop", () -> !(boolean) quiet(os(), "busy"), 20, () -> {});
            wait(2, () -> key(GLFW.GLFW_KEY_ENTER));                   // из карточки диска Esc закрыл бы весь компьютер — выходим через игру
            until("title", () -> "TITLE".equals(screen()), 20, () -> {});
            wait(1, () -> key(GLFW.GLFW_KEY_ESCAPE));
            wait(1, () -> os().openId("games"));
            wait(1.0, () -> shot("shop"));
            step("choose", () -> window(74 + 312 - 12 - 11 + 2, 24 + 128 - 13 + 2));
            wait(0.8, () -> shot("shop_last"));
            step("other card", () -> window(74 + 50, 24 + 128 + 40));
            wait(0.8, () -> shot("shop_card"));
            wait(0.2, () -> window(30, 77));
            wait(0.8, () -> shot("shop_catalog"));
            finish();
            return;
        }
        if ("windows".equals(only)) {                                 // короткая проверка: окна раскрываются, новый мир, замок, заметки
            windows();
            finish();
            return;
        }
        if ("dollars".equals(only)) {                                 // короткая проверка: цены, магазин, банк и чаевые в долларах (с модом «Деньги») и без него
            dollars();
            finish();
            return;
        }
        if ("delivery".equals(only)) {                                // короткая проверка: магазин, экспресс и котик-курьер со всех сторон
            delivery();
            finish();
            return;
        }
        if ("taxi".equals(only)) {                                    // короткая проверка: приложение «Такси» вместе с модом «Транспорт»
            taxi();
            finish();
            return;
        }
        if ("cars".equals(only)) {                                    // короткая проверка: «Автосалон» вместе с модом «Гараж»
            salon();
            finish();
            return;
        }
        if ("horror".equals(only)) {                                  // короткая проверка: хоррор-аддон — игра от начала до конца и всё, что вокруг неё
            horror();
            finish();
            return;
        }
        if ("texts".equals(only)) {                                   // короткая проверка: стол, значок диска, уведомления, подписи
            tidy();
            finish();
            return;
        }
        if ("fixes".equals(only)) {                                   // короткая проверка: музыка, обложки, листание фото, календарь, все окна маленькими
            fixes();
            finish();
            return;
        }
        if ("account".equals(only)) {                                 // короткая проверка: аккаунт в мире, вход, плейлисты, колонка
            accounts();
            finish();
            return;
        }
        if ("places".equals(only)) {                                  // короткая проверка: музыкальные места
            places();
            finish();
            return;
        }
        if ("scroll".equals(only)) {                                  // короткая проверка: плавная прокрутка списков
            scrolls();
            finish();
            return;
        }
        if ("icons".equals(only)) {                                   // короткая проверка: значки и диски
            icons();
            finish();
            return;
        }
        if ("english".equals(only)) {                                 // короткая проверка: «Котоглиш»
            english();
            finish();
            return;
        }
        if ("phones".equals(only)) {                                  // короткая проверка: сам телефон — в руке, у лица, на земле, в рамке
            phones();
            finish();
            return;
        }
        if ("tech".equals(only)) {                                    // короткая проверка: компьютеры, телефоны и фотоаппараты со всех сторон
            tech();
            phones();
            finish();
            return;
        }
        if ("jigsaw".equals(only)) {                                  // короткая проверка: «Пазлы» и картины на стене
            jigsaw();
            finish();
            return;
        }
        if ("koty".equals(only)) {                                    // короткая проверка: три простые игры, «Башня», «Мурбол» и магазин
            casual();
            tower();
            pinball();
            step("open again", this::use);
            until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
            until("card or desktop", () -> !(boolean) quiet(os(), "busy"), 20, () -> {});
            for (int i = 0; i < 3; i++) wait(2, () -> {
                if (game() == null) key(GLFW.GLFW_KEY_ENTER);
            });
            until("title", () -> "TITLE".equals(screen()), 20, () -> {});
            wait(1, () -> key(GLFW.GLFW_KEY_ESCAPE));
            wait(1, () -> os().openId("games"));
            wait(1.0, () -> shot("shop"));
            step("tower in the shop", () -> window(74 + 312 - 12 - 22 + 2, 24 + 128 - 13 + 2));
            wait(0.8, () -> shot("shop_tower"));
            wait(0.2, () -> window(30, 77));
            wait(0.8, () -> shot("shop_catalog"));
            for (int i = 0; i < 6; i++) wait(0.1, () -> quiet(app("games"), "scroll", 200, 150, -1.0));
            wait(0.6, () -> shot("shop_catalog2"));
            finish();
            return;
        }
        puzzles();
        if ("puzzles".equals(only)) {                                 // короткая проверка: только «Сапёр» и «Судоку»
            finish();
            return;
        }
        server("disc in hand", (lv, p) -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RetroGames.DISC_CAKES.get())));
        wait(1.5, () -> shot("hand"));
        step("insert", this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        wait(0.8, () -> shot("boot"));
        wait(5, () -> shot("lock"));
        step("unlock", () -> key(GLFW.GLFW_KEY_ENTER));
        wait(2, () -> shot("card"));
        step("play", () -> key(GLFW.GLFW_KEY_ENTER));
        until("game", () -> game() != null, 10, () -> {});
        wait(1.2, () -> shot("game_title1"));
        wait(4, () -> shot("game_title2"));
        step("mouse", () -> mouse(240, 248));
        wait(0.3, () -> shot("game_title_hover"));
        step("start", () -> click(240, 248));
        wait(0.35, () -> shot("game_wipe"));
        wait(1.9, () -> shot("game_intro"));
        until("first shift", () -> "RUN".equals(screen()), 20, () -> {});
        wait(1.6, () -> shot("game_play1"));
        step("mouse press", () -> {                                  // первый выбор — мышью, прямо по клавише пульта
            int k = need();
            click(110 + k / 3 * 97 + k % 3 * 31 + 14, 290);
        });
        wait(0.22, () -> shot("game_press"));
        step("bot on", () -> react = 0.5);
        until("shift done", () -> "SUMMARY".equals(screen()), 90, () -> react = 0);
        wait(2.6, () -> shot("game_summary"));
        step("next", () -> key(GLFW.GLFW_KEY_ENTER));
        until("second shift", () -> "RUN".equals(screen()), 20, () -> react = 0.4);
        wait(7, () -> shot("game_play2"));
        until("shift 2 done", () -> "SUMMARY".equals(screen()), 120, () -> react = 0);
        step("next", () -> key(GLFW.GLFW_KEY_ENTER));
        until("third shift", () -> "RUN".equals(screen()), 20, () -> react = 0.35);
        wait(6, () -> react = 0);
        wait(1.4, () -> shot("game_play3"));
        step("speed", () -> speed("game"));
        until("measured", () -> measured, 60, () -> {});
        step("escape", () -> key(GLFW.GLFW_KEY_ESCAPE));
        wait(0.5, () -> shot("game_pause"));
        step("resume", () -> key(GLFW.GLFW_KEY_ESCAPE));
        step("errors", () -> {
            honest = false;
            react = 0.5;
        });
        wait(1.2, () -> shot("game_wrong"));
        until("lost", () -> "OVER".equals(screen()), 90, () -> react = 0);
        wait(1.5, () -> shot("game_over"));
        step("check scores", () -> LOG.info("SHOTS scores on the disc: {}", mc.level.getBlockEntity(pos) instanceof ComputerBlockEntity be ? Scores.of(be.disc()) : "no computer"));
        step("menu", () -> key(GLFW.GLFW_KEY_ESCAPE));
        wait(3, () -> {});
        step("quit", () -> key(GLFW.GLFW_KEY_ESCAPE));
        wait(1.5, () -> shot("desktop"));
        step("disc icon", () -> click(446, 44));                      // второй запуск: по значку на столе, рекорд уже на диске
        wait(0.8, () -> shot("card_record"));
        for (int i = 0; i < 4; i++) {
            step("launch again", () -> {
                long t = System.nanoTime();
                key(GLFW.GLFW_KEY_ENTER);
                LOG.info("SHOTS launch took {} ms", String.format("%.1f", (System.nanoTime() - t) / 1e6));
            });
            until("game again", () -> "TITLE".equals(screen()), 5, () -> {});
            wait(0.7, i < 3 ? () -> key(GLFW.GLFW_KEY_ESCAPE) : () -> shot("game_title_record"));
            if (i < 3) wait(0.5, () -> click(446, 44));
            if (i < 3) wait(0.5, () -> {});
        }
        step("records", () -> click(126, 277));
        wait(0.8, () -> shot("game_records"));
        step("back", () -> key(GLFW.GLFW_KEY_ESCAPE));
        wait(0.4, () -> click(354, 277));                             // «Выход» мышью
        until("closed by the button", () -> game() == null, 5, () -> {});
        wait(0.6, () -> {});
        step("speed", () -> speed("desktop"));
        until("measured", () -> measured, 60, () -> {});
        step("shop", () -> os().openId("games"));
        wait(1.0, () -> shot("shop"));
        wait(6.6, () -> shot("shop_turn"));
        step("choose", () -> window(74 + 312 - 12 - 11 + 2, 24 + 128 - 13 + 2));       // точка последней игры на витрине
        wait(0.5, () -> shot("shop_last"));
        step("buy", () -> window(180, 118));
        wait(0.6, () -> shot("shop_added"));
        wait(0.2, () -> window(30, 77));
        wait(0.8, () -> shot("shop_catalog"));
        wait(0.2, () -> window(30, 104));
        wait(0.8, () -> shot("shop_cart"));
        step("checkout", () -> window(74 + 312 - 50, 24 + 142 - 12));
        wait(2, () -> shot("shop_order"));
        step("leave computer", () -> mc.setScreen(null));
        wait(1.5, () -> shot("drive"));
        server("eject", (lv, p) -> ComputerBlock.ejectDisc(lv, pos, p));
        server("open field", (lv, p) -> {
            p.getInventory().clearContent();
            p.teleportTo(lv, pos.getX() + 0.5, pos.getY() - 1, pos.getZ() - 9.5, 180, 8);
        });
        until("courier", () -> cat() != null, 90, () -> {});
        until("courier is close", () -> look() < 7, 60, () -> shot("courier_ride"));
        until("courier holds the parcel", () -> look() < 6 && holding(), 60, () -> {});
        wait(1.2, () -> shot("courier_hold"));
        step("take", () -> mc.gameMode.interact(mc.player, cat(), InteractionHand.MAIN_HAND));
        wait(1, () -> shot("parcel_hand"));
        step("put down", () -> {
            BlockPos floor = mc.player.blockPosition().relative(mc.player.getDirection(), 2).below();
            box = floor.above();
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false));
            mc.player.setXRot(35);
        });
        wait(1, () -> shot("parcel_block"));
        step("open", () -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(box), Direction.UP, box, false)));
        wait(0.7, () -> shot("parcel_open"));
        wait(3, () -> {
            LOG.info("SHOTS inventory after the parcel: {}", mc.player.getInventory().items.stream().filter(i -> !i.isEmpty()).toList());
            shot("parcel_done");
        });
        step("creative tab", () -> {
            var tab = com.retrotech.registry.ModTabs.MAIN.get();
            var s = new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), true);
            mc.setScreen(s);
            try {
                call(s, "selectTab", tab);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        wait(1, () -> shot("creative"));
        step("back to the computer", () -> mc.setScreen(null));
        server("sit down", (lv, p) -> p.teleportTo(lv, pos.getX() + 0.5, pos.getY() - 1, pos.getZ() - 1.8, 0, 4));
        casual();
        tower();
        pinball();
        rally();
        bombers();
        courier();
        lids();
        granny();
        if (net.neoforged.fml.ModList.get().isLoaded("city_coins")) money();
        finish();
        LOG.info("SHOTS script: {} steps, language {}", steps.size(), lang);
    }

    private void finish() {
        step("done", () -> {
            LOG.info("SHOTS finished: {} shots", shots);
            mc.stop();
        });
    }

    // ------------------------------------------------------------------ другие диски
    /** Сменить диск и дойти до заставки новой игры. */
    private void disc(String id, java.util.function.Supplier<? extends net.minecraft.world.item.Item> item) {
        wait(0.5, () -> {});
        server("eject", (lv, p) -> {
            ComputerBlock.ejectDisc(lv, pos, p);
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item.get()));
        });
        wait(1.2, () -> shot(id + "_hand"));
        step("insert " + id, this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        until("card or desktop", () -> !(boolean) quiet(os(), "busy"), 20, () -> {});
        wait(1.5, () -> key(GLFW.GLFW_KEY_ENTER));
        wait(1.2, () -> shot(id + "_card"));
        step("start " + id, () -> {
            jerks();
            long t = System.nanoTime();
            if (game() == null) key(GLFW.GLFW_KEY_ENTER);
            LOG.info("SHOTS launch {} took {} ms", id, String.format("%.1f", (System.nanoTime() - t) / 1e6));
        });
        until("title", () -> "TITLE".equals(screen()), 10, () -> {});
        wait(3, () -> shot(id + "_title"));
        step("jerks", () -> jerks("start " + id));
        step("play", () -> click(240, 248));
        if (id.equals("courier")) {                                  // у курьера сперва выбор заезда и гараж
            wait(0.8, () -> shot("courier_select"));
            step("garage", () -> click(170, 288));
            wait(0.8, () -> shot("courier_garage"));
            step("back", () -> key(GLFW.GLFW_KEY_ESCAPE));
            wait(0.5, () -> click(390, 288));
            wait(1.9, () -> shot("courier_intro"));
        }
        if (id.equals("bombers")) {                                  // выбор режима и шапки
            wait(0.8, () -> shot("bombers_select"));
            step("hats", () -> click(135, 290));
            wait(1.2, () -> shot("bombers_hats"));
            step("back", () -> key(GLFW.GLFW_KEY_ESCAPE));
            wait(0.5, () -> click(410, 290));
            wait(1.5, () -> shot("bombers_ready"));
        }
        if (id.equals("race")) {                                     // выбор гонки и гараж
            wait(0.8, () -> shot("race_select"));
            step("garage", () -> click(135, 290));
            wait(1.2, () -> shot("race_garage"));
            step("back", () -> key(GLFW.GLFW_KEY_ESCAPE));
            wait(0.5, () -> click(409, 290));
        }
        if (id.equals("tower") || id.equals("pinball")) {            // выбор режима или стола
            wait(0.8, () -> shot(id + "_select"));
            step("go", () -> click(id.equals("tower") ? 370 : 340, 268));
        }
        until("run", () -> "RUN".equals(screen()), 20, () -> {});
    }

    // ------------------------------------------------------------------ «Бомберы»
    private Object session() {
        return quiet(game(), "session");
    }

    private Object match() {
        if (game().getClass().getName().contains(".tower.")) return quiet(game(), "match");
        return field(session(), "match");
    }

    private Object arena() {
        return field(match(), "arena");
    }

    private Object myCat() {
        return java.lang.reflect.Array.get(field(arena(), "cats"), (int) field(session(), "seat"));
    }

    private static Object make(String cls, Object... args) {
        return create("bombers." + cls, args);
    }

    private static Object create(String cls, Object... args) {
        try {
            var c = Class.forName("com.retrotech.games." + cls).getDeclaredConstructors()[0];
            c.setAccessible(true);
            return c.newInstance(args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void down(int k) {
        os().keyPressed(k, 0, 0);
    }

    private void up(int k) {
        os().keyReleased(k, 0, 0);
    }

    /** Место игрока в обычном матче отдать боту. */
    private void auto() {
        Object a = arena(), c = myCat();
        java.lang.reflect.Array.set(field(a, "bots"), (int) field(c, "seat"), make("Bot", a, c, 2));
    }

    private boolean phase(String p) {
        return "RUN".equals(screen()) && p.equals(String.valueOf(field(match(), "phase")));
    }

    private void bombers() {
        disc("bombers", RetroGames.DISC_BOMBERS);
        until("round starts", () -> phase("PLAY"), 20, () -> {});
        float[] at = new float[2];
        step("walk by key", () -> {
            at[0] = (float) field(myCat(), "x");
            down(GLFW.GLFW_KEY_D);
        });
        wait(0.5, () -> {
            up(GLFW.GLFW_KEY_D);
            at[1] = (float) field(myCat(), "x");
        });
        wait(0.5, () -> {
            LOG.info("SHOTS bombers walk: x {} -> {} and then {}", at[0], at[1], field(myCat(), "x"));
            down(GLFW.GLFW_KEY_A);
            key(GLFW.GLFW_KEY_SPACE);
        });
        wait(0.4, () -> {
            up(GLFW.GLFW_KEY_A);
            LOG.info("SHOTS bombers bombs after space: {}", ((java.util.List<?>) field(arena(), "bombs")).size());
            key(GLFW.GLFW_KEY_3);
            shot("bombers_emote");
        });
        for (int i = 0; i < 5; i++) {
            int n = i;
            step("arena " + i, () -> {
                Object m = field(field(match(), "set"), "mode");
                quiet(game(), "jump", m.getClass().getEnumConstants()[n], n, 2, 1, false);
            });
            until("play", () -> phase("PLAY"), 20, this::auto);
            wait(14, () -> shot("bombers_map" + n));
            step("speed", () -> speed("bombers_map" + n));
            until("measured", () -> measured, 60, () -> {});
            wait(2.5, () -> shot("bombers_mapb" + n));
        }
        step("battle", () -> {
            Object m = field(field(match(), "set"), "mode");
            quiet(game(), "jump", m.getClass().getEnumConstants()[0], 0, 0, 1, false);
        });
        until("play", () -> phase("PLAY"), 20, this::auto);
        until("round over", () -> phase("END"), 200, () -> {});
        wait(1.8, () -> shot("bombers_win"));
        until("podium", () -> "OVER".equals(screen()), 400, () -> {});             // первый раунд может кончиться ничьей
        wait(2.5, () -> shot("bombers_over"));
        step("other game", () -> click(376, 295));
        until("select", () -> "SELECT".equals(screen()), 10, () -> {});
        wait(1.2, () -> click(302, 290));                            // «С друзьями» в одиночном мире: комната с ботами
        until("lobby", () -> "LOBBY".equals(screen()), 5, () -> {});
        wait(1, () -> shot("bombers_lobby"));
        step("new room", () -> click(338, 281));
        until("room", () -> "ROOM".equals(screen()), 10, () -> {});
        wait(1, () -> shot("bombers_room"));
        step("start", () -> click(391, 295));
        until("net play", () -> phase("PLAY"), 20, () -> drive = true);
        wait(12, () -> shot("bombers_net"));
        step("net state", this::netState);
        step("pause", () -> {
            drive = false;
            key(GLFW.GLFW_KEY_ESCAPE);
        });
        wait(0.6, () -> shot("bombers_net_pause"));
        step("to menu", () -> click(240, 222));
        until("title", () -> "TITLE".equals(screen()), 10, () -> {});
        score("bombers");
    }

    // ------------------------------------------------------------------ окна, новый мир, замок
    /** Файлы от прежних версий: приложения стояли сразу, заметки — на другом языке. */
    private void legacy() {
        java.nio.file.Path d = mc.gameDirectory.toPath().resolve("paranoid");
        boolean en = !lang().startsWith("ru");
        try {
            java.nio.file.Files.createDirectories(d);
            java.nio.file.Files.writeString(d.resolve("apps.json"), "{\"installed\":[\"tube\",\"chat\",\"notes\"],\"reviews\":{},\"remind\":[],\"seeded\":true}");
            java.nio.file.Files.writeString(d.resolve("phone.json"), "{\"phones\":{\"mint\":{\"wall\":\"g_mint\",\"installed\":[\"a:music\",\"a:notes\"]}},\"volume\":70}");
            com.google.gson.JsonObject other;
            try (var r = new java.io.InputStreamReader(OsScreen.class.getResourceAsStream("/assets/retrotech/lang/" + (en ? "ru_ru" : "en_us") + ".json"), java.nio.charset.StandardCharsets.UTF_8)) {
                other = com.google.gson.JsonParser.parseReader(r).getAsJsonObject();
            }
            var root = new com.google.gson.JsonObject();
            var notes = new com.google.gson.JsonArray();
            for (int i = 1; i <= 4; i++) {
                var n = new com.google.gson.JsonObject();
                String t = i == 4 ? "Моё my own\n[x] не трогать" : other.get("os.retrotech.notes.seed" + i).getAsString();
                if (i == 1) t = t.replaceFirst("\\[ ] ", "[x] ");                 // игрок уже отметил дело
                n.addProperty("id", i);
                n.addProperty("folder", "");
                n.addProperty("text", t);
                n.addProperty("pinned", i == 1);
                n.addProperty("created", 1765700000000L);
                n.addProperty("modified", 1765700000000L);
                notes.add(n);
            }
            root.add("notes", notes);
            root.add("folders", new com.google.gson.JsonArray());
            root.addProperty("seeded", true);
            java.nio.file.Files.writeString(d.resolve("notes.json"), root.toString());
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private String lang() {
        return mc.options.languageCode;
    }

    /** Двойное нажатие по пустому месту заголовка; true — окно изменило размер. */
    private boolean twice(int dx) {
        Object win = quiet(field(os(), "windows"), "front");
        boolean was = (boolean) field(win, "maximized");
        int[] r = (int[]) quiet(win, "rect");
        click(r[0] + dx, r[1] + 11);
        click(r[0] + dx, r[1] + 11);
        return (boolean) field(win, "maximized") != was;
    }

    private void windows() {
        wait(1.2, this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        wait(6, () -> shot("w_lock"));
        step("unlock", () -> key(GLFW.GLFW_KEY_ENTER));
        wait(2, () -> {
            shot("w_new_world");
            StringBuilder b = new StringBuilder();
            for (String id : OsScreen.IDS) if (com.retrotech.client.os.Installed.has(id)) b.append(id).append(' ');
            LOG.info("SHOTS apps in a new world besides the built-in ones: '{}'", b);
            if (!b.isEmpty()) throw new IllegalStateException("old apps came along");
        });
        step("clock widget", () -> {
            com.retrotech.client.os.Desk.widgets().clear();
            com.retrotech.client.os.Desk.widgets().add(new com.retrotech.client.os.Desk.Widget("clock", 12, 22, 0));
            com.retrotech.client.os.Desk.changed();
            for (String id : OsScreen.IDS) com.retrotech.client.os.Installed.restore(id);
        });
        wait(1, () -> shot("w_clock"));
        for (String id : OsScreen.IDS) {
            step("open " + id, () -> os().openId(id));
            wait(1.3, () -> {});
            boolean[] ok = {false};
            for (int k = 0; k < 9; k++) {
                int dx = 60 + k * 37;
                wait(0.08, () -> {
                    int w = ((int[]) quiet(quiet(field(os(), "windows"), "front"), "rect"))[2];
                    if (!ok[0] && dx < w - 6 && twice(dx)) {
                        ok[0] = true;
                        LOG.info("SHOTS {} opens up by a double click at {}", id, dx);
                    }
                });
            }
            wait(0.9, () -> {
                shot("w_" + id);
                if (!ok[0]) LOG.error("SHOTS FAILED {} does not open up", id);
            });
            step("close " + id, () -> {
                Object ws = field(os(), "windows");
                for (Object w : new java.util.ArrayList<>((java.util.Collection<?>) field(ws, "stack"))) quiet(ws, "close", w);
            });
            wait(0.6, () -> {});
        }
        step("a page in the store", () -> {
            os().openId("store");
            put(app("store"), "detail", "tiles");
        });
        wait(1.4, () -> shot("w_page"));
        step("close the store", () -> window(12, 10));
        wait(0.8, () -> {});
        step("sound button twice", () -> os().openId("mines"));
        wait(1.2, () -> {
            quiet(app("mines"), "go", 0, true);
        });
        wait(0.6, () -> {
            Object win = quiet(field(os(), "windows"), "front");
            if (!(boolean) field(win, "maximized") && twice(((int[]) quiet(win, "rect"))[2] - 14)) LOG.error("SHOTS FAILED the sound button opens the window up");
            else LOG.info("SHOTS buttons in the title are only buttons");
        });
        step("lock", () -> quiet(field(os(), "lock"), "lock"));
        wait(1.2, () -> shot("w_lock2"));
        step("away", () -> mc.setScreen(null));
        server("phone", (lv, p) -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("retrotech", "phone")))));
        wait(1.5, () -> com.retrotech.client.phone.Phone.open(InteractionHand.MAIN_HAND));
        wait(1.5, () -> quiet(phone(), "unlock"));
        wait(1.2, () -> shot("w_phone"));
        step("a song on the phone", () -> {
            try {
                java.nio.file.Path f = mc.gameDirectory.toPath().resolve("paranoid/music/cat.ogg");
                java.nio.file.Files.createDirectories(f.getParent());
                try (var in = mc.getResourceManager().open(net.minecraft.resources.ResourceLocation.withDefaultNamespace("sounds/records/cat.ogg"))) {
                    java.nio.file.Files.copy(in, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                com.retrotech.client.music.MusicPlayer.play(List.of(new com.retrotech.client.music.Library.Track(f, "Кошкина песня", "Котик и друзья", null, null, 1, 185, null, null)), 0);
                com.retrotech.client.music.MusicPlayer.phone = true;
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            var pr = quiet(phone(), "prefs");
            put(pr, "installed", new java.util.ArrayList<>(List.of("a:music")));
            quiet(phone(), "openById", "a:music", 52, 70, 20, 20);
        });
        wait(1.2, () -> quiet(field(phone(), "music"), "setNp", true));
        wait(1.0, () -> {
            double best = 1e9, bx = 0, by = 0;                            // курсор — на кнопку паузы, как на снимке игрока
            int gw = mc.getWindow().getGuiScaledWidth(), gh = mc.getWindow().getGuiScaledHeight();
            for (int x = 0; x < gw; x++) for (int y = 0; y < gh; y++) {
                double[] m = com.retrotech.client.phone.PhoneView.map(x, y);
                double d = m == null ? 1e9 : Math.hypot(m[0] - 64, m[1] - 137);
                if (d < best) {
                    best = d;
                    bx = x;
                    by = y;
                }
            }
            double k = mc.getWindow().getScreenWidth() / (double) gw;
            put(mc.mouseHandler, "xpos", bx * k);
            put(mc.mouseHandler, "ypos", by * k);
        });
        wait(0.6, () -> shot("w_song"));
        step("pause", () -> com.retrotech.client.music.MusicPlayer.toggle());
        wait(0.6, () -> shot("w_song_pause"));
        step("put the phone away", () -> mc.setScreen(null));
    }

    // ------------------------------------------------------------------ порядок на столе и подписи, налезшие друг на друга
    private record Label(String s, float x0, float y0, float x1, float y1) {}

    private List<Label> labels = new java.util.ArrayList<>(), full = List.of();
    private final java.util.Set<String> told = new java.util.HashSet<>();

    /** Каждый кадр: что нарисовано целиком — в full. */
    private void turn() {
        if (com.retrotech.client.os.OsDraw.probe == null) return;
        full = labels;
        labels = new java.util.ArrayList<>();
    }

    /** Строки последнего кадра, которые пересеклись. Тень — та же строка со сдвигом в точку — не в счёт. */
    private void overlaps(String where) {
        int n = 0;
        float unit = full.stream().map(l -> (l.y1 - l.y0) / 7).min(Float::compare).orElse(1F);
        for (Label l : full) if (l.s.contains("retrotech.") && told.add(where + l.s)) LOG.info("SHOTS raw key {}: {}", where, l.s);
        for (int i = 0; i < full.size(); i++) for (int j = i + 1; j < full.size(); j++) {
            Label a = full.get(i), b = full.get(j);
            float w = Math.min(a.x1, b.x1) - Math.max(a.x0, b.x0), h = Math.min(a.y1, b.y1) - Math.max(a.y0, b.y0);
            if (w >= 6 * unit && h > -1.5F * unit && h < 1.5F * unit && !a.s.isBlank() && !b.s.isBlank() && told.add(where + "~" + a.s + "~" + b.s))
                LOG.info("SHOTS tight {}: «{}» и «{}», между ними {}", where, a.s, b.s, String.format("%.1f", -h / unit));
            if (w < 1.5F * unit || h < 1.5F * unit || a.s.isBlank() || b.s.isBlank()) continue;
            if (a.s.equals(b.s) && Math.abs(a.x0 - b.x0) < 2.5F * unit && Math.abs(a.y0 - b.y0) < 2.5F * unit) continue;
            if (told.add(where + "|" + a.s + "|" + b.s)) LOG.info("SHOTS overlap {}: «{}» и «{}» на {}x{} у {},{}", where, a.s, b.s, Math.round(w), Math.round(h), Math.round(b.x0), Math.round(b.y0));
            n++;
        }
        LOG.info("SHOTS texts {}: строк {}, пересечений {}", where, full.size(), n);
    }

    private void look(String name, double sec) {
        wait(sec, () -> {
            overlaps(name);
            shot("t_" + name);
        });
    }

    private static com.retrotech.client.os.Notifs.Notif note(com.retrotech.client.os.Sprite icon, String app, String title, String body, long ago) {
        com.retrotech.client.os.Notifs.PC.add(icon, app, title, body, null);
        var n = com.retrotech.client.os.Notifs.PC.all().get(0);
        put(n, "at", System.currentTimeMillis() - ago);
        return n;
    }

    private int[] disc() {
        Object d = field(os(), "disc");
        return new int[] {(int) field(d, "ix"), (int) field(d, "iy")};
    }

    private void clear(String when) {
        int[] d = disc();
        LOG.info("SHOTS disc icon {}: {},{}", when, d[0], d[1]);
        if (com.retrotech.client.os.Desk.overlaps(null, d[0], d[1], 56, 54)) throw new IllegalStateException("the disc icon covers a widget: " + when);
    }

    private void pull(double x0, double y0, double x1, double y1) {
        mouse(x0, y0);
        double[] a = gui(x0, y0);
        os().mouseClicked(a[0], a[1], 0);
        for (int i = 1; i <= 6; i++) {
            double[] b = gui(x0 + (x1 - x0) * i / 6, y0 + (y1 - y0) * i / 6);
            os().mouseDragged(b[0], b[1], 0, 0, 0);
        }
    }

    private void drop(double x, double y) {
        double[] b = gui(x, y);
        os().mouseReleased(b[0], b[1], 0);
    }

    /** Обложка ролика с тёмной каймой по краям — как их отдаёт YouTube. */
    private void cover(String url, int hue) {
        try {
            NativeImage im = new NativeImage(320, 180, false);
            for (int y = 0; y < 180; y++) for (int x = 0; x < 320; x++) {
                boolean in = x >= 111 && x < 209, edge = !in && x >= 108 && x < 212;
                int c = java.awt.Color.HSBtoRGB(hue / 7F, 0.45F, edge ? 0.05F : in ? (x / 14 + y / 14) % 2 == 0 ? 0.95F : 0.8F : 0.35F);
                im.setPixelRGBA(x, y, 0xFF000000 | (c & 0xFF) << 16 | c & 0xFF00 | c >> 16 & 0xFF);
            }
            var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("retrotech", "shots_cover" + hue);
            mc.getTextureManager().register(id, new net.minecraft.client.renderer.texture.DynamicTexture(im));
            Class<?> t = Class.forName("com.retrotech.client.tube.Thumbs"), c = Class.forName("com.retrotech.client.tube.Thumbs$Entry");
            var k = c.getDeclaredConstructor();
            k.setAccessible(true);
            Object e = k.newInstance();
            put(e, "id", id);
            @SuppressWarnings("unchecked") var cache = (java.util.Map<String, Object>) get(t, null, "CACHE");
            synchronized (cache) {
                cache.put(url, e);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Окно приложения нужного размера, без анимации. */
    private void size(String id, int w, int h) {
        Object ws = field(os(), "windows");
        quiet(ws, "set", quiet(ws, "find", app(id)), new int[] {8, 18, w, h});
    }

    private void closeAll() {
        Object ws = field(os(), "windows");
        for (Object w : new java.util.ArrayList<>((java.util.Collection<?>) field(ws, "stack"))) quiet(ws, "close", w);
    }

    private static Object event(java.time.LocalDate d, int start, int dur, String title, int cal) {
        try {
            var k = Class.forName("com.retrotech.client.os.apps.Events$Ev").getDeclaredConstructor();
            k.setAccessible(true);
            Object e = k.newInstance();
            put(e, "id", System.nanoTime());
            put(e, "date", d.toString());
            put(e, "start", start);
            put(e, "dur", dur);
            put(e, "title", title);
            put(e, "cal", cal);
            put(e, "remind", start < 0 ? -1 : 15);
            return e;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void song(boolean phone) {
        try {
            java.nio.file.Path f = mc.gameDirectory.toPath().resolve("paranoid/music/cat.ogg");
            java.nio.file.Files.createDirectories(f.getParent());
            try (var in = mc.getResourceManager().open(net.minecraft.resources.ResourceLocation.withDefaultNamespace("sounds/records/cat.ogg"))) {
                java.nio.file.Files.copy(in, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            List<com.retrotech.client.music.Library.Track> l = new java.util.ArrayList<>();
            for (int i = 0; i < 6; i++) l.add(new com.retrotech.client.music.Library.Track(i == 0 ? f : f.resolveSibling("x" + i + ".ogg"), i == 0 ? "Щурёнок и йогурт" : "Ёлка в цирке " + i, "Йод и Щука", null, null, i + 1, 185, null, null));
            com.retrotech.client.music.MusicPlayer.play(l, 0);
            com.retrotech.client.music.MusicPlayer.phone = phone;
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final int[][] SIZES = {{0, 0}, {330, 210}, {504, 330}};

    @SuppressWarnings("unchecked")
    private void fixes() {
        step("photos on the disk", () -> {
            File d = new File(mc.gameDirectory, "photos");
            d.mkdirs();
            for (int i = 0; i < 3; i++) try (NativeImage im = new NativeImage(1280, 800, false)) {
                for (int y = 0; y < 800; y++) for (int x = 0; x < 1280; x++) {
                    int c = java.awt.Color.HSBtoRGB(i / 3F, 0.5F, (x / 80 + y / 80) % 2 == 0 ? 0.9F : 0.7F);
                    im.setPixelRGBA(x, y, 0xFF000000 | (c & 0xFF) << 16 | c & 0xFF00 | c >> 16 & 0xFF);
                }
                im.writeToFile(new File(d, "photo" + i + ".png"));
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
        });
        wait(1.2, this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        wait(6, () -> key(GLFW.GLFW_KEY_ENTER));
        wait(2, () -> {
            com.retrotech.client.os.Desk.widgets().clear();
            com.retrotech.client.os.Desk.changed();
            for (String id : OsScreen.IDS) com.retrotech.client.os.Installed.restore(id);
            com.retrotech.client.os.OsDraw.probe = (s, a, b, c, d) -> labels.add(new Label(s, a, b, c, d));
            for (int i = 0; i < 7; i++) cover("test:" + i, i);
        });
        List<com.retrotech.tube.Tube.Vid> vids = new java.util.ArrayList<>();
        String[] names = {"Щурёнок и йогурт", "Я тебя обидел", "Ёжик в тумане — очень длинное название песни, которое никуда не помещается", "Цунами", "Модный йод", "PRIME", "Ау"};
        for (int i = 0; i < 28; i++) vids.add(new com.retrotech.tube.Tube.Vid("v" + i, "https://www.youtube.com/watch?v=aaaaaaaaa" + (10 + i), names[i % 7], i % 2 == 0 ? "Йод и Щука" : "Ёлки", "c", 185 + i, 1234567, "2 дня назад", "test:" + i % 7, false, null, true));
        // музыка: строки песен, табло, пробел
        step("music", () -> {
            song(false);
            os().openId("music");
        });
        wait(1.2, () -> {
            LOG.info("SHOTS video library: {}", com.retrotech.tube.VideoLib.ok());
            Object web = field(app("music"), "web");
            put(web, "query", "поп хиты");
            ((StringBuilder) field(web, "input")).append("поп хиты");
            put(web, "loaded", true);
            ((List<Object>) field(web, "vids")).addAll(vids);
            Object view = field(app("music"), "view");
            for (Object v : view.getClass().getEnumConstants()) if (v.toString().equals("WEB")) put(app("music"), "view", v);
        });
        look("fix_music", 1.0);
        step("space", () -> {
            key(GLFW.GLFW_KEY_SPACE);
            if (!com.retrotech.client.music.MusicPlayer.playing()) LOG.error("SHOTS FAILED the space bar stops the music");
            else LOG.info("SHOTS the space bar leaves the music alone");
        });
        step("now playing", () -> quiet(app("music"), "showNow"));
        look("fix_now", 1.0);
        step("bigger", () -> size("music", 504, 330));
        look("fix_now_big", 0.6);
        step("close", this::closeAll);
        // видео: короткие ролики
        wait(0.8, () -> os().openId("tube"));
        wait(0.2, () -> {
            if (!com.retrotech.tube.VideoLib.ok()) return;
            for (String q : new String[] {"shortsFeed"}) {
                Object f = quiet(app("tube"), q);
                put(f, "loaded", true);
                ((List<Object>) field(f, "vids")).addAll(vids);
            }
            Object f = quiet(app("tube"), "feed", quiet(app("tube"), "homeQuery"));
            put(f, "loaded", true);
            ((List<Object>) field(f, "vids")).addAll(vids);
        });
        look("fix_shorts", 1.6);
        step("close", this::closeAll);
        // фото: листаем и ловим кадр посреди движения
        wait(0.8, () -> os().openId("photos"));
        wait(1.5, () -> {
            Object m = field(app("photos"), "mode");
            put(app("photos"), "index", 0);
            put(app("photos"), "mode", m.getClass().getEnumConstants()[1]);
        });
        wait(2, () -> quiet(app("photos"), "step", 1));
        look("fix_photo", 0.5);
        for (int d : new int[] {1, -1}) {
            step("swipe", () -> quiet(app("photos"), "step", d));
            for (int i = 0; i < 2; i++) wait(0.03, () -> shot("t_fix_photo_move"));
            wait(0.6, () -> {});
        }
        step("close", this::closeAll);
        // календарь: много событий, три вида, три размера
        step("events", () -> {
            var d = java.time.LocalDate.now();
            try {
                Method add = null;
                for (Method m : Class.forName("com.retrotech.client.os.apps.Events").getDeclaredMethods()) if (m.getName().equals("add")) add = m;
                add.setAccessible(true);
                for (int i = -9; i < 10; i += 3) {
                    add.invoke(null, event(d.plusDays(i), -1, 60, "День рождения Йорика", 1));
                    add.invoke(null, event(d.plusDays(i), 9 * 60, 60, "Собрание совета деревни", 0));
                    add.invoke(null, event(d.plusDays(i), 9 * 60 + 30, 45, "Йога", 2));
                    add.invoke(null, event(d.plusDays(i), 10 * 60 + 15, 15, "Щётка", 1));
                    add.invoke(null, event(d.plusDays(i), 12 * 60, 180, "Поход в шахту за алмазами с друзьями", 0));
                    add.invoke(null, event(d.plusDays(i), 23 * 60 + 30, 60, "Спать", 2));
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            os().openId("calendar");
        });
        wait(1.2, () -> {});
        for (int[] s : SIZES) for (int v = 0; v < 3; v++) {
            int view = v;
            step("calendar", () -> {
                if (s[0] > 0) size("calendar", s[0], s[1]);
                put(app("calendar"), "view", view);
                put(app("calendar"), "hourScroll", -1F);
            });
            look("fix_cal" + s[0] + "_" + v, 0.5);
        }
        step("event card", () -> quiet(app("calendar"), "newEvent", java.time.LocalDate.now(), 600));
        look("fix_cal_new", 0.6);
        step("close", this::closeAll);
        wait(0.6, () -> {});
        // все окна: совсем маленькие и во весь экран
        step("ids", () -> {
            java.util.List<Step> after = new java.util.ArrayList<>(steps);
            steps.clear();
            for (String id : OsScreen.IDS) {
                step("open " + id, () -> os().openId(id));
                wait(1.2, () -> size(id, 1, 1));
                look("small_" + id, 0.5);
                step("big", () -> size(id, 2000, 2000));
                look("big_" + id, 0.5);
                step("close", this::closeAll);
                wait(0.5, () -> {});
            }
            steps.addAll(after);
        });
        step("away", () -> mc.setScreen(null));
        server("phone in hand", (lv, p) -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("retrotech", "phone")))));
        wait(1.5, () -> com.retrotech.client.phone.Phone.open(InteractionHand.MAIN_HAND));
        wait(1.5, () -> quiet(phone(), "unlock"));
        step("a song on the phone", () -> {
            song(true);
            put(quiet(phone(), "prefs"), "installed", new java.util.ArrayList<>(List.of("a:music", "a:photos")));
            quiet(phone(), "openById", "a:music", 52, 70, 20, 20);
        });
        look("fix_phone_music", 1.4);
        step("player", () -> quiet(field(phone(), "music"), "setNp", true));
        look("fix_phone_now", 1.0);
        step("put the phone away", com.retrotech.client.phone.Phone::close);
        wait(1.5, () -> {
            if (com.retrotech.client.music.MusicPlayer.playing()) LOG.error("SHOTS FAILED the phone plays in the pocket");
            else LOG.info("SHOTS the phone is silent in the pocket, at {} ms", com.retrotech.client.music.MusicPlayer.positionMs(0));
        });
        step("again", () -> com.retrotech.client.phone.Phone.open(InteractionHand.MAIN_HAND));
        wait(1.5, () -> {
            stat("phone.Tunes", "toggle");
            LOG.info("SHOTS goes on from {} ms, playing {}", com.retrotech.client.music.MusicPlayer.positionMs(0), com.retrotech.client.music.MusicPlayer.playing());
            mc.setScreen(null);
        });
        wait(0.5, () -> {
            if (com.retrotech.client.music.MusicPlayer.playing()) LOG.error("SHOTS FAILED the phone plays after its screen is replaced");
            com.retrotech.client.os.OsDraw.probe = null;
        });
    }

    // ------------------------------------------------------------------ аккаунт в мире
    private java.nio.file.Path gamePath(String p) {
        return mc.gameDirectory.toPath().resolve(p);
    }

    private static void text(java.nio.file.Path f, String s) {
        try {
            java.nio.file.Files.createDirectories(f.getParent());
            java.nio.file.Files.writeString(f, s);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void erase(java.nio.file.Path d) {
        if (!java.nio.file.Files.exists(d)) return;
        try (var s = java.nio.file.Files.walk(d)) {
            for (var p : s.sorted(java.util.Comparator.reverseOrder()).toList()) java.nio.file.Files.delete(p);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object stat(String cls, String name, Object... args) {
        try {
            for (Method m : Class.forName("com.retrotech.client." + cls).getDeclaredMethods()) if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                m.setAccessible(true);
                return m.invoke(null, args);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalStateException("no method " + cls + "." + name);
    }

    private static void check(boolean ok, String what) {
        if (ok) LOG.info("SHOTS ok: {}", what);
        else LOG.error("SHOTS FAILED check: {}", what);
    }

    private static String notes() {
        StringBuilder b = new StringBuilder();
        for (Object n : (List<?>) stat("os.apps.Notes", "all")) b.append(field(n, "text")).append(" | ");
        return b.toString();
    }

    private static void note(String s) {
        stat("os.apps.Notes", "add", "", s);
    }

    /** Папка, оставшаяся от удалённого мира с тем же именем, и совсем старые общие файлы: в новый мир попасть не должны. */
    private void leftovers() {
        erase(gamePath("paranoid"));
        text(gamePath("paranoid/worlds/world_shots/notes.json"), "{\"notes\":[{\"id\":1,\"text\":\"CHUZHOE\",\"folder\":\"\"}],\"seeded\":true}");
        text(gamePath("paranoid/notes.json"), "{\"notes\":[{\"id\":1,\"text\":\"STAROE\",\"folder\":\"\"}],\"seeded\":true}");
    }

    private void songs() {
        String[] from = {"cat", "chirp", "mall", "far", "wait"}, to = {"Кошкина песня", "Сверчок", "Прогулка", "Далеко", "Лето"};
        try {
            for (int i = 0; i < from.length; i++) {
                var f = gamePath("paranoid/music/" + (i == 4 ? "Дорога/" : "") + to[i] + ".ogg");
                java.nio.file.Files.createDirectories(f.getParent());
                try (var in = mc.getResourceManager().open(net.minecraft.resources.ResourceLocation.withDefaultNamespace("sounds/records/" + from[i] + ".ogg"))) {
                    java.nio.file.Files.copy(in, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        com.retrotech.client.music.Library.rescan();
    }

    private void leaveWorld() {
        step("leave the world", () -> {
            mc.level.disconnect();
            mc.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(net.minecraft.network.chat.Component.literal("...")));
            mc.setScreen(new TitleScreen());
        });
        until("title", () -> mc.level == null && mc.screen instanceof TitleScreen, 60, () -> {});
    }

    private void backToWorld() {
        step("open the world again", () -> mc.createWorldOpenFlows().openWorld("shots", () -> LOG.error("SHOTS FAILED the world did not open")));
        until("world", () -> mc.level != null && mc.player != null && mc.screen == null, 120, () -> {});
        until("account", () -> com.retrotech.client.Account.state().startsWith("READY"), 30, () -> LOG.info("SHOTS account: {}", com.retrotech.client.Account.state()));
    }

    private java.nio.file.Path inWorld(String name) {
        return gamePath("saves/shots/retrotech/accounts/" + me + "/" + name + ".dat");
    }

    private String me = "";

    private void sit() {
        step("computer", this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        until("lock or desktop", () -> !(boolean) quiet(os(), "busy"), 20, () -> {});
        wait(5.5, () -> {});
    }

    private void takePhone() {
        server("phone in hand", (lv, p) -> {
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("retrotech", "phone"))));
        });
        wait(1.5, () -> com.retrotech.client.phone.Phone.open(InteractionHand.MAIN_HAND));
        wait(2.0, () -> quiet(phone(), "unlock"));
    }

    private void accounts() {
        step("songs", this::songs);
        until("account", () -> com.retrotech.client.Account.state().startsWith("READY"), 30, () -> {
            me = mc.player.getUUID().toString();
            LOG.info("SHOTS account: {}", com.retrotech.client.Account.state());
            check(!notes().contains("CHUZHOE") && !notes().contains("STAROE"), "a new world starts clean: " + notes().length());
        });
        sit();
        wait(0, () -> {
            check(!((OsScreen) mc.screen).toString().isEmpty() && !(boolean) quiet(field(os(), "lock"), "locked") || OsConfig.LOCK_ON_OPEN.get(), "the owner is let in");
            key(GLFW.GLFW_KEY_ENTER);
        });
        wait(1, () -> {
            note("SEKRET 42");
            com.retrotech.client.os.Installed.restore("music");
            com.retrotech.client.os.Installed.restore("notes");
            com.retrotech.client.os.Desk.pin("music");
            com.retrotech.client.os.Desk.pin("notes");
            os().setWallpaper(3);
        });
        wait(1, () -> shot("ac_desktop"));
        step("music app", () -> os().openId("music"));
        until("scanned", () -> com.retrotech.client.music.Library.get().tracks.size() == 5, 30, () -> {});
        wait(0.6, () -> quiet(app("music"), "click", 30, 34 + 3 * 15 + 4));
        wait(0.6, () -> {
            var t = com.retrotech.client.music.Library.get().tracks;
            com.retrotech.client.music.Songbook.like(t.get(1));
            com.retrotech.client.music.Songbook.like(t.get(3));
            shot("ac_songs");
        });
        step("new playlist", () -> quiet(app("music"), "click", 92, 34 + 6 * 15 + 3 + 2));
        wait(0.4, () -> {
            for (int i = 0; i < 12; i++) key(GLFW.GLFW_KEY_BACKSPACE);
            for (char c : "Для машины".toCharArray()) os().charTyped(c, 0);
        });
        wait(0.4, () -> shot("ac_naming"));
        step("named", () -> key(GLFW.GLFW_KEY_ENTER));
        wait(0.3, () -> {
            var own = com.retrotech.client.music.Songbook.playlists().get(1);
            check(own.name().equals("Для машины"), "the playlist is named: " + own.name());
            var t = com.retrotech.client.music.Library.get().tracks;
            for (int i = 0; i < 4; i++) com.retrotech.client.music.Songbook.add(own.id(), t.get(i));
        });
        step("menu", () -> quiet(app("music"), "rightClick", 200, 121 + 12 + 5));
        wait(0.4, () -> shot("ac_menu"));
        step("close the menu", () -> quiet(field(os(), "shell"), "closePopover"));
        step("a song goes away", () -> {
            try {
                java.nio.file.Files.move(gamePath("paranoid/music/Прогулка.ogg"), gamePath("paranoid/Прогулка.ogg"));
                java.nio.file.Files.move(gamePath("paranoid/music/Далеко.ogg"), gamePath("paranoid/music/Дорога/Далеко.ogg"));
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            com.retrotech.client.music.Library.rescan();
        });
        until("rescanned", () -> com.retrotech.client.music.Library.get().tracks.size() == 4, 30, () -> {
            int gone = 0;
            for (var t : com.retrotech.client.music.Songbook.playlists().get(1).tracks()) if (t.missing()) gone++;
            check(gone == 1, "one song is missing, the moved one is found: " + gone);
        });
        wait(0.5, () -> shot("ac_missing"));
        step("play", () -> com.retrotech.client.music.MusicPlayer.play(com.retrotech.client.music.Songbook.playlists().get(1).tracks(), 0));
        step("speaker", () -> quiet(app("music"), "click", 416 - 16, 14));
        wait(0.8, () -> shot("ac_speaker"));
        step("player", () -> quiet(app("music"), "showNow"));
        wait(4.0, () -> {
            check(com.retrotech.client.music.Loud.on(), "the speaker is on");
            shot("ac_now");
            LOG.info("SHOTS plays at {}, {}", com.retrotech.client.music.MusicPlayer.positionMs(0), com.retrotech.client.music.Loud.state());
        });
        step("dark player", () -> com.retrotech.client.music.Loud.toggle());
        wait(0.5, () -> shot("ac_now_off"));
        step("logo menu", () -> quiet(field(os(), "shell"), "click", 10, 5));
        wait(0.5, () -> shot("ac_logo_menu"));
        step("leave the computer", () -> mc.setScreen(null));
        wait(4, () -> {
            check(java.nio.file.Files.exists(inWorld("notes.json")), "notes are in the world");
            check(java.nio.file.Files.exists(inWorld("desktop.json")), "the desktop is in the world");
            LOG.info("SHOTS account: {}", com.retrotech.client.Account.state());
        });
        // телефон: та же песня с того же места; потерянный телефон
        takePhone();
        step("install", () -> {
            stat("phone.PhonePrefs", "install", quiet(phone(), "prefs"), "a:music");
            stat("phone.PhonePrefs", "install", quiet(phone(), "prefs"), "a:mines");
            put(quiet(phone(), "prefs"), "wall", "g_mint");
        });
        wait(0.6, () -> quiet(phone(), "openById", "a:music", 52, 70, 20, 20));
        wait(1.2, () -> shot("ac_phone_music"));
        step("player", () -> quiet(field(phone(), "music"), "setNp", true));
        wait(0.8, () -> {
            shot("ac_phone_now");
            long at = com.retrotech.client.music.MusicPlayer.positionMs(0);
            stat("phone.Tunes", "toggle");
            check(at > 2000 && com.retrotech.client.music.MusicPlayer.playing() && com.retrotech.client.music.MusicPlayer.phone, "the phone goes on from " + at);
        });
        step("speaker on the phone", () -> tap(124 - 13, 95 + 16));
        wait(0.8, () -> {
            check(com.retrotech.client.music.Loud.on(), "the speaker is on from the phone");
            shot("ac_phone_loud");
        });
        step("into the pocket", () -> mc.setScreen(null));
        wait(2.5, () -> {
            check(com.retrotech.client.music.MusicPlayer.playing(), "with the speaker the phone plays in the pocket");
        });
        server("the phone is lost", (lv, p) -> p.getInventory().clearContent());
        wait(2.5, () -> check(!com.retrotech.client.music.MusicPlayer.playing(), "a lost phone falls silent"));
        takePhone();
        wait(0.6, () -> {
            check(((List<?>) field(quiet(phone(), "prefs"), "installed")).contains("a:mines") && "g_mint".equals(field(quiet(phone(), "prefs"), "wall")), "the new phone got everything back");
            shot("ac_phone_new");
        });
        step("away", () -> mc.setScreen(null));
        // последняя секунда и другой компьютер
        wait(3, () -> {
            com.retrotech.client.music.Loud.toggle();
            note("POSLEDNYAYA SEKUNDA");
        });
        leaveWorld();
        step("another PC", () -> {
            LOG.info("SHOTS last song: {}", com.retrotech.client.music.Songbook.lastSong());
            erase(gamePath("paranoid/worlds"));
        });
        backToWorld();
        step("notes", () -> check(notes().contains("SEKRET 42") && notes().contains("POSLEDNYAYA"), "notes came from the world: " + notes().replace('\n', ' ')));
        step("apps", () -> check(com.retrotech.client.os.Installed.has("music"), "apps came from the world"));
        // мир из прошлой версии: аккаунта ещё нет, данные только на компьютере
        leaveWorld();
        step("an old world", () -> {
            erase(gamePath("saves/shots/retrotech"));
            erase(gamePath("paranoid/worlds/world_shots/sync.json"));
        });
        backToWorld();
        wait(4, () -> {
            check(notes().contains("SEKRET 42"), "old data stay");
            check(java.nio.file.Files.exists(inWorld("notes.json")) && java.nio.file.Files.exists(inWorld("phone.json")), "old data moved into the world");
            note("TRETYA");
        });
        // сбой: файл в мире испорчен
        leaveWorld();
        step("damage", () -> {
            text(inWorld("notes.json"), "xx");
            erase(gamePath("paranoid/worlds"));
        });
        backToWorld();
        step("notes after the damage", () -> check(notes().contains("SEKRET 42"), "a damaged file is replaced by the previous copy: " + notes().replace('\n', ' ')));
        // сломать и поставить
        server("break and place", (lv, p) -> {
            var be = (ComputerBlockEntity) lv.getBlockEntity(pos);
            int n = be.number(), w = be.wallpaper();
            lv.destroyBlock(pos, true, p);
            var items = lv.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(3));
            check(items.size() == 1, "the computer dropped: " + items.size());
            ItemStack s = items.get(0).getItem();
            items.get(0).discard();
            lv.setBlock(pos, ModBlocks.COMPUTERS.get(0).get().defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.NORTH), 3);
            var b2 = (ComputerBlockEntity) lv.getBlockEntity(pos);
            b2.applyComponentsFromItemStack(s);
            check(n != 0 && b2.number() == n && b2.wallpaper() == w && w == 3 && b2.knows(p.getUUID()), "the computer remembers itself: " + n + " " + w);
            lv.sendBlockUpdated(pos, b2.getBlockState(), b2.getBlockState(), 3);
        });
        // чужой компьютер
        server("someone else's computer", (lv, p) -> {
            var be = (ComputerBlockEntity) lv.getBlockEntity(pos);
            be.login(new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Barsik"), true);
            be.login(p.getGameProfile(), false);
        });
        wait(1, () -> {});
        sit();
        wait(0, () -> {
            check((boolean) quiet(field(os(), "lock"), "locked"), "a stranger meets the login screen");
            shot("ac_who");
            key(GLFW.GLFW_KEY_RIGHT);
        });
        wait(0.4, () -> shot("ac_who_guest"));
        step("guest", () -> key(GLFW.GLFW_KEY_ENTER));
        wait(1.5, () -> {
            check(com.retrotech.client.Profile.guest() && !notes().contains("SEKRET"), "a guest sees nothing");
            note("GOST");
            shot("ac_guest");
        });
        step("guest leaves", () -> mc.setScreen(null));
        wait(2, () -> check(!com.retrotech.client.Profile.guest() && notes().contains("SEKRET 42") && !notes().contains("GOST"), "own data are back after the guest"));
        sit();
        step("own account", () -> key(GLFW.GLFW_KEY_ENTER));
        wait(1.5, () -> {
            check(!com.retrotech.client.Profile.guest() && mc.level.getBlockEntity(pos) instanceof ComputerBlockEntity be && be.knows(mc.player.getUUID()) && be.users().size() == 2, "the computer knows both");
            shot("ac_own");
        });
        step("log out", () -> quiet(os(), "logout"));
        wait(1.2, () -> shot("ac_logout"));
        step("speed", () -> {
            key(GLFW.GLFW_KEY_ENTER);
            os().openId("music");
        });
        wait(1, () -> speed("music"));
        until("measured", () -> measured, 60, () -> {});
        step("leave the computer", () -> mc.setScreen(null));
        wait(3, () -> LOG.info("SHOTS account at the end: {}", com.retrotech.client.Account.state()));
    }

    /** Колесо в точке окна; снимок на полпути и в конце. */
    private void wheel(String id, int x, int y, double d, int times, String name) {
        for (int i = 0; i < times; i++) step("wheel " + name, () -> quiet(app(id), "scroll", x, y, d));
        wait(0.07, () -> shot("sc_" + name + "_mid"));
        wait(0.8, () -> shot("sc_" + name));
    }

    private int song(int i) {
        var c = com.retrotech.client.music.MusicPlayer.current();
        var l = com.retrotech.client.music.Library.get().tracks;
        for (int k = 0; k < l.size(); k++) if (l.get(k).equals(c)) return k;
        return -1;
    }

    // ------------------------------------------------------------------ музыкальные места
    private static com.retrotech.places.Place spot(String name) {
        for (var p : com.retrotech.client.places.ClientPlaces.all()) if (p.name.equals(name)) return p;
        return null;
    }
    private static String heard() { return com.retrotech.client.places.PlaceRadio.state(); }
    private static boolean plays(String name) { return heard().startsWith(name + ":") && heard().contains("sound true") && com.retrotech.client.places.PlaceRadio.audible(); }
    private Object phoneMusic() { return field(phone(), "music"); }
    private void musicTo(float y) { Object pg = quiet(phoneMusic(), "page"); put(pg, "target", y); put(pg, "scroll", y); }
    private void set(com.retrotech.places.Place p, Runnable r) { r.run(); com.retrotech.client.places.ClientPlaces.touch(p); }

    /** Маленькая церковь: стены, окна, дверь, крыша. */
    private static void church(ServerLevel lv, BlockPos o) {
        for (int x = -7; x <= 7; x++) for (int z = -10; z <= 10; z++) for (int y = 0; y <= 9; y++) {
            boolean wall = Math.abs(x) == 7 || Math.abs(z) == 10, roof = y == 9;
            var s = roof ? Blocks.DARK_PRISMARINE.defaultBlockState() : wall ? (y > 1 && y < 7 && (z + 20) % 4 == 0 && Math.abs(x) == 7 ? Blocks.YELLOW_STAINED_GLASS : y == 0 ? Blocks.STONE_BRICKS : Blocks.WHITE_CONCRETE).defaultBlockState() : Blocks.AIR.defaultBlockState();
            lv.setBlock(o.offset(x, y, z), s, 2);
            if (y == 0) lv.setBlock(o.offset(x, -1, z), Blocks.POLISHED_ANDESITE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 2; i++) lv.setBlock(o.offset(0, i, 10), Blocks.IRON_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.HALF, i == 0 ? net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER : net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 2);
        for (int z = -4; z <= 6; z += 2) for (int x = -5; x <= 5; x++) if (Math.abs(x) > 1) lv.setBlock(o.offset(x, 0, z), Blocks.QUARTZ_SLAB.defaultBlockState(), 2);
        lv.setBlock(o.offset(0, 6, 0), Blocks.SEA_LANTERN.defaultBlockState(), 2);
        lv.setBlock(o.offset(0, 6, -6), Blocks.SEA_LANTERN.defaultBlockState(), 2);
    }

    private void go(String name, double x, double y, double z, float yaw, float pitch) { server(name, (lv, p) -> p.teleportTo(lv, x, y, z, yaw, pitch)); }

    private void places() {
        BlockPos o = new BlockPos(40, -60, 20);
        step("songs", () -> { erase(gamePath("paranoid/music")); erase(gamePath("paranoid/places")); songs(); });
        until("scanned", () -> com.retrotech.client.music.Library.get().tracks.size() == 5, 60, () -> {});
        server("church", (lv, p) -> {
            for (int x = -20; x <= 26; x++) for (int z = -16; z <= 24; z++) for (int y = -1; y < 14; y++) lv.setBlock(o.offset(x, y, z), (y < 0 ? (Math.abs(x) < 2 || Math.abs(z - 15) < 3 ? Blocks.GRAY_CONCRETE : Blocks.GRASS_BLOCK) : Blocks.AIR).defaultBlockState(), 2);
            church(lv, o);
            lv.setDayTime(5000);
            lv.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, lv.getServer());
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.teleportTo(lv, o.getX() + 0.5, o.getY(), o.getZ() + 6.5, 180, 4);
        });
        takePhone();
        step("music", () -> { stat("phone.PhonePrefs", "install", quiet(phone(), "prefs"), "a:music"); quiet(phone(), "openById", "a:music", 52, 70, 20, 20); });
        wait(1.2, () -> { check(com.retrotech.client.places.ClientPlaces.can() && com.retrotech.client.places.ClientPlaces.boss(), "places: the owner may add"); tap(80, 148); });
        wait(2.0, () -> { shot("pl_empty"); tap(62, 104); });
        wait(0.8, () -> {
            check(com.retrotech.client.places.ClientPlaces.all().size() == 1, "places: created by the button");
            for (char c : "Церковь".toCharArray()) quiet(phone(), "typed", c);
        });
        wait(0.5, () -> { shot("pl_new"); quiet(phone(), "key", GLFW.GLFW_KEY_ENTER); });
        wait(0.8, () -> {
            var p = spot("Церковь");
            check(p != null && p.room && p.x == o.getX() - 6 && p.x2 == o.getX() + 6 && p.z == o.getZ() - 9 && p.z2 == o.getZ() + 9, "places: the walls were found: " + (p == null ? null : p.x + ".." + p.x2 + " " + p.y + ".." + p.y2 + " " + p.z + ".." + p.z2));
            tap(62, 78);
        });
        wait(0.8, () -> shot("pl_pick"));
        step("pick", () -> quiet(phoneMusic(), "set", com.retrotech.client.music.Library.get().tracks.subList(0, 3), false));
        wait(0.3, () -> shot("pl_sending"));
        until("plays", () -> plays("Церковь"), 40, () -> LOG.info("SHOTS places: {}", heard()));
        wait(2.5, () -> { shot("pl_place"); check(spot("Церковь").songs.size() == 3 && spot("Церковь").songs.stream().allMatch(com.retrotech.places.Place.Song::ready), "places: the songs are stored: " + spot("Церковь").songs); });
        step("scroll", () -> musicTo(95));
        wait(0.4, () -> shot("pl_place2"));
        step("scroll", () -> musicTo(400));
        wait(0.4, () -> shot("pl_place3"));
        step("next", () -> com.retrotech.client.places.ClientPlaces.skip(spot("Церковь"), true));
        wait(3.0, () -> { LOG.info("SHOTS places after next: {}", heard()); check(plays("Церковь"), "places: the next song plays"); });
        step("back to the list", () -> quiet(phone(), "back"));
        wait(1.0, () -> shot("pl_list"));
        // граница круга на улице
        step("close", () -> com.retrotech.client.phone.Phone.close());
        wait(1.0, () -> {});
        go("street", o.getX() + 0.5, o.getY(), o.getZ() + 15.5, 0, 12);
        wait(2.5, () -> { LOG.info("SHOTS places outside: {}", heard()); check(!com.retrotech.client.places.PlaceRadio.audible(), "places: silent outside: " + heard()); });
        step("square", () -> {
            var p = com.retrotech.client.places.ClientPlaces.create("Площадь");
            check(!p.room, "places: a circle outside");
            p.r = 14;
            p.soft = 6;
            com.retrotech.client.places.ClientPlaces.pick(p, com.retrotech.client.music.Library.get().tracks.subList(3, 5));
        });
        until("square plays", () -> plays("Площадь"), 40, () -> LOG.info("SHOTS places: {}", heard()));
        go("look", o.getX() + 20.5, o.getY() + 1, o.getZ() + 24.5, 125, 14);
        for (int i = 0; i < 12; i++) wait(0.1, () -> com.retrotech.client.places.PlaceBorder.show(spot("Площадь")));
        step("border", () -> shot("pl_circle"));
        step("phone", () -> com.retrotech.client.phone.Phone.open(InteractionHand.MAIN_HAND));
        wait(2.0, () -> { quiet(phone(), "unlock"); });
        wait(1.0, () -> quiet(phoneMusic(), "go", field(quiet(phoneMusic(), "page"), "kind").getClass().getEnumConstants()[11], spot("Площадь").id));
        wait(1.2, () -> { shot("pl_circle_phone"); musicTo(150); });
        wait(0.5, () -> {
            shot("pl_circle_phone2");
            int before = spot("Площадь").r;
            java.util.List<?> sl = (java.util.List<?>) field(field(field(phoneMusic(), "places"), "form"), "slides");
            Object s = sl.get(0);
            int x = (int) quiet(s, "x"), y = (int) quiet(s, "y") + 6, w = (int) quiet(s, "w");
            quiet(phone(), "press", x + w / 4, y);
            quiet(phone(), "drag", x + w / 3, y);
            quiet(phone(), "release", x + w / 3, y);
            check(spot("Площадь").r != before && Math.abs(spot("Площадь").r - 35) < 4, "places: the radius slider: " + spot("Площадь").r);
        });
        wait(1.0, () -> shot("pl_radius"));
        step("close", () -> com.retrotech.client.phone.Phone.close());
        wait(1.0, () -> {});
        // внутри важнее меньшее место, и часы
        go("inside", o.getX() + 0.5, o.getY(), o.getZ() + 6.5, 180, 4);
        wait(3.5, () -> { LOG.info("SHOTS places inside: {}", heard()); check(plays("Церковь"), "places: the church is heard inside the square"); });
        step("hours", () -> { var p = spot("Церковь"); set(p, () -> { p.from = 18; p.to = 22; }); });
        wait(4.0, () -> { LOG.info("SHOTS places by hours: {}", heard()); check(plays("Площадь"), "places: the church is closed, the square is heard"); });
        server("evening", (lv, p) -> lv.setDayTime(13000));
        wait(4.0, () -> { LOG.info("SHOTS places evening: {}", heard()); check(plays("Церковь"), "places: the church is open in the evening"); });
        step("own music", () -> { com.retrotech.client.music.MusicPlayer.phone = true; com.retrotech.client.music.MusicPlayer.play(com.retrotech.client.music.Library.get().tracks, 0); });
        wait(2.5, () -> { check(!com.retrotech.client.places.PlaceRadio.audible(), "places: own music is more important"); com.retrotech.client.music.MusicPlayer.stop(); });
        server("noon", (lv, p) -> lv.setDayTime(5000));
        step("always", () -> { var p = spot("Церковь"); set(p, () -> p.from = p.to = 0); });
        // углы вручную
        step("mark", () -> com.retrotech.client.places.PlaceMarker.start(spot("Церковь"), null));
        wait(1.0, () -> shot("pl_mark"));
        step("corner", () -> net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey()));
        wait(0.4, () -> {});
        go("turn", o.getX() + 4.5, o.getY(), o.getZ() + 6.5, 60, 20);
        wait(1.0, () -> { shot("pl_mark2"); net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey()); });
        wait(1.0, () -> { var p = spot("Церковь"); check(!com.retrotech.client.places.PlaceMarker.on() && p.y2 - p.y > 3, "places: marked by hand " + p.x + ".." + p.x2 + " " + p.y + ".." + p.y2 + " " + p.z + ".." + p.z2); });
        step("walls again", () -> { var p = spot("Церковь"); check((boolean) statics("com.retrotech.client.places.RoomFinder", "find", mc.level, mc.player.blockPosition(), p) && p.x2 - p.x == 12, "places: walls again"); com.retrotech.client.places.ClientPlaces.touch(p); });
        // мир закрыли и открыли
        wait(6.0, () -> {});
        leaveWorld();
        step("files", () -> {
            var d = gamePath("saves/shots/retrotech/places");
            check(java.nio.file.Files.exists(d.resolve("places.dat")) && java.util.Objects.requireNonNull(d.resolve("songs").toFile().list()).length == 5, "places: files in the world: " + java.util.Arrays.toString(d.resolve("songs").toFile().list()));
            erase(gamePath("paranoid/music"));
            com.retrotech.client.music.Library.rescan();
        });
        backToWorld();
        until("plays again", () -> plays("Церковь"), 60, () -> LOG.info("SHOTS places after the restart: {}, own copies {}", heard(), java.util.Arrays.toString(gamePath("paranoid/places").toFile().list())));
        step("songs", this::songs);
        // компьютер
        server("to the computer", (lv, p) -> { p.getInventory().clearContent(); p.teleportTo(lv, pos.getX() + 0.5, -60, pos.getZ() - 1.8, 0, 4); });
        wait(1.5, () -> {});
        sit();
        step("in", () -> key(GLFW.GLFW_KEY_ENTER));
        wait(1.2, () -> { for (String id : OsScreen.IDS) com.retrotech.client.os.Installed.restore(id); os().openId("music"); });
        wait(1.0, () -> quiet(app("music"), "click", 30, 34 + 5 * 15 + 4));
        wait(2.5, () -> shot("pl_pc"));
        step("open", () -> { Object pn = field(app("music"), "places"); quiet(pn, "show", spot("Площадь").id); });
        wait(2.0, () -> shot("pl_pc_place"));
        step("wide", () -> size("music", 330, 190));
        wait(0.8, () -> shot("pl_pc_small"));
        step("wide", () -> size("music", 416, 256));
        step("choose", () -> quiet(field(app("music"), "places"), "pick", spot("Площадь")));
        wait(1.0, () -> shot("pl_pc_pick"));
        step("songs page", () -> quiet(app("music"), "click", 30, 34 + 3 * 15 + 4));
        wait(0.8, () -> { shot("pl_pc_songs"); quiet(app("music"), "click", 200, 121 + 6); });
        wait(2.5, () -> { shot("pl_pc_set"); check(spot("Площадь").songs.size() == 1, "places: one song picked on the computer: " + spot("Площадь").songs); });
        step("dark", () -> com.retrotech.config.OsConfig.APPEARANCE.set(1));
        wait(1.0, () -> shot("pl_pc_dark"));
        step("light", () -> com.retrotech.config.OsConfig.APPEARANCE.set(0));
        step("leave", () -> mc.setScreen(null));
        step("speed", () -> {
            var all = com.retrotech.client.places.ClientPlaces.all();
            for (int i = 0; i < 98; i++) { var p = spot("Площадь").copy(); p.id = 1000 + i; p.name = "p" + i; p.x += 300 + i * 40; statics("com.retrotech.client.places.ClientPlaces", "on", new com.retrotech.places.PlaceNet.One(System.currentTimeMillis(), p)); }
            long t = System.nanoTime();
            for (int i = 0; i < 2000; i++) statics("com.retrotech.client.places.PlaceRadio", "tick", mc);
            LOG.info("SHOTS places speed: {} places, {} us per tick", all.size(), (System.nanoTime() - t) / 2000 / 1000.0);
            for (int i = 0; i < 98; i++) statics("com.retrotech.client.places.ClientPlaces", "on", new com.retrotech.places.PlaceNet.Gone(1000 + i));
        });
        step("delete", () -> { com.retrotech.client.places.ClientPlaces.delete(spot("Церковь")); com.retrotech.client.places.ClientPlaces.delete(spot("Площадь")); });
        wait(2.0, () -> check(java.util.Objects.requireNonNull(gamePath("saves/shots/retrotech/places/songs").toFile().list()).length == 0 && !com.retrotech.client.places.PlaceRadio.audible(), "places: songs are gone with the places"));
    }

    /** Двое: первый ставит музыку, у второго файла нет; потом первый уходит, а музыка играет дальше. */
    private void placesTogether(boolean host) {
        if (host) {
            step("songs", this::songs);
            until("scanned", () -> com.retrotech.client.music.Library.get().tracks.size() == 5, 60, () -> {});
            until("the friend is here", () -> mc.level.players().size() > 1, 300, () -> {});
            wait(8, () -> {
                var p = com.retrotech.client.places.ClientPlaces.create("Площадь");
                p.room = false;
                p.r = 30;
                com.retrotech.client.places.ClientPlaces.pick(p, com.retrotech.client.music.Library.get().tracks.subList(0, 2));
            });
            until("plays", () -> plays("Площадь"), 120, () -> LOG.info("SHOTS net 1 {}", heard()));
            for (int i = 0; i < 5; i++) wait(4, () -> LOG.info("SHOTS net 1 {} clock {}", heard(), com.retrotech.client.places.ClientPlaces.clock()));
            step("deop", () -> mc.player.connection.sendCommand("deop " + mc.level.players().stream().filter(q -> q != mc.player).findFirst().orElseThrow().getGameProfile().getName()));
            wait(16, () -> {
                var f = mc.level.players().stream().filter(q -> q != mc.player).findFirst().orElseThrow();
                check(com.retrotech.client.places.ClientPlaces.all().size() == 1, "net: a player without the right adds nothing");
                com.retrotech.client.places.ClientPlaces.allow(new com.retrotech.places.PlaceNet.Friend(f.getUUID(), f.getGameProfile().getName()), true);
            });
            wait(14, () -> check(spot("Своё") != null && !spot("Своё").ownerName.equals(mc.player.getGameProfile().getName()), "net: an allowed player adds a place"));
            wait(1, () -> LOG.info("SHOTS net 1 leaves: {}", heard()));
        } else {
            step("no songs", () -> { erase(gamePath("paranoid/music")); erase(gamePath("paranoid/places")); com.retrotech.client.music.Library.rescan(); });
            until("hears", () -> plays("Площадь"), 400, () -> LOG.info("SHOTS net 2 {}, files {}", heard(), java.util.Arrays.toString(gamePath("paranoid/places").toFile().list())));
            for (int i = 0; i < 5; i++) wait(4, () -> LOG.info("SHOTS net 2 {} clock {}", heard(), com.retrotech.client.places.ClientPlaces.clock()));
            wait(7, () -> com.retrotech.client.places.ClientPlaces.create("Чужое"));
            wait(4, () -> check(spot("Чужое") == null && !com.retrotech.client.places.ClientPlaces.can(), "net: refused without the right"));
            until("allowed", com.retrotech.client.places.ClientPlaces::can, 60, () -> com.retrotech.client.places.ClientPlaces.create("Своё"));
            wait(3, () -> check(spot("Своё") != null && !com.retrotech.client.places.ClientPlaces.mine(spot("Площадь")), "net: own place only"));
            until("alone", () -> mc.level.players().size() == 1, 120, () -> LOG.info("SHOTS net 2 alone: {}", heard()));
            wait(10, () -> { LOG.info("SHOTS net 2 still: {}", heard()); check(plays("Площадь"), "net: the music plays without its owner: " + heard()); });
        }
        finish();
    }

    private void scrolls() {
        step("many songs", () -> {
            erase(gamePath("paranoid/music"));
            songs();
            try {
                for (int i = 0; i < 45; i++) java.nio.file.Files.copy(gamePath("paranoid/music/Сверчок.ogg"), gamePath("paranoid/music/Песня " + (10 + i) + ".ogg"));
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            for (int i = 0; i < 16; i++) com.retrotech.client.music.Songbook.create("Список " + i);
            for (int i = 0; i < 24; i++) note("Заметка " + i + "\nстрока " + i);
        });
        sit();
        step("in", () -> key(GLFW.GLFW_KEY_ENTER));
        wait(1.2, () -> {
            for (String id : OsScreen.IDS) com.retrotech.client.os.Installed.restore(id);
            com.retrotech.client.music.Library.rescan();
            os().openId("music");
        });
        until("scanned", () -> com.retrotech.client.music.Library.get().tracks.size() == 50, 60, () -> {});
        wait(0.8, () -> quiet(app("music"), "click", 30, 34 + 3 * 15 + 4));
        wheel("music", 250, 200, -1.0, 5, "songs");
        step("click a scrolled song", () -> {
            int off = (int) quiet(field(app("music"), "scroll"), "now");
            quiet(app("music"), "click", 200, 121 + 40);
            check(song(0) == (40 + off) / 12 && off == 140, "the clicked song is the one under the mouse: " + song(0) + ", offset " + off);
        });
        wheel("music", 250, 200, -1.0, 40, "songs_end");
        wheel("music", 30, 200, -1.0, 6, "playlists");
        step("player", () -> quiet(app("music"), "showNow"));
        wait(1.2, () -> shot("sc_now"));
        step("back", () -> quiet(app("music"), "back"));
        step("home page", () -> quiet(app("music"), "click", 30, 38));
        wait(0.6, () -> shot("sc_home"));
        step("close music", () -> os().close(app("music") instanceof com.retrotech.client.os.OsApp a ? a : null));
        for (String id : new String[] {"food", "games"}) {
            wait(0.6, () -> os().openId(id));
            wait(1.0, () -> window(30, 77));
            wait(0.5, () -> {});
            wheel(id, 200, 150, -1.0, id.equals("food") ? 1 : 2, id);
            step("close", this::closeAll);
        }
        wait(0.6, () -> os().openId("notes"));
        wait(1.0, () -> {});
        wheel("notes", (int) 150, 200, -1.0, 3, "notes");
        step("cards", () -> {
            put(app("notes"), "grid", true);
            put(app("notes"), "compactEdit", false);
        });
        wheel("notes", 250, 200, -1.0, 2, "cards");
        step("close", this::closeAll);
        wait(0.6, () -> os().openId("chat"));
        wait(1.5, () -> {
            for (Object o : field(app("chat"), "pop").getClass().getDeclaringClass() == null ? new Object[0] : field(app("chat"), "pop").getClass().getEnumConstants()) if (o.toString().equals("EMOJI")) put(app("chat"), "pop", o);
        });
        wait(0.5, () -> {});
        wheel("chat", 200, 150, -1.0, 3, "emoji");
        step("close", this::closeAll);
        wait(0.6, () -> os().openId("calc"));
        wait(1.0, () -> {
            for (int i = 0; i < 14; i++) ((java.util.Collection<Object>) stat2("os.apps.CalcApp", "HISTORY")).add(new String[] {i + "+" + i, "" + 2 * i});
            put(app("calc"), "historyOpen", true);
        });
        wheel("calc", 60, 100, -1.0, 2, "calc");
        step("close", this::closeAll);
        wait(0.6, () -> os().openId("english"));
        wait(1.0, () -> window(320, 111));
        String[] pages = {"WORDS", "STORIES", "RULE", "CAT", "CAT"};
        int[] tabs = {2, 0, 0, 1, 2};
        for (int i = 0; i < pages.length; i++) {
            int k = i;
            wait(0.4, () -> quiet(app("english"), "show", pages[k], tabs[k], 35 + k, 4));
            wait(0.5, () -> {});
            wheel("english", 250, 150, -1.0, 3, "en" + k);
        }
        step("speed", () -> speed("english list"));
        until("measured", () -> measured, 60, () -> {});
        step("leave", () -> mc.setScreen(null));
        takePhone();
        step("install", () -> {
            for (String id : new String[] {"english", "music", "msgs"}) stat("phone.PhonePrefs", "install", quiet(phone(), "prefs"), "a:" + id);
        });
        wait(1.0, () -> quiet(phone(), "openById", "a:english", 52, 70, 20, 20));
        int[][] taps = {{30, 145}, {50, 145}, {70, 145}, {92, 145}};
        for (int i = 0; i < taps.length; i++) {
            int k = i;
            wait(0.8, () -> tap(taps[k][0], taps[k][1]));
            wait(0.6, () -> {
                for (int j = 0; j < 3; j++) quiet(phone(), "scroll", -1.0);
            });
            wait(0.07, () -> shot("sc_ph" + k + "_mid"));
            wait(0.8, () -> shot("sc_ph" + k));
        }
        step("home", () -> quiet(phone(), "goHome"));
        wait(0.8, () -> {
            var l = new java.util.ArrayList<com.retrotech.client.music.Library.Track>();
            for (int i = 0; i < 12; i++) l.add(new com.retrotech.client.music.Library.Track(gamePath("paranoid/music/a" + i + ".ogg"), "Песня " + i, "Группа " + i, "Альбом " + i, "2001", 1, 100, null, null));
            put2("music.Library", "current", stat("music.Library", "build", l));
            quiet(phone(), "openById", "a:music", 52, 70, 20, 20);
        });
        for (int k = 0; k < 6; k++) {
            wait(0.5, () -> {
                for (int j = 0; j < 3; j++) quiet(phone(), "scroll", -1.0);
            });
            int n = k;
            wait(0.8, () -> shot("sc_lib" + n));
        }
        step("no empty scroll", () -> {
            Object p = quiet(field(phone(), "music"), "page");
            float m = (float) field(p, "max");
            check(m < 260 && (float) field(p, "target") <= m, "the library ends where the albums end: " + m);
        });
        step("away", () -> mc.setScreen(null));
        wait(1, () -> {});
    }

    private static void put2(String cls, String name, Object v) {
        try {
            Field f = Class.forName("com.retrotech.client." + cls).getDeclaredField(name);
            f.setAccessible(true);
            f.set(null, v);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object stat2(String cls, String name) {
        try {
            Field f = Class.forName("com.retrotech.client." + cls).getDeclaredField(name);
            f.setAccessible(true);
            return f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Двое на сервере: первый включает колонку (файлы есть только у него), второй слушает; потом садится за чужой компьютер и перезаходит. */
    private void loudTogether(boolean host) {
        step("account", () -> LOG.info("SHOTS net {} account {}", FRIEND, com.retrotech.client.Account.state()));
        if (host) {
            step("songs", this::songs);
            until("scanned", () -> com.retrotech.client.music.Library.get().tracks.size() == 5, 60, () -> {});
            until("the friend is here", () -> mc.level.players().size() > 1, 300, () -> {});
            wait(12, () -> {
                com.retrotech.client.music.MusicPlayer.play(com.retrotech.client.music.Library.get().tracks, 0);
                com.retrotech.client.music.Loud.toggle();
            });
            wait(14, () -> LOG.info("SHOTS net 1 first song at {}, {}", com.retrotech.client.music.MusicPlayer.positionMs(0), com.retrotech.client.music.Loud.state()));
            step("seek", () -> com.retrotech.client.music.MusicPlayer.seek(0.6));
            wait(12, () -> LOG.info("SHOTS net 1 after the seek {}", com.retrotech.client.music.MusicPlayer.positionMs(0)));
            step("next", com.retrotech.client.music.MusicPlayer::next);
            wait(12, () -> LOG.info("SHOTS net 1 second song {}", com.retrotech.client.music.MusicPlayer.positionMs(0)));
            step("leave the computer", () -> mc.setScreen(null));
            wait(60, () -> LOG.info("SHOTS net 1 account {}", com.retrotech.client.Account.state()));
        } else {
            step("note", () -> note("DRUG"));
            step("leave the computer", () -> mc.setScreen(null));
            until("hears", () -> com.retrotech.client.music.Loud.state().contains("hears"), 300, () -> LOG.info("SHOTS net 2 {}", com.retrotech.client.music.Loud.state()));
            for (int i = 0; i < 9; i++) wait(4, () -> LOG.info("SHOTS net 2 {}", com.retrotech.client.music.Loud.state()));
            until("silence", () -> !com.retrotech.client.music.Loud.state().contains("hears"), 60, () -> LOG.info("SHOTS net 2 silence, notes {}", notes().contains("DRUG")));
            step("the friend's computer", () -> {
                pos = new BlockPos(0, -59, 3);
                mc.player.connection.sendCommand("tp @s 0.5 -60 1.2 0 4");
            });
            wait(2, this::use);
            until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
            wait(6, () -> {
                check((boolean) quiet(field(os(), "lock"), "locked"), "net: the login screen");
                shot("who");
            });
            step("leave", () -> mc.setScreen(null));
            wait(2, () -> {
                var cur = mc.getCurrentServer();
                mc.level.disconnect();
                mc.disconnect(new TitleScreen());
                erase(gamePath("paranoid/worlds"));
                net.minecraft.client.gui.screens.ConnectScreen.startConnecting(new TitleScreen(), mc, net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(cur.ip), cur, false, null);
            });
            until("back on the server", () -> mc.player != null && mc.level != null && com.retrotech.client.Account.state().startsWith("READY"), 120,
                    () -> check(notes().contains("DRUG"), "net: notes came back from the server, " + com.retrotech.client.Account.state()));
        }
        finish();
    }

    private static final String[] PHONE_APPS = {"phone", "msgs", "music", "bank", "notes", "store", "photos", "settings", "cat", "blocks", "bird", "snake", "mines", "sudoku"};

    private void tidy() {
        server("disc in hand", (lv, p) -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RetroGames.DISC_CAKES.get())));
        wait(1.2, this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        wait(6, () -> key(GLFW.GLFW_KEY_ENTER));
        wait(2, () -> click(8, 200));                                  // мимо карточки — закрыть
        step("widgets like on the screenshot", () -> {
            com.retrotech.client.os.Desk.widgets().clear();
            for (Object[] w : new Object[][] {{"clock", 12, 22, 0}, {"day", 116, 22, 0}, {"music", 12, 110, 1}, {"weather", 356, 20, 0}})
                com.retrotech.client.os.Desk.widgets().add(new com.retrotech.client.os.Desk.Widget((String) w[0], (int) w[1], (int) w[2], (int) w[3]));
            com.retrotech.client.os.Desk.changed();
            com.retrotech.client.os.OsDraw.probe = (s, a, b, c, d) -> labels.add(new Label(s, a, b, c, d));
        });
        wait(1.5, () -> clear("next to the weather"));
        look("desk", 0.2);
        step("drag the icon", () -> {
            int[] d = disc();
            pull(d[0] + 28, d[1] + 20, 270, 200);
        });
        wait(0.3, () -> shot("t_desk_drag"));
        step("let go", () -> drop(270, 200));
        wait(0.8, () -> clear("dragged"));
        look("desk_moved", 0.1);
        step("a widget right on top", () -> {
            int[] d = disc();
            pull(400, 60, d[0] + 72, d[1] + 60);
            drop(d[0] + 72, d[1] + 60);
        });
        wait(1.2, () -> clear("under a dropped widget"));
        look("desk_dodge", 0.1);
        step("open the card", () -> {
            int[] d = disc();
            click(d[0] + 28, d[1] + 20);
        });
        look("disc_card", 0.8);
        step("close the card", () -> click(8, 200));
        step("notifications", () -> {
            com.retrotech.client.os.Notifs.PC.clear();
            var shop = OsScreen.ICONS[java.util.Arrays.asList(OsScreen.IDS).indexOf("games")];
            note(OsAtlas.APP_CALENDAR, "Календарь", "Собрание совета деревни", "Завтра в 12:30, не опаздывать, взять с собой карту", 26 * 3600_000L);
            note(OsAtlas.APP_MAIL, "Почта", "Мастер Степан", "Кирка готова, забирай", 3 * 3600_000L);
            note(shop, "Магазин игр", "Магазин игр", "В корзине: Котик-курьер", 59 * 60_000L);
            note(shop, "Магазин игр", "Магазин игр", "В корзине: Кото-ралли", 70_000L);
        });
        step("notification center", () -> quiet(field(os(), "nc"), "toggle"));
        look("notif_center", 1.2);
        step("close it", () -> quiet(field(os(), "nc"), "toggle"));
        step("no widgets", () -> {
            com.retrotech.client.os.Desk.widgets().clear();
            com.retrotech.client.os.Desk.changed();
            for (String id : OsScreen.IDS) com.retrotech.client.os.Installed.restore(id);
        });
        step("ids", () -> {
            java.util.List<Step> after = new java.util.ArrayList<>(steps);
            steps.clear();
            for (String id : OsScreen.IDS) {
                step("open " + id, () -> os().openId(id));
                look("app_" + id, 1.8);
                int inner = id.equals("settings") ? 6 : id.equals("store") ? 5 : 0;           // внутренние страницы
                for (int k = 1; k < inner; k++) {
                    int page = k;
                    step("page", () -> put(app(id), "page", page));
                    look("app_" + id + k, 0.5);
                }
                step("close " + id, () -> {
                    Object ws = field(os(), "windows");
                    for (Object w : new java.util.ArrayList<>((java.util.Collection<?>) field(ws, "stack"))) quiet(ws, "close", w);
                });
                wait(0.6, () -> {});
            }
            steps.addAll(after);
        });
        step("lock", () -> quiet(field(os(), "lock"), "lock"));
        look("lock", 1.5);
        step("away", () -> mc.setScreen(null));
        // телефон
        server("phone in hand", (lv, p) -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("retrotech", "phone")))));
        step("old calls", () -> {
            var l = com.retrotech.client.phone.ClientCalls.recents();
            long now = System.currentTimeMillis();
            l.clear();
            l.add(new com.retrotech.client.phone.ClientCalls.Recent("Kotofey_The_16th", "", 2, now - 20_000, 0));
            l.add(new com.retrotech.client.phone.ClientCalls.Recent("Barsik", "", 1, now - 59 * 60_000L, 754));
            l.add(new com.retrotech.client.phone.ClientCalls.Recent("WWWWWWWWWWWWWWWW", "", 0, now - 23 * 3600_000L, 3599));
        });
        step("own notifications", () -> {                              // у телефона свои уведомления, компьютерных на нём быть не должно
            var pc = com.retrotech.client.os.Notifs.PC.all();
            var phone = com.retrotech.client.os.Notifs.PHONE.all();
            LOG.info("SHOTS notifications: computer {}, phone {}", pc.size(), phone.size());
            if (pc.size() < 4 || !phone.isEmpty()) LOG.error("SHOTS FAILED notifications are shared");
            for (var n : pc) com.retrotech.client.os.Notifs.PHONE.add(n.icon, n.app, n.title, n.body, null);
        });
        wait(1.5, () -> com.retrotech.client.phone.Phone.open(InteractionHand.MAIN_HAND));
        look("phone_lock", 1.6);
        step("two long ones", () -> {
            var all = com.retrotech.client.os.Notifs.PHONE.all();
            var a = all.get(3);
            all.remove(a);
            all.add(0, a);
            put(all.get(1), "at", System.currentTimeMillis() - 12 * 86400_000L);
        });
        look("phone_lock_long", 0.4);
        step("fresh ones", () -> com.retrotech.client.os.Notifs.PHONE.all().forEach(n -> put(n, "at", System.currentTimeMillis())));
        look("phone_lock_fresh", 0.4);
        step("unlock", () -> quiet(phone(), "unlock"));
        step("install everything", () -> {
            try {
                for (Method m : Class.forName("com.retrotech.client.phone.PhonePrefs").getDeclaredMethods()) if (m.getName().equals("install")) {
                    m.setAccessible(true);
                    for (String id : PHONE_APPS) m.invoke(null, quiet(phone(), "prefs"), "a:" + id);
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        look("phone_home", 1.6);
        for (String id : PHONE_APPS) {
            step("phone " + id, () -> quiet(phone(), "openById", "a:" + id, 52, 70, 20, 20));
            look("phone_" + id, 1.4);
            for (int k = 1; id.equals("settings") && k < 5; k++) {
                int page = k;
                step("page", () -> put(field(phone(), "settings"), "page", field(field(phone(), "settings"), "page").getClass().getEnumConstants()[page]));
                look("phone_settings" + k, 0.4);
            }
            step("home", () -> quiet(phone(), "goHome"));
            wait(0.7, () -> {});
        }
        step("control centre", () -> quiet(phone(), "setCc", true));
        look("phone_cc", 0.8);
        step("put the phone away", () -> mc.setScreen(null));
        step("courier", () -> com.retrotech.client.os.OsDraw.probe = null);
        disc("courier", RetroGames.DISC_COURIER);
        wait(2, () -> shot("t_courier"));
    }

    // ------------------------------------------------------------------ «Такси» (нужен мод marshrut)
    private static boolean usd() { return com.retrotech.money.Dollars.on(); }

    /** Наличные в сумке. */
    private static long wallet(ServerPlayer p) {
        try {
            return usd() ? (long) Class.forName("com.citycoins.bank.AtmServer").getMethod("wallet", ServerPlayer.class).invoke(null, p) : 0;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Фотоаппарат: экран, зум, снимок, уведомление, селфи. */
    private void photo() {
        server("camera", (lv, p) -> {
            p.getInventory().clearContent();
            p.getInventory().setItem(p.getInventory().selected, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("retrotech:camera_sakura"))));
            for (int i = 0; i < 9; i++) lv.setBlock(p.blockPosition().offset(-4 + i, i % 3, -9), Blocks.CHERRY_LEAVES.defaultBlockState(), 2);
        });
        wait(1.5, () -> LOG.info("SHOTS in hand {}", mc.player.getMainHandItem()));
        step("aim", () -> mc.options.keyUse.setDown(true));
        wait(0.32, () -> shot("p_raise"));
        look("p_view", 1.2);
        step("zoom", () -> com.retrotech.client.camera.PhotoCam.scroll(1));
        step("zoom", () -> com.retrotech.client.camera.PhotoCam.scroll(1));
        look("p_zoom", 0.6);
        step("click", com.retrotech.client.camera.PhotoCam::click);
        wait(0.05, () -> shot("p_dark"));
        for (int i = 0; i < 4; i++) wait(0.16, () -> shot("p_fly"));
        look("p_done", 1.0);
        step("selfie", com.retrotech.client.camera.PhotoCam::middle);
        look("p_selfie", 1.0);
        step("click", com.retrotech.client.camera.PhotoCam::click);
        wait(0.5, () -> mc.options.keyUse.setDown(false));
        look("p_saved", 1.2);
        step("no chat", () -> mc.gui.getChat().clearMessages(false));
    }

    /** Страница приложения в магазине на телефоне: звёзды и отзывы. */
    private void stars() {
        step("store", () -> quiet(phone(), "openById", "a:store", 52, 70, 20, 20));
        step("page", () -> {
            Object store = field(phone(), "store");
            try {
                for (Object a : (List<?>) get(Class.forName("com.retrotech.client.phone.PhoneStore"), store, "APPS")) if (String.valueOf(quiet(a, "id")).equals("a:bank")) quiet(store, "open", a);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        look("store_top", 1.2);
        for (int i = 0; i < 4; i++) {
            step("scroll", () -> quiet(field(phone(), "store"), "scroll", -5.0));
            look("store_down", 0.7);
        }
        step("home", () -> quiet(phone(), "goHome"));
    }

    private static Object get(Class<?> c, Object o, String name) throws ReflectiveOperationException {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    /** Счёт, копилка, наличные и камни в сумке — глазами сервера. */
    private void purse(String when) {
        server("purse", (lv, p) -> {
            var b = com.retrotech.apps.BankStore.get(p.server).view(p.server, p.getUUID());
            int[] n = new int[4];
            for (int k = 0; k < 4; k++) n[k] = p.getInventory().countItem(com.retrotech.shop.Catalog.CURRENCIES.get(k));
            LOG.info("SHOTS purse {}: account {} savings {} earned {} cash {} items {} txns {}", when, b.balance(), b.savings(), b.earned(), wallet(p), java.util.Arrays.toString(n),
                    b.txns().stream().map(t -> t.id() + ":" + t.kind() + ":" + t.amount() + ">" + t.balance() + (t.note() == null || t.note().isEmpty() ? "" : "'" + t.note() + "'")).toList());
        });
        wait(0.3, () -> {});
    }

    private void nav(String app, int k) { quiet(app(app), "click", 30, (int) field(app(app), "NAV_Y") + (int) field(app(app), "NAV_STEP") * k + 2); }

    @SuppressWarnings("unchecked")
    private void order(String app, int... lines) {
        List<int[]> cart = (List<int[]>) field(app(app), "cart");
        cart.clear();
        for (int i = 0; i < lines.length; i += 2) cart.add(new int[] {lines[i], lines[i + 1]});
        nav(app, 2);
    }

    private void checkout(String app) {
        int[] b = (int[]) quiet(app(app), "checkoutRect");
        quiet(app(app), "click", b[0] + 4, b[1] + 4);
        quiet(app(app), "click", b[0] + 4, b[1] + 4);                  // двойной щелчок — всё равно один заказ
    }

    private void bankDialog(int op, String typed) {
        step("bank dialog", () -> {
            quiet(app("bank"), "openDialog", op);
            for (char c : typed.toCharArray()) quiet(app("bank"), "typed", c);
        });
    }

    private void bankPage(int k) { step("bank page", () -> quiet(app("bank"), "go", ((Object) field(app("bank"), "page")).getClass().getEnumConstants()[k])); }

    /** Нажать на вид доставки в корзине: 0 — обычная, 1 — экспресс. */
    private void express(String app, int k) {
        int[] r = (int[]) quiet(app(app), "deliveryRect", k);
        quiet(app(app), "click", r[0] + 20, r[1] + 6);
    }

    private long ordered;

    private void delivery() {
        server("money", (lv, p) -> {
            p.setGameMode(GameType.SURVIVAL);
            p.server.overworld().setDayTime(5000);
            p.getInventory().clearContent();
            if (usd()) com.retrotech.money.Dollars.refund(p, 150055, "");
            else for (int k = 0; k < 4; k++) p.getInventory().add(new ItemStack(com.retrotech.shop.Catalog.CURRENCIES.get(k), 40));
        });
        wait(1.2, this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        wait(6, () -> key(GLFW.GLFW_KEY_ENTER));
        wait(2, () -> {
            for (String id : OsScreen.IDS) com.retrotech.client.os.Installed.restore(id);
            os().openId("tools");
        });
        wait(1.6, () -> shot("d_home"));
        step("catalog", () -> nav("tools", 1));
        wait(0.8, () -> shot("d_catalog"));
        step("max", () -> os().toggleMaximize((com.retrotech.client.os.OsApp) app("tools")));
        wait(1.0, () -> shot("d_catalog_max"));
        for (String id : new String[] {"food", "games", "settings", "bank", "chat", "music", "notes"}) {
            step("open " + id, () -> { os().openId(id); if (!os().maximized((com.retrotech.client.os.OsApp) app(id))) os().toggleMaximize((com.retrotech.client.os.OsApp) app(id)); });
            wait(1.3, () -> shot("d_max_" + id));
            step("close " + id, () -> os().toggleMaximize((com.retrotech.client.os.OsApp) app(id)));
        }
        step("tools", () -> { os().openId("tools"); if (os().maximized((com.retrotech.client.os.OsApp) app("tools"))) os().toggleMaximize((com.retrotech.client.os.OsApp) app("tools")); });
        step("cart", () -> order("tools", id("stone_pickaxe"), 1, id("iron_axe"), 1, id("arrow"), 2));
        wait(0.8, () -> shot("d_cart"));
        purse("before");
        step("express", () -> express("tools", 1));
        wait(0.5, () -> shot("d_cart_express"));
        step("checkout", () -> { ordered = System.currentTimeMillis(); checkout("tools"); });
        wait(1.2, () -> shot("d_order_express"));
        purse("express paid");
        step("cancel", () -> {
            int[] r = (int[]) statics("com.retrotech.client.os.apps.OrdersView", "cancelRect");
            quiet(app("tools"), "click", r[0] + 4, r[1] + 4);
        });
        wait(0.8, () -> {});
        purse("express cancelled, everything is back");
        step("many", () -> order("tools", id("stone_pickaxe"), 1, id("iron_pickaxe"), 1, id("diamond_pickaxe"), 1, id("golden_sword"), 1, id("bow"), 1, id("arrow"), 9, id("shield"), 1, id("bucket"), 1));
        wait(0.6, () -> shot("d_cart_full"));
        step("does not fit", () -> quiet(app("tools"), "add", id("shears")));
        wait(0.6, () -> shot("d_cart_nofit"));
        step("one", () -> order("tools", id("stone_axe"), 1));
        step("the choice was reset", () -> { if ((boolean) field(app("tools"), "express")) LOG.error("SHOTS FAILED express is still on after an order"); express("tools", 1); });
        step("checkout", () -> { ordered = System.currentTimeMillis(); checkout("tools"); });
        wait(1.5, () -> mc.setScreen(null));
        server("open field", (lv, p) -> p.teleportTo(lv, pos.getX() + 0.5, pos.getY() - 1, pos.getZ() - 9.5, 180, 8));
        until("courier", () -> cat() != null, 40, () -> LOG.info("SHOTS express courier is out after {} s", (System.currentTimeMillis() - ordered) / 1000));
        until("courier is close", () -> look() < 9, 60, () -> shot("d_ride1"));
        until("courier is closer", () -> look() < 5.5, 60, () -> shot("d_ride2"));
        until("courier holds the parcel", () -> look() < 6 && holding(), 60, () -> LOG.info("SHOTS express courier is here after {} s", (System.currentTimeMillis() - ordered) / 1000));
        wait(1.4, () -> shot("d_hold"));
        for (int i = 0; i < 5; i++) {
            int k = i;
            server("around", (lv, p) -> {
                var c = lv.getEntitiesOfClass(com.retrotech.entity.CourierCat.class, p.getBoundingBox().inflate(16)).get(0);
                double a = Math.toRadians(c.yBodyRot + new int[] {0, 60, 130, 200, 300}[k]), r = k == 0 ? 1.2 : 1.4;
                p.getAbilities().flying = p.getAbilities().mayfly = true;
                p.onUpdateAbilities();
                p.teleportTo(lv, c.getX() - Math.sin(a) * r, c.getY() + (k % 2 == 0 ? -0.6 : 0.2), c.getZ() + Math.cos(a) * r, 0, 0);
            });
            wait(0.35, this::look);
            wait(0.1, () -> { look(); shot("d_around" + k); });
        }
        step("take", () -> mc.gameMode.interact(mc.player, cat(), InteractionHand.MAIN_HAND));
        wait(1.2, () -> { look(); shot("d_away"); });
        wait(1.5, () -> LOG.info("SHOTS inventory after the parcel: {}", mc.player.getInventory().items.stream().filter(i -> !i.isEmpty()).toList()));
    }

    private void dollars() {
        server("money", (lv, p) -> {
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            LOG.info("SHOTS dollars {}", usd());
            if (usd() != net.neoforged.fml.ModList.get().isLoaded("city_coins")) LOG.error("SHOTS FAILED dollars are not linked");
            for (int id = 0; id < 49; id++) {
                var e = com.retrotech.shop.Catalog.get(id);
                if (e != null) LOG.info("SHOTS price {} x{} {} of {}", e.key(), e.count(), usd() ? com.retrotech.money.Dollars.text(e.price()) : e.price(), e.currency());
            }
            for (int k = 0; k < 4; k++) p.getInventory().add(new ItemStack(com.retrotech.shop.Catalog.CURRENCIES.get(k), 40));
            if (!usd()) return;
            for (String[] b : new String[][] {{"city_coins:bill_100", "20"}, {"city_coins:bill_20", "7"}, {"city_coins:coin_25c", "9"}}) p.getInventory().add(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(b[0])), Integer.parseInt(b[1])));
            try {                                                       // счёт старого банка в изумрудах, как в мире прошлой версии
                var store = com.retrotech.apps.BankStore.get(p.server);
                store.view(p.server, p.getUUID());
                Object a = ((java.util.Map<?, ?>) field(store, "accounts")).get(p.getUUID());
                put(a, "balance", 70L);
                put(a, "savings", 25L);
            } catch (RuntimeException e) {
                LOG.error("SHOTS FAILED old account", e);
            }
        });
        purse("start");
        wait(1.2, this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        wait(6, () -> key(GLFW.GLFW_KEY_ENTER));
        wait(2, () -> {
            for (String id : OsScreen.IDS) com.retrotech.client.os.Installed.restore(id);
            com.retrotech.client.os.OsDraw.probe = (s, a, b, c, d) -> labels.add(new Label(s, a, b, c, d));
            os().openId("bank");
        });
        look("bank_empty", 1.6);
        purse("old emeralds came back");
        if (usd()) {
            step("cash through the computer is refused", () -> com.retrotech.client.apps.ClientApps.bankOp(1, 0, null, "", pos));
            wait(0.5, () -> {});
            purse("refused deposit");
            server("money at the atm", (lv, p) -> com.retrotech.money.Dollars.refund(p, 150055, ""));
            wait(3.5, () -> {});
        } else {
            bankDialog(1, "35");
            look("bank_deposit", 0.6);
            step("ok", () -> { quiet(app("bank"), "confirm"); quiet(app("bank"), "confirm"); });
        }
        look("bank_home", 1.2);
        purse("after a deposit");
        if (!usd()) {
            bankDialog(2, "15");
            wait(0.5, () -> quiet(app("bank"), "confirm"));
        }
        wait(0.8, () -> {});
        bankDialog(4, usd() ? "300" : "20");
        look("bank_to_savings", 0.5);
        step("ok", () -> quiet(app("bank"), "confirm"));
        bankPage(2);
        look("bank_savings", 1.2);
        purse("after withdraw and savings");
        server("morning", (lv, p) -> p.server.overworld().setDayTime(5000 + 24000 * 3));
        wait(4.5, () -> {});
        purse("three days later");
        look("bank_savings_days", 0.2);
        bankPage(3);
        look("bank_history", 0.8);
        step("detail", () -> quiet(app("bank"), "openDetail", com.retrotech.client.apps.ClientApps.bank().txns().get(0)));
        look("bank_detail", 0.7);
        bankPage(1);
        look("bank_send", 0.8);
        bankPage(0);
        look("bank_home2", 0.8);
        step("shop", () -> os().openId("food"));
        look("food_home", 1.2);
        step("catalog", () -> nav("food", 1));
        look("food_catalog", 0.6);
        step("cart", () -> order("food", 0, 2, 9, 1, 33, 1));
        look("food_cart", 0.6);
        purse("before the order");
        step("checkout", () -> checkout("food"));
        look("food_order", 1.4);
        purse("after the order");
        step("tip", () -> {
            int[] r = (int[]) statics("com.retrotech.client.os.apps.OrdersView", "tipRect", 1);
            quiet(app("food"), "click", r[0] + 4, r[1] + 4);
        });
        look("food_tipped", 0.7);
        purse("after the tip");
        step("cancel", () -> {
            int[] r = (int[]) statics("com.retrotech.client.os.apps.OrdersView", "cancelRect");
            quiet(app("food"), "click", r[0] + 4, r[1] + 4);
        });
        look("food_cancelled", 1.0);
        purse("after a cancel");
        step("tools", () -> os().openId("tools"));
        look("tools_home", 1.2);
        step("catalog", () -> nav("tools", 1));
        look("tools_catalog", 0.6);
        step("cart", () -> order("tools", id("netherite_sword"), 9, id("netherite_pickaxe"), 9, id("diamond_chestplate"), 9, id("arrow"), 1));
        look("tools_cart", 0.6);
        step("too expensive", () -> checkout("tools"));
        look("tools_poor", 0.7);
        purse("a refused order");
        step("card and cash together", () -> order("tools", id(usd() ? "diamond_axe" : "stone_sword"), 2));
        step("checkout", () -> checkout("tools"));
        look("tools_order", 1.3);
        purse("card and cash together");
        step("games", () -> os().openId("games"));
        look("games_shop", 1.4);
        step("disc", () -> order("games", RetroGames.GOODS_RACE, 1, RetroGames.GOODS_LIDS, 1));
        look("games_cart", 1.0);
        step("checkout", () -> checkout("games"));
        wait(1, () -> {});
        purse("games");
        step("rich", () -> {});
        server("rich", (lv, p) -> {
            if (usd()) com.retrotech.money.Dollars.refund(p, 1_234_567_890L, "Приз");
        });
        step("bank", () -> os().openId("bank"));
        bankPage(0);
        look("bank_rich", 4.5);
        step("shop", () -> os().openId("tools"));
        step("cart", () -> nav("tools", 2));
        look("tools_rich", 0.6);
        step("money after shopping", () -> os().openId("bank"));
        step("no panel", () -> put(app("bank"), "detail", null));
        look("bank_after", 0.8);
        step("music", () -> os().openId("music"));
        look("bold", 1.0);
        purse("rich");
        step("leave", () -> mc.setScreen(null));
        server("phone", (lv, p) -> {
            p.getInventory().setItem(p.getInventory().selected, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("retrotech:phone"))));
            p.teleportTo(lv, p.getX(), p.getY(), p.getZ() - 6, 180, 10);
        });
        openPhone();
        step("install", () -> {
            try {
                for (Method m : Class.forName("com.retrotech.client.phone.PhonePrefs").getDeclaredMethods()) if (m.getName().equals("install")) {
                    m.setAccessible(true);
                    for (String id : new String[] {"phone", "msgs", "music", "bank", "notes"}) m.invoke(null, quiet(phone(), "prefs"), "a:" + id);
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        look("phone_home", 1.5);
        step("bank", () -> quiet(phone(), "openById", "a:bank", 52, 70, 20, 20));
        look("phone_bank_rich", 3.5);
        server("less", (lv, p) -> {
            if (usd()) com.retrotech.money.Dollars.pay(p, 1_234_500_000L, "Проверка длинного названия товара");
        });
        look("phone_bank", 3.6);
        step("savings", () -> quiet(field(phone(), "bank"), "startAmount", 4, null, ""));
        step("type", () -> { for (char c : "12.345".toCharArray()) quiet(field(phone(), "bank"), "typed", c); });
        look("phone_amount", 0.6);
        step("send", () -> quiet(field(phone(), "bank"), "send"));
        look("phone_sent", 0.8);
        purse("the end");
        step("home", () -> quiet(phone(), "goHome"));
        stars();
        step("close", () -> mc.setScreen(null));
        photo();
    }

    private static int id(String key) {
        for (int i = 0; i < 49; i++) if (com.retrotech.shop.Catalog.get(i) != null && com.retrotech.shop.Catalog.get(i).key().equals(key)) return i;
        throw new IllegalStateException(key);
    }

    private static Object statics(String cls, String name, Object... args) {
        try {
            for (Method m : Class.forName(cls).getDeclaredMethods()) if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                m.setAccessible(true);
                return m.invoke(null, args);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalStateException(cls + "." + name);
    }

    private static net.minecraft.world.level.block.Block block(String id) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse(id));
    }

    private static Object marshrut(String cls, String method, Class<?>[] types, Object... args) {
        try {
            Method m = Class.forName("com.cityvehicles." + cls).getDeclaredMethod(method, types);
            m.setAccessible(true);
            return m.invoke(null, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static net.minecraft.nbt.CompoundTag taxiState() { return (net.minecraft.nbt.CompoundTag) marshrut("client.TaxiPhone", "state", new Class<?>[0]); }

    private void fake(net.minecraft.nbt.CompoundTag t) { marshrut("client.TaxiPhone", "set", new Class<?>[] {net.minecraft.nbt.CompoundTag.class}, t); }

    private Object taxiApp() { return field(phone(), "taxi"); }

    private String taxiPage() { return String.valueOf(field(taxiApp(), "page")); }

    /** Нажать то, что нарисовано с такой подписью: ищем по последним подписям кадра. */
    private void press(String key, Object... args) {
        String want = com.retrotech.client.os.OsDraw.tr(key, args);
        for (int i = full.size() - 1; i >= 0; i--) if (full.get(i).s().equals(want)) {
            LOG.info("SHOTS press '{}' at {} {}", want, full.get(i).x0() + 2, full.get(i).y0() + 4);
            tap((int) (full.get(i).x0() / 3) + 2, (int) (full.get(i).y0() / 3) + 4);
            return;
        }
        LOG.error("SHOTS FAILED no label '{}'", want);
        shot("no_label");
    }

    private void road(ServerLevel lv, BlockPos o, int len) {
        for (int x = -len; x <= len; x++) for (int z = 0; z < 7; z++) lv.setBlock(o.offset(x, 0, z), (z == 3 && Math.floorMod(x, 4) < 2 ? Blocks.WHITE_CONCRETE : Blocks.BLACK_CONCRETE).defaultBlockState(), 2);
        try {
            Object d = marshrut("world.TaxiData", "get", new Class<?>[] {net.minecraft.server.MinecraftServer.class}, lv.getServer());
            if (!(boolean) d.getClass().getMethod("marked").invoke(d)) d.getClass().getMethod("toggle", net.minecraft.world.level.block.Block.class).invoke(d, Blocks.BLACK_CONCRETE);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void sign(ServerLevel lv, BlockPos b, String id, String name, ServerPlayer p) {
        var bl = block(id);
        lv.setBlock(b, bl.defaultBlockState(), 3);
        bl.setPlacedBy(lv, b, bl.defaultBlockState(), null, ItemStack.EMPTY);
        if (id.endsWith("place")) marshrut("block.PlaceSignBlock", "edit", new Class<?>[] {ServerPlayer.class, BlockPos.class, String.class, int.class}, p, b, name, 1);
    }

    private void openPhone() {
        wait(1.2, () -> com.retrotech.client.phone.Phone.open(InteractionHand.MAIN_HAND));
        wait(1.6, () -> quiet(phone(), "unlock"));
        wait(0.8, () -> {});
    }

    // ------------------------------------------------------------------ автосалон
    private long cents;

    private long card() {
        var srv = mc.getSingleplayerServer();
        return com.retrotech.money.Dollars.balance(srv, srv.getPlayerList().getPlayers().get(0).getUUID());
    }

    private static boolean placing() {
        try {
            return (boolean) Class.forName("com.citygarage.client.Placing").getMethod("on").invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private java.util.List<net.minecraft.world.entity.Entity> garageCars() {
        java.util.List<net.minecraft.world.entity.Entity> l = new java.util.ArrayList<>();
        for (var e : mc.level.entitiesForRendering()) if (e.getClass().getName().equals("com.citygarage.entity.CarEntity")) l.add(e);
        return l;
    }

    /** Место выбрано: щёлкаем, ждём машину и сверяем счёт. */
    private void bring(String name, String car, double x, long price) {
        until("place", () -> mc.screen == null && placing(), 12, () -> {});
        server("look at the ground", (lv, p) -> p.teleportTo(lv, pos.getX() + x, pos.getY() - 1, pos.getZ() - 24, 180, 24));
        wait(1.5, () -> {
            shot(name + "_place");
            cents = card();
            net.minecraft.client.KeyMapping.click(mc.options.keyUse.getKey());
        });
        wait(1.0, () -> {
            shot(name + "_paid");
            LOG.info("SHOTS {} paid {} of {}", name, cents - card(), price);
            if (cents - card() != price) LOG.error("SHOTS FAILED wrong price for {}", name);
        });
        wait(10, () -> {
            shot(name + "_here");
            boolean here = garageCars().stream().anyMatch(e -> e.getType().toString().contains(car));
            LOG.info("SHOTS cars {} here {}", garageCars(), here);
            if (!here) LOG.error("SHOTS FAILED {} has not come", car);
        });
    }

    private void salon() {
        boolean on = com.retrotech.client.cars.CarLink.on();
        LOG.info("SHOTS showroom {} apps {}", on, String.join(" ", OsScreen.IDS));
        if (on != String.join(" ", OsScreen.IDS).contains("cars")) LOG.error("SHOTS FAILED the showroom app");
        if (!on) return;
        server("money", (lv, p) -> {
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.getInventory().setItem(0, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("retrotech", "phone"))));
            com.retrotech.money.Dollars.refund(p, 1_000_000, "test");
        });
        step("labels", () -> com.retrotech.client.os.OsDraw.probe = (s, a, b, c, d) -> labels.add(new Label(s, a, b, c, d)));
        wait(1, this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        until("desktop", () -> !(boolean) quiet(os(), "busy"), 20, () -> {});
        look("cars_desk", 2);
        step("jerks", this::jerks);
        step("open", () -> os().openId("cars"));
        wait(1.5, () -> jerks("showroom opens"));
        look("cars_pc", 0.5);
        String[] ids = {"bumblebee", "bison", "motorcycle", "bicycle"};
        for (int i = 1; i < ids.length; i++) {
            int k = i;
            step("row", () -> {
                try {
                    Object w = call(get(os(), "windows"), "front"), app = get(w, "app");
                    if (k == 1) LOG.info("SHOTS cars before: anim {} pop {} disc {} pick {} size {}", get(w, "anim"), get(get(os(), "shell"), "pop"), get(get(os(), "disc"), "open"), get(app, "pick"), get(app, "w"));
                    window(40, 44 + k * 30 + 10);
                    LOG.info("SHOTS cars row {}: pick {} pop {}", k, get(app, "pick"), get(get(os(), "shell"), "pop"));
                } catch (ReflectiveOperationException e) {
                    LOG.error("SHOTS cars row", e);
                }
            });
            if (i == 1) for (int j = 0; j < 6; j++) wait(0.05, () -> shot("cars_slide"));
            look("cars_pc_" + ids[i], 1);
        }
        step("bumblebee", () -> window(40, 44 + 10));
        wait(0.6, () -> window(126 + 20 * 2 + 5, 36 + (262 - 117) + 25 + 6));
        look("cars_pc_red", 0.8);
        step("paint tab", () -> window(90, 31));
        look("cars_pc_none", 0.8);
        step("buy tab", () -> window(30, 31));
        step("dark", () -> OsConfig.APPEARANCE.set(1));
        look("cars_pc_dark", 1);
        step("light", () -> OsConfig.APPEARANCE.set(0));
        step("bumblebee", () -> window(40, 44 + 10));
        wait(0.6, () -> window(420 - 60, 262 - 16));
        bring("cars_bumblebee", "bumblebee", 0.5, 299000);
        // телефон
        openPhone();
        step("install", () -> {
            try {
                for (Method m : Class.forName("com.retrotech.client.phone.PhonePrefs").getDeclaredMethods()) if (m.getName().equals("install")) {
                    m.setAccessible(true);
                    for (String id : new String[] {"cars", "phone", "bank"}) m.invoke(null, quiet(phone(), "prefs"), "a:" + id);
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        look("cars_phone_icon", 1.2);
        step("app", () -> quiet(phone(), "openById", "a:cars", 52, 70, 20, 20));
        look("cars_phone", 1.4);
        step("scroll", () -> quiet(field(phone(), "app"), "scroll", -8.0));
        look("cars_phone_end", 0.8);
        step("bicycle", () -> tap(60, 138));
        look("cars_phone_bicycle", 1);
        step("colour", () -> tap(8 + 17 + 6, 26 + 58 + 5 + 23 + 6));
        look("cars_phone_bicycle2", 0.6);
        step("buy", () -> tap(60, 148));
        bring("cars_bicycle", "bicycle", -12, 14900);
        openPhone();
        step("app", () -> quiet(phone(), "openById", "a:cars", 52, 70, 20, 20));
        wait(1, () -> press("os.retrotech.cars.back"));                       // телефон помнит страницу — назад к списку
        step("paint", () -> tap(90, 34));
        look("cars_phone_near", 1.2);
        step("first", () -> tap(60, 56));
        look("cars_phone_paint", 1);
        step("other colour", () -> tap(8 + 17 * 2 + 6, 26 + 58 + 5 + 23 + 6));
        wait(0.6, () -> {
            cents = card();
            tap(60, 148);
        });
        look("cars_phone_painted", 0.7);
        wait(0.6, () -> {
            LOG.info("SHOTS paint cost {}", cents - card());
            if (cents - card() != 9900) LOG.error("SHOTS FAILED the paint job was not paid");
        });
        server("poor", (lv, p) -> com.retrotech.money.Dollars.pay(p, com.retrotech.money.Dollars.balance(p.server, p.getUUID()) - 500, "test"));
        step("back", () -> press("os.retrotech.cars.back"));
        step("buy tab", () -> tap(30, 34));
        wait(4, () -> tap(60, 56));
        look("cars_phone_poor", 1);
        step("away", () -> mc.setScreen(null));
        step("labels off", () -> com.retrotech.client.os.OsDraw.probe = null);
        petrol();
    }

    /** Бензин с настоящей картой банка: сколько налито, столько и списано, одной строкой в истории. */
    private void petrol() {
        long[] was = {0};
        Object[] q = {null, null};
        server("petrol", (lv, p) -> {
          try {
            var reg = net.minecraft.core.registries.BuiltInRegistries.ITEM;
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            com.retrotech.money.Dollars.refund(p, 5000, "test");
            BlockPos at = p.blockPosition().offset(4, 0, 0);
            var b = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("city_garage:pump")).defaultBlockState();
            lv.setBlock(at.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
            lv.setBlock(at, b, 3);
            lv.setBlock(at.above(), b.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 3);
            var car = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(net.minecraft.resources.ResourceLocation.parse("city_garage:bumblebee")).create(lv);
            car.getClass().getMethod("place", double.class, double.class, double.class, float.class).invoke(car, at.getX() + 0.5, (double) at.getY(), at.getZ() + 4.0, 0F);
            car.getClass().getMethod("litres", double.class).invoke(car, 20.0);
            lv.addFreshEntity(car);
            q[0] = car;
            q[1] = lv.getBlockEntity(at);
            q[1].getClass().getMethod("buy", ServerPlayer.class, car.getClass()).invoke(q[1], p, car);
            LOG.info("SHOTS petrol without a card: car {}", q[1].getClass().getField("car").getInt(q[1]));
            if (q[1].getClass().getField("car").getInt(q[1]) >= 0) LOG.error("SHOTS FAILED petrol without a card");
            ItemStack card = new ItemStack(reg.get(net.minecraft.resources.ResourceLocation.parse("city_coins:card_classic")));
            @SuppressWarnings("unchecked") var type = (net.minecraft.core.component.DataComponentType<Object>) net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.get(net.minecraft.resources.ResourceLocation.parse("city_coins:card"));
            card.set(type, Class.forName("com.citycoins.bank.CardData").getConstructor(java.util.UUID.class, String.class).newInstance(p.getUUID(), "Test"));
            p.getInventory().setItem(0, card);
            was[0] = com.retrotech.money.Dollars.balance(p.server, p.getUUID());
            q[1].getClass().getMethod("buy", ServerPlayer.class, car.getClass()).invoke(q[1], p, car);
            p.teleportTo(lv, at.getX() + 0.5, at.getY(), at.getZ() - 1.4, 0, 12);
          } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
          }
        });
        wait(2.5, () -> shot("petrol"));
        for (int i = 0; i < 9; i++) wait(1.5, () -> shot("petrol_film"));
        wait(8, () -> shot("petrol_done"));
        server("paid", (lv, p) -> {
            long paid = was[0] - com.retrotech.money.Dollars.balance(p.server, p.getUUID());
            float l;
            try {
                l = (float) q[0].getClass().getMethod("litres").invoke(q[0]);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            LOG.info("SHOTS petrol: litres {} paid {} cents", l, paid);
            if (l < 49.9F || paid != 1500) LOG.error("SHOTS FAILED petrol by card: {} l, {} cents", l, paid);
        });
    }

    private void openTaxi() { step("taxi app", () -> quiet(phone(), "openById", "a:taxi", 52, 70, 20, 20)); }

    private void taxi() {
        BlockPos[] at = new BlockPos[3];
        server("town", (lv, p) -> {
            BlockPos o = p.blockPosition();
            at[0] = o.offset(0, -1, -11);
            at[1] = o.offset(0, 0, -300);
            at[2] = o.offset(140, 0, -4);
            p.setGameMode(GameType.SURVIVAL);
            for (int i = 0; i < 2; i++) {
                BlockPos r = i == 0 ? at[0] : at[1].offset(0, -1, -9);
                p.teleportTo(lv, r.getX() + 0.5, r.getY() + 1, r.getZ() + 9.5, 180, 10);
                road(lv, r, 60);
            }
            sign(lv, at[1], "city_vehicles:taxi_place", "Кафе у моря", p);
            sign(lv, at[1].offset(6, 0, 1), "city_vehicles:stop_sign", "", p);
            for (int i = 0; i < 2; i++) lv.setBlock(at[1].offset(-6 - i, 0, 1), Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.WEST).setValue(net.minecraft.world.level.block.BedBlock.PART,
                    i == 0 ? net.minecraft.world.level.block.state.properties.BedPart.FOOT : net.minecraft.world.level.block.state.properties.BedPart.HEAD), 2);
            p.teleportTo(lv, o.getX() + 0.5, o.getY(), o.getZ() - 2.5, 180, 10);
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("retrotech:phone"))));
            p.getInventory().add(new ItemStack(net.minecraft.world.item.Items.EMERALD, 12));
            var bill = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("city_coins:bill_5"));
            if (bill != net.minecraft.world.item.Items.AIR) p.getInventory().add(new ItemStack(bill, 3));
        });
        step("labels", () -> com.retrotech.client.os.OsDraw.probe = (s, a, b, c, d) -> labels.add(new Label(s, a, b, c, d)));
        openPhone();
        openTaxi();
        look("taxi_store", 1.6);                                          // ещё не скачано — страница в магазине
        step("home", () -> quiet(phone(), "goHome"));
        step("install", () -> {
            try {
                for (Method m : Class.forName("com.retrotech.client.phone.PhonePrefs").getDeclaredMethods()) if (m.getName().equals("install")) {
                    m.setAccessible(true);
                    for (String id : new String[] {"taxi", "phone", "msgs", "music", "bank", "notes"}) m.invoke(null, quiet(phone(), "prefs"), "a:" + id);
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        look("taxi_icon", 1.2);
        openTaxi();
        look("taxi_home", 2.4);
        step("no bed", () -> press("os.retrotech.taxi.home"));
        look("taxi_nobed", 0.6);
        step("stops", () -> tap(67, 101));
        look("taxi_stops", 0.5);
        step("friends", () -> tap(W() - 15, 101));
        look("taxi_friends", 0.5);
        step("places", () -> tap(15, 101));
        // своё место
        step("add", () -> tap(W() - 15, 101));
        wait(2.2, () -> {
            LOG.info("SHOTS here {}", taxiState().getInt("here"));
            if (taxiState().getInt("here") < 0) LOG.error("SHOTS FAILED no road here");
            for (char c : "Моя база".toCharArray()) mc.screen.charTyped(c, 0);
        });
        look("taxi_add", 0.4);
        step("save", () -> press("os.retrotech.taxi.save"));
        wait(1.4, () -> LOG.info("SHOTS places {}", taxiState().getList("places", 10)));
        look("taxi_saved", 0.1);
        step("close to me", () -> press0("Моя база"));
        look("taxi_close", 1.2);
        step("back", () -> mc.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0));
        wait(0.6, () -> {
            for (Label l : java.util.List.copyOf(full)) if (l.s().equals("Моя база")) {
                tap(108, (int) (l.y0() / 3) + 4);
                return;
            }
        });
        look("taxi_edit", 0.8);
        step("back", () -> mc.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0));
        // поиск
        step("search", () -> press("os.retrotech.taxi.where"));
        wait(0.5, () -> { for (char c : "каф".toCharArray()) mc.screen.charTyped(c, 0); });
        look("taxi_search", 0.6);
        step("cafe", () -> press0("Кафе у моря"));
        look("taxi_quote_wait", 0.25);
        until("quote", () -> taxiState().getCompound("quote").getInt("far") >= 0 && taxiState().getCompound("quote").getInt("near") >= 0, 20, () -> LOG.info("SHOTS quote {}", taxiState().getCompound("quote")));
        look("taxi_quote", 0.6);
        step("scroll", () -> quiet(taxiApp(), "scroll", -4.0));
        look("taxi_quote_down", 0.7);
        step("dark", () -> put(quiet(phone(), "prefs"), "appearance", 1));
        look("taxi_quote_dark", 0.5);
        step("light", () -> put(quiet(phone(), "prefs"), "appearance", 0));
        wait(0.4, () -> press("os.retrotech.taxi.order"));
        until("ordered", () -> taxiPage().equals("RIDE"), 10, () -> LOG.info("SHOTS ordered: {}", taxiState().getCompound("ride")));
        for (int i = 0; i < 4; i++) look("taxi_ride", 1.0);
        until("here", () -> taxiState().getCompound("ride").getString("st").equals("here"), 30, () -> {});
        look("taxi_here", 0.8);
        step("away", () -> com.retrotech.client.phone.Phone.close());
        wait(1.4, () -> {
            for (var e : mc.level.entitiesForRendering()) if (e.getType().toString().contains("taxi")) {
                mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, e.position().add(0, 1, 0));
                mc.gameMode.interact(mc.player, e, InteractionHand.MAIN_HAND);
                LOG.info("SHOTS sit, {} blocks away", e.distanceTo(mc.player));
                return;
            }
            LOG.error("SHOTS FAILED no taxi");
        });
        wait(1.0, () -> { shot("taxi_seated"); if (!mc.player.isPassenger()) LOG.error("SHOTS FAILED not seated"); });
        until("driving", () -> (boolean) marshrut("client.TaxiPhone", "riding", new Class<?>[0]), 30, () -> {});
        for (int i = 0; i < 4; i++) wait(2.2, () -> shot("taxi_trip"));
        until("arrived", () -> !(boolean) marshrut("client.TaxiPhone", "riding", new Class<?>[0]), 60, () -> {});
        wait(1.5, () -> shot("taxi_arrived"));
        openPhone();
        until("rate", () -> taxiPage().equals("RATE"), 6, () -> {});
        look("taxi_rate", 0.8);
        step("four stars", () -> tap(W() / 2 - 50 + 70, 98));
        look("taxi_rate4", 0.4);
        step("tip", () -> tap(W() / 2, 129));
        wait(0.3, () -> press("os.retrotech.taxi.done"));
        look("taxi_after", 0.7);
        for (String key : new String[] {"sorry.2", "road.3", "road.4", "mobs.1"}) {   // длинные слова водителя видны целиком
            step("hear", () -> {
                try {
                    var m = Class.forName("com.cityvehicles.client.TaxiPhone").getDeclaredMethod("hear", String.class);
                    m.setAccessible(true);
                    m.invoke(null, net.minecraft.network.chat.Component.translatable("say.city_vehicles." + key).getString());
                } catch (ReflectiveOperationException e) {
                    LOG.error("SHOTS FAILED hear", e);
                }
            });
            look("taxi_words", 0.7);
        }
        server("wallet", (lv, p) -> {
            int n = 0;
            for (var st : p.getInventory().items) if (st.is(net.minecraft.world.item.Items.EMERALD)) n += st.getCount();
            LOG.info("SHOTS emeralds left {} of 12, position {}", n, p.blockPosition().subtract(at[1]));
        });
        // выдуманный город: друзья, просьбы, длинные названия
        step("fake", () -> {
            var t = taxiState().copy();
            var fr = new net.minecraft.nbt.ListTag();
            String me = mc.player.getUUID().toString();
            for (int i = 0; i < 4; i++) {
                var c = new net.minecraft.nbt.CompoundTag();
                c.putString("id", i == 0 ? me : new java.util.UUID(i, i).toString());
                c.putString("name", new String[] {"Barsik", "Kotofey_The_16th", "WWWWWWWWWWWWWWWW", "Murzik"}[i]);
                c.putBoolean("here", i != 3);
                if (i == 0) c.putInt("visit", 2);
                if (i == 0) c.putInt("fetch", 1);
                if (i == 1) c.putInt("fetch", 1);
                fr.add(c);
            }
            t.put("friends", fr);
            var as = new net.minecraft.nbt.ListTag();
            var a = new net.minecraft.nbt.CompoundTag();
            a.putString("id", me);
            a.putString("name", "Kotofey_The_16th");
            a.putBoolean("fetch", true);
            as.add(a);
            t.put("asks", as);
            var pl = t.getList("places", 10);
            String[] n = {"Ферма за рекой у мельницы", "Шахта", "Очень длинное название!!", "Замок", "Маяк"};
            for (int i = 0; i < 5; i++) {
                var c = new net.minecraft.nbt.CompoundTag();
                c.putInt("id", 100 + i);
                c.putString("name", n[i]);
                c.putInt("icon", i + 2);
                c.putInt("far", new int[] {640, 1250, 23400, -2, 90}[i]);
                c.putBoolean("mine", i < 2);
                c.putBoolean("edit", i < 2);
                c.putBoolean("shared", i > 0);
                pl.add(c);
            }
            t.putInt("home", 12400);
            fake(t);
        });
        look("taxi_fake", 0.5);
        step("down", () -> quiet(taxiApp(), "scroll", -3.0));
        look("taxi_fake_down", 0.6);
        step("down", () -> quiet(taxiApp(), "scroll", -20.0));
        look("taxi_fake_end", 0.8);
        step("up", () -> { quiet(taxiApp(), "scroll", 90.0); put(taxiApp(), "tab", 2); });
        look("taxi_fake_friends", 0.8);
        step("no asks", () -> {
            var t = taxiState().copy();
            t.remove("asks");
            fake(t);
        });
        look("taxi_fake_list", 0.5);
        step("friend", () -> press0("Barsik"));
        look("taxi_friend", 0.7);
        step("dark", () -> { put(quiet(phone(), "prefs"), "appearance", 1); quiet(taxiApp(), "back"); });
        look("taxi_dark", 0.8);
        step("queue", () -> {
            var t = taxiState().copy();
            var r = new net.minecraft.nbt.CompoundTag();
            r.putString("st", "queue");
            r.putString("name", "Очень длинное название!!");
            r.putBoolean("payer", true);
            r.putString("who", "Kotofey_The_16th");
            t.put("ride", r);
            fake(t);
        });
        look("taxi_queue_dark", 1.0);
        step("put away", () -> mc.setScreen(null));
        step("probe off", () -> com.retrotech.client.os.OsDraw.probe = null);
    }

    private static int W() { return 124; }

    private void press0(String s) {
        for (int i = full.size() - 1; i >= 0; i--) if (full.get(i).s().equals(s)) {
            tap((int) (full.get(i).x0() / 3) + 2, (int) (full.get(i).y0() / 3) + 4);
            return;
        }
        LOG.error("SHOTS FAILED no label '{}'", s);
    }

    // ------------------------------------------------------------------ «Кото-ралли»
    private Object track() {
        return field(match(), "race");
    }

    private Object myKart() {
        return java.lang.reflect.Array.get(field(track(), "karts"), (int) field(session(), "seat"));
    }

    /** Заезд уже идёт: фишки сняты с тормоза. */
    private boolean racing() {
        return phase("RACE") && (int) field(track(), "tick") > 0;
    }

    /** Место игрока отдать боту: ездит сам, пока снимаем. */
    private void autopilot() {
        Object r = track(), bots = field(r, "bots"), karts = field(r, "karts");
        for (int i = 0; i < 6; i++)
            if (((byte[]) field(r, "kinds"))[i] == 1) java.lang.reflect.Array.set(bots, i, create("race.Bot", r, java.lang.reflect.Array.get(karts, i), 2));
    }

    private void race(int mode, int map, int level, int laps, boolean two) {
        Object m = field(field(match(), "set"), "mode");
        quiet(game(), "jump", m.getClass().getEnumConstants()[mode], map, level, laps, two);
    }

    private void rally() {
        disc("race", RetroGames.DISC_RACE);
        until("intro", () -> phase("INTRO"), 60, () -> {});
        wait(2.4, () -> shot("race_intro"));
        step("skip", () -> key(GLFW.GLFW_KEY_E));
        until("countdown", () -> phase("RACE"), 20, () -> {});
        wait(1.2, () -> shot("race_grid"));
        until("go", this::racing, 20, () -> {});
        float[] at = new float[2];
        step("drive by keys", () -> {
            at[0] = (float) field(myKart(), "x");
            at[1] = (float) field(myKart(), "z");
            down(GLFW.GLFW_KEY_W);
        });
        wait(2.2, () -> {
            down(GLFW.GLFW_KEY_D);
            down(GLFW.GLFW_KEY_SPACE);
        });
        wait(0.5, () -> shot("race_drift"));
        step("where", () -> {
            for (int k : new int[] {GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_SPACE}) up(k);
            double d = Math.hypot((float) field(myKart(), "x") - at[0], (float) field(myKart(), "z") - at[1]);
            LOG.info("SHOTS race drove {} m by keys, speed {}, drift {}", String.format("%.1f", d), field(myKart(), "v"), field(myKart(), "drift"));
            if (d < 6) throw new IllegalStateException("the kart does not drive");
        });
        int[] modes = {1, 3, 2, 1, 4, 5};                            // гонка, рыбный дождь, на вылет, гонка, бомбочка, на время
        for (int i = 0; i < 6; i++) {
            int map = i;
            step("track " + i, () -> {
                jerks();
                race(modes[map], map, 2, 3, false);
            });
            until("go", this::racing, 60, this::autopilot);
            wait(7, () -> shot("race_map" + map));
            step("jerks", () -> jerks("race_map" + map));
            step("speed", () -> speed("race_map" + map));
            until("measured", () -> measured, 60, () -> {});
            wait(6, () -> shot("race_mapb" + map));
        }
        step("two players", () -> race(1, 2, 1, 3, true));
        until("go", this::racing, 60, this::autopilot);
        wait(5, () -> shot("race_duo"));
        step("speed", () -> speed("race_duo"));
        until("measured", () -> measured, 60, () -> {});
        step("short race", () -> race(5, 5, 0, 1, false));           // на время на «Орбите»: медаль, призрак
        until("go", this::racing, 60, this::autopilot);
        until("table", () -> phase("TABLE"), 200, () -> {});
        wait(2.5, () -> shot("race_table"));
        step("next", () -> key(GLFW.GLFW_KEY_E));
        until("podium", () -> "OVER".equals(screen()), 20, () -> {});
        wait(2.0, () -> shot("race_over"));
        step("ghost again", () -> race(5, 5, 0, 1, false));
        until("go", this::racing, 60, this::autopilot);
        wait(3, () -> {
            if (field(quiet(game(), "view"), "ghost") == null) throw new IllegalStateException("no ghost after a finished trial");
            shot("race_ghost");
        });
        step("leave", () -> key(GLFW.GLFW_KEY_ESCAPE));
        wait(0.6, () -> shot("race_pause"));
        step("to menu", () -> click(240, 222));
        until("title", () -> "TITLE".equals(screen()), 10, () -> {});
        wait(1, () -> click(240, 248));
        until("select", () -> "SELECT".equals(screen()), 10, () -> {});
        wait(1.2, () -> click(302, 290));                            // «С друзьями» в одиночном мире: комната с ботами
        until("lobby", () -> "LOBBY".equals(screen()), 5, () -> {});
        wait(1, () -> shot("race_lobby"));
        step("new room", () -> click(338, 281));
        until("room", () -> "ROOM".equals(screen()), 10, () -> {});
        wait(1, () -> shot("race_room"));
        step("start", () -> click(391, 295));
        until("net race", this::racing, 60, () -> drive = true);
        wait(9, () -> shot("race_net"));
        step("net state", this::netState);
        step("pause", () -> {
            drive = false;
            key(GLFW.GLFW_KEY_ESCAPE);
        });
        wait(0.6, () -> click(240, 222));
        until("title", () -> "TITLE".equals(screen()), 10, () -> {});
        step("saved", () -> {
            com.retrotech.client.SaveIo.drain();
            for (String n : new String[] {"games.json", "games_race_ghost.5.txt"}) {
                java.nio.file.Path p = com.retrotech.client.Profile.file(n);
                try {
                    String t = java.nio.file.Files.readString(p);
                    LOG.info("SHOTS saved {}: {} chars, {}", n, t.length(), t.substring(0, Math.min(300, t.length())));
                } catch (java.io.IOException e) {
                    throw new IllegalStateException(e);
                }
            }
        });
        score("race");
    }

    // ------------------------------------------------------------------ «Котоглиш»
    private void icons() {
        step("discs", () -> {});
        server("discs", (lv, p) -> {
            p.getInventory().clearContent();
            BlockPos b = pos.offset(0, -1, -26);
            for (int x = -5; x <= 5; x++) for (int y = -1; y < 5; y++) lv.setBlock(b.offset(x, y, 1), Blocks.WHITE_CONCRETE.defaultBlockState(), 3);
            String[] id = {"cakes", "lids", "granny", "courier", "bombers", "race", "tower", "pinball"};
            float[] yaw = {-55, 35, 125, 65};
            for (int i = 0; i < 8; i++) {
                double a = Math.toRadians(yaw[i % 4]) / 2;
                String cmd = String.format(java.util.Locale.ROOT, "summon minecraft:item_display %.2f %.2f %.2f {item:{id:\"retrotech_games:disc_%s\",count:1},brightness:{sky:15,block:15},transformation:{left_rotation:[0f,%.4ff,0f,%.4ff],right_rotation:[%.4ff,0f,0f,%.4ff],translation:[0f,0f,0f],scale:[1f,1f,1f]}}",
                        b.getX() + 2.4 - (i % 4) * 1.3, b.getY() + (i < 4 ? 2.3 : 0.9), b.getZ() - 0.6, id[i], Math.sin(a), Math.cos(a), Math.sin(i < 4 ? 0.25 : -0.25), Math.cos(0.25));
                lv.getServer().getCommands().performPrefixedCommand(lv.getServer().createCommandSourceStack().withSuppressedOutput(), cmd);
            }
            p.teleportTo(lv, b.getX() + 0.5, b.getY(), b.getZ() - 3.4, 0, 0);
        });
        wait(3, () -> shot("ic_discs"));
        server("disc in hand", (lv, p) -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("retrotech_games", "disc_cakes")))));
        wait(1.2, () -> shot("ic_disc_hand"));
        server("back", (lv, p) -> {
            p.getInventory().clearContent();
            p.teleportTo(lv, pos.getX() + 0.5, pos.getY() - 1, pos.getZ() - 1.8, 0, 4);
        });
        wait(1.5, this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        until("lock or desktop", () -> !(boolean) quiet(os(), "busy"), 20, () -> {});
        wait(5.5, () -> key(GLFW.GLFW_KEY_ENTER));
        step("get everything", () -> {
            for (String id : new String[] {"food", "tools", "music", "tube", "chat", "mail", "notes", "calc", "calendar", "weather", "bank", "photos", "paint", "english", "mines", "sudoku", "tiles", "sweets", "cards", "jigsaw"})
                if (!com.retrotech.client.os.Installed.has(id)) com.retrotech.client.os.Installed.download(id, 1);
        });
        until("all here", () -> com.retrotech.client.os.Installed.has("cards"), 60, () -> {});
        wait(4, () -> shot("ic_dock"));
        step("launchpad", () -> key(GLFW.GLFW_KEY_F4));
        wait(1.2, () -> shot("ic_grid"));
        step("page 2", () -> {
            try {
                quiet(get(os(), "launchpad"), "scroll", -1.0);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        wait(1.4, () -> shot("ic_grid2"));
        step("close", () -> key(GLFW.GLFW_KEY_F4));
        wait(0.8, () -> os().openId("store"));
        wait(1.2, () -> shot("ic_store"));
        for (String id : new String[] {"tiles", "chat"}) {
            step("page " + id, () -> {
                put(app("store"), "detail", id);
                put(app("store"), "scroll", 0F);
                put(app("store"), "scrollTarget", 0F);
            });
            wait(0.9, () -> shot("ic_page_" + id));
        }
        server("disc", (lv, p) -> ((ComputerBlockEntity) lv.getBlockEntity(pos)).setDisc(new ItemStack(RetroGames.DISC_CAKES.get())));
        step("glass", () -> {
            com.retrotech.config.OsConfig.GLASS.set(true);
            com.retrotech.config.OsConfig.GLASS_TINT.set(5);
            window(12, 10);
        });
        step("note", () -> com.retrotech.client.os.Notifs.PC.add(OsAtlas.APP_CALENDAR, "Календарь", "Проверка", "Значок на белой карточке", null));
        wait(1.5, () -> shot("ic_glass_dock"));
        step("launchpad", () -> key(GLFW.GLFW_KEY_F4));
        wait(1.2, () -> shot("ic_glass"));
        step("clear", () -> com.retrotech.config.OsConfig.GLASS_TINT.set(0));
        wait(0.5, () -> shot("ic_glass_clear"));
        step("glass off", () -> com.retrotech.config.OsConfig.GLASS.set(false));
        step("leave the computer", () -> mc.setScreen(null));
        server("phone in hand", (lv, p) -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("retrotech", "phone")))));
        wait(1.5, () -> com.retrotech.client.phone.Phone.open(InteractionHand.MAIN_HAND));
        wait(2.0, () -> quiet(phone(), "unlock"));
        step("install on the phone", () -> {
            try {
                for (Method m : Class.forName("com.retrotech.client.phone.PhonePrefs").getDeclaredMethods()) if (m.getName().equals("install")) {
                    m.setAccessible(true);
                    for (String id : PHONE_APPS) m.invoke(null, quiet(phone(), "prefs"), "a:" + id);
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        wait(1.8, () -> shot("ic_phone"));
        step("glass on the phone", () -> {
            put(quiet(phone(), "prefs"), "glass", true);
            put(quiet(phone(), "prefs"), "tint", 0);
        });
        wait(1.0, () -> shot("ic_phone_glass"));
        step("store", () -> quiet(phone(), "openById", "a:store", 52, 70, 20, 20));
        wait(1.5, () -> shot("ic_phone_store"));
        step("list", () -> {
            quiet(phone(), "press", 93, 149);
            quiet(phone(), "release", 93, 149);
        });
        wait(1.2, () -> shot("ic_phone_store_list"));
    }

    private void english() {
        step("computer", this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        until("lock or desktop", () -> !(boolean) quiet(os(), "busy"), 20, () -> {});
        wait(5.5, () -> key(GLFW.GLFW_KEY_ENTER));
        wait(1.5, () -> os().openId("store"));
        wait(1.0, () -> shot("en_store"));
        step("page", () -> {
            put(app("store"), "detail", "english");
            put(app("store"), "scroll", 0F);
            put(app("store"), "scrollTarget", 0F);
        });
        wait(1.0, () -> shot("en_store_page"));
        step("get", () -> com.retrotech.client.os.Installed.download("english", 3));
        until("installed", () -> com.retrotech.client.os.Installed.has("english"), 20, () -> {});
        wait(0.5, () -> window(12, 10));
        wait(1.0, () -> shot("en_dock"));
        step("open", () -> os().openId("english"));
        wait(1.4, () -> shot("en_hello"));
        step("from zero", () -> window(320, 111));
        wait(1.2, () -> shot("en_home"));
        step("voices", () -> LOG.info("SHOTS voices: {}", quiet(app("english"), "voices")));
        step("first lesson", () -> key(GLFW.GLFW_KEY_ENTER));
        wait(1.2, () -> shot("en_lesson"));
        step("listen", () -> key(GLFW.GLFW_KEY_SPACE));
        wait(0.6, () -> LOG.info("SHOTS sounds playing: {}", mc.getSoundManager().getDebugString()));
        for (int i = 0; i < 70; i++) wait(0.06, () -> {
            if (String.valueOf(quiet(app("english"), "state")).startsWith("task")) quiet(app("english"), "auto", true);
        });
        wait(1.4, () -> shot("en_result"));
        step("speed", () -> speed("english result"));
        until("measured", () -> measured, 60, () -> {});
        step("go on", () -> key(GLFW.GLFW_KEY_ENTER));
        wait(1.0, () -> shot("en_home2"));
        String[] kinds = {"INTRO", "RULE", "PICK_RU", "PICTURE", "HEAR", "TYPE", "SPELL", "PAIRS", "BUILD", "GAP", "LINE", "ASK"};
        int[] units = {1, 40, 34, 1, 50, 33, 1, 48, 66, 75, 91, 14};
        for (int i = 0; i < kinds.length; i++) {
            int k = i;
            step("task " + kinds[i], () -> quiet(app("english"), "task", units[k], kinds[k]));
            wait(0.9, () -> shot("en_" + kinds[k]));
            if (kinds[i].equals("TYPE")) {
                step("type", () -> {
                    os().charTyped('d', 0);
                    os().charTyped('e', 0);
                });
                wait(0.4, () -> shot("en_TYPE_typed"));
            }
            step("answer", () -> quiet(app("english"), "auto", k % 3 > 0));
            wait(0.8, () -> {
                if (!kinds[k].equals("INTRO") && !kinds[k].equals("RULE") && !kinds[k].equals("LINE")) shot("en_" + kinds[k] + "_ans");
            });
        }
        step("speed", () -> speed("english task"));
        until("measured", () -> measured, 60, () -> {});
        String[] pages = {"TOPICS", "WORDS", "STORIES", "STORY", "RULES", "RULE", "GAMES", "CAT", "CAT", "CAT", "CAT", "LEVEL"};
        int[] tabs = {0, 2, 0, 0, 0, 0, 0, 0, 1, 2, 3, 0};
        for (int i = 0; i < pages.length; i++) {
            int k = i;
            step("page " + pages[i], () -> quiet(app("english"), "show", pages[k], tabs[k], 35 + k, 4));
            wait(0.6, () -> shot("en_page_" + pages[k] + tabs[k]));
            if (pages[k].equals("WORDS")) for (int w = 0; w < 3; w++) {      // мышь на слове: перевод остаётся, рядом — как читается
                int n = w;
                step("hover " + w, () -> {
                    int[] r = (int[]) quiet(quiet(field(os(), "windows"), "front"), "rect");
                    mouse(r[0] + 150, r[1] + 95 + n * 42);
                });
                wait(0.4, () -> shot("en_hover" + n));
            }
        }
        for (int i = 0; i < 4; i++) {
            int k = i;
            step("game " + i, () -> quiet(app("english"), "play", k));
            wait(3.0, () -> shot("en_game" + k));
        }
        step("speed", () -> speed("english game"));
        until("measured", () -> measured, 60, () -> {});
        step("slow voice", () -> quiet(app("english"), "say", 20, true));
        step("home", () -> quiet(app("english"), "show", "HOME", 0, 52, 0));
        step("maximize", () -> window(34, 10));
        wait(1.0, () -> shot("en_max"));
        step("speed", () -> speed("english home"));
        until("measured", () -> measured, 60, () -> {});
        step("dark", () -> OsConfig.APPEARANCE.set(1));
        wait(0.8, () -> shot("en_dark"));
        step("dark task", () -> quiet(app("english"), "task", 54, "BUILD"));
        wait(0.8, () -> shot("en_dark_task"));
        step("light", () -> OsConfig.APPEARANCE.set(0));
        step("leave the computer", () -> mc.setScreen(null));
        server("phone in hand", (lv, p) -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("retrotech", "phone")))));
        wait(1.5, () -> com.retrotech.client.phone.Phone.open(InteractionHand.MAIN_HAND));
        wait(2.0, () -> quiet(phone(), "unlock"));
        step("install on the phone", () -> {
            try {
                Class<?> c = Class.forName("com.retrotech.client.phone.PhonePrefs");
                for (Method m : c.getDeclaredMethods()) if (m.getName().equals("install")) {
                    m.setAccessible(true);
                    m.invoke(null, quiet(phone(), "prefs"), "a:english");
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        wait(1.5, () -> shot("en_phone_home"));
        step("phone app", () -> quiet(phone(), "openById", "a:english", 52, 70, 20, 20));
        wait(1.3, () -> shot("en_phone"));
        int[][] taps = {{44, 128}, {62, 144}, {30, 145}, {50, 145}, {70, 145}, {92, 145}, {112, 145}};
        for (int i = 0; i < taps.length; i++) {
            int k = i;
            step("tap " + i, () -> {
                quiet(phone(), "press", taps[k][0], taps[k][1]);
                quiet(phone(), "release", taps[k][0], taps[k][1]);
            });
            wait(1.0, () -> shot("en_phone" + k));
            if (i == 0) {
                step("cross", () -> {
                    quiet(phone(), "press", 8, 19);
                    quiet(phone(), "release", 8, 19);
                });
                wait(0.5, () -> {});
            }
        }
        step("home", () -> quiet(phone(), "goHome"));
        wait(0.8, () -> {});
        step("put the phone away", () -> mc.setScreen(null));
        server("empty hand", (lv, p) -> p.getInventory().clearContent());
        wait(0.5, () -> {});
    }

    // ------------------------------------------------------------------ телефон как вещь
    private static ItemStack phoneItem(String id) {
        return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("retrotech", id)));
    }

    /** Компьютеры всех цветов, повороты, включение и диск; фотоаппарат в руке, у глаза, снаружи, на земле, в рамке и в инвентаре. */
    private void tech() {
        Direction[] ds = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        server("row", (lv, p) -> {
            p.getInventory().clearContent();
            for (int i = 0; i < 5; i++) {
                BlockPos b = pos.offset(-2 + i, 0, 0);
                lv.setBlock(b.below(), Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
                lv.setBlock(b, ModBlocks.COMPUTERS.get(i).get().defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.NORTH).setValue(ComputerBlock.ON, i % 2 == 1), 3);
            }
            for (int i = 0; i < 4; i++) {
                BlockPos b = pos.offset(-3 + i * 2, 0, -7);
                lv.setBlock(b.below(), Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
                lv.setBlock(b, ModBlocks.COMPUTERS.get(i).get().defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, ds[i]), 3);
            }
            p.teleportTo(lv, pos.getX() + 0.5, pos.getY() - 1, pos.getZ() - 2.6, 0, 4);
        });
        step("hud off", () -> mc.options.hideGui = true);
        wait(2.5, () -> shot("t_row"));
        look("t_near", 0.95, -1.15, 28, 18);
        look("t_side", -1.7, -0.9, -58, 14);
        look("t_turns", 0, -4.6, 180, 6);
        server("floor", (lv, p) -> {                                  // на полу и у стены: свет и тени без пятен
            BlockPos f = pos.offset(3, -1, -3);
            lv.setBlock(f, ModBlocks.COMPUTERS.get(2).get().defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.WEST), 3);
            lv.setBlock(f.east(), Blocks.BIRCH_PLANKS.defaultBlockState(), 3);
        });
        look("t_floor", 1.3, -3.4, -75, 42);
        server("disc", (lv, p) -> {
            if (lv.getBlockEntity(pos) instanceof ComputerBlockEntity be) be.setDisc(new ItemStack(RetroGames.DISC_CAKES.get()));
        });
        look("t_disc", 0.2, -0.95, 8, 34);
        server("night", (lv, p) -> lv.setDayTime(18000));
        look("t_night", 0, -2.6, 0, 4);
        server("day", (lv, p) -> { lv.setDayTime(5000); ComputerBlock.ejectDisc(lv, pos, p); p.getInventory().clearContent(); });
        step("hud on", () -> mc.options.hideGui = false);
        look("t_outline", 0, -1.5, 0, 12);
        step("use", this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        until("lock or desktop", () -> !(boolean) quiet(os(), "busy"), 20, () -> {});
        wait(5.5, () -> key(GLFW.GLFW_KEY_ENTER));
        wait(2.0, () -> shot("t_os"));
        step("corners", () -> {                                       // мышь попадает точно в углы экрана
            var w = mc.getWindow();
            double x0 = 1e9, x1 = -1, y0 = 1e9, y1 = -1;
            for (int y = 0; y < w.getGuiScaledHeight(); y++) for (int x = 0; x < w.getGuiScaledWidth(); x++) {
                double[] m = com.retrotech.client.os.MonitorView.mapF(x, y);
                if (m == null) continue;
                x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y);
            }
            LOG.info("SHOTS monitor {}..{} {}..{} of {}x{}", x0, x1, y0, y1, w.getGuiScaledWidth(), w.getGuiScaledHeight());
        });
        step("leave", () -> mc.setScreen(null));
        wait(1.0, () -> {});
        // фотоаппараты
        var cams = com.retrotech.registry.ModItems.CAMERAS;
        server("cameras", (lv, p) -> {
            for (int i = 0; i < 5; i++) {
                p.getInventory().setItem(i, new ItemStack(cams.get(i).get()));
                p.getInventory().setItem(9 + i, new ItemStack(com.retrotech.registry.ModItems.COMPUTERS.get(i).get()));
                p.getInventory().setItem(18 + i, new ItemStack(com.retrotech.registry.ModItems.PHONES.get(i).get()));
                BlockPos b = pos.offset(-2 + i, 2, 0);
                lv.setBlock(b, Blocks.WHITE_CONCRETE.defaultBlockState(), 3);
                var f = new net.minecraft.world.entity.decoration.ItemFrame(lv, b.north(), Direction.NORTH);
                f.setItem(new ItemStack(cams.get(i).get()));
                lv.addFreshEntity(f);
                var e = new net.minecraft.world.entity.item.ItemEntity(lv, pos.getX() - 1.5 + i, pos.getY() - 0.9, pos.getZ() - 1.6, new ItemStack(cams.get(i).get()), 0, 0, 0);
                e.setPickUpDelay(32000);
                lv.addFreshEntity(e);
            }
        });
        look("t_cams", 0, -4.2, 0, -8);
        for (int i = 0; i < 5; i++) {
            int k = i;
            step("slot", () -> mc.player.getInventory().selected = k);
            if (k == 0 || k == 4) wait(1.2, () -> shot("t_cam" + k));
        }
        server("away from the computers", (lv, p) -> p.teleportTo(lv, pos.getX() + 0.5, pos.getY() - 1, pos.getZ() - 2.0, 180, -4));
        wait(0.6, () -> {});
        step("aim", () -> mc.options.keyUse.setDown(true));
        wait(0.14, () -> shot("t_aim1"));
        wait(0.10, () -> shot("t_aim2"));
        wait(1.2, () -> shot("t_aim3"));
        step("from outside", () -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        wait(1.0, () -> shot("t_third_aim"));
        step("lower", () -> mc.options.keyUse.setDown(false));
        wait(1.0, () -> shot("t_third"));
        step("back", () -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        step("computer in hand", () -> mc.player.getInventory().selected = 8);
        server("computer item", (lv, p) -> p.getInventory().setItem(8, new ItemStack(com.retrotech.registry.ModItems.COMPUTERS.get(4).get())));
        wait(1.2, () -> shot("t_comp_hand"));
        server("survival", (lv, p) -> p.setGameMode(GameType.SURVIVAL));
        wait(0.5, () -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
        wait(1.2, () -> shot("t_inventory"));
        step("bigger", () -> { mc.options.guiScale().set(4); mc.resizeDisplay(); });
        wait(1.0, () -> shot("t_inventory4"));
        step("as before", () -> { mc.options.guiScale().set(2); mc.resizeDisplay(); mc.setScreen(null); });
        server("break", (lv, p) -> {
            p.setGameMode(GameType.SURVIVAL);
            int n = 0;
            for (int i = 0; i < 5; i++) if (i != 2) p.gameMode.destroyBlock(pos.offset(-2 + i, 0, 0));
            for (var e : lv.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(5)))
                if (e.getItem().getItem() instanceof net.minecraft.world.item.BlockItem) { n += e.getItem().getCount(); e.discard(); }
            LOG.info("SHOTS broken computers dropped {} of 4", n);
            p.setGameMode(GameType.CREATIVE);
            int own = 0;
            for (var r : lv.getRecipeManager().getRecipes()) if (r.id().getNamespace().equals("retrotech")) own++;
            LOG.info("SHOTS recipes {}", own);
            p.getInventory().clearContent();
        });
    }

    private void look(String name, double x, double z, float yaw, float pitch) {
        server("stand " + name, (lv, p) -> p.teleportTo(lv, pos.getX() + 0.5 + x, pos.getY() - 1, pos.getZ() + 0.5 + z, yaw, pitch));
        wait(1.6, () -> shot(name));
    }

    private void phones() {
        String[] ids = {"phone", "phone_sky", "phone_honey", "phone_cream", "phone_mint"};
        server("place", (lv, p) -> {
            p.getInventory().clearContent();
            for (int i = 0; i < 5; i++) p.getInventory().setItem(i + 1, phoneItem(ids[i]));
            for (int i = 0; i < 5; i++) {
                BlockPos b = pos.offset(-4 + i * 2, 1, -5);
                lv.setBlock(b, Blocks.WHITE_CONCRETE.defaultBlockState(), 3);
                var f = new net.minecraft.world.entity.decoration.ItemFrame(lv, b.south(), net.minecraft.core.Direction.SOUTH);
                f.setItem(phoneItem(ids[i]));
                lv.addFreshEntity(f);
                var e = new net.minecraft.world.entity.item.ItemEntity(lv, b.getX() + 0.5, b.getY() + 1.1, b.getZ() + 0.5, phoneItem(ids[i]), 0, 0, 0);
                e.setPickUpDelay(32000);
                lv.addFreshEntity(e);
            }
            p.teleportTo(lv, pos.getX() + 0.5, pos.getY() + 0.0, pos.getZ() - 1.2, 180, 8);
        });
        wait(2.5, () -> shot("ph_world"));
        for (int i = 0; i < 5; i++) {
            int k = i;
            server("hand " + ids[i], (lv, p) -> p.setItemInHand(InteractionHand.MAIN_HAND, phoneItem(ids[k])));
            wait(1.5, () -> shot("ph_idle" + k));
            step("open", () -> com.retrotech.client.phone.Phone.open(InteractionHand.MAIN_HAND));
            if (k == 0) {
                wait(0.36, () -> shot("ph_opening"));
            }
            wait(1.8, () -> quiet(phone(), "unlock"));
            wait(1.6, () -> shot("ph_open" + k));
            if (k == 0) {
                step("home button", () -> {
                    var w = mc.getWindow();
                    int gw = w.getGuiScaledWidth(), gh = w.getGuiScaledHeight(), x0 = 9999, x1 = -1, y0 = 9999, y1 = -1;
                    for (int y = 0; y < gh; y++) for (int x = 0; x < gw; x++) if (com.retrotech.client.phone.PhoneView.overButton(x, y)) {
                        x0 = Math.min(x0, x);
                        x1 = Math.max(x1, x);
                        y0 = Math.min(y0, y);
                        y1 = Math.max(y1, y);
                    }
                    LOG.info("SHOTS home button {}..{} {}..{} of {}x{}", x0, x1, y0, y1, gw, gh);
                    homeX = (x0 + x1) / 2;
                    homeY = (y0 + y1) / 2;
                    quiet(phone(), "openById", "a:settings", 52, 70, 20, 20);
                });
                wait(1.2, () -> {
                    LOG.info("SHOTS app before {}", field(phone(), "app"));
                    shot("ph_app");
                });
                step("press home", () -> {
                    mc.screen.mouseClicked(homeX, homeY, 0);
                    mc.screen.mouseReleased(homeX, homeY, 0);
                });
                wait(1.2, () -> LOG.info("SHOTS app after {}", field(phone(), "app")));
                step("from outside", () -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
                wait(1.0, () -> shot("ph_third_open"));
                step("back", () -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
            }
            step("close", com.retrotech.client.phone.Phone::close);
            until("closed", () -> mc.screen == null, 10, () -> {});
        }
        step("from outside", () -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        wait(1.0, () -> shot("ph_third"));
        step("back", () -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        server("night", (lv, p) -> lv.setDayTime(18000));
        step("note", () -> com.retrotech.client.os.Notifs.PHONE.add(OsAtlas.APP_CALENDAR, "Календарь", "Проверка", "Лампочка на крышке", null));
        wait(2.0, () -> shot("ph_night"));
        step("open", () -> com.retrotech.client.phone.Phone.open(InteractionHand.MAIN_HAND));
        wait(2.0, () -> shot("ph_night_open"));
        step("close", com.retrotech.client.phone.Phone::close);
        until("closed", () -> mc.screen == null, 10, () -> {});
        step("inventory", () -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
        wait(1.2, () -> shot("ph_inventory"));
        step("close", () -> mc.setScreen(null));
        wait(0.5, () -> {});
    }

    private int homeX, homeY;

    // ------------------------------------------------------------------ «Пазлы»
    private void getJigsaw() {
        step("get", () -> com.retrotech.client.os.Installed.download("jigsaw", 2));
        until("installed", () -> com.retrotech.client.os.Installed.has("jigsaw"), 20, () -> {});
        wait(0.5, () -> os().openId("jigsaw"));
    }

    private String jig() {
        return String.valueOf(quiet(app("jigsaw"), "state"));
    }

    private void jigsaw() {
        step("screenshot for a puzzle", () -> net.minecraft.client.Screenshot.grab(mc.gameDirectory, mc.getMainRenderTarget(), c -> {}));
        wait(1.0, () -> {});
        step("computer", this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        until("lock or desktop", () -> !(boolean) quiet(os(), "busy"), 20, () -> {});
        wait(5.5, () -> key(GLFW.GLFW_KEY_ENTER));
        wait(1.5, () -> os().openId("store"));
        step("page", () -> {
            put(app("store"), "detail", "jigsaw");
            put(app("store"), "scroll", 0F);
            put(app("store"), "scrollTarget", 0F);
        });
        wait(1.0, () -> shot("jw_store"));
        getJigsaw();
        wait(2.0, () -> shot("jw_pics"));
        step("speed", () -> speed("jigsaw pictures"));
        until("measured", () -> measured, 60, () -> {});
        step("down", () -> quiet(app("jigsaw"), "scroll", 300));
        wait(0.6, () -> shot("jw_pics2"));
        for (String q : new String[] {"PHOTOS", "DAY", "FRIENDS", "DONE"}) {
            step("page " + q, () -> quiet(app("jigsaw"), "page", q));
            wait(1.2, () -> shot("jw_" + q));
        }
        step("page PHOTOS", () -> quiet(app("jigsaw"), "page", "PHOTOS"));
        wait(1.5, () -> window(150, 95));
        until("photo is cut", () -> jig().contains("ready true"), 20, () -> {});
        for (int i = 0; i < 9; i++) wait(0.15, () -> quiet(app("jigsaw"), "step"));
        wait(0.8, () -> shot("jw_photo"));
        String[] pic = {"b:city", "b:reef", "b:start", "b:neon", "b:granny"};
        int[] put = {4, 9, 26, 50, 70}, loose = {2, 3, 5, 6, 7};
        for (int i = 0; i < 5; i++) {
            int k = i;
            step("table " + i, () -> quiet(app("jigsaw"), "play", pic[k], k, put[k], loose[k]));
            until("cut", () -> jig().contains("ready true"), 20, () -> {});
            wait(0.8, () -> shot("jw_table" + k));
        }
        step("speed", () -> speed("jigsaw table 150"));
        until("measured", () -> measured, 60, () -> {});
        step("murr", () -> quiet(app("jigsaw"), "murr"));
        wait(1.0, () -> shot("jw_murr"));
        step("small", () -> quiet(app("jigsaw"), "play", "b:pinball", 0, 0, 0));
        until("cut", () -> jig().contains("ready true"), 20, () -> {});
        for (int i = 0; i < 12; i++) wait(0.25, () -> quiet(app("jigsaw"), "step"));
        until("done", () -> jig().contains("12/12"), 10, () -> {});
        wait(0.8, () -> shot("jw_done1"));
        wait(1.4, () -> shot("jw_done2"));
        step("hang", () -> quiet(app("jigsaw"), "hang"));
        wait(1.0, () -> shot("jw_hung"));
        step("in the bag", () -> LOG.info("SHOTS bag {}", mc.player.getInventory().items.stream().filter(q -> !q.isEmpty()).map(q -> q.getHoverName().getString()).toList()));
        step("invite", () -> {
            quiet(app("jigsaw"), "play", "b:balloons", 2, 10, 4);
            quiet(app("jigsaw"), "invite");
        });
        until("on the server", () -> jig().contains("net true ") && jig().contains("ready true"), 20, () -> {});
        for (int i = 0; i < 6; i++) wait(0.3, () -> quiet(app("jigsaw"), "step"));
        wait(0.8, () -> {
            LOG.info("SHOTS jigsaw {}", jig());
            shot("jw_net");
        });
        step("dark", () -> OsConfig.APPEARANCE.set(1));
        step("table", () -> quiet(app("jigsaw"), "play", "b:moonlit", 2, 20, 5));
        wait(1.5, () -> shot("jw_dark"));
        step("page", () -> quiet(app("jigsaw"), "page", "PICS"));
        wait(1.5, () -> shot("jw_dark_pics"));
        step("light", () -> OsConfig.APPEARANCE.set(0));
        step("leave the computer", () -> mc.setScreen(null));
        server("wall", (lv, p) -> {
            BlockPos b = pos.offset(0, 0, -26);
            for (int x = -8; x <= 8; x++) for (int y = -1; y < 7; y++) lv.setBlock(b.offset(x, y, 0), Blocks.WHITE_CONCRETE.defaultBlockState(), 3);
            for (int y = 0; y < 3; y++) for (int z = 1; z < 4; z++) lv.setBlock(b.offset(8, y, z), Blocks.OAK_PLANKS.defaultBlockState(), 3);
            String[] id = {"b:city", "b:reef", "b:neon", "b:winter", "b:picnic"};
            int[][] at = {{-5, 1, 0}, {-1, 1, 0}, {3, 1, 0}, {-3, 4, 0}, {6, 4, 0}};
            for (int i = 0; i < 5; i++) hangUp(lv, p, b.offset(at[i][0], at[i][1], 0), net.minecraft.core.Direction.SOUTH, id[i], i);
            hangUp(lv, p, b.offset(8, 1, 2), net.minecraft.core.Direction.WEST, "b:beach", 2);
            for (var e : lv.getEntitiesOfClass(com.retrotech.jigsaw.PictureEntity.class, p.getBoundingBox().inflate(80))) LOG.info("SHOTS picture {} {} {}", e.picture().pic(), e.wide(), e.getBoundingBox());
            p.setItemInHand(InteractionHand.MAIN_HAND, com.retrotech.jigsaw.PictureItem.of(com.retrotech.registry.ModItems.PICTURE.get(), new com.retrotech.jigsaw.Picture("b:pinball", "Мурбол", 2, 7)));
            p.teleportTo(lv, b.getX() + 0.5, b.getY(), b.getZ() + 7.5, 180, -8);
        });
        wait(3.0, () -> shot("jw_wall"));
        server("bigger", (lv, p) -> {
            p.setShiftKeyDown(true);
            for (var e : lv.getEntitiesOfClass(com.retrotech.jigsaw.PictureEntity.class, p.getBoundingBox().inflate(80))) if (e.picture().pic().equals("b:reef") || e.picture().pic().equals("b:picnic")) {
                e.interact(p, InteractionHand.MAIN_HAND);
                LOG.info("SHOTS resized {} {} {}", e.picture().pic(), e.wide(), e.survives());
            }
            p.setShiftKeyDown(false);
        });
        wait(1.5, () -> shot("jw_wall2"));
        server("closer", (lv, p) -> p.teleportTo(lv, pos.getX() + 5.5, pos.getY(), pos.getZ() - 23.2, 250, 0));
        wait(1.5, () -> shot("jw_side"));
        server("break", (lv, p) -> {
            for (var e : lv.getEntitiesOfClass(com.retrotech.jigsaw.PictureEntity.class, p.getBoundingBox().inflate(80))) if (e.picture().pic().equals("b:beach")) e.hurt(lv.damageSources().generic(), 1);
            LOG.info("SHOTS dropped {}", lv.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(30)).stream().map(e -> e.getItem().getHoverName().getString()).toList());
        });
        step("inventory", () -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
        wait(1.2, () -> shot("jw_inventory"));
        step("close", () -> mc.setScreen(null));
        server("phone in hand", (lv, p) -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("retrotech", "phone")))));
        wait(1.5, () -> com.retrotech.client.phone.Phone.open(InteractionHand.MAIN_HAND));
        wait(2.0, () -> quiet(phone(), "unlock"));
        step("install on the phone", () -> {
            try {
                Class<?> c = Class.forName("com.retrotech.client.phone.PhonePrefs");
                for (Method m : c.getDeclaredMethods()) if (m.getName().equals("install")) {
                    m.setAccessible(true);
                    m.invoke(null, quiet(phone(), "prefs"), "a:jigsaw");
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        wait(1.5, () -> shot("jw_phone_home"));
        step("phone app", () -> quiet(phone(), "openById", "a:jigsaw", 52, 70, 20, 20));
        wait(1.8, () -> shot("jw_phone"));
        for (String q : new String[] {"PHOTOS", "DAY", "DONE"}) {
            step("page " + q, () -> quiet(field(phone(), "jigsaw"), "page", q));
            wait(1.2, () -> shot("jw_phone_" + q));
        }
        int[] many = {5, 25, 60};
        for (int i = 0; i < 3; i++) {
            int k = i;
            step("phone table " + i, () -> quiet(field(phone(), "jigsaw"), "show", pic[k], k + 1, many[k]));
            wait(1.6, () -> shot("jw_phone_table" + k));
        }
        step("magnifier", () -> {
            quiet(phone(), "press", 107, 147);
            quiet(phone(), "release", 107, 147);
        });
        wait(1.5, () -> shot("jw_phone_zoom"));
        step("solved", () -> quiet(field(phone(), "jigsaw"), "show", "b:winter", 1, 99));
        wait(2.5, () -> shot("jw_phone_done"));
        step("home", () -> quiet(phone(), "goHome"));
        wait(0.8, () -> {});
        step("put the phone away", () -> mc.setScreen(null));
        server("empty hand", (lv, p) -> p.getInventory().clearContent());
        wait(0.5, () -> {});
    }

    private static void hangUp(ServerLevel lv, ServerPlayer p, BlockPos on, net.minecraft.core.Direction side, String pic, int size) {
        ItemStack s = com.retrotech.jigsaw.PictureItem.of(com.retrotech.registry.ModItems.PICTURE.get(), new com.retrotech.jigsaw.Picture(pic, "", size, 11));
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(on), side, on, false);
        LOG.info("SHOTS hang {} {}", pic, s.getItem().useOn(new net.minecraft.world.item.context.UseOnContext(lv, p, InteractionHand.MAIN_HAND, s, hit)));
    }

    /** Вдвоём за одним столом: первый зовёт, второй подсаживается, ставят по очереди до конца. */
    private void jigsawTogether(boolean host) {
        getJigsaw();
        if (host) {
            step("own picture", () -> quiet(app("jigsaw"), "own", 1));
            until("cut", () -> jig().contains("ready true"), 60, () -> {});
            wait(1, () -> quiet(app("jigsaw"), "invite"));
        } else {
            until("table is listed", () -> (boolean) quiet(app("jigsaw"), "joinFirst"), 400, () -> {});
        }
        until("at the table", () -> jig().contains("net true ") && jig().contains("ready true"), 60, () -> {});
        until("both here", () -> jig().endsWith("who 2"), 400, () -> {});
        wait(2, () -> quiet(app("jigsaw"), "carry"));
        wait(1.5, () -> shot("jw_two"));
        for (int i = 0; i < 24; i++) wait(host ? 0.8 : 1.0, () -> quiet(app("jigsaw"), "step"));
        until("done", () -> jig().contains("24/24"), 60, () -> {});
        wait(2, () -> {
            LOG.info("SHOTS net {} FINAL {} {}", FRIEND, jig(), quiet(app("jigsaw"), "scores"));
            shot("jw_two_done");
        });
        step("hang", () -> quiet(app("jigsaw"), "hang"));
        wait(1.5, () -> LOG.info("SHOTS net bag {}", mc.player.getInventory().items.stream().filter(q -> !q.isEmpty()).map(q -> q.getHoverName().getString()).toList()));
        wait(host ? 12 : 2, () -> {});
        finish();
    }

    // ------------------------------------------------------------------ «2048», «Сладкий ряд» и «Котынка»
    private void casual() {
        step("computer", this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        until("lock or desktop", () -> !(boolean) quiet(os(), "busy"), 20, () -> {});
        wait(5.5, () -> key(GLFW.GLFW_KEY_ENTER));
        wait(1.5, () -> os().openId("store"));
        for (String id : new String[] {"tiles", "sweets", "cards"}) {
            wait(0.8, () -> {
                put(app("store"), "detail", id);
                put(app("store"), "scroll", 0F);
                put(app("store"), "scrollTarget", 0F);
            });
            wait(1.0, () -> shot("cs_page_" + id));
            step("get " + id, () -> com.retrotech.client.os.Installed.download(id, 3));
            until("installed " + id, () -> com.retrotech.client.os.Installed.has(id), 20, () -> {});
        }
        step("close the store", () -> window(12, 10));
        wait(1.0, () -> shot("cs_dock"));
        step("2048", () -> os().openId("tiles"));
        wait(1.4, () -> shot("cs_tiles_menu"));
        step("classic", () -> quiet(table("Tiles"), "play", 0, true));
        for (int i = 0; i < 260; i++) wait(0.02, () -> {
            Object b = field(table("Tiles"), "b");
            if ((boolean) quiet(b, "stuck")) return;
            int d = (int) quiet(b, "advise");
            if (d >= 0) quiet(table("Tiles"), "shift", d);
        });
        int[] was = {0};
        wait(0.8, () -> was[0] = (int) field(field(table("Tiles"), "b"), "moves"));
        for (int k : new int[] {GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_DOWN}) wait(0.5, () -> key(k));
        wait(0.5, () -> {
            if ((int) field(field(table("Tiles"), "b"), "moves") == was[0]) throw new IllegalStateException("arrows do not move the tiles");
        });
        wait(0.8, () -> shot("cs_tiles_play"));
        step("speed", () -> speed("tiles"));
        until("measured", () -> measured, 60, () -> {});
        step("close", () -> window(12, 10));
        wait(0.8, () -> os().openId("sweets"));
        wait(1.4, () -> shot("cs_sweets_menu"));
        step("level", () -> quiet(table("Sweets"), "play", 11, true));
        wait(2.0, () -> shot("cs_sweets_start"));
        for (int i = 0; i < 6; i++) {
            until("calm", () -> "IDLE".equals(String.valueOf(field(table("Sweets"), "phase"))) || "DONE".equals(String.valueOf(field(table("Sweets"), "phase"))), 20, () -> {
                int[] m = (int[]) quiet(field(table("Sweets"), "b"), "best", true);
                if (m != null) quiet(table("Sweets"), "swap", m[0], m[1]);
            });
            int k = i;
            wait(0.45, () -> {
                if (k % 2 == 0) shot("cs_sweets_move" + k);
            });
        }
        step("speed", () -> speed("sweets"));
        until("measured", () -> measured, 60, () -> {});
        step("maximize", () -> window(34, 10));
        wait(1.0, () -> shot("cs_sweets_max"));
        step("back to the size", () -> window(34, 10));
        wait(0.8, () -> window(12, 10));
        wait(0.8, () -> os().openId("cards"));
        wait(1.4, () -> shot("cs_cards_menu"));
        step("deal", () -> quiet(table("Cards"), "play", 0, true));
        wait(2.0, () -> shot("cs_cards_deal"));
        for (int i = 0; i < 46; i++) wait(0.05, () -> {
            Object b = field(table("Cards"), "b");
            int[] m = (int[]) quiet(b, "hint");
            if (m == null) return;
            if (m[2] == 0) quiet(table("Cards"), "deal");
            else quiet(b, "move", m[0], m[1], m[2]);
        });
        wait(1.0, () -> shot("cs_cards_play"));
        step("speed", () -> speed("cards"));
        until("measured", () -> measured, 60, () -> {});
        step("leave the computer", () -> mc.setScreen(null));
        wait(1.0, () -> LOG.info("SHOTS puzzles.txt: {}", puzzleFile()));
        server("phone in hand", (lv, p) -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("retrotech", "phone")))));
        wait(1.5, () -> com.retrotech.client.phone.Phone.open(InteractionHand.MAIN_HAND));
        wait(2.0, () -> quiet(phone(), "unlock"));
        step("install on the phone", () -> {
            try {
                Class<?> c = Class.forName("com.retrotech.client.phone.PhonePrefs");
                for (Method m : c.getDeclaredMethods()) if (m.getName().equals("install")) {
                    m.setAccessible(true);
                    for (String id : new String[] {"tiles", "sweets", "cards"}) m.invoke(null, quiet(phone(), "prefs"), "a:" + id);
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        wait(1.5, () -> shot("cs_phone_home"));
        for (String id : new String[] {"tiles", "sweets", "cards"}) {
            String cls = id.equals("tiles") ? "Tiles" : id.equals("sweets") ? "Sweets" : "Cards";
            step("phone " + id, () -> quiet(phone(), "openById", "a:" + id, 52, 70, 20, 20));
            wait(1.3, () -> shot("cs_phone_" + id));
            step("play", () -> quiet(table(cls), "play", id.equals("sweets") ? 11 : 0, false));
            wait(2.0, () -> shot("cs_phone_" + id + "_play"));
            step("home", () -> quiet(phone(), "goHome"));
            wait(0.8, () -> {});
        }
        step("put the phone away", () -> mc.setScreen(null));
        server("empty hand", (lv, p) -> p.getInventory().clearContent());
        wait(0.5, () -> {});
    }

    // ------------------------------------------------------------------ «Башня котиков» и «Мурбол»
    private Object builder, builderOf;
    private int builderWit = 2;
    private long builtAt;

    /** Котиков роняет бот — как это сделал бы игрок. */
    private void builder() {
        long now = System.nanoTime();
        float d = Math.min(0.1F, (now - builtAt) / 1e9F);
        builtAt = now;
        Object g = game();
        if (g == null || !"RUN".equals(screen())) return;
        String c = g.getClass().getName();
        if (c.contains(".tower.")) {
            Object m = quiet(g, "match");
            if (builderWit < 0 || !"PLAY".equals(String.valueOf(field(m, "phase")))) return;
            if (builderOf != m) {
                builderOf = m;
                builder = create("tower.Bot", builderWit, 77L + FRIEND);
            }
            quiet(builder, "step", ((Object[]) field(m, "towers"))[(int) quiet(g, "seat")], d);
        } else if (c.contains(".pinball.")) {
            Object r = quiet(g, "rules");
            if (builderWit < 0) return;
            if (builderOf != r) {
                builderOf = r;
                builder = create("pinball.Auto", 5L, 0.95F);
            }
            quiet(builder, "step", field(r, "t"), d);
        }
    }

    private Object myTower() {
        return ((Object[]) field(quiet(game(), "match"), "towers"))[(int) quiet(game(), "seat")];
    }

    private void tower() {
        step("hands off", () -> builderWit = -1);
        disc("tower", RetroGames.DISC_TOWER);
        until("go", () -> phase("PLAY"), 20, () -> {});
        wait(0.6, () -> key(GLFW.GLFW_KEY_SPACE));
        wait(1.2, () -> {
            if ((int) field(myTower(), "placed") + (int) field(myTower(), "lost") < 1) throw new IllegalStateException("space does not drop the cat");
            shot("tower_first");
            builderWit = 2;
        });
        for (int m : new int[] {15, 40, 80, 125}) {
            until("metres " + m, () -> (int) quiet(myTower(), "metres") >= m || !"RUN".equals(screen()), 260, () -> shot("tower_" + m));
            step("speed", () -> speed("tower_" + m));
            until("measured", () -> measured, 60, () -> {});
        }
        step("clumsy", () -> builderWit = -1);
        for (int i = 0; i < 16; i++) wait(0.8, () -> {
            if ("RUN".equals(screen())) key(GLFW.GLFW_KEY_SPACE);
        });
        wait(0.3, () -> shot("tower_fall"));
        for (int i = 0; i < 60; i++) wait(0.5, () -> {
            if ("RUN".equals(screen())) key(GLFW.GLFW_KEY_SPACE);
        });
        until("over", () -> "OVER".equals(screen()), 30, () -> {});
        wait(1.5, () -> shot("tower_over"));
        step("race", () -> {
            builderWit = 1;
            quiet(game(), "jump", 2, 3, 1);
        });
        wait(22, () -> shot("tower_race"));
        step("speed", () -> speed("tower_race"));
        until("measured", () -> measured, 60, () -> {});
        step("two players", () -> quiet(game(), "jump", 3, 1, 1));
        wait(14, () -> shot("tower_duo"));
        step("speed", () -> speed("tower_duo"));
        until("measured", () -> measured, 60, () -> {});
        step("pause", () -> key(GLFW.GLFW_KEY_ESCAPE));
        wait(0.6, () -> shot("tower_pause"));
        step("to menu", () -> click(240, 222));
        until("title", () -> "TITLE".equals(screen()), 10, () -> {});
        wait(1, () -> click(240, 248));
        until("select", () -> "SELECT".equals(screen()), 10, () -> {});
        wait(0.8, () -> click(200, 263));
        until("lobby", () -> "LOBBY".equals(screen()), 5, () -> {});
        wait(1, () -> shot("tower_lobby"));
        step("new room", () -> click(330, 280));
        until("room", () -> "ROOM".equals(screen()), 10, () -> {});
        wait(1, () -> shot("tower_room"));
        step("leave the room", () -> key(GLFW.GLFW_KEY_ESCAPE));
        wait(0.6, () -> key(GLFW.GLFW_KEY_ESCAPE));
        wait(0.6, () -> key(GLFW.GLFW_KEY_ESCAPE));
        until("title", () -> "TITLE".equals(screen()), 10, () -> {});
        score("tower");
    }

    private void pinball() {
        step("hands off", () -> builderWit = -1);
        disc("pinball", RetroGames.DISC_PINBALL);
        wait(2.4, () -> shot("pinball_wait"));
        step("hold space", () -> down(GLFW.GLFW_KEY_SPACE));
        wait(0.7, () -> shot("pinball_pull"));
        step("let go", () -> up(GLFW.GLFW_KEY_SPACE));
        wait(0.8, () -> {
            if (quiet(field(rules(), "t"), "waiting") != null) throw new IllegalStateException("the ball was not launched");
            down(GLFW.GLFW_KEY_LEFT);
            down(GLFW.GLFW_KEY_RIGHT);
        });
        wait(0.2, () -> {
            float[] a = (float[]) field(field(rules(), "t"), "angle");
            if (a[0] < 0.4F || a[1] < 0.4F) throw new IllegalStateException("the paws do not move");
            shot("pinball_paws");
            up(GLFW.GLFW_KEY_LEFT);
            up(GLFW.GLFW_KEY_RIGHT);
            builderWit = 2;
        });
        wait(8, () -> shot("pinball_play"));
        step("jerks", this::jerks);
        step("speed", () -> speed("pinball"));
        until("measured", () -> measured, 60, () -> {});
        step("jerks", () -> jerks("pinball"));
        until("three balls", () -> !"RUN".equals(screen()) || (boolean) field(rules(), "multiball"), 200, () -> {});
        wait(2.2, () -> shot("pinball_multi"));
        for (int i = 1; i < 3; i++) {
            int k = i;
            step("table " + i, () -> quiet(game(), "jump", k, k));
            wait(9, () -> shot("pinball_table" + k));
        }
        until("over", () -> "OVER".equals(screen()), 400, () -> {});
        wait(1.5, () -> shot("pinball_over"));
        step("menu", () -> key(GLFW.GLFW_KEY_ESCAPE));
        until("title", () -> "TITLE".equals(screen()), 10, () -> {});
        wait(1, () -> click(240, 248));
        wait(0.8, () -> shot("pinball_select2"));
        step("back", () -> key(GLFW.GLFW_KEY_ESCAPE));
        wait(0.5, () -> {});
        score("pinball");
    }

    /** «Башня» вдвоём на сервере: комната, гонка до 40 метров, одинаковый итог у обоих. */
    private void towers(boolean host) {
        step("hands off", () -> builderWit = -1);
        step("play", () -> click(240, 248));
        until("select", () -> "SELECT".equals(screen()), 5, () -> {});
        wait(0.8, () -> click(200, 263));
        until("lobby", () -> "LOBBY".equals(screen()), 5, () -> {});
        if (host) {
            wait(1, () -> click(330, 280));
            until("room", () -> "ROOM".equals(screen()), 10, () -> {});
            wait(1, () -> click(330, 192));                           // «Позвать всех»
            for (int i = 0; i < 2; i++) wait(0.7, () -> click(120, 192));       // до гонки
            until("friend came", () -> (int) quiet(field(link(), "room"), "people") == 2, 300, () -> {});
            wait(1.5, () -> shot("room"));
            step("start", () -> click(340, 256));
        } else {
            until("room is listed", () -> !((java.util.List<?>) field(link(), "list")).isEmpty(), 300, () -> {});
            wait(1, () -> shot("lobby"));
            step("join", () -> click(382, 76));
            until("room", () -> "ROOM".equals(screen()), 10, () -> {});
            wait(1, () -> shot("room"));
        }
        until("net play", () -> phase("PLAY"), 120, () -> builderWit = host ? 2 : 1);
        wait(12, () -> shot("net1"));
        wait(8, () -> shot("net2"));
        until("over", () -> "OVER".equals(screen()), 400, () -> {});
        step("result", () -> LOG.info("SHOTS net {} FINAL {} winner {} mode {}", FRIEND, java.util.Arrays.toString((int[]) field(match(), "result")), field(match(), "winner"), field(match(), "mode")));
        wait(2, () -> shot("over"));
        step("to the room", () -> click(180, 241));
        until("room again", () -> "ROOM".equals(screen()), 10, () -> {});
        wait(1, () -> shot("room2"));
        step("done", () -> {
            LOG.info("SHOTS finished: friend {}, {} shots", FRIEND, shots);
            mc.stop();
        });
    }

    /** Игра, которой играют друзья: «Бомберы» или гонки. */
    private static final boolean RACE = "race".equals(System.getenv("SHOTS_GAME"));

    private Object link() {
        return quiet(game(), "link");
    }

    private boolean inRace() {
        return match() != null && match().getClass().getName().contains(".race.");
    }

    private void netState() {
        Object l = link();
        if (inRace()) {
            LOG.info("SHOTS net {}: steps {}, desyncs {}, buffer {}, silent {}, order {}, my place {}, kinds {}", FRIEND, field(match(), "steps"), field(l, "desyncs"), field(l, "want"), field(l, "silent"),
                    java.util.Arrays.toString((int[]) field(track(), "order")), field(myKart(), "place"), java.util.Arrays.toString((byte[]) field(match(), "kinds")));
            return;
        }
        LOG.info("SHOTS net {}: steps {}, desyncs {}, buffer {}, silent {}, won {}, kills {}, kinds {}", FRIEND, field(match(), "steps"), field(l, "desyncs"), field(l, "want"), field(l, "silent"),
                java.util.Arrays.toString((int[]) field(match(), "won")), java.util.Arrays.toString((int[]) field(match(), "kills")), java.util.Arrays.toString((byte[]) field(match(), "kinds")));
    }

    /** Игрок по сети: думает бот, но жмёт настоящие клавиши; счётчик случайных чисел матча после него возвращаем на место. */
    private boolean drive;
    private Object brain, brainOf;
    private int heldKey;
    private long droveAt;

    private void driver() {
        if (!drive || !"RUN".equals(screen()) || match() == null) return;
        if (inRace()) {
            wheel();
            return;
        }
        if (!phase("PLAY") || System.nanoTime() - droveAt < 45_000_000L) return;
        droveAt = System.nanoTime();
        Object a = arena();
        if (brainOf != a) {
            brainOf = a;
            brain = make("Bot", a, myCat(), 1);
        }
        Object rng = field(a, "rng");
        int k = (int) quiet(brain, "think");
        put(a, "rng", rng);
        int[] keys = {0, GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_D};
        int want = keys[Math.min(4, k & 7)];
        if (want != heldKey) {
            if (heldKey != 0) up(heldKey);
            if (want != 0) down(want);
            heldKey = want;
        }
        if ((k & 8) != 0) key(GLFW.GLFW_KEY_SPACE);
        if ((k & 16) != 0) key(GLFW.GLFW_KEY_E);
    }

    private int heldBits;

    /** То же для гонки: бот решает, а едем настоящими клавишами. */
    private void wheel() {
        if (!phase("RACE")) return;
        Object r = track();
        if (brainOf != r) {
            brainOf = r;
            long rng = (long) field(r, "rng");
            brain = create("race.Bot", r, myKart(), 1);
            put(r, "rng", rng);
        }
        Object rng = field(r, "rng");
        int k = (int) field(r, "tick") > 0 ? (int) quiet(brain, "think") : (int) quiet(brain, "ready", (int) field(r, "tick"));
        put(r, "rng", rng);
        int[] keys = {GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_SPACE};
        for (int i = 0; i < 5; i++) {
            int bit = 1 << i;
            if ((k & bit) != 0 && (heldBits & bit) == 0) down(keys[i]);
            if ((k & bit) == 0 && (heldBits & bit) != 0) up(keys[i]);
        }
        heldBits = k & 31;
        if ((k & 32) != 0) key(GLFW.GLFW_KEY_E);
    }

    // ------------------------------------------------------------------ два клиента на сервере
    private boolean playing() {
        return RACE ? racing() : phase("PLAY");
    }

    private int people() {
        Object r = field(link(), "room");
        int n = 0;
        if (r != null) for (int k : (int[]) field(r, "kinds")) if (k == 1) n++;
        return n;
    }

    private void toLobby() {
        step("play", () -> click(240, 248));
        until("select", () -> "SELECT".equals(screen()), 5, () -> {});
        wait(0.8, () -> click(302, 290));
        until("lobby", () -> "LOBBY".equals(screen()), 5, () -> {});
    }

    private void friend() {
        boolean host = FRIEND == 1;
        pos = new BlockPos(host ? 0 : 6, -59, 3);
        until("server", () -> mc.level != null && mc.player != null && mc.screen == null && mc.level.getBlockEntity(pos) instanceof ComputerBlockEntity be && !be.disc().isEmpty(), 400, () -> {});
        wait(3, () -> shot("world"));
        step("sit down", this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        until("card or desktop", () -> !(boolean) quiet(os(), "busy"), 20, () -> {});
        if ("account".equals(System.getenv("SHOTS_GAME"))) {
            wait(6, () -> key(GLFW.GLFW_KEY_ENTER));
            wait(1, () -> {
                if (os().toString().isEmpty()) return;
                key(GLFW.GLFW_KEY_ESCAPE);
            });
            wait(1, () -> {
                if (!(mc.screen instanceof OsScreen)) use();
            });
            wait(5, () -> loudTogether(host));
            return;
        }
        if ("places".equals(System.getenv("SHOTS_GAME"))) {
            wait(6, () -> mc.setScreen(null));
            placesTogether(host);
            return;
        }
        if ("jigsaw".equals(System.getenv("SHOTS_GAME"))) {
            wait(6, () -> key(GLFW.GLFW_KEY_ENTER));
            wait(2, () -> jigsawTogether(host));
            return;
        }
        for (int i = 0; i < 3; i++) {                                   // диск уже стоял в дисководе: значок на столе, потом «Играть»
            wait(2.5, () -> {
                if (game() == null) click(446, 44);
            });
            wait(1, () -> {
                if (game() == null) key(GLFW.GLFW_KEY_ENTER);
            });
        }
        until("title", () -> "TITLE".equals(screen()), 20, () -> {});
        wait(1, () -> {});
        if ("tower".equals(System.getenv("SHOTS_GAME"))) {
            towers(host);
            return;
        }
        toLobby();
        if (host) {
            wait(1, () -> click(338, 281));
            until("room", () -> "ROOM".equals(screen()), 10, () -> {});
            wait(1, () -> click(246, 295));                          // «Позвать всех»
            if (RACE) {
                wait(0.7, () -> click(76, 266));                     // не кубок, а гонка
                for (int i = 0; i < 5; i++) wait(0.5, () -> click(202, 266));      // «Орбита»
                for (int i = 0; i < 2; i++) wait(0.5, () -> click(424, 266));      // два круга
            } else for (int i = 0; i < 2; i++) wait(0.7, () -> click(420, 266));   // до пяти побед, потом до одной
            until("friend came", () -> people() == 2, 300, () -> {});
            wait(1.5, () -> shot("room"));
            step("start", () -> click(391, 295));
        } else {
            until("room is listed", () -> !((java.util.List<?>) field(link(), "list")).isEmpty(), 300, () -> {});
            wait(1, () -> shot("lobby"));
            step("join", () -> click(392, 67));
            until("room", () -> "ROOM".equals(screen()), 10, () -> {});
            wait(1, () -> shot("room"));
        }
        until("net play", this::playing, 120, () -> drive = true);
        wait(8, () -> shot("net1"));
        wait(6, () -> shot("net2"));
        step("net state", this::netState);
        until("match over", () -> "OVER".equals(screen()), 400, () -> drive = false);
        step("result", () -> {
            netState();
            LOG.info("SHOTS net {} FINAL {} rounds {} first {}", FRIEND, quiet(match(), "hash"), field(match(), "round"), RACE ? ((int[]) field(match(), "table"))[0] : field(match(), "champion"));
        });
        wait(2.5, () -> shot("over"));
        wait(1, () -> click(298, 295));
        until("room again", () -> "ROOM".equals(screen()), 10, () -> {});
        if (host && RACE) for (int i = 0; i < 2; i++) wait(0.7, () -> click(424, 266));      // пять кругов: успеть уйти и вернуться
        if (host) wait(6, () -> click(391, 295));
        until("second match", this::playing, 120, () -> drive = true);
        if (host) {
            until("friend left, a bot plays", () -> people() == 1, 120, () -> {});
            wait(0.5, () -> shot("alone"));
            until("friend is back", () -> people() == 2, 180, () -> {});
            wait(8, this::netState);
            wait(12, () -> shot("back"));
        } else {
            wait(6, () -> {
                drive = false;
                key(GLFW.GLFW_KEY_ESCAPE);
            });
            wait(0.5, () -> click(240, 222));
            until("title", () -> "TITLE".equals(screen()), 10, () -> {});
            wait(1, () -> {});
            toLobby();
            until("room is listed", () -> !((java.util.List<?>) field(link(), "list")).isEmpty(), 60, () -> {});
            wait(1, () -> shot("lobby_playing"));
            step("join a running match", () -> click(392, 67));
            until("caught up", () -> playing() && (float) quiet(link(), "loaded") >= 1, 60, () -> drive = true);
            wait(6, () -> shot("rejoined"));
            step("net state", this::netState);
        }
        step("done", () -> {
            LOG.info("SHOTS finished: friend {}, {} shots", FRIEND, shots);
            mc.stop();
        });
    }

    /** Котик едет сам: тот же автопилот, что на заставке. */
    private Object pilot;
    private boolean ride;
    private long rodeAt;

    private void pilot() {
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - rodeAt) / 1e9F);
        rodeAt = now;
        if (!ride || !"RUN".equals(screen())) return;
        try {
            if (pilot == null) {
                var c = Class.forName("com.retrotech.games.courier.Pilot").getDeclaredConstructor();
                c.setAccessible(true);
                pilot = c.newInstance();
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        quiet(pilot, "drive", rules(), dt);
    }

    private static void put(Object o, String name, Object v) {
        try {
            Field f = o.getClass().getDeclaredField(name);
            f.setAccessible(true);
            f.set(o, v);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Начать заезд нужного режима на нужной карте. */
    private void race(int mode, int map, int level) {
        Object m = field(rules(), "mode"), w = field(rules(), "world");
        quiet(game(), "jump", m.getClass().getEnumConstants()[mode], w.getClass().getEnumConstants()[map], level);
    }

    private void courier() {
        disc("courier", RetroGames.DISC_COURIER);
        step("steer by keys", () -> {
            int was = (int) field(rules(), "lane");
            key(GLFW.GLFW_KEY_A);
            int left = (int) field(rules(), "lane");
            key(GLFW.GLFW_KEY_RIGHT);
            LOG.info("SHOTS lanes: {} then A {} then right {}", was, left, field(rules(), "lane"));
            ride = true;
        });
        until("first cat served", () -> (int) field(rules(), "served") > 0, 60, () -> shot("courier_served"));
        until("order done", () -> "SUMMARY".equals(screen()), 120, () -> {});
        wait(2.8, () -> shot("courier_summary"));
        for (int i = 0; i < 4; i++) {
            int map = i;
            step("map " + i, () -> race(1, map, 1));
            until("run", () -> "RUN".equals(screen()), 20, () -> {});
            wait(3.2, () -> shot("courier_map" + map));
            step("speed", () -> speed("courier_map" + map));
            until("measured", () -> measured, 60, () -> shot("courier_mapb" + map));
        }
        step("turbo", () -> put(rules(), "turbo", 3.0F));
        wait(0.9, () -> shot("courier_turbo"));
        step("chase", () -> race(2, 1, 1));
        until("run", () -> "RUN".equals(screen()), 20, () -> {});
        wait(3, () -> put(rules(), "gap", 0.14F));
        wait(0.7, () -> shot("courier_chase"));
        step("pause", () -> key(GLFW.GLFW_KEY_ESCAPE));
        wait(0.5, () -> shot("courier_pause"));
        step("resume", () -> key(GLFW.GLFW_KEY_ESCAPE));
        step("caught", () -> put(rules(), "gap", 0.001F));
        until("over", () -> "OVER".equals(screen()), 30, () -> ride = false);
        wait(1.8, () -> shot("courier_over"));
        step("saved", () -> {
            try {
                LOG.info("SHOTS saved numbers: {}", java.nio.file.Files.readString(com.retrotech.client.Profile.file("games.json")));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        score("courier");
    }

    private static Object quiet(Object o, String name, Object... args) {
        try {
            return call(o, name, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object field(Object o, String name) {
        try {
            return get(o, name);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private Object rules() {
        return quiet(game(), "rules");
    }

    private void score(String id) {
        step("scores " + id, () -> LOG.info("SHOTS scores on the {} disc: {}", id, mc.level.getBlockEntity(pos) instanceof ComputerBlockEntity be ? Scores.of(be.disc()) : "no computer"));
        step("quit", () -> {
            key(GLFW.GLFW_KEY_ESCAPE);
            mc.setScreen(null);
        });
    }

    private void lids() {
        disc("lids", RetroGames.DISC_LIDS);
        wait(1.2, () -> shot("lids_look"));
        wait(2.4, () -> seek = 0.45);
        until("table done", () -> "SUMMARY".equals(screen()), 90, () -> seek = 0);
        wait(2.6, () -> shot("lids_summary"));
        for (int i = 2; i <= 3; i++) {
            step("next table", () -> key(GLFW.GLFW_KEY_ENTER));
            until("table", () -> "RUN".equals(screen()), 20, () -> {});
            wait(3.2, () -> seek = 0.4);
            if (i == 2) {
                until("two pairs", () -> (int) field(rules(), "found") >= 2, 60, () -> shot("lids_pair"));
                until("table done", () -> "SUMMARY".equals(screen()), 90, () -> seek = 0);
                wait(0.5, () -> {});
            }
        }
        step("mistakes", () -> clumsy = true);
        until("thief", () -> "GIGGLE".equals(String.valueOf(field(rules(), "thief"))), 60, () -> seek = 0);
        wait(0.7, () -> shot("lids_thief"));
        until("swap", () -> "SWAP".equals(String.valueOf(field(rules(), "thief"))), 20, () -> {});
        wait(0.5, () -> shot("lids_swap"));
        step("speed", () -> speed("lids"));
        until("measured", () -> measured, 60, () -> clumsy = false);
        until("cafe closes", () -> "OVER".equals(screen()), 120, () -> {});
        wait(1.5, () -> shot("lids_over"));
        score("lids");
    }

    private void granny() {
        disc("granny", RetroGames.DISC_GRANNY);
        wait(1.2, () -> shot("granny_start"));
        step("bake", () -> bake = 0.32);
        until("tasting", () -> "TASTE".equals(String.valueOf(field(rules(), "state"))), 30, () -> bake = 0);
        wait(1.75, () -> shot("granny_paws"));
        step("bake on", () -> bake = 0.32);
        until("cake done", () -> "CLEAR".equals(screen()), 90, () -> bake = 0);
        wait(1.9, () -> shot("granny_solved"));
        until("summary", () -> "SUMMARY".equals(screen()), 20, () -> {});
        wait(2.6, () -> shot("granny_summary"));
        step("next cake", () -> key(GLFW.GLFW_KEY_ENTER));
        until("run", () -> "RUN".equals(screen()), 20, () -> bake = 0.25);
        until("second cake", () -> "SUMMARY".equals(screen()), 90, () -> bake = 0);
        wait(2, () -> key(GLFW.GLFW_KEY_ENTER));
        until("run", () -> "RUN".equals(screen()), 20, () -> {
            clumsy = true;
            bake = 0.25;
        });
        until("shelf", () -> ((java.util.List<?>) field(rules(), "shelf")).size() >= 3, 90, () -> bake = 0);
        wait(1.5, () -> shot("granny_shelf"));
        step("speed", () -> speed("granny"));
        until("measured", () -> measured, 60, () -> bake = 0.2);
        for (int i = 0; i < 3; i++) {
            until("missed", () -> "SUMMARY".equals(screen()) || "OVER".equals(screen()), 120, () -> {});
            wait(1.2, () -> {
                if ("SUMMARY".equals(screen())) key(GLFW.GLFW_KEY_ENTER);
            });
            wait(1.5, () -> {});
        }
        until("over", () -> "OVER".equals(screen()), 200, () -> {
            bake = 0;
            clumsy = false;
        });
        wait(1.5, () -> shot("granny_over"));
        score("granny");
    }

    /** Боты: раз в сколько секунд открывать крышку мышью и класть слой клавишей; clumsy — нарочно ошибаться. */
    private double seek, bake;
    private boolean clumsy;
    private long movedAt;

    private void seekLid() {
        if (seek <= 0 || !"RUN".equals(screen()) || System.nanoTime() - movedAt < seek * 1e9) return;
        Object r = rules(), first = field(r, "first");
        if (field(r, "second") != null) return;
        Object pick = null, spare = null;
        for (Object l : (java.util.List<?>) field(r, "lids")) {
            if (!(boolean) quiet(r, "can", field(l, "slot"))) continue;
            boolean mate = first != null && field(l, "dish").equals(field(first, "dish"));
            if (first == null || mate != clumsy) pick = pick == null ? l : pick;
            spare = l;
        }
        if (pick == null) pick = spare;
        if (pick == null) return;
        movedAt = System.nanoTime();
        Object view = quiet(game(), "view"), cam = quiet(game(), "cam");
        quiet(cam, "project", quiet(view, "x", field(pick, "slot")), 0.3F, quiet(view, "z", field(pick, "slot")));
        click((float) field(cam, "sx"), (float) field(cam, "sy"));
    }

    private void bakeCake() {
        if (bake <= 0 || !"RUN".equals(screen()) || System.nanoTime() - movedAt < bake * 1e9) return;
        Object r = rules();
        if (!"BUILD".equals(String.valueOf(field(r, "state")))) return;
        movedAt = System.nanoTime();
        int n = (int) field(r, "count"), tries = ((java.util.List<?>) field(r, "shelf")).size();
        int[] secret = (int[]) field(r, "secret");
        if (n >= secret.length) {
            key(GLFW.GLFW_KEY_SPACE);
            return;
        }
        boolean right = !clumsy && n < 1 + tries * 2, near = clumsy && n < tries % secret.length;
        key(GLFW.GLFW_KEY_1 + (right || near ? secret[n] : (secret[n] + 1) % 4));
    }

    // ------------------------------------------------------------------ «Сапёр» и «Судоку»: окна на компьютере и телефон
    private static Object table(String kind) {
        try {
            Method m = Class.forName("com.retrotech.client.puzzle." + kind).getDeclaredMethod("get");
            m.setAccessible(true);
            return m.invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private Object app(String id) {
        return os().app(id);
    }

    /** Клетка поля сапёра -> щелчок по ней кнопкой b настоящей мышью. */
    private void cell(int c, int b) {
        Object a = app("mines"), f = field(table("MineTable"), "f");
        int s = (int) field(a, "cell"), w = (int) field(f, "w"), x = (int) field(a, "fx") + c % w * s + s / 2, y = (int) field(a, "fy") + c / w * s + s / 2;
        Object win = quiet(field(os(), "windows"), "front");
        int[] r = (int[]) quiet(win, "rect");
        if (b == 0) {
            click(r[0] + x, r[1] + y);
            return;
        }
        mouse(r[0] + x, r[1] + y);
        double[] p = gui(r[0] + x, r[1] + y);
        os().mouseClicked(p[0], p[1], b);
        os().mouseReleased(p[0], p[1], b);
    }

    private void hintMove() {
        Object t = table("MineTable"), f = field(t, "f");
        if (!"PLAY".equals(String.valueOf(field(f, "phase")))) return;
        Object h = quiet(f, "hint");
        cell((int) quiet(h, "cell"), (int) quiet(h, "why") == 6 ? 1 : 0);
    }

    private boolean minesOver() {
        String p = String.valueOf(field(field(table("MineTable"), "f"), "phase"));
        return p.equals("WON") || p.equals("LOST");
    }

    private void puzzles() {
        step("computer", this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        wait(5.5, () -> key(GLFW.GLFW_KEY_ENTER));
        wait(1.5, () -> os().openId("store"));
        wait(1.2, () -> shot("pz_store"));
        step("scroll the store", () -> quiet(app("store"), "scroll", 200, 150, -9.0));
        wait(1.0, () -> shot("pz_store_games"));
        for (String id : new String[] {"mines", "sudoku"}) {
            step("page " + id, () -> {
                put(app("store"), "detail", id);
                put(app("store"), "scroll", 0F);
                put(app("store"), "scrollTarget", 0F);
            });
            wait(1.0, () -> shot("pz_page_" + id));
            step("scroll the page", () -> quiet(app("store"), "scroll", 200, 150, -6.0));
            wait(1.0, () -> shot("pz_page2_" + id));
            step("get " + id, () -> com.retrotech.client.os.Installed.download(id, 3));
            until("installed " + id, () -> com.retrotech.client.os.Installed.has(id), 20, () -> {});
        }
        wait(1.0, () -> speed("store"));
        until("measured", () -> measured, 60, () -> {});
        step("close the store", () -> window(12, 10));
        wait(1.0, () -> shot("pz_dock"));
        step("speed", () -> speed("empty desktop"));
        until("measured", () -> measured, 60, () -> {});
        step("open mines", () -> os().openId("mines"));
        wait(1.4, () -> shot("pz_mines_menu"));
        step("speed", () -> speed("mines menu"));
        until("measured", () -> measured, 60, () -> {});
        step("medium", () -> window(280, 97));
        wait(1.0, () -> {
            if (field(table("MineTable"), "f") == null) throw new IllegalStateException("the field did not open");
            cell(136, 0);
        });
        wait(1.2, () -> shot("pz_mines_first"));
        for (int i = 0; i < 14; i++) wait(0.12, this::hintMove);
        step("flag", () -> {
            Object f = field(table("MineTable"), "f");
            int n = 0;
            for (int c = 0; c < (int) field(f, "n") && n < 6; c++) {
                if (!(boolean) quiet(f, "mine", c) || (int) quiet(f, "state", c) != 0) continue;
                cell(c, 1);
                n++;
            }
            if ((int) field(f, "flags") < 1) throw new IllegalStateException("the right button did not plant a flag");
        });
        wait(0.6, () -> shot("pz_mines_play"));
        step("hint", () -> key(GLFW.GLFW_KEY_H));
        wait(0.6, () -> shot("pz_mines_hint"));
        step("speed", () -> speed("mines"));
        until("measured", () -> measured, 60, () -> {});
        step("maximize", () -> window(34, 10));
        wait(1.0, () -> shot("pz_mines_max"));
        step("back to the size", () -> window(34, 10));
        wait(1.0, () -> {
            Object f = field(table("MineTable"), "f");
            for (int c = 0; c < (int) field(f, "n"); c++) if ((boolean) quiet(f, "mine", c) && (int) quiet(f, "state", c) == 0) {
                cell(c, 0);
                return;
            }
        });
        wait(0.7, () -> shot("pz_mines_boom"));
        wait(1.6, () -> shot("pz_mines_lost"));
        step("menu", () -> key(GLFW.GLFW_KEY_ESCAPE));
        wait(0.5, () -> window(181 + 10 + 2 * 26 + 8, 47 + 7 + 120 + 3 + 15 + 3 + 8));   // третья тема — «Сакура»
        wait(0.8, () -> shot("pz_mines_sakura"));
        step("easy", () -> window(280, 66));
        wait(0.6, () -> cell(40, 0));
        for (int i = 0; i < 70; i++) wait(0.06, () -> {
            if (!minesOver()) hintMove();
        });
        until("won", this::minesOver, 10, () -> {});
        wait(0.9, () -> shot("pz_mines_won"));
        wait(1.6, () -> shot("pz_mines_result"));
        step("close mines", () -> window(12, 10));
        wait(0.8, () -> os().openId("sudoku"));
        wait(1.4, () -> shot("pz_sudoku_menu"));
        step("hard", () -> window(280, 36 + 7 + 2 * 26 + 10));
        until("puzzle", () -> field(table("SudokuTable"), "g") != null, 20, () -> {});
        wait(1.2, () -> shot("pz_sudoku_start"));
        step("keys", () -> {
            Object g = field(table("SudokuTable"), "g");
            for (int i = 0; i < 9; i++) {
                Object h = quiet(g, "hint");
                put(table("SudokuTable"), "sel", quiet(h, "cell"));
                key(GLFW.GLFW_KEY_0 + (int) quiet(h, "digit"));
                if ((int) quiet(g, "value", (int) quiet(h, "cell")) != (int) quiet(h, "digit")) throw new IllegalStateException("the digit key did not work");
            }
            quiet(table("SudokuTable"), "fillNotes");
        });
        wait(0.8, () -> shot("pz_sudoku_play"));
        step("hint", () -> key(GLFW.GLFW_KEY_H));
        wait(0.6, () -> shot("pz_sudoku_hint"));
        step("speed", () -> speed("sudoku"));
        until("measured", () -> measured, 60, () -> {});
        step("solve", () -> {
            for (int i = 0; i < 200 && !(boolean) field(field(table("SudokuTable"), "g"), "won"); i++) key(GLFW.GLFW_KEY_H);
        });
        wait(0.8, () -> shot("pz_sudoku_wave"));
        wait(1.8, () -> shot("pz_sudoku_result"));
        step("leave the computer", () -> mc.setScreen(null));
        wait(1.5, () -> LOG.info("SHOTS puzzles.txt: {}", puzzleFile()));
        // телефон
        server("phone in hand", (lv, p) -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("retrotech", "phone")))));
        wait(1.5, () -> com.retrotech.client.phone.Phone.open(InteractionHand.MAIN_HAND));
        wait(2.0, () -> quiet(phone(), "unlock"));
        step("install on the phone", () -> {
            try {
                Class<?> c = Class.forName("com.retrotech.client.phone.PhonePrefs");
                for (Method m : c.getDeclaredMethods()) if (m.getName().equals("install")) {
                    m.setAccessible(true);
                    m.invoke(null, quiet(phone(), "prefs"), "a:mines");
                    m.invoke(null, quiet(phone(), "prefs"), "a:sudoku");
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        wait(1.5, () -> shot("pz_phone_home"));
        for (String id : new String[] {"mines", "sudoku"}) {
            boolean m = id.equals("mines");
            step("phone " + id, () -> quiet(phone(), "openById", "a:" + id, 52, 70, 20, 20));
            wait(1.2, () -> shot("pz_phone_" + id));
            step("play", () -> tap(40, m ? 72 : 48));
            until("ready", () -> field(table(m ? "MineTable" : "SudokuTable"), m ? "f" : "g") != null, 20, () -> {});
            wait(0.8, () -> {
                if (m) tap(62, 84);
                else for (int i = 0; i < 6; i++) {
                    Object h = quiet(field(table("SudokuTable"), "g"), "hint");
                    put(table("SudokuTable"), "sel", quiet(h, "cell"));
                    tap(4 + ((int) quiet(h, "digit") - 1) * 13 + 6, 150);
                }
            });
            wait(1.2, () -> shot("pz_phone_" + id + "_play"));
            step("bulb", () -> tap(116, 20));
            wait(0.8, () -> shot("pz_phone_" + id + "_hint"));
            step("home", () -> quiet(phone(), "goHome"));
            wait(0.8, () -> {});
        }
        step("put the phone away", () -> mc.setScreen(null));
        wait(1, () -> LOG.info("SHOTS puzzles.txt after the phone: {}", puzzleFile()));
        server("empty hand", (lv, p) -> p.getInventory().clearContent());
        wait(0.5, () -> {});
    }

    private Object phone() {
        if (mc.screen == null || !mc.screen.getClass().getSimpleName().equals("PhoneScreen")) throw new IllegalStateException("phone is not open: " + mc.screen);
        return field(mc.screen, "os");
    }

    private void tap(int x, int y) {
        quiet(phone(), "press", x, y);
        quiet(phone(), "release", x, y);
    }

    private static String puzzleFile() {
        try {
            com.retrotech.client.SaveIo.drain();
            return java.nio.file.Files.readString(com.retrotech.client.Profile.file("puzzles.txt")).replaceAll("(=.{60})[^\n]*", "$1…").replace('\n', ' ');
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Мод «Деньги», если его положили в run-shots/mods: автоматы и банкомат вблизи. */
    private void money() {
        step("close creative", () -> mc.setScreen(null));
        server("money machines", (lv, p) -> {
            p.getInventory().clearContent();
            BlockPos b = pos.offset(0, -1, -26);
            for (int x = -4; x <= 5; x++) for (int y = -1; y < 4; y++) lv.setBlock(b.offset(x, y, 1), Blocks.WHITE_CONCRETE.defaultBlockState(), 3);
            String[] put = {"city_coins:vending_sky", "city_coins:atm_sky", "city_coins:vending_sakura", "city_coins:atm_cream"};
            int[] at = {-3, -1, 1, 3};
            for (int i = 0; i < put.length; i++) {
                var st = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse(put[i])).defaultBlockState()
                        .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.NORTH);
                var half = net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF;
                lv.setBlock(b.offset(at[i], 0, 0), st.setValue(half, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER), 3);
                lv.setBlock(b.offset(at[i], 1, 0), st.setValue(half, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 3);
            }
            p.teleportTo(lv, b.getX() + 0.5, b.getY(), b.getZ() - 4.2, 0, 2);
        });
        wait(3, () -> shot("money_row"));
        server("closer", (lv, p) -> p.teleportTo(lv, pos.getX() - 2.5, pos.getY() - 1, pos.getZ() - 28.0, 0, 6));
        wait(1.5, () -> shot("money_vending"));
        server("closer", (lv, p) -> p.teleportTo(lv, pos.getX() - 0.5, pos.getY() - 1, pos.getZ() - 27.6, 0, 6));
        wait(1.5, () -> shot("money_atm"));
        server("aside", (lv, p) -> p.teleportTo(lv, pos.getX() - 5.5, pos.getY() - 1, pos.getZ() - 28.6, -40, 8));
        wait(1.5, () -> shot("money_side"));
    }

    // ------------------------------------------------------------------ движок шагов
    private void until(String name, BooleanSupplier when, double max, Runnable run) {
        steps.add(new Step(name, when, max, run));
    }

    private void wait(double sec, Runnable run) {
        long[] at = {0};
        steps.add(new Step("wait", () -> {
            if (at[0] == 0) at[0] = System.nanoTime();
            return System.nanoTime() - at[0] > sec * 1e9;
        }, sec + 60, run));
    }

    private void step(String name, Runnable run) {
        steps.add(new Step(name, () -> true, 10, run));
    }

    private interface OnServer {
        void run(ServerLevel level, ServerPlayer player);
    }

    private void server(String name, OnServer job) {
        step(name, () -> {
            var srv = mc.getSingleplayerServer();
            srv.execute(() -> {
                ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
                job.run(p.serverLevel(), p);
            });
        });
    }

    // ------------------------------------------------------------------ рывки: самый долгий кадр на отрезке
    private final float[] spans = new float[8192];
    private volatile int spanN = -1;
    private volatile long frameCpu;
    private Thread watch;

    private static long cpu() {
        return java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
    }

    private void jerks() {
        spanN = 0;
        if (watch != null) return;
        Thread render = Thread.currentThread();
        var threads = java.lang.management.ManagementFactory.getThreadMXBean();
        watch = new Thread(() -> {                                 // кадр затянулся — записать, чем он занят
            for (int told = 0; told < 60; ) {
                try {
                    Thread.sleep(6);
                } catch (InterruptedException e) {
                    return;
                }
                long busy = threads.getThreadCpuTime(render.threadId()) - frameCpu;
                if (spanN < 0 || busy < 26_000_000L) continue;
                StringBuilder o = new StringBuilder();
                int n = 0;
                for (StackTraceElement q : render.getStackTrace())
                    if (n++ < 18) o.append(q.getClassName().replaceAll(".*\\.", "")).append('.').append(q.getMethodName()).append(':').append(q.getLineNumber()).append(" < ");
                LOG.info("SHOTS jerk {} ms, frame {}: {}", busy / 1_000_000, spanN, o);
                told++;
            }
        }, "shots-jerks");
        watch.setDaemon(true);
        watch.start();
    }

    private void jerks(String name) {
        if (spanN <= 0) return;
        float[] a = java.util.Arrays.copyOf(spans, spanN);
        java.util.Arrays.sort(a);
        LOG.info("SHOTS jerks {}: frames {}, middle {} ms, longest {} {} {} ms", name, a.length, String.format("%.1f", a[a.length / 2]), String.format("%.1f", a[a.length - 1]),
                String.format("%.1f", a[Math.max(0, a.length - 2)]), String.format("%.1f", a[Math.max(0, a.length - 3)]));
        spanN = -1;
    }

    private void frame(RenderFrameEvent.Post e) {
        if (spanN >= 0 && spanN < spans.length) spans[spanN++] = (cpu() - frameCpu) / 1e6F;
        try {
            play();
        } finally {
            frameCpu = cpu();                                    // снимки и сама проверка не в счёт
        }
    }

    private void play() {
        if (!started) {
            started = true;
            stepAt = System.nanoTime();
        }
        measure();
        turn();
        try {
            bot();
            seekLid();
            bakeCake();
            pilot();
            driver();
            builder();
            if (steps.isEmpty()) return;
            Step s = steps.peek();
            if (s.when.getAsBoolean()) {
                steps.poll();
                stepAt = System.nanoTime();
                if (!s.name.equals("wait")) LOG.info("SHOTS step: {}", s.name);
                s.run.run();
            } else if (System.nanoTime() - stepAt > s.max * 1e9) throw new IllegalStateException("too long: " + s.name + ", screen " + mc.screen + ", game " + screen());
        } catch (Throwable t) {
            if (failed) return;
            failed = true;
            LOG.error("SHOTS FAILED", t);
            shot("failed");
            steps.clear();
            step("stop", mc::stop);
        }
    }

    private void shot(String name) {
        File f = new File(mc.gameDirectory, String.format("shots/%s%02d_%s.png", FRIEND > 0 ? "f" + FRIEND + "_" : "", ++shots, name));
        f.getParentFile().mkdirs();
        try (NativeImage im = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            im.writeToFile(f);
            LOG.info("SHOTS saved {}", f.getName());
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    // ------------------------------------------------------------------ мир
    private void world() {
        OsConfig.CAMERA.set(true);
        if ("windows".equals(System.getenv("SHOTS_ONLY"))) legacy();
        if ("account".equals(System.getenv("SHOTS_ONLY"))) leftovers();
        mc.createWorldOpenFlows().createFreshLevel("shots", new LevelSettings("shots", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(7, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
    }

    private void build() {
        var srv = mc.getSingleplayerServer();
        srv.execute(() -> {
            ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
            ServerLevel lv = p.serverLevel();
            lv.setDayTime(5000);
            lv.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, srv);
            lv.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, srv);
            BlockPos b = p.blockPosition();
            for (int x = -4; x <= 4; x++)
                for (int z = 1; z <= 4; z++) {
                    lv.setBlock(b.offset(x, -1, z), Blocks.CHERRY_PLANKS.defaultBlockState(), 3);
                    if (z == 4) for (int y = 0; y < 4; y++) lv.setBlock(b.offset(x, y, z), Blocks.BIRCH_PLANKS.defaultBlockState(), 3);
                }
            for (int x = -1; x <= 1; x++) lv.setBlock(b.offset(x, 0, 3), Blocks.STRIPPED_CHERRY_WOOD.defaultBlockState(), 3);
            pos = b.offset(0, 1, 3);
            lv.setBlock(pos, ModBlocks.COMPUTERS.get(0).get().defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.NORTH), 3);
            p.teleportTo(lv, b.getX() + 0.5, b.getY(), b.getZ() + 1.2, 0, 4);
        });
    }

    private void use() {
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0, -0.5), Direction.NORTH, pos, false));
    }

    private net.minecraft.world.entity.Entity cat() {
        for (var e : mc.level.entitiesForRendering()) if (e instanceof com.retrotech.entity.CourierCat) return e;
        return null;
    }

    /** Повернуться к курьеру; возвращает расстояние до него. */
    private double look() {
        var c = cat();
        if (c == null) return 1e9;
        mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, c.position().add(0, 0.7, 0));
        return c.distanceTo(mc.player);
    }

    private boolean holding() {
        try {
            return cat() != null && (int) call(cat(), "state") == com.retrotech.entity.CourierCat.HOLDING;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ ввод
    private OsScreen os() {
        if (mc.screen instanceof OsScreen s) return s;
        throw new IllegalStateException("computer is not open: " + mc.screen);
    }

    private void key(int k) {
        os().keyPressed(k, 0, 0);
        if (mc.screen != null) mc.screen.keyReleased(k, 0, 0);
    }

    /** Точка экрана ОС -> координаты мыши в окне: обратное к настоящему переводу мода, поэтому проверяет и его. */
    private double[] gui(double x, double y) {
        double gx = mc.getWindow().getGuiScaledWidth() / 2.0, gy = mc.getWindow().getGuiScaledHeight() / 2.0;
        for (int i = 0; i < 40; i++) {
            double[] f = MonitorView.mapF(gx, gy), a = MonitorView.mapF(gx + 0.5, gy), b = MonitorView.mapF(gx, gy + 0.5);
            if (f == null || a == null || b == null) throw new IllegalStateException("point is off the screen " + x + "," + y);
            double ex = x - f[0], ey = y - f[1];
            if (Math.abs(ex) + Math.abs(ey) < 0.05) break;
            double m00 = (a[0] - f[0]) * 2, m01 = (b[0] - f[0]) * 2, m10 = (a[1] - f[1]) * 2, m11 = (b[1] - f[1]) * 2, d = m00 * m11 - m01 * m10;
            gx += Math.max(-60, Math.min(60, (ex * m11 - ey * m01) / d));
            gy += Math.max(-60, Math.min(60, (ey * m00 - ex * m10) / d));
        }
        return new double[] {gx, gy};
    }

    private void mouse(double x, double y) {
        double[] p = gui(x, y);
        double k = mc.getWindow().getScreenWidth() / (double) mc.getWindow().getGuiScaledWidth();
        try {                                                         // настоящий курсор под Xvfb не ездит — ставим поля мыши
            for (String[] n : new String[][] {{"xpos", "0"}, {"ypos", "1"}}) {
                Field f = net.minecraft.client.MouseHandler.class.getDeclaredField(n[0]);
                f.setAccessible(true);
                f.setDouble(mc.mouseHandler, p[Integer.parseInt(n[1])] * k);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void click(double x, double y) {
        mouse(x, y);
        double[] p = gui(x, y);
        os().mouseClicked(p[0], p[1], 0);
        if (mc.screen instanceof OsScreen) os().mouseReleased(p[0], p[1], 0);
    }

    /** Щелчок внутри переднего окна ОС: координаты — от его левого верхнего угла. */
    private void window(int x, int y) {
        try {
            Object win = call(get(os(), "windows"), "front");
            if (win == null) throw new IllegalStateException("no open window");
            int[] r = (int[]) call(win, "rect");
            click(r[0] + x, r[1] + y);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ игра (через отражение: наружу она ничего не показывает)
    private static Object get(Object o, String name) throws ReflectiveOperationException {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass())
            for (Field f : c.getDeclaredFields())
                if (f.getName().equals(name)) {
                    f.setAccessible(true);
                    return f.get(o);
                }
        throw new NoSuchFieldException(name);
    }

    private static Object call(Object o, String name, Object... args) throws ReflectiveOperationException {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass())
            for (Method m : c.getDeclaredMethods())
                if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                    m.setAccessible(true);
                    return m.invoke(o, args);
                }
        throw new NoSuchMethodException(name);
    }

    private Object game() {
        try {
            if (!(mc.screen instanceof OsScreen s)) return null;
            Object p = get(s, "program");
            return p == null || p.getClass().getName().startsWith(HP) ? null : get(p, "game");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private String screen() {
        try {
            Object g = game();
            return g == null ? "—" : String.valueOf(call(g, "screen"));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Нужная клавиша 0..8 для первой станции, которая ждёт (−1 — никакая). */
    private int need() {
        try {
            Object r = call(game(), "rules");
            for (int s = 0; s < 3; s++)
                if ((boolean) call(r, "waiting", s)) {
                    int[] want = (int[]) get(call(r, "at", s), "want");
                    return s * 3 + (int) call(r, "keyOf", s, honest ? want[s] : (want[s] + 1) % 3);
                }
            return -1;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void bot() {
        if (react <= 0 || !"RUN".equals(screen()) || System.nanoTime() - pressedAt < react * 1e9) return;
        int k = need();
        if (k < 0) return;
        pressedAt = System.nanoTime();
        key(new int[] {GLFW.GLFW_KEY_Q, GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_E, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_C}[k]);
    }

    // ------------------------------------------------------------------ хоррор-аддон: бот ходит по дому, как игрок
    private static final String HP = "com.retrotech.horror.client.";
    /** Ось z, до которой надо дойти, и поворот к ней — всё через те же клавиши и мышь. */
    private Object dark() { return field(os(), "program"); }

    private int hstep() { return (int) field(dark(), "step"); }

    private float num(String n) { return ((Number) field(dark(), n)).floatValue(); }

    private void face(double x, double y, double z) {
        double dx = x - num("x"), dy = y - 1.5, dz = z - num("z");
        put(dark(), "yaw", (float) Math.atan2(-dx, -dz));
        put(dark(), "pitch", (float) Math.atan2(dy, Math.hypot(dx, dz)));
    }

    private void walk(double x, double z) {
        double[] was = {0, 0, 0};
        until("walk to " + x + " " + z, () -> {
            double d = Math.hypot(x - num("x"), z - num("z"));
            if (d < 0.18 || d > 10 || hmenu() || (boolean) field(dark(), "lock")) return true;               // дальше десяти метров — игра уже перенесла в другой коридор
            face(x, 1.4, z);
            if (was[0] == 0) {
                was[0] = 1;
                os().keyPressed(GLFW.GLFW_KEY_W, 0, 0);
            }
            return false;
        }, 40, () -> os().keyReleased(GLFW.GLFW_KEY_W, 0, 0));
    }

    private boolean hmenu() { return String.valueOf(field(dark(), "mode")).equals("MENU"); }

    private void lookAt(double x, double y, double z) { step("look", () -> face(x, y, z)); }

    /** Повернуться к предмету или двери и нажать E; подпись должна появиться сама. */
    private void touch(String id) {
        double[] at = new double[3];
        step("turn to " + id, () -> {
            for (Object sp : (List<?>) field(dark(), "spots")) if (field(sp, "id").equals(id)) {
                for (int i = 0; i < 3; i++) at[i] = ((Number) field(sp, new String[] {"x", "y", "z"}[i])).doubleValue();
                return;
            }
            Object d = ((java.util.Map<?, ?>) field(dark(), "doors")).get(id);
            if (d == null) throw new IllegalStateException("nothing called " + id + " here");
            at[0] = ((Number) quiet(d, "mx")).doubleValue();
            at[1] = 1.15;
            at[2] = ((Number) quiet(d, "mz")).doubleValue();
        });
        step("face " + id, () -> face(at[0], at[1], at[2]));
        wait(0.25, () -> {
            Object aim = field(dark(), "aim");
            String got = aim == null ? "nothing" : (String) field(aim, "id");
            if (!got.equals(id)) LOG.error("SHOTS FAILED aimed at {} instead of {} from {} {}", got, id, num("x"), num("z"));
            os().keyPressed(GLFW.GLFW_KEY_E, 0, 0);
            os().keyReleased(GLFW.GLFW_KEY_E, 0, 0);
        });
        wait(0.2, () -> {});
    }

    private void reach(int n, double max) { until("horror step " + n, () -> hmenu() || hstep() >= n, max, () -> LOG.info("SHOTS horror run {} step {}", field(dark(), "run"), hstep())); }

    private void night(int n) {
        step("night " + (n + 1), () -> {
            if (!hmenu()) throw new IllegalStateException("not in the menu");
            put(dark(), "menuAt", 0);
            os().keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
            os().keyReleased(GLFW.GLFW_KEY_ENTER, 0, 0);
            LOG.info("SHOTS horror night {} starts, saved run {}", field(dark(), "run"), field(field(dark(), "tale"), "run"));
            if ((int) field(dark(), "run") != n) LOG.error("SHOTS FAILED wrong night {}", field(dark(), "run"));
        });
    }

    private void slept(int n) { until("night " + (n + 1) + " is over", this::hmenu, 60, () -> LOG.info("SHOTS horror night {} is over", n)); }

    private Object haunt() {
        try {
            Field f = Class.forName(HP + "HorrorClient").getDeclaredField("HAUNT");
            f.setAccessible(true);
            return f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private Object tale() {
        try {
            Method m = Class.forName(HP + "Tale").getDeclaredMethod("get");
            m.setAccessible(true);
            return m.invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void flag(String cls, String name, boolean v) {
        try {
            Field f = Class.forName(HP + cls).getDeclaredField(name);
            f.setAccessible(true);
            f.setBoolean(null, v);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ItemStack stack(String id) { return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(id))); }

    private void horror() {
        step("test mode", () -> flag("Game", "testing", true));
        server("disc", (lv, p) -> {
            com.retrotech.block.ComputerBlock.ejectDisc(lv, pos, p);
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND, stack("retrotech_horror:disc"));
            // сундуки: диск должен попадаться, но не в каждом
            var table = lv.getServer().reloadableRegistries().getLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.ABANDONED_MINESHAFT);
            int found = 0;
            for (int i = 0; i < 400; i++) {
                var par = new net.minecraft.world.level.storage.loot.LootParams.Builder(lv).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, p.position()).create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
                for (ItemStack st : table.getRandomItems(par)) if (st.is(stack("retrotech_horror:disc").getItem())) found++;
            }
            LOG.info("SHOTS discs in 400 mineshaft chests: {}", found);
            if (found < 60 || found > 200) LOG.error("SHOTS FAILED disc is too rare or too common");
        });
        wait(1.2, () -> shot("h_hand"));
        step("insert", this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        until("card or desktop", () -> !(boolean) quiet(os(), "busy"), 20, () -> {});
        wait(1.5, () -> key(GLFW.GLFW_KEY_ENTER));
        wait(1.5, () -> shot("h_card"));
        step("start", () -> {
            jerks();
            if (dark() == null) key(GLFW.GLFW_KEY_ENTER);
        });
        until("house is loaded", () -> dark() != null && field(dark(), "scene") != null, 20, () -> {});
        wait(2, () -> shot("h_menu"));
        step("jerks", () -> jerks("start horror"));
        step("exit once", () -> {
            put(dark(), "menuAt", 2);
            os().keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
            os().keyReleased(GLFW.GLFW_KEY_ENTER, 0, 0);
        });
        wait(0.6, () -> shot("h_exit"));
        step("settings", () -> {
            put(dark(), "menuAt", 1);
            os().keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
            os().keyReleased(GLFW.GLFW_KEY_ENTER, 0, 0);
        });
        wait(0.6, () -> shot("h_settings"));
        step("back", () -> key(GLFW.GLFW_KEY_ESCAPE));
        // ---- 1
        night(0);
        wait(3, () -> shot("h1_start"));
        double[] turned = {0, 0};
        step("mouse", () -> {
            LOG.info("SHOTS mouse: grabbed {}, window active {}", field(os(), "grabbed"), mc.isWindowActive());
            turned[0] = num("yaw");
            turned[1] = num("pitch");
            quiet(mc.mouseHandler, "onMove", mc.getWindow().getWindow(), mc.mouseHandler.xpos() + 120, mc.mouseHandler.ypos() + 40);
        });
        wait(0.4, () -> {
            LOG.info("SHOTS mouse turned the head by {} {}", num("yaw") - turned[0], num("pitch") - turned[1]);
            if (!(boolean) field(os(), "grabbed")) LOG.warn("SHOTS mouse is not grabbed here");
            else if (num("yaw") >= turned[0] - 0.1 || num("pitch") >= turned[1] - 0.02) LOG.error("SHOTS FAILED the mouse does not turn the head");
            face(0, 1.4, -8);
        });
        step("speed", () -> speed("horror_hall"));
        until("measured", () -> measured, 60, () -> {});
        walk(0, -1.9);
        walk(-1.7, -1.9);
        lookAt(-3.6, 1.0, -3.0);
        wait(0.3, () -> shot("h1_kitchen"));
        walk(-1.75, -3.55);
        lookAt(-2.45, 0.95, -4.6);
        wait(0.3, () -> shot("h1_window"));
        walk(-1.75, -1.9);
        lookAt(-0.95, 0, -2.1);
        wait(0.3, () -> shot("h1_threshold"));
        step("speed", () -> speed("horror_kitchen"));
        until("measured", () -> measured, 60, () -> {});
        touch("sw_kit");
        wait(0.3, () -> shot("h1_kitchen_dark"));
        walk(0, -1.9);
        walk(0, -4.9);
        walk(2.0, -4.9);
        lookAt(3.1, 1.0, -6.0);
        wait(0.3, () -> shot("h1_study"));
        walk(1.5, -5.7);
        lookAt(1.5, 1.4, -6.5);
        wait(0.3, () -> shot("h1_blinds"));
        walk(2.0, -4.9);
        touch("sw_study");
        reach(1, 5);
        walk(0, -4.9);
        walk(0, -1.1);
        touch("sw_hall");
        reach(2, 5);
        lookAt(-0.85, 1.3, -0.6);
        wait(0.3, () -> shot("h1_coat"));
        lookAt(0, 1.4, -8);
        wait(0.4, () -> shot("h1_dark"));
        walk(0, -3.7);
        reach(3, 20);
        lookAt(-1, 1.2, -1.9);
        wait(0.7, () -> shot("h1_again"));
        walk(0, -1.9);
        walk(-1.5, -1.9);
        wait(1, () -> shot("h1_chair"));
        walk(0, -1.9);
        walk(0, -6.3);
        lookAt(-0.95, 2.1, -6.3);
        wait(0.3, () -> shot("h1_doortop"));
        touch("d_bed");
        wait(1, () -> {});
        walk(-1.9, -6.3);
        lookAt(-3.9, 0.7, -7);
        wait(0.4, () -> shot("h1_bed"));
        touch("bed");
        slept(0);
        // ---- 2
        night(1);
        wait(4.2, () -> shot("h2_ring"));
        walk(0.1, -1.7);
        lookAt(0.7, 0.8, -1.6);
        wait(0.4, () -> shot("h2_phone"));
        touch("phone");
        wait(7.2, () -> shot("h2_voice"));
        reach(2, 20);
        wait(3.2, () -> {});
        walk(0.05, -0.9);
        touch("front");
        reach(3, 5);
        wait(3, () -> shot("h2_eye"));
        until("he turned", () -> num("t") > 5.3 || hstep() > 3, 20, () -> shot("h2_eye_turned"));
        reach(4, 10);
        wait(1, () -> shot("h2_dark"));
        walk(0.1, -1.7);
        touch("phone");
        reach(6, 20);
        lookAt(-0.9, 1.2, -6.3);
        wait(0.6, () -> shot("h2_bedroom"));
        walk(0, -6.3);
        walk(-1.9, -6.3);
        touch("bed");
        slept(1);
        // ---- 3
        night(2);
        wait(3.4, () -> shot("h3_start"));
        walk(0, -1.1);
        lookAt(-0.85, 1.45, -0.55);
        wait(4.5, () -> shot("h3_coat"));
        lookAt(0.62, 0.6, -1.4);
        wait(4.5, () -> shot("h3_phone"));
        lookAt(0.05, 0, -2.0);
        wait(4.5, () -> shot("h3_steps"));
        walk(0, -3.4);
        lookAt(-0.88, 1.58, -4.0);
        wait(3.5, () -> shot("h3_face"));
        lookAt(0, 1.2, -7.95);
        wait(2, () -> shot("h3_door"));
        walk(0, -4.6);
        lookAt(0, 1.2, -7.95);
        reach(1, 20);
        wait(4.5, () -> shot("h3_open"));
        walk(0, -7.55);
        slept(2);
        // ---- 4
        night(3);
        wait(3, () -> shot("h4_start"));
        walk(0, -1.9);
        walk(-1.6, -1.9);
        lookAt(-2.6, 1.0, -4.6);
        wait(0.6, () -> shot("h4_man"));
        lookAt(-2.35, 1.5, -4.6);
        reach(1, 6);
        wait(0.5, () -> shot("h4_man2"));
        lookAt(-5, 1.2, -1);
        wait(2.5, () -> lookAtNow(-2.35, 1.5, -4.6));
        wait(0.4, () -> shot("h4_empty"));
        lookAt(-2.68, 0.8, -2.5);
        wait(0.4, () -> shot("h4_key"));
        touch("key");
        reach(2, 4);
        walk(-1.75, -2.2);
        walk(-1.75, -3.55);
        walk(-3.0, -3.45);
        lookAt(-4.5, 1.0, -3.9);
        wait(0.3, () -> shot("h4_fridge"));
        lookAt(-5.05, 1.1, -3.3);
        wait(0.3, () -> shot("h4_note"));
        lookAt(-2.45, 1.4, -4.6);
        wait(0.3, () -> shot("h4_yard"));
        touch("fridge");
        wait(2.6, () -> lookAtNow(-1, 1.4, -2.2));
        until("he is here", () -> hstep() >= 4, 10, () -> {});
        wait(0.12, () -> shot("h4_jump"));
        reach(5, 10);
        walk(-1.75, -3.55);
        walk(-1.75, -1.9);
        walk(0, -1.9);
        walk(0, -0.95);
        touch("front");
        reach(6, 5);
        wait(1.5, () -> shot("h4_locked"));
        until("in the dark", () -> hmenu() || num("t") > 13, 20, () -> shot("h4_inside"));
        slept(3);
        // ---- 5
        night(4);
        walk(0, -4.9);
        lookAt(2, 1.3, -5.5);
        wait(0.4, () -> shot("h5_door"));
        walk(2.2, -4.9);
        reach(1, 5);
        walk(2.9, -4.75);
        lookAt(3.1, 1.12, -5.9);
        reach(2, 10);
        wait(3.4, () -> shot("h5_monitor"));
        step("speed", () -> speed("horror_monitor"));
        until("measured", () -> measured, 60, () -> {});
        wait(1.4, () -> shot("h5_monitor2"));
        walk(2.6, -4.5);
        lookAt(2.0, 0.0, -4.2);
        wait(0.4, () -> shot("h5_floor"));
        touch("key2");
        reach(3, 4);
        wait(0.6, () -> shot("h5_static"));
        walk(1.6, -4.6);
        touch("d_study");
        wait(1, () -> {});
        walk(0.45, -4.9);
        reach(4, 6);
        wait(0.1, () -> lookAtNow(field4("x"), 1.5, field4("z")));
        wait(0.3, () -> shot("h5_hall"));
        slept(4);
        // ---- 6
        night(5);
        wait(2, () -> {});
        walk(0.1, -1.7);
        touch("phone");
        reach(2, 30);
        lookAt(0, 1.4, -8);
        wait(1.6, () -> shot("h6_open"));
        walk(0, -7.55);
        reach(3, 10);
        wait(1.6, () -> shot("h6_there"));
        step("speed", () -> speed("horror_long"));
        until("measured", () -> measured, 60, () -> {});
        walk(20, -8);
        lookAt(20.9, 0.7, -9);
        wait(0.3, () -> shot("h6_wall"));
        walk(20.2, -6);
        wait(0.3, () -> shot("h6_same"));
        double[] back = {0};
        until("touch him", () -> {
            if (back[0]++ == 0) os().keyPressed(GLFW.GLFW_KEY_W, 0, 0);
            face(20, 1.4, -19);
            return num("z") > -2 && back[0] > 5;
        }, 30, () -> {
            os().keyReleased(GLFW.GLFW_KEY_W, 0, 0);
            LOG.info("SHOTS horror back at the start: step {}", hstep());
        });
        wait(0.3, () -> shot("h6_caught"));
        walk(20, -5);
        touch("d_hide");
        wait(1, () -> shot("h6_closet"));
        walk(18.3, -5);
        step("turn round", () -> lookAtNow(20, 1.3, -5));
        touch("d_hide");
        reach(4, 6);
        wait(0.4, () -> shot("h6_inside"));
        touch("d_hide");
        wait(1, () -> {});
        walk(20, -5);
        walk(20, -13);
        lookAt(20.9, 1.2, -15);
        wait(3, () -> shot("h6_shut"));
        walk(20, -19.5);
        slept(5);
        // ---- 7
        night(6);
        wait(3, () -> shot("h7_start"));
        walk(20, -11);
        wait(0.4, () -> shot("h7_near"));
        walk(20, -13.6);
        wait(0.2, () -> shot("h7_light"));
        walk(20, -15.0);
        reach(1, 6);
        wait(3, () -> shot("h7_face"));
        reach(2, 15);
        wait(3, () -> shot("h7_back"));
        wait(6, () -> shot("h7_back2"));
        reach(3, 15);
        wait(4, () -> shot("h7_end"));
        slept(6);
        wait(1, () -> {
            shot("h_menu_done");
            LOG.info("SHOTS horror done {} run {}", field(tale(), "done"), field(tale(), "run"));
            if (!(boolean) field(tale(), "done")) LOG.error("SHOTS FAILED the story is not finished");
        });
        step("exit", () -> {
            put(dark(), "menuAt", 2);
            os().keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        });
        until("desktop", () -> dark() == null, 10, () -> {});
        // ---- помехи, чат и письма на компьютере
        wait(1.5, () -> {});
        step("static", () -> quiet(haunt(), "hiss", 1500));
        wait(0.25, () -> shot("h_hiss"));
        wait(0.5, () -> shot("h_hiss2"));
        for (int i = 0; i < 7; i++) {
            step("he writes", () -> LOG.info("SHOTS he writes: {}", quiet(haunt(), "happen", "chat")));
            until("written", () -> !(boolean) quiet(field(haunt(), "stranger"), "busy"), 60, () -> {});
        }
        for (int i = 0; i < 8; i++) step("letter", () -> LOG.info("SHOTS letter: {}", quiet(haunt(), "happen", "mail")));
        wait(1, () -> shot("h_notes"));
        step("chat", () -> {
            for (String id : new String[] {"chat", "mail"}) com.retrotech.client.os.Installed.restore(id);
            os().openId("chat");
        });
        wait(1.5, () -> shot("h_chat_list"));
        step("room", () -> openHim(app("chat")));
        wait(1.2, () -> shot("h_chat"));
        step("say", () -> com.retrotech.client.chat.ClientChat.sendMsg(com.retrotech.api.OsGuests.ROOM, null, 0, "кто ты?", List.of(), List.of()));
        wait(1.5, () -> shot("h_chat_typing"));
        until("answered", () -> !(boolean) quiet(field(haunt(), "stranger"), "busy"), 30, () -> {});
        wait(0.6, () -> shot("h_chat_reply"));
        step("mail", () -> os().openId("mail"));
        wait(1.5, () -> shot("h_mail"));
        step("letter", () -> window(200, 70));
        wait(1.0, () -> shot("h_letter"));
        step("away", () -> mc.setScreen(null));
        wait(1, () -> {});
        server("signed disc", (lv, p) -> {
            com.retrotech.block.ComputerBlock.ejectDisc(lv, pos, p);
        });
        wait(0.5, () -> {});
        server("disc in hand", (lv, p) -> {
            for (var e : lv.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(12))) if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.getItem().getItem()).getPath().equals("disc")) {
                p.setItemInHand(InteractionHand.MAIN_HAND, e.getItem().copy());
                e.discard();
            }
            if (p.getInventory().getItem(1).is(stack("retrotech_horror:disc").getItem())) {     // в творческом первый диск остаётся в руке, вынутый — рядом
                p.setItemInHand(InteractionHand.MAIN_HAND, p.getInventory().getItem(1).copy());
                p.getInventory().setItem(1, ItemStack.EMPTY);
            }
            LOG.info("SHOTS disc after the game: {} {}", p.getMainHandItem(), p.getMainHandItem().getComponents().stream().map(String::valueOf).filter(x -> x.contains("horror")).toList());
        });
        wait(1, () -> shot("h_signed"));
        // ---- телефон
        server("phone in hand", (lv, p) -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, stack("retrotech:phone"));
            lv.setDayTime(15500);
        });
        step("no surprises", () -> put(tale(), "wait", 1000000));
        for (int c = 0; c < 4; c++) {
            int k = c;
            wait(1.5, () -> {
                boolean ok = (boolean) quiet(haunt(), "happen", "call");
                LOG.info("SHOTS call {}: {}", k, ok);
                if (!ok) LOG.error("SHOTS FAILED he does not call");
            });
            wait(1.5, () -> com.retrotech.client.phone.Phone.open(InteractionHand.MAIN_HAND));
            if (k == 0) wait(1.5, () -> shot("h_ringing"));
            wait(1.5, () -> com.retrotech.client.phone.ClientCalls.answer());
            wait(k == 1 ? 7.5 : 6.5, () -> shot("h_call" + k));
            until("hangs up", () -> !com.retrotech.client.phone.ClientCalls.busy(), 30, () -> {});
            step("away", () -> mc.setScreen(null));
            wait(4, () -> {});
        }
        openPhone();
        step("phone static", () -> quiet(haunt(), "hiss", 1500));
        wait(0.2, () -> shot("h_phone_hiss"));
        step("home", () -> quiet(phone(), "goHome"));
        wait(1, () -> {});
        step("install", () -> put(quiet(phone(), "prefs"), "installed", new java.util.ArrayList<>(List.of("a:msgs"))));
        step("phone chat", () -> quiet(phone(), "openById", "a:msgs", 52, 70, 20, 20));
        wait(1.5, () -> shot("h_phone_list"));
        step("room", () -> quiet(field(phone(), "msgs"), "openRoom", com.retrotech.api.OsGuests.ROOM));
        wait(1.5, () -> shot("h_phone_chat"));
        step("away", () -> mc.setScreen(null));
        // ---- фото
        server("camera", (lv, p) -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, stack("retrotech:camera_sakura"));
            p.teleportTo(lv, p.getX() + 0.5, lv.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, p.getBlockX(), p.getBlockZ() + 60), p.getZ() + 60, 0, 4);
            for (int i = 0; i < 9; i++) lv.setBlock(p.blockPosition().offset(-4 + i, i % 3, -9), Blocks.CHERRY_LEAVES.defaultBlockState(), 2);
        });
        step("he will be there", () -> flag("Figure", "always", true));
        for (int i = 0; i < 4; i++) {
            int k = i;
            wait(1, () -> {
                mc.player.setYRot(k * 90);
                mc.player.setXRot(4);
                mc.options.keyUse.setDown(true);
            });
            wait(1.6, com.retrotech.client.camera.PhotoCam::click);
            wait(1.6, () -> {
                shot("h_photo" + k);
                mc.options.keyUse.setDown(false);
            });
        }
        for (int i = 0; i < 4; i++) {
            int k = i;
            wait(1, () -> {
                mc.player.setYRot(k * 90 + 30);
                mc.options.keyUse.setDown(true);
            });
            wait(1, com.retrotech.client.camera.PhotoCam::middle);
            wait(1.6, com.retrotech.client.camera.PhotoCam::click);
            wait(1.6, () -> {
                if (k == 0) shot("h_selfie");
                mc.options.keyUse.setDown(false);
            });
        }
        wait(2, () -> LOG.info("SHOTS photos with him: {}", field(tale(), "photos")));
        step("photos on disk", () -> {
            File dir = new File(mc.gameDirectory, "photos");
            try (var st = java.nio.file.Files.walk(dir.toPath())) {
                int n = 0;
                for (var f : (Iterable<java.nio.file.Path>) st.filter(x -> x.toString().endsWith(".png")).sorted()::iterator) if (n < 9) java.nio.file.Files.copy(f, new File(mc.gameDirectory, "shots/hp_" + n++ + ".png").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                LOG.info("SHOTS photo files {}", n);
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
        });
        // ---- письмо с диском на третью ночь
        server("third night", (lv, p) -> {
            p.getInventory().clearContent();
            p.teleportTo(lv, pos.getX() + 0.5, pos.getY() - 1, pos.getZ() - 2.5, 0, 10);
            lv.setDayTime(2 * 24000L + 17000);
        });
        wait(12, this::use);
        until("computer opens", () -> mc.screen instanceof OsScreen, 20, () -> {});
        until("card or desktop", () -> !(boolean) quiet(os(), "busy"), 20, () -> {});
        wait(1.5, () -> key(GLFW.GLFW_KEY_ENTER));
        wait(1, () -> os().openId("mail"));
        wait(1.5, () -> window(200, 70));
        wait(1, () -> shot("h_disc_letter"));
        step("away", () -> mc.setScreen(null));
        step("tale", () -> LOG.info("SHOTS chat lines {} letters {} calls {}", ((List<?>) field(tale(), "chat")).size(), ((List<?>) field(tale(), "mail")).size(), field(tale(), "calls")));
    }

    private double field4(String n) { return ((Number) field(field(field(dark(), "scene"), "man"), n)).doubleValue(); }

    private void lookAtNow(double x, double y, double z) { face(x, y, z); }

    /** Открыть его переписку, как по щелчку в списке. */
    private void openHim(Object app) {
        try {
            quiet(app, "openRoom", com.retrotech.api.OsGuests.ROOM);
        } catch (IllegalStateException e) {
            LOG.error("SHOTS FAILED cannot open the room {}", e.toString());
        }
    }

    // ------------------------------------------------------------------ скорость: сколько занимает кадр ОС
    private String measuring;
    private boolean measured;
    private int frames;
    private long spent;
    private long ownSpent;

    private void speed(String name) {
        measuring = name;
        measured = false;
        frames = 0;
        spent = 0;
        ownSpent = 0;
    }

    private void measure() {
        if (measuring == null || !(mc.screen instanceof OsScreen s)) return;
        GL11.glFinish();
        var threads = java.lang.management.ManagementFactory.getThreadMXBean();
        long own = threads.getCurrentThreadCpuTime();             // без ожидания программной отрисовки: её считают другие потоки
        long t = System.nanoTime();
        s.renderMonitor(0);
        long cpu = System.nanoTime() - t;
        ownSpent += threads.getCurrentThreadCpuTime() - own;
        GL11.glFinish();
        long all = System.nanoTime() - t;
        spent += cpu;
        if (++frames < 60) return;
        LOG.info("SHOTS speed {}: own {} ms, cpu {} ms per frame, last frame with software GL {} ms, fps {}", measuring, String.format("%.3f", ownSpent / 1e6 / frames), String.format("%.3f", spent / 1e6 / frames), String.format("%.2f", all / 1e6), mc.getFps());
        measuring = null;
        measured = true;
    }
}

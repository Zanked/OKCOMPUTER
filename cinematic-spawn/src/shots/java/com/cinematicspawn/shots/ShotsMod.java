package com.cinematicspawn.shots;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.cinematicspawn.Kind;
import com.cinematicspawn.Prefs;
import com.cinematicspawn.client.DeathCard;
import com.cinematicspawn.client.Film;
import com.cinematicspawn.client.Scenes;
import com.cinematicspawn.client.Tickets;
import com.cinematicspawn.client.ui.Paper;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/** Проверка в настоящей игре: каждая сценка по кадрам, потом настоящие вход, телепорт, смерть, портал и пробуждение. */
@Mod(value = "cinematic_spawn_shots", dist = Dist.CLIENT)
public class ShotsMod {
    static final Logger LOG = LogUtils.getLogger();
    private record Step(String name, BooleanSupplier when, double max, Runnable run) {}
    private interface OnServer { void run(ServerLevel lv, ServerPlayer p) throws Exception; }

    private final Minecraft mc = Minecraft.getInstance();
    private final Deque<Step> steps = new ArrayDeque<>();
    private long stepAt = System.nanoTime(), cpu0, cpuSum;
    private int shots, frames, fails, hold = -1, held;
    private boolean measure, failed;
    private BlockPos o;
    private float health;

    public ShotsMod(IEventBus bus) {
        if (System.getenv("OLD_KEYS") != null) NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Opening e) -> {
            if (!(e.getNewScreen() instanceof TitleScreen)) return;
            for (String[] k : new String[][]{{"key.my_closet.bag", "f6"}, {"key.city_garage.horn", "f7"}, {"key.cinematic_spawn.open", "f8"}})
                for (var m : mc.options.keyMappings) if (m.getName().equals(k[0])) {
                    LOG.info("SHOTS old key {} is {}", k[0], m.saveString());
                    if (!m.saveString().equals("key.keyboard." + k[1])) LOG.error("SHOTS FAILED the old key {} is lost", k[0]);
                }
            if (!net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("cinematic_spawn.json").toFile().exists()) LOG.error("SHOTS FAILED old settings are lost");
        });
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> {
            cpu0 = cpu();
            if (hold >= 0 && scene() != null) {
                if ((boolean) get(scene(), "started")) {
                    set(scene(), "age", hold);
                    held++;
                }
            }
        });
        NeoForge.EVENT_BUS.addListener(this::frame);
        if (Boolean.getBoolean("shots.net")) net();
        else script();
    }

    static void bad(String s) { LOG.error("SHOTS FAILED {}", s); }

    private void script() {
        until("title", () -> mc.screen instanceof TitleScreen && mc.getOverlay() == null, 300, () -> mc.createWorldOpenFlows().createFreshLevel("shots", new LevelSettings("Тихий город", GameType.CREATIVE, false, Difficulty.EASY, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(7, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen));
        until("world", () -> mc.level != null && mc.player != null && mc.getSingleplayerServer() != null, 300, () -> {});
        until("the first scene", this::film, 60, () -> LOG.info("SHOTS the first scene began: {}", what()));
        for (int i = 0; i < 9; i++) { int k = i; wait(i == 0 ? 0.05 : i < 4 ? 0.35 : 0.8, () -> { shot("first" + k); if (film()) LOG.info("SHOTS first {}: t {}, ready {}, waited {}, screen {}, compiled {}, all {}, chunk {}, {}", k, call(scene(), "time", 0F), get(scene(), "ready"), get(scene(), "wait"), mc.screen, mc.levelRenderer.isSectionCompiled(mc.player.blockPosition()), mc.levelRenderer.hasRenderedAllSections(), mc.level.hasChunkAt(mc.player.blockPosition()), mc.levelRenderer.getSectionStatistics()); }); }
        until("the first scene ends", () -> !film(), 60, () -> LOG.info("SHOTS the first scene ended"));
        server("street", (lv, p) -> {
            lv.setDayTime(5000);
            lv.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lv.getServer());
            lv.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lv.getServer());
            lv.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lv.getServer());
            o = new BlockPos(8, lv.getMinBuildHeight() + 4, 8);
            Street.street(lv, o);
            lv.setDefaultSpawnPos(o.offset(2, 0, 5), 0);
            var ench = lv.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SHARPNESS);
            ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
            sword.enchant(ench, 3);
            p.getInventory().setItem(0, sword);
            p.getInventory().selected = 0;
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
            go(lv, p, 20.5, 0, 4.6, 180, 0);
        });
        until("teleport shown", this::film, 20, () -> LOG.info("SHOTS after the first teleport: {}", what()));
        until("teleport ended", () -> !film(), 30, () -> {});
        server("place", (lv, p) -> { p.getInventory().armor.clear(); for (var a : lv.getServer().getAdvancements().getAllAdvancements()) for (String c : a.value().criteria().keySet()) p.getAdvancements().award(a, c); go(lv, p, 12, 0, 4.6, 180, 0); });
        wait(1, () -> {});
        server("place", (lv, p) -> go(lv, p, 0.5, 0, 4.6, 180, 0));
        wait(14, () -> { mc.getToasts().clear(); mc.gui.getChat().clearMessages(true); });
        wait(1, () -> {});
        // ---- по кадрам
        play("join", Kind.JOIN, 0, 2, 16, 34, 46, 56, 64, 74, 84, 96, 108, 124, 136);
        play("tp", Kind.TELEPORT, 0, 24, 34, 44, 56, 66);
        server("armour", (lv, p) -> { p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE)); p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS)); });
        play("death", Kind.DEATH, 0, 8, 20, 30, 42);
        play("taxi", Kind.RESPAWN, 1, 24, 34, 39, 43, 46, 49, 51, 53, 55, 58, 62, 67, 73, 80, 84);
        crowd();
        play("booth", Kind.TELEPORT, 1, 26, 32, 40, 48, 58, 66);
        play("lift", Kind.PORTAL, 1, 26, 34, 44, 54, 64, 74);
        server("night", (lv, p) -> lv.setDayTime(18000));
        play("night", Kind.RESPAWN, 0, 6, 26, 36);
        play("nighttaxi", Kind.RESPAWN, 1, 20, 50, 80);
        play("nightjoin", Kind.JOIN, 0, 16, 34, 60);
        server("day", (lv, p) -> lv.setDayTime(23600));
        play("dawn", Kind.JOIN, 0, 20, 62);
        server("noon", (lv, p) -> lv.setDayTime(5000));
        // ---- пропуск пробелом
        step("skip", () -> { prefs(0, 63); preview(Kind.TELEPORT); });
        wait(1.2, () -> { if (!film()) bad("nothing to skip"); call(Film.class, "skip"); });
        wait(0.2, () -> { if (film()) bad("space did not skip"); shot("skipping"); });
        wait(1.0, () -> { shot("skipped"); if ((boolean) call(Film.class, "busy")) bad("camera did not return"); });
        // ---- касса
        step("tickets", () -> { prefs(2, 63); mc.setScreen(new Tickets(null)); point(5, 5); });
        wait(0.8, () -> shot("tickets"));
        wait(0.2, () -> { point(corner(60), corner2(170)); });
        wait(0.3, () -> { shot("tickets_hover"); mc.screen.mouseClicked(0, 0, 0); });
        wait(0.15, () -> shot("tickets_tear"));
        wait(0.8, () -> { shot("tickets_off"); if (prefs().on(Kind.JOIN)) bad("the ticket did not turn off"); mc.screen.mouseClicked(0, 0, 0); });
        wait(0.8, () -> { if (!prefs().on(Kind.JOIN)) bad("the ticket did not turn on"); point(corner(255), corner2(170 + 59)); mc.screen.mouseClicked(0, 0, 0); });
        until("play from the ticket", this::film, 10, () -> { if (mc.screen != null) bad("the window did not close"); });
        until("back to the tickets", () -> mc.screen instanceof Tickets, 30, () -> {});
        step("close", () -> mc.screen.onClose());
        // ---- настоящий телепорт и защита
        server("tp", (lv, p) -> { p.setGameMode(GameType.SURVIVAL); prefs(0, 63); go(lv, p, 24.5, 0, -5.5, 0, 0); });
        until("tp scene", this::film, 10, () -> {});
        server("hurt", (lv, p) -> { health = p.getHealth(); p.hurt(lv.damageSources().generic(), 6); if (p.getHealth() < health) bad("hurt during the scene"); });
        until("tp ended", () -> !film(), 30, () -> {});
        wait(1.5, () -> {});
        server("hurt later", (lv, p) -> { p.invulnerableTime = 0; p.hurt(lv.damageSources().generic(), 2); if (p.getHealth() >= health) bad("still cannot be hurt after the scene"); p.setHealth(20); });
        server("small step", (lv, p) -> go(lv, p, 20.5, 0, -5.5, 0, 0));
        wait(0.8, () -> { if (film()) bad("a small step looks like a teleport"); });
        // ---- настоящая смерть
        server("die", (lv, p) -> p.hurt(lv.damageSources().fall(), 100));
        wait(1.0, () -> { shot("dying"); if (!(mc.screen instanceof DeathCard)) bad("no ticket after death: " + mc.screen); });
        wait(3.0, () -> { shot("dead"); if (!film()) bad("no camera after death"); if (String.valueOf(get(mc.screen, "cause")).isEmpty()) bad("no cause on the ticket"); int[] c = card(); point(c[0], c[1]); });
        wait(0.3, () -> { shot("dead_hover"); mc.screen.mouseClicked(0, 0, 0); });
        wait(0.3, () -> shot("dead_tear"));
        until("alive", () -> mc.player != null && !mc.player.isDeadOrDying() && film(), 20, () -> LOG.info("SHOTS after death: {}", what()));
        wait(1.4, () -> shot("respawn_live"));
        until("respawn ended", () -> !film(), 30, () -> { if (mc.screen != null) bad("a window is left: " + mc.screen); });
        // ---- выключенные моменты
        step("off", () -> prefs(0, 0));
        wait(0.6, () -> {});
        server("tp off", (lv, p) -> go(lv, p, -10.5, 0, 5.5, 0, 0));
        wait(1.0, () -> { if (film()) bad("a switched off moment is shown"); });
        server("die off", (lv, p) -> p.kill());
        wait(1.5, () -> { if (mc.screen instanceof DeathCard || !(mc.screen instanceof net.minecraft.client.gui.screens.DeathScreen)) bad("not the usual death screen: " + mc.screen); mc.player.respawn(); mc.setScreen(null); });
        wait(1.5, () -> prefs(0, 63));
        // ---- сон
        server("bed", (lv, p) -> { p.setGameMode(GameType.CREATIVE); go(lv, p, 42.5, 0, 3.5, 180, 10); });
        until("bed tp", this::film, 10, () -> {});
        wait(1.4, () -> shot("indoor"));
        until("bed tp ended", () -> !film(), 30, () -> {});
        play("home", Kind.JOIN, 0, 34, 60, 78, 83, 90, 100, 120);
        server("cave", (lv, p) -> { for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) for (int y = 0; y < 130; y++) lv.setBlock(o.offset(56 + x, y, 20 + z), (y > 4 || Math.abs(x) == 4 || Math.abs(z) == 4 ? net.minecraft.world.level.block.Blocks.STONE : net.minecraft.world.level.block.Blocks.AIR).defaultBlockState(), 2); go(lv, p, 56.5, 0, 20.5, 180, 0); });
        until("cave tp", this::film, 10, () -> {});
        until("cave tp ended", () -> !film(), 30, () -> {});
        step("under a tower", () -> preview(Kind.JOIN));
        for (int i = 0; i < 7; i++) { int k = i; wait(0.9, () -> shot("tower" + k)); }
        until("tower ended", () -> !film(), 30, () -> {});
        server("turn", (lv, p) -> go(lv, p, 42.5, 0, 4.5, -60, 5));
        server("sleep", (lv, p) -> { lv.setDayTime(15000); p.startSleeping(o.offset(42, 0, 1)); });
        wait(1.0, () -> {});
        server("wake", (lv, p) -> { lv.setDayTime(24000); p.stopSleepInBed(false, false); });
        until("wake scene", this::film, 10, () -> {});
        hold("wake", 0, 6, 12, 18);
        until("wake ended", () -> !film(), 20, () -> {});
        // ---- Незер
        server("nether", (lv, p) -> {
            ServerLevel n = lv.getServer().getLevel(Level.NETHER);
            BlockPos q = new BlockPos(8, 64, 8);
            for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) for (int y = -1; y < 9; y++) n.setBlock(q.offset(x, y, z), (y < 0 ? net.minecraft.world.level.block.Blocks.NETHER_BRICKS : net.minecraft.world.level.block.Blocks.AIR).defaultBlockState(), 2);
            p.teleportTo(n, 8.5, 64, 8.5, 0, 0);
            prefs(1, 63);
        });
        until("nether scene", () -> film() && mc.level.dimension() == Level.NETHER, 30, () -> LOG.info("SHOTS nether: {}", what()));
        hold("nether", 22, 34);
        until("nether ended", () -> !film(), 30, () -> {});
        server("home", (lv, p) -> { var w = lv.getServer().overworld(); p.teleportTo(w, o.getX() + 0.5, o.getY(), o.getZ() + 4.6, 180, 0); });
        until("home scene", this::film, 30, () -> {});
        until("home ended", () -> !film(), 30, () -> {});
        // ---- скорость
        bench("still");
        for (int s = 0; s < 2; s++) {
            int k = s;
            step("bench", () -> { prefs(k, 63); preview(Kind.TELEPORT); hold = 40; });
            bench(k == 0 ? "light" : "city");
            step("free", () -> { hold = -1; call(Film.class, "skip"); });
            wait(1.2, () -> {});
        }
        step("count", () -> { if ((int) call(Scenes.class, "count") != 0) bad("scenes are left"); });
        wait(0.5, this::finish);
    }

    /** Такси не останавливается там, где кто-то стоит, а прохожего, который зашёл в машину, не видно. */
    private void crowd() {
        step("city", () -> prefs(1, 63));
        step("empty street", () -> preview(Kind.RESPAWN));
        wait(0.3, () -> {
            Object v = get(scene(), "s");
            if (!v.toString().contains("TAXI")) bad("no taxi on an empty street: " + v);
            plan = ((com.cinematicspawn.Show) v).plan();
            at = ((com.cinematicspawn.Show) v).at();
            call(Film.class, "skip");
        });
        wait(1, () -> {});
        server("people", (lv, p) -> { var c = com.cinematicspawn.client.City.taxiAt(at, plan, 0.4); for (int i = 0; i < 3; i++) { var q = net.minecraft.world.entity.EntityType.VILLAGER.create(lv); q.setNoAi(true); q.addTag("shots"); q.setPos(c.x + i * 0.8 - 0.8, c.y, c.z + 0.2); lv.addFreshEntity(q); } });
        wait(0.6, () -> preview(Kind.RESPAWN));
        wait(1.2, () -> {
            var v = (com.cinematicspawn.Show) get(scene(), "s");
            LOG.info("SHOTS with people on the spot: {} {}", v.style(), v.plan());
            if (v.style() == com.cinematicspawn.Style.TAXI && v.plan() == plan) bad("the taxi drives into people");
            shot("people");
            call(Film.class, "skip");
        });
        wait(1, () -> {});
        server("away", (lv, p) -> lv.getEntities(net.minecraft.world.entity.EntityType.VILLAGER, q -> q.getTags().contains("shots")).forEach(q -> q.teleportTo(q.getX(), q.getY() + 30, q.getZ())));
        wait(0.6, () -> preview(Kind.RESPAWN));
        step("hold", () -> hold = 46);
        wait(0.5, () -> {});
        server("people inside", (lv, p) -> { var c = com.cinematicspawn.client.City.taxiAt(at, plan, -0.9); lv.getEntities(net.minecraft.world.entity.EntityType.VILLAGER, q -> q.getTags().contains("shots")).forEach(q -> q.teleportTo(c.x, c.y, c.z)); });
        wait(1, () -> shot("people_inside"));
        step("free", () -> { hold = -1; call(Film.class, "skip"); });
        server("gone", (lv, p) -> lv.getEntities(net.minecraft.world.entity.EntityType.VILLAGER, q -> q.getTags().contains("shots")).forEach(q -> q.discard()));
        wait(1, () -> {});
    }
    private int plan;
    private net.minecraft.world.phys.Vec3 at;

    private void finish() {
        LOG.info("SHOTS finished, {} pictures, {} failures", shots, fails);
        mc.stop();
    }

    // ---------------------------------------------------------------- двое на сервере
    private void net() {
        boolean m = mc.getUser().getName().equals("Murzik");
        step("prefs", () -> prefs(1, 63));
        until("world", () -> mc.level != null && mc.player != null, 300, () -> {});
        until("friend", () -> mc.level.players().size() > 1, 300, () -> {});
        until("street", () -> mc.level.getBlockState(new BlockPos(8, mc.level.getMinBuildHeight() + 3, 8)).is(net.minecraft.world.level.block.Blocks.WHITE_CONCRETE) || mc.level.getBlockState(new BlockPos(8, mc.level.getMinBuildHeight() + 3, 9)).is(net.minecraft.world.level.block.Blocks.GRAY_CONCRETE), 120, () -> {});
        wait(9, () -> shot("start"));
        if (m) {
            for (int i = 0; i < 3; i++) {
                int k = i;
                until("friend scene" + i, () -> (int) call(Scenes.class, "count") > 0, 60, () -> {});
                for (int j = 0; j < 5; j++) wait(j == 0 ? 0.3 : 0.55, () -> shot("friend" + k));
                until("friend scene ends" + i, () -> (int) call(Scenes.class, "count") == 0, 60, () -> {});
            }
            wait(2, () -> shot("friend_last"));
        } else wait(56, () -> { shot("last"); if (!film()) bad("no camera after death"); if (mc.screen instanceof DeathCard c && String.valueOf(get(c, "cause")).isEmpty()) bad("no cause on the ticket"); if (mc.screen instanceof DeathCard) { mc.player.respawn(); } });
        wait(5, () -> { if (!m) shot("respawned"); finish(); });
    }

    // ---------------------------------------------------------------- помощники
    private void play(String name, Kind k, int style, int... at) {
        step(name, () -> { prefs(style, 63); preview(k); });
        until(name + " started", this::film, 10, () -> LOG.info("SHOTS {}: {}", name, what()));
        hold(name, at);
        step(name + " skip", () -> { if (film()) call(Film.class, "skip"); });
        until(name + " back", () -> !(boolean) call(Film.class, "busy"), 10, () -> {});
        wait(0.2, () -> {});
    }

    private void hold(String name, int... at) {
        for (int t : at) {
            step("hold", () -> { hold = t; held = 0; });
            until("held", () -> held > 3, 60, () -> shot(name + t));
        }
        step("free", () -> hold = -1);
    }

    private boolean film() { return scene() != null; }
    private Object scene() { return stat(Film.class, "scene"); }
    private String what() { return scene() == null ? "nothing" : String.valueOf(get(scene(), "s")); }
    private void preview(Kind k) { call(Scenes.class, "preview", k); }
    private Prefs prefs() { try { return (Prefs) call(Class.forName("com.cinematicspawn.client.Settings"), "prefs"); } catch (ClassNotFoundException e) { throw new IllegalStateException(e); } }
    private void prefs(int style, int mask) { try { call(Class.forName("com.cinematicspawn.client.Settings"), "set", new Prefs(style, mask, 1, 0)); } catch (ClassNotFoundException e) { throw new IllegalStateException(e); } }

    private static Object call(Class<?> c, String f, Object... a) {
        try {
            for (Method m : c.getDeclaredMethods()) if (m.getName().equals(f) && m.getParameterCount() == a.length) {
                m.setAccessible(true);
                return m.invoke(null, a);
            }
            throw new NoSuchMethodException(f);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    private static Object call(Object on, String f, Object... a) {
        try {
            for (Method m : on.getClass().getDeclaredMethods()) if (m.getName().equals(f) && m.getParameterCount() == a.length) {
                m.setAccessible(true);
                return m.invoke(on, a);
            }
            throw new NoSuchMethodException(f);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    private static Object stat(Class<?> c, String f) {
        try {
            Field q = c.getDeclaredField(f);
            q.setAccessible(true);
            return q.get(null);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    private static Object get(Object on, String f) {
        try {
            Field q = on.getClass().getDeclaredField(f);
            q.setAccessible(true);
            return q.get(on);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    private static void set(Object on, String f, Object v) {
        try {
            Field q = on.getClass().getDeclaredField(f);
            q.setAccessible(true);
            q.set(on, v);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private void point(double lx, double ly) {
        Paper q = (Paper) mc.screen;
        try {
            for (String n : new String[]{"xpos", "ypos"}) {
                Field f = net.minecraft.client.MouseHandler.class.getDeclaredField(n);
                f.setAccessible(true);
                f.setDouble(mc.mouseHandler, n.equals("xpos") ? lx / q.W * mc.getWindow().getScreenWidth() : ly / q.H * mc.getWindow().getScreenHeight());
            }
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    private double corner(int dx) { return (((Paper) mc.screen).W - 604) / 2 + dx; }
    private double corner2(int dy) { return (((Paper) mc.screen).H - 326) / 2 + dy; }
    private int[] card() { Paper q = (Paper) mc.screen; return new int[]{(q.W - 414) / 2 + 318 + 48, (int) Math.min(q.H * 0.60 - 71, q.H - 170) + 70}; }

    private void bench(String name) {
        wait(1, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(4, () -> { measure = false; LOG.info(String.format("SHOTS bench %s: %.3f ms per frame, %d frames", name, cpuSum / 1e6 / Math.max(1, frames), frames)); });
    }

    private void go(ServerLevel lv, ServerPlayer p, double x, double y, double z, float yaw, float pitch) {
        p.getAbilities().flying = false;
        p.onUpdateAbilities();
        p.teleportTo(lv, o.getX() + x, o.getY() + y, o.getZ() + z, yaw, pitch);
    }

    private double since() { return (System.nanoTime() - stepAt) / 1e9; }
    private void until(String name, BooleanSupplier when, double max, Runnable run) { steps.add(new Step(name, when, max, run)); }
    private void step(String name, Runnable run) { until(name, () -> true, 10, run); }

    private void wait(double sec, Runnable run) {
        long[] at = {0};
        until("wait", () -> {
            if (at[0] == 0) at[0] = System.nanoTime();
            return System.nanoTime() - at[0] > sec * 1e9;
        }, sec + 60, run);
    }

    private void server(String name, OnServer job) {
        boolean[] done = {false};
        step(name, () -> {
            var srv = mc.getSingleplayerServer();
            srv.execute(() -> {
                try {
                    job.run(srv.getPlayerList().getPlayers().get(0).serverLevel(), srv.getPlayerList().getPlayers().get(0));
                } catch (Throwable t) {
                    LOG.error("SHOTS FAILED on server: " + name, t);
                }
                done[0] = true;
            });
        });
        until("after " + name, () -> done[0], 60, () -> {});
    }

    private static long cpu() { return ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime(); }

    private void frame(RenderFrameEvent.Post e) {
        if (measure) {
            cpuSum += cpu() - cpu0;
            frames++;
        }
        if (failed || steps.isEmpty()) return;
        Step s = steps.peek();
        try {
            if (s.when.getAsBoolean()) {
                steps.poll();
                stepAt = System.nanoTime();
                s.run.run();
            } else if (since() > s.max) throw new IllegalStateException("too long: " + s.name);
        } catch (Throwable t) {
            LOG.error("SHOTS FAILED at " + s.name, t);
            shot("failed");
            steps.remove(s);
            hold = -1;
            stepAt = System.nanoTime();
            if (++fails < 8) return;
            failed = true;
            mc.stop();
        }
    }

    private void shot(String name) {
        File f = new File(mc.gameDirectory, String.format("shots/%02d_%s.png", ++shots, name));
        f.getParentFile().mkdirs();
        try (NativeImage im = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            im.writeToFile(f);
            LOG.info("SHOTS saved {}", f.getName());
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}

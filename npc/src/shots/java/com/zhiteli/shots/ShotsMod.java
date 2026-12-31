package com.zhiteli.shots;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.zhiteli.Zhiteli;
import com.zhiteli.client.Hud;
import com.zhiteli.client.TalkScreen;
import com.zhiteli.client.ui.Album;
import com.zhiteli.client.ui.Paper;
import com.zhiteli.client.ui.TownScreen;
import com.zhiteli.entity.Resident;
import com.zhiteli.look.Parts;
import com.zhiteli.net.Net;
import com.zhiteli.talk.*;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/** Проверка в настоящей игре: улица, жители, альбом, разговор, поручение, маршрут с дверью и лавкой, толпа. */
@Mod(value = "zhiteli_shots", dist = Dist.CLIENT)
public class ShotsMod {
    static final Logger LOG = LogUtils.getLogger();
    private record Step(String name, BooleanSupplier when, double max, Runnable run) {}
    private interface OnServer { void run(ServerLevel lv, ServerPlayer p) throws Exception; }

    private final Minecraft mc = Minecraft.getInstance();
    private final Deque<Step> steps = new ArrayDeque<>();
    private long stepAt = System.nanoTime(), cpu0, cpuSum;
    private int shots, frames, fails;
    private boolean measure, failed;
    private BlockPos o;
    private Resident hero, other, walker;
    private final Set<String> seen = new HashSet<>();

    public ShotsMod(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> cpu0 = cpu());
        NeoForge.EVENT_BUS.addListener(this::frame);
        if (Boolean.getBoolean("shots.net")) net();
        else script();
    }

    static void bad(String s) { LOG.error("SHOTS FAILED {}", s); }

    /** Улица: тротуар, дом с дверью, лавка из ступенек. */
    static void street(ServerLevel lv, BlockPos o) {
        for (int x = -24; x <= 24; x++) for (int z = -12; z <= 24; z++) {
            lv.setBlock(o.offset(x, -1, z), (z > 7 ? Blocks.GRAY_CONCRETE : (x + z) % 2 == 0 ? Blocks.SMOOTH_STONE : Blocks.POLISHED_ANDESITE).defaultBlockState(), 2);
            for (int y = 0; y < 8; y++) lv.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        }
        for (int x = -6; x <= 6; x++) for (int z = -9; z <= -2; z++) for (int y = 0; y <= 4; y++) {
            boolean wall = x == -6 || x == 6 || z == -9 || z == -2 || y == 4;
            if (wall) lv.setBlock(o.offset(x, y, z), (y == 4 ? Blocks.WHITE_CONCRETE : (x + y) % 5 == 0 ? Blocks.CYAN_TERRACOTTA : Blocks.TERRACOTTA).defaultBlockState(), 2);
            else lv.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        }
        for (int i = 0; i < 2; i++) lv.setBlock(o.offset(0, i, -2), Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, i == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER), 2);
        for (int x : new int[]{-4, -3, 3, 4}) lv.setBlock(o.offset(x, 1, -2), Blocks.GLASS.defaultBlockState(), 2);
        for (int x = 3; x <= 5; x++) lv.setBlock(o.offset(x, 0, 1), Blocks.QUARTZ_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH), 2);
        lv.setBlock(o.offset(0, 2, -5), Blocks.SEA_LANTERN.defaultBlockState(), 2);
    }

    static Resident put(ServerPlayer p, String preset, double x, double y, double z, float yaw, java.util.function.Consumer<Bio> more) {
        Parts.Preset k = Parts.PRESETS.stream().filter(q -> q.id().equals(preset)).findFirst().orElseThrow();
        Bio b = Bio.preset(k, "", "");
        more.accept(b);
        return Net.place(p, new Vec3(x, y, z), yaw, b);
    }

    static Route.Point pt(double x, double y, double z, int wait, String anim, float yaw) {
        Route.Point p = new Route.Point();
        p.x = x;
        p.y = y;
        p.z = z;
        p.wait = wait;
        p.anim = anim;
        p.yaw = yaw;
        return p;
    }

    private static final String[][] NAMES = {{"otto", "Отто", "Пекарь"}, {"lina", "Лина", "Цветочница"}, {"nori", "Нори", "Повар рамена"}};

    private void script() {
        until("title", () -> mc.screen instanceof TitleScreen && mc.getOverlay() == null, 300, () -> mc.createWorldOpenFlows().createFreshLevel("shots", new LevelSettings("shots", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(7, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen));
        until("world", () -> mc.level != null && mc.player != null && mc.screen == null && mc.getSingleplayerServer() != null, 300, () -> {});
        server("street", (lv, p) -> {
            lv.setDayTime(5000);
            lv.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lv.getServer());
            lv.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lv.getServer());
            o = new BlockPos(8, lv.getMinBuildHeight() + 4, 8);
            street(lv, o);
            for (int i = 0; i < Parts.PRESETS.size(); i++) {
                var k = Parts.PRESETS.get(i);
                put(p, k.id(), o.getX() - 5.5 + i % 8 * 1.6, o.getY(), o.getZ() + 9 - i / 8 * 1.7, 0, b -> { b.showName = false; b.watch = false; });
            }
            at(lv, p, 0, 2.9, 15.5, 0, 1.0, 6);
        });
        wait(4, () -> shot("people"));
        // лица
        for (int i = 0; i < 3; i++) {
            int k = i;
            look("faces" + i, -3.5 + i * 3.2, 1.62, 11.2, -3.5 + i * 3.2, 1.5, 9);
            wait(1.0, () -> shot("faces" + k));
        }
        server("clear", (lv, p) -> clear(lv));
        // ---- альбом: щелчок по земле
        server("album", (lv, p) -> {
            p.getInventory().clearContent();
            p.getInventory().setItem(0, new ItemStack(Zhiteli.ALBUM.get()));
            p.getInventory().setItem(1, new ItemStack(Items.CAKE));
            p.getInventory().setItem(2, new ItemStack(Items.BREAD, 12));
            p.getInventory().selected = 0;
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
            at(lv, p, 0, 1.62, 6, 0, 0, 3);
        });
        wait(1.0, this::use);
        until("opened", () -> mc.screen instanceof Album, 10, () -> {});
        wait(1.2, () -> shot("album_presets"));
        step("lina", () -> bio(b -> { b.look.set(preset("lina")); b.name = "Лина"; b.job = "Цветочница"; }));
        for (int s = 1; s < 4; s++) page(0, s, "album_face" + s);
        for (int s = 0; s < 5; s++) page(1, s, "album_cloth" + s);
        step("moves", () -> bio(b -> {
            b.idle.add(Act.of(Act.Kind.ANIM, "wave", 5));
            b.idle.add(Act.of(Act.Kind.ANIM, "sweep", 8));
            b.idle.add(new Act(Act.Kind.SOUND));
            b.main = new ItemStack(Zhiteli.PROPS.get(6).get());
        }));
        page(2, 0, "album_pose");
        step("route", () -> bio(b -> {
            Route r = new Route();
            r.name = "Утро";
            r.points.add(pt(o.getX() + 0.5, o.getY(), o.getZ() + 4.5, 0, "stand", Float.NaN));
            r.points.add(pt(o.getX() + 0.5, o.getY(), o.getZ() - 5.5, 3, "sweep", 0));
            r.points.add(pt(o.getX() + 4.5, o.getY() + 0.5, o.getZ() + 1.5, 4, "sit", 0));
            r.points.add(pt(o.getX() + 9.5, o.getY(), o.getZ() + 3.5, 0, "stand", Float.NaN));
            b.routes.add(r);
        }));
        page(3, 0, "album_route");
        step("talk", () -> bio(this::talks));
        page(4, 0, "album_talk");
        page(5, 0, "album_quest");
        step("rules", () -> bio(b -> {
            Rule u = new Rule();
            u.acts.add(Act.of(Act.Kind.ANIM, "wave", 2));
            u.acts.add(Act.of(Act.Kind.SAY, "Привет, {player}!", 4));
            u.acts.add(new Act(Act.Kind.SOUND));
            b.rules.add(u);
            Rule w = new Rule();
            w.when = Rule.When.HOUR;
            w.n = 19;
            w.acts.add(new Act(Act.Kind.HOME));
            b.rules.add(w);
        }));
        page(6, 0, "album_rules");
        page(7, 0, "album_self");
        // листки
        step("page", () -> setPage(6));
        wait(0.4, () -> tap(262 - 0, 0));
        step("sheets", () -> {
            Album a = (Album) mc.screen;
            Bio b = bioOf(a);
            a.open(sheet("Acts", new Class<?>[]{Album.class, List.class, String.class}, a, b.rules.get(0).acts, "Игрок подошёл"));
        });
        wait(0.9, () -> { shot("sheet_acts"); ((Paper) mc.screen).close(); });
        step("anims", () -> ((Paper) mc.screen).open(sheet("Anims", new Class<?>[]{Album.class, String.class, java.util.function.Consumer.class}, mc.screen, "wave", (java.util.function.Consumer<String>) s -> {})));
        wait(1.4, () -> { shot("sheet_anims"); ((Paper) mc.screen).close(); });
        step("sounds", () -> ((Paper) mc.screen).open(sheet("Sounds", new Class<?>[]{String.class, java.util.function.Consumer.class}, "zhiteli:laugh", (java.util.function.Consumer<String>) s -> {})));
        wait(0.9, () -> { shot("sheet_sounds"); ((Paper) mc.screen).close(); });
        step("items", () -> ((Paper) mc.screen).open(sheet("Items", new Class<?>[]{java.util.function.Consumer.class}, (java.util.function.Consumer<ItemStack>) s -> {})));
        wait(0.9, () -> { shot("sheet_items"); ((Paper) mc.screen).close(); });
        // набрать имя с клавиатуры
        step("type", () -> { Paper q = (Paper) mc.screen; q.focus("name", 4); for (char c : "а Ёж!".toCharArray()) q.charTyped(c, 0); });
        wait(0.4, () -> { if (!bioOf((Album) mc.screen).name.equals("Линаа Ёж!")) bad("typing gave " + bioOf((Album) mc.screen).name); shot("album_typing"); bio(b -> b.name = "Лина"); });
        step("save", () -> mc.screen.onClose());
        wait(1.2, () -> {});
        server("saved", (lv, p) -> {
            hero = lv.getEntitiesOfClass(Resident.class, p.getBoundingBox().inflate(60)).get(0);
            Bio b = hero.bio;
            LOG.info("SHOTS saved: {} {} lines {} quests {} routes {} rules {}", b.name, b.job, b.lines.size(), b.quests.size(), b.routes.size(), b.rules.size());
            if (!b.name.equals("Лина") || b.lines.size() != 3 || b.quests.size() != 1 || b.routes.size() != 1 || b.rules.size() != 2) bad("the page was not saved");
            CompoundTag t = new CompoundTag();
            hero.addAdditionalSaveData(t);
            Bio c = Bio.load(t.getCompound("Bio"), lv.registryAccess());
            if (!c.save(lv.registryAccess()).equals(b.save(lv.registryAccess()))) bad("save and load differ");
        });
        // ---- маршрут: дверь, дом, лавка
        look("route", 9.5, 4.2, 9.5, 1, 0.5, -1);
        for (int i = 0; i < 4; i++) {
            int k = i;
            wait(1.6, () -> shot("walk" + k));
        }
        serverUntil("door", (lv) -> note(lv), 60);
        wait(0.2, () -> shot("sitting"));
        server("walked", (lv, p) -> {
            LOG.info("SHOTS route saw {}", seen);
            for (String s : new String[]{"inside", "open", "bench"}) if (!seen.contains(s)) bad("route: no " + s);
            hero.mind.go(-2);
            hero.bio.routes.clear();
            hero.mind.settle(new Vec3(o.getX() + 0.5, o.getY(), o.getZ() + 2.5), 0);
        });
        wait(2.5, () -> {});
        server("door shut", (lv, p) -> { if (lv.getBlockState(o.offset(0, 0, -2)).getValue(DoorBlock.OPEN)) bad("the door stayed open"); });
        // ---- событие «подошёл»
        look("far", 0.5, 1.62, 14, 0.5, 1.4, 2);
        wait(1, () -> {});
        look("near", 0.5, 1.62, 5.4, 0.5, 1.4, 2.5);
        wait(1.3, () -> { shot("bubble"); if (mc.level.getEntity(hero.getId()) instanceof Resident r && !r.show.bubble.contains("Привет")) bad("no bubble"); });
        wait(3, () -> shot("nameplate"));
        // ---- разговор
        server("empty hand", (lv, p) -> { p.getInventory().clearContent(); p.setGameMode(GameType.SURVIVAL); other = put(p, "nori", o.getX() - 6.5, o.getY(), o.getZ() + 3.5, 0, b -> { b.name = "Нори"; b.job = "Повар рамена"; });
            for (Quest.Step s : hero.bio.quests.get(0).steps) if (s.kind == Quest.Step.Kind.CARRY) { s.who = other.getUUID(); s.name = "Нори"; } });
        wait(0.6, this::use);
        until("talking", () -> mc.screen instanceof TalkScreen, 10, () -> {});
        wait(0.35, () -> shot("talk_fly"));
        wait(1.2, () -> shot("talk_typing"));
        wait(3.5, () -> shot("talk_answers"));
        step("ask", () -> key(50));
        wait(3.2, () -> shot("talk_second"));
        step("agree", () -> key(49));
        wait(1.0, () -> { shot("quest_taken"); if (Hud.TASKS.size() != 1) bad("no errand: " + Hud.TASKS.size()); if (mc.screen != null) bad("the talk did not end"); });
        server("has the cake", (lv, p) -> { if (p.getInventory().countItem(Items.CAKE) != 1) bad("no parcel"); at(lv, p, -6, 1.62, 6.6, -6, 1.4, 3.5); });
        wait(1.0, () -> { shot("quest_note"); use(); });
        wait(2.5, () -> shot("quest_delivered"));
        server("done", (lv, p) -> { if (p.getInventory().countItem(Items.CAKE) != 0) bad("the parcel stayed"); LOG.info("SHOTS after the errand: {}", p.getInventory().items.stream().filter(s -> !s.isEmpty()).toList()); });
        step("bye", () -> key(49));
        wait(0.8, () -> { shot("quest_stamp"); if (!Hud.TASKS.isEmpty()) bad("the errand is still there"); });
        // виды камер
        for (Line.Cam c : new Line.Cam[]{Line.Cam.CLOSE, Line.Cam.SHOULDER, Line.Cam.SIDE, Line.Cam.WIDE, Line.Cam.LOW, Line.Cam.ORBIT}) {
            server("cam " + c, (lv, p) -> {
                Talks.end(p, false);
                other.bio.lines.clear();
                Line l = new Line();
                l.id = 1;
                l.cam = c;
                l.face = c == Line.Cam.CLOSE ? "joy" : c == Line.Cam.LOW ? "angry" : "calm";
                l.anim = c == Line.Cam.WIDE ? "bow" : "talk";
                l.text = "Кадр: *" + c.name() + "*. ~Лапша готова!~ Садись, пока горячая, и рассказывай, что нового в городе. А потом ещё расскажи про соседей: длинный текст должен перевернуться на вторую страницу.";
                other.bio.lines.add(l);
                Talks.open(p, other, 1);
            });
            wait(2.6, () -> shot("cam_" + c.name().toLowerCase(Locale.ROOT)));
        }
        step("leave", () -> mc.screen.keyPressed(256, 0, 0));
        wait(0.8, () -> { if (mc.screen != null) mc.screen.keyPressed(256, 0, 0); if (com.zhiteli.client.Cam.on()) bad("the camera is stuck"); shot("after_talk"); });
        // записки и город
        step("notes", () -> key2(74));
        wait(0.8, () -> { shot("notes"); if (mc.screen != null) mc.screen.onClose(); });
        server("town", (lv, p) -> { p.setGameMode(GameType.CREATIVE); Net.town(p, true); });
        wait(0.9, () -> { shot("town"); if (!(mc.screen instanceof TownScreen)) bad("no town list"); mc.screen.onClose(); });
        // движения на улице
        server("moves", (lv, p) -> {
            clear(lv);
            var all = com.zhiteli.entity.Anim.values();
            for (int i = 0; i < all.length; i++) {
                String id = all[i].id;
                put(p, Parts.PRESETS.get(i % 24).id(), o.getX() - 9 + i % 12 * 1.7, o.getY() + (all[i].sit ? 0.0 : 0), o.getZ() + 9 - i / 12 * 2.3, 0, b -> { b.showName = false; b.watch = false; b.size = 1; b.idle.add(Act.of(Act.Kind.ANIM, id, 60)); });
            }
            at(lv, p, 0.5, 4.6, 16.5, 0.5, 0.4, 5.5);
        });
        for (int i = 0; i < 3; i++) {
            int k = i;
            wait(1.7, () -> shot("moves" + k));
        }
        // толпа
        server("crowd", (lv, p) -> {
            clear(lv);
            for (int i = 0; i < 120; i++) {
                int k = i;
                Resident r = put(p, Parts.PRESETS.get(i % 24).id(), o.getX() - 10 + i % 15 * 1.4, o.getY(), o.getZ() + 1 + i / 15 * 1.3, 0, b -> {
                    b.showName = false;
                    if (k % 2 == 0) {
                        Route q = new Route();
                        q.points.add(pt(o.getX() - 10 + k % 15 * 1.4, o.getY(), o.getZ() + 3, 1, "look", Float.NaN));
                        q.points.add(pt(o.getX() - 10 + (k * 7) % 15 * 1.4, o.getY(), o.getZ() + 12, 0, "stand", Float.NaN));
                        b.routes.add(q);
                    }
                });
            }
            at(lv, p, 0.5, 5.5, 20, 0.5, 0.5, 6);
        });
        bench("crowd of 120");
        server("tick", (lv, p) -> {
            long a = System.nanoTime();
            var l = lv.getEntitiesOfClass(Resident.class, p.getBoundingBox().inflate(60));
            for (int i = 0; i < 100; i++) for (Resident r : l) r.tick();
            LOG.info(String.format("SHOTS one server tick of %d residents: %.3f ms", l.size(), (System.nanoTime() - a) / 1e8));
        });
        server("none", (lv, p) -> clear(lv));
        bench("empty street");
        wait(1, () -> { LOG.info("SHOTS finished, {} pictures, {} failures", shots, fails); mc.stop(); });
    }

    private void talks(Bio b) {
        Quest q = new Quest();
        q.id = 1;
        q.title = "Живой букет";
        q.text = "Отнеси торт, пока свежий!";
        q.thanks = "Спасибо!";
        q.money = 20;
        q.xp = 10;
        q.time = 160;
        Quest.Step s = new Quest.Step();
        s.kind = Quest.Step.Kind.CARRY;
        s.item = new ItemStack(Items.CAKE);
        s.name = "Нори";
        s.say = "О, *торт*! ~Лина~ всегда помнит про мой день рождения.";
        q.steps.add(s);
        q.prize.add(new ItemStack(Items.POPPY, 3));
        b.quests.add(q);
        for (int i = 1; i <= 3; i++) {
            Line l = new Line();
            l.id = i;
            b.lines.add(l);
        }
        Line a = b.lines.get(0), c = b.lines.get(1), d = b.lines.get(2);
        a.when = new Cond(Cond.Kind.NEW, 1);
        a.text = "Доброе утро, {player}! Выручишь меня?\nЭтот *торт* ждут в рамен-лавке, а у меня ~полная лавка~ людей.";
        a.cam = Line.Cam.SHOULDER;
        Line.Answer y = new Line.Answer("Давай, отнесу!", Line.END);
        Act t = new Act(Act.Kind.QUEST);
        t.n = 1;
        y.acts.add(t);
        a.answers.add(y);
        a.answers.add(new Line.Answer("А что мне за это?", 2));
        a.answers.add(new Line.Answer("Извини, спешу", Line.END));
        c.when.kind = Cond.Kind.LINK;
        c.text = "Двадцатка на карту и моя *вечная* благодарность!";
        c.face = "joy";
        c.anim = "laugh";
        c.cam = Line.Cam.CLOSE;
        Line.Answer z = new Line.Answer("Тогда согласен", Line.END);
        Act t2 = new Act(Act.Kind.QUEST);
        t2.n = 1;
        z.acts.add(t2);
        c.answers.add(z);
        c.answers.add(new Line.Answer("Подумаю", Line.END));
        d.text = "Хорошего дня!";
    }

    private boolean note(ServerLevel lv) {
        if (hero.getZ() < o.getZ() - 3 && hero.getX() > o.getX() - 6) seen.add("inside");
        if (lv.getBlockState(o.offset(0, 0, -2)).getValue(DoorBlock.OPEN)) seen.add("open");
        if (hero.anim().sit && Math.abs(hero.getY() - o.getY() - 0.5) < 0.01) seen.add("bench");
        return seen.contains("bench") && seen.contains("inside");
    }

    private void clear(ServerLevel lv) { for (var e : lv.getAllEntities()) if (e instanceof Resident) toss.add(e); toss.forEach(net.minecraft.world.entity.Entity::discard); toss.clear(); }
    private final List<net.minecraft.world.entity.Entity> toss = new ArrayList<>();

    private static Parts.Preset preset(String id) { return Parts.PRESETS.stream().filter(q -> q.id().equals(id)).findFirst().orElseThrow(); }

    // ---------------------------------------------------------------- сервер на двоих
    private void net() {
        boolean m = mc.getUser().getName().equals("Murzik");
        until("world", () -> mc.level != null && mc.player != null && mc.screen == null, 300, () -> {});
        until("friend", () -> mc.level.players().size() > 1, 300, () -> {});
        wait(4, () -> {
            shot("start");
            long n = 0;
            for (var e : mc.level.entitiesForRendering()) if (e instanceof Resident r && r.title().equals("Лина")) n++;
            if (n != 1) bad("residents seen: " + n);
        });
        if (m) {
            wait(1, this::use);
            wait(4, () -> { shot("talk"); if (!(mc.screen instanceof TalkScreen)) bad("no talk"); });
            step("agree", () -> key(49));
            wait(2, () -> { shot("errand"); if (Hud.TASKS.isEmpty()) bad("no errand"); });
            wait(6, () -> {});
        } else {
            wait(3, () -> { shot("friend_talks"); if (mc.screen != null) bad("a talk of somebody else"); });
            wait(6, () -> { if (!Hud.TASKS.isEmpty()) bad("an errand of somebody else"); });
        }
        wait(3, () -> { LOG.info("SHOTS finished, {} pictures, {} failures", shots, fails); mc.stop(); });
    }

    // ---------------------------------------------------------------- помощники
    private Bio bioOf(Album a) { return (Bio) get(a, "b"); }
    private void bio(java.util.function.Consumer<Bio> c) { Bio b = bioOf((Album) mc.screen); c.accept(b); b.look.changed(); }

    private static Object get(Object on, String f) {
        try {
            Field q = on.getClass().getDeclaredField(f);
            q.setAccessible(true);
            return q.get(on);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private Paper.Sheet sheet(String cls, Class<?>[] t, Object... a) {
        try {
            var c = Class.forName("com.zhiteli.client.ui.Sheets$" + cls).getDeclaredConstructor(t);
            c.setAccessible(true);
            return (Paper.Sheet) c.newInstance(a);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private void set(String f, int v) {
        try {
            Field q = Album.class.getDeclaredField(f);
            q.setAccessible(true);
            q.setInt(mc.screen, v);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    private void setPage(int p) { set("page", p); }
    private void page(int p, int sub, String name) {
        step(name, () -> { set("page", p); set("sub", sub); if (p == 2) set("frame", 0); point(5, 5); });
        wait(0.9, () -> shot(name));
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
    private void tap(double lx, double ly) { point(lx, ly); }

    private void use() { KeyMapping.click(mc.options.keyUse.getKey()); }
    private void key(int code) { if (mc.screen != null) mc.screen.keyPressed(code, 0, 0); }
    private void key2(int code) { KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(code, 0)); }

    private void bench(String name) {
        wait(3, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(4, () -> { measure = false; LOG.info(String.format("SHOTS bench %s: %.3f ms per frame, %d frames", name, cpuSum / 1e6 / Math.max(1, frames), frames)); shot("bench_" + name.replace(' ', '_')); });
    }

    /** Глазами в точку улицы, взглядом в другую. */
    private void at(ServerLevel lv, ServerPlayer p, double x, double y, double z, double tx, double ty, double tz) {
        Vec3 a = new Vec3(o.getX() + x, o.getY() + y, o.getZ() + z), d = new Vec3(o.getX() + tx, o.getY() + ty, o.getZ() + tz).subtract(a);
        boolean fly = (y > 1.63 || y < 1.6) && p.isCreative();
        p.getAbilities().flying = fly;
        p.onUpdateAbilities();
        p.teleportTo(lv, a.x, a.y - 1.62, a.z, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
    }
    private void look(String name, double x, double y, double z, double tx, double ty, double tz) { server(name, (lv, p) -> at(lv, p, x, y, z, tx, ty, tz)); }

    private void serverUntil(String name, java.util.function.Predicate<ServerLevel> when, double max) {
        boolean[] done = {false};
        until(name, () -> {
            var srv = mc.getSingleplayerServer();
            srv.execute(() -> { if (when.test(srv.overworld())) done[0] = true; });
            return done[0];
        }, max, () -> {});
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
                s.run.run();
                stepAt = System.nanoTime();
            } else if (since() > s.max) throw new IllegalStateException("too long: " + s.name);
        } catch (Throwable t) {
            LOG.error("SHOTS FAILED at " + s.name, t);
            shot("failed");
            steps.remove(s);
            stepAt = System.nanoTime();
            if (++fails < 6) return;                                         // одна неудача не мешает посмотреть остальное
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

package com.npclive.shots;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.npclive.NpcLive;
import com.npclive.client.Hud;
import com.npclive.client.TalkScreen;
import com.npclive.client.ui.Album;
import com.npclive.client.ui.Paper;
import com.npclive.client.ui.TownScreen;
import com.npclive.entity.Resident;
import com.npclive.look.Parts;
import com.npclive.net.Net;
import com.npclive.talk.*;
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
import static com.npclive.shots.Street.put;
import static com.npclive.shots.Street.street;

/** Проверка в настоящей игре: улица, жители, альбом, разговор, поручение, маршрут с дверью и лавкой, толпа. */
@Mod(value = "npc_live_shots", dist = Dist.CLIENT)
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
            p.getInventory().setItem(0, new ItemStack(NpcLive.ALBUM.get()));
            p.getInventory().setItem(1, new ItemStack(Items.CAKE));
            p.getInventory().setItem(2, new ItemStack(Items.BREAD, 12));
            p.getInventory().selected = 0;
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
            at(lv, p, 0, 1.62, 6, 0, 0, 3);
        });
        wait(1.0, this::use);
        until("opened", () -> mc.screen instanceof Album, 10, () -> {});
        wait(1.2, () -> shot("album_presets"));
        step("lina", () -> bio(b -> { b.look.set(preset("lina")); b.size = 1; b.name = "Лина"; b.job = "Цветочница"; }));
        for (int s = 1; s < 4; s++) page(0, s, "album_face" + s);
        for (int s = 0; s < 5; s++) page(1, s, "album_cloth" + s);
        step("moves", () -> bio(b -> {
            b.idle.add(Act.of(Act.Kind.ANIM, "wave", 5));
            b.idle.add(Act.of(Act.Kind.ANIM, "sweep", 8));
            b.idle.add(new Act(Act.Kind.SOUND));
            b.main = new ItemStack(NpcLive.PROPS.get(6).get());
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
        step("sounds", () -> ((Paper) mc.screen).open(sheet("Sounds", new Class<?>[]{String.class, java.util.function.Consumer.class}, "npc_live:laugh", (java.util.function.Consumer<String>) s -> {})));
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
            CompoundTag all = hero.saveWithoutId(new CompoundTag());
            Resident two = NpcLive.RESIDENT.get().create(lv);
            two.load(all);
            if (!two.title().equals("Лина") || two.mind.home.distanceTo(hero.mind.home) > 0.01 || !two.look().key().equals(hero.look().key()) || two.getMainHandItem().isEmpty()) bad("a resident is not the same after loading");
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
        server("has the cake", (lv, p) -> { if (p.getInventory().countItem(Items.CAKE) != 1) bad("no parcel"); at(lv, p, -6.5, 1.62, 6.6, -6.5, 1.4, 3.5); });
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
        wait(8, () -> { shot("talk_page1"); key(32); });
        wait(5, () -> shot("talk_page2"));
        step("leave", () -> mc.screen.keyPressed(256, 0, 0));
        wait(0.8, () -> { if (mc.screen != null) mc.screen.keyPressed(256, 0, 0); if (com.npclive.client.Cam.on()) bad("the camera is stuck"); shot("after_talk"); });
        // записки и город
        step("notes", () -> key2(74));
        wait(0.8, () -> { shot("notes"); if (mc.screen != null) mc.screen.onClose(); });
        server("town", (lv, p) -> { p.setGameMode(GameType.CREATIVE); Net.town(p, true); });
        wait(0.9, () -> { shot("town"); if (!(mc.screen instanceof TownScreen)) bad("no town list"); mc.screen.onClose(); });
        // точки на улице
        server("clear2", (lv, p) -> { clear(lv); p.getInventory().clearContent(); at(lv, p, 4, 1.62, 6.5, 2, 0, 3); });
        Route tool = new Route();
        step("tool", () -> com.npclive.client.RouteTool.start(new TownScreen(), tool, "Лина: утро"));
        double[][] aim = {{2, 0, 3.5}, {-2.5, 0, 1.5}, {0.5, 0, -4}, {4.5, 0.5, 1.7}, {8, 0, 3}};
        for (int i = 0; i < aim.length; i++) {
            double[] q = aim[i];
            look("aim" + i, i == 2 ? 0.5 : 4, 1.62, i == 2 ? 0.5 : 6.5, q[0], q[1], q[2]);
            wait(1.2, this::use);
            wait(0.4, () -> {});
        }
        look("see", 6, 5.2, 9, 1.5, 0, 0);
        wait(0.8, () -> { shot("route_tool"); LOG.info("SHOTS points {}", tool.points.stream().map(q -> String.format(Locale.ROOT, "%.1f %.1f %.1f %s", q.x - o.getX(), q.y - o.getY(), q.z - o.getZ(), q.anim)).toList()); if (tool.points.size() != 5 || !tool.points.get(3).anim.equals("sit")) bad("points on the street"); });
        step("tool off", () -> { try { var m = com.npclive.client.RouteTool.class.getDeclaredMethod("stop"); m.setAccessible(true); m.invoke(null); } catch (Exception e) { throw new IllegalStateException(e); } });
        wait(0.5, () -> { if (!(mc.screen instanceof TownScreen)) bad("no way back from the street"); mc.screen.onClose(); });
        // поручения всех видов
        server("quests", (lv, p) -> {
            hero = put(p, "albert", o.getX() + 0.5, o.getY(), o.getZ() + 4.5, 0, b -> {
                b.name = "Альберт";
                Route w = new Route();
                w.from = -2;
                w.points.add(pt(o.getX() + 4.5, o.getY(), o.getZ() + 5.5, 0, "stand", Float.NaN));
                w.points.add(pt(o.getX() - 4.5, o.getY(), o.getZ() + 5.5, 0, "stand", Float.NaN));
                b.routes.add(w);
                Quest q = new Quest();
                q.id = 1;
                q.title = "Всё подряд";
                q.again = Quest.Again.ALWAYS;
                for (Quest.Step.Kind k : new Quest.Step.Kind[]{Quest.Step.Kind.BRING, Quest.Step.Kind.TALK, Quest.Step.Kind.GO, Quest.Step.Kind.USE, Quest.Step.Kind.KILL, Quest.Step.Kind.ESCORT}) {
                    Quest.Step x = new Quest.Step();
                    x.kind = k;
                    x.item = new ItemStack(Items.BREAD);
                    x.n = k == Quest.Step.Kind.BRING ? 3 : k == Quest.Step.Kind.ESCORT ? 0 : 1;
                    x.name = k == Quest.Step.Kind.KILL ? "minecraft:pig" : "";
                    x.pos = k == Quest.Step.Kind.GO ? o.offset(8, 0, 8) : o.offset(4, 0, 1);
                    x.radius = 2;
                    q.steps.add(x);
                }
                b.quests.add(q);
                Quest z = new Quest();
                z.id = 2;
                z.title = "Бегом";
                z.time = 1;
                z.steps.add(new Quest.Step());
                b.quests.add(z);
                Rule u = new Rule();
                u.when = Rule.When.FAILED;
                u.n = 2;
                u.acts.add(Act.of(Act.Kind.NAME, "Огорчён", 1));
                b.rules.add(u);
            });
            Journal j = Journal.get(lv.getServer());
            j.take(p, hero, 1);
            j.take(p, hero, 2);
            p.setGameMode(GameType.SURVIVAL);
            Talks.click(p, hero);
        });
        wait(0.8, () -> shot("quest_lack"));
        server("bring", (lv, p) -> { Talks.end(p, false); p.getInventory().add(new ItemStack(Items.BREAD, 5)); Talks.click(p, hero); Talks.end(p, false); if (p.getInventory().countItem(Items.BREAD) != 2) bad("bread left " + p.getInventory().countItem(Items.BREAD)); Talks.click(p, hero); Talks.end(p, false); at(lv, p, 8.5, 1.62, 8.5, 0, 1, 4); });
        wait(1.4, () -> { shot("quest_steps"); if (Hud.TASKS.size() != 1 || Hud.TASKS.get(0).step() != 3) bad("steps: " + Hud.TASKS); });
        server("kill", (lv, p) -> {
            Journal.get(lv.getServer()).used(p, o.offset(4, 0, 1));
            var pig = net.minecraft.world.entity.EntityType.PIG.create(lv);
            pig.moveTo(o.getX(), o.getY(), o.getZ() + 6);
            lv.addFreshEntity(pig);
            pig.hurt(lv.damageSources().playerAttack(p), 100);
            at(lv, p, 1, 1.62, 7.5, 0, 1, 4);
            if (!hero.title().equals("Огорчён")) bad("no reaction to the late errand: " + hero.title());
        });
        wait(2.0, () -> { shot("escort"); if (Hud.TASKS.size() != 1 || Hud.TASKS.get(0).step() != 5) bad("escort step: " + Hud.TASKS); });
        until("escorted", () -> Hud.TASKS.isEmpty(), 30, () -> {});
        wait(0.9, () -> shot("quest_done"));
        // движения вблизи
        for (int part = 0; part < 4; part++) {
            int from = part * 12;
            server("moves" + part, (lv, p) -> {
                clear(lv);
                p.setGameMode(GameType.CREATIVE);
                p.getInventory().clearContent();
                var all = com.npclive.entity.Anim.values();
                for (int i = 0; i < 12 && from + i < all.length; i++) {
                    var a = all[from + i];
                    int k = from + i;
                    put(p, Parts.PRESETS.get(k % 24).id(), o.getX() - 4.4 + i % 6 * 1.75, o.getY() + (i < 6 ? 0 : 1.2) + (a.sit ? 0.0 : 0), o.getZ() + 9 - i / 6 * 2, 0, b -> {
                        b.name = a.id;
                        b.job = "";
                        b.watch = false;
                        b.size = 1;
                        String m = switch (a) { case SWEEP -> "broom"; case GUITAR -> "guitar"; case DRINK -> "cup"; case HOLD -> "tray"; case READ, READ_SIT -> "newspaper"; case EAT -> "baguette"; case HAMMER -> "wrench"; case PHOTO -> "camera"; case STAND -> "suitcase"; case WAVE -> "balloon"; case BOW -> "bouquet"; case LOOK -> "umbrella"; default -> ""; };
                        if (!m.isEmpty()) b.main = new ItemStack(NpcLive.PROPS.get(NpcLive.PROP_NAMES.indexOf(m)).get());
                        b.idle.add(Act.of(Act.Kind.ANIM, a.id, 60));
                    });
                }
                for (int x = -6; x < 7; x++) lv.setBlock(o.offset(x, 0, 7), Blocks.SMOOTH_STONE.defaultBlockState(), 2);
                at(lv, p, 0.1, 2.3, 13.4, 0.1, 1.75, 8);
            });
            int q = part;
            wait(2.2, () -> shot("moves" + q + "a"));
            wait(1.1, () -> shot("moves" + q + "b"));
        }
        String[] use = {"stand", "stand", "guitar", "drink", "hold", "read", "stand", "stand", "stand", "stand", "eat", "stand", "hammer", "photo", "sweep", "write"};
        String[] prop = {"broom", "umbrella", "guitar", "cup", "tray", "newspaper", "umbrella", "bouquet", "cup", "balloon", "baguette", "suitcase", "wrench", "camera", "broom", "newspaper"};
        for (int part = 0; part < 2; part++) {
            int from = part * 8;
            server("props", (lv, p) -> {
                clear(lv);
                for (int i = 0; i < 8; i++) {
                    int k = from + i;
                    put(p, Parts.PRESETS.get(k).id(), o.getX() - 4.4 + i * 1.3, o.getY(), o.getZ() + 9.5, k % 3 == 1 ? 25 : 0, b -> {
                        b.showName = false;
                        b.watch = false;
                        b.main = new ItemStack(NpcLive.PROPS.get(NpcLive.PROP_NAMES.indexOf(prop[k])).get());
                        b.idle.add(Act.of(Act.Kind.ANIM, use[k], 60));
                    });
                }
                at(lv, p, 0.1, 1.62, 13.6, 0.1, 1.2, 9);
            });
            int q = part;
            wait(2.2, () -> shot("props" + q));
        }
        server("clean", (lv, p) -> { for (int x = -6; x < 7; x++) lv.setBlock(o.offset(x, 0, 7), Blocks.AIR.defaultBlockState(), 2); });
        // всё то же мышкой, как это делает игрок
        server("by hand", (lv, p) -> {
            clear(lv);
            p.getInventory().clearContent();
            p.getInventory().setItem(0, new ItemStack(NpcLive.ALBUM.get()));
            at(lv, p, 0, 1.62, 6, 0, 0, 3);
        });
        wait(1.0, this::use);
        until("opened again", () -> mc.screen instanceof Album, 10, () -> {});
        wait(0.6, () -> { setPage(0); set("sub", 0); });
        press("preset", 211 + 2 * 49 + 20, 18 + 26 + 40, b -> b.look.top.equals("shirt") && (b.name.equals("Тома") || b.name.equals("Toma")));
        press("tab cloth", 541, 16 + 34 + 14, b -> true);
        press("hoodie", 211 + 5, 18 + 26 + 66 + 30, b -> b.look.top.equals("hoodie"));
        press("paint", 211 + 46 + 4 * 14 + 6, 18 + 229 + 6, b -> b.look.c[3] == Parts.CLOTH[4]);
        press("size", 18 + 128 + 10, 18 + 100, b -> b.size < 0.95F);
        press("tab route", 541, 16 + 3 * 34 + 14, b -> true);
        press("new route", () -> 211 + com.npclive.client.ui.Ink.wide(Paper.tr("page.npc_live.route")) + 19, 18 + 8, b -> b.routes.size() == 1);
        press("doors", 211 + 142 + 6, 18 + 42 + 120, b -> !b.routes.get(0).doors);
        press("gait", 211 + 142 + 90, 18 + 42 + 59, b -> true);
        wait(0.2, () -> { Paper q = (Paper) mc.screen; point(q.W / 2.0, (q.H - (6 * 17 + 18)) / 2 + 9 + 3 * 17 + 8); q.mouseClicked(0, 0, 0); });
        wait(0.3, () -> { if (bioOf((Album) mc.screen).routes.get(0).gait != Route.Gait.RUN) bad("gait " + bioOf((Album) mc.screen).routes.get(0).gait); });
        press("tab quest", 541, 16 + 5 * 34 + 14, b -> true);
        press("new errand", () -> 211 + com.npclive.client.ui.Ink.wide(Paper.tr("page.npc_live.quest")) + 19, 18 + 8, b -> true);
        wait(0.4, () -> { shot("hand_ideas"); Paper q = (Paper) mc.screen; point(q.W / 2.0, (q.H - (7 * 17 + 18)) / 2 + 9 + 17 + 8); q.mouseClicked(0, 0, 0); });
        wait(0.4, () -> { shot("hand_errand"); Bio b = bioOf((Album) mc.screen); if (b.quests.size() != 1 || b.quests.get(0).steps.get(0).kind != Quest.Step.Kind.CARRY) bad("the idea did not work"); });
        press("into the talk", 211 + 154 + 60, 18 + 40 + 56 + 44 + 24 + 24 + 26 + 36 + 8, b -> b.lines.size() == 1 && b.lines.get(0).when.kind == Cond.Kind.NEW && b.lines.get(0).answers.get(0).quest() == 1);
        press("tab talk", 541, 16 + 4 * 34 + 14, b -> true);
        press("new line", 211 + 250, 18 + 8, b -> b.lines.size() == 2);
        wait(0.4, () -> { shot("hand_talk"); });
        press("tab rule", 541, 16 + 6 * 34 + 14, b -> true);
        press("new event", 211 + 250, 18 + 8, b -> true);
        wait(0.4, () -> { Paper q = (Paper) mc.screen; point(q.W / 2.0, (q.H - (13 * 17 + 18)) / 2 + 9 + 2 * 17 + 8); q.mouseClicked(0, 0, 0); });
        wait(0.4, () -> { Bio b = bioOf((Album) mc.screen); if (b.rules.size() != 1 || b.rules.get(0).when != Rule.When.CLICK) bad("no event"); });
        press("what to do", 211 + 60, 18 + 28 + 50, b -> true);
        wait(0.4, () -> { Paper q = (Paper) mc.screen; point((q.W - 392) / 2 + 60, (q.H - 236) / 2 + 236 - 18); q.mouseClicked(0, 0, 0); });
        wait(0.4, () -> { Paper q = (Paper) mc.screen; point(q.W / 2.0, (q.H - Math.min(290, 17 * 17 + 18)) / 2 + 9 + 3 * 17 + 8); q.mouseClicked(0, 0, 0); });
        wait(0.4, () -> { shot("hand_event"); Bio b = bioOf((Album) mc.screen); if (b.rules.get(0).acts.size() != 1 || b.rules.get(0).acts.get(0).kind != Act.Kind.SOUND) bad("no action"); key(256); });
        wait(0.4, () -> { if (!(mc.screen instanceof Album)) bad("esc closed the whole album"); });
        step("done", () -> { int[] c = corner(); point(c[0] + 18 + 40, c[1] + 18 + 226 + 14); mc.screen.mouseClicked(0, 0, 0); });
        wait(1.0, () -> { if (mc.screen != null) bad("the stamp did not close the album"); });
        server("by hand saved", (lv, p) -> {
            Resident r = lv.getEntitiesOfClass(Resident.class, p.getBoundingBox().inflate(60)).get(0);
            if (!r.title().equals("Тома") && !r.title().equals("Toma") || r.bio.lines.size() != 2 || r.bio.rules.size() != 1 || r.bio.quests.size() != 1 || r.getBbHeight() > 1.75) bad("by hand: " + r.title() + " " + r.bio.lines.size() + " " + r.bio.rules.size() + " " + r.getBbHeight());
            at(lv, p, 0, 1.62, 5.5, r.getX() - o.getX(), 1.2, r.getZ() - o.getZ());
        });
        wait(0.8, this::use);
        until("opened a page", () -> mc.screen instanceof Album, 10, () -> {});
        for (int i = 0; i < 2; i++) wait(0.5, () -> { int[] c = corner(); point(c[0] + 18 + 147, c[1] + 18 + 241); mc.screen.mouseClicked(0, 0, 0); });
        wait(1, () -> { if (mc.screen != null) bad("the bin did not close the album"); });
        server("gone", (lv, p) -> { if (!lv.getEntitiesOfClass(Resident.class, p.getBoundingBox().inflate(60)).isEmpty()) bad("the resident is still here"); if (!Journal.get(lv.getServer()).town().isEmpty()) bad("the list still has " + Journal.get(lv.getServer()).town().size()); });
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
            var c = Class.forName("com.npclive.client.ui.Sheets$" + cls).getDeclaredConstructor(t);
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
    private int[] corner() { Paper q = (Paper) mc.screen; return new int[]{(q.W - 558) / 2, (q.H - 308) / 2}; }
    private void press(String name, int dx, int dy, java.util.function.Predicate<Bio> ok) { press(name, () -> dx, dy, ok); }
    private void press(String name, java.util.function.IntSupplier dx, int dy, java.util.function.Predicate<Bio> ok) {
        wait(0.3, () -> { int[] c = corner(); point(c[0] + dx.getAsInt(), c[1] + dy); mc.screen.mouseClicked(0, 0, 0); });
        wait(0.3, () -> { if (!ok.test(bioOf((Album) mc.screen))) { bad("pressed " + name); shot("bad_" + name.replace(' ', '_')); } });
    }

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

package com.citygarage.shots;

import com.citygarage.CityGarage;
import com.citygarage.entity.CarEntity;
import com.citygarage.entity.CarSolid;
import com.citygarage.net.Net;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

/** Проверка в настоящей игре: ставит машину, садится, ездит, врезается, слушает радио, открывает двери и багажник. */
@Mod(value = "city_garage_shots", dist = Dist.CLIENT)
public class ShotsMod {
    private static final Logger LOG = LogUtils.getLogger();
    private record Step(String name, BooleanSupplier when, double max, Runnable run) {}
    private interface OnServer { void run(ServerLevel lv, ServerPlayer p) throws Exception; }

    private final Minecraft mc = Minecraft.getInstance();
    private final Deque<Step> steps = new ArrayDeque<>();
    private long stepAt = System.nanoTime(), cpu0, cpuSum;
    private int shots, frames, fails;
    private boolean measure, failed;
    private Street s;
    private CarEntity car;
    private com.citygarage.Kind now = com.citygarage.Kind.BUMBLEBEE;

    public ShotsMod(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> cpu0 = cpu());
        NeoForge.EVENT_BUS.addListener(this::frame);
        if (Boolean.getBoolean("shots.net")) net();
        else script();
    }

    // ---------------------------------------------------------------- один игрок
    private void script() {
        until("title", () -> mc.screen instanceof TitleScreen && mc.getOverlay() == null, 300, () -> mc.createWorldOpenFlows().createFreshLevel("shots", new LevelSettings("shots", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(7, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen));
        until("world", () -> mc.level != null && mc.player != null && mc.screen == null && mc.getSingleplayerServer() != null, 300, () -> {});
        server("build", (lv, p) -> {
            lv.setDayTime(4000);
            lv.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lv.getServer());
            lv.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lv.getServer());
            s = new Street(lv, new BlockPos(0, p.blockPosition().getY(), 0));
            s.build();
            int own = 0;
            for (var r : lv.getRecipeManager().getRecipes()) if (r.id().getNamespace().equals("city_garage")) own++;
            LOG.info("SHOTS recipes {} of 9", own); if (own != 9) LOG.error("SHOTS FAILED recipes");
            p.teleportTo(lv, -4, s.o.getY(), 4, 0, 40);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CityGarage.CAR_ITEMS.get(com.citygarage.Kind.BUMBLEBEE).get()));
        });
        wait(3, () -> shot("item"));
        // ставим как игрок
        step("place", () -> KeyMapping.click(mc.options.keyUse.getKey()));
        wait(1, () -> LOG.info("SHOTS placed: {}", mc.level.getEntities((net.minecraft.world.entity.Entity) null, mc.player.getBoundingBox().inflate(20), e -> e instanceof CarEntity).size()));
        pump();
        arrivals();
        server("own car", (lv, p) -> {
            for (var e : lv.getEntitiesOfClass(CarEntity.class, p.getBoundingBox().inflate(40))) e.discard();
            car = s.car(-5, 0, 10, 0);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        });
        step("hud", () -> mc.options.hideGui = true);
        cam("p_nose", 1.9, 1.7, 4.0, 0.9, 0.5, 2.2, 1.2);
        cam("p_low", 1.7, 0.35, 3.6, 0.9, 0.45, 2.4, 0.5);
        cam("p_window", 1.9, 1.5, -0.2, 0.7, 1.3, 0.2, 0.5);
        cam("p_rear", 1.6, 2.1, -1.0, 0.3, 1.2, -2.0, 0.5);
        cam("p_wheel", 2.0, 0.7, 2.4, 1.1, 0.45, 1.65, 0.5);
        cam("front", 3.4, 2.1, 5.2, 0, 0.7, 0.6, 1.5);
        cam("side", 5.2, 1.5, 0, 0, 0.8, 0, 0.6);
        cam("back", -3.2, 2.2, -5.0, 0, 0.7, -0.6, 0.6);
        cam("far", 14, 4, 46, 0, 0.7, 0, 0.6);
        server("doors", (lv, p) -> { car.door(CarEntity.DOOR_L, true); car.door(CarEntity.DOOR_R, true); });
        cam("doors_l", 3.6, 1.9, -1.6, 0.4, 0.7, 0.3, 1.2);
        cam("doors_l2", 2.9, 1.8, 3.0, 0.6, 0.7, 0, 0.5);
        cam("doors_r", -3.4, 2.0, 1.2, -0.3, 0.7, 0, 0.5);
        server("trunk", (lv, p) -> { car.door(CarEntity.DOOR_L, false); car.door(CarEntity.DOOR_R, false); car.flag(CarEntity.TRUNK, true); });
        cam("trunk", 1.8, 2.4, -4.6, 0, 1.0, -2.2, 1.2);
        cam("trunk2", -2.4, 1.7, -4.2, 0, 1.0, -2.2, 0.5);
        cam("trunk3", 0.3, 2.3, -3.4, 0, 0.9, -1.0, 0.5);
        cam("under", 3.0, 0.2, -3.6, 0, 0.5, -1.0, 0.5);
        server("trunk", (lv, p) -> { car.flag(CarEntity.TRUNK, false); car.flag(CarEntity.LIGHTS, true); lv.setDayTime(18000); });
        cam("night", 3.6, 1.7, 5.0, 0, 0.7, 0.6, 1);
        cam("night_back", -3.0, 1.9, -5.2, 0, 0.7, -0.6, 0.5);
        server("day", (lv, p) -> { lv.setDayTime(4000); car.flag(CarEntity.LIGHTS, false); });
        step("hud", () -> mc.options.hideGui = false);
        for (int i : new int[]{15, 0, 14, 3}) {
            server("paint", (lv, p) -> car.paint(i));
            cam("paint" + i, 3.4, 2.1, 5.2, 0, 0.7, 0.6, 0.4);
        }
        server("paint", (lv, p) -> { if (!com.citygarage.Showroom.paintable(p, car.getUUID(), 14).isEmpty() || !com.citygarage.Showroom.paint(p, car.getUUID(), 14)) LOG.error("SHOTS FAILED the salon did not paint"); });
        wait(0.8, () -> { LOG.info("SHOTS painted: {}", mine().paint()); if (mine().paint() != 14) LOG.error("SHOTS FAILED the paint did not arrive"); });
        server("back to yellow", (lv, p) -> { car.paint(4); p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); });
        step("bag", () -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), true)));
        step("tab", () -> { try { var m = mc.screen.getClass().getDeclaredMethod("selectTab", net.minecraft.world.item.CreativeModeTab.class); m.setAccessible(true); m.invoke(mc.screen, net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.get(CityGarage.id("main"))); } catch (Exception e) { LOG.error("SHOTS tab", e); } });
        wait(0.5, () -> { shot("creative"); mc.setScreen(null); });
        server("empty hand", (lv, p) -> { car.paint(4); p.getInventory().clearContent(); p.containerMenu.broadcastFullState(); });
        wait(0.5, () -> {});
        // рука: багажник, двери, посадка
        aim("trunk gui", 0.2, 0.2, -4.3, 0, 1.0, -2.6);
        use();
        wait(1.2, () -> { shot("trunk_gui"); LOG.info("SHOTS trunk screen {} open {}", mc.screen, mine().flag(CarEntity.TRUNK)); });
        server("items", (lv, p) -> { for (int i = 0; i < 6; i++) p.containerMenu.getSlot(i * 3).set(new ItemStack(i % 2 == 0 ? Items.APPLE : Items.EMERALD, 3 + i)); });
        wait(0.4, () -> { shot("trunk_items"); mc.player.closeContainer(); });
        wait(0.8, () -> { if (mine().flag(CarEntity.TRUNK)) LOG.error("SHOTS FAILED the trunk stayed open"); });
        aim("door", 2.8, 0, -0.4, 1, 1.0, -0.2);
        step("sneak", () -> mc.options.keyShift.setDown(true));
        wait(0.4, () -> {});
        use();
        wait(0.8, () -> { mc.options.keyShift.setDown(false); shot("door_by_hand"); if (!mine().flag(CarEntity.DOOR_L)) LOG.error("SHOTS FAILED sneak-click did not open the door"); });
        use();
        wait(0.3, () -> shot("getting_in"));
        wait(0.8, () -> { shot("inside"); LOG.info("SHOTS riding {} left {} doorL {}", mc.player.getVehicle(), mine().left(mc.player), mine().flag(CarEntity.DOOR_L)); if (mc.player.getVehicle() != mine()) LOG.error("SHOTS FAILED did not sit"); });
        look("in_wheel", 0, 28);
        look("in_right", -55, 15);
        look("in_left", 70, 10);
        look("in_back", -112, 10);
        look("in_up", 0, -30);
        look("ahead", 0, 6);
        // пять камер
        for (int i = 1; i <= 5; i++) {
            int k = i % 5;
            step("F5", () -> KeyMapping.click(mc.options.keyTogglePerspective.getKey()));
            wait(1.0, () -> { shot("cam" + k); if (camMode() != k) LOG.error("SHOTS FAILED camera {} instead of {}", camMode(), k); });
        }
        // мышь снаружи крутит камеру, на ходу она возвращается
        step("orbit", () -> { view(1); xdo("mousemove", "640", "360"); });
        wait(0.6, () -> { mc.mouseHandler.grabMouse(); LOG.info("SHOTS grabbed {} active {}", mc.mouseHandler.isMouseGrabbed(), mc.isWindowActive()); });
        wait(0.6, () -> { for (int i = 0; i < 6; i++) xdo("mousemove_relative", "--", "60", "8"); });
        wait(0.6, () -> { float d = net.minecraft.util.Mth.wrapDegrees(mc.gameRenderer.getMainCamera().getYRot() - mine().getYRot()); LOG.info("SHOTS orbit {} head {}", d, mc.player.getYRot() - mine().getYRot()); shot("orbit"); if (Math.abs(d) < 10) LOG.error("SHOTS FAILED the mouse does not turn the camera"); mc.options.keyUp.setDown(true); });
        wait(4.2, () -> { float d = net.minecraft.util.Mth.wrapDegrees(mc.gameRenderer.getMainCamera().getYRot() - mine().getYRot()); LOG.info("SHOTS orbit after driving {}", d); if (Math.abs(d) > 5) LOG.error("SHOTS FAILED the camera did not return"); mc.options.keyUp.setDown(false); });
        put("home", -5, 0, 10, 0);
        step("inside", () -> view(0));
        // радио: наклон к приборке
        step("radio", () -> KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(82, 0)));
        wait(1.2, () -> { LOG.info("SHOTS screen {}", mc.screen); shot("radio_off"); });
        step("on", () -> ui(35, 160));
        until("song", () -> deckKind() >= 1, 25, () -> {});
        wait(2.5, () -> { shot("radio_songs"); deck("song"); if (deckKind() != 2) LOG.error("SHOTS FAILED the first thing is not a song"); });
        step("sort", () -> ui(300, 12));
        wait(0.4, () -> shot("radio_sorted"));
        step("real mouse", () -> xdo("mousemove", "--window", "WIN", "542", "597"));
        wait(0.5, () -> { shot("mouse_over"); xdo("click", "1"); });
        wait(0.6, () -> { try { Field t = cls("RadioView").getDeclaredField("tab"); t.setAccessible(true); LOG.info("SHOTS mouse click opened tab {}", t.getInt(null)); if (t.getInt(null) != 1) LOG.error("SHOTS FAILED the mouse misses the buttons"); } catch (ReflectiveOperationException e) { LOG.error("SHOTS FAILED", e); } });
        step("wheel over the left knob", () -> xdo("mousemove", "--window", "WIN", "372", "612", "click", "5"));
        wait(0.6, () -> { LOG.info("SHOTS wheel volume {}", state().volume()); if (state().volume() != 65) LOG.error("SHOTS FAILED wheel over the knob"); xdo("click", "4"); });
        step("albums", () -> ui(120, 160));
        wait(0.6, () -> { shot("radio_albums"); ui(100, 42); });
        wait(0.5, () -> { shot("radio_album"); ui(290, 42); });
        wait(3, () -> { deck("album"); shot("radio_album2"); ui(152, 160); });
        wait(0.5, () -> { shot("radio_artists"); ui(185, 160); });
        wait(0.5, () -> { shot("radio_folders"); ui(218, 160); for (char c : "\u043b\u0430\u043c\u043f".toCharArray()) mc.screen.charTyped(c, 0); });
        wait(0.5, () -> { shot("radio_search"); ui(100, 42); });
        wait(2.5, () -> { deck("found song"); shot("radio_found"); mc.screen.keyPressed(256, 0, 0); });
        step("knobs", () -> { dash("turnVolume", mine(), -35); });
        wait(0.4, () -> { shot("radio_volume"); });
        wait(2, () -> { LOG.info("SHOTS volume {}", state().volume()); if (state().volume() != 35) LOG.error("SHOTS FAILED volume {}", state().volume()); dash("turnVolume", mine(), 35); });
        wait(2, () -> dash("turnStation", mine(), 1));
        wait(0.3, () -> shot("radio_station"));
        wait(3, () -> { deck("station " + state().station()); });
        // волны самого мода
        for (String w : com.citygarage.radio.Air.STATIONS) {
            step("wave " + w, () -> key(Net.STATION, 0, w));
            until("wave plays", () -> deckKind() == 1 && state().station().equals(w) && sounding(), 12, () -> {});
            wait(1.2, () -> { deck("wave " + w); shot("wave_" + w.charAt(3)); var c = com.citygarage.radio.Clips.ALL.get(state().now().key()); if (c == null || !c.on(w.charAt(3))) LOG.error("SHOTS FAILED a record of another wave"); });
        }
        step("next wave", () -> key(Net.NEXT, 0, ""));
        until("around the dial", () -> state().station().equals("fm:c") && deckKind() == 1, 8, () -> {});
        step("list of waves", () -> ui(185, 160));
        wait(0.5, () -> shot("radio_waves"));
        step("click a wave", () -> ui(100, 64));
        until("clicked wave", () -> state().station().equals("fm:n") && sounding(), 8, () -> {});
        wait(0.8, () -> shot("wave_clicked"));
        server("roof", (lv, p) -> { var q = mine().blockPosition(); for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) lv.setBlock(q.offset(x, 7, z), Blocks.STONE.defaultBlockState(), 3); });
        wait(2.5, () -> noise("under a roof", 0.1F, 0.5F));
        server("no roof", (lv, p) -> { var q = mine().blockPosition(); for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) lv.setBlock(q.offset(x, 7, z), Blocks.AIR.defaultBlockState(), 3); });
        wait(2.5, () -> noise("under the sky", 0, 0));
        server("two cars on one wave", (lv, p) -> {
            CarEntity me = (CarEntity) p.getVehicle(), other = new CarEntity(me.getType(), lv);
            other.radio().load(me.radio().save());
            Field on = com.citygarage.radio.Radio.class.getDeclaredField("on");
            on.setAccessible(true);
            on.setBoolean(other.radio(), true);
            for (int i = 0; i < 3; i++) { me.radio().tick(); other.radio().tick(); }
            LOG.info("SHOTS two cars hear '{}' and '{}'", me.radio().now().title(), other.radio().now().title());
            if (!me.radio().on() || !other.radio().on() || me.radio().now() != other.radio().now()) LOG.error("SHOTS FAILED two cars hear different things");
        });
        server("a long broadcast", (lv, p) -> broadcast(lv));
        step("back to own songs", () -> key(Net.STATION, 0, ""));
        until("own song", () -> deckKind() == 2 && sounding(), 15, () -> {});
        // едем, не отрываясь от магнитолы
        step("drive leaning", () -> xdo("mousemove", "640", "360", "keydown", "w"));
        wait(1.2, () -> { shot("radio_driving"); log("leaning"); if (mine().speed() < 0.1) LOG.error("SHOTS FAILED cannot drive at the radio"); xdo("keyup", "w", "keydown", "s"); });
        wait(0.9, () -> xdo("keyup", "s"));
        step("close", () -> mc.screen.keyPressed(256, 0, 0));
        wait(0.6, () -> { if (mc.screen != null) LOG.error("SHOTS FAILED the radio did not close"); shot("ahead2"); });
        look("dash_idle", -34, 20);
        step("next", () -> KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(262, 0)));
        wait(0.35, () -> shot("hand_next"));
        look("ahead3", 0, 6);
        step("louder", () -> KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(265, 0)));
        wait(0.3, () -> shot("hud_volume"));
        // реклама: случайно, и своя папка
        step("to the radio", () -> look0(-34, 20));
        java.nio.file.Path ads = mc.gameDirectory.toPath().resolve("paranoid").resolve("radio-ads");
        int[] n = new int[3];
        for (int i = 0; i < 18; i++) {
            step("skip", () -> key(Net.NEXT, 0, ""));
            wait(1.1, () -> { if (deckKind() == 1 || deckKind() == 3) { n[0]++; if (n[0] == 1) { deck("ad"); shot("dash_ad"); mc.setScreen(null); KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(82, 0)); n[2] = 1; } } n[1]++; });
            wait(0.1, () -> {});
            until("lean", () -> n[2] != 1 || since() > 0.9, 5, () -> { if (n[2] == 1) { n[2] = 2; shot("radio_ad"); mc.screen.keyPressed(256, 0, 0); } });
        }
        step("ads", () -> { String[] l = ads.toFile().list(); LOG.info("SHOTS ads {} of {} skips, files {} {}", n[0], n[1], l == null ? -1 : l.length, l == null ? "" : String.join("; ", l)); if (n[0] == 0 || n[0] > 13) LOG.error("SHOTS FAILED ads are not random"); });
        step("own ads", () -> {
            try {
                for (java.io.File f : ads.toFile().listFiles()) f.delete();
                try (var in = CityGarage.class.getResourceAsStream("/assets/city_garage/radio/m8.ogg")) { java.nio.file.Files.write(ads.resolve("Моя реклама.ogg"), in.readAllBytes()); }
            } catch (Exception e) { LOG.error("SHOTS FAILED", e); }
            n[0] = n[1] = 0;
        });
        wait(11, () -> {});
        for (int i = 0; i < 24; i++) {
            step("skip", () -> { if (n[0] == 0) key(Net.NEXT, 0, ""); });
            wait(0.9, () -> { if (deckKind() == 3 && n[0]++ == 0) { deck("my own ad"); shot("own_ad"); } if (deckKind() == 1) n[1]++; });
        }
        step("own", () -> { LOG.info("SHOTS own ad heard {}, old ones after deleting {}, files {}", n[0], n[1], ads.toFile().list().length); if (n[0] == 0) LOG.error("SHOTS FAILED own ad was not played"); if (ads.toFile().list().length != 1) LOG.error("SHOTS FAILED deleted ads came back"); });
        step("back", () -> key(Net.PREV, 0, ""));
        wait(1.5, () -> { deck("previous"); if (deckKind() != 2) LOG.error("SHOTS FAILED back is not a song"); });
        step("radio off for now", () -> look0(0, 6));
        wait(0.6, () -> shot("hud_song"));
        // езда
        server("start line", (lv, p) -> {});
        Vec3[] from = new Vec3[1];
        step("gas", () -> { from[0] = mine().position(); mc.options.keyUp.setDown(true); });
        for (int i = 0; i < 5; i++) wait(1, () -> log("gas"));
        step("shot", () -> shot("drive"));
        step("left", () -> mc.options.keyLeft.setDown(true));
        wait(0.35, () -> { shot("turn_left"); mc.options.keyLeft.setDown(false); mc.options.keyRight.setDown(true); log("left"); });
        wait(0.35, () -> { mc.options.keyRight.setDown(false); mc.options.keyUp.setDown(false); mc.options.keyDown.setDown(true); log("right"); });
        wait(1.6, () -> { mc.options.keyDown.setDown(false); log("braked"); shot("braked"); });
        // горка по ступеням
        put("to the steps", 7.5, 0, 45, 0);
        step("gas", () -> mc.options.keyUp.setDown(true));
        for (int i = 0; i < 6; i++) wait(0.6, () -> { log("steps"); shot("steps"); });
        step("stop", () -> { mc.options.keyUp.setDown(false); mc.options.keyJump.setDown(true); });
        wait(1.5, () -> { mc.options.keyJump.setDown(false); log("stopped"); });
        // одиночный блок посередине дороги и поле с травой
        server("lone", (lv, p) -> { lv.setBlock(s.o.offset(-5, 0, 60), Blocks.CHEST.defaultBlockState(), 2); s.fill(-11, -1, 70, -2, -1, 78, Blocks.SAND); lv.setBlock(s.o.offset(-5, 0, 72), Blocks.SHORT_GRASS.defaultBlockState(), 2); });
        put("lone block", -4.5, 0, 50, 0);
        step("gas", () -> { view(1); mc.options.keyUp.setDown(true); });
        for (int i = 0; i < 7; i++) wait(0.35, () -> { log("lone"); shot("lone"); });
        step("off", () -> { mc.options.keyUp.setDown(false); view(0); });
        // правая дверь — место рядом с водителем
        server("right", (lv, p) -> { p.stopRiding(); at(p, -2.8, 0, -0.4, -1, 1.0, -0.2); });
        wait(1.2, () -> KeyMapping.click(mc.options.keyUse.getKey()));
        wait(1.2, () -> { shot("passenger"); LOG.info("SHOTS passenger: left {} driver {}", mine().left(mc.player), mine().driver()); if (mc.player.getVehicle() != mine() || mine().left(mc.player)) LOG.error("SHOTS FAILED right door did not give the right seat"); });
        // стена
        server("wall", (lv, p) -> s.fill(-12, 0, 120, 12, 4, 121, Blocks.BRICKS));
        put("to the wall", -5, 0, 95, 0);
        step("gas", () -> mc.options.keyUp.setDown(true));
        for (int i = 0; i < 5; i++) wait(0.7, () -> log("wall"));
        step("off", () -> { mc.options.keyUp.setDown(false); shot("wall"); double z = mine().getZ() - s.o.getZ(); if (z > 118) LOG.error("SHOTS FAILED went through the wall: {}", z); });
        server("no wall", (lv, p) -> s.fill(-12, 0, 120, 12, 4, 121, Blocks.AIR));
        // вдоль стены: чиркает бортом и может отвернуть
        server("side wall", (lv, p) -> s.fill(-12, 0, 100, -12, 3, 180, Blocks.BRICKS));
        put("along the wall", -6, 0, 100, 25);
        step("gas", () -> { view(1); mc.options.keyUp.setDown(true); });
        for (int i = 0; i < 4; i++) wait(0.6, () -> { log("rub"); shot("rub"); });
        step("away", () -> mc.options.keyLeft.setDown(true));
        for (int i = 0; i < 3; i++) wait(0.4, () -> log("turn away"));
        step("off", () -> { shot("rub_away"); mc.options.keyLeft.setDown(false); mc.options.keyUp.setDown(false); view(0); if (mine().getX() - s.o.getX() < -10) LOG.error("SHOTS FAILED stuck at the wall"); });
        // занос с ручником, вид сзади
        put("drift", -5, 0, 100, 0);
        step("gas", () -> { view(1); mc.options.keyUp.setDown(true); });
        wait(3.2, () -> { mc.options.keyRight.setDown(true); mc.options.keyJump.setDown(true); });
        wait(0.6, () -> { shot("drift"); log("drift"); });
        wait(0.6, () -> { shot("drift"); log("drift"); mc.options.keyUp.setDown(false); mc.options.keyRight.setDown(false); });
        wait(1.5, () -> { mc.options.keyJump.setDown(false); log("drifted"); view(0); });
        // другая машина и мобы на пути
        LivingEntity[] pig = new LivingEntity[1];
        server("others", (lv, p) -> {
            s.car(-5, 0, 60, 90);
            pig[0] = EntityType.PIG.create(lv);
            pig[0].setNoGravity(false);
            pig[0].moveTo(s.o.getX() - 5, s.o.getY(), s.o.getZ() + 35, 0, 0);
            lv.addFreshEntity(pig[0]);
        });
        put("to the pig", -5, 0, 24, 0);
        step("gas", () -> mc.options.keyUp.setDown(true));
        for (int i = 0; i < 6; i++) wait(0.6, () -> { log("pig"); shot("pig"); });
        step("off", () -> { mc.options.keyUp.setDown(false); double z = mine().getZ() - s.o.getZ(); LOG.info("SHOTS pig health {} at {}", pig[0].getHealth(), pig[0].position()); if (z > 58) LOG.error("SHOTS FAILED went through the car {}", z); });
        step("radio on", () -> key(Net.POWER, 1, ""));
        until("song", () -> deckKind() == 2 && sounding(), 25, () -> {});
        // выход
        server("exit", (lv, p) -> p.stopRiding());
        wait(0.5, () -> { shot("got_out"); LOG.info("SHOTS out: {} car {}", mc.player.position(), mine().position()); if (CarSolid.local(mine(), mc.player.position()).horizontalDistance() < 1.3) LOG.error("SHOTS FAILED got out inside the car"); });
        wait(1.2, () -> { if (mine().flag(CarEntity.DOOR_L)) LOG.error("SHOTS FAILED the door stayed open"); deck("outside"); });
        server("block", (lv, p) -> { car.door(CarEntity.DOOR_L, true); });
        wait(2, () -> { deck("door open"); shot("left_open"); });
        // насквозь не пройти, на крыше стоять можно
        for (double z : new double[]{1.6, 0, -2}) {
            server("push", (lv, p) -> { p.setGameMode(GameType.SURVIVAL); at(p, 3.0, 0, z, 0, 1, z); });
            wait(0.4, () -> mc.options.keyUp.setDown(true));
            wait(1.3, () -> { mc.options.keyUp.setDown(false); Vec3 q = CarSolid.local(mine(), mc.player.position()); LOG.info("SHOTS pushed: {}", q); if (Math.abs(q.x) < 1.4) LOG.error("SHOTS FAILED walked into the car"); });
        }
        server("roof", (lv, p) -> at(p, 0, 2.3, -0.3, 0, 1.5, 3));
        wait(6, () -> { Vec3 q = CarSolid.local(mine(), mc.player.position()); LOG.info("SHOTS on the roof: {}", q); shot("roof"); if (q.y < 1.6) LOG.error("SHOTS FAILED fell through the roof"); });
        // звук глуше с расстоянием и пропадает
        cam("away", 30, 1, 0, 0, 1, 0, 1.5);
        step("away", () -> deck("30 blocks away"));
        cam("away2", 75, 1, 0, 0, 1, 0, 1.5);
        step("away2", () -> deck("75 blocks away"));
        for (com.citygarage.Kind k : com.citygarage.Kind.values()) if (k.bike != null) ride(k); else if (k != com.citygarage.Kind.BUMBLEBEE) tour(k);
        step("bumblebee again", () -> now = com.citygarage.Kind.BUMBLEBEE);
        salon();
        // парковка: видеокарта и процессор
        server("bench", (lv, p) -> { p.setGameMode(GameType.CREATIVE); for (var e : lv.getEntitiesOfClass(CarEntity.class, p.getBoundingBox().inflate(400))) e.discard(); p.teleportTo(lv, s.o.getX(), s.o.getY(), s.o.getZ() + 140, 0, 8); });
        wait(4, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(4, () -> { measure = false; LOG.info("SHOTS bench empty: {} ms per frame, {} frames", String.format("%.3f", cpuSum / 1e6 / Math.max(1, frames)), frames); });
        server("ten", (lv, p) -> { int[] c = {4, 15, 0, 14, 11, 3, 1, 13, 6, 10}; for (int i = 0; i < 10; i++) { var k = com.citygarage.Kind.values()[i % 3]; var q = s.car(k, -9 + i % 5 * 4, 0, 152 + i / 5 * 9, 180); if (i > 2) q.paint(c[i]); } });
        wait(3, () -> { shot("ten_cars"); cpuSum = 0; frames = 0; measure = true; });
        wait(4, () -> { measure = false; LOG.info("SHOTS bench 10 cars: {} ms per frame, {} frames", String.format("%.3f", cpuSum / 1e6 / Math.max(1, frames)), frames); });
        server("bikes", (lv, p) -> { for (var e : lv.getEntitiesOfClass(CarEntity.class, p.getBoundingBox().inflate(400))) e.discard(); for (int i = 0; i < 10; i++) { var k = i % 2 == 0 ? com.citygarage.Kind.BICYCLE : com.citygarage.Kind.MOTORCYCLE; var q = s.car(k, -5 + i % 5 * 2.4, 0, 147 + i / 5 * 4, 180); q.paint(com.citygarage.item.Paint.all(k)[i / 2 % 4]); } });
        wait(3, () -> { shot("ten_bikes"); cpuSum = 0; frames = 0; measure = true; });
        wait(4, () -> { measure = false; LOG.info("SHOTS bench 10 bikes: {} ms per frame, {} frames", String.format("%.3f", cpuSum / 1e6 / Math.max(1, frames)), frames); });
        end();
    }

    private void clear(ServerLevel lv, ServerPlayer p) {
        p.stopRiding();
        for (var e : lv.getEntitiesOfClass(CarEntity.class, p.getBoundingBox().inflate(400))) e.discard();
        p.getInventory().clearContent();
        p.getAbilities().flying = false;
        p.onUpdateAbilities();
    }

    private void turn(float yaw, float pitch) { step("turn", () -> { mc.player.setYRot(yaw); mc.player.setXRot(pitch); }); }
    private void cams(net.minecraft.client.CameraType t) { step("camera", () -> mc.options.setCameraType(t)); }

    private boolean film() { try { Method m = cls("Scene").getDeclaredMethod("on"); m.setAccessible(true); return (boolean) m.invoke(null); } catch (Exception e) { throw new IllegalStateException(e); } }
    private void press(int key) { step("press", () -> KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(key, 0))); }

    /** Снять сценку целиком: кадр каждые sec секунд, пока она идёт. */
    private void reel(String n, double sec, int max) {
        until("film " + n, this::film, 8, () -> LOG.info("SHOTS film {} starts", n));
        for (int i = 0; i < max; i++) wait(i == 0 ? 0.15 : sec, () -> { if (film()) shot(n); });
        until("film " + n + " ends", () -> !film(), 40, () -> LOG.info("SHOTS film {} over", n));
        wait(1.0, () -> { if (mine().flag(CarEntity.FUELING)) LOG.error("SHOTS FAILED the car is still held at the pump"); if (mine().litres() < mine().kind().tank() - 0.1) LOG.error("SHOTS FAILED tank {} after {}", mine().litres(), n); });
    }

    /** Поставить колонку: где (от начала улицы) и куда смотрит. */
    private BlockPos pumpAt(ServerLevel lv, int i, int x, int z, net.minecraft.core.Direction d) {
        var st = CityGarage.PUMPS.get(i).get().defaultBlockState().setValue(com.citygarage.block.PumpBlock.FACING, d);
        BlockPos q = s.o.offset(x, 0, z);
        lv.setBlock(q, st, 3);
        lv.setBlock(q.above(), st.setValue(com.citygarage.block.PumpBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 3);
        return q;
    }

    /** Колонка: поставить, подъехать, купить, посмотреть сценку, пропустить её; пешком, мотоцикл, у стены, ночью; пустой бак, выход на ходу. */
    private void pump() {
        com.citygarage.block.PumpBlockEntity[] b = {null};
        BlockPos[] at = {null};
        server("pump", (lv, p) -> {
            clear(lv, p);
            car = s.car(-2, 0, 130, 0);
            car.litres(6);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CityGarage.PUMP_ITEM.get()));
            p.teleportTo(lv, s.o.getX() + 1.2, s.o.getY(), s.o.getZ() + 129.5, -90, 48);
        });
        wait(2.5, () -> shot("pump_item"));
        use();
        wait(1.0, () -> {
            for (BlockPos q : BlockPos.betweenClosed(mc.player.blockPosition().offset(-3, -1, -3), mc.player.blockPosition().offset(4, 2, 3))) if (mc.level.getBlockEntity(q) instanceof com.citygarage.block.PumpBlockEntity e) { b[0] = e; at[0] = q.immutable(); }
            LOG.info("SHOTS pump at {} {}", at[0], at[0] == null ? null : mc.level.getBlockState(at[0]));
            if (b[0] == null) throw new IllegalStateException("no pump");
        });
        server("sit", (lv, p) -> { p.setGameMode(GameType.SURVIVAL); p.getInventory().clearContent(); p.getInventory().add(new ItemStack(Items.EMERALD, 16)); p.containerMenu.broadcastFullState(); p.startRiding(car, true); });
        wait(1.5, () -> { shot("pump_offer"); mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); });
        press(71);
        reel("film", 0.42, 60);
        wait(0.3, () -> { shot("pump_done"); LOG.info("SHOTS paid {} for {} litres, car {}", b[0].sum, b[0].litres, mine().litres()); });
        server("money", (lv, p) -> { int n = p.getInventory().countItem(Items.EMERALD); LOG.info("SHOTS emeralds left {} of 16", n); if (n != 11) LOG.error("SHOTS FAILED petrol money"); });
        // пропустить
        server("again", (lv, p) -> car.litres(20));
        wait(1.0, () -> {});
        press(71);
        until("film", this::film, 8, () -> {});
        wait(2.0, () -> mc.options.keyJump.setDown(true));
        wait(0.4, () -> { mc.options.keyJump.setDown(false); shot("skipped"); if (film()) LOG.error("SHOTS FAILED the film was not skipped"); });
        wait(0.6, () -> { LOG.info("SHOTS skipped: litres {} held {}", mine().litres(), mine().flag(CarEntity.FUELING)); if (mine().flag(CarEntity.FUELING) || mine().litres() < 49.9) LOG.error("SHOTS FAILED after the skip"); mc.options.keyUp.setDown(true); });
        wait(0.8, () -> { mc.options.keyUp.setDown(false); mc.options.keyDown.setDown(true); if (mine().speed() < 0.05) LOG.error("SHOTS FAILED cannot leave the pump"); });
        wait(1.0, () -> { mc.options.keyDown.setDown(false); shot("skipped_bye"); });
        // мало денег: на сколько хватает
        server("poor", (lv, p) -> { p.stopRiding(); clear(lv, p); car = s.car(-2, 0, 130, 0); car.litres(6); p.setGameMode(GameType.SURVIVAL); p.getInventory().clearContent(); p.getInventory().add(new ItemStack(Items.EMERALD, 1)); at(p, 2.6, 0, 1.0, 4.5, 1.0, -0.5); });
        until("free pump", () -> !b[0].busy(), 20, () -> {});
        wait(1.0, () -> { mc.player.setYRot(-120); mc.player.setXRot(22); });
        server("look", (lv, p) -> { Vec3 d = Vec3.atBottomCenterOf(at[0]).add(0, 1, 0).subtract(p.getEyePosition()); p.teleportTo(lv, p.getX(), p.getY(), p.getZ(), (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))); });
        wait(0.6, () -> {});
        use();
        wait(0.6, () -> { shot("pump_price"); if (b[0].busy()) LOG.error("SHOTS FAILED bought at the first click"); });
        use();
        until("film", this::film, 8, () -> shot("foot"));
        for (int i = 0; i < 9; i++) wait(1.6, () -> { if (film()) shot("foot"); });
        until("over", () -> !film(), 30, () -> {});
        wait(1.0, () -> { shot("foot_after"); LOG.info("SHOTS one emerald: {} litres in the car", mine().litres()); if (Math.abs(mine().litres() - 16) > 0.3) LOG.error("SHOTS FAILED one emerald gave {}", mine().litres()); });
        // мотоцикл, ночь
        server("motorcycle", (lv, p) -> { clear(lv, p); lv.setDayTime(18000); car = s.car(com.citygarage.Kind.MOTORCYCLE, 0.8, 0, 129, 20); car.litres(3); p.setGameMode(GameType.CREATIVE); p.startRiding(car, true); });
        until("free pump", () -> !b[0].busy(), 20, () -> {});
        wait(1.5, () -> shot("motorcycle_offer"));
        press(71);
        reel("motorcycle_film", 1.0, 22);
        // «Бизон»: колонка слева, потом справа
        for (int side = 0; side < 2; side++) {
            float turn = side * 180;
            String n = side == 0 ? "bison_film" : "bison_film2";
            server("bison", (lv, p) -> { p.stopRiding(); clear(lv, p); lv.setDayTime(4000); car = s.car(com.citygarage.Kind.BISON, -1.6, 0, turn == 0 ? 131 : 128, turn); car.litres(8); p.setGameMode(GameType.CREATIVE); p.startRiding(car, true); });
            until("free pump", () -> !b[0].busy(), 20, () -> {});
            wait(1.5, () -> shot(n + "_offer"));
            press(71);
            reel(n, 0.7, 30);
        }
        // носом к колонке, сзади стена; другая колонка
        BlockPos[] w = {null};
        server("wall", (lv, p) -> { clear(lv, p); lv.setDayTime(4000); s.fill(-12, 0, 164, 12, 4, 164, Blocks.BRICKS); w[0] = pumpAt(lv, 3, 0, 163, net.minecraft.core.Direction.NORTH); p.setGameMode(GameType.CREATIVE); p.teleportTo(lv, s.o.getX(), s.o.getY(), s.o.getZ() + 155, 0, 0); car = s.car(0.6, 0, 158.4, 12); car.paint(14); car.litres(25); p.startRiding(car, true); });
        wait(2.0, () -> shot("wall_offer"));
        press(71);
        reel("wall_film", 1.0, 22);
        // со стороны: другой игрок заправляется, а мы смотрим; и цена кадра
        server("tight", (lv, p) -> { p.stopRiding(); clear(lv, p); s.fill(-12, 0, 164, 12, 4, 164, Blocks.AIR); lv.destroyBlock(w[0], false); w[0] = pumpAt(lv, 1, 4, 170, net.minecraft.core.Direction.WEST); s.fill(6, 0, 160, 6, 3, 180, Blocks.STONE_BRICKS); car = s.car(1.2, 0, 171, 180); car.paint(0); car.litres(30); p.setGameMode(GameType.CREATIVE); p.startRiding(car, true); });
        wait(2.0, () -> {});
        press(71);
        until("film", this::film, 8, () -> { cpuSum = 0; frames = 0; measure = true; });
        reel("tight_film", 1.0, 22);
        step("bench film", () -> { measure = false; LOG.info("SHOTS bench film: {} ms per frame, {} frames", String.format("%.3f", cpuSum / 1e6 / Math.max(1, frames)), frames); });
        server("no walls", (lv, p) -> { p.stopRiding(); clear(lv, p); s.fill(6, 0, 160, 6, 3, 180, Blocks.AIR); lv.destroyBlock(w[0], false); car = s.car(-2, 0, 130, 0); p.setGameMode(GameType.SPECTATOR); });
        step("hud", () -> mc.options.hideGui = true);
        cam("pump_front", 2.0, 1.5, 0.6, 5.2, 0.9, -0.5, 1.5);
        cam("pump_far", 4, 3, 34, 5.2, 0.9, -0.5, 0.8);
        server("four", (lv, p) -> {
            lv.setDayTime(4000);
            for (int i = 0; i < 4; i++) {
                var st = CityGarage.PUMPS.get(i).get().defaultBlockState().setValue(com.citygarage.block.PumpBlock.FACING, net.minecraft.core.Direction.SOUTH);
                BlockPos q = s.o.offset(3 + i * 2, 0, 140);
                lv.setBlock(q, st, 3);
                lv.setBlock(q.above(), st.setValue(com.citygarage.block.PumpBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 3);
            }
        });
        cam("pumps_four", 8.2, 1.7, 15.5, 8.4, 1.0, 10.5, 1.0);
        cam("pumps_angle", 12.5, 2.4, 14.4, 8.4, 0.9, 10.5, 0.6);
        cam("pumps_side", 12.9, 1.4, 11.6, 11.2, 1.0, 10.5, 0.6);
        cam("pumps_back", 5.6, 2.0, 6.2, 8.4, 0.9, 10.5, 0.6);
        cam("pumps_near", 5.3, 1.45, 12.0, 5.5, 1.1, 10.5, 0.6);
        cam("pumps_far", 5, 3, 42, 8.4, 0.9, 10.5, 0.8);
        cam("pumps_mid", 6, 2, 35, 8.4, 0.9, 10.5, 0.8);
        server("night", (lv, p) -> lv.setDayTime(18000));
        cam("pumps_night", 9.6, 1.9, 15.0, 8.4, 1.0, 10.5, 0.8);
        wait(0.2, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(3, () -> { measure = false; LOG.info("SHOTS bench 4 pumps: {} ms per frame, {} frames", String.format("%.3f", cpuSum / 1e6 / Math.max(1, frames)), frames); });
        // пустой бак и выход на ходу
        server("dry", (lv, p) -> { lv.setDayTime(4000); p.setGameMode(GameType.SURVIVAL); lv.destroyBlock(at[0], false); car.litres(0.02); p.teleportTo(lv, s.o.getX() - 4, s.o.getY(), s.o.getZ() + 130, 0, 0); p.startRiding(car, true); });
        wait(1.5, () -> { if (mc.level.getBlockEntity(at[0]) != null || !mc.level.getBlockState(at[0].above()).isAir()) LOG.error("SHOTS FAILED half of the pump is left"); mc.options.hideGui = false; mc.player.setYRot(0); mc.player.setXRot(5); mc.options.keyUp.setDown(true); });
        wait(5, () -> { shot("dry"); LOG.info("SHOTS dry: litres {} speed {}", mine().litres(), mine().run); if (!mine().dry() || mine().run > 0.25) LOG.error("SHOTS FAILED drives without petrol"); });
        server("some", (lv, p) -> car.litres(9));
        double[] was = {0, 0};
        wait(4, () -> { shot("little_petrol"); LOG.info("SHOTS little: litres {} speed {}", mine().litres(), mine().run); if (mine().run < 0.5) LOG.error("SHOTS FAILED slow with petrol {}", mine().run); was[0] = mine().getZ(); mc.options.keyShift.setDown(true); });
        until("out", () -> mc.player.getVehicle() == null, 5, () -> { mc.options.keyShift.setDown(false); mc.options.keyUp.setDown(false); was[1] = mine().getZ(); });
        for (int i = 0; i < 3; i++) wait(1.5, () -> { LOG.info(String.format("SHOTS left moving car: brake way %.2f then rolled %.3f", was[1] - was[0], mine().getZ() - was[1])); if (Math.abs(mine().getZ() - was[1]) > 0.05) LOG.error("SHOTS FAILED the car rolls after getting out"); });
    }

    /** Доставка по кадрам: рамка, водитель, прощание. */
    private void arrivals() {
        step("hud", () -> mc.options.hideGui = true);
        for (int k = 0; k < 5; k++) {
            com.citygarage.Kind kind = new com.citygarage.Kind[]{com.citygarage.Kind.BUMBLEBEE, com.citygarage.Kind.BICYCLE, com.citygarage.Kind.BUMBLEBEE, com.citygarage.Kind.MOTORCYCLE, com.citygarage.Kind.BISON}[k];
            int road = new int[]{9, 7, 0, 0, 9}[k];
            String n = "arr_" + kind.id + "_";
            server("arrive", (lv, p) -> {
                clear(lv, p);
                p.setGameMode(GameType.SPECTATOR);
                p.teleportTo(lv, s.o.getX() + 4.5, s.o.getY() + 0.4, s.o.getZ() + 133.5, 125, 10);
            });
            wait(1.5, () -> {});
            server("go", (lv, p) -> { car = new CarEntity(kind.type(), lv); car.arrive(s.o.getX(), s.o.getY(), s.o.getZ() + 131, 0, road); lv.addFreshEntity(car); });
            for (int i = 0; i < (road == 0 ? 10 : 15); i++) wait(0.45, () -> shot(n + "f"));
            wait(1.5, () -> { LOG.info("SHOTS arrived {} at {} host {} show {}", kind, mine().getZ() - s.o.getZ(), mine().flag(CarEntity.HOST), mine().show); shot(n + "end"); if (mine().arrives() || mine().show != null || mine().speed() != 0) LOG.error("SHOTS FAILED the delivery did not finish"); });
        }
        server("back", (lv, p) -> { clear(lv, p); p.setGameMode(GameType.CREATIVE); });
        step("hud", () -> mc.options.hideGui = false);
    }

    /** Автосалон: машина в окне, выбор места, доставка. */
    private void salon() {
        step("window", () -> mc.setScreen(new net.minecraft.client.gui.screens.Screen(net.minecraft.network.chat.Component.empty()) {
            @Override public void render(net.minecraft.client.gui.GuiGraphics g, int mx, int my, float pt) {
                g.fill(0, 0, width, height, 0xFFF2F2F6);
                int i = 0;
                for (com.citygarage.Kind k : com.citygarage.Kind.values()) {
                    int x = width / 8 * (1 + i % 4 * 2), y = height / 4 * (1 + i / 4 * 2);
                    com.citygarage.client.ShowroomView.draw(g, k.id, k.paint, x, y, width / 4F - 10, height / 2F - 30, 215, 14);
                    i++;
                }
            }
        }));
        wait(1, () -> { shot("salon_window"); mc.setScreen(null); });
        boolean[] ok = {false, false};
        for (com.citygarage.Kind k : new com.citygarage.Kind[]{com.citygarage.Kind.BUMBLEBEE, com.citygarage.Kind.BISON, com.citygarage.Kind.BICYCLE, com.citygarage.Kind.MOTORCYCLE}) {
            String n = "salon_" + k.id + "_";
            server("salon", (lv, p) -> {
                p.stopRiding();
                for (var e : lv.getEntitiesOfClass(CarEntity.class, p.getBoundingBox().inflate(400))) e.discard();
                p.setGameMode(GameType.CREATIVE);
                p.getInventory().clearContent();
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(lv, s.o.getX(), s.o.getY(), s.o.getZ() + 130, 0, 25);
            });
            wait(2, () -> {
                ok[0] = false;
                com.citygarage.client.ShowroomView.place(k.id, com.citygarage.item.Paint.all(k)[1], q -> {
                    ok[0] = true;
                    var srv = mc.getSingleplayerServer();
                    srv.execute(() -> {
                        ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
                        String why = com.citygarage.Showroom.check(p, k.id, q[0], q[1], q[2], (float) q[3]);
                        boolean done = why.isEmpty() && com.citygarage.Showroom.deliver(p, k.id, com.citygarage.item.Paint.all(k)[1], q[0], q[1], q[2], (float) q[3]);
                        LOG.info("SHOTS salon {} at {} {} {}: '{}' {}", k, q[0], q[1], q[2], why, done);
                        if (!done) LOG.error("SHOTS FAILED the car was not delivered: {}", why);
                        String again = com.citygarage.Showroom.check(p, k.id, q[0], q[1], q[2], (float) q[3]);
                        LOG.info("SHOTS salon {} the same place again: '{}'", k, again);
                    });
                }, () -> ok[1] = true);
            });
            wait(0.8, () -> shot(n + "place"));
            if (k == com.citygarage.Kind.BUMBLEBEE) {
                step("wall", () -> { mc.player.setYRot(90); mc.player.setXRot(4); });
                wait(0.8, () -> { shot(n + "wall"); KeyMapping.click(mc.options.keyUse.getKey()); });
                wait(0.5, () -> { if (ok[0]) LOG.error("SHOTS FAILED ordered into a wall"); mc.player.setYRot(0); mc.player.setXRot(25); });
                wait(0.8, () -> { });
            }
            step("yes", () -> KeyMapping.click(mc.options.keyUse.getKey()));
            wait(1.0, () -> { if (!ok[0]) LOG.error("SHOTS FAILED the click did not choose the place"); mc.player.setXRot(8); shot(n + "far"); });
            wait(1.5, () -> shot(n + "comes"));
            wait(9, () -> {
                shot(n + "here");
                var all = CarSolid.list(mc.level);
                CarEntity c = all.isEmpty() ? null : all.get(all.size() - 1);
                LOG.info("SHOTS salon {} came: {} speed {} arrives {}", k, c == null ? null : c.position(), c == null ? 0 : c.speed(), c != null && c.arrives());
                if (c == null || c.arrives() || c.speed() != 0 || c.kind() != k) LOG.error("SHOTS FAILED {} has not come", k);
            });
        }
        step("esc", () -> com.citygarage.client.ShowroomView.place("bumblebee", 4, q -> { }, () -> ok[1] = true));
        wait(0.5, () -> { ok[1] = false; mc.pauseGame(false); });
        wait(0.5, () -> { LOG.info("SHOTS salon cancelled {} screen {}", ok[1], mc.screen); if (!ok[1] || mc.screen != null) LOG.error("SHOTS FAILED Esc did not cancel the place"); });
    }

    /** Осмотр и поездка на велосипеде или мотоцикле. */
    private void ride(com.citygarage.Kind k) {
        String n = k.id.substring(0, 2) + "_";
        boolean bicycle = k.bike.pedals();
        server("new " + k.id, (lv, p) -> {
            now = k;
            p.setGameMode(GameType.CREATIVE);
            for (var e : lv.getEntitiesOfClass(CarEntity.class, p.getBoundingBox().inflate(400))) e.discard();
            p.teleportTo(lv, s.o.getX() - 2, s.o.getY(), s.o.getZ() + 14, 0, 0);
        });
        wait(2, () -> {});
        server("set " + k.id, (lv, p) -> { car = s.car(k, -5, 0, 10, 0); p.getInventory().clearContent(); });
        step("hud", () -> mc.options.hideGui = true);
        cam(n + "front", 1.7, 1.5, 1.8, 0, 0.5, 0.05, 1.5);
        cam(n + "side", 2.3, 0.8, 0, 0, 0.55, 0, 0.5);
        cam(n + "back", -1.6, 1.6, -1.8, 0, 0.5, -0.05, 0.5);
        cam(n + "side2", -2.0, 0.7, 0.3, 0, 0.5, 0, 0.5);
        cam(n + "near", 0.9, 1.3, 1.1, 0, 0.7, 0.2, 0.5);
        cam(n + "wheel", 0.9, 0.45, 0.9, 0, 0.3, 0.45, 0.5);
        cam(n + "top", 0.3, 2.6, -1.0, 0, 0.5, 0, 0.5);
        cam(n + "low", 1.4, 0.15, -1.2, 0, 0.5, 0, 0.5);
        cam(n + "mid", 8, 2, 24, 0, 0.6, 0, 0.5);
        cam(n + "far", 9, 3, 31, 0, 0.6, 0, 0.5);
        server("night", (lv, p) -> { car.flag(CarEntity.LIGHTS, true); lv.setDayTime(18000); });
        cam(n + "night", 1.7, 1.5, 1.8, 0, 0.5, 0.05, 1);
        cam(n + "night2", -1.6, 1.4, -1.8, 0, 0.5, -0.05, 0.5);
        server("day", (lv, p) -> { lv.setDayTime(4000); car.flag(CarEntity.LIGHTS, false); });
        for (int i : com.citygarage.item.Paint.all(k)) {
            server("paint", (lv, p) -> car.paint(i));
            cam(n + "paint" + i, -1.7, 1.4, 1.7, 0, 0.5, 0.05, 0.4);
        }
        server("own paint", (lv, p) -> { car.paint(k.paint); p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CityGarage.CAR_ITEMS.get(k).get())); });
        step("hud", () -> mc.options.hideGui = false);
        wait(0.6, () -> shot(n + "item"));
        server("hand", (lv, p) -> { p.stopRiding(); p.getInventory().clearContent(); });
        if (bicycle) {
            aim("basket", 1.7, 0, 1.3, 0, 0.75, 0.6);
            use();
            wait(1.0, () -> { shot(n + "basket_gui"); LOG.info("SHOTS basket screen {}", mc.screen); if (!(mc.player.containerMenu instanceof com.citygarage.entity.TrunkMenu t) || t.getRowCount() != 1) LOG.error("SHOTS FAILED the basket did not open"); });
            server("items", (lv, p) -> p.containerMenu.getSlot(4).set(new ItemStack(Items.APPLE, 5)));
            wait(0.4, () -> { shot(n + "basket_items"); mc.player.closeContainer(); });
            step("sneak", () -> mc.options.keyShift.setDown(true));
            wait(0.4, () -> {});
            use();
            wait(0.6, () -> { shot(n + "basket_full"); if (!mine().flag(CarEntity.BASKET)) LOG.error("SHOTS FAILED a full basket came off"); });
            server("empty", (lv, p) -> { if (car.trunkItems().countItem(Items.APPLE) != 5) LOG.error("SHOTS FAILED the basket lost the apples"); car.trunkItems().clearContent(); });
            use();
            wait(0.6, () -> { mc.options.keyShift.setDown(false); if (mine().flag(CarEntity.BASKET)) LOG.error("SHOTS FAILED the basket did not come off"); });
            step("hud", () -> mc.options.hideGui = true);
            cam(n + "bare", 1.7, 1.5, 1.8, 0, 0.5, 0.05, 0.6);
            cam(n + "bare2", 0.7, 1.4, -0.9, 0, 0.8, 0.4, 0.5);
            server("basket back", (lv, p) -> { car.flag(CarEntity.BASKET, true); });
            step("hud", () -> mc.options.hideGui = false);
        }
        aim("sit", 1.7, 0, -0.4, 0, 0.7, -0.3);
        use();
        wait(1.5, () -> { if (mc.player.getVehicle() != mine() || !mine().left(mc.player)) LOG.error("SHOTS FAILED did not sit on {}", k); });
        wait(0.1, () -> shot(n + "sat"));
        look(n + "ahead", 0, 6);
        look(n + "down", 0, 38);
        look(n + "down2", 0, 70);
        look(n + "left", 70, 20);
        look(n + "behind", -112, 12);
        step("R", () -> KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(82, 0)));
        wait(0.5, () -> { if (mc.screen != null) LOG.error("SHOTS FAILED a radio on {}", k); });
        step("horn", () -> key(Net.HORN, 0, ""));
        step("radio key", () -> key(Net.POWER, 1, ""));
        for (int i = 1; i <= 5; i++) {
            int q = i % 5;
            step("F5", () -> KeyMapping.click(mc.options.keyTogglePerspective.getKey()));
            wait(1.0, () -> { if (q != 0) shot(n + "cam" + q); });
        }
        for (float[] o : new float[][]{{90, 0}, {-50, 8}, {180, 5}, {140, -5}}) {
            step("around", () -> { view(1); orbit(o[0], o[1]); });
            wait(0.8, () -> shot(n + "sitting"));
        }
        // езда: разгон, поворот с наклоном, вид изнутри и сбоку
        put("ride", -5, 0, 20, 0);
        step("gas", () -> { view(1); mc.options.keyUp.setDown(true); });
        for (int i = 0; i < 3; i++) wait(0.8, () -> log(k.id + " gas"));
        for (float o : new float[]{90, 180, 30}) {
            step("side", () -> orbit(o, -4));
            wait(0.25, () -> { orbit(o, -4); shot(n + "ride"); });
        }
        step("turn", () -> { mc.options.keyLeft.setDown(true); orbit(180, -4); });
        wait(0.5, () -> { orbit(180, -4); shot(n + "lean"); log(k.id + " lean " + mine().lean); if (mine().lean > -5) LOG.error("SHOTS FAILED {} does not lean into the turn: {}", k, mine().lean); });
        step("other", () -> { mc.options.keyLeft.setDown(false); mc.options.keyRight.setDown(true); view(0); });
        wait(0.6, () -> { shot(n + "lean_in"); log(k.id + " lean " + mine().lean); org.joml.Vector3f a = mc.gameRenderer.getMainCamera().rotation().getEulerAnglesYXZ(new org.joml.Vector3f()); LOG.info("SHOTS {} camera roll {} for lean {}", k, Math.toDegrees(a.z), mine().lean); if (Math.abs(Math.toDegrees(a.z) + mine().lean * 0.45) > 3) LOG.error("SHOTS FAILED camera roll {}", Math.toDegrees(a.z)); });
        step("behind", () -> { view(1); });
        wait(0.4, () -> { shot(n + "lean_back"); mc.options.keyRight.setDown(false); mc.options.keyUp.setDown(false); mc.options.keyDown.setDown(true); });
        wait(1.6, () -> { log(k.id + " braked"); shot(n + "braked"); });
        wait(1.0, () -> { log(k.id + " back"); if (mine().speed() < -0.2) LOG.error("SHOTS FAILED {} goes back too fast", k); mc.options.keyDown.setDown(false); });
        // ступеньки
        put("steps", 7.5, 0, bicycle ? 54 : 48, 0);
        step("gas", () -> { view(1); mc.options.keyUp.setDown(true); });
        for (int i = 0; i < 6; i++) wait(0.45, () -> { orbit(100, 2); log(k.id + " steps"); shot(n + "steps"); });
        step("off", () -> mc.options.keyUp.setDown(false));
        // щель в один блок: проехать насквозь
        server("gap", (lv, p) -> { s.fill(-12, 0, 100, 12, 3, 104, Blocks.BRICKS); s.fill(-5, 0, 100, -5, 1, 104, Blocks.AIR); });
        put("gap", -4.5, 0, 92, 0);
        step("gas", () -> { view(0); mc.options.keyUp.setDown(true); });
        for (int i = 0; i < 4; i++) wait(0.5, () -> { log(k.id + " gap"); shot(n + "gap"); });
        wait(1.5, () -> { mc.options.keyUp.setDown(false); double z = mine().getZ() - s.o.getZ(); if (z < 105) LOG.error("SHOTS FAILED {} did not fit into a one-block gap: {}", k, z); });
        server("wall", (lv, p) -> s.fill(-12, 0, 100, 12, 3, 104, Blocks.BRICKS));
        put("wall", -4.5, 0, 85, 0);
        step("gas", () -> mc.options.keyUp.setDown(true));
        for (int i = 0; i < 4; i++) wait(0.7, () -> log(k.id + " wall"));
        step("off", () -> { mc.options.keyUp.setDown(false); shot(n + "wall"); if (mine().getZ() - s.o.getZ() > 99.5) LOG.error("SHOTS FAILED {} went through the wall", k); });
        server("no wall", (lv, p) -> s.fill(-12, 0, 100, 12, 3, 104, Blocks.AIR));
        server("out", (lv, p) -> p.stopRiding());
        wait(0.8, () -> { shot(n + "out"); LOG.info("SHOTS {} out {} prop {} lean {} roll {}", k, CarSolid.local(mine(), mc.player.position()), mine().prop, mine().lean, Math.toDegrees(mc.gameRenderer.getMainCamera().rotation().getEulerAnglesYXZ(new org.joml.Vector3f()).z)); if (Math.abs(mine().lean + k.bike.park()) > 0.5) LOG.error("SHOTS FAILED {} is not on its stand", k); });
        // сломать: предмет выпадает того же цвета
        server("break", (lv, p) -> { car.paint(com.citygarage.item.Paint.SKY); p.setGameMode(GameType.SURVIVAL); for (int i = 0; i < 4 && !car.isRemoved(); i++) car.hurt(lv.damageSources().playerAttack(p), 4); var l = lv.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, car.getBoundingBox().inflate(3)); LOG.info("SHOTS {} broke {} into {}", k, car.isRemoved(), l); if (l.size() != 1 || com.citygarage.item.CarItem.paint(l.get(0).getItem()) != com.citygarage.item.Paint.SKY) LOG.error("SHOTS FAILED breaking {}", k); for (var q : l) q.discard(); p.setGameMode(GameType.CREATIVE); });
        wait(0.5, () -> {});
    }

    private void orbit(float yaw, float pitch) {
        try {
            for (var v : new Object[][]{{"orbitYaw", yaw}, {"orbitPitch", pitch}}) { Field f = cls("Cam").getDeclaredField((String) v[0]); f.setAccessible(true); f.setFloat(null, (Float) v[1]); }
            Field f = cls("Cam").getDeclaredField("moved");
            f.setAccessible(true);
            f.setLong(null, net.minecraft.Util.getMillis());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Осмотр и поездка на другой машине. */
    private void tour(com.citygarage.Kind k) {
        String n = k.id.substring(0, 2) + "_";
        server("new " + k.id, (lv, p) -> {
            now = k;
            p.setGameMode(GameType.CREATIVE);
            for (var e : lv.getEntitiesOfClass(CarEntity.class, p.getBoundingBox().inflate(400))) e.discard();
            p.teleportTo(lv, s.o.getX() - 2, s.o.getY(), s.o.getZ() + 14, 0, 0);
        });
        wait(2, () -> {});
        server("set " + k.id, (lv, p) -> { car = s.car(k, -5, 0, 10, 0); p.getInventory().clearContent(); });
        step("hud", () -> mc.options.hideGui = true);
        double l = k.body.length(), w = k.body.wide();
        cam(n + "front", w + 2, 2.1, l + 2.2, 0, 0.7, 0.3, 1.5);
        cam(n + "front2", -w - 1.4, 1.5, l + 1.4, -0.2, 0.7, 0.9, 0.5);
        cam(n + "side", 4.6, 1.5, 0, 0, 0.9, 0, 0.5);
        cam(n + "back", -w - 1.8, 2.3, -l - 2.0, 0, 0.8, -0.5, 0.5);
        cam(n + "back2", w + 1.1, 1.3, -l - 1.2, 0.2, 0.7, -0.9, 0.5);
        cam(n + "nose", w * 0.7, 1.5, l + 1.1, 0.3, 0.6, l - 0.6, 0.5);
        cam(n + "wheel", w + 0.9, 0.6, k.wheels.f() + 0.7, w - 0.1, 0.45, k.wheels.f(), 0.5);
        cam(n + "top", 0.5, 4.6, -1.5, 0, 0.6, -0.1, 0.5);
        cam(n + "far", 14, 4, 46, 0, 0.7, 0, 0.5);
        cam(n + "mid", 10, 3, 30, 0, 0.7, 0, 0.5);
        server("doors", (lv, p) -> { car.door(CarEntity.DOOR_L, true); car.door(CarEntity.DOOR_R, true); if (k.rear != null) { car.door(CarEntity.DOOR_LB, true); car.door(CarEntity.DOOR_RB, true); } });
        if (k.rear != null) { cam(n + "rear", w + 1.6, 1.5, -1.9, 0.4, 0.8, -1.0, 1.2); cam(n + "rear2", -w - 1.4, 1.6, -0.2, -0.4, 0.8, -1.2, 0.5); }
        cam(n + "doors", 3.2, 1.9, -1.4, 0.3, 0.7, 0.3, 1.2);
        cam(n + "doors2", -3.0, 2.0, 1.4, -0.3, 0.7, 0, 0.5);
        cam(n + "doors3", 2.6, 1.7, 2.8, 0.6, 0.7, 0, 0.5);
        server("trunk", (lv, p) -> { car.door(CarEntity.DOOR_L, false); car.door(CarEntity.DOOR_R, false); if (k.rear != null) { car.door(CarEntity.DOOR_LB, false); car.door(CarEntity.DOOR_RB, false); } car.flag(CarEntity.TRUNK, true); });
        cam(n + "trunk", 1.3, 2.3, -l - 1.6, 0, 0.9, -l + 0.6, 1.2);
        cam(n + "trunk2", -0.4, 2.6, -l - 0.9, 0, 0.8, -l + 0.8, 0.5);
        cam(n + "under", 2.6, 0.2, -l - 0.9, 0, 0.5, -0.5, 0.5);
        server("night", (lv, p) -> { car.flag(CarEntity.TRUNK, false); car.flag(CarEntity.LIGHTS, true); lv.setDayTime(18000); });
        cam(n + "night", w + 2, 1.7, l + 2.2, 0, 0.7, 0.3, 1);
        cam(n + "night2", -w - 1.8, 1.9, -l - 2.2, 0, 0.7, -0.5, 0.5);
        server("day", (lv, p) -> { lv.setDayTime(4000); car.flag(CarEntity.LIGHTS, false); });
        for (int i : k.rear != null ? com.citygarage.item.Paint.all(k) : new int[]{0, 15, 5, 10}) {
            server("paint", (lv, p) -> car.paint(i));
            cam(n + "paint" + i, w + 2, 2.1, l + 2.2, 0, 0.7, 0.3, 0.4);
        }
        server("own paint", (lv, p) -> { car.paint(k.paint); p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CityGarage.CAR_ITEMS.get(k).get())); });
        step("hud", () -> mc.options.hideGui = false);
        wait(0.6, () -> shot(n + "item"));
        server("hand", (lv, p) -> p.getInventory().clearContent());
        aim("trunk gui", 0.2, 0.2, -l - 1.9, 0, 0.9, -l + 0.3);
        use();
        wait(1.0, () -> { shot(n + "trunk_gui"); if (!mine().flag(CarEntity.TRUNK)) LOG.error("SHOTS FAILED the trunk of {} did not open", k); mc.player.closeContainer(); });
        aim("door", w + 1.6, 0, -0.4, w - 0.2, 0.9, 0);
        use();
        wait(0.25, () -> shot(n + "getting_in"));
        wait(1.2, () -> { if (mc.player.getVehicle() != mine() || !mine().left(mc.player)) LOG.error("SHOTS FAILED did not sit in {}", k); });
        look(n + "ahead", 0, 6);
        look(n + "in_wheel", 0, 28);
        look(n + "in_right", -55, 15);
        look(n + "in_left", 70, 10);
        look(n + "in_back", -112, 8);
        look(n + "in_back2", 110, 8);
        look(n + "in_up", 0, -35);
        look(n + "straight", 0, 6);
        for (int i = 1; i <= 5; i++) {
            int q = i % 5;
            step("F5", () -> KeyMapping.click(mc.options.keyTogglePerspective.getKey()));
            wait(1.0, () -> { if (q != 0) shot(n + "cam" + q); });
        }
        step("radio", () -> KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(82, 0)));
        wait(1.0, () -> { if (state() == null || !state().on()) ui(35, 160); });
        until("song", () -> deckKind() >= 1, 25, () -> {});
        wait(1.0, () -> shot(n + "radio"));
        step("real mouse", () -> xdo("mousemove", "--window", "WIN", "542", "597"));
        wait(0.5, () -> xdo("click", "1"));
        wait(0.6, () -> { shot(n + "radio2"); try { Field t = cls("RadioView").getDeclaredField("tab"); t.setAccessible(true); LOG.info("SHOTS {} mouse click opened tab {}", k, t.getInt(null)); if (t.getInt(null) != 1) LOG.error("SHOTS FAILED the mouse misses the buttons of {}", k); } catch (ReflectiveOperationException e) { LOG.error("SHOTS FAILED", e); } });
        step("close", () -> mc.screen.keyPressed(256, 0, 0));
        look("away", -34, 20);
        step("next", () -> KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(262, 0)));
        wait(0.35, () -> shot(n + "hand"));
        look(n + "go", 0, 6);
        step("gas", () -> mc.options.keyUp.setDown(true));
        for (int i = 0; i < 4; i++) wait(1, () -> log(k.id + " gas"));
        step("left", () -> { shot(n + "drive"); mc.options.keyLeft.setDown(true); });
        wait(0.4, () -> { shot(n + "turn"); log(k.id + " left"); mc.options.keyLeft.setDown(false); mc.options.keyUp.setDown(false); mc.options.keyDown.setDown(true); });
        wait(1.6, () -> { mc.options.keyDown.setDown(false); log(k.id + " braked"); });
        put(k.id + " to the steps", 7.5, 0, 48, 0);
        step("gas", () -> { view(1); mc.options.keyUp.setDown(true); });
        for (int i = 0; i < 5; i++) wait(0.7, () -> { log(k.id + " steps"); shot(n + "steps"); });
        step("stop", () -> { mc.options.keyUp.setDown(false); if (mine().getZ() - s.o.getZ() < 70) LOG.error("SHOTS FAILED {} did not climb the steps", k); });
        server("wall", (lv, p) -> s.fill(-12, 0, 120, 12, 4, 121, Blocks.BRICKS));
        put(k.id + " to the wall", -5, 0, 105, 0);
        step("gas", () -> { view(1); mc.options.keyUp.setDown(true); });
        wait(2.6, () -> { mc.options.keyUp.setDown(false); shot(n + "wall"); double z = mine().getZ() - s.o.getZ(); LOG.info("SHOTS {} at the wall {}, nose {}", k, z, z + l); if (z + l > 120.12) LOG.error("SHOTS FAILED {} nose in the wall", k); });
        server("no wall", (lv, p) -> s.fill(-12, 0, 120, 12, 4, 121, Blocks.AIR));
        server("side", (lv, p) -> { p.stopRiding(); });
        wait(0.6, () -> { Vec3 q = CarSolid.local(mine(), mc.player.position()); LOG.info("SHOTS {} out {}", k, q); if (Math.abs(q.x) < w && Math.abs(q.z) < l) LOG.error("SHOTS FAILED got out inside {}", k); });
        for (double z : new double[]{l * 0.6, 0, -l * 0.7}) {
            server("push", (lv, p) -> { p.setGameMode(GameType.SURVIVAL); at(p, w + 1.6, 0, z, 0, 1, z); });
            wait(0.4, () -> mc.options.keyUp.setDown(true));
            wait(1.2, () -> { mc.options.keyUp.setDown(false); Vec3 q = CarSolid.local(mine(), mc.player.position()); LOG.info("SHOTS {} pushed: {}", k, q); if (Math.abs(q.x) < w + 0.2) LOG.error("SHOTS FAILED walked into {}", k); });
        }
        server("passenger", (lv, p) -> { p.setGameMode(GameType.CREATIVE); at(p, -w - 1.6, 0, 0, -w + 0.2, 0.9, 0); });
        wait(0.8, () -> KeyMapping.click(mc.options.keyUse.getKey()));
        wait(1.2, () -> { view(0); if (mc.player.getVehicle() != mine() || mine().left(mc.player)) LOG.error("SHOTS FAILED right seat of {}", k); });
        look(n + "passenger", 0, 6);
        look(n + "passenger2", 60, 14);
        step("from outside", () -> view(1));
        wait(0.8, () -> shot(n + "sitting"));
        step("inside", () -> view(0));
        server("out", (lv, p) -> { p.stopRiding(); p.setGameMode(GameType.CREATIVE); });
        wait(0.5, () -> { Vec3 q = CarSolid.local(mine(), mc.player.position()); LOG.info("SHOTS {} right seat out {}", k, q); if (q.x > 0) LOG.error("SHOTS FAILED right passenger got out on the left of {}", k); });
        if (k.rear == null) return;
        for (int side : new int[]{1, -1}) {
            server("back seat", (lv, p) -> { p.stopRiding(); at(p, side * (w + 1.6), 0, k.rear.middle(), side * (w - 0.2), 0.9, k.rear.middle()); });
            wait(0.8, () -> KeyMapping.click(mc.options.keyUse.getKey()));
            wait(0.25, () -> shot(n + "rear_in"));
            wait(1.2, () -> { LOG.info("SHOTS {} back seat {}", k, mc.player.getVehicle() == null ? -1 : mine().place(mc.player)); if (mc.player.getVehicle() != mine() || mine().place(mc.player) != (side > 0 ? 2 : 3)) LOG.error("SHOTS FAILED back seat of {}", k); });
            look(n + "rear_ahead", 0, 6);
            look(n + "rear_down", side * -20, 35);
            look(n + "rear_side", side * 70, 5);
            look(n + "rear_back", side * -110, 5);
            step("from outside", () -> { view(1); orbit(side > 0 ? 75 : -100, 0); });
            wait(0.5, () -> { orbit(side > 0 ? 75 : -100, 0); });
            wait(0.4, () -> shot(n + "rear_sitting"));
            step("inside", () -> view(0));
        }
        server("out", (lv, p) -> p.stopRiding());
        wait(0.6, () -> { Vec3 q = CarSolid.local(mine(), mc.player.position()); LOG.info("SHOTS {} out of the back {}", k, q); if (q.x > 0 || Math.abs(q.x) < w) LOG.error("SHOTS FAILED got out of the wrong side of {}", k); });
    }

    private void end() {
        step("end", () -> LOG.info("SHOTS finished, {} pictures, {} failures", shots, fails));
        wait(0.5, mc::stop);
    }

    // ---------------------------------------------------------------- двое на сервере
    private void net() {
        boolean murzik = mc.getUser().getName().equals("Murzik");
        until("in", () -> mc.level != null && mc.player != null && mc.screen == null, 400, () -> {});
        until("car", () -> any() != null && mc.level.players().size() == 2, 300, () -> {});
        wait(4, () -> { mc.options.hideGui = false; LOG.info("SHOTS {} sees the car", mc.getUser().getName()); });
        Runnable sit = () -> mc.player.connection.send(net.minecraft.network.protocol.game.ServerboundInteractPacket.createInteractionPacket(any(), false, InteractionHand.MAIN_HAND));
        if (murzik) {
            step("sit", sit);
            until("riding", () -> mc.player.getVehicle() != null, 20, () -> LOG.info("SHOTS Murzik sits"));
            wait(3, () -> key(Net.POWER, 1, ""));
            until("song", () -> deckKind() == 2, 40, () -> deck("Murzik song"));
            until("Barsik in", () -> any().getPassengers().size() == 2, 90, () -> LOG.info("SHOTS Barsik got in, driver {}", any().driver()));
            wait(1.5, () -> { mc.player.setYRot(mc.player.getYRot() + 75); shot("murzik_sees_barsik"); });
            for (int i = 0; i < 14; i++) wait(0.4, () -> key(Net.TOUCH, 6, ""));
            wait(6, () -> mc.options.keyUp.setDown(true));
            wait(3, () -> { log("Murzik"); mc.options.keyUp.setDown(false); mc.options.keyDown.setDown(true); });
            wait(1.5, () -> { mc.options.keyDown.setDown(false); log("Murzik"); });
            step("next", () -> key(Net.NEXT, 0, ""));
            wait(10, () -> deck("Murzik second song"));
            wait(16, () -> {});
            until("motorcycle", () -> any() != null && any().kind() == com.citygarage.Kind.MOTORCYCLE, 200, () -> {});
            wait(2, sit);
            until("on the motorcycle", () -> mc.player.getVehicle() != null, 20, () -> LOG.info("SHOTS Murzik on the motorcycle"));
            until("two", () -> any().getPassengers().size() == 2, 60, () -> view(1));
            wait(1.5, () -> { orbit(100, 0); });
            wait(0.3, () -> shot("motorcycle_two"));
            step("back", () -> orbit(-40, 6));
            wait(0.3, () -> shot("motorcycle_two"));
            step("gas", () -> mc.options.keyUp.setDown(true));
            wait(1.2, () -> mc.options.keyLeft.setDown(true));
            wait(0.6, () -> { log("Murzik motorcycle"); shot("motorcycle_lean"); mc.options.keyLeft.setDown(false); mc.options.keyUp.setDown(false); mc.options.keyDown.setDown(true); });
            wait(1.2, () -> mc.options.keyDown.setDown(false));
            until("pump", () -> any() != null && any().kind() == com.citygarage.Kind.BUMBLEBEE && any().litres() < 20, 200, () -> {});
            wait(2, sit);
            until("at the pump", () -> mc.player.getVehicle() != null, 20, () -> {});
            wait(1.5, () -> shot("pump_offer"));
            press(71);
            until("film", this::film, 8, () -> {});
            for (int i = 0; i < 8; i++) wait(2.0, () -> { if (film()) shot("pump_film"); });
            until("over", () -> !film(), 40, () -> LOG.info("SHOTS Murzik filled up: {}", any().litres()));
            wait(1.5, () -> { if (any().litres() < 49.5 || any().flag(CarEntity.FUELING)) LOG.error("SHOTS FAILED petrol on the server {}", any().litres()); });
            wait(12, () -> {});
        } else {
            until("driver", () -> any().driver() != null, 60, () -> {});
            wait(1.5, () -> shot("driver"));
            until("song", () -> deckKind() == 2, 80, () -> deck("Barsik song starts"));
            until("sound", () -> sounding(), 30, () -> deck("Barsik HEARS the song he does not have"));
            wait(4, () -> deck("Barsik song"));
            step("sit", sit);
            until("riding", () -> mc.player.getVehicle() != null, 20, () -> LOG.info("SHOTS Barsik sits, left {}", any().left(mc.player)));
            wait(1.5, () -> { mc.player.setYRot(mc.player.getYRot() - 70); });
            wait(0.5, () -> { shot("barsik_sees_murzik"); deck("Barsik inside"); });
            wait(1.5, () -> shot("barsik_sees_hand"));
            step("own hand", () -> { look0(30, 20); key(Net.NEXT, 0, ""); dash("touch", mine(), 7); });
            wait(0.4, () -> shot("barsik_hand"));
            for (int i = 0; i < 24; i++) wait(0.5, () -> log("Barsik rides"));
            wait(6, () -> deck("Barsik second song"));
            step("radio", () -> KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(82, 0)));
            wait(1, () -> key(Net.STATION, 0, ""));                         // папка Барсика пустая: играют мелодии мода
            wait(5, () -> { shot("empty_folder"); deck("Barsik, empty folder"); if (!sounding() || deckKind() != 1) LOG.error("SHOTS FAILED silence with an empty folder"); mc.setScreen(null); });
            wait(0.5, () -> {});
            step("out", () -> mc.options.keyShift.setDown(true));
            wait(0.6, () -> { mc.options.keyShift.setDown(false); LOG.info("SHOTS Barsik out {} driver still {}", mc.player.getVehicle(), any().driver()); shot("barsik_out"); });
            until("motorcycle", () -> any() != null && any().kind() == com.citygarage.Kind.MOTORCYCLE, 200, () -> {});
            until("driver", () -> any().driver() != null, 60, () -> {});
            wait(1.5, () -> shot("motorcycle_driver"));
            wait(1, sit);
            until("behind", () -> mc.player.getVehicle() != null, 20, () -> { LOG.info("SHOTS Barsik behind, left {} driver {}", any().left(mc.player), any().driver()); if (any().left(mc.player)) LOG.error("SHOTS FAILED Barsik took the front seat"); });
            wait(1, () -> shot("motorcycle_behind"));
            for (int i = 0; i < 12; i++) { int q = i; wait(0.5, () -> { log("Barsik on the motorcycle lean " + any().lean); if (q == 6) shot("motorcycle_behind"); }); }
            step("out", () -> mc.options.keyShift.setDown(true));
            wait(0.8, () -> { mc.options.keyShift.setDown(false); shot("motorcycle_out"); if (mc.player.getVehicle() != null || any().driver() == null) LOG.error("SHOTS FAILED getting off the motorcycle"); });
            until("pump", () -> any() != null && any().kind() == com.citygarage.Kind.BUMBLEBEE && any().litres() < 20, 200, () -> {});
            until("held", () -> any().flag(CarEntity.FUELING), 60, () -> { if (film()) LOG.error("SHOTS FAILED Barsik got the camera"); });
            for (int i = 0; i < 18; i++) wait(1.0, () -> { if (any().flag(CarEntity.FUELING)) shot("pump_watch"); });
            until("free", () -> !any().flag(CarEntity.FUELING), 40, () -> {});
            wait(2, () -> { LOG.info("SHOTS Barsik saw it, litres {}", any().litres()); shot("pump_after"); });
        }
        end();
    }

    // ---------------------------------------------------------------- помощники
    private CarEntity any() {
        if (mc.level == null) return null;
        for (var e : mc.level.entitiesForRendering()) if (e instanceof CarEntity c) return c;
        return null;
    }

    private Class<?> cls(String n) { try { return Class.forName("com.citygarage.client." + n); } catch (Exception e) { throw new IllegalStateException(e); } }
    private void dash(String name, CarEntity c, int d) { try { Method m = cls("Dash").getDeclaredMethod(name, CarEntity.class, int.class); m.setAccessible(true); m.invoke(null, c, d); } catch (Exception e) { throw new IllegalStateException(e); } }
    private void view(int k) { if (mine() != null) try { Method m = cls("Cam").getDeclaredMethod("set", int.class, CarEntity.class); m.setAccessible(true); m.invoke(null, k, mine()); } catch (Exception e) { throw new IllegalStateException(e); } }
    private int camMode() { try { Field f = cls("Cam").getDeclaredField("mode"); f.setAccessible(true); return f.getInt(null); } catch (Exception e) { throw new IllegalStateException(e); } }
    private Net.RadioState state() { return (Net.RadioState) f(deckOf(), "state"); }
    private void look0(float yaw, float pitch) { mc.player.setYRot(mine().getYRot() - yaw); mc.player.setXRot(pitch); mc.player.yRotO = mc.player.getYRot(); mc.player.xRotO = pitch; }

    /** Настоящие клавиши: через X-сервер, как с клавиатуры. */
    private void xdo(String... a) {
        try {
            var l = new java.util.ArrayList<String>(List.of("xdotool"));
            String win = new String(new ProcessBuilder("xdotool", "search", "--name", "Minecraft").start().getInputStream().readAllBytes()).strip().split("\\s+")[0];
            for (String q : a) l.add(q.equals("WIN") ? win : q);
            new ProcessBuilder("xdotool", "windowfocus", win).start().waitFor();
            LOG.info("SHOTS keys {} to {}: {}", l, win, new ProcessBuilder(l).start().waitFor());
        } catch (Exception e) { LOG.error("SHOTS FAILED keys", e); }
    }

    /** Нажать в точку магнитолы. */
    private void ui(int x, int y) {
        try {
            Method m = mc.screen.getClass().getDeclaredMethod("press", float.class, float.class);
            m.setAccessible(true);
            Object ok = m.invoke(mc.screen, x, y);
            if (!Boolean.TRUE.equals(ok)) LOG.error("SHOTS FAILED nothing to press at {} {}", x, y);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Наша машина на клиенте. */
    private CarEntity mine() { return car != null && mc.level.getEntity(car.getId()) instanceof CarEntity c ? c : any(); }

    private void key(int what, int arg, String v) { PacketDistributor.sendToServer(new Net.Key(mine().getId(), what, arg, v)); }

    private Object deckOf() {
        try {
            Method m = Class.forName("com.citygarage.client.Deck").getDeclaredMethod("of", CarEntity.class);
            m.setAccessible(true);
            return mine() == null ? null : m.invoke(null, mine());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Object f(Object o, String n) {
        try {
            Field f = o.getClass().getDeclaredField(n);
            f.setAccessible(true);
            return f.get(o);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void noise(String what, float from, float to) {
        try {
            Method d = cls("Deck").getDeclaredMethod("of", CarEntity.class), m = cls("Deck").getDeclaredMethod("noise", CarEntity.class);
            d.setAccessible(true);
            m.setAccessible(true);
            float n = (float) m.invoke(d.invoke(null, mine()), mine());
            LOG.info("SHOTS noise {} {}", what, n);
            if (n < from || n > to) LOG.error("SHOTS FAILED noise {} {}", what, n);
        } catch (ReflectiveOperationException e) { LOG.error("SHOTS FAILED", e); }
    }

    /** Двенадцать часов эфира каждой волны подряд: что звучит, не повторяется ли, сколько болтовни. */
    private static void broadcast(ServerLevel lv) throws Exception {
        Class<?> a = com.citygarage.radio.Air.class;
        Field clock = a.getDeclaredField("clock");
        Method of = a.getDeclaredMethod("of", String.class), now = a.getDeclaredMethod("now", net.minecraft.server.MinecraftServer.class);
        for (var o : new java.lang.reflect.AccessibleObject[]{clock, of, now}) o.setAccessible(true);
        long was = clock.getLong(null);
        for (String w : com.citygarage.radio.Air.STATIONS) {
            com.citygarage.radio.Air.clear();
            String last = "", song = "";
            java.util.Map<String, Integer> kinds = new java.util.TreeMap<>();
            java.util.Set<String> heard = new java.util.HashSet<>();
            long talk = 0, all = 0;
            int row = 0, most = 0;
            for (int i = 0; i < 600; i++) {
                Net.Item n = (Net.Item) now.invoke(of.invoke(null, w), lv.getServer());
                var c = com.citygarage.radio.Clips.ALL.get(n.key());
                if (c == null || !c.on(w.charAt(3)) || n.key().equals(last)) LOG.error("SHOTS FAILED broadcast {} {} after {}", w, n.key(), last);
                last = n.key();
                heard.add(last);
                kinds.merge(c.kind(), 1, Integer::sum);
                all += n.ms();
                if (c.music()) { row = 0; if (last.equals(song)) LOG.error("SHOTS FAILED {} plays {} again right away", w, last); song = last; } else { talk += n.ms(); most = Math.max(most, ++row); }
                clock.setLong(null, clock.getLong(null) + n.ms() + 121);
            }
            LOG.info("SHOTS broadcast {} {} different {} talk {}% at most {} in a row", w, kinds, heard.size(), talk * 100 / all, most);
            if (most > 2 || talk * 100 / all > 30) LOG.error("SHOTS FAILED too much talk on {}", w);
        }
        clock.setLong(null, was);
        com.citygarage.radio.Air.clear();
    }

    private int deckKind() {
        Object d = deckOf();
        return d == null || f(d, "state") == null ? -1 : ((Net.RadioState) f(d, "state")).now().kind();
    }

    private boolean sounding() {
        Object d = deckOf();
        return d != null && f(d, "sound") != null && mc.getSoundManager().isActive((net.minecraft.client.resources.sounds.SoundInstance) f(d, "sound"));
    }

    private void deck(String name) {
        Object d = deckOf();
        Net.RadioState st = d == null ? null : (Net.RadioState) f(d, "state");
        if (st == null) {
            LOG.error("SHOTS FAILED {}: no radio", name);
            return;
        }
        LOG.info("SHOTS radio {}: on {} now {} '{}' at {} of {}, next '{}', sound {} heard {}, dj {} empty {}", name, st.on(), st.now().key(), st.now().title(), ((Double) f(d, "at")).intValue(), st.now().ms(), st.next().title(), f(d, "sound") != null, sounding(), st.dj(), st.empty());
    }

    private void log(String name) {
        CarEntity c = mine();
        LOG.info(String.format("SHOTS %s: at %.2f %.2f %.2f yaw %.1f pitch %.1f roll %.1f speed %.3f slip %.3f steer %.1f fall %.2f", name, c.getX() - (s == null ? 0 : s.o.getX()), c.getY() - (s == null ? 0 : s.o.getY()), c.getZ() - (s == null ? 0 : s.o.getZ()), c.getYRot(), c.getXRot(), c.roll, c.speed(), c.slip, c.steer, c.fall));
    }

    private void at(ServerPlayer p, double x, double y, double z, double tx, double ty, double tz) {
        Vec3 a = CarSolid.world(car, x, y, z), d = CarSolid.world(car, tx, ty, tz).subtract(a.add(0, 1.62, 0));
        p.teleportTo(p.serverLevel(), a.x, a.y, a.z, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
    }

    /** Камера в точке у машины (в осях машины), смотрит в другую точку. */
    private void cam(String name, double x, double y, double z, double tx, double ty, double tz, double sec) {
        server("cam " + name, (lv, p) -> { if (!p.getAbilities().flying) { p.getAbilities().flying = true; p.onUpdateAbilities(); } at(p, x, y - 1.62, z, tx, ty, tz); });
        wait(sec, () -> shot(name));
    }

    private void aim(String name, double x, double y, double z, double tx, double ty, double tz) {
        server("aim " + name, (lv, p) -> { p.getAbilities().flying = false; p.onUpdateAbilities(); at(p, x, y, z, tx, ty, tz); });
        wait(0.6, () -> LOG.info("SHOTS crosshair on {} for {}", mc.hitResult == null ? null : mc.hitResult.getType(), name));
    }

    private void use() { step("use", () -> KeyMapping.click(mc.options.keyUse.getKey())); }

    private void look(String name, float yaw, float pitch) {
        step("look", () -> { mc.player.setYRot(mine().getYRot() + yaw * -1); mc.player.setXRot(pitch); mc.player.yRotO = mc.player.getYRot(); mc.player.xRotO = pitch; });
        wait(0.4, () -> shot(name));
    }

    /** Новая машина в другом месте, игрок уже за рулём. */
    private void put(String name, double x, double y, double z, float yaw) {
        server("away " + name, (lv, p) -> {
            p.stopRiding();
            if (car != null) car.discard();
            p.teleportTo(lv, s.o.getX() + x + 3, s.o.getY() + y, s.o.getZ() + z, yaw, 5);
        });
        wait(2.5, () -> {});
        server(name, (lv, p) -> { car = s.car(now, x, y, z, yaw); p.startRiding(car, true); });
        wait(1.5, () -> { mc.player.setYRot(yaw); log(name); });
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

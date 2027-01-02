package com.cityvehicles.shots;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.client.RideCam;
import com.cityvehicles.entity.BusEntity;
import com.cityvehicles.money.Money;
import com.cityvehicles.net.Net;
import com.cityvehicles.ride.Rides;
import com.cityvehicles.world.Kiosks;
import com.cityvehicles.world.Network;
import com.cityvehicles.world.Paths;
import com.cityvehicles.world.Recorder;
import com.cityvehicles.world.Track;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/** Проверка в настоящей игре: строит улицу, записывает маршруты, покупает билеты, ездит, пропускает поездку и мерит скорость. */
@Mod(value = "city_vehicles_shots", dist = Dist.CLIENT)
public class ShotsMod {
    private static final Logger LOG = LogUtils.getLogger();
    private record Step(String name, BooleanSupplier when, double max, Runnable run) {}
    private interface OnServer { void run(ServerLevel lv, ServerPlayer p); }

    private final Minecraft mc = Minecraft.getInstance();
    private final Deque<Step> steps = new ArrayDeque<>();
    private long stepAt = System.nanoTime(), cpu0, cpuSum;
    private int shots, frames, fails;
    private boolean measure, failed;
    private Scene s;
    private List<Vec3> walk = new ArrayList<>();

    public ShotsMod(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> cpu0 = cpu());
        NeoForge.EVENT_BUS.addListener(this::frame);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (walk.isEmpty()) return;
            Vec3 v = walk.remove(0), w = walk.isEmpty() ? v : walk.get(0);
            ServerPlayer p = e.getServer().getPlayerList().getPlayers().get(0);
            p.teleportTo(p.serverLevel(), v.x, v.y, v.z, (float) Math.toDegrees(Math.atan2(-(w.x - v.x), w.z - v.z)), 12);
        });
        if (Boolean.getBoolean("shots.net")) net();
        else if ("taxi".equals(System.getenv("SHOTS_SCRIPT"))) taxi();
        else if ("metro".equals(System.getenv("SHOTS_SCRIPT"))) metro();
        else if (String.valueOf(System.getenv("SHOTS_SCRIPT")).startsWith("gates")) gates();
        else script();
    }

    private void script() {
        world();
        script2();
    }

    private void world() {
        until("title", () -> mc.screen instanceof TitleScreen && mc.getOverlay() == null, 300, () -> mc.createWorldOpenFlows().createFreshLevel("shots", new LevelSettings("shots", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(7, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen));
        until("world", () -> mc.level != null && mc.player != null && mc.screen == null && mc.getSingleplayerServer() != null, 300, () -> {});
        server("build", (lv, p) -> {
            lv.setDayTime(5000);
            lv.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lv.getServer());
            lv.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lv.getServer());
            s = new Scene(lv, p.blockPosition(), 460);
            s.build();
            int own = 0;
            for (var r : lv.getRecipeManager().getRecipes()) if (r.id().getNamespace().equals("city_vehicles")) own++;
            LOG.info("SHOTS recipes {} of 7, stops {}, cash {}", own, s.net().stops().size(), Money.cash());
        });
    }

    private void script2() {
        step("hud", () -> mc.options.hideGui = true);
        view("kiosk", -4.2, 11.6, 0, 14, 5);
        view("kiosk_side", -6.2, 12.0, -48, 14, 1);
        view("sign", 1.4, 10.4, 24, -12, 1);
        view("sign_far", -8, 5, -40, 0, 1);
        step("hud", () -> mc.options.hideGui = false);
        // экраны без маршрутов
        view("at_kiosk0", -3.5, 11.2, 0, 8, 1.2);
        server("no routes", (lv, p) -> Kiosks.open(p, s.kiosk));
        wait(1.2, () -> { shot("gui_noroute"); mc.setScreen(null); });
        server("stop gui", (lv, p) -> { p.teleportTo(lv, s.a.getX() + 1.5, s.a.getY(), s.a.getZ() + 0.5, 90, 0); Net.openStop(p, s.sign(s.a)); });
        wait(1.2, () -> {
            shot("gui_stop");
            for (char c : " у моря".toCharArray()) mc.screen.charTyped(c, 0);
        });
        wait(0.4, () -> { shot("gui_stop_typed"); mc.screen.onClose(); });
        wait(1, () -> LOG.info("SHOTS name saved: {}", s.net().stop(s.id(s.a)).name));
        server("names", (lv, p) -> {
            s.name(s.a, "Дом", 0);
            s.name(s.b, "Аркады", 2);
            s.name(s.c, "Кафе у старого маяка", 4);
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CityVehicles.ROUTE_SHEET.get()));
        });
        // запись дороги, как это делает игрок
        record("ab", () -> s.a, () -> s.b, () -> s.walkAB(0.9), 30);
        record("bc", () -> s.b, () -> s.c, () -> s.walkBC(1.6), 60);
        server("routes", (lv, p) -> {
            for (Network.Route r : s.net().routes()) LOG.info("SHOTS route {} -> {} length {} points {} first {} last {}", r.a, r.b, (int) r.length, r.pts.size(), r.pts.get(0), r.pts.get(r.pts.size() - 1));
            LOG.info("SHOTS reach {}", s.net().reach(s.id(s.a)).keySet());
        });
        view("roads", 6, 14.4, -120, 24, 2);
        view("roads_turn", 74, 14, -80, 28, 2);
        server("stop gui 2", (lv, p) -> { p.teleportTo(lv, s.b.getX() + 1.5, s.b.getY(), s.b.getZ() + 0.5, 90, 0); Net.openStop(p, s.sign(s.b)); });
        wait(1.2, () -> { shot("gui_stop_routes"); mc.setScreen(null); });
        // покупка: творческий, наличные, карта
        view("at_kiosk", -3.5, 11.2, 0, 8, 1.5);
        server("open", (lv, p) -> Kiosks.open(p, s.kiosk));
        wait(1.2, () -> shot("gui_kiosk"));
        step("second", () -> ui(60, 88 + 24 + 8));
        wait(0.6, () -> { shot("gui_kiosk_far"); mc.setScreen(null); });
        server("money", (lv, p) -> {
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.getInventory().add(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("city_coins", "bill_5")), 3));
            Kiosks.open(p, s.kiosk);
        });
        wait(1.2, () -> shot("gui_kiosk_cash"));
        step("plus", () -> ui(54, 173));
        step("pay", () -> ui(140, 194));
        wait(0.6, () -> shot("gui_bought"));
        wait(1.6, () -> shot("gui_bought2"));
        step("close", () -> mc.setScreen(null));
        wait(0.1, () -> shot("print"));
        server("bag", (lv, p) -> LOG.info("SHOTS after cash: wallet {} (was 1500), tickets {}", Money.wallet(p), tickets(p)));
        // короткая поездка целиком
        step("cam", () -> mc.player.moveTo(s.a.getX() + 3.5, s.a.getY(), s.a.getZ() + 1.5, 60, 4));
        server("cam", (lv, p) -> p.teleportTo(lv, s.a.getX() + 4.5, s.a.getY(), s.a.getZ() + 1.5, 80, 4));
        for (int i = 0; i < 3; i++) wait(1.6, () -> { shot("coming"); LOG.info("SHOTS coming {}", Rides.debug()); });
        ride("short", 70, () -> s.b);
        server("bag", (lv, p) -> LOG.info("SHOTS tickets left {}", tickets(p)));
        // длинная — с переносами, вид с места посередине
        server("call", (lv, p) -> {
            p.setGameMode(GameType.CREATIVE);
            p.teleportTo(lv, s.a.getX() + 5.5, s.a.getY(), s.a.getZ() + 1.5, 100, 6);
            Kiosks.buy(p, s.kiosk, s.id(s.c), 1, 0);
            LOG.info("SHOTS bought too far from the kiosk: tickets {} (one of them is new only if it is near)", tickets(p));
        });
        server("give", (lv, p) -> give(p, s.a, s.c));
        ride("long", 110, () -> s.c);
        // пропуск
        server("skip call", (lv, p) -> {
            p.teleportTo(lv, s.c.getX() + 1.5, s.c.getY(), s.c.getZ() + 0.5, 0, 0);
            give(p, s.c, s.a);
        });
        board("skip");
        until("skip drive", RideCam::active, 60, () -> {});
        wait(2.5, () -> { shot("skip_before"); net.neoforged.neoforge.network.PacketDistributor.sendToServer(new Net.Key(Net.KEY_SKIP, 0)); });
        until("skip end", () -> !RideCam.active(), 60, () -> {});
        wait(3, () -> { shot("skip_after"); where("skip", s.a); });
        // выход из автобуса до отправления возвращает билет
        server("back call", (lv, p) -> {
            p.getInventory().clearContent();
            p.teleportTo(lv, s.a.getX() + 1.5, s.a.getY(), s.a.getZ() + 0.5, 180, 0);
            give(p, s.a, s.b);
        });
        board("back");
        server("off", (lv, p) -> p.stopRiding());
        wait(1, () -> LOG.info("SHOTS got off: tickets {} (expect 1), riding {}", tickets(srv()), mc.player.isPassenger()));
        wait(0.5, () -> { shot("got_off"); spot("stood up in the aisle", true); });
        // пешком: выйти, войти через дверь, пройти в конец, выбрать кресло
        server("outside", (lv, p) -> { BusEntity b = bus(lv); p.setGameMode(GameType.SURVIVAL); at(p, b.pose(1).local(b.side() * 2.5, 0.1, 2.69), b.pose(1).local(0, 1, 2.69)); });
        wait(0.6, () -> { shot("walk_door"); spot("in front of the door", false); mc.options.keyUp.setDown(true); });
        wait(1.4, () -> { mc.options.keyUp.setDown(false); shot("walk_in"); spot("walked in", true); face(0, 1.6, -3); });
        wait(0.2, () -> mc.options.keyUp.setDown(true));
        wait(0.5, () -> mc.options.keyLeft.setDown(true));                   // боком в кресла не пройти
        wait(1.8, () -> { mc.options.keyUp.setDown(false); mc.options.keyLeft.setDown(false); shot("walk_aisle"); spot("walked down the aisle", true); });
        for (int seat : new int[]{5, 8, 2}) {
            step("look", () -> { var c = any().seatBox(seat).getCenter(); face(c.x, c.y, c.z); });
            wait(0.5, () -> { shot("choose"); LOG.info("SHOTS crosshair on {}", mc.hitResult.getType()); net.minecraft.client.KeyMapping.click(mc.options.keyUse.getKey()); });
            wait(0.7, () -> {
                int got = mc.player.getVehicle() instanceof BusEntity b ? b.seatOf(mc.player) : -1;
                LOG.info("SHOTS wanted seat {} got {}", seat, got);
                if (got < 0) LOG.error("SHOTS FAILED did not sit");
                shot("chosen");
            });
            server("stand", (lv, p) -> { p.stopRiding(); if (bus(lv).isBoarding()) p.moveTo(p.getX(), p.getY(), p.getZ()); });
            wait(0.6, () -> spot("stood up", true));
        }
        step("to the door", () -> face(0, 1.6, 2.6));
        wait(0.2, () -> mc.options.keyUp.setDown(true));
        wait(2.2, () -> face(anyBus().side() * 3, 1.6, 2.69));
        wait(1.6, () -> { mc.options.keyUp.setDown(false); shot("walk_out"); spot("walked out", false); });
        // зеркальный автобус: дверь с другой стороны; потом двери закрываются, а игрок ещё внутри
        server("mirror", (lv, p) -> { BusEntity b = bus(lv); b.mirror(true); at(p, b.pose(1).local(b.side() * 2.5, 0.1, 2.69), b.pose(1).local(0, 1, 2.69)); });
        wait(0.6, () -> mc.options.keyUp.setDown(true));
        wait(1.4, () -> { mc.options.keyUp.setDown(false); shot("mirror_in"); spot("walked in, mirrored", true); });
        server("shut", (lv, p) -> { bus(lv).doors(false); bus(lv).boarding(false); });
        wait(1.0, () -> { shot("shut"); spot("doors closed", false); });
        server("open again", (lv, p) -> { BusEntity b = bus(lv); b.mirror(false); b.doors(true); b.boarding(true); });
        // автобус вблизи и изнутри: ищем дырки в модели
        step("hud", () -> mc.options.hideGui = true);
        close("in_back", -0.55, 1.75, 0.9, 0.9, 2.2, -2.5);
        close("in_cab", 0.1, 2.0, 1.9, 1.0, 1.35, 3.4);
        close("in_corner", -0.3, 2.3, 2.4, 1.2, 0.9, 3.5);
        close("driver", -0.7, 1.9, 1.7, 0.75, 1.55, 2.5);
        close("driver_front", 0.3, 2.1, 5.4, 0.5, 1.6, 2.3);
        close("crew", 0.0, 2.2, 1.0, 0.0, 1.4, -2.6);
        close("crew_side", -4.4, 2.3, -0.6, 0.0, 1.7, -1.0);
        close("rails_out", 2.9, 2.0, -2.6, -0.3, 2.1, -0.6);
        close("rails_front", 0.0, 2.2, -1.0, 0.1, 2.5, 2.4);
        close("poles", 0.0, 2.3, -2.3, 0.1, 1.2, 1.0);
        close("in_corner_up", 0.3, 1.7, 2.3, 1.2, 2.4, 3.4);
        close("in_step", -0.2, 2.1, 2.2, -1.1, 0.5, 3.2);
        close("in_floor", -0.1, 2.1, 0.2, 0.0, 0.5, -2.2);
        close("door", -3.0, 1.9, 3.6, -1.2, 1.0, 2.4);
        close("wheel", -2.6, 1.1, 2.6, -1.3, 0.5, 1.5);
        close("wheel_back", -2.5, 1.2, -1.2, -1.3, 0.5, -2.06);
        close("front", 0.4, 2.2, 6.3, 0, 1.6, 2);
        close("under", 2.8, 0.35, 0.2, -1.0, 0.5, -0.6);
        close("top", 3.0, 5.0, -4.6, 0, 2.2, 0);
        close("roof_edge", -2.1, 2.45, 4.4, -1.1, 2.75, 3.1);
        close("mirror", -2.3, 3.1, 4.4, -1.4, 2.3, 3.3);
        close("under_seat", -0.6, 1.6, 1.5, 0.8, 0.7, 0.4);
        close("driver_legs", -0.6, 1.5, 3.2, 0.75, 1.1, 2.4);
        step("hud", () -> mc.options.hideGui = false);
        // насквозь не пройти, на крыше можно стоять
        for (double z : new double[]{2.0, 0.0, -2.8}) {
            server("push", (lv, p) -> { p.setGameMode(GameType.SURVIVAL); at(p, bus(lv).pose(1).local(-2.6, 0, z), bus(lv).pose(1).local(0, 1, z - 0.8)); });
            wait(0.5, () -> mc.options.keyUp.setDown(true));
            wait(1.6, () -> mc.options.keyUp.setDown(false));
            server("pushed", (lv, p) -> solid(lv, p, "walked into the side"));
        }
        server("jump", (lv, p) -> at(p, bus(lv).pose(1).local(0.2, 5, -0.5), bus(lv).pose(1).local(0, 1, 4)));
        wait(1.8, () -> shot("roof"));
        server("roof", (lv, p) -> {
            double h = p.getY() - bus(lv).getY();
            LOG.info("SHOTS on the roof {} (expect 3.02), ground {}", String.format("%.2f", h), p.onGround());
            if (Math.abs(h - 3.02) > 0.05) LOG.error("SHOTS FAILED roof");
            p.setGameMode(GameType.CREATIVE);
        });
        // ночь
        server("night", (lv, p) -> {
            lv.setDayTime(18000);
            p.getInventory().clearContent();
            p.teleportTo(lv, s.a.getX() + 10.5, s.a.getY(), s.a.getZ() + 0.8, 112, 0);
        });
        wait(2, () -> shot("night"));
        server("night door", (lv, p) -> p.teleportTo(lv, s.a.getX() + 1.5, s.a.getY(), s.a.getZ() + 3.5, 160, -4));
        wait(1.5, () -> shot("night_door"));
        server("night kiosk", (lv, p) -> { bus(lv).tickCount = 0; p.teleportTo(lv, s.kiosk.getX() + 0.5, s.kiosk.getY(), s.kiosk.getZ() - 1.6, 0, 6); });
        wait(1.5, () -> shot("night_kiosk"));
        close("night_in", 0, 2.1, -2.3, 0, 1.7, 2.6);
        close("night_back", 0, 2.2, 1.6, 0, 1.6, -2.6);
        close("night_out", 4.6, 2.6, -3.4, 0, 1.7, -0.6);
        server("day", (lv, p) -> lv.setDayTime(5000));
        // стоим на дороге: автобус сигналит, ждёт и отодвигает в сторону
        server("way call", (lv, p) -> {
            for (var e : lv.getAllEntities()) if (e instanceof BusEntity) e.discard();
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(lv, s.b.getX() + 1.5, s.b.getY(), s.b.getZ() + 0.5, 0, 0);
            give(p, s.b, s.c);
        });
        until("way bus", () -> any() != null, 60, () -> {});
        server("way stand", (lv, p) -> { BusEntity b = bus(lv); at(p, b.track().at(b.s() + 13), b.position()); });
        for (int i = 0; i < 9; i++) server("way", (lv, p) -> { if (bus(lv) != null) LOG.info("SHOTS in the way: {} speed {}", place(bus(lv), p), String.format("%.2f", bus(lv).speed())); });
        for (int i = 0; i < 7; i++) {
            wait(1.2, () -> shot("way"));
            server("way", (lv, p) -> { if (bus(lv) != null) solid(lv, p, "in the way, speed " + String.format("%.2f", bus(lv).speed())); });
        }
        // все четыре автобуса заняты: ждём в очереди, потом приезжает освободившийся цвет
        server("fleet", (lv, p) -> {
            p.setGameMode(GameType.CREATIVE);
            for (var e : lv.getAllEntities()) if (e instanceof BusEntity) e.discard();
            p.getInventory().clearContent();
            p.teleportTo(lv, s.b.getX() + 1.5, s.b.getY(), s.b.getZ() + 0.5, 0, 0);
        });
        wait(0.6, () -> LOG.info("SHOTS before the queue: '{}'", Rides.debug()));
        server("busy", (lv, p) -> {
            for (int i = 0; i < 4; i++) {
                double x = s.b.getX() - 14.5, z = s.b.getZ() + 6 + i * 9;
                BusEntity b = BusEntity.create(lv, new Track(List.of(new Vec3(x, s.o.getY(), z), new Vec3(x, s.o.getY(), z + 5))), 0, 0, i + 1, CityVehicles.FLEET[i], "Занят");
                b.stopAt(0);
                lv.addFreshEntity(b);
                Rides.ghost(b);
            }
            give(p, s.b, s.c);
        });
        wait(3, () -> { shot("queue"); LOG.info("SHOTS queue: {}", Rides.debug()); if (!Rides.debug().startsWith("QUEUED")) LOG.error("SHOTS FAILED five buses"); });
        server("free one", (lv, p) -> { for (BusEntity b : lv.getEntitiesOfClass(BusEntity.class, new AABB(s.b).inflate(90))) if (b.color() == CityVehicles.FLEET[2]) b.discard(); });
        wait(2, () -> {
            LOG.info("SHOTS after the queue: {}", Rides.debug());
            shot("queue_done");
            for (var e : mc.level.entitiesForRendering()) if (e instanceof BusEntity b && b.speed() > 0) { LOG.info("SHOTS new bus colour {} (expect {})", b.color(), CityVehicles.FLEET[2]); if (b.color() != CityVehicles.FLEET[2]) LOG.error("SHOTS FAILED colour"); }
        });
        items();
        bench();
        broken();
        step("done", () -> {
            LOG.info("SHOTS finished: {} shots", shots);
            mc.stop();
        });
    }

    private ServerPlayer srv() { return mc.getSingleplayerServer().getPlayerList().getPlayers().get(0); }

    private int tickets(ServerPlayer p) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(CityVehicles.TICKET.get())) n += p.getInventory().getItem(i).getCount();
        return n;
    }

    private void give(ServerPlayer p, BlockPos from, BlockPos to) {
        ItemStack t = new ItemStack(CityVehicles.TICKET.get());
        var a = s.net().stop(s.id(from));
        var b = s.net().stop(s.id(to));
        t.set(CityVehicles.TICKET_DATA.get(), new com.cityvehicles.item.TicketData(a.id, b.id, a.name, b.name, 1, 0, 0, 0));
        p.setItemInHand(InteractionHand.MAIN_HAND, t);
        Rides.call(p, a.id, b.id);
    }

    /** Клик по точке окна мода в его собственных координатах. */
    private void ui(int x, int y) {
        if (mc.screen instanceof com.cityvehicles.client.KioskScreen s) {            // экран на модели: щелчок настоящей мышью туда, где видна эта точка стекла
            double[] p = com.cityvehicles.client.KioskCam.project((x + 0.5) / s.w(), (y + 0.5) / s.h());
            s.mouseClicked(p[0], p[1], 0);
            LOG.info("SHOTS click {} {} at {} {} picks {} of {}", x, y, (int) p[0], (int) p[1], s.picked(), s.count());
            return;
        }
        try {
            Class<?> c = mc.screen.getClass();
            while (!c.getSimpleName().equals("UiScreen")) c = c.getSuperclass();
            double[] v = new double[3];
            String[] f = {"ox", "oy", "k"};
            for (int i = 0; i < 3; i++) {
                var q = c.getDeclaredField(f[i]);
                q.setAccessible(true);
                v[i] = ((Number) q.get(mc.screen)).doubleValue();
            }
            boolean hit = mc.screen.mouseClicked(v[0] + x * v[2], v[1] + y * v[2], 0);
            LOG.info("SHOTS click {} {} hit {}", x, y, hit);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.error("SHOTS FAILED click", e);
        }
    }

    private void record(String name, java.util.function.Supplier<BlockPos> from, java.util.function.Supplier<BlockPos> to, java.util.function.Supplier<List<Vec3>> road, double max) {
        server("rec " + name, (lv, p) -> {
            List<Vec3> w = road.get();
            p.teleportTo(lv, w.get(0).x, w.get(0).y, w.get(0).z, 0, 10);
            Recorder.click(p, s.sign(from.get()));
            walk = new ArrayList<>(w);
        });
        wait(3, () -> shot("rec_" + name));
        until("walked", () -> walk.isEmpty(), max, () -> {});
        wait(0.5, () -> shot("rec_end_" + name));
        server("rec end " + name, (lv, p) -> Recorder.click(p, s.sign(to.get())));
        wait(1.2, () -> { shot("gui_route_" + name); if (mc.screen != null) mc.screen.onClose(); else LOG.error("SHOTS FAILED no route screen"); });
    }

    private BusEntity near() {
        for (var e : mc.level.entitiesForRendering()) if (e instanceof BusEntity b && b.isBoarding() && b.distanceTo(mc.player) < 12) return b;
        return null;
    }

    /** Подойти к двери стоящего автобуса и сесть, как игрок: ПКМ. */
    private void board(String name) {
        until("bus " + name, () -> near() != null, 60, () -> {});
        wait(1.2, () -> shot(name + "_stop"));
        step("sit " + name, () -> mc.gameMode.interact(mc.player, near(), InteractionHand.MAIN_HAND));
        wait(0.9, () -> { LOG.info("SHOTS {} seated {}", name, mc.player.isPassenger()); shot(name + "_seated"); });
    }

    private long lastShot;
    private Vec3 lastBus;
    private double worst, turnWorst;
    private float lastYaw;

    private void ride(String name, double max, java.util.function.Supplier<BlockPos> to) {
        board(name);
        until("leave " + name, RideCam::active, 60, () -> { lastShot = 0; });
        until("ride " + name, () -> {
            if (System.nanoTime() - lastShot > 1.05e9) {
                lastShot = System.nanoTime();
                shot(name);
                int seen = 0;
                for (var e : mc.level.entitiesForRendering()) if (e instanceof BusEntity b && !b.hidden && b.lead() == b) seen++;
                LOG.info("SHOTS cam {} | {} | buses {} view {} seat {}", RideCam.debug(), Rides.debug(), seen, mc.options.getCameraType(), RideCam.seatView());
                if (seen > 1) LOG.error("SHOTS FAILED a second bus follows");
                if (++rideShots == 5 || rideShots == 7 || rideShots == 10) net.minecraft.client.KeyMapping.click(mc.options.keyTogglePerspective.getKey());
            }
            return !RideCam.active();
        }, max, () -> {});
        wait(2.2, () -> { shot(name + "_arrived"); where(name, to.get()); });
        wait(3, () -> shot(name + "_bus_leaves"));
    }

    private BusEntity any() {
        for (var e : mc.level.entitiesForRendering()) if (e instanceof BusEntity b) return b;
        return null;
    }

    private static BusEntity bus(ServerLevel lv) {
        for (var e : lv.getAllEntities()) if (e instanceof BusEntity b && !b.isRemoved()) return b;
        return null;
    }

    private BusEntity anyBus() { return any(); }

    /** Повернуть взгляд игрока к точке автобуса. */
    private void face(double x, double y, double z) {
        Vec3 d = any().pose(1).local(x, y, z).subtract(mc.player.getEyePosition());
        mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
        mc.player.yRotO = mc.player.getYRot();
        mc.player.xRotO = mc.player.getXRot();
    }

    private void spot(String why, boolean in) {
        BusEntity b = any();
        if (b == null) { LOG.error("SHOTS FAILED no bus: {}", why); return; }
        Vec3 d = mc.player.position().subtract(b.position()), f = b.track().pose(b.s()).forward();
        boolean now = com.cityvehicles.entity.BusSolid.inside(b, mc.player.position());
        LOG.info("SHOTS {}: side {} along {} height {} ground {} inside {} server {}", why, String.format("%.2f", (d.x * f.z - d.z * f.x) * -b.side()), String.format("%.2f", d.x * f.x + d.z * f.z), String.format("%.2f", d.y), mc.player.onGround(), now, String.format("%.2f", srv().position().distanceTo(mc.player.position())));
        if (now != in) LOG.error("SHOTS FAILED {}: inside {}", why, now);
    }

    private static void at(ServerPlayer p, Vec3 pos, Vec3 look) {
        Vec3 d = look.subtract(pos);
        p.teleportTo(p.serverLevel(), pos.x, pos.y, pos.z, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), 5);
    }

    private static String place(BusEntity b, ServerPlayer p) {
        Vec3 d = p.position().subtract(b.position()), f = b.track().pose(b.s()).forward();
        return String.format("side %.2f along %.2f", Math.abs(d.x * f.z - d.z * f.x), d.x * f.x + d.z * f.z);
    }

    private void solid(ServerLevel lv, ServerPlayer p, String why) {
        BusEntity b = bus(lv);
        Vec3 d = p.position().subtract(b.position()), f = b.track().pose(b.s()).forward();
        double side = Math.abs(d.x * f.z - d.z * f.x), along = Math.abs(d.x * f.x + d.z * f.z);
        LOG.info("SHOTS solid ({}): side {} along {}", why, String.format("%.2f", side), String.format("%.2f", along));
        if (side < 1.5 && along < 3.7 && b.speed() < 0.02) LOG.error("SHOTS FAILED inside the bus");
    }

    /** Камера в точке автобуса (в блоках от его середины) и смотрит в другую его точку. */
    private void close(String name, double x, double y, double z, double tx, double ty, double tz) {
        server("close", (lv, p) -> {
            int n = 0;
            for (var e : lv.getAllEntities()) if (e instanceof BusEntity q && q.lead() == q) n++;
            if (n != 1) LOG.error("SHOTS FAILED {} buses instead of one", n);
            var q = bus(lv).pose(1);
            Vec3 a = q.local(x, y, z), d = q.local(tx, ty, tz).subtract(a);
            p.setGameMode(GameType.SPECTATOR);
            p.teleportTo(lv, a.x, a.y - p.getEyeHeight(), a.z, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
        });
        wait(0.7, () -> shot("close_" + name));
    }

    // ================================================================ появление и пропадание
    private BusEntity seenBus;

    private static Track road(Scene s, boolean bend) {
        List<Vec3> p = new ArrayList<>();
        double y = s.o.getY(), x = s.o.getX() - 34, z = s.o.getZ() + 10.5;
        if (!bend) for (int i = 0; i <= 96; i++) p.add(new Vec3(x + i, y, z));
        else {                                                               // дуга радиуса 11, потом прямо
            for (int i = 0; i <= 14; i++) p.add(new Vec3(x + 40 + 11 * Math.cos(Math.PI - i * 0.09), y, z - 1.5 + 11 * Math.sin(i * 0.09) - 11));
            Vec3 a = p.get(p.size() - 1), d = a.subtract(p.get(p.size() - 2)).normalize();
            for (int i = 1; i < 60; i++) p.add(a.add(d.scale(i)));
        }
        return new Track(p);
    }

    private BusEntity rider() {
        for (var e : mc.level.entitiesForRendering()) if (e instanceof BusEntity b && b.lead() == b) return b;
        return null;
    }

    private void look(ServerLevel lv, ServerPlayer p, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        p.setGameMode(GameType.SPECTATOR);
        p.teleportTo(lv, from.x, from.y - p.getEyeHeight(), from.z, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
    }

    /** kind: 0 автобус, 1 такси, 2 поезд. at — где на дороге начать, v — с какой скоростью, stop — где остановка. */
    private void gate(String name, int kind, double at, double v, double stop, boolean bend, int time) {
        BusEntity[] made = {null};
        double[] in = {0};
        server("gate " + name, (lv, p) -> {
            lv.setDayTime(time);
            Track t = road(s, bend);
            BusEntity b = kind == 1 ? com.cityvehicles.entity.TaxiEntity.create(lv, t, at, v, "Аркады") : kind == 2 ? com.cityvehicles.entity.TrainEntity.create(lv, t, at, v, 3, 1, "Аркады") : BusEntity.create(lv, t, at, v, 7, 0, "Аркады");
            b.stopAt(stop);
            b.appear();
            made[0] = b;
            in[0] = Float.isNaN(b.gateIn()) ? at + 2 : b.gateIn();
            Track.Pose q = b.track().pose(in[0]);
            look(lv, p, q.local(kind == 1 ? -5.2 : -6.4, 2.9, kind == 1 ? 6.2 : 8.6), q.local(0.4, 1.3, kind == 1 ? -1 : 0.5));
            LOG.info("SHOTS gate {} in {} hold {} from {} to {}", name, b.gateIn(), b.hold(), at, stop);
        });
        server("gate go", (lv, p) -> { });
        wait(1.0, () -> {});
        server("gate add", (lv, p) -> {
            if (made[0] instanceof com.cityvehicles.entity.TrainEntity t) t.spawn(lv);
            else lv.addFreshEntity(made[0]);
        });
        for (int k : new int[]{4, 12, 20, 27, 34, 41}) until("in " + k, () -> rider() != null && rider().inC >= k, 20, () -> shot("gate_" + name + "_in" + rider().inC));
        until("stands " + name, () -> made[0].arrived(), 20, () -> LOG.info("SHOTS gate {} stands at {}, shown {}", name, made[0].s(), !made[0].ghostly()));
        server("gate cam", (lv, p) -> {
            Track.Pose q = made[0].track().pose(kind == 1 ? Math.min(made[0].track().length() - 2.2, stop + 20) : Math.min(made[0].track().length() - made[0].back() - 0.8, stop + made[0].front() + 16));
            look(lv, p, bend ? q.local(-4, 12.5, 6) : q.local(kind == 1 ? -5.2 : -6.0, 2.9, kind == 1 ? 6.2 : 8.2), q.local(0.4, 1.3, kind == 1 ? -1 : -1.5));
        });
        wait(1.0, () -> {});
        server("gate leave", (lv, p) -> { made[0].leave(); LOG.info("SHOTS gate {} out {}", name, made[0].gateOut()); });
        for (int k : new int[]{4, 12, 20, 28, 36, 44}) until("out " + k, () -> rider() == null || Math.max(rider().outNear, rider().outC) >= k, 20, () -> { if (rider() != null) shot("gate_" + name + "_out" + Math.max(rider().outNear, rider().outC)); });
        until("gone " + name, () -> made[0].isRemoved() && rider() == null, 12, () -> LOG.info("SHOTS gate {} gone after {} ticks", name, made[0].tickCount));
        wait(0.3, () -> shot("gate_" + name + "_empty"));
    }

    private void gates() {
        world();
        wait(3, () -> mc.options.hideGui = true);
        gate("bus", 0, 2.6, 0.45, 34, false, 5000);
        gate("taxi", 1, 8, 0, 30, false, 5000);
        gate("train", 2, 18, 0.5, 52, false, 5000);
        gate("bus_night", 0, 2.6, 0.45, 34, false, 18000);
        gate("taxi_night", 1, 8, 0, 30, false, 18000);
        gate("bus_bend", 0, 2.6, 0.45, 24, true, 5000);
        gate("train_bend", 2, 18, 0.5, 40, true, 5000);
        gate("bus_still", 0, 80, 0, 80, false, 5000);
        gate("train_still", 2, 70, 0, 70, false, 5000);
        step("finish", () -> { LOG.info("SHOTS finished: {} shots, {} fails", shots, fails); mc.stop(); });
    }

    // ================================================================ метро
    private Subway w;

    /** Нажать рельсами по клетке, стоя рядом и глядя в нужную сторону. */
    private void rail(int[] n, boolean shot) {
        server("near rail", (lv, p) -> {
            Vec3 c = w.at(n);
            double t = Math.toRadians(n[3]);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(lv, c.x + Math.sin(t) * 2.4, c.y + 0.2, c.z - Math.cos(t) * 2.4, n[3], 38);
        });
        wait(shot ? 2.6 : 0.8, () -> {
            if (shot) shot("lay");
            Vec3 c = w.at(n);
            var hit = new BlockHitResult(c, Direction.UP, BlockPos.containing(c.x, c.y - 0.5, c.z), false);
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        });
        wait(0.3, () -> { });
    }

    private void look(String name, double x, double y, double z, double tx, double ty, double tz, double sec) {
        server("look " + name, (lv, p) -> {
            p.setGameMode(GameType.SPECTATOR);
            Vec3 a = new Vec3(w.o.getX() + x, w.o.getY() + y, w.o.getZ() + z), d = new Vec3(tx - x, ty - y, tz - z);
            p.teleportTo(lv, a.x, a.y - p.getEyeHeight(), a.z, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
        });
        wait(sec, () -> shot(name));
    }

    private void stand(java.util.function.Supplier<BlockPos> where, double dx, double dz, float yaw) { server("stand", (lv, p) -> { BlockPos at = where.get(); p.setGameMode(GameType.CREATIVE); p.getAbilities().flying = false; p.onUpdateAbilities(); p.teleportTo(lv, at.getX() + 0.5 + dx, at.getY(), at.getZ() + 0.5 + dz, yaw, 6); }); }

    private void pass(BlockPos from, BlockPos to, ServerPlayer p) {
        ItemStack t = new ItemStack(CityVehicles.TICKET.get());
        var a = w.net().stop(w.id(from));
        var b = w.net().stop(w.id(to));
        t.set(CityVehicles.TICKET_DATA.get(), new com.cityvehicles.item.TicketData(a.id, b.id, a.name, b.name, a.number, a.color, 0, 0));
        p.setItemInHand(InteractionHand.MAIN_HAND, t);
        Rides.call(p, a.id, b.id);
        LOG.info("SHOTS call {} -> {}: {}", a.name, b.name, Rides.debug());
    }

    private void metro() {
        until("title", () -> mc.screen instanceof TitleScreen && mc.getOverlay() == null, 300, () -> mc.createWorldOpenFlows().createFreshLevel("shots", new LevelSettings("shots", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(7, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen));
        until("world", () -> mc.level != null && mc.player != null && mc.screen == null && mc.getSingleplayerServer() != null, 300, () -> {});
        server("build", (lv, p) -> {
            lv.setDayTime(5000);
            lv.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lv.getServer());
            lv.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lv.getServer());
            w = new Subway(lv, p.blockPosition());
            w.ground();
            w.stations();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CityVehicles.RAIL_ITEM.get(), 64));
        });
        // знак без рельсов
        step("watch", () -> watching = true);
        server("sign alone", (lv, p) -> { p.teleportTo(lv, w.a.getX() + 0.5, w.a.getY(), w.a.getZ() - 1.5, 0, 4); Net.openStop(p, w.sign(w.a)); });
        wait(1.4, () -> { shot("gui_norails"); mc.setScreen(null); });
        server("kiosk alone", (lv, p) -> { p.teleportTo(lv, w.kiosk.getX() + 0.5, w.kiosk.getY(), w.kiosk.getZ() - 1.6, 0, 4); Kiosks.open(p, w.kiosk); });
        wait(1.2, () -> { shot("gui_noroute"); mc.setScreen(null); });
        // укладка: подсказки «мешает», «слишком круто», потом весь путь
        step("tag", () -> { });
        rail(new int[]{-30, 0, 20, -90}, true);
        server("bad", (lv, p) -> { w.set(-10, 0, 20, Blocks.BRICKS); w.set(-13, 2, 19, Blocks.STONE); });
        server("bad look", (lv, p) -> p.teleportTo(lv, w.o.getX() - 15.0, w.o.getY() + 1, w.o.getZ() + 14.5, -46, 16));
        wait(2.6, () -> shot("lay_blocked"));
        server("bad off", (lv, p) -> { w.set(-10, 0, 20, Blocks.AIR); w.set(-13, 2, 19, Blocks.AIR); });
        server("tight look", (lv, p) -> p.teleportTo(lv, w.o.getX() - 27.0, w.o.getY() + 1, w.o.getZ() + 24.5, 10, 40));
        wait(2.6, () -> shot("lay_near"));
        for (int i = 1; i < 11; i++) {
            int k = i;
            step("next", () -> { });
            rail(Subway.NODES[k], k < 5);
        }
        server("rails", (lv, p) -> {
            var all = com.cityvehicles.rail.RailData.get(lv).pieces();
            int cells = 0, be = 0;
            Vec3 end = Vec3.ZERO;
            for (var q : all) { cells += q.cells().size(); be += q.carriers().size(); if (q.b.z > end.z) end = q.b; }
            LOG.info("SHOTS rails: pieces {} cells {} drawing cells {} end {}", all.size(), cells, be, end.subtract(Vec3.atLowerCornerOf(w.o)));
            if (Math.abs(end.z - w.o.getZ() - 440.5) > 0.1) LOG.error("SHOTS FAILED the track does not reach the end");
            w.tunnel();
        });
        server("ids", (lv, p) -> { p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); for (BlockPos q : List.of(w.a, w.b, w.c)) { w.net().adopt(lv, w.sign(q)); w.id(q); } });
        step("hide", () -> { mc.options.hideGui = true; });
        look("rails_low", -20, 1.2, 17.5, -8, 0, 20.5, 2.5);
        look("rails_close", -10.6, 0.9, 19.2, -8, 0.1, 20.6, 1);
        look("rails_turn", 34, 9, 38, 50, 0, 32, 1.5);
        look("rails_join", 27, 1.6, 18, 33, 0, 21, 1);
        look("rails_slope", 48, 6, 50, 55, 3, 66, 1.5);
        look("rails_bridge", 44, 1.5, 78, 54, 5, 84, 1);
        look("rails_tunnel", 54.5, 2.6, 126, 54.5, 1, 150, 2.5);
        look("rails_shift", 55, 3.4, 228, 58, 0, 246, 2);
        look("station_a", -9, 3.2, 15, 1, 1.4, 25, 2);
        look("sign_close", 0.5, 2.7, 21.6, 0.5, 2.6, 24.5, 1);
        look("kiosk_close", -5.5, 2.5, 22.2, -5.5, 2.0, 24.5, 1);
        look("kiosk_side", -7.6, 2.8, 22.6, -5.5, 1.9, 24.4, 1);
        look("station_b", 51.5, 3.2, 189, 48.5, 2, 201, 2.5);
        step("show", () -> { mc.options.hideGui = false; });
        // петля, поворот под 45 градусов и уборка целиком
        server("rail item", (lv, p) -> { p.setGameMode(GameType.CREATIVE); p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CityVehicles.RAIL_ITEM.get(), 64)); for (int x = -36; x < 46; x++) for (int z = -72; z < -20; z++) for (int y = 0; y < 9; y++) if (!lv.getBlockState(w.o.offset(x, y, z)).isAir()) w.set(x, y, z, Blocks.AIR); });
        step("cancel old", () -> { mc.options.keyShift.setDown(true); });
        wait(0.4, () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        wait(0.4, () -> mc.options.keyShift.setDown(false));
        rail(new int[]{-30, 0, -30, -90}, false);
        rail(new int[]{0, 0, -30, -90}, false);
        server("behind", (lv, p) -> p.teleportTo(lv, w.o.getX() - 6.5, w.o.getY() + 3, w.o.getZ() - 41.5, 90, 40));
        wait(2.9, () -> shot("loop_auto"));
        server("behind2", (lv, p) -> { p.getAbilities().flying = true; p.onUpdateAbilities(); p.teleportTo(lv, w.o.getX() - 2.5, w.o.getY() + 14, w.o.getZ() - 20.5, 170, 50); });
        wait(2.0, () -> shot("loop_above"));
        rail(new int[]{-10, 0, -46, 90}, true);
        rail(new int[]{-26, 0, -62, 135}, true);
        look("loop_done", 6, 20, -20, -10, 0, -44, 2.5);
        look("loop_close", 10, 4, -24, 7, 0, -36, 1);
        look("diag", -12, 5, -44, -20, 0, -56, 1);
        server("sweep look", (lv, p) -> { p.setGameMode(GameType.CREATIVE); p.getAbilities().flying = true; p.onUpdateAbilities(); p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CityVehicles.RAIL_ITEM.get(), 64)); p.teleportTo(lv, w.o.getX() - 20.5, w.o.getY() + 0.3, w.o.getZ() - 32.5, -20, 26); mc.options.keyShift.setDown(true); });
        wait(1.6, () -> shot("sweep"));
        server("sweep", (lv, p) -> {
            int before = com.cityvehicles.rail.RailData.get(lv).pieces().size();
            p.setShiftKeyDown(true);
            p.gameMode.destroyBlock(w.o.offset(-20, 0, -30));
            int after = com.cityvehicles.rail.RailData.get(lv).pieces().size(), left = 0;
            for (int x = -30; x < 1; x++) for (int z = -31; z < -28; z++) if (lv.getBlockState(w.o.offset(x, 0, z)).getBlock() instanceof com.cityvehicles.rail.RailBlock) left++;
            LOG.info("SHOTS swept: pieces {} -> {}, cells left {} (expect 3 or less)", before, after, left);
            if (after >= before - 5 || left > 3) LOG.error("SHOTS FAILED sweep");
        });
        step("unshift", () -> mc.options.keyShift.setDown(false));
        server("clean", (lv, p) -> { for (var q : new ArrayList<>(com.cityvehicles.rail.RailData.get(lv).pieces())) if (q.a.z < w.o.getZ() - 20) lv.destroyBlock(q.cells().keySet().iterator().next(), false); p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); });
        server("names", (lv, p) -> {
            w.name(w.a, "Парк", 1, 1);
            w.name(w.b, "Старый маяк", 1, 1);
            w.name(w.c, "Набережная у моря", 1, 1);
            com.cityvehicles.rail.Rails.lines(lv.getServer());
            for (Network.Route r : w.net().routes()) LOG.info("SHOTS line {} -> {} number {} colour {} length {} points {} first {} last {}", r.a, r.b, r.number, r.color, (int) r.length, r.pts.size(), r.pts.get(0).subtract(Vec3.atLowerCornerOf(w.o)), r.pts.get(r.pts.size() - 1).subtract(Vec3.atLowerCornerOf(w.o)));
            LOG.info("SHOTS reach {} of 2", w.net().reach(w.id(w.a)).keySet().size());
            if (w.net().reach(w.id(w.a)).size() != 2) LOG.error("SHOTS FAILED the line is broken");
        });
        stand(() -> w.b, 1.5, 0, 90);
        server("sign gui", (lv, p) -> { p.teleportTo(lv, w.b.getX() + 2.0, w.b.getY(), w.b.getZ() + 0.5, 90, 4); Net.openStop(p, w.sign(w.b)); });
        wait(1.4, () -> { shot("gui_station"); ui(160 + 48, 80); });
        wait(0.4, () -> { shot("gui_station2"); mc.screen.onClose(); });
        wait(1, () -> LOG.info("SHOTS line number after edit: {} {}", w.net().stop(w.id(w.a)).number, w.net().stop(w.id(w.c)).number));
        server("open", (lv, p) -> { w.name(w.b, "Старый маяк", 1, 1); p.teleportTo(lv, w.kiosk.getX() + 0.5, w.kiosk.getY(), w.kiosk.getZ() - 1.6, 0, 4); });
        wait(1.5, () -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(w.kiosk), Direction.NORTH, w.kiosk, false)));
        wait(1.3, () -> { shot("gui_kiosk"); ui(60, 126 + 24 + 8); });
        wait(0.6, () -> shot("gui_kiosk2"));
        step("buy", () -> { ui(60, 126 + 8); ui(100, 258); });
        wait(0.6, () -> shot("gui_bought"));
        wait(1.6, () -> { shot("gui_bought2"); mc.screen.onClose(); });
        wait(0.15, () -> shot("gui_closing"));
        wait(0.6, () -> { shot("gui_closed"); if (mc.screen != null) LOG.error("SHOTS FAILED the terminal is still open"); });
        wait(0.1, () -> shot("print"));
        stand(() -> w.a, 3.5, -1.2, 60);
        for (int i = 0; i < 9; i++) wait(0.55, () -> { shot("coming"); LOG.info("SHOTS coming {}", Rides.debug()); });
        board("m");
        server("stand up", (lv, p) -> { p.stopRiding(); });
        wait(0.8, () -> { shot("aisle"); LOG.info("SHOTS stood up inside {}", com.cityvehicles.entity.BusSolid.around(mc.player) != null); });
        // вагон вблизи: снаружи и внутри
        step("hide", () -> { mc.options.hideGui = true; });
        close("front", 3.2, 2.4, 9.5, 0, 1.8, 3);
        close("front2", -2.6, 2.6, 7.4, 0, 2.2, 4);
        close("side", 7.5, 2.4, -4.6, 0, 1.7, -4.6);
        close("door", -3.6, 2.7, 2.4, -0.4, 1.8, 0);
        close("gangway", -4.4, 3.0, -4.6, 0, 1.9, -4.6);
        close("under", 3.6, 0.8, 1.5, 0, 0.5, -1);
        close("roof", 4.5, 6.4, -1, 0, 3, -4);
        close("tail", 2.6, 2.4, -19, 0, 1.8, -13);
        close("in_front", 0, 2.7, -3.2, 0, 1.9, 3);
        close("in_back", 0.1, 2.7, 2.2, 0, 1.8, -4);
        close("in_through", 0, 2.6, 0, 0, 2.0, -12);
        close("in_poles", 0.2, 2.6, -1.8, -0.9, 1.9, 0.4);
        close("in_cab", -0.5, 2.6, 2.2, 0.5, 2.1, 4);
        server("night", (lv, p) -> lv.setDayTime(18000));
        close("night_front", 3.6, 2.4, 10.5, 0, 1.8, 3);
        close("night_side", 8.5, 2.4, -2, 0, 1.7, -4.6);
        close("night_in", 0, 2.7, -3.2, 0, 1.9, 3);
        server("day", (lv, p) -> lv.setDayTime(5000));
        step("show", () -> { mc.options.hideGui = false; });
        stand(() -> w.a, 3.5, -1.2, 60);
        server("again", (lv, p) -> pass(w.a, w.c, p));
        ride("ac", 90, () -> w.c);
        server("far", (lv, p) -> { p.teleportTo(lv, w.c.getX() + 2.0, w.c.getY(), w.c.getZ() + 2.5, -90, 4); pass(w.c, w.b, p); });
        ride("cb", 90, () -> w.b);
        wait(6, () -> { shot("terminal"); LOG.info("SHOTS terminal {}", Rides.debug()); });
        // конечная: поезд появляется и исчезает плавно
        server("soft", (lv, p) -> { p.teleportTo(lv, w.c.getX() + 2.0, w.c.getY(), w.c.getZ() + 7.5, -160, 4); pass(w.c, w.b, p); });
        for (int i = 0; i < 6; i++) wait(0.3, () -> { shot("soft"); LOG.info("SHOTS soft alpha {}", any() == null ? -1 : any().alpha); });
        board("soft");
        server("soft off", (lv, p) -> { p.stopRiding(); p.getInventory().clearContent(); });
        until("soft gone", () -> any() == null, 130, () -> {});
        step("rides", () -> rideShots = 0);
        server("back", (lv, p) -> { p.teleportTo(lv, w.b.getX() + 2.0, w.b.getY(), w.b.getZ() + 2.5, -90, 4); pass(w.b, w.a, p); });
        ride("ba", 130, () -> w.a);
        // снять рельсы в выживании: вернулись те же
        server("break", (lv, p) -> {
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.teleportTo(lv, w.o.getX() - 20.5, w.o.getY() + 0.2, w.o.getZ() + 20.5, -90, 60);
            boolean ok = lv.destroyBlock(w.o.offset(-18, 0, 20), true, p) & p.gameMode.destroyBlock(w.o.offset(-22, 0, 20));
            int left = 0;
            for (int x = -24; x < -10; x++) for (int z = 18; z < 23; z++) if (lv.getBlockState(w.o.offset(x, 0, z)).getBlock() instanceof com.cityvehicles.rail.RailBlock) left++;
            LOG.info("SHOTS broken {}: cells left of 42: {}", ok, left);
        });
        wait(2, () -> {
            int n = 0;
            for (int i = 0; i < srv().getInventory().getContainerSize(); i++) if (srv().getInventory().getItem(i).is(CityVehicles.RAIL_ITEM.get())) n += srv().getInventory().getItem(i).getCount();
            for (var e : mc.level.entitiesForRendering()) if (e instanceof net.minecraft.world.entity.item.ItemEntity q && q.getItem().is(CityVehicles.RAIL_ITEM.get())) n += q.getItem().getCount();
            LOG.info("SHOTS rails returned {} (expect 8)", n);
            if (n != 8) LOG.error("SHOTS FAILED rails returned");
            shot("broken");
        });
        // скорость: вдоль пути на улице, рельсы есть и рельсов нет
        for (int k = 0; k < 2; k++) {
            int q = k;
            if (q == 1) server("no rails", (lv, p) -> { for (var piece : new ArrayList<>(com.cityvehicles.rail.RailData.get(lv).pieces())) if (piece.a.z - w.o.getZ() < 130) lv.destroyBlock(piece.cells().keySet().iterator().next(), false); });
            look("speed" + q, 20, 7, 8, 52, 0, 60, 6);
            wait(2, () -> { cpuSum = 0; frames = 0; measure = true; });
            wait(7, () -> { measure = false; LOG.info("SHOTS speed {}: {} us per frame, {} frames", q == 0 ? "with rails" : "no rails", cpuSum / Math.max(1, frames) / 1000, frames); });
        }
        server("hold", (lv, p) -> { p.setGameMode(GameType.CREATIVE); p.teleportTo(lv, w.o.getX(), w.o.getY(), w.o.getZ() + 0.5, 180, 4); p.getInventory().clearContent(); p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CityVehicles.RAIL_ITEM.get(), 64)); p.getInventory().setItem(1, new ItemStack(CityVehicles.METRO_SIGN_ITEM.get())); p.getInventory().setItem(2, new ItemStack(CityVehicles.METRO_KIOSK_ITEM.get())); });
        wait(1, () -> shot("items"));
        tab();
        wait(1, () -> {
            LOG.info("SHOTS finished: {} shots", shots);
            mc.stop();
        });
    }

    private int rideShots;
    private boolean watching;
    private final java.util.Map<Integer, Vec3> was = new java.util.HashMap<>();
    private long wasAt;

    /** Каждый кадр: не прыгает ли поезд и не видно ли двух сразу. */
    private void watch(float pt) {
        long now = System.nanoTime();
        double dt = Math.min(1, (now - wasAt) / 1e9);
        wasAt = now;
        java.util.Map<Integer, Vec3> cur = new java.util.HashMap<>();
        int seen = 0;
        for (var e : mc.level.entitiesForRendering()) if (e instanceof com.cityvehicles.entity.TrainEntity t && !t.hidden && t.ready()) {
            Vec3 p = t.pose(pt).pos(), q = was.get(t.getId());
            cur.put(t.getId(), p);
            if (!t.isTail() && t.alpha > 0.3F) seen++;
            if (q != null && t.alpha > 0.1F && RideCam.dark() < 0.95F && p.distanceTo(q) > 0.35 + t.speed() * (dt * 20 + 1.5) * 1.6) LOG.error("SHOTS FAILED train jumps by {} in {} s, speed {} stage {}", String.format("%.2f", p.distanceTo(q)), String.format("%.3f", dt), t.speed(), RideCam.debug());
            if (q == null) LOG.info("SHOTS train {} appears, tail {}, alpha {}, open {}", t.getId(), t.isTail(), t.alpha, t.doorsOpen());
        }
        if (seen > 1 && RideCam.dark() < 0.95F) LOG.error("SHOTS FAILED {} trains at once", seen);
        was.clear();
        was.putAll(cur);
    }

    private void where(String name, BlockPos sign) {
        Vec3 p = mc.player.position(), q = Vec3.atBottomCenterOf(sign);
        LOG.info("SHOTS {} ended {} blocks from the sign, riding {}, height {}, first person {}, tag {}", name, String.format("%.1f", p.distanceTo(q)), mc.player.isPassenger(), String.format("%.2f", p.y - q.y), mc.options.getCameraType(), srv().getPersistentData().contains("city_vehicles_ride"));
        if (p.distanceTo(q) > 9 || mc.player.isPassenger()) LOG.error("SHOTS FAILED wrong place after {}", name);
    }

    private void items() {
        server("clear", (lv, p) -> { p.getInventory().clearContent(); p.teleportTo(lv, s.o.getX() + 20.5, s.o.getY(), s.o.getZ() + 14.5, 180, 4); });
        for (int i = 0; i < 4; i++) {
            int k = i;
            server("hold", (lv, p) -> {
                if (k == 1) give(p, s.a, s.b);
                else p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(k == 0 ? CityVehicles.ROUTE_SHEET.get() : k == 2 ? CityVehicles.KIOSK_ITEM.get() : CityVehicles.STOP_SIGN_ITEM.get()));
            });
            wait(1, () -> shot("hand" + k));
        }
        tab();
        // мелкое окно и крупный масштаб: всё должно влезать
        step("big gui", () -> { mc.options.guiScale().set(4); mc.resizeDisplay(); });
        server("open", (lv, p) -> { p.teleportTo(lv, s.kiosk.getX() + 0.5, s.kiosk.getY(), s.kiosk.getZ() - 2.0, 0, 8); Kiosks.open(p, s.kiosk); });
        wait(1.2, () -> { shot("gui_big"); mc.setScreen(null); });
        step("normal gui", () -> { mc.options.guiScale().set(2); mc.resizeDisplay(); });
    }

    private void tab() {
        step("tab", () -> {
            mc.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), true));
            for (var t : BuiltInRegistries.CREATIVE_MODE_TAB) if (t.getDisplayName().getString().equals(net.minecraft.network.chat.Component.translatable("itemGroup.city_vehicles").getString())) {
                try {
                    var m = CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", net.minecraft.world.item.CreativeModeTab.class);
                    m.setAccessible(true);
                    m.invoke(mc.screen, t);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
        });
        wait(1, () -> { shot("tab"); mc.setScreen(null); });
    }

    private void bench() {
        server("bench", (lv, p) -> {
            p.teleportTo(lv, s.o.getX() + 20.5, s.o.getY() + 1, s.o.getZ() + 40.5, 0, 10);
            for (int x = 6; x < 36; x++) for (int z = 44; z < 80; z++) for (int y = 0; y < 9; y++) if (!lv.getBlockState(s.o.offset(x, y, z)).isAir()) lv.setBlock(s.o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2 | 16);
        });
        wait(3, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(3, () -> { measure = false; LOG.info("SHOTS bench empty: {} ms per frame", String.format("%.3f", cpuSum / 1e6 / Math.max(1, frames))); });
        server("buses", (lv, p) -> {
            for (int i = 0; i < 8; i++) {
                double x = s.o.getX() + 8.5 + i % 4 * 7, z = s.o.getZ() + 50.5 + i / 4 * 11;
                BusEntity b = BusEntity.create(lv, new Track(List.of(new Vec3(x, s.o.getY(), z), new Vec3(x, s.o.getY(), z - 30))), 0, 0, i + 1, i, "Остановка " + (i + 1));
                b.stopAt(0);
                lv.addFreshEntity(b);
            }
        });
        wait(3, () -> { shot("buses"); cpuSum = 0; frames = 0; measure = true; });
        wait(3, () -> { measure = false; LOG.info("SHOTS bench 8 buses: {} ms per frame", String.format("%.3f", cpuSum / 1e6 / Math.max(1, frames))); });
        server("close look", (lv, p) -> p.teleportTo(lv, s.o.getX() + 11.6, s.o.getY(), s.o.getZ() + 44.6, 20, 2));
        wait(1.5, () -> shot("bus_close"));
        server("doors", (lv, p) -> {
            for (BusEntity b : lv.getEntitiesOfClass(BusEntity.class, new AABB(s.o).inflate(120))) if (b.number() < 5) b.doors(true);
            p.teleportTo(lv, s.o.getX() + 4.4, s.o.getY(), s.o.getZ() + 46.2, -60, 4);
        });
        wait(1.8, () -> shot("bus_door"));
        server("rear", (lv, p) -> p.teleportTo(lv, s.o.getX() + 12.4, s.o.getY() + 1, s.o.getZ() + 68.5, 160, 10));
        wait(1.5, () -> shot("bus_rear"));
        server("machines", (lv, p) -> {
            for (BusEntity b : lv.getEntitiesOfClass(BusEntity.class, new AABB(s.o).inflate(200))) b.discard();
            for (int i = 0; i < 60; i++) s.put(s.o.offset(8 + i % 12 * 2, 0, 50 + i / 12 * 3), i % 2 == 0 ? CityVehicles.KIOSK.get() : CityVehicles.STOP_SIGN.get(), Direction.NORTH);
            p.teleportTo(lv, s.o.getX() + 20.5, s.o.getY() + 1, s.o.getZ() + 42.5, 0, 10);
        });
        wait(3, () -> { shot("machines"); cpuSum = 0; frames = 0; measure = true; });
        wait(3, () -> { measure = false; LOG.info("SHOTS bench 30 kiosks and 30 signs: {} ms per frame", String.format("%.3f", cpuSum / 1e6 / Math.max(1, frames))); });
        server("clean", (lv, p) -> {
            for (int i = 0; i < 60; i++) lv.destroyBlock(s.o.offset(8 + i % 12 * 2, 0, 50 + i / 12 * 3), false);
            LOG.info("SHOTS stops after breaking {} (expect 3)", s.net().stops().size());
        });
    }

    /** Сломанный знак: маршруты уходят, автомат не падает, билет можно вернуть. */
    private void broken() {
        server("break", (lv, p) -> {
            for (int i = 0; i < 3; i++) if (lv.getBlockState(s.b.above(i)).isAir()) LOG.error("SHOTS FAILED sign was already broken");
            lv.destroyBlock(s.b.above(2), false);
            LOG.info("SHOTS sign top broken: base air {}, stops {}, routes {} (expect true 2 0)", lv.getBlockState(s.b).isAir(), s.net().stops().size(), s.net().routes().size());
            Kiosks.open(p, s.kiosk);
        });
        wait(1, () -> mc.setScreen(null));
        server("still fine", (lv, p) -> {
            p.teleportTo(lv, s.kiosk.getX() + 0.5, s.kiosk.getY(), s.kiosk.getZ() - 2, 0, 0);
            ItemStack t = new ItemStack(CityVehicles.TICKET.get());
            t.set(CityVehicles.TICKET_DATA.get(), new com.cityvehicles.item.TicketData(1, 2, "A", "B", 1, 0, 150, Money.CASH));
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND, t);
            Rides.callByTicket(p, t, s.sign(s.a));
            Kiosks.refund(p, s.kiosk, t);
            LOG.info("SHOTS refund: tickets {} wallet {} (expect 0 150), rides '{}'", tickets(p), Money.wallet(p), Rides.debug());
            p.setGameMode(GameType.CREATIVE);
        });
        // кривая дорога по лестнице и с резким разворотом не ломает автобус
        step("maths", () -> {
            List<Vec3> l = new ArrayList<>();
            for (int i = 0; i < 40; i++) l.add(new Vec3(i, i > 20 ? (i - 20) * 0.5 : 0, 0));
            for (int i = 0; i < 40; i++) l.add(new Vec3(40 - i * 0.9, 9.5, 4));
            List<Vec3> r = Paths.build(l, new Vec3(1, 0, 3), new Vec3(6, 9.5, 7));
            Track t = new Track(r);
            double turn = 0, tilt = 0;
            for (double d = 0; d < t.length(); d += 0.5) {
                var a = t.pose(d);
                var b = t.pose(d + 0.5);
                turn = Math.max(turn, Math.abs(net.minecraft.util.Mth.wrapDegrees(b.yaw() - a.yaw())));
                tilt = Math.max(tilt, Math.abs(a.pitch()));
            }
            LOG.info("SHOTS maths: length {}, sharpest turn {} deg per half block, tilt {}", (int) t.length(), (int) turn, (int) tilt);
        });
    }

    // ------------------------------------------------------------------ такси
    private static net.minecraft.nbt.CompoundTag msg(Object... kv) {
        var t = new net.minecraft.nbt.CompoundTag();
        for (int i = 0; i < kv.length; i += 2) {
            String k = (String) kv[i];
            if (kv[i + 1] instanceof Integer n) t.putInt(k, n);
            else if (kv[i + 1] instanceof Boolean b) t.putBoolean(k, b);
            else t.putString(k, String.valueOf(kv[i + 1]));
        }
        return t;
    }

    private void send(Object... kv) { com.cityvehicles.client.TaxiPhone.send(msg(kv)); }

    private long asked;

    /** Как телефон: раз в секунду спрашивает, что нового. */
    private boolean poll() {
        if (System.nanoTime() - asked > 4e8) {
            asked = System.nanoTime();
            send("a", "sync");
        }
        return true;
    }

    private net.minecraft.nbt.CompoundTag st() { return com.cityvehicles.client.TaxiPhone.state(); }

    private void quote(String why, String kind, java.util.function.Supplier<String> id, int near, int far, String bad) {
        step("quote " + why, () -> { asked = System.nanoTime(); send("a", "quote", "kind", kind, "id", id.get()); });
        wait(0.3, () -> {});
        long[] at = {0};
        until("quoted " + why, () -> { if (at[0] == 0) at[0] = System.nanoTime(); poll(); var q = st().getCompound("quote"); return !q.isEmpty() && (!q.getString("bad").isEmpty() || q.getInt("near") > -2 && q.getInt("far") > -2 && (bad.isEmpty() || System.nanoTime() - at[0] > 4e9)); }, 30, () -> {
            var q = st().getCompound("quote");
            LOG.info("SHOTS quote {} in {} ms: {}", why, (System.nanoTime() - at[0]) / 1000000, q);
            if (!q.getString("bad").equals(bad)) LOG.error("SHOTS FAILED quote {}: bad '{}' expected '{}'", why, q.getString("bad"), bad);
            if (bad.isEmpty() && (q.getInt("near") >= 0) != (near >= 0)) LOG.error("SHOTS FAILED quote {} near", why);
            if (bad.isEmpty() && (q.getInt("far") >= 0) != (far >= 0)) LOG.error("SHOTS FAILED quote {} far", why);
        });
    }

    private com.cityvehicles.entity.TaxiEntity car() {
        for (var e : mc.level.entitiesForRendering()) if (e instanceof com.cityvehicles.entity.TaxiEntity b && !b.hidden && b.isBoarding() && b.distanceTo(mc.player) < 60) return b;
        return null;
    }

    private void hail(String name, int pay) {
        step("order " + name, () -> send("a", "order", "pay", pay, "split", false));
        long[] next = {0};
        until("taxi " + name, () -> {
            poll();
            if (System.nanoTime() - next[0] > 1.3e9) {
                next[0] = System.nanoTime();
                shot(name + "_coming");
                LOG.info("SHOTS taxi {} | err '{}' ride {}", com.cityvehicles.ride.Taxis.debug(), st().getString("err"), st().getCompound("ride"));
            }
            return car() != null;
        }, 60, () -> {});
        server("near car", (lv, p) -> {
            for (var e : lv.getAllEntities()) if (e instanceof com.cityvehicles.entity.TaxiEntity b && b.isBoarding()) {
                var q = b.pose(1);
                LOG.info("SHOTS taxi stands {} blocks from me, mirror {}", String.format("%.1f", b.distanceTo(p)), b.mirror());
                at(p, Paths.exit(lv, q.local(b.side() * 1.2, 0, -0.4), q.right().scale(-b.side()), b.blockPosition(), List.of()), q.local(0, 1, 0));
            }
        });
        wait(1, () -> shot(name + "_door"));
        step("get in " + name, () -> mc.gameMode.interact(mc.player, car(), InteractionHand.MAIN_HAND));
        wait(0.8, () -> { shot(name + "_seated"); LOG.info("SHOTS {} seated {}", name, mc.player.getVehicle()); });
        if (name.equals("cafe") || name.equals("night")) for (int k = 0; k < 4; k++) {              // виды от третьего лица ещё на месте
            int n = k;
            step("view", () -> { mc.options.setCameraType(n < 2 ? CameraType.THIRD_PERSON_BACK : n == 2 || name.equals("night") ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON); if (n == 1) mc.player.setYRot(mc.player.getYRot() + 60); });
            wait(0.25, () -> shot(name + "_f5_" + n));
        }
        until("leave " + name, RideCam::active, 30, () -> { lastShot = 0; tripShots = 0; });
    }

    private int tripShots;

    private void cruise(String name, java.util.function.Supplier<BlockPos> to, double miss) {
        until("ride " + name, () -> {
            if (System.nanoTime() - lastShot > 0.95e9) {
                lastShot = System.nanoTime();
                shot(name);
                int seen = 0;
                for (var e : mc.level.entitiesForRendering()) if (e instanceof BusEntity b && !b.hidden && !b.isRemoved()) seen++;
                if (!name.equals("own") && !name.equals("visit") && (++tripShots == 1 || tripShots == 3 || tripShots == 9)) net.minecraft.client.KeyMapping.click(mc.options.keyTogglePerspective.getKey());
                LOG.info("SHOTS cam {} | {} | cars {}", RideCam.debug(), com.cityvehicles.ride.Taxis.debug(), seen);
            }
            return !RideCam.active();
        }, 60, () -> {});
        wait(1.6, () -> {
            shot(name + "_arrived");
            Vec3 p = mc.player.position();
            double d = p.distanceTo(Vec3.atBottomCenterOf(to.get()));
            LOG.info("SHOTS {} ended {} blocks from the place, riding {} view {}", name, String.format("%.1f", d), mc.player.isPassenger(), mc.options.getCameraType());
            if (d > miss || mc.player.isPassenger()) LOG.error("SHOTS FAILED wrong place after {}", name);
        });
        wait(3, () -> { shot(name + "_leaves"); mc.options.setCameraType(CameraType.FIRST_PERSON); });
    }

    private int placeId(String name) {
        for (var e : st().getList("places", 10)) if (((net.minecraft.nbt.CompoundTag) e).getString("name").equals(name)) return ((net.minecraft.nbt.CompoundTag) e).getInt("id");
        LOG.error("SHOTS FAILED no place {} in {}", name, st().getList("places", 10));
        return -1;
    }

    private void taxi() {
        world();
        BlockPos[] at = new BlockPos[4];
        server("street", (lv, p) -> {
            at[0] = s.o.offset(84, 0, 60 + 420);                             // табличка у дороги
            at[1] = s.o.offset(-6, 0, 260);                                  // поле без дороги
            at[2] = s.o.offset(82, 0, 60 + 300);                             // дом с кроватью
            at[3] = s.o.offset(0, 0, 14);
            s.put(at[0], CityVehicles.PLACE.get(), Direction.EAST);
            for (int i = 0; i < 2; i++) lv.setBlock(at[2].offset(-i, 0, 0), Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.WEST).setValue(net.minecraft.world.level.block.BedBlock.PART, i == 0 ? net.minecraft.world.level.block.state.properties.BedPart.FOOT : net.minecraft.world.level.block.state.properties.BedPart.HEAD), 2);
            p.getInventory().clearContent();
            p.teleportTo(lv, at[3].getX() + 0.5, at[3].getY(), at[3].getZ() + 0.5, 180, 30);
        });
        wait(2, () -> {});
        // асфальт ещё не отмечен
        server("not asphalt", (lv, p) -> {
            com.cityvehicles.ride.Taxis.act(p, msg("a", "add", "name", "Поле", "icon", 2, "shared", false));
            var d = com.cityvehicles.world.TaxiData.get(p.server);
            LOG.info("SHOTS places {} marked {}", d.places().size(), d.marked());
        });
        step("sync", () -> send("a", "sync", "full", true));
        wait(1, () -> LOG.info("SHOTS state {}", st()));
        // табличка: название в окне
        server("open sign", (lv, p) -> { p.teleportTo(lv, at[0].getX() + 2.5, at[0].getY(), at[0].getZ() + 0.5, 90, 10); });
        wait(2, () -> { shot("sign_new"); });
        server("open sign", (lv, p) -> com.cityvehicles.net.Net.openPlace(p, at[0], "Новое место", 0));
        wait(1, () -> {
            shot("gui_place");
            for (int i = 0; i < 20; i++) mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE, 0, 0);
            for (char c : "Кафе у моря".toCharArray()) mc.screen.charTyped(c, 0);
            ui(11 + 31 + 8, 72);
        });
        wait(0.4, () -> { shot("gui_place_typed"); mc.screen.onClose(); });
        wait(1.2, () -> shot("sign"));
        server("back", (lv, p) -> {
            p.teleportTo(lv, at[3].getX() + 0.5, at[3].getY(), at[3].getZ() + 0.5, 180, 30);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CityVehicles.ROUTE_SHEET.get()));
        });
        wait(1, () -> send("a", "sync", "full", true));
        wait(1, () -> {});
        quote("no asphalt marked", "place", () -> { return String.valueOf(placeId("Кафе у моря")); }, -1, -1, "");
        // Shift + ПКМ листом по дороге
        server("mark", (lv, p) -> {
            BlockPos b = s.o.offset(2, -1, 10);
            p.setShiftKeyDown(true);
            p.gameMode.useItemOn(p, lv, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(b).add(0, 0.5, 0), Direction.UP, b, false));
            p.setShiftKeyDown(false);
            LOG.info("SHOTS marked {}", com.cityvehicles.world.TaxiData.get(p.server).blocks());
            if (!com.cityvehicles.world.TaxiData.get(p.server).blocks().contains(Blocks.GRAY_CONCRETE)) LOG.error("SHOTS FAILED not marked");
        });
        wait(0.5, () -> shot("marked"));
        server("clear", (lv, p) -> p.getInventory().clearContent());
        // ждать, пока прошлый ответ «дороги нет» устареет, игрок не должен
        quote("cafe", "place", () -> String.valueOf(placeId("Кафе у моря")), 1, 1, "");
        hail("cafe", 0);
        cruise("cafe", () -> at[0], 9);
        step("rate", () -> send("a", "rate", "stars", 5, "tip", 0, "pay", 0));
        wait(0.8, () -> { shot("rated"); LOG.info("SHOTS after rate: {} {}", st().getInt("stars"), st().getCompound("after")); });
        // домой, за деньги
        server("bed", (lv, p) -> {
            p.setRespawnPosition(lv.dimension(), at[2].offset(-1, 0, 0), 0, false, false);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().add(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("city_coins", "bill_5")), 4));
            p.teleportTo(lv, at[3].getX() + 0.5, at[3].getY(), at[3].getZ() + 0.5, 180, 10);
            lv.setWeatherParameters(0, 6000, true, false);
        });
        wait(2, () -> {});
        quote("home", "home", () -> "", 1, 1, "");
        step("order and cancel", () -> send("a", "order", "pay", 1, "split", false));
        wait(2, () -> { LOG.info("SHOTS paid: wallet {} of 2000", Money.wallet(srv())); send("a", "cancel"); });
        wait(1, () -> { LOG.info("SHOTS cancelled: wallet {} (expect 2000)", Money.wallet(srv())); if (Money.wallet(srv()) != 2000) LOG.error("SHOTS FAILED refund"); });
        quote("home", "home", () -> "", 1, 1, "");
        hail("home", 1);
        cruise("home", () -> at[2], 9);
        step("tips", () -> send("a", "sync", "full", true));
        wait(1, () -> { var a = st().getCompound("after"); LOG.info("SHOTS after {}", a); if (a.getLong("tip1") <= 0 || a.getLong("tip2") <= a.getLong("tip1")) LOG.error("SHOTS FAILED tips"); });
        server("dry", (lv, p) -> { lv.setWeatherParameters(6000, 0, false, false); LOG.info("SHOTS wallet after {}", Money.wallet(p)); });
        // место без дороги: высаживаем прямо там; ночь, пропуск
        server("field", (lv, p) -> {
            var d = com.cityvehicles.world.TaxiData.get(p.server);
            d.add(p.getUUID(), "me", lv, at[1], false, "Дальнее поле", 2, false);
            p.setGameMode(GameType.CREATIVE);
            lv.setDayTime(18000);
            p.teleportTo(lv, at[3].getX() + 0.5, at[3].getY(), at[3].getZ() + 0.5, 180, 10);
        });
        wait(1, () -> send("a", "sync"));
        wait(1, () -> {});
        quote("field", "place", () -> String.valueOf(placeId("Дальнее поле")), 1, -1, "");
        hail("night", 0);
        cruise("night", () -> at[1], 9);
        server("back", (lv, p) -> { lv.setDayTime(13500); p.teleportTo(lv, at[3].getX() + 0.5, at[3].getY(), at[3].getZ() + 0.5, 180, 10); });
        wait(2, () -> {});
        quote("skip", "place", () -> String.valueOf(placeId("Кафе у моря")), 1, 1, "");
        hail("skip", 0);
        wait(1.5, () -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(new Net.Key(Net.KEY_SKIP, 0)));
        cruise("skip", () -> at[0], 9);
        // ошибки: слишком близко, кровать сломана, здесь нет дороги
        server("errors", (lv, p) -> { lv.setDayTime(5000); lv.setBlock(at[2], Blocks.AIR.defaultBlockState(), 2); lv.setBlock(at[2].offset(-1, 0, 0), Blocks.AIR.defaultBlockState(), 2); });
        quote("close", "place", () -> String.valueOf(placeId("Кафе у моря")), 1, 1, "close");
        quote("bed", "home", () -> "", 1, 1, "bed");
        server("grass", (lv, p) -> p.teleportTo(lv, at[1].getX() + 0.5, at[1].getY(), at[1].getZ() + 0.5, 180, 10));
        wait(6, () -> {});
        step("bed again", () -> send("a", "quote", "kind", "home", "id", ""));
        wait(5, () -> { send("a", "sync", "full", true); });
        wait(0.6, () -> { LOG.info("SHOTS bed from afar: {}", st().getCompound("quote")); if (!st().getCompound("quote").getString("bad").equals("bed")) LOG.error("SHOTS FAILED bed from afar"); });
        quote("grass", "place", () -> String.valueOf(placeId("Кафе у моря")), -1, 1, "");
        // вблизи: ищем дырки
        server("models", (lv, p) -> {
            for (var e : lv.getAllEntities()) if (e instanceof BusEntity) e.discard();
            double x = at[3].getX() + 0.5, z = s.o.getZ() + 7.5;
            var b = com.cityvehicles.entity.TaxiEntity.create(lv, new Track(List.of(new Vec3(x, s.o.getY(), z), new Vec3(x + 30, s.o.getY(), z))), 1.6, 0, "Тест");
            b.stopAt(1.6);
            lv.addFreshEntity(b);
            b.doors(true);
            p.teleportTo(lv, x, s.o.getY(), z + 5, 180, 10);
        });
        step("hud", () -> mc.options.hideGui = true);
        wait(2, () -> {});
        close("front", -1.6, 1.7, 4.2, 0, 1.0, 1);
        close("front_left", 2.4, 1.5, 3.6, 0, 0.9, 1);
        close("rear", 1.9, 1.9, -4.0, 0, 0.9, -1);
        close("door", -3.0, 1.6, -0.6, 0, 0.9, -0.6);
        close("door_in", -1.9, 1.3, -0.5, 0.4, 0.7, -0.9);
        close("inside", 0, 1.5, -1.0, 0, 1.2, 2);
        close("back_seat", 0.1, 1.5, 0.1, 0, 0.9, -1.8);
        close("driver", -0.5, 1.5, 0.9, 0.5, 1.2, 0.0);
        close("wheel", -2.2, 0.8, 2.3, -1.0, 0.4, 1.4);
        close("under", 2.4, 0.3, 0.3, -0.6, 0.35, -0.3);
        close("top", 2.3, 4.0, -3.2, 0, 1.6, 0);
        close("left_door", 2.5, 1.75, 0.5, 0.7, 1.05, -0.7);
        close("seat_base", -1.5, 1.6, -1.2, 0.1, 0.45, 0.2);
        close("roof_line", 5.5, 1.7, 1.5, 0, 1.3, 0);
        close("gap_front", -1.9, 1.5, 0.15, -1.0, 1.2, 0.05);                 // стыки двери в упор
        close("gap_back", 1.9, 1.5, -0.95, 1.0, 1.15, -0.95);
        close("sill", -2.0, 1.7, 0.6, -0.9, 0.2, -0.4);
        close("wipers", 0.4, 1.9, 3.0, 0.1, 1.25, 1.0);
        for (int seat : new int[] {0, 1, 2}) {                                   // как сидит игрок: со всех сторон, голова вверх и вниз
            server("ride it", (lv, p) -> { p.stopRiding(); p.setGameMode(GameType.CREATIVE); var c = (com.cityvehicles.entity.TaxiEntity) bus(lv); p.teleportTo(c.getX(), c.getY(), c.getZ()); c.reserve(p, seat); p.startRiding(c, true); });
            wait(0.8, () -> { mc.options.fov().set(50); mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); });
            for (float[] v : new float[][] {{0, 8}, {90, 8}, {-90, 8}, {150, 8}, {50, 60}, {20, -55}}) {
                step("turn", () -> { mc.player.setYRot(anyBus().getYRot() + v[0]); mc.player.setXRot(v[1]); mc.player.yHeadRot = mc.player.getYRot(); });
                wait(0.4, () -> shot("sit" + seat + "_" + (int) v[0] + "_" + (int) v[1]));
            }
            step("front", () -> { mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); mc.player.setYRot(anyBus().getYRot()); mc.player.setXRot(20); });
            wait(0.4, () -> shot("sit" + seat + "_front"));
            step("back to normal", () -> { mc.options.fov().set(70); mc.options.setCameraType(CameraType.FIRST_PERSON); });
        }
        server("off", (lv, p) -> p.stopRiding());
        step("hud", () -> mc.options.hideGui = false);
        server("solid", (lv, p) -> { p.setGameMode(GameType.SURVIVAL); at(p, bus(lv).pose(1).local(2.4, 0, 0.8), bus(lv).pose(1).local(0, 1, 0.4)); });
        wait(0.5, () -> mc.options.keyUp.setDown(true));
        wait(1.4, () -> mc.options.keyUp.setDown(false));
        server("pushed", (lv, p) -> {
            Vec3 d = p.position().subtract(bus(lv).position()), f = bus(lv).track().pose(1.6).forward();
            double side = Math.abs(d.x * f.z - d.z * f.x);
            LOG.info("SHOTS walked into the taxi: side {}", String.format("%.2f", side));
            if (side < 1.3) LOG.error("SHOTS FAILED walked through the taxi");
            p.setGameMode(GameType.CREATIVE);
        });
        // свои дорожные блоки: дорога сразу годится, отмечать ничего не надо
        server("own road", (lv, p) -> {
            for (var e : lv.getAllEntities()) if (e instanceof BusEntity) e.discard();
            BlockPos o = s.o.offset(-20, 0, 300);
            for (int x = 0; x < 70; x++) for (int z = 0; z < 7; z++) lv.setBlock(o.offset(x, -1, z), (z == 3 ? Blocks.WHITE_CONCRETE : Blocks.GRAY_CONCRETE).defaultBlockState(), 2);
            for (int x = 5; x < 20; x += 3) lv.setBlock(o.offset(x, 0, 3), Blocks.WHITE_CARPET.defaultBlockState(), 2);
            s.put(o.offset(26, 0, 8), CityVehicles.PLACE.get(), Direction.SOUTH);
            p.teleportTo(lv, o.getX() + 24.5, o.getY() + 2, o.getZ() + 11.5, 200, 25);
        });
        wait(2, () -> shot("own_road"));
        quote("own road", "place", () -> String.valueOf(placeId("Кафе у моря")), 1, 1, "");
        hail("own", 0);
        cruise("own", () -> at[0], 9);
        // четыре заняты — пятый ждёт
        server("queue", (lv, p) -> {
            for (var e : lv.getAllEntities()) if (e instanceof BusEntity) e.discard();
            p.teleportTo(lv, at[3].getX() + 0.5, at[3].getY(), at[3].getZ() + 0.5, 180, 10);
            for (int i = 0; i < 4; i++) {
                double z = s.o.getZ() + 24 + i * 6;
                var b = com.cityvehicles.entity.TaxiEntity.create(lv, new Track(List.of(new Vec3(s.o.getX() - 6, s.o.getY(), z), new Vec3(s.o.getX() + 14, s.o.getY(), z))), 1.6, 0, "Занято");
                b.stopAt(1.6);
                lv.addFreshEntity(b);
                Rides.ghost(b);
            }
        });
        wait(1.5, () -> {});
        quote("queue", "place", () -> String.valueOf(placeId("Кафе у моря")), 1, 1, "");
        step("order", () -> send("a", "order", "pay", 0, "split", false));
        wait(2, () -> { shot("queue"); LOG.info("SHOTS queue {}", com.cityvehicles.ride.Taxis.debug()); if (!com.cityvehicles.ride.Taxis.debug().startsWith("QUEUED")) LOG.error("SHOTS FAILED five taxis"); });
        server("free", (lv, p) -> { for (var e : lv.getAllEntities()) if (e instanceof com.cityvehicles.entity.TaxiEntity b && !b.isRemoved()) { b.discard(); break; } });
        wait(3, () -> { LOG.info("SHOTS after queue {}", com.cityvehicles.ride.Taxis.debug()); if (!com.cityvehicles.ride.Taxis.debug().startsWith("COMING")) LOG.error("SHOTS FAILED queue"); send("a", "cancel"); });
        // скорость
        server("bench", (lv, p) -> {
            for (var e : lv.getAllEntities()) if (e instanceof BusEntity) e.discard();
            p.teleportTo(lv, s.o.getX() + 20.5, s.o.getY() + 1, s.o.getZ() + 40.5, 0, 10);
            for (int x = 6; x < 36; x++) for (int z = 44; z < 80; z++) for (int y = 0; y < 9; y++) if (!lv.getBlockState(s.o.offset(x, y, z)).isAir()) lv.setBlock(s.o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2 | 16);
        });
        wait(3, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(3, () -> { measure = false; LOG.info("SHOTS bench empty: {} ms per frame", String.format("%.3f", cpuSum / 1e6 / Math.max(1, frames))); });
        server("taxis", (lv, p) -> {
            for (int i = 0; i < 4; i++) {
                double x = s.o.getX() + 8.5 + i * 7, z = s.o.getZ() + 50.5;
                var b = com.cityvehicles.entity.TaxiEntity.create(lv, new Track(List.of(new Vec3(x, s.o.getY(), z), new Vec3(x, s.o.getY(), z - 30))), 1.6, 0, "");
                b.stopAt(1.6);
                lv.addFreshEntity(b);
            }
        });
        wait(3, () -> { shot("taxis"); cpuSum = 0; frames = 0; measure = true; });
        wait(3, () -> { measure = false; LOG.info("SHOTS bench 4 taxis: {} ms per frame", String.format("%.3f", cpuSum / 1e6 / Math.max(1, frames))); });
        server("break", (lv, p) -> {
            int n = com.cityvehicles.world.TaxiData.get(p.server).places().size();
            lv.getChunk(at[0]);
            lv.destroyBlock(at[0].above(), false);
            int m = com.cityvehicles.world.TaxiData.get(p.server).places().size();
            LOG.info("SHOTS places {} then {} after breaking the sign", n, m);
            if (m != n - 1) LOG.error("SHOTS FAILED the place stayed");
        });
        for (int i = 0; i < 6; i++) {
            int k = i;
            server("hold", (lv, p) -> {
                p.teleportTo(lv, s.o.getX() + 20.5, s.o.getY(), s.o.getZ() + 14.5, 180, 4);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(k == 0 ? CityVehicles.PLACE_ITEM.get() : CityVehicles.ROUTE_SHEET.get()));
            });
            if (k < 3) wait(0.8, () -> shot("hand" + k));
        }
        step("done", () -> {
            LOG.info("SHOTS finished: {} shots", shots);
            mc.stop();
        });
    }

    // ------------------------------------------------------------------ настоящий сервер, двое игроков
    private void net() {
        until("joined", () -> mc.level != null && mc.player != null && mc.screen == null && mc.player.tickCount > 40, 300, () -> LOG.info("SHOTS joined as {}", mc.player.getName().getString()));
        until("bus", () -> near() != null, 240, () -> shot("net_bus"));
        sit();
        ridden("net_ride", () -> !RideCam.active());
        wait(3, () -> {
            shot("net_end");
            LOG.info("SHOTS net ended at {} riding {}", mc.player.position(), mc.player.isPassenger());
        });
        // обратно; Барсик посреди дороги выходит из игры и возвращается
        until("bus back", () -> near() != null, 120, () -> shot("back_bus"));
        sit();
        if (mc.getUser().getName().equals("Barsik")) {
            net.minecraft.client.multiplayer.ServerData[] sd = {null};
            wait(9, () -> {
                LOG.info("SHOTS leaving the game in the middle: {}", RideCam.debug());
                sd[0] = mc.getCurrentServer();
                mc.level.disconnect();
                mc.disconnect(new TitleScreen());
            });
            wait(4, () -> net.minecraft.client.gui.screens.ConnectScreen.startConnecting(new TitleScreen(), mc, net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(sd[0].ip), sd[0], false, null));
            until("again", () -> mc.level != null && mc.player != null && mc.screen == null && mc.player.tickCount > 40, 120, () -> {
                shot("back_rejoined");
                LOG.info("SHOTS rejoined at {} riding {} scene {} black {}", mc.player.position(), mc.player.isPassenger(), RideCam.active(), RideCam.debug());
            });
        } else {
            ridden("back_ride", () -> !RideCam.active());
            wait(3, () -> {
                shot("back_end");
                LOG.info("SHOTS back ended at {} riding {}", mc.player.position(), mc.player.isPassenger());
            });
        }
        netTaxi();
        netMetro();
        wait(4, () -> {
            LOG.info("SHOTS finished: {} shots", shots);
            mc.stop();
        });
    }

    private String mate() {
        for (var e : st().getList("friends", 10)) return ((net.minecraft.nbt.CompoundTag) e).getString("id");
        return "";
    }

    private int ask(String key) {
        for (var e : st().getList("friends", 10)) return ((net.minecraft.nbt.CompoundTag) e).getInt(key);
        return 0;
    }

    /** Мурзик едет в гости к Барсику, потом присылает такси за ним; едут вместе, цена поровну. */
    private void netTaxi() {
        boolean murzik = mc.getUser().getName().equals("Murzik");
        until("taxi stage", () -> mc.player != null && mc.player.getInventory().countItem(net.minecraft.world.item.Items.EMERALD) > 0, 300, () -> LOG.info("SHOTS taxi stage at {}", mc.player.position()));
        until("friend seen", () -> poll() && !mate().isEmpty(), 60, () -> {});
        wait(2, () -> {});
        if (murzik) {
            step("ask", () -> { LOG.info("SHOTS friends {}", st().getList("friends", 10)); send("a", "ask", "id", mate(), "fetch", false); });
            until("agreed", () -> poll() && ask("visit") == 2, 30, () -> LOG.info("SHOTS friend agreed"));
            quote("visit", "friend", this::mate, 1, 1, "");
            hailNet("visit");
            cruise("visit", () -> mc.level.players().stream().filter(q -> q != mc.player).findFirst().orElseThrow().blockPosition(), 14);
            step("rate", () -> send("a", "rate", "stars", 4, "tip", 1, "pay", 3));
            wait(3, () -> { LOG.info("SHOTS murzik wallet {}", st().getLong("wallet")); shot("visit_done"); });
        } else {
            until("asked", () -> poll() && !st().getList("asks", 10).isEmpty(), 60, () -> { shot("asked"); LOG.info("SHOTS asks {}", st().getList("asks", 10)); mc.player.connection.sendCommand("city_vehicles taxi yes Murzik"); });
            until("guest", () -> { poll(); return mc.level.players().stream().anyMatch(q -> q != mc.player && !q.isPassenger() && q.distanceTo(mc.player) < 20); }, 120, () -> LOG.info("SHOTS guest is here"));
            wait(3, () -> shot("guest"));
        }
        // теперь вместе: Мурзик заказывает на двоих, Барсик подсаживается
        if (murzik) {
            quote("together", "stop", () -> { for (var e : st().getList("stops", 10)) if (((net.minecraft.nbt.CompoundTag) e).getInt("far") > 100) return ((net.minecraft.nbt.CompoundTag) e).getInt("id") + ""; return "0"; }, 1, 1, "");
            step("order both", () -> send("a", "order", "pay", 3, "split", true));
            until("both car", () -> poll() && car() != null, 60, () -> {});
            wait(1.5, () -> mc.gameMode.interact(mc.player, car(), InteractionHand.MAIN_HAND));
            wait(3, () -> { shot("both_seated"); LOG.info("SHOTS seated with {}", mc.player.getVehicle() == null ? -1 : mc.player.getVehicle().getPassengers().size()); });
        } else {
            until("both car", () -> poll() && car() != null, 90, () -> {});
            for (int i = 0; i < 8; i++) wait(1, () -> { if (!mc.player.isPassenger() && car() != null) mc.gameMode.interact(mc.player, car(), InteractionHand.MAIN_HAND); });
        }
        until("both go", RideCam::active, 60, () -> lastShot = 0);
        ridden("both", () -> !RideCam.active());
        wait(3, () -> { shot("both_end"); send("a", "sync", "full", true); });
        wait(1.5, () -> LOG.info("SHOTS both ended at {} wallet {} riding {}", mc.player.position(), st().getLong("wallet"), mc.player.isPassenger()));
    }

    /** Вдвоём на метро: один поезд на двоих, у каждого своё место. */
    private void netMetro() {
        step("ready for metro", () -> mc.player.getInventory().selected = 8);
        until("metro ticket", () -> mc.player.getInventory().countItem(CityVehicles.TICKET.get()) > 0, 120, () -> LOG.info("SHOTS metro stage at {}", mc.player.position()));
        until("train", () -> near() != null, 60, () -> shot("metro_here"));
        sit();
        step("cars", () -> { int n = 0; for (BusEntity b : RideCam.bus().cars()) n += b.getPassengers().size(); LOG.info("SHOTS metro: cars {} passengers {}", RideCam.bus().cars().size(), n); if (n != 2) LOG.error("SHOTS FAILED metro passengers {}", n); });
        ridden("metro_ride", () -> !RideCam.active());
        wait(3, () -> { shot("metro_end"); LOG.info("SHOTS metro ended at {} riding {}", mc.player.position(), mc.player.isPassenger()); });
    }

    private void hailNet(String name) {
        step("order " + name, () -> send("a", "order", "pay", 3, "split", false));
        until("taxi " + name, () -> poll() && car() != null, 60, () -> shot(name + "_here"));
        wait(1, () -> mc.gameMode.interact(mc.player, car(), InteractionHand.MAIN_HAND));
        until("leave " + name, RideCam::active, 30, () -> lastShot = 0);
    }

    private void sit() {
        wait(mc.getUser().getName().equals("Murzik") ? 0.5 : 2.5, () -> {
            for (int i = 0; i < 9; i++) if (mc.player.getInventory().getItem(i).is(CityVehicles.TICKET.get())) mc.player.getInventory().selected = i;
            if (near() != null) mc.gameMode.interact(mc.player, near(), InteractionHand.MAIN_HAND);
            else LOG.error("SHOTS FAILED bus left without me");
        });
        wait(1, () -> shot("net_seated"));
        until("leave", RideCam::active, 60, () -> lastShot = 0);
    }

    private void ridden(String name, BooleanSupplier end) {
        until("ride", () -> {
            if (System.nanoTime() - lastShot > 2.2e9) {
                lastShot = System.nanoTime();
                shot(name);
                BusEntity b = RideCam.bus();
                LOG.info("SHOTS cam {} | with {} passengers", RideCam.debug(), b == null ? -1 : b.getPassengers().size());
            }
            return end.getAsBoolean();
        }, 120, () -> {});
    }

    private void view(String name, double x, double z, float yaw, float pitch, double sec) {
        server("tp " + name, (lv, p) -> p.teleportTo(lv, s.o.getX() + 0.5 + x, s.o.getY(), s.o.getZ() + 0.5 + z, yaw, pitch));
        wait(sec, () -> shot(name));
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
        if (watching && mc.level != null && mc.player != null) watch(e.getPartialTick().getGameTimeDeltaPartialTick(false));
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
            if (++fails < 4) return;                                         // одна неудача не мешает посмотреть остальное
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

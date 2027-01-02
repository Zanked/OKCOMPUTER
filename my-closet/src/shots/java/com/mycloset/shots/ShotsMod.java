package com.mycloset.shots;

import com.mycloset.MyCloset;
import com.mycloset.block.RackBlockEntity;
import com.mycloset.block.WideBlock;
import com.mycloset.money.Money;
import com.mycloset.wear.Cloth;
import com.mycloset.wear.Outfit;
import com.mycloset.net.Net;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.CameraType;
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

/** Проверка в настоящей игре: строит магазин, примеряет, покупает, смотрится в зеркало. */
@Mod(value = "my_closet_shots", dist = Dist.CLIENT)
public class ShotsMod {
    private static final Logger LOG = LogUtils.getLogger();
    private record Step(String name, BooleanSupplier when, double max, Runnable run) {}
    private interface OnServer { void run(ServerLevel lv, ServerPlayer p) throws Exception; }

    private final Minecraft mc = Minecraft.getInstance();
    private final Deque<Step> steps = new ArrayDeque<>();
    private long stepAt = System.nanoTime(), cpu0, cpuSum;
    private int shots, frames, fails;
    private boolean measure, failed;
    private Shop s;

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
        server("shop", (lv, p) -> {
            lv.setDayTime(6000);
            s = new Shop(lv, new BlockPos(8, lv.getMinBuildHeight() + 4, 8));
            s.build();
            p.teleportTo(lv, s.o.getX() + 0.5, s.o.getY(), s.o.getZ() + 5.5, 180, 8);
            int own = 0;
            for (var r : lv.getServer().getRecipeManager().getRecipes()) if (r.id().getNamespace().equals("my_closet")) own++;
            LOG.info("SHOTS recipes {} of 133, cash {}, today {}", own, Money.cash(), Cloth.today(lv.getDayTime()));
            if (own != 133) LOG.error("SHOTS FAILED recipes");
        });
        wait(4, () -> shot("shop"));
        // вешалка: издалека, рядом, каждое место
        cam("rack_far", 0, 1.62, 8.5, 0, 1.1, 0, s -> s.rack);
        wait(0.5, () -> { if (rackAwake()) LOG.error("SHOTS FAILED the rack is awake far away"); });
        cam("rack_side", 1.9, 1.4, 1.5, 0, 1.2, 0, s -> s.rack);
        for (int i = 0; i < 9; i++) {
            int k = i;
            double x = i < 6 ? (-11.5 + i * 4.6) / 16 : (-9.2 + (i - 6) * 9.2) / 16;
            look(0, 1.62, 1.75, x, i < 6 ? 1.35 : 0.55, 0.2, s -> s.rack);
            wait(0.9, () -> { aim("rack", 0, k); if (k == 0 || k == 3 || k == 4 || k > 6) shot("rack_" + k); });
        }
        look(-0.3, 1.62, -1.7, 0.2, 1.35, -0.2, s -> s.rack);
        wait(0.8, () -> shot("rack_back"));
        // примерка: верх, низ, капюшон
        for (int i : new int[]{2, 3, 7}) {
            double x = i < 6 ? (-11.5 + i * 4.6) / 16 : (-9.2 + (i - 6) * 9.2) / 16;
            look(0, 1.62, 1.75, x, i < 6 ? 1.35 : 0.55, 0.2, s -> s.rack);
            wait(0.6, this::use);
            wait(0.6, () -> { LOG.info("SHOTS trial {}", wearing()); });
        }
        step("trying", () -> { if (wear() == null || Arrays.stream(wear().trial()).filter(t -> t >= 0).count() != 3) LOG.error("SHOTS FAILED trial"); shot("rack_taken"); });
        // зеркало
        look(0, 1.62, 2.4, 0, 1.2, -0.4, s -> s.mirror);
        wait(2.6, () -> shot("mirror"));
        look(0.2, 1.62, 1.6, 0.0, 1.0, -0.4, s -> s.mirror);
        wait(0.6, () -> shot("mirror_close"));
        for (int i = 0; i < 3; i++) {
            look(0, 1.62, 2.2, 0.62, 1.2, -0.42, s -> s.mirror);
            wait(0.5, this::use);
            int k = i;
            if (i == 0) wait(0.08, () -> shot("mirror_slide"));
            wait(0.8, () -> { shot("mirror_right" + k); LOG.info("SHOTS mirror trial {}", wearing()); });
        }
        look(0, 1.62, 2.2, 0.0, 1.62, -0.42, s -> s.mirror);
        wait(0.6, () -> { aim("mirror head", 2, 0); use(); });
        wait(0.8, () -> { shot("mirror_no_hood"); LOG.info("SHOTS without the hood {}", wearing()); });
        look(1.6, 1.62, 2.4, 0.4, 1.2, -0.42, s -> s.mirror);
        wait(0.6, () -> shot("mirror_angle"));
        // продавщица
        cam("seller", 0.1, 1.62, 1.9, 0.1, 1.25, -0.8, s -> s.counter);
        cam("seller_wave", -1.4, 1.62, 1.6, 0, 1.2, -0.8, s -> s.counter);
        look(0.2, 1.62, 1.6, 0.0, 1.38, 0.1, s -> s.counter);
        wait(2.5, () -> shot("receipt"));
        look(0.2, 1.62, 1.5, 0.33, 1.25, -0.3, s -> s.counter);
        wait(0.5, () -> { aim("day", 3, 0); use(); });
        wait(3, () -> { shot("day"); LOG.info("SHOTS outfit of the day {}", wearing()); });
        cam("seller_side", 2.3, 1.7, 0.1, 0, 1.2, -0.7, s -> s.counter);
        cam("seller_back", -0.6, 1.9, -2.6, 0, 1.1, -0.8, s -> s.counter);
        // денег нет — отказ, есть — куплено
        server("survival", (lv, p) -> { p.setGameMode(GameType.SURVIVAL); p.getInventory().clearContent(); });
        look(0, 1.62, 1.7, -0.3, 0.9, 0.4, s -> s.counter);
        wait(0.6, () -> { aim("pay", 4, 0); use(); });
        wait(0.6, () -> { shot("poor"); if (wear().worn()[1] >= 0) LOG.error("SHOTS FAILED got it for free"); });
        server("money", (lv, p) -> {
            if (Money.cash()) p.getInventory().add(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("city_coins", "bill_50")), 2));
            else p.getInventory().add(new ItemStack(Items.EMERALD, 20));
        });
        wait(0.5, this::use);
        wait(0.35, () -> shot("paid"));
        wait(1, () -> { LOG.info("SHOTS bought {}", wearing()); if (wear().worn()[0] < 0 || wear().worn()[1] < 0 || wear().worn()[2] < 0 || wear().trial()[1] != -1) LOG.error("SHOTS FAILED not bought"); });
        server("wallet", (lv, p) -> LOG.info("SHOTS wallet {}", Money.wallet(p)));
        // вид со стороны и от первого лица
        server("creative", (lv, p) -> { p.setGameMode(GameType.CREATIVE); p.getInventory().clearContent(); p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET)); p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE)); p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS)); p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS)); });
        look(3, 1.62, 4, 3, 1.4, 0, s -> s.counter);
        wait(0.6, () -> shot("sleeve"));
        for (int set = 0; set < Cloth.SETS.length; set++) {
            int k = set;
            server("wear " + set, (lv, p) -> { Outfit o = p.getData(MyCloset.OUTFIT); for (int i = 0; i < 3; i++) o.worn[i] = new Cloth(k, i).stack(); com.mycloset.wear.Wardrobe.send(p); });
            wait(0.4, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
            wait(0.4, () -> shot("front" + k));
            step("back", () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            wait(0.3, () -> shot("back" + k));
        }
        step("run", () -> { mc.player.setYRot(180); mc.options.keyUp.setDown(true); });
        wait(0.5, () -> shot("walk"));
        step("sneak", () -> { mc.options.keyUp.setDown(false); mc.options.keyShift.setDown(true); });
        wait(0.6, () -> { shot("sneak"); mc.options.keyShift.setDown(false); });
        wait(0.4, () -> mc.options.keyShift.setDown(true));
        wait(0.4, () -> key(79));
        wait(0.6, () -> { shot("hood_off"); if (wear().hood()) LOG.error("SHOTS FAILED hood key"); key(79); });
        wait(0.4, () -> mc.options.keyShift.setDown(false));
        wait(0.4, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        closet();
        satchel();
        skirts();
        // дома: прилавок убрали, вешалка пустая
        server("home", (lv, p) -> { lv.destroyBlock(s.counter, false); });
        look(0, 1.62, 1.75, -11.5 / 16, 1.35, 0.2, s -> s.rack);
        wait(1.4, () -> { shot("home_empty"); use(); });
        look(0, 1.62, 1.75, 0, 0.55, 0.2, s -> s.rack);
        wait(0.6, this::use);
        look(0, 1.62, 1.75, -11.5 / 16, 1.35, 0.2, s -> s.rack);
        wait(0.9, () -> { shot("home_hung"); LOG.info("SHOTS after hanging {}", wearing()); if (wear().worn()[1] >= 0 || wear().worn()[0] >= 0) LOG.error("SHOTS FAILED hanging at home"); use(); });
        wait(0.6, () -> { LOG.info("SHOTS taken back {}", wearing()); if (wear().worn()[1] < 0) LOG.error("SHOTS FAILED taking at home"); });
        look(0, 1.62, 2.2, 0, 1.32, -0.4, s -> s.mirror);
        wait(2, () -> { shot("home_mirror"); use(); });
        wait(0.6, () -> { LOG.info("SHOTS undressed at the mirror {}", wearing()); if (wear().worn()[1] >= 0) LOG.error("SHOTS FAILED undressing"); });
        // уход из магазина с примеркой
        server("back to the shop", (lv, p) -> s.put(MyCloset.COUNTER.get(), s.counter, net.minecraft.core.Direction.SOUTH));
        look(0, 1.62, 1.75, -11.5 / 16, 1.35, 0.2, s -> s.rack);
        wait(1.2, this::use);
        wait(0.5, () -> { LOG.info("SHOTS trying again {}", wearing()); if (wear().trial()[1] < 0) LOG.error("SHOTS FAILED second trial"); });
        server("away", (lv, p) -> p.teleportTo(lv, s.o.getX() + 0.5, s.o.getY(), s.o.getZ() + 34, 180, 5));
        wait(1.5, () -> { shot("left"); if (wear().trial()[1] >= 0) LOG.error("SHOTS FAILED stole it"); });
        // все стороны света, ломается целиком, выпадает одно
        server("four sides", (lv, p) -> {
            s.fill(12, 0, 12, 40, 3, 40, Blocks.AIR);
            int i = 0;
            for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                s.put(MyCloset.RACK.get(), s.o.offset(22 + d.getStepX() * 4, 0, 24 + d.getStepZ() * 4), d);
                s.put(MyCloset.MIRROR.get(), s.o.offset(33 + d.getStepX() * 3, 0, 24 + d.getStepZ() * 3), d);
                s.put(MyCloset.COUNTER.get(), s.o.offset(22 + d.getStepX() * 9, 0, 24 + d.getStepZ() * 9), d);
            }
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(lv, s.o.getX() + 27, s.o.getY() + 7, s.o.getZ() + 41, 180, 32);
        });
        wait(3, () -> shot("four_sides"));
        server("closer", (lv, p) -> p.teleportTo(lv, s.o.getX() + 22.5, s.o.getY() + 3, s.o.getZ() + 34, 180, 20));
        wait(1, () -> shot("four_sides2"));
        server("break", (lv, p) -> {
            BlockPos r = s.o.offset(22 + 4, 0, 24);
            for (int part = 0; part < 4; part++) {
                s.put(MyCloset.RACK.get(), r, net.minecraft.core.Direction.EAST);
                BlockPos hit = part == 0 ? r : part == 1 ? r.north() : part == 2 ? r.above() : r.north().above();
                p.setGameMode(GameType.SURVIVAL);
                p.gameMode.destroyBlock(hit);
                int left = 0, drops = 0;
                for (BlockPos q : new BlockPos[]{r, r.north(), r.above(), r.north().above()}) if (!lv.getBlockState(q).isAir()) left++;
                for (var e : lv.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(r).inflate(5))) { drops += e.getItem().getCount(); e.discard(); }
                LOG.info("SHOTS broke part {}: left {} drops {}", part, left, drops);
                if (left != 0 || drops != 1) LOG.error("SHOTS FAILED breaking part {}", part);
            }
            p.setGameMode(GameType.CREATIVE);
        });
        // ночь
        server("night", (lv, p) -> { lv.setDayTime(18000); p.teleportTo(lv, s.o.getX() + 23.0, s.o.getY(), s.o.getZ() + 36, 180, 5); });
        wait(1.5, () -> shot("night"));
        // скорость: сорок вешалок издалека и одна живая рядом, десять продавщиц
        server("many", (lv, p) -> { lv.setDayTime(6000); s.fill(12, 0, 12, 40, 3, 40, Blocks.AIR); p.teleportTo(lv, s.o.getX() + 26, s.o.getY() + 1, s.o.getZ() + 40, 180, 12); });
        bench("empty");
        server("forty racks", (lv, p) -> { for (int i = 0; i < 40; i++) s.put(MyCloset.RACK.get(), s.o.offset(14 + i % 8 * 3, 0, 12 + i / 8 * 4), net.minecraft.core.Direction.SOUTH); s.put(MyCloset.COUNTER.get(), s.o.offset(26, 0, 9), net.minecraft.core.Direction.SOUTH); });
        bench("forty racks");
        server("ten sellers", (lv, p) -> { s.fill(12, 0, 8, 40, 3, 40, Blocks.AIR); for (int i = 0; i < 10; i++) s.put(MyCloset.COUNTER.get(), s.o.offset(16 + i % 5 * 4, 0, 22 + i / 5 * 5), net.minecraft.core.Direction.SOUTH); });
        bench("ten sellers");
        server("mirror", (lv, p) -> { s.fill(12, 0, 8, 40, 3, 40, Blocks.AIR); s.put(MyCloset.MIRROR.get(), s.o.offset(25, 0, 30), net.minecraft.core.Direction.SOUTH); s.put(MyCloset.COUNTER.get(), s.o.offset(30, 0, 24), net.minecraft.core.Direction.SOUTH); p.teleportTo(lv, s.o.getX() + 26, s.o.getY(), s.o.getZ() + 32.6, 180, 10); });
        bench("mirror");
        step("end", () -> { LOG.info("SHOTS finished, {} pictures, {} failures", shots, fails); mc.stop(); });
    }

    // ---------------------------------------------------------------- переодевание на клавишу
    private void closet() {
        server("bag", (lv, p) -> {
            p.getInventory().clearContent();
            for (int i : new int[]{16, 17, 15, 19, 20, 18, 22, 1}) p.getInventory().add(Cloth.of(i).stack());
            Outfit o = p.getData(MyCloset.OUTFIT);
            for (int i = 0; i < 3; i++) o.worn[i] = new Cloth(7, i).stack();
            o.hood = true;
            com.mycloset.wear.Wardrobe.send(p);
            p.teleportTo(lv, s.o.getX() + 0.5, s.o.getY(), s.o.getZ() + 2.5, 140, 20);
        });
        wait(0.6, () -> key(79));
        wait(0.2, () -> shot("closet_opening"));
        wait(1.4, () -> { point(0.02, 0.97); });
        wait(0.4, () -> shot("closet"));
        step("over the hat", () -> pointAt(0));
        wait(0.5, () -> { shot("closet_garment"); LOG.info("SHOTS closet hover {}", get("Closet", "hover") != null); click(); });
        wait(0.12, () -> shot("closet_fly"));
        wait(1, () -> { shot("closet_worn"); LOG.info("SHOTS closet put on {}", wearing()); if (wear().worn()[1] != 16) LOG.error("SHOTS FAILED closet put on"); if (items() != 8) LOG.error("SHOTS FAILED lost clothes {}", items()); point(0.5, 0.62); });
        wait(0.5, () -> { LOG.info("SHOTS closet part {}", get("Closet", "hoverPart")); shot("closet_body"); click(); });
        wait(1, () -> { shot("closet_undressed"); LOG.info("SHOTS closet took off {}", wearing()); if (wear().worn()[1] >= 0 || items() != 9) LOG.error("SHOTS FAILED closet take off {}", items()); });
        step("same key", () -> mc.screen.keyPressed(79, 0, 0));
        wait(1, () -> { shot("closet_closed"); if (mc.screen != null || mc.options.getCameraType() != CameraType.FIRST_PERSON || Math.abs(net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot() - 140)) > 1) LOG.error("SHOTS FAILED closet did not close: {} {} {}", mc.screen, mc.options.getCameraType(), mc.player.getYRot()); });
        // много вещей, тесный угол, ночь
        server("full bag", (lv, p) -> { p.getInventory().clearContent(); for (int i = 0; i < 24; i++) p.getInventory().add(Cloth.of(i).stack()); p.teleportTo(lv, s.o.getX() - 5.4, s.o.getY(), s.o.getZ() + 6.4, 60, -10); });
        wait(0.8, () -> key(79));
        wait(1.8, () -> { point(0.02, 0.97); shot("closet_full"); mc.screen.mouseScrolled(0, 0, 0, -1); });
        wait(1.2, () -> { shot("closet_page2"); cpuSum = 0; frames = 0; measure = true; });
        wait(3, () -> { measure = false; LOG.info(String.format("SHOTS bench closet: %.3f ms per frame, %d frames", cpuSum / 1e6 / Math.max(1, frames), frames)); mc.screen.onClose(); });
        server("empty bag", (lv, p) -> p.getInventory().clearContent());
        wait(0.8, () -> key(79));
        wait(1.5, () -> { shot("closet_empty"); mc.screen.onClose(); });
        server("as before", (lv, p) -> { Outfit o = p.getData(MyCloset.OUTFIT); for (int i = 0; i < 3; i++) o.worn[i] = new Cloth(4, i).stack(); com.mycloset.wear.Wardrobe.send(p); });
        wait(0.8, () -> {});
    }

    // ---------------------------------------------------------------- рюкзак
    private void bagOn(net.minecraft.server.level.ServerPlayer p, int n, boolean things) {
        Outfit o = p.getData(MyCloset.OUTFIT);
        ItemStack b = Cloth.bag(n).stack();
        if (things) b.set(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.List.of(new ItemStack(Items.APPLE, 10), new ItemStack(Items.BOOK, 3), ItemStack.EMPTY, new ItemStack(Blocks.GRASS_BLOCK, 64), new ItemStack(Items.IRON_SWORD))));
        o.worn[3] = b;
        com.mycloset.wear.Wardrobe.send(p);
    }

    /** Все вещи игрока вместе с рюкзаком: ничего не должно пропасть и размножиться. */
    private static int sum(net.minecraft.server.level.ServerPlayer p) {
        int[] n = {0};
        for (int i = 0; i < 41; i++) n[0] += p.getInventory().getItem(i).getCount();
        p.getData(MyCloset.OUTFIT).worn[3].getOrDefault(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.EMPTY).nonEmptyStream().forEach(t -> n[0] += t.getCount());
        return n[0];
    }

    private void slot(int i) {
        double x = i < 18 ? 1.22 + (i % 6 - 2.5) * 0.235 : -1.38 + ((i - 18) % 9 - 4) * 0.235, y = i < 18 ? 0.92 - i / 6 * 0.235 : i - 18 < 9 ? -0.36 : 0.60 - (i - 18) / 9 * 0.235, a = (double) mc.getWindow().getScreenWidth() / mc.getWindow().getScreenHeight(), s = Math.min(1, 1.4 * a / 2.5);
        point(0.5 + x * s / (2.8 * a), 0.5 - y * s / 2.8);
    }

    /** Юбки и подолы на бегу, прокрутка вешалки. */
    private void skirts() {
        for (int set : new int[]{8, 17, 18, 20, 32, 33, 35}) {
            server("run " + set, (lv, p) -> { Outfit o = p.getData(MyCloset.OUTFIT); for (int i = 0; i < 3; i++) o.worn[i] = new Cloth(set, i).stack(); com.mycloset.wear.Wardrobe.send(p); p.teleportTo(lv, s.o.getX() + 0.5, s.o.getY(), s.o.getZ() + 5, 180, 12); });
            wait(0.5, () -> { mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); mc.options.keyUp.setDown(true); });
            wait(0.55, () -> shot("run_back" + set));
            wait(0.2, () -> { shot("run_back_b" + set); mc.options.keyUp.setDown(false); mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); mc.options.keyDown.setDown(true); });
            wait(0.5, () -> shot("run_front" + set));
            wait(0.2, () -> { mc.options.keyDown.setDown(false); mc.options.setCameraType(CameraType.FIRST_PERSON); });
        }
        look(0, 1.62, 1.75, -11.5 / 16, 1.35, 0.2, s -> s.rack);
        for (int i = 0; i < 5; i++) {
            int k = i;
            wait(0.5, () -> { if (!net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent(0, -1, false, false, false, 0, 0)).isCanceled()) LOG.error("SHOTS FAILED wheel"); });
            if (i == 0) wait(0.12, () -> shot("rack_slide"));
            wait(0.7, () -> shot("rack_page" + k));
        }
    }

    private void satchel() {
        for (int n = 0; n < 13; n++) {
            int k = n;
            server("bag " + n, (lv, p) -> { bagOn(p, k, false); p.teleportTo(lv, s.o.getX() + 3.5, s.o.getY(), s.o.getZ() + 1.5, 90, 12); });
            wait(0.4, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            wait(0.4, () -> shot("bag_back" + k));
            if (n == 0 || n == 3) {
                step("front", () -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
                wait(0.3, () -> shot("bag_front" + k));
            }
        }
        step("run", () -> { mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); mc.options.keyUp.setDown(true); });
        wait(0.5, () -> { shot("bag_walk"); mc.options.keyUp.setDown(false); mc.options.setCameraType(CameraType.FIRST_PERSON); });
        int[] all = {0};
        server("things", (lv, p) -> {
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            bagOn(p, 0, true);
            p.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 7));
            p.getInventory().setItem(1, new ItemStack(Items.APPLE, 60));
            ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
            pick.setDamageValue(900);
            p.getInventory().setItem(2, pick);
            p.getInventory().setItem(9, new ItemStack(Blocks.STONE, 33));
            p.getInventory().setItem(20, Cloth.bag(6).stack());
            p.getInventory().setItem(21, new ItemStack(Items.SHULKER_BOX));
            p.getInventory().setItem(30, new ItemStack(Items.WAXED_OXIDIZED_CUT_COPPER_STAIRS, 12));
            all[0] = sum(p);
            p.teleportTo(lv, s.o.getX() + 0.5, s.o.getY(), s.o.getZ() + 4.5, 180, 5);
        });
        wait(0.8, () -> { point(0.02, 0.97); key(66); });
        wait(0.35, () -> shot("bag_opening"));
        wait(1.2, () -> { shot("bag_open"); LOG.info("SHOTS bag holds {}", ((java.util.List<?>) get("Satchel", "items")).stream().filter(t -> !((ItemStack) t).isEmpty()).count()); slot(19); });
        wait(0.4, () -> { shot("bag_hover"); click(); });                     // 60 яблок к десяти: 54 к ним, 6 на новое место
        wait(0.12, () -> shot("bag_fly"));
        wait(0.6, () -> slot(48));
        wait(0.4, () -> { shot("bag_long_name"); mc.screen.mouseClicked(0, 0, 1); });
        wait(0.4, () -> slot(38));
        wait(0.3, () -> { shot("bag_in_bag"); click(); });
        wait(0.3, () -> slot(39));
        wait(0.3, this::click);
        wait(0.3, () -> slot(3));
        wait(0.3, this::click);
        wait(0.6, () -> { shot("bag_moved"); });
        server("count", (lv, p) -> {
            int now = sum(p);
            var in = p.getData(MyCloset.OUTFIT).worn[3].get(net.minecraft.core.component.DataComponents.CONTAINER);
            LOG.info("SHOTS bag sum {} of {}: {}", now, all[0], in.nonEmptyStream().toList());
            if (now != all[0]) LOG.error("SHOTS FAILED things lost or doubled");
            if (in.nonEmptyStream().anyMatch(t -> t.is(Items.SHULKER_BOX) || Cloth.index(t) >= 0 || t.is(Items.GRASS_BLOCK)) || in.nonEmptyStream().filter(t -> t.is(Items.APPLE)).mapToInt(ItemStack::getCount).sum() != 70) LOG.error("SHOTS FAILED wrong things in the bag");
        });
        step("off", () -> point(0.5 + 1.22 / (2.8 * 16 / 9), 0.5 + 0.1 / 2.8));
        wait(0.4, () -> { shot("bag_self"); click(); });
        wait(0.8, () -> { if (mc.screen != null || wear().worn()[3] >= 0) LOG.error("SHOTS FAILED bag did not come off"); shot("bag_off"); });
        server("count again", (lv, p) -> {
            for (int i = 0; i < 36; i++) if (Cloth.index(p.getInventory().getItem(i)) == Cloth.bag(0).index()) {
                var in = p.getInventory().getItem(i).get(net.minecraft.core.component.DataComponents.CONTAINER);
                if (in == null || in.nonEmptyStream().filter(t -> t.is(Items.APPLE)).count() != 2) LOG.error("SHOTS FAILED the bag came off empty");
            }
            p.setGameMode(GameType.CREATIVE);
            p.getInventory().clearContent();
            for (int i = 0; i < 18; i++) p.getInventory().setItem(i, new ItemStack(Items.STICK, i + 1));
            bagOn(p, 6, true);
        });
        wait(0.6, () -> { point(0.02, 0.97); key(66); });
        wait(1.4, () -> { shot("bag_kitty_open"); cpuSum = 0; frames = 0; measure = true; });
        wait(3, () -> { measure = false; LOG.info(String.format("SHOTS bench bag: %.3f ms per frame, %d frames", cpuSum / 1e6 / Math.max(1, frames), frames)); mc.screen.onClose(); });
        look(0, 1.62, 1.75, (-11.5 + 4 * 4.6) / 16, 1.35, 0.2, s -> s.rack);
        wait(1, () -> shot("bag_rack"));
        step("try", this::use);
        wait(0.6, () -> { LOG.info("SHOTS trying a bag {}", wearing()); if (wear().trial()[3] < 0) LOG.error("SHOTS FAILED bag trial"); });
        look(0, 1.62, 2.2, 0.0, 1.32, -0.42, s -> s.mirror);
        wait(2.4, () -> shot("bag_mirror"));
        look(0.2, 1.62, 1.6, 0.0, 1.38, 0.1, s -> s.counter);
        wait(2.2, () -> { shot("bag_receipt"); key(66); });
        wait(0.5, () -> { if (mc.screen != null) LOG.error("SHOTS FAILED opened a bag that is not paid for"); });
        server("no bag", (lv, p) -> { Outfit o = p.getData(MyCloset.OUTFIT); o.clearTrial(); o.worn[3] = ItemStack.EMPTY; p.getInventory().clearContent(); com.mycloset.wear.Wardrobe.send(p); });
        wait(0.4, () -> {});
    }

    private int items() { int n = 0; for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) if (Cloth.index(mc.player.getInventory().getItem(i)) >= 0) n++; return n; }

    /** Мышка в доле экрана. */
    private void point(double x, double y) {
        try {
            for (String n : new String[]{"xpos", "ypos"}) {
                Field f = net.minecraft.client.MouseHandler.class.getDeclaredField(n);
                f.setAccessible(true);
                f.setDouble(mc.mouseHandler, n.equals("xpos") ? x * mc.getWindow().getScreenWidth() : y * mc.getWindow().getScreenHeight());
            }
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    /** Навести на вещь по счёту: первая висит справа сверху. */
    private void pointAt(int i) { point(0.5 + 1.14 / 2 / (Math.tan(Math.toRadians(35)) * 3.05) * mc.getWindow().getScreenHeight() / mc.getWindow().getScreenWidth(), 0.5); }
    private void click() { mc.screen.mouseClicked(0, 0, 0); }

    private void bench(String name) {
        wait(3, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(4, () -> { measure = false; LOG.info(String.format("SHOTS bench %s: %.3f ms per frame, %d frames", name, cpuSum / 1e6 / Math.max(1, frames), frames)); shot("bench_" + name.replace(' ', '_')); });
    }

    // ---------------------------------------------------------------- сервер на двоих
    private void net() {
        boolean m = mc.getUser().getName().equals("Murzik");
        until("world", () -> mc.level != null && mc.player != null && mc.screen == null, 300, () -> {});
        until("friend", () -> mc.level.players().size() > 1, 300, () -> {});
        wait(3, () -> shot("start"));
        if (m) {
            step("look", () -> { mc.player.setYRot(90); mc.player.setXRot(22); });
            wait(1.5, () -> { LOG.info("SHOTS Murzik {}", wearing()); if (wear() == null || wear().worn()[1] < 0) LOG.error("SHOTS FAILED no clothes on Murzik"); });
            wait(8, () -> mc.options.keyShift.setDown(true));
            wait(0.5, () -> key(79));
            wait(0.5, () -> mc.options.keyShift.setDown(false));
            wait(20, () -> {});
        } else {
            wait(1, () -> { shot("friend_dressed"); LOG.info("SHOTS Barsik sees {}", friend()); if (friend() == null || friend().worn()[1] < 0) LOG.error("SHOTS FAILED the friend is naked"); });
            wait(14, () -> { shot("friend_no_hood"); LOG.info("SHOTS hood of the friend {}", friend().hood()); if (friend().hood()) LOG.error("SHOTS FAILED the hood did not sync"); });
            wait(2, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
            wait(1, () -> shot("slim"));
        }
        wait(3, () -> { LOG.info("SHOTS finished, {} pictures, {} failures", shots, fails); mc.stop(); });
    }

    private Net.Wear friend() { for (var p : mc.level.players()) if (p != mc.player) return wearOf(p.getId()); return null; }

    // ---------------------------------------------------------------- помощники
    private interface Where { BlockPos at(Shop s); }

    private Object get(String cls, String field) { try { Field f = Class.forName("com.mycloset.client." + cls).getDeclaredField(field); f.setAccessible(true); return f.get(null); } catch (Exception e) { throw new IllegalStateException(e); } }
    private Net.Wear wearOf(int id) { return (Net.Wear) ((java.util.Map<?, ?>) get("ClientOutfits", "ALL")).get(id); }
    private Net.Wear wear() { return mc.player == null ? null : show(wearOf(mc.player.getId())); }
    private static Net.Wear show(Net.Wear v) { return v; }
    private String wearing() { Net.Wear v = wear(); return v == null ? "nothing" : Arrays.toString(v.worn()) + " trying " + Arrays.toString(v.trial()) + (v.hood() ? "" : " no hood"); }
    private boolean rackAwake() { return mc.level.getBlockEntity(s.rack) instanceof RackBlockEntity r && r.awake; }
    private void use() { KeyMapping.click(mc.options.keyUse.getKey()); }
    private void key(int code) { KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(code, 0)); }

    private void aim(String name, int what, int arg) {
        int w = (int) get("Aim", "what"), a = (int) get("Aim", "arg");
        LOG.info("SHOTS aim {}: {} {} hit {}", name, w, a, mc.hitResult == null ? null : mc.hitResult.getType());
        if (w != what || a != arg) LOG.error("SHOTS FAILED aim {}: {} {} instead of {} {}", name, w, a, what, arg);
    }

    /** Встать у мебели (в её осях) глазами в точку и посмотреть в другую. */
    private void look(double x, double y, double z, double tx, double ty, double tz, Where w) {
        server("look", (lv, p) -> {
            BlockPos m = w.at(s);
            var st = lv.getBlockState(m);
            Vec3 a = WideBlock.world(st, m, x, y, z), d = WideBlock.world(st, m, tx, ty, tz).subtract(a);
            boolean fly = y > 1.63 || y < 1.6;
            p.getAbilities().flying = fly;
            p.onUpdateAbilities();
            p.teleportTo(lv, a.x, a.y - 1.62, a.z, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
        });
    }

    private void cam(String name, double x, double y, double z, double tx, double ty, double tz, Where w) {
        look(x, y, z, tx, ty, tz, w);
        wait(0.9, () -> shot(name));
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

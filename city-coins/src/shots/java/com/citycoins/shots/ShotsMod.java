package com.citycoins.shots;

import com.citycoins.CityCoins;
import com.citycoins.bank.AtmNet;
import com.citycoins.bank.Bank;
import com.citycoins.bank.Fx;
import com.citycoins.bank.VendNet;
import com.citycoins.block.TallBlock;
import com.citycoins.block.VendingBlockEntity;
import com.citycoins.client.AtmCamera;
import com.citycoins.client.AtmScreen;
import com.citycoins.client.AtmView;
import com.citycoins.client.VendingScreen;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.BooleanSupplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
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
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

@Mod(value = "city_coins_shots", dist = Dist.CLIENT)
public class ShotsMod {
    private static final Logger LOG = LogUtils.getLogger();
    private record Step(String name, BooleanSupplier when, double max, Runnable run) {}
    private interface OnServer { void run(ServerLevel lv, ServerPlayer p); }

    private final Minecraft mc = Minecraft.getInstance();
    private final Deque<Step> steps = new ArrayDeque<>();
    private long stepAt = System.nanoTime(), cpu0, cpuSum;
    private int shots, frames;
    private boolean measure, failed;
    private BlockPos o = BlockPos.ZERO;

    public ShotsMod(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> cpu0 = cpu());
        NeoForge.EVENT_BUS.addListener(this::frame);
        if (Boolean.getBoolean("shots.net")) net();
        else script();
    }

    /** Ряд лицом к югу: четыре банкомата и четыре автомата. */
    private BlockPos atm(int i) { return o.offset(-10 + i * 2, 0, -5); }
    private BlockPos vend(int i) { return o.offset(1 + i * 2, 0, -5); }

    private void script() {
        until("title", () -> mc.screen instanceof TitleScreen && mc.getOverlay() == null, 300, () -> mc.createWorldOpenFlows().createFreshLevel("shots", new LevelSettings("shots", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(7, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen));
        until("world", () -> mc.level != null && mc.player != null && mc.screen == null && mc.getSingleplayerServer() != null, 300, () -> {});
        server("build", (lv, p) -> {
            var srv = lv.getServer();
            lv.setDayTime(5000);
            lv.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, srv);
            lv.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, srv);
            o = p.blockPosition();
            for (int x = -13; x <= 13; x++) for (int z = -8; z <= 24; z++) lv.setBlock(o.offset(x, -1, z), ((x ^ z) & 1) == 0 ? Blocks.SMOOTH_QUARTZ.defaultBlockState() : Blocks.WHITE_CONCRETE.defaultBlockState(), 2);
            for (int i = 0; i < 5; i++) {
                put(lv, atm(i), CityCoins.ATMS.get(i).get(), Direction.SOUTH);
                put(lv, vend(i), CityCoins.VENDING.get(i).get(), Direction.SOUTH);
            }
            Direction[] ds = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
            for (int i = 0; i < 4; i++) {                                    // все стороны света
                put(lv, o.offset(-9 + i * 5, 0, 10), CityCoins.ATMS.get(i).get(), ds[i]);
                put(lv, o.offset(-7 + i * 5, 0, 10), CityCoins.VENDING.get(i).get(), ds[i]);
            }
            int own = 0;
            for (var r : lv.getRecipeManager().getRecipes()) if (r.id().getNamespace().equals("city_coins")) own++;
            LOG.info("SHOTS recipes {} of 34", own);
        });
        step("hud", () -> mc.options.hideGui = true);
        view("row", -0.5, 2.2, 180, 6, 4);
        view("atms", -6, -1.4, 180, 8, 1);
        view("vends", 5, -1.0, 180, 8, 1);
        view("atm_near", -6 + 0.9, -2.9, 155, 14, 1);
        view("vend_near", 5 - 1.1, -2.7, 205, 8, 1);
        view("atm_face", -6, -3.1, 180, 22, 1);
        view("vend_face", 3, -2.7, 180, 8, 1);
        view("vend_low", 5.2, -3.6, 180, 38, 1);
        view("sides", -1.5, 13.5, 180, 8, 1);
        view("sides2", -1.5, 6.5, 0, 8, 1);
        view("sides3", -10.5, 7.8, 330, 18, 1);
        server("night", (lv, p) -> lv.setDayTime(18000));
        view("night", -0.5, 1.2, 180, 6, 1.5);
        server("lamp", (lv, p) -> lv.setBlock(o.offset(0, 0, -5), Blocks.GLOWSTONE.defaultBlockState(), 3));
        view("night_lamp", -0.5, 0.2, 180, 6, 1.5);
        server("day", (lv, p) -> { lv.setBlock(o.offset(0, 0, -5), Blocks.AIR.defaultBlockState(), 3); lv.setDayTime(5000); });
        section();
        bench();
        step("hud", () -> mc.options.hideGui = false);
        items();
        placing();
        bank();
        vending();
        quitMidFall();
        step("done", () -> {
            LOG.info("SHOTS finished: {} shots", shots);
            mc.stop();
        });
    }

    /** Автомат на границе двух участков мира: при взгляде вверх нижний участок не виден, верх автомата обязан остаться. */
    private void section() {
        BlockPos[] at = {null};
        server("tower", (lv, p) -> {
            int y = (o.getY() >> 4 << 4) + 31;                             // нижний блок — последний в своём участке
            BlockPos b = new BlockPos(o.getX(), y, o.getZ() + 40);
            at[0] = b;
            for (int x = -3; x <= 3; x++) for (int z = -2; z <= 4; z++) lv.setBlock(b.offset(x, -1, z), Blocks.GLASS.defaultBlockState(), 2);
            put(lv, b.west(), CityCoins.ATMS.get(2).get(), Direction.SOUTH);
            put(lv, b.east(), CityCoins.VENDING.get(2).get(), Direction.SOUTH);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(lv, b.getX() + 0.5, b.getY(), b.getZ() + 2.0, 180, -36);
        });
        wait(3, () -> shot("section_up"));
        server("tower down", (lv, p) -> p.teleportTo(lv, at[0].getX() + 0.5, at[0].getY() + 1, at[0].getZ() + 1.9, 180, 62));
        wait(2, () -> shot("section_down"));
        server("down", (lv, p) -> { p.getAbilities().flying = false; p.onUpdateAbilities(); });
    }

    private void bench() {
        server("field", (lv, p) -> {
            for (int i = 0; i < 80; i++) put(lv, o.offset(i % 10 * 2 - 9, 0, -14 - i / 10 * 2), (i % 2 == 0 ? CityCoins.ATMS : CityCoins.VENDING).get(i / 2 % 5).get(), Direction.SOUTH);
            p.teleportTo(lv, o.getX() + 0.5, o.getY() + 3, o.getZ() - 9.5, 180, 14);
        });
        wait(4, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(4, () -> { measure = false; LOG.info("SHOTS bench 80 machines: {} ms per frame", String.format("%.2f", cpuSum / 1e6 / Math.max(1, frames))); shot("field"); });
        step("turn", () -> { mc.player.setYRot(0); mc.player.setXRot(-60); });
        wait(1.5, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(3, () -> { measure = false; LOG.info("SHOTS bench sky: {} ms per frame", String.format("%.2f", cpuSum / 1e6 / Math.max(1, frames))); });
        server("no field", (lv, p) -> {
            for (int i = 0; i < 80; i++) for (int y = 0; y < 2; y++) lv.setBlock(o.offset(i % 10 * 2 - 9, 1 - y, -14 - i / 10 * 2), Blocks.AIR.defaultBlockState(), 2 | 16);
        });
    }

    private void items() {
        view("clear", 0, 17, 0, 0, 0.3);
        step("tab", () -> {
            mc.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), true));
            for (var t : net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB) if (t.getDisplayName().getString().equals(net.minecraft.network.chat.Component.translatable("itemGroup.city_coins.money").getString())) {
                try {
                    var m = CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", net.minecraft.world.item.CreativeModeTab.class);
                    m.setAccessible(true);
                    m.invoke(mc.screen, t);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
        });
        wait(1, () -> shot("tab"));
        step("scale", () -> { mc.options.guiScale().set(4); mc.resizeDisplay(); });
        wait(1, () -> shot("tab_big"));
        step("scale", () -> { mc.options.guiScale().set(2); mc.resizeDisplay(); mc.setScreen(null); });
        int n = CityCoins.ALL.size();
        for (int i = 0; i < n + 3; i++) {
            int k = i;
            server("hand " + i, (lv, p) -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(k < n ? CityCoins.ALL.get(k).get() : k == n ? CityCoins.BILL_100.get() : k == n + 1 ? CityCoins.ATMS.get(3).get().asItem() : CityCoins.VENDING.get(2).get().asItem(), k == n ? 40 : 1)));
            if (k == 0 || k == 3 || k == 4 || k == 9 || k == 10 || k == n - 1 || k >= n) wait(0.7, () -> shot("hand" + k));
        }
        server("off", (lv, p) -> { p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CityCoins.BILL_50.get(), 20)); p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(CityCoins.CARD_SAKURA.get())); });
        step("third", () -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        wait(0.8, () -> shot("third"));
        step("first", () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        server("ground", (lv, p) -> {
            p.getInventory().clearContent();
            for (int i = 0; i < n + 2; i++) {
                ItemEntity e = new ItemEntity(lv, o.getX() - 3.6 + i % 8, o.getY() + 0.1, o.getZ() + 20.2 + i / 8, new ItemStack(i < n ? CityCoins.ALL.get(i).get() : CityCoins.BILL_5.get(), i < n ? 1 : i == n ? 5 : 64), 0, 0, 0);
                e.setNeverPickUp();
                lv.addFreshEntity(e);
            }
            for (int i = 0; i < 3; i++) {                                    // рядом обычные предметы, чтобы сравнить размер
                ItemEntity e = new ItemEntity(lv, o.getX() - 0.6 + i, o.getY() + 0.1, o.getZ() + 20.2 + (n + 2) / 8 + 0.9, new ItemStack(i == 0 ? net.minecraft.world.item.Items.GOLD_INGOT : i == 1 ? net.minecraft.world.item.Items.PAPER : net.minecraft.world.item.Items.STONE), 0, 0, 0);
                e.setNeverPickUp();
                lv.addFreshEntity(e);
            }
            for (int i = 0; i < n; i++) {
                BlockPos w = o.offset(-3 + i % 7, i / 7, 23);
                lv.setBlock(w, Blocks.STRIPPED_CHERRY_LOG.defaultBlockState(), 3);
                ItemFrame f = new ItemFrame(lv, w.north(), Direction.NORTH);
                f.setItem(new ItemStack(CityCoins.ALL.get(i).get()));
                lv.addFreshEntity(f);
            }
        });
        view("ground", 0, 18.6, 0, 22, 1.5);
        view("ground_near", 0, 19.4, 0, 48, 1);
        view("frames", 0, 20.6, 0, 4, 1);
        server("no items", (lv, p) -> { for (var e : lv.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(60))) e.discard(); });
    }

    private void placing() {
        BlockPos[] at = {null};
        server("place", (lv, p) -> {
            at[0] = o.offset(9, 0, 3);
            for (Block b : new Block[]{CityCoins.ATMS.get(0).get(), CityCoins.VENDING.get(1).get()}) {
                p.teleportTo(lv, at[0].getX() + 0.5, at[0].getY(), at[0].getZ() + 3.5, 180, 30);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(b));
                p.gameMode.useItemOn(p, lv, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at[0].below()).add(0, 0.5, 0), Direction.UP, at[0].below(), false));
                LOG.info("SHOTS placed {} / {}", lv.getBlockState(at[0]), lv.getBlockState(at[0].above()));
                p.setGameMode(GameType.SURVIVAL);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
                p.gameMode.destroyBlock(b == CityCoins.ATMS.get(0).get() ? at[0] : at[0].above());
                int n = 0;
                for (var e : lv.getEntitiesOfClass(ItemEntity.class, new AABB(at[0]).inflate(3))) { n += e.getItem().getCount(); e.discard(); }
                LOG.info("SHOTS broken: {} {} drops {}", lv.getBlockState(at[0]).isAir(), lv.getBlockState(at[0].above()).isAir(), n);
                p.setGameMode(GameType.CREATIVE);
            }
            p.getInventory().clearContent();
        });
    }

    // ------------------------------------------------------------------ банкомат
    private void bank() {
        server("survival", (lv, p) -> { p.setGameMode(GameType.SURVIVAL); lv.getServer().getPlayerList().op(p.getGameProfile()); });
        openAtm(3, "atm_no_card");
        step("bye", () -> mc.screen.onClose());
        until("closed", () -> mc.screen == null, 10, () -> {});
        server("money", (lv, p) -> {
            p.getInventory().clearContent();
            p.getInventory().add(new ItemStack(CityCoins.CARD_SAKURA.get()));
            p.getInventory().add(new ItemStack(CityCoins.BILL_100.get(), 40));
            p.getInventory().add(new ItemStack(CityCoins.BILL_20.get(), 7));
            p.getInventory().add(new ItemStack(CityCoins.BILL_1.get(), 3));
            p.getInventory().add(new ItemStack(CityCoins.COIN_25C.get(), 5));
        });
        openAtm(3, "atm_new_card");
        type("12");
        wait(0.5, () -> shot("atm_pin2"));
        type("34");
        wait(0.6, () -> shot("atm_repeat"));
        type("1234");
        wait(1, () -> shot("atm_home_empty"));
        tap(176, 66, "atm_deposit");
        tap(178, 155, "atm_deposited");
        esc();
        for (int i = 0; i < 4; i++) {
            int[] sum = {270, 45, 1200, 80};
            int k = i;
            tap(176, 35, i == 0 ? "atm_withdraw" : null);
            step("sum", () -> {});
            type(String.valueOf(sum[i]));
            if (i == 0) wait(0.4, () -> shot("atm_sum"));
            step("ok", () -> mc.screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0));
            wait(0.35, () -> { if (k < 2) shot("atm_bills_a" + k); });
            wait(0.5, () -> { if (k < 2) shot("atm_bills_b" + k); });
            wait(2.4, () -> {});
        }
        step("look", () -> cursor(0.5, 0.95));
        wait(0.4, () -> shot("atm_home"));
        tap(150, 128, "atm_history");
        esc();
        tap(204, 128, "atm_chpin");
        esc();
        tap(176, 97, "atm_send");
        esc();
        server("sum", (lv, p) -> LOG.info("SHOTS balance {} (expect 254925)", Bank.get(lv.getServer()).balance(p.getUUID())));
        // камера снаружи: карта в щели и купюры
        esc();
        until("closed", () -> mc.screen == null, 10, () -> {});
        server("gold", (lv, p) -> { p.getInventory().clearContent(); p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CityCoins.CARD_GOLD.get())); });
        openAtm(1, "atm_pin");
        type("1111");
        wait(0.3, () -> shot("atm_bad_pin"));
        wait(0.6, () -> {});
        type("2222");
        wait(0.6, () -> {});
        type("3333");
        wait(1, () -> shot("atm_locked"));
        esc();
        until("closed", () -> mc.screen == null, 10, () -> {});
        server("foreign", (lv, p) -> {
            ItemStack c = new ItemStack(CityCoins.CARD_BLACK.get());
            c.set(CityCoins.CARD_DATA.get(), new com.citycoins.bank.CardData(new java.util.UUID(1, 2), "ОченьДлинныйНик_16"));
            p.setItemInHand(InteractionHand.MAIN_HAND, c);
        });
        openAtm(0, "atm_foreign");
        esc();
        until("closed", () -> mc.screen == null, 10, () -> {});
        // то же с сильного бока: курсор обязан попадать в кнопки
        server("aside", (lv, p) -> p.getInventory().clearContent());
        server("tp", (lv, p) -> p.teleportTo(lv, atm(2).getX() + 2.2, o.getY(), atm(2).getZ() + 1.9, 145, 20));
        wait(0.5, () -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(atm(2)), Direction.SOUTH, atm(2), false)));
        until("aside open", () -> mc.screen instanceof AtmScreen && AtmCamera.arrived(), 20, () -> {});
        wait(0.6, () -> shot("atm_aside"));
        tap(120, 156, null);
        until("closed by the button", () -> mc.screen == null, 10, () -> LOG.info("SHOTS the exit button works from aside"));
        // сзади и точно сбоку банкомат не открывается
        for (int side = 0; side < 2; side++) {
            int k = side;
            server("behind", (lv, p) -> { if (k == 0) p.teleportTo(lv, atm(2).getX() + 0.5, o.getY(), atm(2).getZ() - 1.2, 0, 20); else p.teleportTo(lv, atm(0).getX() - 1.0, o.getY(), atm(0).getZ() + 0.6, 270, 20); });
            wait(0.5, () -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(atm(k == 0 ? 2 : 0)), Direction.NORTH, atm(k == 0 ? 2 : 0), false)));
            wait(0.8, () -> { LOG.info("SHOTS behind {} opens {} (expect false)", k, mc.screen != null); if (k == 0) shot("atm_behind"); if (mc.screen != null) mc.setScreen(null); });
        }
        server("long note", (lv, p) -> {
            Bank b = Bank.get(lv.getServer());
            b.log(p.getUUID(), Bank.K_PURCHASE, 5, "Очень длинное название предмета из какого-нибудь мода", 0);
            var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            AtmNet.History.CODEC.encode(buf, new AtmNet.History(java.util.List.of(new Bank.Entry(4, 5, "x".repeat(60), 0))));
            LOG.info("SHOTS long note is {} letters, old one is sent as {}", b.history(p.getUUID()).get(0).other().length(), AtmNet.History.CODEC.decode(buf).entries().get(0).other().length());
        });
        // карта и деньги в самом банкомате, вид сверху-сбоку
        step("fx", () -> {
            fxCall("cardIn", new Class[]{BlockPos.class, ItemStack.class}, atm(1), new ItemStack(CityCoins.CARD_CLASSIC.get()));
        });
        view("fx_card", -8 + 0.35, -3.85, 172, 36, 0.8);
        step("fx", () -> fxCall("eject", new Class[]{}));
        wait(0.55, () -> shot("fx_card_out"));
        wait(0.8, () -> {});
        step("fx", () -> fxCall("cash", new Class[]{BlockPos.class, java.util.List.class}, atm(1), java.util.List.of(new ItemStack(CityCoins.BILL_20.get()), new ItemStack(CityCoins.BILL_50.get()), new ItemStack(CityCoins.BILL_100.get()))));
        wait(0.9, () -> shot("fx_cash"));
        step("fx", () -> fxCall("cash", new Class[]{BlockPos.class, java.util.List.class}, atm(1), java.util.List.of(new ItemStack(CityCoins.BILL_5.get()))));
        view("fx_cash1", -8 - 0.55, -3.9, 210, 32, 0.5);
        step("fx", () -> fxCall("eject", new Class[]{}));
    }

    private static void fxCall(String name, Class<?>[] types, Object... args) {
        try {
            com.citycoins.client.AtmFx.class.getMethod(name, types).invoke(null, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void openAtm(int i, String name) {
        tp("atm", atm(i).getX() - o.getX(), atm(i).getZ() - o.getZ() + 1.7, 180, 15);
        wait(0.6, () -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(atm(i)), Direction.SOUTH, atm(i), false)));
        until("atm open", () -> mc.screen instanceof AtmScreen && AtmCamera.arrived(), 20, () -> {});
        wait(1.1, () -> { cursor(0.5, 0.95); shot(name); });
    }

    private void esc() {
        step("esc", () -> { if (mc.screen != null) mc.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0); });
        wait(0.5, () -> {});
    }

    private void type(String s) {
        for (char c : s.toCharArray()) wait(0.08, () -> { mc.screen.keyPressed(c, 0, 0); if (mc.screen instanceof VendingScreen) mc.screen.charTyped(c, 0); });
    }

    /** Нажать мышью в точку экрана банкомата (его пиксели). */
    private void tap(double ux, double uy, String name) {
        step("tap", () -> {
            double best = 1e9, bx = 0, by = 0;
            for (double y = 0; y < h(); y += 1) for (double x = 0; x < w(); x += 1) {
                double[] m = AtmView.map(x, y);
                if (m == null) continue;
                double d = Math.hypot(m[0] - ux, m[1] - uy);
                if (d < best) { best = d; bx = x; by = y; }
            }
            if (best > 3) throw new IllegalStateException("no such point " + ux + " " + uy + ": " + best);
            click(bx / w(), by / h(), 0);
        });
        wait(0.7, () -> { if (name != null) shot(name); });
    }

    // ------------------------------------------------------------------ автомат
    private static int bagOf(ServerPlayer p, net.minecraft.world.item.Item it) {
        int n = 0;
        for (ItemStack s : p.getInventory().items) if (s.is(it)) n += s.getCount();
        return n;
    }

    private void vending() {
        server("stock", (lv, p) -> {
            p.getInventory().clearContent();
            p.getInventory().add(new ItemStack(CityCoins.BILL_20.get(), 9));
            p.getInventory().add(new ItemStack(Items.HONEY_BOTTLE, 3));
        });
        openVend(2, "vend_admin_empty");
        tapV(5, "vend_admin_added");
        step("hand", () -> mc.player.getInventory().selected = 1);
        wait(0.4, () -> {});
        tapV(6, "vend_admin_added2");
        type("2");
        step("dot", () -> { mc.screen.charTyped('.', 0); mc.screen.charTyped('5', 0); });
        wait(0.3, () -> shot("vend_price"));
        hover(VendingScreen.SAVE, "vend_save");
        tapV(VendingScreen.SAVE, "vend_saved");
        server("slots", (lv, p) -> {
            var v = (VendingBlockEntity) lv.getBlockEntity(vend(2));
            LOG.info("SHOTS slot 5 {} slot 6 {} for {} (expect city_coins:bill_20, minecraft:honey_bottle, 250)", v.shelf().stack(5), v.shelf().stack(6), v.shelf().at(6).price());
            // старый мир: мест в сохранении не было
            var tag = v.saveWithoutMetadata(lv.registryAccess());
            for (var t : tag.getList("offers", 10)) ((net.minecraft.nbt.CompoundTag) t).remove("slot");
            var old = new VendingBlockEntity(vend(2), lv.getBlockState(vend(2)));
            old.loadWithComponents(tag, lv.registryAccess());
            LOG.info("SHOTS old world: {} / {} / {} (expect 2 in slots 0 and 1)", old.offers().size(), old.shelf().stack(0), old.shelf().stack(1));
        });
        tapV(5, null);
        tapV(VendingScreen.REMOVE, "vend_removed");
        closeVend();
        server("goods", (lv, p) -> {
            p.getInventory().clearContent();
            p.getInventory().add(new ItemStack(CityCoins.BILL_20.get(), 9));
            for (int j = 0; j < 5; j++) {
                var v = (VendingBlockEntity) lv.getBlockEntity(vend(j));
                for (int k = 0; k < 16; k++) v.remove(k, new java.util.UUID(5, 5));
                ItemStack boots = new ItemStack(Items.LEATHER_CHESTPLATE);
                boots.set(net.minecraft.core.component.DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(0x3AA0E0, true));
                ItemStack[] g = {new ItemStack(Items.APPLE), new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.CAKE), new ItemStack(Items.ENCHANTED_GOLDEN_APPLE),
                        new ItemStack(Items.OAK_PLANKS, 16), net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.POTION, net.minecraft.world.item.alchemy.Potions.SWIFTNESS), new ItemStack(Items.COOKIE, 8), boots,
                        new ItemStack(Items.GRASS_BLOCK, 4), new ItemStack(Items.SHIELD), new ItemStack(Items.CHEST), new ItemStack(CityCoins.BILL_100.get(), 40),
                        new ItemStack(CityCoins.VENDING.get(4).get()), new ItemStack(Items.OAK_FENCE, 2), new ItemStack(Items.RED_STAINED_GLASS), new ItemStack(CityCoins.CARD_GOLD.get())};
                for (int i = 0; i < (j == 4 ? 0 : 16); i++) if (i != 13 || j != 0) v.add(g[i], i == 3 ? 99_999_999L : i == 0 ? 75 : i == 4 ? 500 : 125 + i * 60, new java.util.UUID(5, 5), i);
            }
        });
        view("goods_row", 5, -1.0, 180, 8, 1.2);
        view("goods_near", 5 - 1.1, -2.7, 205, 8, 1);
        view("goods_far", 4, 14, 180, 2, 1);
        server("night", (lv, p) -> lv.setDayTime(18000));
        view("goods_night", 5, -1.0, 180, 8, 1.5);
        server("day", (lv, p) -> lv.setDayTime(5000));
        toys();
        openVend(3, "vend_goods");
        hover(5, "vend_hover");
        hover(0, "vend_hover0");
        hover(15, "vend_hover15");
        hover(9, "vend_hover_shield");
        tapV(5, "vend_pick");
        tapV(VendingScreen.KEY + 1, "vend_plus");
        hover(VendingScreen.CARD, "vend_card_label");
        tapV(VendingScreen.CARD, "vend_no_card");
        wait(1.6, () -> {});
        step("double", () -> { clickV(VendingScreen.COIN); clickV(VendingScreen.COIN); });
        wait(0.25, () -> shot("vend_pay"));
        wait(0.2, () -> shot("vend_fall"));
        wait(0.7, () -> shot("vend_tray"));
        server("one purchase", (lv, p) -> LOG.info("SHOTS potions {} wallet {} (expect 2, 17150)", bagOf(p, Items.POTION), com.citycoins.bank.AtmServer.wallet(p)));
        tapV(VendingScreen.TRAY, "vend_taken");
        tapV(3, null);
        tapV(VendingScreen.COIN, "vend_poor");
        tapV(4, null);
        tapV(VendingScreen.KEY + 3, "vend_four");
        step("card", () -> {});
        server("card", (lv, p) -> {
            ItemStack c = new ItemStack(CityCoins.CARD_GOLD.get());
            c.set(CityCoins.CARD_DATA.get(), new com.citycoins.bank.CardData(p.getUUID(), "Dev"));
            p.getInventory().add(c);
            com.citycoins.bank.VendServer.open(p, vend(3));
        });
        wait(0.6, () -> {});
        step("by card", () -> clickV(VendingScreen.CARD));
        until("card", () -> cardOutHalf(), 10, () -> shot("vend_card_in"));
        wait(0.8, () -> shot("vend_many"));
        server("card sum", (lv, p) -> LOG.info("SHOTS planks {} (expect 64)", bagOf(p, Items.OAK_PLANKS)));
        closeVend();
        // узкое окно и крупный интерфейс
        step("scale", () -> { mc.options.guiScale().set(4); mc.resizeDisplay(); });
        openVend(0, "vend_big_gui");
        tapV(3, "vend_big_pick");
        closeVend();
        step("scale", () -> { mc.options.guiScale().set(2); mc.resizeDisplay(); });
        // стена напротив и взгляд сбоку
        server("wall", (lv, p) -> { for (int x = -1; x <= 1; x++) for (int y = 0; y < 3; y++) lv.setBlock(vend(1).offset(x, y, 3), Blocks.STONE.defaultBlockState(), 3); });
        openVend(1, "vend_wall");
        closeVend();
        server("no wall", (lv, p) -> { for (int x = -1; x <= 1; x++) for (int y = 0; y < 3; y++) lv.setBlock(vend(1).offset(x, y, 3), Blocks.AIR.defaultBlockState(), 3); });
        server("side", (lv, p) -> p.teleportTo(lv, vend(1).getX() + 2.2, o.getY(), vend(1).getZ() + 2.4, 140, 10));
        wait(0.6, () -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(vend(1)), Direction.SOUTH, vend(1), false)));
        until("side open", () -> mc.screen instanceof VendingScreen && com.citycoins.client.VendCamera.arrived(), 20, () -> {});
        hover(12, "vend_side");
        // сломали автомат, пока он открыт
        server("break", (lv, p) -> lv.setBlock(vend(1), Blocks.AIR.defaultBlockState(), 3));
        until("closed", () -> mc.screen == null, 10, () -> LOG.info("SHOTS broken machine closes the view"));
        wait(0.8, () -> shot("vend_gone"));
        server("behind", (lv, p) -> p.teleportTo(lv, vend(3).getX() + 0.5, o.getY(), vend(3).getZ() - 1.3, 0, 10));
        wait(0.5, () -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(vend(3)), Direction.NORTH, vend(3), false)));
        wait(0.8, () -> LOG.info("SHOTS vending behind opens {} (expect false)", mc.screen != null));
        server("not admin", (lv, p) -> { p.teleportTo(lv, vend(4).getX() + 0.5, o.getY(), vend(4).getZ() + 2.4, 180, 10); lv.getServer().getPlayerList().deop(p.getGameProfile()); });
        wait(0.6, () -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(vend(4)), Direction.SOUTH, vend(4), false)));
        wait(0.8, () -> { LOG.info("SHOTS empty machine opens {}", mc.screen != null); shot("vend_nothing"); if (mc.screen != null) mc.screen.onClose(); });
        wait(1, () -> {});
        server("price", (lv, p) -> {
            p.getInventory().add(new ItemStack(CityCoins.BILL_20.get(), 5));
            p.teleportTo(lv, vend(3).getX() + 0.5, o.getY(), vend(3).getZ() + 2.4, 180, 10);
            long had = com.citycoins.bank.AtmServer.wallet(p);
            var v = ((VendingBlockEntity) lv.getBlockEntity(vend(3))).shelf().at(6);
            com.citycoins.bank.VendServer.handle(p, new VendNet.Action(vend(3), VendNet.BUY_CASH, 6, 1, VendNet.check(v.stack(), v.price() - 1)));
            long same = com.citycoins.bank.AtmServer.wallet(p);
            com.citycoins.bank.VendServer.handle(p, new VendNet.Action(vend(3), VendNet.BUY_CASH, 6, 1, VendNet.check(v.stack(), v.price())));
            LOG.info("SHOTS old price takes {} (expect 0), right one {} of {}", had - same, same - com.citycoins.bank.AtmServer.wallet(p), v.price());
            // инвентарь полон: лишнее выпадает у лотка
            for (var e : lv.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(60))) e.discard();
            p.getInventory().clearContent();
            p.getInventory().setItem(0, new ItemStack(CityCoins.BILL_20.get(), 9));
            for (int i = 1; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.STICK, 64));
            com.citycoins.bank.VendServer.handle(p, new VendNet.Action(vend(3), VendNet.BUY_CASH, 4, 1));
            LOG.info("SHOTS full bag: planks {} on the ground {} (expect 16 in all with change)", bagOf(p, Items.OAK_PLANKS), count(lv));
        });
        wait(1.2, () -> {});
    }

    /** Игрушки из мода на аркады: они рисуются своим кодом. */
    private void toys() {
        server("toys", (lv, p) -> {
            String[] n = {"dino_dentist", "tamagotchi", "water_ring_game", "plush_cat_purple", "keycap_clicker_white", "plush_bunny", "bubble_wand_pink", "kinetic_sand",
                    "slime_jar", "gummy_bear_pink", "cotton_candy_pink", "croissant_squishy", "pop_it", "claw_machine", "macaron_matcha_squishy", "tamagotchi_mint"};
            var v = (VendingBlockEntity) lv.getBlockEntity(vend(4));
            for (int i = 0; i < 16; i++) {
                var it = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("dancearcade", n[i]));
                if (it != Items.AIR) v.add(new ItemStack(it), i == 0 ? 100_000_000L : 100, new java.util.UUID(5, 5), i);
            }
            LOG.info("SHOTS toys on the shelf {}", v.offers().size());
        });
        wait(1.5, () -> {});
        openVend(4, "toys");
        hover(2, "toys_hover");
        closeVend();
        tp("toys side", 9 - 0.9, -3.4, 218, 6);
        wait(0.8, () -> shot("toys_side"));
        tp("toys side", 9 + 1.0, -3.5, 135, 6);
        wait(0.8, () -> shot("toys_side2"));
        server("fly", (lv, p) -> { p.setGameMode(GameType.CREATIVE); p.getAbilities().flying = true; p.onUpdateAbilities(); p.teleportTo(lv, vend(4).getX() + 2.4, o.getY() + 1.2, vend(4).getZ() - 1.0, 60, 25); });
        wait(1, () -> shot("roof_corner"));
        server("fly", (lv, p) -> { p.teleportTo(lv, vend(4).getX() + 0.5, o.getY() + 1.4, vend(4).getZ() - 1.8, 0, 30); });
        wait(1, () -> shot("roof_back"));
        server("land", (lv, p) -> { p.getAbilities().flying = false; p.onUpdateAbilities(); p.setGameMode(GameType.SURVIVAL); var v = (VendingBlockEntity) lv.getBlockEntity(vend(4)); for (int i = 0; i < 16; i++) v.remove(i, new java.util.UUID(5, 5)); });
    }

    private double[] find(int what) {
        double sx = 0, sy = 0;
        int n = 0;
        for (double y = 0; y < h(); y += 3) for (double x = 0; x < w(); x += 3) if (((VendingScreen) mc.screen).pick(x, y) == what) { sx += x; sy += y; n++; }
        if (n == 0) throw new IllegalStateException("nothing to press: " + what);
        return new double[]{sx / n, sy / n};
    }

    private void clickV(int what) { double[] p = find(what); click(p[0] / w(), p[1] / h(), 0); }

    private void tapV(int what, String name) {
        step("tapV " + what, () -> clickV(what));
        wait(0.6, () -> { if (name != null) shot(name); });
    }

    private void hover(int what, String name) {
        step("hover " + what, () -> { double[] p = find(what); cursor(p[0] / w(), p[1] / h()); });
        wait(0.4, () -> shot(name));
    }

    /** Карта наполовину в щели. */
    private boolean cardOutHalf() {
        try {
            var m = VendingScreen.class.getDeclaredMethod("payTime");
            m.setAccessible(true);
            float t = (float) m.invoke(mc.screen);
            return t > 0.05F && t < 0.22F;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void closeVend() {
        step("close", () -> { if (mc.screen != null) mc.screen.onClose(); });
        until("closed", () -> mc.screen == null, 10, () -> {});
        wait(0.4, () -> {});
    }

    private void openVend(int i, String name) {
        tp("vend", vend(i).getX() - o.getX(), vend(i).getZ() - o.getZ() + 2, 180, 10);
        wait(0.6, () -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(vend(i)), Direction.SOUTH, vend(i), false)));
        until("vend open", () -> mc.screen instanceof VendingScreen && com.citycoins.client.VendCamera.arrived(), 20, () -> {});
        wait(0.5, () -> { cursor(0.02, 0.02); });
        wait(0.2, () -> { if (name != null) shot(name); });
    }

    /** Мир закрыли сразу после покупки: купленное уже у игрока. */
    private void quitMidFall() {
        server("mid", (lv, p) -> {
            p.getInventory().clearContent();
            p.getInventory().add(new ItemStack(CityCoins.BILL_20.get(), 9));
            com.citycoins.bank.VendServer.handle(p, new VendNet.Action(vend(3), VendNet.BUY_CASH, 0, 2));
            LOG.info("SHOTS closing mid-fall: apples {} (expect 2)", bagOf(p, Items.APPLE));
        });
    }

    private int count(ServerLevel lv) {
        int n = 0;
        for (var e : lv.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(60))) n += e.getItem().getCount();
        return n;
    }

    // ------------------------------------------------------------------ настоящий сервер
    private void net() {
        BlockPos at = new BlockPos(8, -60, 8);
        until("joined", () -> mc.level != null && mc.player != null && mc.screen == null && mc.player.tickCount > 60, 300, () -> o = at);
        wait(4, () -> shot("net_hall"));
        BlockPos v = at.offset(-2, 0, -3), a = at.offset(2, 0, -3);
        step("go", () -> mc.player.moveTo(v.getX() + 0.5, at.getY(), v.getZ() + 2.6, 180, 10));
        wait(1.5, () -> PacketDistributor.sendToServer(new VendNet.Action(v, VendNet.BUY_CASH, 0, 2)));
        wait(0.25, () -> shot("net_fall"));
        wait(2.5, () -> { shot("net_bought"); LOG.info("SHOTS net bag {}", bag()); });
        // обычный игрок, не админ: покупка мышью и пустой автомат
        step("use", () -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(v), Direction.SOUTH, v, false)));
        until("vend", () -> mc.screen instanceof VendingScreen && com.citycoins.client.VendCamera.arrived(), 20, () -> {});
        wait(0.5, () -> clickV(0));
        wait(0.4, () -> clickV(VendingScreen.COIN));
        wait(0.35, () -> shot("net_ui_fall"));
        wait(0.8, () -> { shot("net_ui"); LOG.info("SHOTS net bag {}", bag()); });
        closeVend();
        BlockPos e = at.offset(-5, 0, -3);
        step("go", () -> mc.player.moveTo(e.getX() + 0.5, at.getY(), e.getZ() + 2.4, 180, 10));
        wait(1.2, () -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(e), Direction.SOUTH, e, false)));
        wait(0.8, () -> { LOG.info("SHOTS empty machine for a player opens {} (expect false)", mc.screen != null); shot("net_empty"); });
        step("go", () -> mc.player.moveTo(a.getX() + 0.5, at.getY(), a.getZ() + 1.8, 180, 10));
        wait(1.5, () -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(a), Direction.SOUTH, a, false)));
        until("atm", () -> mc.screen instanceof AtmScreen && AtmCamera.arrived(), 20, () -> {});
        wait(1, () -> {});
        type("4321");
        wait(0.6, () -> {});
        type("4321");
        wait(1, () -> shot("net_atm"));
        step("done", () -> { LOG.info("SHOTS finished: {} shots", shots); mc.stop(); });
    }

    private String bag() {
        StringBuilder s = new StringBuilder();
        for (ItemStack i : mc.player.getInventory().items) if (!i.isEmpty()) s.append(i).append(' ');
        return s.toString();
    }

    // ------------------------------------------------------------------ помощники
    private static void put(ServerLevel lv, BlockPos p, Block b, Direction f) {
        var st = b.defaultBlockState().setValue(TallBlock.FACING, f);
        lv.setBlock(p, st, 2);
        lv.setBlock(p.above(), st.setValue(TallBlock.HALF, DoubleBlockHalf.UPPER), 2);
        lv.getBlockEntity(p);
    }

    private int w() { return mc.getWindow().getGuiScaledWidth(); }
    private int h() { return mc.getWindow().getGuiScaledHeight(); }

    private void view(String name, double x, double z, float yaw, float pitch, double sec) {
        tp(name, x, z, yaw, pitch);
        wait(sec, () -> { if (!name.equals("clear")) shot(name); });
    }

    private void cursor(double x, double y) {
        var win = mc.getWindow();
        GLFW.glfwSetCursorPos(win.getWindow(), x * win.getScreenWidth(), y * win.getScreenHeight());
        try {
            for (String f : new String[]{"xpos", "ypos"}) {
                var fl = net.minecraft.client.MouseHandler.class.getDeclaredField(f);
                fl.setAccessible(true);
                fl.setDouble(mc.mouseHandler, f.equals("xpos") ? x * win.getScreenWidth() : y * win.getScreenHeight());
            }
        } catch (ReflectiveOperationException e) {
            LOG.info("SHOTS cursor {}", e.toString());
        }
    }

    private void click(double x, double y, int b) {
        cursor(x, y);
        if (mc.screen != null) mc.screen.mouseClicked(x * w(), y * h(), b);
        else LOG.info("SHOTS click without a screen");
    }

    private double since() { return (System.nanoTime() - stepAt) / 1e9; }

    private void tp(String name, double x, double z, float yaw, float pitch) {
        server("tp " + name, (lv, p) -> p.teleportTo(lv, o.getX() + 0.5 + x, o.getY(), o.getZ() + 0.5 + z, yaw, pitch));
    }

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
            failed = true;
            LOG.error("SHOTS FAILED at " + s.name, t);
            shot("failed");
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

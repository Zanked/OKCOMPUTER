package com.zanked.dancearcade.shots;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.game.Plays;
import com.zanked.dancearcade.block.*;
import com.zanked.dancearcade.client.*;
import com.zanked.dancearcade.network.*;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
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

import java.io.File;
import java.lang.management.ManagementFactory;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

@Mod(value = "dancearcade_shots", dist = Dist.CLIENT)
public class ShotsMod {
    private static final Logger LOG = LogUtils.getLogger();
    private record Step(String name, BooleanSupplier when, double max, Runnable run) {}
    private interface OnServer { void run(ServerLevel lv, ServerPlayer p); }

    /** Только билеты и лавка — для быстрой проверки. */
    private static final boolean SHORT = false;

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

    private static List<Block> machines() {
        return List.of(DanceArcadeMod.CLAW_MACHINE.get(), DanceArcadeMod.COTTON_CANDY_MACHINE.get(), DanceArcadeMod.AIR_HOCKEY.get(), DanceArcadeMod.WHAC_A_MOLE.get(), DanceArcadeMod.DUCK_PARTY.get(),
                DanceArcadeMod.CAT_SLAP.get(), DanceArcadeMod.FEED_CAPYBARA.get(), DanceArcadeMod.KING_HAMMER.get(), DanceArcadeMod.BOXING_MACHINE.get());
    }

    private static List<Block> single() {
        return List.of(DanceArcadeMod.ARCADE_MACHINE.get(), DanceArcadeMod.ARCADE_MACHINE_CYAN.get(), DanceArcadeMod.ARCADE_MACHINE_PINK.get(), DanceArcadeMod.ARCADE_MACHINE_CRIMSON.get(),
                DanceArcadeMod.DINO_DENTIST.get(), DanceArcadeMod.DINO_DENTIST_MINT.get(), DanceArcadeMod.DINO_DENTIST_PINK.get(), DanceArcadeMod.DINO_DENTIST_PEACH.get());
    }

    /** Ряд: 9 автоматов через 3 блока, лицом к игроку (на юг). */
    private BlockPos at(int i) { return o.offset(i * 3 - 12, 0, -6); }
    private BlockPos dance(int i) { return o.offset(i * 3 - 5, 0, 8); }
    private BlockPos dino(int i) { return o.offset(i * 2 - 3, 1, -2); }

    private void script() {
        until("title", () -> mc.screen instanceof TitleScreen && mc.getOverlay() == null, 300, () -> mc.createWorldOpenFlows().createFreshLevel("shots", new LevelSettings("shots", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(7, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen));
        until("world", () -> mc.level != null && mc.player != null && mc.screen == null && mc.getSingleplayerServer() != null, 300, () -> {});
        server("build", (lv, p) -> {
            var srv = lv.getServer();
            lv.setDayTime(5000);
            lv.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, srv);
            lv.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, srv);
            BlockPos b = p.blockPosition();
            o = b;
            for (int x = -16; x <= 16; x++) for (int z = -9; z <= 14; z++) lv.setBlock(b.offset(x, -1, z), ((x ^ z) & 1) == 0 ? Blocks.PURPLE_CONCRETE.defaultBlockState() : Blocks.PURPLE_TERRACOTTA.defaultBlockState(), 2);
            for (int i = 0; i < 9; i++) put(lv, at(i), machines().get(i), Direction.SOUTH, i % 5);
            for (int i = 0; i < 4; i++) {
                put(lv, dance(i), single().get(i), Direction.NORTH, 0);
                lv.setBlock(dino(i).below(), Blocks.CHERRY_PLANKS.defaultBlockState(), 3);
                put(lv, dino(i), single().get(4 + i), Direction.SOUTH, 0);
            }
            int bad = 0, own = 0;
            for (var r : lv.getRecipeManager().getRecipes()) if (r.id().getNamespace().equals("dancearcade")) own++;
            LOG.info("SHOTS recipes {}", own);
        });
        shopShots();
        if (SHORT) {
            step("done", () -> {
                LOG.info("SHOTS finished: {} shots", shots);
                mc.stop();
            });
            return;
        }
        tp("hall", 0, 3, 180, 6);
        wait(5, () -> shot("hall"));
        tp("left", -9, -1, 180, 4);
        wait(1.2, () -> shot("hall_left"));
        tp("mid", 0, -2.2, 180, 4);
        wait(1.2, () -> shot("hall_mid"));
        tp("right", 9, -1, 180, 4);
        wait(1.2, () -> shot("hall_right"));
        tp("back", 0, -12, 0, 10);
        wait(1.2, () -> shot("hall_back"));
        tp("dances", 0, 2.5, 0, 4);
        wait(1.2, () -> shot("dances"));
        dinoFar();
        tp("dinos", 0, 1.0, 180, 28);
        wait(1.2, () -> shot("dinos"));
        for (int i = 0; i < 9; i++) {
            int k = i;
            tp("near " + i, k * 3 - 12 + 1.4, -3.2, 207, 8);
            wait(0.8, () -> shot("near" + k));
        }
        server("sides", (lv, p) -> {
            for (int i = 0; i < 5; i++) {
                put(lv, o.offset(-34, 0, -8 + i * 3), machines().get(new int[]{0, 2, 4, 1, 8}[i]), Direction.EAST, i % 5);
                put(lv, o.offset(-24, 0, -8 + i * 3), machines().get(new int[]{7, 3, 5, 6, 1}[i]), Direction.WEST, i % 5);
            }
            p.teleportTo(lv, o.getX() - 28.5, o.getY(), o.getZ() + 9, 180, 6);
        });
        wait(1.5, () -> shot("sides"));
        step("turn", () -> { mc.player.setYRot(150); mc.player.setPos(o.getX() - 30.5, o.getY(), o.getZ() + 1); });
        wait(0.8, () -> shot("sides_e"));
        // верхушка не должна пропадать, когда чанк с основанием за краем экрана
        server("tower", (lv, p) -> {
            int y = (Math.floorDiv(o.getY(), 16) + 1) * 16 - 1;
            BlockPos t = new BlockPos(o.getX() + 24, y, o.getZ());
            for (int x = -4; x <= 4; x++) for (int z = -1; z <= 4; z++) lv.setBlock(t.offset(x, z > 0 ? 0 : -1, z), Blocks.SMOOTH_QUARTZ.defaultBlockState(), 2);
            for (int i = 0; i < 3; i++) put(lv, t.offset(i * 2 - 2, 0, 0), List.of(DanceArcadeMod.KING_HAMMER.get(), DanceArcadeMod.CLAW_MACHINE.get(), DanceArcadeMod.BOXING_MACHINE.get()).get(i), Direction.SOUTH, i);
            p.teleportTo(lv, t.getX() + 0.5, y + 1, t.getZ() + 3.5, 180, 0);
        });
        wait(2.0, () -> shot("edge_level"));
        step("look up", () -> mc.player.setXRot(-32));
        wait(0.8, () -> shot("edge_up"));

        // нагрузка: 60 автоматов в кадре и пустое поле
        server("many", (lv, p) -> {
            for (int i = 0; i < 60; i++) {
                BlockPos b = o.offset(i % 10 * 2 - 9, 0, -30 - i / 10 * 3);
                put(lv, b, i % 10 == 9 ? DanceArcadeMod.ARCADE_MACHINE.get() : machines().get(i % 10), Direction.SOUTH, i % 5);
            }
            p.teleportTo(lv, o.getX() + 0.5, o.getY() + 1, o.getZ() - 22, 180, 8);
        });
        wait(4, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(6, () -> { measure = false; LOG.info("SHOTS cpu 60 machines {} ms/frame over {}", String.format("%.3f", cpuSum / 1e6 / Math.max(1, frames)), frames); shot("many"); });
        step("bench", this::bench);
        step("empty", () -> { mc.player.setYRot(0); mc.player.setXRot(-20); });
        tp("empty", 0, -45, 180, 8);
        wait(2, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(6, () -> { measure = false; LOG.info("SHOTS cpu empty {} ms/frame over {}", String.format("%.3f", cpuSum / 1e6 / Math.max(1, frames)), frames); });
        server("clean", (lv, p) -> {
            for (int i = 0; i < 60; i++) lv.removeBlock(o.offset(i % 10 * 2 - 9, 0, -30 - i / 10 * 3), false);
        });

        toyShots();
        play();
        items();
        step("done", () -> {
            LOG.info("SHOTS finished: {} shots", shots);
            mc.stop();
        });
    }

    // ------------------------------------------------------------------ билеты и лавка призов
    /** Место для лавок в стороне от автоматов. */
    private BlockPos lot(int i) { return o.offset(-6 + i * 5, 0, 24); }
    private int tickets, items;

    private static BlockHitResult top(BlockPos ground) { return new BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), Direction.UP, ground, false); }

    private static int drops(ServerLevel lv, BlockPos p) {
        int n = 0;
        for (ItemEntity e : lv.getEntitiesOfClass(ItemEntity.class, new AABB(p).inflate(4))) {
            if (e.getItem().is(DanceArcadeMod.PRIZE_SHOP_ITEM.get())) n += e.getItem().getCount();
            e.discard();
        }
        return n;
    }

    private static String half(ServerLevel lv, BlockPos p) {
        var s = lv.getBlockState(p);
        return s.is(DanceArcadeMod.PRIZE_SHOP.get()) ? s.getValue(PrizeShopBlock.PART).getSerializedName() + s.getValue(ArcColor.COLOR) : "-";
    }

    private void shopShots() {
        server("shop lot", (lv, p) -> {
            for (int x = -12; x <= 14; x++) for (int z = 20; z <= 31; z++) lv.setBlock(o.offset(x, -1, z), Blocks.CHERRY_PLANKS.defaultBlockState(), 2);
        });
        // ставим и ломаем настоящим предметом
        server("place and break", (lv, p) -> {
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(lv, lot(1).getX() + 0.5, o.getY(), lot(1).getZ() + 3.5, 180, 30);
            BlockPos a = lot(1), b = a.east();
            for (int k = 0; k < 3; k++) {
                p.setItemInHand(InteractionHand.MAIN_HAND, ArcColor.stack(DanceArcadeMod.PRIZE_SHOP.get(), 2));
                p.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(p, InteractionHand.MAIN_HAND, top(a.below())));
                String put = half(lv, a) + "/" + half(lv, b) + " left in hand " + p.getMainHandItem().getCount();
                if (k == 2) p.setGameMode(GameType.CREATIVE);
                p.gameMode.destroyBlock(k == 0 ? a : b);
                LOG.info("SHOTS shop placed {} broken {} now {}/{} drops {}", put, new String[]{"left", "right", "right in creative"}[k], half(lv, a), half(lv, b), drops(lv, a));
            }
            p.setGameMode(GameType.SURVIVAL);
            lv.setBlock(b, Blocks.STONE.defaultBlockState(), 3);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(DanceArcadeMod.PRIZE_SHOP.get()));
            p.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(p, InteractionHand.MAIN_HAND, top(a.below())));
            LOG.info("SHOTS shop beside a wall {}/{}", half(lv, a.west()), half(lv, a));
            lv.destroyBlock(a, false);
            lv.setBlock(a.west(), Blocks.STONE.defaultBlockState(), 3);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(DanceArcadeMod.PRIZE_SHOP.get()));
            p.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(p, InteractionHand.MAIN_HAND, top(a.below())));
            LOG.info("SHOTS shop without room {} in hand {}", half(lv, a), p.getMainHandItem().getCount());
            lv.removeBlock(b, false);
            lv.removeBlock(a.west(), false);
            // краска красит обе половины
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(DanceArcadeMod.PRIZE_SHOP.get()));
            p.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(p, InteractionHand.MAIN_HAND, top(a.below())));
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.YELLOW_DYE));
            p.gameMode.useItemOn(p, lv, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(b), Direction.SOUTH, b, false));
            LOG.info("SHOTS shop dyed {}/{}", half(lv, a), half(lv, b));
            lv.destroyBlock(a, false);
            for (int i = 0; i < 4; i++) {
                var s = DanceArcadeMod.PRIZE_SHOP.get().defaultBlockState().setValue(PrizeShopBlock.FACING, Direction.SOUTH).setValue(ArcColor.COLOR, i);
                lv.setBlock(lot(i), s, 2);
                lv.setBlock(lot(i).east(), s.setValue(PrizeShopBlock.PART, PrizeShopBlock.Part.RIGHT), 2);
            }
            p.getInventory().clearContent();
            // полки: 200 завозов, цены и повторы
            int same = 0, sales = 0, low = 999, high = 0;
            for (int t = 0; t < 200; t++) {
                var of = com.zanked.dancearcade.game.PrizeShelf.stock(a, t);
                var seen = new java.util.HashSet<net.minecraft.world.item.Item>();
                for (var x : of) {
                    if (!seen.add(x.stack().getItem()) || x.stack().isEmpty()) same++;
                    if (x.sale()) sales++;
                    low = Math.min(low, x.price());
                    high = Math.max(high, x.price());
                }
            }
            LOG.info("SHOTS shelves repeats {} sales {} of 200 prices {}..{}", same, sales, low, high);
            // касса: сдача и порядок
            StringBuilder q = new StringBuilder();
            for (int[] c : new int[][]{{10, 1, 1, 30}, {60, 1, 0, 60}, {0, 0, 2, 75}, {5, 0, 0, 6}, {0, 3, 1, 160}}) {
                p.getInventory().clearContent();
                com.zanked.dancearcade.game.Tickets.give(p, new ItemStack(DanceArcadeMod.TICKET.get(), c[0]));
                com.zanked.dancearcade.game.Tickets.give(p, new ItemStack(DanceArcadeMod.TICKET_ROLL.get(), c[1]));
                com.zanked.dancearcade.game.Tickets.give(p, new ItemStack(DanceArcadeMod.GOLDEN_TICKET.get(), c[2]));
                int was = com.zanked.dancearcade.game.Tickets.count(p);
                boolean ok = com.zanked.dancearcade.game.Tickets.pay(p, c[3]);
                q.append(' ').append(was).append('-').append(c[3]).append(ok ? "=" : " no ").append(com.zanked.dancearcade.game.Tickets.count(p));
            }
            LOG.info("SHOTS pay{}", q);
            p.getInventory().clearContent();
            p.getInventory().selected = 0;
            com.zanked.dancearcade.game.Tickets.give(p, new ItemStack(DanceArcadeMod.TICKET.get(), 60));
            p.getInventory().setItem(3, new ItemStack(DanceArcadeMod.TICKET_ROLL.get(), 2));
            p.getInventory().setItem(4, new ItemStack(DanceArcadeMod.GOLDEN_TICKET.get(), 1));
            p.teleportTo(lv, o.getX() + 2, o.getY(), lot(0).getZ() + 6.5, 180, 4);
        });
        step("slot", () -> mc.player.getInventory().selected = 0);
        wait(3, () -> shot("shops"));
        step("gold", () -> mc.player.getInventory().selected = 4);
        wait(1, () -> shot("hand_gold"));
        step("roll", () -> mc.player.getInventory().selected = 3);
        wait(1, () -> shot("hand_roll"));
        // скрутить и размотать
        step("roll up", () -> { mc.player.getInventory().selected = 0; });
        wait(0.4, () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        wait(0.6, () -> LOG.info("SHOTS wound {}", bag()));
        step("unroll", () -> mc.player.getInventory().selected = 3);
        wait(0.4, () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        wait(0.6, () -> LOG.info("SHOTS unwound {}", bag()));
        server("in front", (lv, p) -> p.teleportTo(lv, lot(0).getX() + 1, o.getY(), lot(0).getZ() + 2.2, 180, 10));
        wait(1, () -> shot("shop_near"));
        step("open", () -> use(lot(0).east(), Direction.SOUTH));
        wait(1.4, () -> {
            cursor(0.02, 0.5);
            LOG.info("SHOTS shop screen {} prizes reachable {} of 17 tickets {}", mc.screen, reach(17, (x, y) -> MiniArcadeCameraController.pickPrize(x, y, w(), h())), TicketFeed.mine());
        });
        wait(0.6, () -> shot("shop"));
        for (int i : new int[]{0, 2, 7, 11}) {
            step("hover", () -> aim(i));
            wait(0.7, () -> shot("shop_hover" + i));
        }
        step("hover sale", () -> { for (int i = 0; i < 14; i++) if (prizes()[i].sale()) aim(i); });
        wait(0.7, () -> shot("shop_sale"));
        for (int i : new int[]{12, 6, 1}) {
            step("before", () -> { tickets = TicketFeed.mine(); items = things(); });
            step("aim", () -> aim(i));
            wait(0.5, () -> buy(i));
            if (i == 1) {
                wait(0.4, () -> { LOG.info("SHOTS asked first: items {} -> {}", items, things()); shot("shop_sure"); });
                step("again", () -> buy(i));
            }
            wait(0.3, () -> shot("shop_serve" + i + "0"));
            wait(0.25, () -> shot("shop_serve" + i + "a"));
            wait(0.45, () -> shot("shop_serve" + i + "b"));
            wait(0.45, () -> shot("shop_serve" + i + "c"));
            wait(1.6, () -> LOG.info("SHOTS bought {} for {}: tickets {} -> {} items {} -> {}", prizes()[i].stack(), prizes()[i].price(), tickets, TicketFeed.mine(), items, things()));
        }
        step("too dear", () -> { tickets = TicketFeed.mine(); items = things(); aim(2); });
        wait(0.3, () -> { buy(2); buy(2); });
        wait(0.1, () -> shot("shop_poor"));
        wait(0.6, () -> LOG.info("SHOTS poor: tickets {} -> {} items {} -> {}", tickets, TicketFeed.mine(), items, things()));
        // сервер не верит клиенту: чужой завоз и дорогой приз
        step("cheat", () -> {
            PacketDistributor.sendToServer(new ShopBuyPayload(lot(0), 2, 0, false));
            PacketDistributor.sendToServer(new ShopBuyPayload(lot(0), 2, ((PrizeShopBlockEntity) mc.level.getBlockEntity(lot(0))).turn(), false));
            PacketDistributor.sendToServer(new ShopBuyPayload(lot(0), 99, 0, false));
            PacketDistributor.sendToServer(new ShopBuyPayload(lot(3).offset(40, 0, 0), 1, 0, false));
        });
        wait(0.6, () -> LOG.info("SHOTS cheat: tickets {} -> {} items {} -> {} bag {}", tickets, TicketFeed.mine(), items, things(), bag()));
        if (net.neoforged.fml.ModList.get().isLoaded("city_coins")) {        // за доллары: билетов не хватает, деньги с собой
            server("dollars", (lv, p) -> {
                if (!com.zanked.dancearcade.game.Dollars.on()) LOG.error("SHOTS FAILED dollars are not linked");
                for (String[] b : new String[][]{{"city_coins:bill_100", "1"}, {"city_coins:bill_20", "1"}, {"city_coins:coin_1c", "3"}}) p.getInventory().add(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(b[0])), Integer.parseInt(b[1])));
                com.zanked.dancearcade.game.Tickets.pay(p, com.zanked.dancearcade.game.Tickets.count(p));
            });
            step("aim", () -> { cursor(0.02, 0.5); aim(0); });
            wait(1.6, () -> { LOG.info("SHOTS usd price {} bag {}", com.zanked.dancearcade.game.Dollars.text(com.zanked.dancearcade.game.Dollars.price(prizes()[0].price())), bag()); shot("shop_usd"); buy(0); });
            wait(0.4, () -> { shot("shop_usd_sure"); LOG.info("SHOTS usd asked first: {}", bag()); buy(0); buy(0); });
            wait(0.5, () -> shot("shop_usd_serve"));
            wait(2.5, () -> LOG.info("SHOTS usd bought once: {}", bag()));
            step("star", () -> aim(2));
            wait(0.5, () -> buy(2));
            wait(0.6, () -> buy(2));
            wait(0.5, () -> { shot("shop_usd_poor"); LOG.info("SHOTS usd too dear: {}", bag()); });
        }
        close();
        for (int i = 1; i < 4; i++) {
            int k = i;
            server("other shop", (lv, p) -> p.teleportTo(lv, lot(k).getX() + 1, o.getY(), lot(k).getZ() + 3.2, 180, 10));
            wait(0.8, () -> use(lot(k), Direction.SOUTH));
            wait(1.6, () -> { cursor(0.02, 0.5); });
            wait(0.4, () -> shot("shop_color" + k));
            close();
        }
        // лицом на восток
        server("east", (lv, p) -> {
            BlockPos b = o.offset(-10, 0, 28);
            var s = DanceArcadeMod.PRIZE_SHOP.get().defaultBlockState().setValue(PrizeShopBlock.FACING, Direction.EAST);
            lv.setBlock(b, s, 2);
            lv.setBlock(b.north(), s.setValue(PrizeShopBlock.PART, PrizeShopBlock.Part.RIGHT), 2);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.teleportTo(lv, b.getX() + 3.4, o.getY(), b.getZ(), 90, 10);
        });
        wait(0.8, () -> use(o.offset(-10, 0, 27), Direction.EAST));
        wait(1.6, () -> {
            LOG.info("SHOTS east shop reachable {}", reach(17, (x, y) -> MiniArcadeCameraController.pickPrize(x, y, w(), h())));
            shot("shop_east");
        });
        close();
        // лента из каждого автомата
        server("clear", (lv, p) -> { p.getInventory().clearContent(); p.setGameMode(GameType.SURVIVAL); });
        for (int i = 0; i < 9; i++) {
            if (i == 1) continue;
            int k = i;
            tp("print " + i, k * 3 - 12 + 0.6, -3.4, 190, 24);
            server("award", (lv, p) -> com.zanked.dancearcade.game.Tickets.award(lv, at(k), p, "test" + k, k == 7 ? 3 : 10 + k * 3, k % 3 == 0));
            wait(0.75, () -> shot("feed" + k + "a"));
            wait(0.9, () -> shot("feed" + k + "b"));
            wait(1.4, () -> { if (k % 2 == 0) shot("feed" + k + "c"); });
        }
        server("dance", (lv, p) -> { p.teleportTo(lv, dance(1).getX() + 1.4, o.getY(), dance(1).getZ() - 3.2, 20, 20); com.zanked.dancearcade.game.Tickets.award(lv, dance(1), p, "d", 20, false); });
        wait(2.2, () -> shot("feed_dance"));
        server("counted", (lv, p) -> {
            LOG.info("SHOTS awarded worth {}", com.zanked.dancearcade.game.Tickets.count(p));
            for (int j = 0; j < 3; j++) com.zanked.dancearcade.game.Tickets.award(lv, at(0), p, "test0", 0, true);
            LOG.info("SHOTS gold twice a day {}", com.zanked.dancearcade.game.Tickets.count(p));
            for (int j = 0; j < p.getInventory().items.size(); j++) p.getInventory().setItem(j, new ItemStack(Items.STONE, 64));
            com.zanked.dancearcade.game.Tickets.award(lv, at(0), p, "full", 7, true);
            int n = 0;
            for (ItemEntity e : lv.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(4))) { n += com.zanked.dancearcade.game.Tickets.worth(e.getItem()) * e.getItem().getCount(); e.discard(); }
            LOG.info("SHOTS full bag, on the floor {}", n);
            p.getInventory().clearContent();
            StringBuilder b = new StringBuilder();
            for (int sc : new int[]{0, 1, 500, 2000, 5000, 8000, 15000, 30000, 200000}) b.append(' ').append(sc).append(':').append(com.zanked.dancearcade.game.Tickets.forScore(sc, 9000));
            LOG.info("SHOTS tickets for ducks{}", b);
        });
        cardShots();
        // целый раунд: билеты должны прийти сами
        server("card for ducks", (lv, p) -> { p.getInventory().clearContent(); p.getInventory().setItem(8, Plays.card(3)); });
        open("ducks round", () -> at(4), 1.6);
        for (int i = 0; i < 40; i++) wait(0.5, this::duck);
        until("round over", () -> !((DuckPartyBlockEntity) mc.level.getBlockEntity(at(4))).isPlaying(), 40, () -> {});
        wait(0.8, () -> shot("ducks_tickets"));
        wait(1.0, () -> {
            shot("ducks_tickets2");
            LOG.info("SHOTS ducks round score {} tickets {}", ((DuckPartyBlockEntity) mc.level.getBlockEntity(at(4))).getScore(), TicketFeed.mine());
        });
        close();
        step("shop bench", this::shopBench);
        server("back to creative", (lv, p) -> { p.getInventory().clearContent(); p.setGameMode(GameType.CREATIVE); });
        step("bag", () -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
        wait(0.8, () -> tab(DanceArcadeMod.ARCADE_MACHINES_TAB.get()));
        wait(0.4, () -> { if (mc.screen instanceof CreativeModeInventoryScreen s) s.mouseScrolled(w() / 2.0, h() / 2.0, 0, -20); });
        wait(0.6, () -> shot("tab_tickets"));
        step("shut", () -> mc.setScreen(null));
    }

    // ------------------------------------------------------------------ аркадная карточка
    private static void check(boolean ok, String what) { if (ok) LOG.info("SHOTS ok {}", what); else LOG.error("SHOTS FAILED {}", what); }
    private int plays() { return Plays.count(mc.player)[1]; }

    private void cardShots() {
        boolean cash = net.neoforged.fml.ModList.get().isLoaded("city_coins");
        server("no card", (lv, p) -> { p.getInventory().clearContent(); p.setGameMode(GameType.SURVIVAL); });
        // без карточки ни один автомат не включается, с пустой тоже
        for (int i = 0; i < 9; i++) {
            int k = i;
            tp("front " + i, k * 3 - 12 + 0.5, -3.6, 180, 10);
            wait(0.5, () -> use(at(k), Direction.SOUTH));
            wait(0.6, () -> { check(mc.screen == null && !busy(k), "no card, no game: " + k); if (k == 4) shot("card_none"); });
        }
        server("empty", (lv, p) -> { p.getInventory().clearContent(); p.getInventory().add(Plays.card(0)); });
        tp("front", 4 * 3 - 12 + 0.5, -3.6, 180, 10);
        wait(0.5, () -> use(at(4), Direction.SOUTH));
        wait(0.5, () -> { check(mc.screen == null, "empty card, no game"); shot("card_empty"); });
        // с карточкой: каждая партия списывает ровно одну
        for (int i = 0; i < 9; i++) {
            int k = i;
            server("fresh card", (lv, p) -> { p.getInventory().clearContent(); p.getInventory().add(Plays.card(9)); });
            tp("front " + i, k * 3 - 12 + 0.5, -3.6, 180, 10);
            wait(0.5, () -> use(at(k), Direction.SOUTH));
            boolean later = i == 0 || i == 7 || i == 8;                  // клешня и сила удара берут игру при первом щелчке
            wait(1.4, () -> { check(plays() == (later ? 9 : 8), "opened " + k + " plays " + plays()); if (k == 4) shot("card_spent"); });
            if (later) {
                step("press", () -> click(0.5, 0.5, 0));
                wait(0.6, () -> { check(plays() == 8, "first press " + k + " plays " + plays()); shot("card_press" + k); });
                if (i != 0) {
                    for (int j = 0; j < 2; j++) wait(2.4, () -> click(0.5, 0.5, 0));
                    wait(0.6, () -> { check(plays() == 8, "three hits " + k + " plays " + plays()); shot("card_hits" + k); });
                    wait(2.4, () -> click(0.5, 0.5, 0));
                    wait(0.6, () -> check(plays() == 7, "fourth hit " + k + " plays " + plays()));
                }
            }
            close();
            wait(1.0, () -> {});
        }
        // дино: платишь первым зубом, остальные в этой партии бесплатно
        server("dino card", (lv, p) -> { p.getInventory().clearContent(); p.getInventory().add(Plays.card(9)); p.teleportTo(lv, dino(1).getX() + 0.5, o.getY(), dino(1).getZ() + 1.8, 180, 20); });
        wait(0.6, () -> use(dino(1), Direction.SOUTH));
        wait(1.4, () -> check(plays() == 9, "dino opened " + plays()));
        for (int j = 0; j < 3; j++) {
            int t = j;
            wait(0.8, () -> PacketDistributor.sendToServer(new com.zanked.dancearcade.network.DinoActionPayload(dino(1), com.zanked.dancearcade.network.DinoActionPayload.ACTION_PRESS, t)));
            wait(0.5, () -> LOG.info("SHOTS dino tooth {} plays {}", t, plays()));
        }
        close();
        // танцы
        server("dance card", (lv, p) -> { p.getInventory().clearContent(); p.getInventory().add(Plays.card(2)); p.teleportTo(lv, dance(1).getX() + 0.5, o.getY(), dance(1).getZ() - 3.2, 0, 10); });
        wait(0.8, () -> use(dance(1), Direction.NORTH));
        wait(1.0, () -> { check(plays() == 1, "dance plays " + plays()); shot("card_dance"); });
        server("stop dance", (lv, p) -> { if (lv.getBlockEntity(dance(1)) instanceof com.zanked.dancearcade.block.ArcadeMachineBlockEntity be) be.stopGame(p); });
        // лавка: наборы
        server("to the shop", (lv, p) -> {
            p.getInventory().clearContent();
            if (cash) for (String[] b : new String[][]{{"city_coins:bill_10", "2"}, {"city_coins:bill_5", "1"}}) p.getInventory().add(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(b[0])), Integer.parseInt(b[1])));
            else p.getInventory().add(new ItemStack(Items.EMERALD, 4));
            p.teleportTo(lv, lot(0).getX() + 1, o.getY(), lot(0).getZ() + 2.2, 180, 10);
        });
        wait(1.0, () -> use(lot(0).east(), Direction.SOUTH));
        wait(1.6, () -> { cursor(0.02, 0.5); LOG.info("SHOTS cards reachable {} of 17", reach(17, (x, y) -> MiniArcadeCameraController.pickPrize(x, y, w(), h()))); });
        wait(0.6, () -> shot("card_shop"));
        for (int i = 14; i < 17; i++) {
            int k = i;
            step("aim card", () -> aim(k));
            wait(0.7, () -> shot("card_shop" + (k - 14)));
        }
        step("aim", () -> aim(16));
        wait(0.4, () -> buy(16));
        wait(0.3, () -> { check(plays() == 0, "asked first"); shot("card_sure"); buy(16); });
        wait(0.35, () -> shot("card_fly"));
        wait(1.2, () -> { check(plays() == 20, "bought 20: " + plays() + " " + bag()); aim(14); });
        wait(0.6, () -> { shot("card_topup"); buy(14); });
        wait(0.4, () -> buy(14));
        wait(1.2, () -> { if (cash) check(plays() == 25 && Plays.count(mc.player)[0] == 1, "topped up: " + plays() + " " + bag()); else check(plays() == 25 && Plays.count(mc.player)[0] == 1, "topped up: " + plays() + " " + bag()); shot("card_after"); });
        step("poor", () -> aim(15));
        wait(0.4, () -> buy(15));
        wait(0.4, () -> buy(15));
        wait(0.4, () -> { check(plays() == 25, "too poor: " + plays() + " " + bag()); shot("card_poor"); });
        close();
        server("in hand", (lv, p) -> { p.getInventory().clearContent(); for (int i = 0; i < 9; i++) p.getInventory().setItem(i, Plays.card(new int[]{7, 20, 0, 1, 3, 10, 13, 19, 99}[i])); p.teleportTo(lv, o.getX() + 0.5, o.getY(), o.getZ() + 3, 180, 6); });
        step("slot", () -> mc.player.getInventory().selected = 0);
        wait(1.0, () -> shot("card_hand"));
        step("bag", () -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
        wait(0.8, () -> shot("card_bag"));
        step("shut", () -> mc.setScreen(null));
    }

    /** Идёт ли на автомате игра, по данным с сервера. */
    private boolean busy(int k) {
        var be = mc.level.getBlockEntity(at(k));
        if (be instanceof DuckPartyBlockEntity d) return d.isPlaying();
        if (be instanceof com.zanked.dancearcade.block.WhacAMoleBlockEntity d) return d.isPlaying();
        if (be instanceof com.zanked.dancearcade.block.CottonCandyMachineBlockEntity d) return d.isSpinning();
        return false;
    }

    private com.zanked.dancearcade.game.PrizeShelf.Offer[] prizes() { return ((PrizeShopBlockEntity) mc.level.getBlockEntity(lot(0))).offers(); }
    private int things() { int n = 0; for (ItemStack i : mc.player.getInventory().items) if (com.zanked.dancearcade.game.Tickets.worth(i) == 0) n += i.getCount(); return n; }
    private double[] prize(int i) { return find((x, y) -> MiniArcadeCameraController.pickPrize(x, y, w(), h()) == i); }
    private void aim(int i) { double[] c = prize(i); if (c != null) cursor(c[0], c[1]); else LOG.info("SHOTS cannot aim at {}", i); }
    private void buy(int i) { double[] c = prize(i); if (c != null) click(c[0], c[1], 0); }

    private void duck() {
        var be = (DuckPartyBlockEntity) mc.level.getBlockEntity(at(4));
        double[] c = find((x, y) -> {
            int d = MiniArcadeCameraController.pickDuck(be, x, y, w(), h(), 1f);
            return d >= 0 && be.getDuckType(d) != 2;
        });
        if (c != null && be.isPlaying()) click(c[0], c[1], 0);
    }

    /** Сколько времени и вершин стоит одна лавка вблизи. */
    private void shopBench() {
        var be = mc.level.getBlockEntity(lot(1));
        var r = mc.getBlockEntityRenderDispatcher().getRenderer(be);
        var mem = new java.util.HashMap<net.minecraft.client.renderer.RenderType, com.mojang.blaze3d.vertex.ByteBufferBuilder>();
        var cam = mc.gameRenderer.getMainCamera().getPosition();
        long best = Long.MAX_VALUE;
        int verts = 0;
        for (int round = 0; round < 600; round++) {
            var open = new java.util.LinkedHashMap<net.minecraft.client.renderer.RenderType, com.mojang.blaze3d.vertex.BufferBuilder>();
            net.minecraft.client.renderer.MultiBufferSource src = rt -> open.computeIfAbsent(rt, k -> new com.mojang.blaze3d.vertex.BufferBuilder(mem.computeIfAbsent(k, x -> new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 20)), k.mode(), k.format()));
            var ps = new com.mojang.blaze3d.vertex.PoseStack();
            ps.translate(be.getBlockPos().getX() - cam.x, be.getBlockPos().getY() - cam.y, be.getBlockPos().getZ() - cam.z);
            long t = cpu();
            r.render(be, 0.5f, ps, src, 0xF000F0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
            t = cpu() - t;
            if (round > 300) best = Math.min(best, t);
            verts = 0;
            for (var b : open.values()) try (var d = b.build()) { if (d != null) verts += d.drawState().vertexCount(); }
        }
        for (var m : mem.values()) m.close();
        LOG.info("SHOTS shop bench {} vertices {} ms, distance {}", verts, String.format("%.3f", best / 1e6), String.format("%.1f", Math.sqrt(be.getBlockPos().distToCenterSqr(cam))));
    }

    // ------------------------------------------------------------------ на настоящем сервере: сообщения проходят по сети
    private void net() {
        until("joined", () -> mc.level != null && mc.player != null && mc.screen == null, 400, () -> {});
        wait(8, () -> {
            o = new BlockPos(8, mc.level.getMinBuildHeight() + 4, 8);
            shot("net_world");
        });
        go(1, 1.8);
        int[] moved = {0};
        float[] last = {0, 0};
        for (int i = 0; i < 60; i++) wait(0.1, () -> {
            var be = (AirHockeyBlockEntity) mc.level.getBlockEntity(ShotsServer.at(o, 1));
            cursor(0.5 + be.getPuckX(1) * 0.55, be.getPuckZ(1) > 0 ? 0.62 : 0.70);
            if (Math.hypot(be.getPuckX(1) - last[0], be.getPuckZ(1) - last[1]) > 0.004) moved[0]++;
            last[0] = be.getPuckX(1);
            last[1] = be.getPuckZ(1);
        });
        wait(0.1, () -> {
            var be = (AirHockeyBlockEntity) mc.level.getBlockEntity(ShotsServer.at(o, 1));
            LOG.info("SHOTS net hockey {}:{} moved {} of 60", be.getScore1(), be.getScore2(), moved[0]);
            shot("net_hockey");
        });
        close();
        go(0, 1.6);
        wait(0.6, () -> cursor(0.5, 0.5));
        wait(1.0, () -> click(0.5, 0.5, 0));
        float[] low = {0};
        for (int i = 0; i < 30; i++) wait(0.1, () -> low[0] = Math.max(low[0], ((ClawMachineBlockEntity) mc.level.getBlockEntity(ShotsServer.at(o, 0))).getClawDrop(1)));
        wait(1.0, () -> {
            var be = (ClawMachineBlockEntity) mc.level.getBlockEntity(ShotsServer.at(o, 0));
            LOG.info("SHOTS net claw lowest {} phase {} wins {} result {} bag {}", low[0], be.getPhase(), be.getWinsCount(), be.getLastResult(), bag());
            shot("net_claw");
        });
        close();
        go(3, 2.2);
        wait(0.5, () -> click(0.5, 0.5, 0));
        wait(0.4, () -> {
            var be = (KingHammerBlockEntity) mc.level.getBlockEntity(ShotsServer.at(o, 3));
            LOG.info("SHOTS net hammer score {} ready {} bar {}", be.getLastScore(), be.getReady(1), be.getBarLevel(1));
            shot("net_hammer");
        });
        wait(1.0, () -> {
            LOG.info("SHOTS net hammer tickets {}", bag());
            shot("net_ticket");
        });
        close();
        go(2, 1.6);
        wait(0.4, () -> {
            var be = (DuckPartyBlockEntity) mc.level.getBlockEntity(ShotsServer.at(o, 2));
            double[] c = find((x, y) -> MiniArcadeCameraController.pickDuck(be, x, y, w(), h(), 1f) >= 0);
            if (c != null) click(c[0], c[1], 0);
        });
        wait(0.5, () -> LOG.info("SHOTS net duck score {}", ((DuckPartyBlockEntity) mc.level.getBlockEntity(ShotsServer.at(o, 2))).getScore()));
        close();
        go(5, 2.4);
        wait(0.5, () -> {
            double[] c = find((x, y) -> MiniArcadeCameraController.pickPrize(x, y, w(), h()) == 6);
            LOG.info("SHOTS net shop {} turn {}", mc.screen, ((PrizeShopBlockEntity) mc.level.getBlockEntity(ShotsServer.at(o, 5))).turn());
            if (c != null) click(c[0], c[1], 0);
        });
        wait(1.0, () -> {
            LOG.info("SHOTS net shop serving {} bag {}", ((PrizeShopBlockEntity) mc.level.getBlockEntity(ShotsServer.at(o, 5))).serveSlot(), bag());
            shot("net_shop");
        });
        close();
        step("done", () -> {
            LOG.info("SHOTS finished: {} shots", shots);
            mc.stop();
        });
    }

    private void go(int i, double dz) {
        step("go " + i, () -> {
            BlockPos b = ShotsServer.at(o, i);
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.2f %d %.2f 180 10", b.getX() + 0.5, b.getY(), b.getZ() + 0.5 + dz));
        });
        wait(1.5, () -> use(ShotsServer.at(o, i), Direction.SOUTH));
        wait(1.2, () -> {});
    }

    private static void put(ServerLevel lv, BlockPos p, Block b, Direction f, int color) {
        var s = b.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, f);
        lv.setBlock(p, s.hasProperty(ArcColor.COLOR) ? s.setValue(ArcColor.COLOR, color) : s, 3);
    }

    // ------------------------------------------------------------------ игра на каждом автомате
    private void open(String name, java.util.function.Supplier<BlockPos> pos, double dz) {
        server("go " + name, (lv, p) -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            BlockPos b = pos.get();
            p.teleportTo(lv, b.getX() + 0.5, b.getY() == o.getY() ? b.getY() : o.getY(), b.getZ() + 0.5 + dz, dz > 0 ? 180 : 0, 10);
        });
        wait(0.8, () -> use(pos.get(), dz > 0 ? Direction.SOUTH : Direction.NORTH));
        wait(1.2, () -> {});
    }

    private void play() {
        BlockPos[] none = {};
        open("claw", () -> at(0), 1.6);
        step("claw state", () -> LOG.info("SHOTS claw screen {}", mc.screen));
        wait(0.2, () -> shot("claw_idle"));
        step("aim", () -> cursor(0.5, 0.5));
        wait(1.0, () -> click(0.5, 0.5, 0));
        wait(0.6, () -> shot("claw_down"));
        wait(0.7, () -> shot("claw_grab"));
        wait(0.6, () -> shot("claw_up"));
        wait(0.7, () -> shot("claw_carry"));
        wait(1.5, () -> {
            shot("claw_done");
            LOG.info("SHOTS claw wins {} items {}", ((ClawMachineBlockEntity) mc.level.getBlockEntity(at(0))).getWinsCount(), bag());
        });
        close();

        open("cotton", () -> at(1), 1.8);
        wait(0.1, () -> shot("cotton_spin"));
        wait(1.0, () -> shot("cotton_big"));
        wait(1.5, () -> {
            shot("cotton_done");
            LOG.info("SHOTS cotton items {}", bag());
        });

        open("hockey", () -> at(2), 1.8);
        wait(0.2, () -> shot("hockey"));
        for (int i = 0; i < 40; i++) wait(0.12, () -> {
            var be = (AirHockeyBlockEntity) mc.level.getBlockEntity(at(2));
            double x = 0.5 + be.getPuckX(1) * 0.55, y = be.getPuckZ(1) > 0 ? 0.62 : 0.70;
            cursor(x, y);
        });
        wait(0.1, () -> {
            var be = (AirHockeyBlockEntity) mc.level.getBlockEntity(at(2));
            LOG.info("SHOTS hockey {}:{} puck {} {} mallet {} {}", be.getScore1(), be.getScore2(), be.getPuckX(1), be.getPuckZ(1), be.getP1X(1), be.getP1Z(1));
            shot("hockey2");
        });
        close();

        open("mole", () -> at(3), 1.6);
        wait(1.0, () -> {
            LOG.info("SHOTS holes reachable {} of 7", reach(7, (x, y) -> MoleCameraController.pickHoleFromScreen(x, y, w(), h())));
            shot("mole");
        });
        for (int i = 0; i < 12; i++) wait(0.35, () -> {
            var be = (WhacAMoleBlockEntity) mc.level.getBlockEntity(at(3));
            for (int q = 0; q < 7; q++) if (be.getMoleType(q) == 1 || be.getMoleType(q) == 2) {
                int hole = q;
                double[] c = find((x, y) -> MoleCameraController.pickHoleFromScreen(x, y, w(), h()) == hole);
                if (c != null) {
                    cursor(c[0], c[1]);
                    click(c[0], c[1], 0);
                }
                break;
            }
        });
        wait(0.06, () -> shot("mole_hit"));
        wait(0.5, () -> {
            var be = (WhacAMoleBlockEntity) mc.level.getBlockEntity(at(3));
            LOG.info("SHOTS mole score {} combo {}", be.getScore(), be.getCombo());
            shot("mole_score");
        });
        close();

        open("ducks", () -> at(4), 1.6);
        wait(0.6, () -> {
            cursor(0.6, 0.45);
            shot("ducks");
        });
        for (int i = 0; i < 10; i++) wait(0.4, () -> {
            var be = (DuckPartyBlockEntity) mc.level.getBlockEntity(at(4));
            double[] c = find((x, y) -> {
                int d = MiniArcadeCameraController.pickDuck(be, x, y, w(), h(), 1f);
                return d >= 0 && be.getDuckType(d) != 2;
            });
            if (c != null) {
                cursor(c[0], c[1]);
                click(c[0], c[1], 0);
            }
        });
        wait(0.1, () -> {
            shot("ducks_hit");
            LOG.info("SHOTS ducks score {}", ((DuckPartyBlockEntity) mc.level.getBlockEntity(at(4))).getScore());
        });
        close();

        open("cat", () -> at(5), 1.6);
        wait(0.4, () -> shot("cat"));
        for (int i = 0; i < 14; i++) {
            int k = i;
            wait(0.3, () -> {
                var be = (CatSlapBlockEntity) mc.level.getBlockEntity(at(5));
                if (be.getPawLunge(1) > 0.6f && !cat) {
                    cat = true;
                    shot("cat_paw");
                }
                for (int q = 0; q < 3; q++) if (be.isFishVisible(q) && be.getFishType(q) != 3 && Math.abs(be.getFishX(q, 1)) < 0.35f) {
                    float want = be.getFishX(q, 1);
                    double[] c = find((x, y) -> {
                        Float f = MiniArcadeCameraController.pickBelt(x, y, w(), h());
                        return y > h() * 0.55 && f != null && Math.abs(f - want) < 0.03;
                    });
                    if (c != null && k % 2 == 0) click(c[0], c[1], 0);
                    break;
                }
            });
        }
        until("cat stunned or later", () -> ((CatSlapBlockEntity) mc.level.getBlockEntity(at(5))).isCatStunned() || since() > 9, 12, () -> {
            var be = (CatSlapBlockEntity) mc.level.getBlockEntity(at(5));
            LOG.info("SHOTS cat score {} stolen {} stunned {}", be.getScore(), be.getStolenCount(), be.isCatStunned());
            shot("cat_later");
        });
        close();

        open("capy", () -> at(6), 1.7);
        wait(0.4, () -> shot("capy"));
        until("mouth", () -> ((FeedCapybaraBlockEntity) mc.level.getBlockEntity(at(6))).getJawOpen(1) > 0.8f, 10, () -> click(0.5, 0.5, 0));
        wait(0.22, () -> shot("capy_toss"));
        wait(0.4, () -> shot("capy_yum"));
        until("mouth closed", () -> ((FeedCapybaraBlockEntity) mc.level.getBlockEntity(at(6))).getJawOpen(1) < 0.03f, 10, () -> click(0.5, 0.5, 0));
        wait(0.3, () -> shot("capy_bounce"));
        step("capy score", () -> LOG.info("SHOTS capy score {}", ((FeedCapybaraBlockEntity) mc.level.getBlockEntity(at(6))).getScore()));
        close();

        open("hammer", () -> at(7), 2.2);
        wait(0.4, () -> shot("hammer_ready"));
        until("center", () -> meter(0.19f) > 0.49 && meter(0.19f) < 0.51 || since() > 6, 12, () -> click(0.5, 0.5, 0));
        wait(0.08, () -> shot("hammer_down"));
        wait(0.12, () -> shot("hammer_hit"));
        wait(0.9, () -> {
            shot("hammer_bar");
            LOG.info("SHOTS hammer {}", ((KingHammerBlockEntity) mc.level.getBlockEntity(at(7))).getLastScore());
        });
        close();
        wait(1.6, () -> shot("hammer_rest"));

        open("boxing", () -> at(8), 2.0);
        wait(0.3, () -> shot("boxing"));
        until("center", () -> meter(0.22f) > 0.45 && meter(0.22f) < 0.55 || since() > 6, 12, () -> click(0.5, 0.5, 0));
        wait(0.2, () -> shot("boxing_hit"));
        wait(0.9, () -> {
            shot("boxing_score");
            LOG.info("SHOTS boxing {}", ((BoxingMachineBlockEntity) mc.level.getBlockEntity(at(8))).getLastScore());
        });
        close();

        open("dino", () -> dino(1), 1.4);
        wait(0.8, () -> {
            LOG.info("SHOTS teeth reachable {} of 11", reach(11, (x, y) -> DinoCameraController.pickToothFromScreen(x, y, w(), h(), (DinoDentistBlockEntity) mc.level.getBlockEntity(dino(1)))));
            shot("dino");
        });
        for (int i = 0; i < 11; i++) {
            int t = i;
            wait(0.5, () -> {
                var be = (DinoDentistBlockEntity) mc.level.getBlockEntity(dino(1));
                if (be.isSnapped() || be.isWon()) return;
                double[] c = find((x, y) -> DinoCameraController.pickToothFromScreen(x, y, w(), h(), be) == t);
                if (c != null) {
                    cursor(c[0], c[1]);
                    click(c[0], c[1], 0);
                } else LOG.info("SHOTS tooth {} not found", t);
            });
            wait(0.12, () -> {
                var be = (DinoDentistBlockEntity) mc.level.getBlockEntity(dino(1));
                if (t == 4 || (be.isSnapped() || be.isWon()) && !snap) {
                    if (be.isSnapped() || be.isWon()) snap = true;
                    shot("dino_" + t + (be.isSnapped() ? "_snap" : be.isWon() ? "_won" : ""));
                }
            });
        }
        close();
        wait(0.6, () -> shot("dino_after"));

        open("dance", () -> dance(1), -1.7);
        wait(1.5, () -> shot("dance"));
        for (int i = 0; i < 4; i++) {
            int lane = i;
            wait(0.4, () -> {
                var be = (ArcadeMachineBlockEntity) mc.level.getBlockEntity(dance(1));
                be.triggerLocalPadGlow(lane);
                PacketDistributor.sendToServer(new DanceActionPayload(dance(1), lane));
            });
        }
        wait(0.1, () -> shot("dance_step"));
        step("third", () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        wait(1.0, () -> {
            var be = (ArcadeMachineBlockEntity) mc.level.getBlockEntity(dance(1));
            be.triggerLocalPadGlow(2);
            PacketDistributor.sendToServer(new DanceActionPayload(dance(1), 2));
        });
        wait(0.15, () -> shot("dance_third"));
        step("stop", () -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            PacketDistributor.sendToServer(new DanceActionPayload(dance(1), -1));
        });
        wait(0.5, () -> LOG.info("SHOTS dance playing {}", ((ArcadeMachineBlockEntity) mc.level.getBlockEntity(dance(1))).isPlaying()));
    }

    private boolean cat, snap;

    // ------------------------------------------------------------------ игрушки: рамки, инвентарь, рука, нажатие
    private static List<ItemStack> toys() {
        var l = new java.util.ArrayList<ItemStack>();
        for (var i : net.minecraft.core.registries.BuiltInRegistries.ITEM) if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i).getNamespace().equals("dancearcade") && !(i instanceof net.minecraft.world.item.BlockItem)) l.add(new ItemStack(i));
        return l;
    }

    private void toyBench(net.minecraft.world.item.ItemDisplayContext ctx) {
        var mem = new java.util.HashMap<net.minecraft.client.renderer.RenderType, com.mojang.blaze3d.vertex.ByteBufferBuilder>();
        var list = toys();
        var each = new StringBuilder();
        long best = Long.MAX_VALUE;
        int verts = 0;
        for (int round = 0; round < 600; round++) {
            var open = new java.util.LinkedHashMap<net.minecraft.client.renderer.RenderType, com.mojang.blaze3d.vertex.BufferBuilder>();
            net.minecraft.client.renderer.MultiBufferSource src = rt -> open.computeIfAbsent(rt, k -> new com.mojang.blaze3d.vertex.BufferBuilder(mem.computeIfAbsent(k, x -> new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 20)), k.mode(), k.format()));
            long t = cpu();
            for (var i : list) {
                var ps = new com.mojang.blaze3d.vertex.PoseStack();
                if (ctx == net.minecraft.world.item.ItemDisplayContext.GUI) ps.scale(16, -16, 16);
                else ps.translate(0.5, -0.5, -0.8);
                mc.getItemRenderer().renderStatic(i, ctx, 0xF000F0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, ps, src, mc.level, 0);
            }
            t = cpu() - t;
            if (round > 300) best = Math.min(best, t);
            verts = 0;
            for (var b : open.values()) try (var d = b.build()) { if (d != null) verts += d.drawState().vertexCount(); }
        }
        for (var m : mem.values()) m.close();
        LOG.info("SHOTS toybench {} {} toys: {} vertices, {} ms", ctx, list.size(), verts, String.format("%.3f", best / 1e6));
    }

    private void toyShots() {
        server("frames", (lv, p) -> {
            p.getInventory().clearContent();
            var l = toys();
            BlockPos w = o.offset(60, 0, 0);
            for (int x = 0; x < 11; x++) for (int y = -1; y < 5; y++) for (int z = 0; z <= 6; z++) {
                boolean wall = z == 0, floor = y == -1;
                if (wall || floor) lv.setBlock(w.offset(x, y, z), wall ? Blocks.SMOOTH_QUARTZ.defaultBlockState() : Blocks.CHERRY_PLANKS.defaultBlockState(), 2);
            }
            for (int i = 0; i < l.size(); i++) {
                var f = new net.minecraft.world.entity.decoration.ItemFrame(lv, w.offset(i % 11, 3 - i / 11, 1), Direction.SOUTH);
                f.setItem(l.get(i), false);
                lv.addFreshEntity(f);
            }
            for (int i = 0; i < Math.min(36, l.size()); i++) p.getInventory().setItem(i, l.get(i).copy());
            p.teleportTo(lv, w.getX() + 3.2, o.getY(), w.getZ() + 3.6, 180, -4);
        });
        wait(3, () -> { mc.gui.setOverlayMessage(net.minecraft.network.chat.Component.empty(), false); mc.options.hideGui = true; });
        wait(0.5, () -> shot("frames_left"));
        step("wall", () -> LOG.info("SHOTS wall on client {} floor {} sections {}", mc.level.getBlockState(o.offset(63, 1, 0)), mc.level.getBlockState(o.offset(63, -1, 3)), mc.levelRenderer.countRenderedSections()));
        step("reload", () -> mc.levelRenderer.allChanged());
        wait(4, () -> shot("frames_reload"));
        step("move", () -> mc.player.setPos(o.getX() + 60 + 7.8, o.getY(), o.getZ() + 3.6));
        wait(0.8, () -> { shot("frames_right"); mc.options.hideGui = false; });
        step("bench", () -> { toyBench(net.minecraft.world.item.ItemDisplayContext.GUI); toyBench(net.minecraft.world.item.ItemDisplayContext.FIXED); });
        step("big gui", () -> { mc.options.guiScale().set(3); mc.resizeDisplay(); mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)); });
        wait(0.6, () -> tab(net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.get(net.minecraft.world.item.CreativeModeTabs.INVENTORY)));
        wait(0.8, () -> { cursor(0.02, 0.02); });
        wait(0.6, () -> shot("toys_inventory"));
        step("small gui", () -> { mc.setScreen(null); mc.options.guiScale().set(2); mc.resizeDisplay(); });
        var names = List.of("tamagotchi", "tamagotchi_mint", "water_ring_game", "keycap_clicker_white", "kinetic_sand", "slime_jar", "mesh_slime_ball", "pop_it", "taba_paw", "butter_squishy", "chocolate_squishy", "croissant_squishy",
                "macaron_strawberry_squishy", "oreo_squishy", "cheese_squishy", "gummy_bear_pink", "cotton_candy_rainbow", "bubble_wand_yellow", "bubble_wand_blue", "plush_cat_blue");
        for (String n : names) {
            server("hold " + n, (lv, p) -> {
                p.getInventory().clearContent();
                p.getInventory().setItem(0, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("dancearcade", n))));
            });
            step("slot", () -> { mc.player.getInventory().selected = 0; mc.player.setYRot(90); mc.player.setXRot(-12); mc.player.setPos(o.getX() + 60 + 2, o.getY(), o.getZ() + 5); });
            wait(1.1, () -> shot("t_" + n));
            step("press", () -> { mc.options.keyUse.setDown(true); net.minecraft.client.KeyMapping.click(mc.options.keyUse.getKey()); });
            wait(n.equals("kinetic_sand") ? 0.25 : n.equals("pop_it") ? 1.6 : 0.6, () -> { shot("t_" + n + "_use"); });
            if (n.equals("kinetic_sand")) wait(0.1, () -> shot("t_" + n + "_use2"));
            step("release", () -> mc.options.keyUse.setDown(false));
        }
        server("many bubbles", (lv, p) -> {
            for (int i = 0; i < 16; i++) lv.addFreshEntity(com.zanked.dancearcade.entity.SoapBubbleEntity.create(lv, new Vec3(o.getX() + 60 + 3 + i % 6 * 0.8, o.getY() + 1 + i / 6 * 0.7, o.getZ() + 1.6 + i % 3 * 0.4), Vec3.ZERO, 0.16f + i % 5 * 0.05f, i % 5));
        });
        step("look", () -> { mc.player.setPos(o.getX() + 60 + 5, o.getY(), o.getZ() + 4.5); mc.player.setYRot(180); mc.player.setXRot(0); });
        wait(0.6, () -> shot("bubbles"));
        server("third", (lv, p) -> {
            p.getInventory().setItem(0, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("dancearcade", "tamagotchi"))));
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("dancearcade", "taba_paw"))));
            for (int i = 0; i < 5; i++) {
                var e = new ItemEntity(lv, o.getX() + 60 + 3 + i, o.getY() + 0.3, o.getZ() + 2.5, toys().get(i * 7));
                e.setDeltaMovement(0, 0, 0);
                e.setPickUpDelay(400);
                lv.addFreshEntity(e);
            }
        });
        step("front", () -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        wait(1.0, () -> shot("toys_third"));
        step("first", () -> { mc.options.setCameraType(CameraType.FIRST_PERSON); mc.player.setXRot(24); });
        wait(0.8, () -> shot("toys_ground"));
        server("empty hands", (lv, p) -> p.getInventory().clearContent());
    }

    private void tab(net.minecraft.world.item.CreativeModeTab t) {
        if (mc.screen instanceof CreativeModeInventoryScreen s) try {
            var m = CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", net.minecraft.world.item.CreativeModeTab.class);
            m.setAccessible(true);
            m.invoke(s, t);
        } catch (ReflectiveOperationException e) {
            LOG.info("SHOTS no tab {}", e.toString());
        }
    }

    // ------------------------------------------------------------------ предметы, краска, добыча
    private void items() {
        server("give", (lv, p) -> {
            p.getInventory().clearContent();
            for (int i = 0; i < 9; i++) p.getInventory().setItem(i, ArcColor.stack(machines().get(i), i % 5));
            for (int i = 0; i < 8; i++) p.getInventory().setItem(9 + i, new ItemStack(single().get(i)));
            var pl = List.of(DanceArcadeMod.PLUSH_CAT_BLUE.get(), DanceArcadeMod.PLUSH_CAT_WHITE.get(), DanceArcadeMod.PLUSH_CAT_PURPLE.get(), DanceArcadeMod.PLUSH_CHICK.get(), DanceArcadeMod.PLUSH_CAPYBARA.get(),
                    DanceArcadeMod.PLUSH_BUNNY.get(), DanceArcadeMod.PLUSH_FROG.get(), DanceArcadeMod.PLUSH_PENGUIN.get(), DanceArcadeMod.PLUSH_STAR_CAT.get());
            for (int i = 0; i < 9; i++) p.getInventory().setItem(18 + i, new ItemStack(pl.get(i)));
            p.getInventory().selected = 0;
            p.teleportTo(lv, o.getX() + 0.5, o.getY(), o.getZ() + 1.5, 180, 4);
        });
        step("slot", () -> mc.player.getInventory().selected = 0);
        wait(1.5, () -> shot("hand_claw"));
        step("slot", () -> mc.player.getInventory().selected = 2);
        wait(1.0, () -> shot("hand_hockey"));
        server("plush", (lv, p) -> p.getInventory().setItem(3, new ItemStack(DanceArcadeMod.PLUSH_FROG.get())));
        step("slot", () -> mc.player.getInventory().selected = 3);
        wait(1.0, () -> shot("hand_plush"));
        step("third", () -> { mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); mc.player.getInventory().selected = 0; });
        wait(1.0, () -> shot("hand_third"));
        step("first", () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        step("inventory", () -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
        wait(0.6, () -> {
            if (mc.screen instanceof CreativeModeInventoryScreen s) try {
                var m = CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", net.minecraft.world.item.CreativeModeTab.class);
                m.setAccessible(true);
                m.invoke(s, DanceArcadeMod.ARCADE_MACHINES_TAB.get());
            } catch (ReflectiveOperationException e) {
                LOG.info("SHOTS no tab {}", e.toString());
            }
        });
        wait(1.0, () -> shot("creative"));
        step("survival tab", () -> {
            if (mc.screen instanceof CreativeModeInventoryScreen s) try {
                var m = CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", net.minecraft.world.item.CreativeModeTab.class);
                m.setAccessible(true);
                m.invoke(s, net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.get(net.minecraft.world.item.CreativeModeTabs.INVENTORY));
            } catch (ReflectiveOperationException e) {
                LOG.info("SHOTS no tab {}", e.toString());
            }
        });
        wait(1.0, () -> shot("inventory"));
        step("close", () -> mc.setScreen(null));

        // краска
        server("dye", (lv, p) -> {
            p.getInventory().clearContent();
            p.getInventory().setItem(0, new ItemStack(Items.LIGHT_BLUE_DYE));
            p.teleportTo(lv, at(0).getX() + 0.5, o.getY(), at(0).getZ() + 2.2, 180, 4);
        });
        step("slot", () -> mc.player.getInventory().selected = 0);
        wait(1.0, () -> use(at(0), Direction.SOUTH));
        wait(1.0, () -> {
            LOG.info("SHOTS dyed to {} screen {}", mc.level.getBlockState(at(0)).getValue(ArcColor.COLOR), mc.screen);
            shot("dyed");
        });
        // добыча
        server("break", (lv, p) -> {
            p.setGameMode(GameType.SURVIVAL);
            for (int i = 0; i < 9; i++) lv.destroyBlock(at(i), true, p);
            for (int i = 0; i < 4; i++) {
                lv.destroyBlock(dance(i), true, p);
                lv.destroyBlock(dino(i), true, p);
            }
            StringBuilder s = new StringBuilder();
            for (ItemEntity e : lv.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(20))) s.append(' ').append(e.getItem().getItem()).append(':').append(ArcColor.of(e.getItem(), -1)).append('x').append(e.getItem().getCount());
            LOG.info("SHOTS drops{}", s);
        });
        wait(1.5, () -> shot("drops"));
    }

    // ------------------------------------------------------------------ помощники
    private interface Pick { int at(double x, double y); }
    private interface Test { boolean ok(double x, double y); }
    private int w() { return mc.getWindow().getGuiScaledWidth(); }
    private int h() { return mc.getWindow().getGuiScaledHeight(); }

    private int reach(int n, Pick p) {
        boolean[] ok = new boolean[n];
        int c = 0;
        for (int y = 0; y < h(); y += 2) for (int x = 0; x < w(); x += 2) {
            int k = p.at(x, y);
            if (k >= 0 && !ok[k]) {
                ok[k] = true;
                c++;
            }
        }
        return c;
    }

    /** Середина области, где условие верно, в долях экрана. */
    private double[] find(Test t) {
        double sx = 0, sy = 0;
        int n = 0;
        for (int y = 0; y < h(); y += 2) for (int x = 0; x < w(); x += 2) if (t.ok(x, y)) {
            sx += x;
            sy += y;
            n++;
        }
        if (n == 0) return null;
        double mx = sx / n, my = sy / n;
        if (t.ok(mx, my)) return new double[]{mx / w(), my / h()};
        for (int y = 0; y < h(); y += 2) for (int x = 0; x < w(); x += 2) if (t.ok(x, y)) return new double[]{(double) x / w(), (double) y / h()};
        return null;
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

    private double meter(float speed) {
        return 0.5 + 0.5 * net.minecraft.util.Mth.sin((mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(true)) * speed);
    }

    private double since() { return (System.nanoTime() - stepAt) / 1e9; }

    private String bag() {
        StringBuilder s = new StringBuilder();
        for (ItemStack i : mc.player.getInventory().items) if (!i.isEmpty()) s.append(i).append(' ');
        return s.toString();
    }

    private void close() {
        step("close", () -> { if (mc.screen != null) mc.screen.onClose(); });
        wait(0.7, () -> {});
    }

    private void use(BlockPos p, Direction side) {
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(p).relative(side, 0.5), side, p, false));
    }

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

    // ------------------------------------------------------------------ дино вдалеке замирает, вблизи оживает
    private BlockPos herd(int i) { return o.offset(60 + i % 10 * 2, 0, 60 + i / 10 * 2); }

    private void dinoFar() {
        server("herd", (lv, p) -> {
            for (int x = -2; x < 22; x++) for (int z = -2; z < 9; z++) lv.setBlock(o.offset(60 + x, -1, 60 + z), Blocks.CHERRY_PLANKS.defaultBlockState(), 2);
            for (int i = 0; i < 40; i++) put(lv, herd(i), single().get(4 + i % 4), Direction.SOUTH, 0);
        });
        for (double d : new double[]{46, 20, 5, 31, 46, 110}) {
            tp("herd " + d, 69, 66 + d, 180, d < 10 ? 20 : 2);
            step("fov", () -> { mc.options.hideGui = true; mc.options.fov().set(d > 40 ? 30 : 70); });
            wait(d > 100 ? 6 : 4, () -> {
                int still = 0, gone = 0;
                for (int i = 0; i < 40; i++) if (mc.level.getBlockEntity(herd(i)) instanceof DinoDentistBlockEntity b) { if (b.isStill()) still++; if (b.isStillLong()) gone++; }
                LOG.info("SHOTS herd at {}: still {} chunk only {}", d, still, gone);
                shot("herd_" + (int) d);
                herdBench();
            });
        }
        step("fov back", () -> { mc.options.hideGui = false; mc.options.fov().set(70); });
    }

    private void herdBench() {
        var mem = new java.util.HashMap<net.minecraft.client.renderer.RenderType, com.mojang.blaze3d.vertex.ByteBufferBuilder>();
        var cam = mc.gameRenderer.getMainCamera().getPosition();
        long best = Long.MAX_VALUE;
        int verts = 0;
        for (int round = 0; round < 300; round++) {
            var open = new java.util.LinkedHashMap<net.minecraft.client.renderer.RenderType, com.mojang.blaze3d.vertex.BufferBuilder>();
            net.minecraft.client.renderer.MultiBufferSource src = rt -> open.computeIfAbsent(rt, k -> new com.mojang.blaze3d.vertex.BufferBuilder(mem.computeIfAbsent(k, x -> new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 20)), k.mode(), k.format()));
            long t = cpu();
            for (int i = 0; i < 40; i++) {
                var be = mc.level.getBlockEntity(herd(i));
                if (be == null) continue;
                var ps = new com.mojang.blaze3d.vertex.PoseStack();
                var p = be.getBlockPos();
                ps.translate(p.getX() - cam.x, p.getY() - cam.y, p.getZ() - cam.z);
                mc.getBlockEntityRenderDispatcher().getRenderer(be).render(be, 0.5f, ps, src, 0xF000F0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
            }
            t = cpu() - t;
            if (round > 150) best = Math.min(best, t);
            verts = 0;
            for (var b : open.values()) try (var d = b.build()) { if (d != null) verts += d.drawState().vertexCount(); }
        }
        for (var m : mem.values()) m.close();
        LOG.info("SHOTS herdbench 40 dinos: {} vertices, {} ms per frame", verts, String.format("%.3f", best / 1e6));
    }

    /** Сколько вершин и времени тратят сами автоматы на кадр — без видеокарты, она здесь программная. */
    private void bench() {
        var bes = new java.util.ArrayList<net.minecraft.world.level.block.entity.BlockEntity>();
        for (int i = 0; i < 60; i++) {
            var be = mc.level.getBlockEntity(o.offset(i % 10 * 2 - 9, 0, -30 - i / 10 * 3));
            if (be != null) bes.add(be);
        }
        var mem = new java.util.HashMap<net.minecraft.client.renderer.RenderType, com.mojang.blaze3d.vertex.ByteBufferBuilder>();
        var cam = mc.gameRenderer.getMainCamera().getPosition();
        var byKind = new java.util.TreeMap<String, Integer>();
        long best = Long.MAX_VALUE;
        int verts = 0;
        for (int round = 0; round < 400; round++) {
            var open = new java.util.LinkedHashMap<net.minecraft.client.renderer.RenderType, com.mojang.blaze3d.vertex.BufferBuilder>();
            net.minecraft.client.renderer.MultiBufferSource src = rt -> open.computeIfAbsent(rt, k -> new com.mojang.blaze3d.vertex.BufferBuilder(mem.computeIfAbsent(k, x -> new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 20)), k.mode(), k.format()));
            long t = cpu();
            for (var be : bes) {
                var r = mc.getBlockEntityRenderDispatcher().getRenderer(be);
                var ps = new com.mojang.blaze3d.vertex.PoseStack();
                var p = be.getBlockPos();
                ps.translate(p.getX() - cam.x, p.getY() - cam.y, p.getZ() - cam.z);
                r.render(be, 0.5f, ps, src, 0xF000F0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
            }
            t = cpu() - t;
            if (round > 200) best = Math.min(best, t);
            verts = 0;
            for (var b : open.values()) try (var d = b.build()) { if (d != null) verts += d.drawState().vertexCount(); }
        }
        for (var m : mem.values()) m.close();
        LOG.info("SHOTS bench {} machines: {} vertices, {} ms per frame", bes.size(), verts, String.format("%.3f", best / 1e6));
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

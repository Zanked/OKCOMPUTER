package com.neonandwood.shots;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.neonandwood.NeonAndWood;
import com.neonandwood.client.studio.StudioScreen;
import com.neonandwood.sign.SignPanelBlock;
import com.neonandwood.sign.SignPanelBlockEntity;
import com.neonandwood.sign.SignStudioItem;
import com.neonandwood.sign.StudioNet;
import com.neonandwood.studio.Design;
import com.neonandwood.studio.Presets;
import com.neonandwood.studio.SignInfo;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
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
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

/** Сам проходит весь путь игрока с вывесками. Каждая проверка пишет в журнал «SHOTS ok» или «SHOTS FAILED». */
@Mod(value = "neon_and_wood_shots", dist = Dist.CLIENT)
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
    /** Где середина каждой вывески на стене. */
    private final List<BlockPos> spots = new ArrayList<>();
    private final List<Design> hung = new ArrayList<>();

    public ShotsMod(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> cpu0 = cpu());
        NeoForge.EVENT_BUS.addListener(this::frame);
        script();
    }

    private void script() {
        until("title", () -> mc.screen instanceof TitleScreen && mc.getOverlay() == null, 300, () -> mc.createWorldOpenFlows().createFreshLevel("shots", new LevelSettings("shots", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(7, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen));
        inWorld();
        step("signs are drawn before the world", () -> {
            try {
                var f = Class.forName("com.neonandwood.client.studio.SignMeshes").getDeclaredField("CACHE");
                f.setAccessible(true);
                long n = ((com.google.common.cache.Cache<?, ?>) f.get(null)).size();
                if (n >= Presets.ALL.size()) LOG.info("SHOTS ok signs ready: {}", n);
                else LOG.error("SHOTS FAILED signs ready: {} of {}", n, Presets.ALL.size());
            } catch (ReflectiveOperationException e) { LOG.error("SHOTS FAILED", e); }
        });
        server("wall", (lv, p) -> {
            var srv = lv.getServer();
            lv.setDayTime(5000);
            lv.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, srv);
            lv.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, srv);
            o = p.blockPosition();
            for (int x = -13; x <= 13; x++) for (int y = 0; y < 13; y++) lv.setBlock(o.offset(x, y, -8), Blocks.BRICKS.defaultBlockState(), 2);
            for (int x = -13; x <= 13; x++) for (int z = -7; z <= 12; z++) lv.setBlock(o.offset(x, -1, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            // настоящая установка предметом по стене, на стороне сервера
            String[][] rows = {{"cafe", "books", "florist", "hotel", "bakery"}, {"burger", "icecream", "pharmacy", "-", "saloon"}, {"cinema", "pizza", "bar", "fish"}, {"toys", "barber", "open", "emblem_cafe", "emblem_bakery", "emblem_books", "emblem_florist", "emblem_fishmarket", "emblem_pharmacy", "emblem_barber", "emblem_music"}};
            for (int r = 0; r < rows.length; r++) {
                int x = -12;
                for (String id : rows[r]) {
                    if (id.equals("-")) { x += 3; continue; }
                    Design d = Presets.ALL.get(id);
                    int cx = x + (d.w() - 1) / 2, y = 11 - r * 3 - (d.h() - 1) / 2 - (d.h() == 1 ? 1 : 0) + (d.h() > 2 ? 0 : 0);
                    hang(lv, p, o.offset(cx, y, -8), Direction.SOUTH, d);
                    x += d.w() + (d.w() == 1 ? 0 : 1);
                }
            }
        });
        wait(1, () -> {});
        step("hud", () -> mc.options.hideGui = true);
        view("day", 0.5, 6.4, 180, -13, 3);
        view("near", -9.4, -3.6, 205, -42, 1.5);
        view("side", -13.2, -5.2, 262, -44, 1.5);
        view("cinema", -8.6, -3.8, 180, -17, 1.5);
        view("emblems", 3.4, -5.6, 180, -2, 1.5);
        view("emblems2", 7, -5.6, 180, -2, 1.5);
        server("night", (lv, p) -> { lv.setDayTime(18000); lv.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(3000, lv.getServer()); });
        view("night", 0.5, 6.4, 180, -13, 4);
        view("night_near", -8.6, -3.8, 180, -17, 1.5);
        server("lights", (lv, p) -> {
            int on = 0, off = 0;
            for (int i = 0; i < spots.size(); i++) if (SignInfo.of(hung.get(i)).glows() && lv.getBlockState(spots.get(i)).is(NeonAndWood.SIGN_PANEL.get())) { if (lv.getBlockState(spots.get(i)).getValue(SignPanelBlock.LIT)) on++; else off++; }
            check("ночью горят все светящиеся: " + on + ", не горят: " + off, on > 0 && off == 0);
            lv.setDayTime(5000);
        });
        wait(4, () -> {});
        server("morning", (lv, p) -> {
            int on = 0;
            for (int i = 0; i < spots.size(); i++) if (SignInfo.of(hung.get(i)).glows() && lv.getBlockState(spots.get(i)).getValue(SignPanelBlock.LIT)) on++;
            check("днём погасли, горят: " + on, on == 0);
            lv.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(3, lv.getServer());
        });
        rules();
        reload();
        view("after_reload", 0.5, 6.4, 180, -13, 3);
        sides();
        editor();
        items();
        bench();
        step("done", () -> { LOG.info("SHOTS finished: {} shots", shots); mc.stop(); });
    }

    /** Кликнуть мастерской по блоку стены и убедиться, что вывеска встала целиком. */
    private void hang(ServerLevel lv, ServerPlayer p, BlockPos wall, Direction face, Design d) {
        p.setItemInHand(InteractionHand.MAIN_HAND, SignStudioItem.of(d));
        p.gameMode.useItemOn(p, lv, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(wall).relative(face, 0.5), face, wall, false));
        int n = count(lv, wall.relative(face)), want = Long.bitCount(SignInfo.of(d).filled());
        check("вывеска «" + SignStudioItem.caption(d) + "»: клеток " + n + " из " + want, n == want);
        spots.add(wall.relative(face));
        hung.add(d);
        p.getInventory().clearContent();
    }

    private int count(ServerLevel lv, BlockPos any) {
        if (!(lv.getBlockEntity(any) instanceof SignPanelBlockEntity be)) return 0;
        int n = 0;
        for (int y = 0; y < Design.MAX_H; y++) for (int x = 0; x < Design.MAX_W; x++) if (lv.getBlockEntity(be.cell(x, y)) instanceof SignPanelBlockEntity q && q.mainPos().equals(be.mainPos())) n++;
        return n;
    }

    private void rules() {
        server("rules", (lv, p) -> {
            // занято: поверх висящей не встаёт
            p.setItemInHand(InteractionHand.MAIN_HAND, SignStudioItem.of(Presets.ALL.get("cinema")));
            BlockPos wall = o.offset(-12, 3, -8);
            int before = count(lv, spots.getFirst());
            p.gameMode.useItemOn(p, lv, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(o.offset(-13, 11, -8)).relative(Direction.SOUTH, 0.5), Direction.SOUTH, o.offset(-13, 11, -8), false));
            check("на занятое место не ставится", !lv.getBlockState(o.offset(-13, 11, -7)).is(NeonAndWood.SIGN_PANEL.get()) && count(lv, spots.getFirst()) == before);
            // ломается целиком с любой клетки, соседние целы
            BlockPos victim = spots.get(1);
            int neighbours = count(lv, spots.get(0)) + count(lv, spots.get(2));
            SignPanelBlockEntity be = (SignPanelBlockEntity) lv.getBlockEntity(victim);
            List<BlockPos> cells = new ArrayList<>();
            for (int y = 0; y < 2; y++) for (int x = 0; x < 5; x++) cells.add(be.cell(x, y));
            p.gameMode.destroyBlock(be.cell(4, 1));
            check("сломалась целиком", cells.stream().allMatch(c -> lv.getBlockState(c).isAir()));
            check("соседние на месте", neighbours == count(lv, spots.get(0)) + count(lv, spots.get(2)));
            hangAgain(lv, p, 1);
            p.setItemInHand(InteractionHand.MAIN_HAND, SignStudioItem.of(Presets.ALL.get("cafe")));
            p.teleportTo(lv, o.getX() - 9.5, o.getY() + 8, o.getZ() - 5.5, 180, 0);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        });
        wait(1.5, () -> {});
        // правка висящей — настоящим сообщением с клиента
        step("edit", () -> {
            Design c = Presets.ALL.get("cafe");
            List<Design.Layer> l = new ArrayList<>(c.layers());
            Design.Text t = (Design.Text) l.get(2);
            l.set(2, new Design.Text("lobster", "Tea Room", t.x(), t.y(), t.size(), t.look(), t.color(), t.outline(), 0, 0, t.maxW(), false, false));
            PacketDistributor.sendToServer(new StudioNet.EditSign(spots.get(0), new Design(5, 2, l)));
        });
        wait(1, () -> check("клиент видит правку", mc.level.getBlockEntity(spots.get(0)) instanceof SignPanelBlockEntity be && SignStudioItem.caption(be.design()).equals("Tea Room")));
        step("too big", () -> PacketDistributor.sendToServer(new StudioNet.EditSign(spots.get(0), new Design(8, 6, List.of(new Design.Board(Design.Shape.RECT, 0, 0, 256, 192, com.neonandwood.studio.Sprite.WOOD, 0, Design.Edge.NONE, 0))))));
        wait(1, () -> {});
        server("still there", (lv, p) -> check("слишком большая замена не стёрла старую", count(lv, spots.get(0)) == 10));
        step("far", () -> PacketDistributor.sendToServer(new StudioNet.EditSign(spots.getLast(), Presets.ALL.get("open"))));
        wait(1, () -> {});
        server("far ignored", (lv, p) -> check("издалека править нельзя", lv.getBlockEntity(spots.getLast()) instanceof SignPanelBlockEntity be && be.design().equals(hung.getLast())));
    }

    private void hangAgain(ServerLevel lv, ServerPlayer p, int i) {
        BlockPos s = spots.get(i);
        Design d = hung.get(i);
        hang(lv, p, s.north(), Direction.SOUTH, d);
        spots.removeLast();
        hung.removeLast();
    }

    /** Выйти в меню и зайти в тот же мир: всё должно прочитаться с диска. */
    private void reload() {
        step("leave", () -> {
            mc.level.disconnect();
            mc.disconnect(new GenericMessageScreen(Component.literal("…")));
            mc.setScreen(new TitleScreen());
        });
        until("title again", () -> mc.screen instanceof TitleScreen && mc.getSingleplayerServer() == null, 120, () -> mc.createWorldOpenFlows().openWorld("shots", () -> {}));
        inWorld();
        wait(3, () -> {});
        server("read back", (lv, p) -> {
            int ok = 0;
            for (int i = 1; i < spots.size(); i++) if (lv.getBlockEntity(spots.get(i)) instanceof SignPanelBlockEntity be && be.design().equals(hung.get(i))) ok++;
            check("после перезахода целы " + ok + " из " + (spots.size() - 1), ok == spots.size() - 1);
            check("правка сохранилась", lv.getBlockEntity(spots.get(0)) instanceof SignPanelBlockEntity be && SignStudioItem.caption(be.design()).equals("Tea Room"));
        });
        step("hud", () -> mc.options.hideGui = true);
    }

    private void sides() {
        server("box", (lv, p) -> {
            for (int x = 0; x < 6; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 6; z++) lv.setBlock(o.offset(-3 + x, y, 24 + z), Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 2);
            hang(lv, p, o.offset(-1, 1, 24), Direction.NORTH, Presets.ALL.get("bakery"));
            hang(lv, p, o.offset(0, 1, 29), Direction.SOUTH, Presets.ALL.get("bakery"));
            hang(lv, p, o.offset(2, 1, 26), Direction.EAST, Presets.ALL.get("bakery"));
            hang(lv, p, o.offset(-3, 1, 27), Direction.WEST, Presets.ALL.get("bakery"));
        });
        server("yard", (lv, p) -> { for (int x = -12; x <= 12; x++) for (int z = 13; z <= 40; z++) lv.setBlock(o.offset(x, -1, z), Blocks.STONE_BRICKS.defaultBlockState(), 2); });
        view("corner_nw", -6.0, 20.6, 320, 8, 1.5);
        view("corner_se", 6.0, 33.4, 140, 8, 1.5);
    }

    private void editor() {
        step("hud", () -> mc.options.hideGui = false);
        server("tool", (lv, p) -> { p.getAbilities().flying = false; p.onUpdateAbilities(); p.setItemInHand(InteractionHand.MAIN_HAND, SignStudioItem.of(Presets.ALL.get("cafe"))); });
        wait(1, () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        until("studio", () -> mc.screen instanceof StudioScreen, 10, () -> {});
        wait(0.7, () -> shot("studio_text"));
        step("type", () -> { StudioScreen s = (StudioScreen) mc.screen; s.setFocused(field(s, "textBox")); for (int i = 0; i < 12; i++) s.keyPressed(259, 0, 0); for (char c : "Cat Cafe".toCharArray()) s.charTyped(c, 0); });
        wait(0.5, () -> shot("studio_typed"));
        pick(0, "studio_board");
        pick(1, "studio_icon");
        // мышью: добавить рисунок и провести линию
        step("draw", () -> {
            StudioScreen s = (StudioScreen) mc.screen;
            int x = this.<Integer>field(s, "left") + 8 + 70, y = this.<Integer>field(s, "top") + 24;
            int rows = Math.max(3, (this.<Integer>field(s, "H") - 104) / 14);
            s.mouseClicked(x, y + rows * 14 + 7 + 17 + 17 + 5, 0);
            int px = field(s, "px"), py = field(s, "py"), pw = field(s, "pw"), ph = field(s, "ph");
            s.mouseClicked(px + pw * 0.3, py + ph * 0.75, 0);
            for (int i = 0; i <= 30; i++) s.mouseDragged(px + pw * (0.3 + i * 0.013), py + ph * (0.75 + 0.05 * Math.sin(i)), 0, 1, 1);
            s.mouseReleased(px + pw * 0.7, py + ph * 0.75, 0);
            Design d = field(s, "d");
            boolean ink = false;
            if (d.layers().getLast() instanceof Design.Pixels q) for (byte b : q.data()) ink |= b != 0;
            check("кисть рисует", ink);
        });
        wait(0.5, () -> shot("studio_draw"));
        step("undo", () -> { StudioScreen s = (StudioScreen) mc.screen; invoke(s, "step", field(s, "undo"), field(s, "redo")); invoke(s, "step", field(s, "undo"), field(s, "redo")); check("отмена вернула три слоя", this.<Design>field(s, "d").layers().size() == 3); });
        step("gallery", () -> { StudioScreen s = (StudioScreen) mc.screen; set(s, "gallery", true); invoke(s, "loadThumbs"); });
        wait(0.7, () -> shot("studio_gallery"));
        step("small", () -> { set(mc.screen, "gallery", false); mc.options.guiScale().set(3); mc.resizeDisplay(); });
        wait(0.7, () -> shot("studio_big_scale"));
        step("close", () -> { mc.options.guiScale().set(2); mc.resizeDisplay(); mc.screen.onClose(); });
        wait(1, () -> check("дизайн записан в предмет", SignStudioItem.caption(SignStudioItem.design(mc.player.getMainHandItem())).equals("Cat Cafe")));
        server("server has it", (lv, p) -> check("и на сервере", SignStudioItem.caption(SignStudioItem.design(p.getMainHandItem())).equals("Cat Cafe")));
        view("in_hand", 0.5, 2, 180, 0, 1);
    }

    private void pick(int layer, String name) {
        step(name, () -> { set(mc.screen, "sel", layer); invoke(mc.screen, "sync"); });
        wait(0.5, () -> shot(name));
    }

    private void items() {
        step("tab", () -> {
            mc.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), true));
            for (var t : BuiltInRegistries.CREATIVE_MODE_TAB) if (t.getDisplayName().getString().equals(Component.translatable("itemGroup.neon_and_wood.studio").getString())) invoke(mc.screen, "selectTab", t);
        });
        wait(1, () -> shot("tab"));
        step("close", () -> { mc.setScreen(null); mc.options.hideGui = true; });
    }

    /** Улица из сотни вывесок: сколько стоит кадр с ними и без них. */
    private void bench() {
        server("street", (lv, p) -> {
            for (int r = 0; r < 4; r++) for (int x = -24; x < 24; x++) for (int y = 0; y < 15; y++) lv.setBlock(o.offset(x, y, 60 + r * 4), Blocks.WHITE_TERRACOTTA.defaultBlockState(), 2);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(lv, o.getX() + 0.5, o.getY() + 6, o.getZ() + 34.5, 0, 0);
        });
        wait(5, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(5, () -> report("без вывесок"));
        server("hang", (lv, p) -> {
            List<Design> five = List.of(Presets.ALL.get("cafe"), Presets.ALL.get("books"), Presets.ALL.get("bakery"), Presets.ALL.get("burger"), Presets.ALL.get("saloon"));
            int n = 0;
            for (int y = 1; y < 14; y += 2) for (int x = -24; x + 5 <= 24; x += 5) hang(lv, p, o.offset(x + 2, y, 60), Direction.NORTH, five.get(n++ % 5));
            LOG.info("SHOTS bench: {} вывесок", n);
        });
        wait(6, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(5, () -> { report("с вывесками"); shot("street"); });
    }

    private void report(String what) {
        measure = false;
        LOG.info("SHOTS bench {}: {} мс процессора на кадр, кадров {}, fps {}", what, String.format("%.2f", cpuSum / 1e6 / Math.max(1, frames)), frames, mc.getFps());
    }

    // ------------------------------------------------------------------ помощники
    private void check(String what, boolean ok) {
        if (ok) LOG.info("SHOTS ok: {}", what);
        else LOG.error("SHOTS FAILED check: {}", what);
    }

    private void inWorld() {
        until("world", () -> mc.level != null && mc.player != null && mc.screen == null && mc.getSingleplayerServer() != null, 300, () -> {});
    }

    @SuppressWarnings("unchecked")
    private <T> T field(Object on, String name) {
        try {
            var f = on.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return (T) f.get(on);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void set(Object on, String name, Object v) {
        try {
            var f = on.getClass().getDeclaredField(name);
            f.setAccessible(true);
            f.set(on, v);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void invoke(Object on, String name, Object... args) {
        try {
            for (var m : on.getClass().getDeclaredMethods()) if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                m.setAccessible(true);
                m.invoke(on, args);
                return;
            }
            throw new IllegalStateException(name);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void view(String name, double x, double z, float yaw, float pitch, double sec) {
        server(name, (lv, p) -> p.teleportTo(lv, o.getX() + x, o.getY(), o.getZ() + z, yaw, pitch));
        wait(sec, () -> shot(name));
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
        until(name + " done", () -> done[0], 60, () -> {});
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
            } else if (System.nanoTime() - stepAt > s.max * 1e9) throw new IllegalStateException("не дождались: " + s.name + ", экран " + mc.screen);
        } catch (Throwable t) {
            failed = true;
            LOG.error("SHOTS FAILED at " + s.name, t);
            try { shot("failed"); } catch (Throwable ignored) { }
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

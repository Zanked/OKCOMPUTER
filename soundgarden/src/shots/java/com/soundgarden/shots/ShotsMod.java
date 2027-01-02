package com.soundgarden.shots;

import com.soundgarden.Soundgarden;
import com.soundgarden.Orchestra;
import com.soundgarden.block.AmpBlock;
import com.soundgarden.block.AmpBlockEntity;
import com.soundgarden.block.RackBlockEntity;
import com.soundgarden.client.Band;
import com.soundgarden.entity.DrumKit;
import com.soundgarden.entity.Person;
import com.soundgarden.music.Hit;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.util.ArrayDeque;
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
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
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
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

/** Сам ставит сцену, зовёт музыкантов и публику, играет на всём. Каждая проверка пишет «SHOTS ok» или «SHOTS FAILED». */
@Mod(value = "soundgarden_shots", dist = Dist.CLIENT)
public class ShotsMod {
    private static final Logger LOG = LogUtils.getLogger();
    private record Step(String name, BooleanSupplier when, double max, Runnable run) {}
    private interface OnServer { void run(ServerLevel lv, ServerPlayer p); }

    private final Minecraft mc = Minecraft.getInstance();
    private final Deque<Step> steps = new ArrayDeque<>();
    private long stepAt = System.nanoTime(), cpu0, cpuSum;
    private int shots, frames;
    private boolean measure, failed, scripted;
    private BlockPos o = BlockPos.ZERO, amp;
    /** Сколько звуков мода прозвучало: всего и по видам. */
    private int guitar, bass, drums, before, rings, squeals, legato, takes, foreign, heardKeys, voices, pianos, encores, cheers, sparks;
    private int orch;
    private final java.util.Map<String, Integer> family = new java.util.TreeMap<>();
    private net.minecraft.client.KeyMapping otherMod;

    public ShotsMod(IEventBus bus) {
        // «чужой мод»: своя клавиша на B, слушатель на M
        bus.addListener((net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent e) -> e.register(otherMod = new net.minecraft.client.KeyMapping("key.shots.other", GLFW.GLFW_KEY_B, "shots")));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> { while (otherMod != null && otherMod.consumeClick()) foreign++; });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.InputEvent.Key e) -> { if (e.getKey() == GLFW.GLFW_KEY_M && e.getAction() == 1) heardKeys++; });
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> cpu0 = cpu());
        NeoForge.EVENT_BUS.addListener(this::frame);
        NeoForge.EVENT_BUS.addListener((PlaySoundEvent e) -> {
            String s = e.getSound() == null ? "" : e.getSound().getLocation().toString();
            if (s.startsWith("soundgarden:solo")) {
                takes++;
                guitar++;
            }
            if (s.startsWith("soundgarden:guitar")) {
                if (s.matches(".*\\.h\\d+")) legato++;
                if (s.matches(".*\\.s\\d+")) rings++;
                if (s.matches(".*\\.q\\d+")) squeals++;
                guitar++;
                heard.add(System.nanoTime());
            }
            else if (s.startsWith("soundgarden:orch.")) {
                orch++;
                family.merge(s.split("\\.")[1], 1, Integer::sum);
            }
            else if (s.startsWith("soundgarden:voice")) voices++;
            else if (s.startsWith("soundgarden:keys")) pianos++;
            else if (s.equals("soundgarden:crowd.encore")) encores++;
            else if (s.equals("soundgarden:crowd.cheer")) cheers++;
            else if (s.equals("soundgarden:stage.sparks")) sparks++;
            else if (s.startsWith("soundgarden:bass")) bass++;
            else if (s.startsWith("soundgarden:drums")) drums++;
        });
        Thread t = new Thread(this::watch, "shots-watch");
        t.setDaemon(true);
        t.start();
    }

    /** Кадров нет слишком долго — показать, где стоит игра, и закончить. */
    private volatile long alive = System.nanoTime();
    private void watch() {
        while (true) {
            try { Thread.sleep(5000); } catch (InterruptedException e) { return; }
            if (System.nanoTime() - alive < 90e9) continue;
            Thread.getAllStackTraces().forEach((t, st) -> {
                if (!t.getName().contains("Render thread") && !t.getName().contains("Server thread") && !t.getName().contains("Sound")) return;
                StringBuilder b = new StringBuilder("SHOTS FAILED hang: " + t.getName() + " " + t.getState());
                for (int i = 0; i < Math.min(40, st.length); i++) b.append(" | ").append(st[i]);
                LOG.error(b.toString());
            });
            Runtime.getRuntime().halt(3);
        }
    }

    /** Двое по сети: A играет, B слушает и смотрит. */
    private void duet(String role) {
        until("server", () -> mc.level != null && mc.player != null && mc.screen == null, 240, () -> LOG.info("SHOTS {} на сервере", role));
        until("both", () -> mc.level.players().size() == 2, 240, () -> {});
        if (role.equals("A")) {
            wait(3, () -> give(Soundgarden.INSTRUMENTS.get(3).get()));
            wait(1, () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
            wait(2, () -> {});
            for (int i = 0; i < 16; i++) {
                int k = GLFW.GLFW_KEY_1 + i % 4;
                wait(0.25, () -> tap(k));
            }
            wait(1, () -> { tap(GLFW.GLFW_KEY_TAB); tap(GLFW.GLFW_KEY_TAB); key(GLFW.GLFW_KEY_H, 1); key(GLFW.GLFW_KEY_LEFT_SHIFT, 1); });
            wait(0.3, () -> bendMouse(-190));
            wait(2, () -> { key(GLFW.GLFW_KEY_LEFT_SHIFT, 0); key(GLFW.GLFW_KEY_H, 0); });
            for (int i = 0; i < 3; i++) wait(1.7, () -> tap(GLFW.GLFW_KEY_LEFT));
            wait(2, () -> tap(GLFW.GLFW_KEY_ESCAPE));
            wait(2, () -> give(Soundgarden.SYNTHS.get(1).get()));
            wait(1, () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
            wait(3, () -> {});
            for (int i = 0; i < 4; i++) {
                int k = GLFW.GLFW_KEY_1 + i;
                wait(0.5, () -> tap(k));
            }
            wait(2, () -> tap(GLFW.GLFW_KEY_ESCAPE));
            wait(2, () -> give(Soundgarden.KITS.get(4).get()));
            for (Direction d : Direction.Plane.HORIZONTAL) wait(1, () -> {
                if (kit() != null) return;
                BlockPos b = mc.player.blockPosition().relative(d, 3).below();
                LOG.info("SHOTS установка: сторона {}, до друга {}", d, String.format("%.1f", friend().position().distanceTo(Vec3.atBottomCenterOf(b.above()))));
                mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atBottomCenterOf(b.above()), Direction.UP, b, false));
            });
            until("kit", () -> kit() != null, 20, () -> mc.gameMode.interact(mc.player, kit(), InteractionHand.MAIN_HAND));
            until("sat", () -> mc.player.getVehicle() instanceof DrumKit, 20, () -> {});
            wait(2, () -> {});
            for (int i = 0; i < 12; i++) {
                int k = i % 2 == 0 ? GLFW.GLFW_KEY_SPACE : GLFW.GLFW_KEY_F;
                wait(0.25, () -> tap(k));
            }
            wait(6, () -> mc.options.keyShift.setDown(true));
            until("stood up", () -> mc.player.getVehicle() == null, 20, () -> mc.options.keyShift.setDown(false));
            wait(1, () -> give(Soundgarden.AMP_CREAM_ITEM.get()));
            for (Direction d : Direction.Plane.HORIZONTAL) wait(1, () -> {
                if (!com.soundgarden.block.DeskBlockEntity.CLIENT.isEmpty()) return;
                BlockPos b = mc.player.blockPosition().relative(d, 2).below();
                mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atBottomCenterOf(b.above()), Direction.UP, b, false));
            });
            until("amp", () -> !com.soundgarden.block.DeskBlockEntity.CLIENT.isEmpty(), 20, () -> drop(mc.gameDirectory.toPath().resolve("drop/yard.ogg")));
            until("on the amp", () -> com.soundgarden.block.DeskBlockEntity.CLIENT.iterator().next().tune() != null, 20, () -> {
                BlockPos b = com.soundgarden.block.DeskBlockEntity.CLIENT.iterator().next().getBlockPos();
                LOG.info("SHOTS ok: моя запись на усилителе");
                mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(b).add(0, 0.5, 0), Direction.UP, b, false));
            });
            wait(25, () -> {});
        } else {
            step("clear", () -> { guitar = drums = 0; heard.clear(); });
            until("friend took the guitar", () -> Band.instrument(friend()) == Hit.GUITAR, 60, () -> LOG.info("SHOTS ok: вижу, что друг взял гитару"));
            step("look", () -> look(friend()));
            until("heard", () -> guitar >= 14, 60, () -> shot("duet_guitar"));
            wait(2, () -> {
                check("слышны все удары друга: " + guitar, guitar >= 16 && guitar <= 17);
                double mean = 0, dev = 0;
                for (int i = 1; i < heard.size(); i++) mean += (heard.get(i) - heard.get(i - 1)) / 1e6 / (heard.size() - 1);
                for (int i = 1; i < heard.size(); i++) dev = Math.max(dev, Math.abs((heard.get(i) - heard.get(i - 1)) / 1e6 - mean));
                LOG.info("SHOTS bench: удары друга через {} мс, худший сбой {} мс", String.format("%.0f", mean), String.format("%.0f", dev));
            });
            until("friend bends", () -> bent(friend()) > 1.6F, 30, () -> LOG.info("SHOTS ok: слышна подтяжка друга: {}", bent(friend())));
            until("friend lets go", () -> Math.abs(bent(friend())) < 0.1F, 30, () -> LOG.info("SHOTS ok: и как он её отпустил"));
            until("friend's trick", () -> kind(friend()) == com.soundgarden.motion.Trick.MILL, 30, () -> LOG.info("SHOTS ok: вижу мельницу друга"));
            until("put away", () -> Band.instrument(friend()) != Hit.GUITAR, 30, () -> LOG.info("SHOTS ok: друг убрал гитару"));
            until("friend at the keys", () -> Band.instrument(friend()) == Hit.KEYS, 30, () -> look(friend()));
            until("keys", () -> pianos >= 16, 30, () -> shot("duet_keys"));
            until("keys away", () -> Band.instrument(friend()) != Hit.KEYS, 30, () -> check("слышны клавиши друга: " + pianos, pianos == 16));
            until("friend sat", () -> Band.instrument(friend()) == Hit.DRUMS, 60, () -> look(friend()));
            until("drums", () -> drums >= 8, 60, () -> shot("duet_drums"));
            wait(3, () -> check("слышны все барабаны друга: " + drums, drums == 12));
            until("friend's record", () -> soundsLike("disc") == 1, 90, () -> {
                var t = com.soundgarden.block.DeskBlockEntity.CLIENT.iterator().next().tune();
                check("запись друга дошла файлом и звучит: " + t, java.nio.file.Files.exists(mc.gameDirectory.toPath().resolve("soundgarden/shared/" + t.id() + ".ogg")));
            });
        }
        step("done", () -> { LOG.info("SHOTS finished: {}", role); mc.stop(); });
    }

    private net.minecraft.client.player.AbstractClientPlayer friend() { return mc.level.players().stream().filter(p -> p != mc.player).findFirst().orElse(mc.player); }
    private DrumKit kit() { return mc.level.getEntitiesOfClass(DrumKit.class, mc.player.getBoundingBox().inflate(12)).stream().findFirst().orElse(null); }
    private void look(net.minecraft.world.entity.Entity e) { mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, e.position().add(0, 1, 0)); }

    private void give(Item i) {
        mc.player.getInventory().selected = 0;
        mc.player.getInventory().setItem(0, new ItemStack(i));
        mc.gameMode.handleCreativeModeItemAdd(new ItemStack(i), 36);
    }

    private final List<Long> heard = new java.util.ArrayList<>();

    /** Соло: связно, подтяжка мышью, бесконечная нота, тремоло, визг, рычаг. */
    private void solo() {
        hold(Soundgarden.INSTRUMENTS.get(3).get());
        server("solo place", (lv, p) -> { AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp); while (!com.soundgarden.music.Tone.of(a.tone()).id.equals("metal")) press(lv, p, AmpBlock.TONE); p.teleportTo(lv, o.getX() + 0.5, o.getY() + 1, o.getZ() - 4.4, 0, 6); });
        wait(0.6, () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        wait(0.5, () -> { tap(GLFW.GLFW_KEY_TAB); tap(GLFW.GLFW_KEY_TAB); key(GLFW.GLFW_KEY_F, 1); });
        wait(0.4, () -> { legato = 0; key(GLFW.GLFW_KEY_G, 1); });
        wait(0.2, () -> { check("связная нота без медиатора", legato == 1); key(GLFW.GLFW_KEY_G, 0); });
        wait(0.2, () -> { check("отпустил — вернулась прежняя", legato == 2); key(GLFW.GLFW_KEY_F, 0); });
        wait(0.4, () -> { key(GLFW.GLFW_KEY_H, 1); rings = 0; });
        wait(1.8, () -> check("нота тянется дальше сама", rings == 1));
        step("ring", () -> { key(GLFW.GLFW_KEY_H, 0); before = guitar; });
        wait(0.7, () -> check("отпустил ноту — она ещё звенит", soundsLike("guitar.") > 0));
        wait(1.6, () -> { check("и затихла сама", soundsLike("guitar.") == 0 && guitar == before); before = guitar; press(0, 1); });
        wait(4, () -> { check("ЛКМ без нот — соло само: " + (guitar - before), guitar - before >= 12); shot("solo_self"); press(0, 0); before = guitar; });
        wait(2.2, () -> { check("отпустил — встало", guitar == before); key(GLFW.GLFW_KEY_H, 1); });
        wait(0.3, () -> {});
        step("bend", () -> { key(GLFW.GLFW_KEY_LEFT_SHIFT, 1); check("взгляд замер", bendMouse(-190) < 0); });
        wait(0.4, () -> {
            check("подтяжка на тон: " + bent(), Math.abs(bent() - 2) < 0.25);
            shot("solo_bend");
            key(GLFW.GLFW_KEY_LEFT_SHIFT, 0);
        });
        wait(0.5, () -> { check("струна вернулась: " + bent(), Math.abs(bent()) < 0.05); invoke(mc.mouseHandler, "onScroll", mc.getWindow().getWindow(), 0.0, -1.0); invoke(mc.mouseHandler, "onScroll", mc.getWindow().getWindow(), 0.0, -1.0); });
        wait(0.6, () -> { check("рычаг уронил ноту: " + bent(), bent() < -5.5); before = guitar; invoke(mc.mouseHandler, "onPress", mc.getWindow().getWindow(), 0, 1, 0); });
        wait(1, () -> { check("тремоло: " + (guitar - before), guitar - before >= 9 && guitar - before <= 13); invoke(mc.mouseHandler, "onPress", mc.getWindow().getWindow(), 0, 0, 0); squeals = 0; click(2); });
        wait(0.3, () -> { check("визг", squeals == 1); key(GLFW.GLFW_KEY_H, 0); tap(GLFW.GLFW_KEY_GRAVE_ACCENT); });
        // готовые фразы, смена звука на ходу и клавиши чужих модов
        wait(0.3, () -> { tap(GLFW.GLFW_KEY_TAB); tap(GLFW.GLFW_KEY_TAB); tap(GLFW.GLFW_KEY_TAB); });
        for (int i = 0; i < 8; i++) {
            int n = i;
            wait(0.2, () -> { before = guitar; key(GLFW.GLFW_KEY_1 + n, 1); });
            wait(2.2, () -> { check("фраза " + com.soundgarden.music.Licks.name(Hit.GUITAR, 0, n) + ": нот " + (guitar - before), guitar - before >= (n == 7 ? 2 : 6)); if (n == 3) shot("licks"); });
            step("lick up", () -> key(GLFW.GLFW_KEY_1 + n, 0));
            wait(0.1, () -> before = guitar);
        }
        wait(1.5, () -> { check("отпустил — фраза встала", guitar == before); foreign = heardKeys = 0; for (int k : new int[]{GLFW.GLFW_KEY_B, GLFW.GLFW_KEY_M, GLFW.GLFW_KEY_E, GLFW.GLFW_KEY_I, GLFW.GLFW_KEY_L, GLFW.GLFW_KEY_Q, GLFW.GLFW_KEY_F, GLFW.GLFW_KEY_9}) tap(k); });
        wait(0.3, () -> {
            check("чужие клавиши молчат: " + foreign + ", " + heardKeys + ", экран " + mc.screen + ", слот " + mc.player.getInventory().selected, foreign == 0 && heardKeys == 0 && mc.screen == null && mc.player.getInventory().selected == 0);
            tap(GLFW.GLFW_KEY_M);
            mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
            check("окно, открытое в обход клавиш, не вылезло", mc.screen == null);
            tap(GLFW.GLFW_KEY_T);
        });
        wait(0.3, () -> { check("чат по T открывается: " + mc.screen, mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen); mc.setScreen(null); worst = 0; });
        wait(1, () -> { LOG.info("SHOTS bench: самый долгий кадр просто так {} мс", String.format("%.0f", worst)); worst = 0; tap(GLFW.GLFW_KEY_RIGHT_BRACKET); });
        wait(0.6, () -> { check("] сменила звук: " + com.soundgarden.music.Tone.of(((AmpBlockEntity) mc.level.getBlockEntity(amp)).tone()).id, ((AmpBlockEntity) mc.level.getBlockEntity(amp)).tone() == 0); LOG.info("SHOTS bench: самый долгий кадр при смене звука {} мс", String.format("%.0f", worst)); tap(GLFW.GLFW_KEY_LEFT_BRACKET); });
        wait(0.6, () -> { check("[ вернула", ((AmpBlockEntity) mc.level.getBlockEntity(amp)).tone() == 6); tap(GLFW.GLFW_KEY_TAB); });
        server("solo band", (lv, p) -> press(lv, p, AmpBlock.LAMP));
        wait(6, () -> { tap(GLFW.GLFW_KEY_A); });
        wait(0.1, () -> shot("solo_with_band"));
        server("solo band off", (lv, p) -> press(lv, p, AmpBlock.LAMP));
        step("solo end", () -> { before = rings; tap(GLFW.GLFW_KEY_ESCAPE); });
        wait(2, () -> { check("убрал гитару — тишина", mc.screen == null && Band.instrument(mc.player) < 0 && rings == before); foreign = heardKeys = 0; tap(GLFW.GLFW_KEY_B); tap(GLFW.GLFW_KEY_M); });
        wait(0.3, () -> check("без гитары чужие клавиши снова работают", foreign == 1 && heardKeys == 1));
    }

    private double bendMouse(double dy) {
        mc.mouseHandler.accumulatedDY = dy;
        var e = new net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent(0.5, false);
        NeoForge.EVENT_BUS.post(e);
        mc.mouseHandler.accumulatedDY = 0;
        return e.getMouseSensitivity();
    }

    private float bent() { return bent(mc.player); }

    private float bent(net.minecraft.world.entity.LivingEntity who) {
        try {
            var m = Band.class.getDeclaredMethod("of", net.minecraft.world.entity.LivingEntity.class);
            m.setAccessible(true);
            Object st = m.invoke(null, who);
            return st == null ? 0 : this.<Float>field(st, "bend");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private DrumKit big(ServerLevel lv) { return kits(lv).stream().filter(DrumKit::big).findFirst().orElse(null); }

    /** Большая установка вместо маленькой: музыкант пересаживается, игрок играет дробь. */
    private void bigKit() {
        server("swap kits", (lv, p) -> {
            DrumKit k = kits(lv).getFirst();
            BlockPos at = k.blockPosition();
            if (k.getFirstPassenger() instanceof Person m) m.standUp();
            k.discard();
            place(lv, p, Soundgarden.KITS.get(3).get(), at, 180);
            check("большая установка стоит", big(lv) != null);
            DrumKit b = big(lv);
            p.teleportTo(lv, b.getX(), b.getY(), b.getZ() - 1.9, 0, 10);
            check("сел за большую", b.interact(p, InteractionHand.MAIN_HAND).consumesAction() && p.getVehicle() == b);
        });
        wait(7, () -> { shot("big_first"); before = drums; key(GLFW.GLFW_KEY_SPACE, 1); });
        wait(1.2, () -> { key(GLFW.GLFW_KEY_SPACE, 0); check("дробь двумя бочками: " + (drums - before), drums - before >= 10 && drums - before <= 14); before = drums; });
        wait(0.4, () -> { check("отпустил — дробь встала", drums == before); for (int k : new int[]{GLFW.GLFW_KEY_Q, GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_E, GLFW.GLFW_KEY_N, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_R}) tap(k); });
        wait(0.1, () -> { check("чайна, краш, сплэш, том, бочка, тихий малый: " + (drums - before), drums - before == 6 && mc.screen == null); tap(GLFW.GLFW_KEY_TAB); });
        wait(0.4, () -> check("Tab сменил звук", mc.player.getVehicle() instanceof DrumKit k && k.sound() == 1));
        server("big song", (lv, p) -> {
            AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp);
            songTo(a, com.soundgarden.music.Songs.ALL.stream().map(g -> g.id).toList().indexOf("home"));
            press(lv, p, AmpBlock.LAMP);
            shift(a, 14000);
        });
        step("hud", () -> mc.options.hideGui = false);
        wait(2, () -> shot("drum_hints"));
        wait(0.13, () -> { tap(GLFW.GLFW_KEY_F); });
        wait(0.03, () -> { shot("drum_hints2"); foreign = heardKeys = 0; for (int k : new int[]{GLFW.GLFW_KEY_B, GLFW.GLFW_KEY_M, GLFW.GLFW_KEY_I}) tap(k); });
        wait(0.3, () -> { check("за барабанами чужие клавиши молчат", foreign == 0 && heardKeys == 0 && mc.screen == null); tap(GLFW.GLFW_KEY_GRAVE_ACCENT); });
        wait(0.4, () -> { shot("drum_hints_letters"); tap(GLFW.GLFW_KEY_GRAVE_ACCENT); tap(GLFW.GLFW_KEY_GRAVE_ACCENT); });
        server("big song off", (lv, p) -> press(lv, p, AmpBlock.LAMP));
        step("big stand", () -> key(GLFW.GLFW_KEY_LEFT_SHIFT, 1));
        wait(0.5, () -> { key(GLFW.GLFW_KEY_LEFT_SHIFT, 0); check("встал с большой", mc.player.getVehicle() == null); });
        wait(13, () -> {});
        server("big drummer", (lv, p) -> {
            check("музыкант сел за большую", big(lv).getFirstPassenger() instanceof Person);
            AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp);
            songTo(a, com.soundgarden.music.Songs.ALL.stream().map(g -> g.id).toList().indexOf("elevator"));
            press(lv, p, AmpBlock.LAMP);
            shift(a, 24000);
        });
        view("big_front", 0.5, -4.6, 180, 6, 3, 1.4);
        view("big_side", 3.6, -7.2, 118, 20, 1.5, 2.2);
        view("big_back", -2.6, -11.2, -42, 24, 1.5, 2.2);
        view("big_feet", -1.9, -9.1, -88, 24, 1.5, 0.9);
        view("big_feet2", 2.9, -9.1, 88, 24, 1.5, 0.9);
        server("big off", (lv, p) -> press(lv, p, AmpBlock.LAMP));
    }

    // ---------------------------------------------------------------- версия 1.5
    private int place5(com.soundgarden.music.Song s, int from, int power) {
        for (int ms = from; ms < s.lengthMs; ms += 20) if (s.powerAt(ms) == power) return ms;
        throw new IllegalStateException(s.id + " без силы " + power);
    }

    private void song(ServerLevel lv, ServerPlayer p, String id, int power, int before) {
        AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp);
        songTo(a, com.soundgarden.music.Songs.ALL.stream().map(g -> g.id).toList().indexOf(id));
        if (!a.playing()) press(lv, p, AmpBlock.LAMP);
        else {
            press(lv, p, AmpBlock.LAMP);
            press(lv, p, AmpBlock.LAMP);
        }
        shift(a, place5(a.song(), a.song().countMs, power) - before + 1200);
    }

    /** Свет, дым, искры, слэм, прыжок со сцены, фонарики и «ещё!». */
    private void lights() {
        server("rig", (lv, p) -> {
            lv.setDayTime(18000);
            var truss = Soundgarden.TRUSS.get().defaultBlockState();
            for (int x = -6; x <= 6; x++) lv.setBlock(o.offset(x, 6, -4), truss.setValue(com.soundgarden.block.TrussBlock.AXIS, Direction.Axis.X), 3);
            for (int y = 1; y <= 5; y++) for (int x : new int[]{-6, 6}) lv.setBlock(o.offset(x, y, -4), truss, 3);
            BlockPos hang = o.offset(-4, 5, -4);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Soundgarden.SPOTLIGHT.get()));
            p.gameMode.useItemOn(p, lv, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atBottomCenterOf(hang.above()), Direction.DOWN, hang.above(), false));
            check("прожектор повис под фермой", lv.getBlockState(hang).getBlock() instanceof com.soundgarden.block.GearBlock && lv.getBlockState(hang).getValue(com.soundgarden.block.GearBlock.HANGING));
            var spot = Soundgarden.SPOTLIGHT.get().defaultBlockState();
            for (int x : new int[]{-1, 1, 4}) lv.setBlock(o.offset(x, 5, -4), spot.setValue(com.soundgarden.block.GearBlock.HANGING, true), 3);
            for (int x : new int[]{-5, 5}) place(lv, p, Soundgarden.SPOTLIGHT.get().asItem(), o.offset(x, 1, -11), 180);
            for (int x : new int[]{-5, 5}) place(lv, p, Soundgarden.FOG_MACHINE.get().asItem(), o.offset(x, 1, -7), 180);
            for (int x : new int[]{-4, 4}) place(lv, p, Soundgarden.SPARK_FOUNTAIN.get().asItem(), o.offset(x, 1, -4), 180);
            check("техника стоит", lv.getBlockState(o.offset(5, 1, -11)).is(Soundgarden.SPOTLIGHT.get()) && lv.getBlockState(o.offset(-5, 1, -7)).is(Soundgarden.FOG_MACHINE.get()) && lv.getBlockState(o.offset(4, 1, -4)).is(Soundgarden.SPARK_FOUNTAIN.get()));
            check("без музыки прожектор не горит", !lv.getBlockState(hang).getValue(com.soundgarden.block.GearBlock.LIT));
            person(lv, p, true, -4.2, 1, -6.4, Soundgarden.SYNTHS.get(0).get());
            pianos = sparks = cheers = 0;
        });
        view("rig_off", 0.5, 4.5, 180, -4, 1.5, 0.2);
        server("heavy", (lv, p) -> song(lv, p, "elevator", 3, 3500));
        wait(2.8, () -> { shot("light_verse"); check("фонтан ждёт припева", sparks == 0); });
        wait(1.6, () -> { check("припев — искры: " + sparks, sparks == 2); shot("light_chorus"); });
        server("lit", (lv, p) -> check("прожектор зажёгся и светит", lv.getBlockState(o.offset(-4, 5, -4)).getValue(com.soundgarden.block.GearBlock.LIT) && lv.getBlockState(o.offset(-4, 5, -4)).getLightEmission(lv, o.offset(-4, 5, -4)) == 11));
        view("slam", 6.8, 1.6, 118, 20, 1.2, 3.4);
        for (int i = 0; i < 9; i++) {
            int n = i;
            wait(0.75, () -> shot("dive" + n));
        }
        step("who dived", () -> check("кто-то прыгал со сцены: " + this.<Number>still("com.soundgarden.client.Crowd", "window"), this.<Number>still("com.soundgarden.client.Crowd", "window").longValue() != Long.MIN_VALUE));
        view("slam_front", 0.5, -2.2, 0, 14, 1, 2.4);
        view("keys_npc", -2.6, -3.3, 152, 16, 1.5, 1.5);
        step("npc keys", () -> check("клавишник играет: " + pianos, pianos > 20));
        server("slow", (lv, p) -> song(lv, p, "evening", 2, 300));
        view("phones", 0.5, -4.4, 0, 12, 4, 2.2);
        view("phones_stage", 0.5, 7.5, 180, 4, 2, 2.6);
        server("finale", (lv, p) -> { AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp); encores = 0; shift(a, a.song().lengthMs - 5000 - (int) ((lv.getGameTime() - a.start()) * 50)); });
        view("finale", 0.5, -2.2, 0, 8, 6, 1.4);
        until("encore", () -> encores > 0, 16, () -> LOG.info("SHOTS ok: зал кричит «ещё!»"));
        wait(1.4, () -> shot("encore"));
        server("encore people", (lv, p) -> check("кричат многие", fans(lv).stream().filter(f -> f.mood() == Person.ENCORE).count() >= 6));
        server("again", (lv, p) -> { cheers = 0; press(lv, p, AmpBlock.LAMP); });
        wait(0.6, () -> check("включили снова — зал рад: " + cheers, cheers == 1));
        server("dark", (lv, p) -> press(lv, p, AmpBlock.LAMP));
        wait(9, () -> {});
        server("lights out", (lv, p) -> {
            check("музыка кончилась — прожекторы погасли", !lv.getBlockState(o.offset(-4, 5, -4)).getValue(com.soundgarden.block.GearBlock.LIT));
            lv.setBlock(o.offset(5, 2, -11), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            lv.setBlock(o.offset(4, 0, -4), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            sparks = 0;
        });
        wait(1.2, () -> { check("красный камень — фонтан бьёт и без песни", sparks == 1); });
        server("red light", (lv, p) -> {
            check("и прожектор горит", lv.getBlockState(o.offset(5, 1, -11)).getValue(com.soundgarden.block.GearBlock.LIT));
            lv.setBlock(o.offset(5, 2, -11), Blocks.AIR.defaultBlockState(), 3);
            lv.setBlock(o.offset(4, 0, -4), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
            lv.setDayTime(5500);
        });
    }

    private void hang(ServerLevel lv, ServerPlayer p, Item i, BlockPos on, Direction face) {
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(i));
        p.gameMode.useItemOn(p, lv, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(on).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.375)), face, on, false));
        p.getInventory().clearContent();
    }

    private static final int CONSOLE_X = 7;

    private com.soundgarden.block.GearBlockEntity gear(ServerLevel lv, int x, int y, int z) { return (com.soundgarden.block.GearBlockEntity) lv.getBlockEntity(o.offset(x, y, z)); }

    private int lit() {
        int n = 0;
        for (Object r : this.<List<?>>still("com.soundgarden.client.Lights", "rigs")) n++;
        return n;
    }

    /** Собрать сцену 2.2. */
    private void rig(boolean day) {
        server("rig22", (lv, p) -> {
            lv.setDayTime(18000);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(lv, o.getX() + 0.5, o.getY() + 2.4, o.getZ() + 1.5, 180, 0);
            var truss = Soundgarden.TRUSS.get().defaultBlockState();
            for (int y = 1; y <= 6; y++) for (int x = -7; x <= 7; x++) for (int z : new int[]{-4, -11}) if (lv.getBlockState(o.offset(x, y, z)).is(Soundgarden.SPOTLIGHT.get())) lv.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
            for (int x = -6; x <= 6; x++) lv.setBlock(o.offset(x, 6, -4), truss.setValue(com.soundgarden.block.TrussBlock.AXIS, Direction.Axis.X), 3);
            for (int y = 1; y <= 5; y++) for (int x : new int[]{-6, 6}) lv.setBlock(o.offset(x, y, -4), truss, 3);
            Item spot = Soundgarden.SPOTLIGHT.get().asItem();
            for (int x = -4; x <= 4; x += 2) hang(lv, p, spot, o.offset(x, 6, -4), Direction.DOWN);
            hang(lv, p, spot, o.offset(-6, 3, -4), Direction.SOUTH);
            hang(lv, p, spot, o.offset(6, 3, -4), Direction.SOUTH);
            hang(lv, p, spot, o.offset(-6, 6, -4), Direction.WEST);
            hang(lv, p, spot, o.offset(0, 6, -4), Direction.UP);
            hang(lv, p, spot, o.offset(3, 6, -4), Direction.SOUTH);
            check("прожектор под фермой, сбоку, с торца и сверху", lv.getBlockState(o.offset(-4, 5, -4)).is(Soundgarden.SPOTLIGHT.get()) && lv.getBlockState(o.offset(-6, 3, -3)).getValue(com.soundgarden.block.GearBlock.WALL) && lv.getBlockState(o.offset(-7, 6, -4)).getValue(com.soundgarden.block.GearBlock.WALL) && !lv.getBlockState(o.offset(0, 7, -4)).getValue(com.soundgarden.block.GearBlock.HANGING));
            for (int x : new int[]{-5, 5}) hang(lv, p, Soundgarden.LASER.get().asItem(), o.offset(x, 6, -4), Direction.DOWN);
            for (int x = -4; x <= 4; x++) for (int y = 2; y <= 5; y++) lv.setBlock(o.offset(x, y, -11), Soundgarden.LED.get().defaultBlockState().setValue(com.soundgarden.block.GearBlock.FACING, Direction.SOUTH), 3);
            for (int x : new int[]{-5, 5}) place(lv, p, Soundgarden.CONFETTI.get().asItem(), o.offset(x, 1, -5), 180);
            for (int x : new int[]{-5, 5}) lv.setBlock(o.offset(x, 1, -9), Soundgarden.FLAME.get().defaultBlockState(), 3);
            place(lv, p, Soundgarden.CONSOLE.get().asItem(), o.offset(CONSOLE_X, 0, 3), 180);
            check("пульт, пушки и огонь стоят", lv.getBlockState(o.offset(CONSOLE_X, 0, 3)).is(Soundgarden.CONSOLE.get()) && lv.getBlockState(o.offset(5, 1, -5)).is(Soundgarden.CONFETTI.get()) && lv.getBlockState(o.offset(5, 1, -9)).is(Soundgarden.FLAME.get()));
            if (day) lv.setDayTime(5500);
        });
    }

    /** Новая сцена: крепления, программы света, лазеры, экран, огонь, конфетти. */
    private void rig22() {
        rig(true);
        view("r_mounts", -2.6, -1.4, 158, -28, 1.5, 3.2);
        view("r_side", -4.2, -1.2, 140, -4, 1, 2.2);
        view("r_top", 3.4, -1.0, 168, 4, 1, 6.2);
        view("r_console", CONSOLE_X + 0.5, 5.6, 180, 30, 1, 0.4);
        server("heavy", (lv, p) -> { lv.setDayTime(18000); song(lv, p, "elevator", 3, 2600); });
        view("r_before", 0.5, 7.5, 180, -4, 1.6, 1.4);
        for (int i = 0; i < 6; i++) {
            int n = i;
            wait(0.35, () -> shot("r_drop" + n));
        }
        server("console", (lv, p) -> {
            for (int i = 0; i < com.soundgarden.block.GearBlockEntity.SHOWS.length; i++) p.gameMode.useItemOn(p, lv, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(o.offset(CONSOLE_X, 0, 3)), Direction.SOUTH, o.offset(CONSOLE_X, 0, 3), false));
            check("программы идут по кругу", gear(lv, CONSOLE_X, 0, 3).color() == 0);
        });
        for (int i = 1; i < com.soundgarden.block.GearBlockEntity.SHOWS.length; i++) {
            String id = com.soundgarden.block.GearBlockEntity.SHOWS[i];
            int n = i;
            server("show " + id, (lv, p) -> {
                AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp);
                if (n % 3 == 1) song(lv, p, "elevator", 3, 300);
                p.gameMode.useItemOn(p, lv, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(o.offset(CONSOLE_X, 0, 3)), Direction.SOUTH, o.offset(CONSOLE_X, 0, 3), false));
            });
            wait(2.2, () -> shot("r_show_" + id));
        }
        server("show auto", (lv, p) -> { set(gear(lv, CONSOLE_X, 0, 3), "color", 0); lv.sendBlockUpdated(o.offset(CONSOLE_X, 0, 3), lv.getBlockState(o.offset(CONSOLE_X, 0, 3)), lv.getBlockState(o.offset(CONSOLE_X, 0, 3)), 2); song(lv, p, "elevator", 3, 300); });
        for (int i = 1; i < com.soundgarden.block.GearBlockEntity.PICTURES.length; i++) {
            String id = com.soundgarden.block.GearBlockEntity.PICTURES[i];
            server("picture " + id, (lv, p) -> {
                p.gameMode.useItemOn(p, lv, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(o.offset(0, 3, -11)), Direction.SOUTH, o.offset(0, 3, -11), false));
                check("картинка на всей стене: " + id, gear(lv, -4, 5, -11).color() == gear(lv, 4, 2, -11).color() && gear(lv, 4, 2, -11).color() > 0);
            });
            wait(0.9, () -> shot("r_led_" + id));
        }
        server("stars", (lv, p) -> { set(gear(lv, CONSOLE_X, 0, 3), "color", 1); lv.sendBlockUpdated(o.offset(CONSOLE_X, 0, 3), lv.getBlockState(o.offset(CONSOLE_X, 0, 3)), lv.getBlockState(o.offset(CONSOLE_X, 0, 3)), 2); });
        wait(2.5, () -> shot("r_everyone"));
        step("who is lit", () -> {
            int all = 0, lit = 0;
            for (var en : this.<java.util.Map<Integer, ?>>still("com.soundgarden.client.Band", "STATES").entrySet()) if (mc.level.getEntity(en.getKey()) instanceof Person) {
                all++;
                if (this.<Float>field(en.getValue(), "glow") > 0.15F) lit++;
            }
            check("освещены не только гитарист: " + lit + " из " + all + ", сцен " + lit(), all >= 4 && lit >= all - 1);
        });
        step("bench", () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(5, () -> report("вся новая сцена: 10 прожекторов, 2 лазера, экран 9×4, огонь"));
        server("hand fire", (lv, p) -> { for (int x : new int[]{-5, 5}) p.gameMode.useItemOn(p, lv, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(o.offset(x, 1, -5)), Direction.SOUTH, o.offset(x, 1, -5), false)); });
        wait(0.8, () -> { int n = this.<Integer>still("com.soundgarden.client.Puffs", "papers"); check("пушка стреляет рукой, бумажек " + n, n > 20); shot("r_confetti"); });
        server("stop", (lv, p) -> { press(lv, p, AmpBlock.LAMP); lv.setDayTime(5500); });
        view("r_day", 0.5, 4.5, 180, -4, 1.5, 1.2);
    }

    /** Записывает вершины, вместо того чтобы рисовать. */
    private static final class Tape2 implements com.mojang.blaze3d.vertex.VertexConsumer {
        final List<float[]> v = new java.util.ArrayList<>();
        private void put(int at, float... a) { System.arraycopy(a, 0, v.getLast(), at, a.length); }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float x, float y, float z) { v.add(new float[16]); put(0, x, y, z); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setColor(int r, int g, int b, int a) { put(3, r, g, b, a); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv(float a, float b) { put(7, a, b); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv1(int a, int b) { put(9, a, b); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv2(int a, int b) { put(11, a, b); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setNormal(float x, float y, float z) { put(13, x, y, z); return this; }
    }

    /** Быстрая отрисовка деталей против обычной: те же вершины, а пропущено только то, что смотрит от глаз. */
    private void same() {
        step("same vertices", () -> {
            @SuppressWarnings("unchecked") List<String> parts = (List<String>) still2("com.soundgarden.client.Baked", "parts");
            List<String> none = new java.util.ArrayList<>();
            for (String n : parts) if (mc.getModelManager().getModel(net.minecraft.client.resources.model.ModelResourceLocation.standalone(Soundgarden.id("item/" + n))) == mc.getModelManager().getMissingModel()) none.add(n);
            check("все модели деталей на месте: " + parts.size() + ", нет " + none, none.isEmpty());
            var rnd = new java.util.Random(5);
            int all = 0, sent = 0, wrong = 0, lost = 0, told = 0;
            long slow = 0, fast = 0;
            for (int pass = 0; pass < 30; pass++) for (String n : parts) {
                var pose = new com.mojang.blaze3d.vertex.PoseStack();
                pose.translate(rnd.nextGaussian() * 5, rnd.nextGaussian() * 2, rnd.nextGaussian() * 5);
                pose.mulPose(new org.joml.Quaternionf().rotationXYZ(rnd.nextFloat() * 6, rnd.nextFloat() * 6, rnd.nextFloat() * 6));
                float k = 0.3F + rnd.nextFloat();
                pose.scale(k, k, k);
                int light = net.minecraft.client.renderer.LightTexture.pack(rnd.nextInt(16), rnd.nextInt(16));
                Tape2 a = new Tape2(), b = new Tape2();
                var model = mc.getModelManager().getModel(net.minecraft.client.resources.model.ModelResourceLocation.standalone(Soundgarden.id("item/" + n)));
                Object shape = still2("com.soundgarden.client.Baked", "shape", n);
                long t = System.nanoTime();
                mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), a, null, model, 1, 1, 1, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, net.neoforged.neoforge.client.model.data.ModelData.EMPTY, null);
                long u = System.nanoTime();
                still2("com.soundgarden.client.Baked", "write", shape, pose.last(), b, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, -1, true);
                if (pass > 5) { slow += u - t; fast += System.nanoTime() - u; }
                int j = 0;
                for (int i = 0; i < a.v.size(); i += 4) {
                    all++;
                    boolean eq = j < b.v.size();
                    for (int c = 0; eq && c < 4; c++) for (int e = 0; eq && e < 16; e++) eq = Math.abs(a.v.get(i + c)[e] - b.v.get(j + c)[e]) < (e < 3 ? 1e-3 : e >= 13 ? 0.02 : e < 7 ? 1.1 : 1e-5);
                    if (eq) {
                        j += 4;
                        sent++;
                        continue;
                    }
                    org.joml.Vector3f p0 = new org.joml.Vector3f(a.v.get(i)), p1 = new org.joml.Vector3f(a.v.get(i + 1)), p2 = new org.joml.Vector3f(a.v.get(i + 2)), p3 = new org.joml.Vector3f(a.v.get(i + 3));
                    var out = new org.joml.Vector3f(p2).sub(p0).cross(new org.joml.Vector3f(p3).sub(p1));
                    if (out.dot(p0) < -1e-4F * out.length()) lost++;       // смотрит на нас, а её не нарисовали
                }
                if (j != b.v.size()) {
                    wrong++;
                    float best = 1e9F;
                    String why = "";
                    for (int i = 0; i < a.v.size(); i += 4) {              // самая похожая грань и чем она отличается
                        float d = 0;
                        for (int c = 0; c < 4; c++) for (int e = 0; e < 3; e++) d += Math.abs(a.v.get(i + c)[e] - b.v.get(j + c)[e]);
                        if (d >= best) continue;
                        best = d;
                        why = "";
                        for (int c = 0; c < 4; c++) for (int e = 0; e < 16; e++) if (Math.abs(a.v.get(i + c)[e] - b.v.get(j + c)[e]) > 1e-4) why += " " + c + ":" + e + "=" + a.v.get(i + c)[e] + "/" + b.v.get(j + c)[e];
                    }
                    if (told++ < 14) LOG.info("SHOTS разница {} грань {} из {}: {}", n, j / 4, b.v.size() / 4, why.substring(0, Math.min(260, why.length())));
                }
            }
            check("детали: граней " + all + ", отправлено " + sent + ", потеряно видимых " + lost + ", лишних или кривых " + wrong, lost == 0 && wrong == 0 && sent < all * 0.8);
            LOG.info("SHOTS bench детали: обычно {} мс, теперь {} мс", slow / 1000000, fast / 1000000);
        });
    }

    /** Ловушка рывков: подвесить кадр и найти запись о нём. */
    private void jerk() {
        wait(6, () -> { try { Thread.sleep(400); } catch (InterruptedException e) { } });
        wait(2, () -> {
            try {
                String s = java.nio.file.Files.readString(mc.gameDirectory.toPath().resolve("soundgarden/jerks.txt"));
                LOG.info("SHOTS рывки: {}", s.replace("\n", " | ").substring(0, Math.min(700, s.length())));
                check("рывок пойман, и виноватый назван", s.contains("ShotsMod") && s.contains("whose code: com.soundgarden ") && !s.contains("stood still"));
            } catch (java.io.IOException e) {
                check("файла с рывками нет: " + e, false);
            }
        });
    }

    // ---------------------------------------------------------------- колонки: своя площадка в шестидесяти блоках
    private static final int CLUB = -60;
    private BlockPos club(int x, int y, int z) { return o.offset(CLUB + x, y, z); }
    private com.soundgarden.block.SpeakerBlockEntity speaker(net.minecraft.world.level.Level lv, int x, int y, int z) { return (com.soundgarden.block.SpeakerBlockEntity) lv.getBlockEntity(club(x, y, z)); }
    private Item box(int i) { return Soundgarden.SPEAKER_ITEMS.get(i).get(); }
    private static final int[][] BOXES = {{-4, 0, -4}, {-4, 1, -4}, {4, 0, -4}, {4, 1, -4}, {-2, 4, -4}, {2, 4, -4}, {-3, 3, -7}, {3, 3, -7}, {0, 0, -5}};

    private void speakers() {
        server("club", (lv, p) -> {
            lv.setDayTime(5500);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(lv, o.getX() + CLUB + 0.5, o.getY() + 0.5, o.getZ() + 3.5, 180, 0);
            for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) lv.setBlock(club(x, -1, z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
            for (int x = -7; x <= 7; x++) for (int y = 0; y <= 5; y++) lv.setBlock(club(x, y, -8), (y < 1 ? Blocks.DARK_OAK_PLANKS : Blocks.WHITE_TERRACOTTA).defaultBlockState(), 2);
            for (int x = -5; x <= 5; x++) lv.setBlock(club(x, 5, -4), Soundgarden.TRUSS.get().defaultBlockState().setValue(com.soundgarden.block.TrussBlock.AXIS, Direction.Axis.X), 3);
            for (int s : new int[]{-4, 4}) {
                place(lv, p, box(4), club(s, 0, -4), 180);
                hang(lv, p, box(1), club(s, 0, -4), Direction.UP);
            }
            hang(lv, p, box(0), club(-2, 5, -4), Direction.DOWN);
            hang(lv, p, box(2), club(2, 5, -4), Direction.DOWN);
            hang(lv, p, box(5), club(-3, 3, -8), Direction.SOUTH);
            hang(lv, p, box(6), club(3, 3, -8), Direction.SOUTH);
            place(lv, p, box(7), club(0, 0, -5), 180);
            int n = 0;
            for (int[] b : BOXES) if (lv.getBlockState(club(b[0], b[1], b[2])).getBlock() instanceof com.soundgarden.block.SpeakerBlock && lv.getBlockState(club(b[0], b[1], b[2])).getValue(com.soundgarden.block.SpeakerBlock.FACING) == Direction.SOUTH) n++;
            check("колонки стоят, висят и смотрят в зал: " + n, n == BOXES.length);
            check("висят под фермой и на стене", lv.getBlockState(club(-2, 4, -4)).getValue(com.soundgarden.block.SpeakerBlock.HANGING) && lv.getBlockState(club(-3, 3, -7)).getValue(com.soundgarden.block.SpeakerBlock.WALL) && !lv.getBlockState(club(4, 1, -4)).getValue(com.soundgarden.block.SpeakerBlock.WALL));
        });
        step("no hud", () -> mc.options.hideGui = true);
        view("k_all", CLUB + 0.5, 3.4, 180, -4, 2, 1.0);
        view("k_left", CLUB - 1.6, -0.6, 150, 6, 1, 0.6);
        view("k_hung", CLUB + 0.2, -1.4, 142, -22, 1, 2.2);
        view("k_wall", CLUB - 1.0, -4.6, 135, -4, 1, 1.9);
        server("clubbers", (lv, p) -> {
            for (int i = 0; i < 9; i++) {
                Person f = new Person(Soundgarden.PERSON.get(), lv);
                f.moveTo(o.getX() + CLUB - 5 + i * 1.3, o.getY(), o.getZ() + 5.5 + i % 3, 180, 0);
                f.arrive(Person.FAN, 180);
                lv.addFreshEntity(f);
            }
        });
        view("k_back", CLUB - 6.5, -7.2, 300, 10, 1, 1.0);
        // без усилителя: щёлкнул по колонке, нашёл песню — играет
        server("near", (lv, p) -> p.teleportTo(lv, o.getX() + CLUB + 0.5, o.getY(), o.getZ() - 2.0, 180, 30));
        wait(1, () -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(club(0, 0, -5)), Direction.SOUTH, club(0, 0, -5), false)));
        until("shelf of a speaker", () -> mc.screen != null && mc.screen.getClass().getSimpleName().equals("Shelf"), 10, () -> {
            check("полка открылась у самой колонки", this.<com.soundgarden.block.DeskBlockEntity>field(mc.screen, "desk") == speaker(mc.level, 0, 0, -5));
            for (char c : "подвал".toCharArray()) mc.screen.charTyped(c, 0);
            guitar = bass = drums = pianos = voices = 0;
        });
        wait(0.5, () -> { shot("k_shelf"); mc.screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0); });
        wait(0.5, () -> { if (mc.screen != null) mc.screen.onClose(); });
        until("speaker plays", () -> speaker(mc.level, 0, 0, -5).playing(), 10, () -> check("играет " + speaker(mc.level, 0, 0, -5).now().getString(), speaker(mc.level, 0, 0, -5).song() != null && speaker(mc.level, 0, 0, -5).song().id.equals("basement")));
        float[] most = new float[BOXES.length];
        int[] over = {0, 0};
        wait(10, () -> {});
        for (int i = 0; i < 60; i++) wait(0.05, () -> {
            for (int k = 0; k < BOXES.length; k++) most[k] = Math.max(most[k], (Float) ask(still2("com.soundgarden.client.Speakers", "cone", speaker(mc.level, BOXES[k][0], BOXES[k][1], BOXES[k][2])), "out", net.minecraft.Util.getMillis()));
            over[0] = Math.max(over[0], mc.getSoundManager().soundEngine.instanceToChannel.size());
        });
        step("ghosts", () -> {
            check("без единого музыканта звучит вся группа: гитара " + guitar + ", бас " + bass + ", барабаны " + drums + ", клавиши " + pianos + ", голос " + voices, guitar > 5 && bass > 20 && drums > 40 && pianos > 5);
            int on = 0, move = 0;
            for (int k = 0; k < BOXES.length; k++) {
                if (mc.level.getBlockState(club(BOXES[k][0], BOXES[k][1], BOXES[k][2])).getValue(com.soundgarden.block.SpeakerBlock.LIT)) on++;
                if (most[k] > 0.3F) move++;
            }
            check("все колонки включились: " + on + ", диффузоры ходят: " + move, on == BOXES.length && move == BOXES.length);
            check("звуков разом " + over[0] + " — колонки их не размножают", over[0] < 70);
            Vec3 ear = mc.gameRenderer.getMainCamera().getPosition(), from = club(0, 0, -5).getCenter();
            Vec3 l = where(from, -1F), c = where(from, 0F), r = where(from, 1F);
            check(String.format("слева направо: %.1f, %.1f, %.1f; до звука %.1f", l.x - ear.x, c.x - ear.x, r.x - ear.x, c.distanceTo(ear)), l.x < c.x - 0.2 && r.x > c.x + 0.2);
        });
        view("k_play", CLUB + 0.5, 3.4, 180, -4, 1.2, 1.0);
        view("k_play_close", CLUB - 2.4, -1.4, 148, 8, 1, 0.5);
        view("k_crowd", CLUB + 7.5, 7.5, 138, 12, 5, 3.2);
        server("crowd", (lv, p) -> check("на колонки пришли зрители", clubbers(lv).stream().filter(f -> f.mood() != Person.IDLE).count() >= 5));
        step("bench", () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(5, () -> { measure = false; LOG.info("SHOTS bench девять колонок и зал: {} мс процессора на кадр, кадров {}", String.format("%.2f", cpuSum / 1e6 / Math.max(1, frames)), frames); });
        server("stop", (lv, p) -> {
            p.teleportTo(lv, o.getX() + CLUB + 0.5, o.getY(), o.getZ() - 2.0, 180, 30);
            p.setShiftKeyDown(true);
            p.gameMode.useItemOn(p, lv, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(club(-4, 0, -4)), Direction.SOUTH, club(-4, 0, -4), false));
            p.setShiftKeyDown(false);
            check("другая колонка остановила ту же песню", !speaker(lv, 0, 0, -5).playing());
        });
        // рядом усилитель: колонки слушаются его
        server("amp stands", (lv, p) -> place(lv, p, Soundgarden.AMP_CREAM_ITEM.get(), club(8, 0, 2), 180));
        wait(0.5, () -> {});
        server("amp", (lv, p) -> {
            AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(club(8, 0, 2));
            songTo(a, com.soundgarden.music.Songs.ALL.stream().map(s -> s.id).toList().indexOf("funk"));
            p.setShiftKeyDown(true);
            p.gameMode.useItemOn(p, lv, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(club(4, 1, -4)), Direction.SOUTH, club(4, 1, -4), false));
            p.setShiftKeyDown(false);
            check("колонка включила усилитель", a.playing() && !speaker(lv, 4, 1, -4).playing());
            shift(a, 9000);
            drums = 0;
        });
        wait(5, () -> check("усилитель звучит через колонки: ударов " + drums, drums > 15 && mc.level.getBlockState(club(-3, 3, -7)).getValue(com.soundgarden.block.SpeakerBlock.LIT)));
        server("louder", (lv, p) -> { AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(club(8, 0, 2)); float v = a.volume(); speaker(lv, 0, 0, -5).loud(-1, p); check("громкость с колонки: " + v + " -> " + a.volume(), a.volume() < v); lv.destroyBlock(club(8, 0, 2), false); });
        if (Orchestra.here) {                                              // пульт без оркестра: классику играют сами колонки
        server("podium stands", (lv, p) -> place(lv, p, Orchestra.PODIUM_ITEM.get(), club(8, 0, 2), 180));
        wait(0.5, () -> {});
        server("podium", (lv, p) -> {
            orch = 0;
            pianos = 0;
            com.soundgarden.block.DeskBlockEntity d = (com.soundgarden.block.DeskBlockEntity) lv.getBlockEntity(club(8, 0, 2));
            d.choose(1, null, 0, p);
            check("пульт играет без оркестра", d.playing());
        });
        wait(9, () -> check("классика из колонок: оркестр " + orch + ", рояль " + pianos, orch + pianos > 20));
        }
        server("clean", (lv, p) -> {
            lv.destroyBlock(club(8, 0, 2), false);
            clubbers(lv).forEach(net.minecraft.world.entity.Entity::discard);
            p.teleportTo(lv, o.getX() + 0.5, o.getY(), o.getZ() + 2.5, 180, 0);
        });
        wait(2, () -> {});
    }

    private List<Person> clubbers(ServerLevel lv) { return lv.getEntitiesOfClass(Person.class, new AABB(club(0, 0, 0)).inflate(22)); }

    private Object ask(Object on, String name, Object... a) {
        try {
            for (var m : on.getClass().getDeclaredMethods()) if (m.getName().equals(name) && m.getParameterCount() == a.length) {
                m.setAccessible(true);
                return m.invoke(on, a);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalStateException(name);
    }

    private Vec3 where(Vec3 from, float pan) { return (Vec3) still2("com.soundgarden.client.Speakers", "place", from, pan); }

    /** Позвать статический метод клиентской части. */
    private Object still2(String cls, String name, Object... a) {
        try {
            for (var m : Class.forName(cls).getDeclaredMethods()) {
                if (!m.getName().equals(name) || m.getParameterCount() != a.length) continue;
                boolean fits = true;
                for (int i = 0; i < a.length; i++) fits &= m.getParameterTypes()[i].isInstance(a[i]) || m.getParameterTypes()[i] == float.class && a[i] instanceof Float || m.getParameterTypes()[i] == int.class && a[i] instanceof Integer || m.getParameterTypes()[i] == boolean.class && a[i] instanceof Boolean;
                if (!fits) continue;
                m.setAccessible(true);
                return m.invoke(null, a);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalStateException(name);
    }

    /** Полка с музыкой: много файлов, поиск, любимое, игра по порядку; и подсказки на самом крупном интерфейсе. */
    private void shelf() {
        step("files", () -> {
            try (var in = com.soundgarden.music.Classics.home.getResourceAsStream("/soundgarden_pieces/rag.mid")) {
                byte[] b = in.readAllBytes();
                String[] who = {"Ветер", "Дождь", "Полночь", "Трамвай", "Лампа", "Осень", "Кофе", "Берег", "Ёлка", "Очень длинное название песни, которое никуда не влезает целиком"};
                for (int i = 0; i < 120; i++) {
                    java.nio.file.Path f = mc.gameDirectory.toPath().resolve("soundgarden/music/" + (i % 3 == 0 ? "Плейлист " + i % 4 + "/" : "") + who[i % who.length] + " " + (i / who.length + 1) + ".mid");
                    java.nio.file.Files.createDirectories(f.getParent());
                    byte[] c = java.util.Arrays.copyOf(b, b.length + 12);          // лишний кусок в конце: файлы разные, ноты те же
                    c[b.length] = 'X'; c[b.length + 1] = 'X'; c[b.length + 2] = 'X'; c[b.length + 3] = 'X'; c[b.length + 7] = 4; c[b.length + 8] = (byte) i;
                    java.nio.file.Files.write(f, c);
                }
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
        });
        server("to the amp", (lv, p) -> { p.teleportTo(lv, amp.getX() + 0.5, amp.getY(), amp.getZ() + 2.4, 180, 20); if (lv.getBlockState(amp).getValue(AmpBlock.ON)) press(lv, p, AmpBlock.LAMP); });
        wait(0.6, () -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, knob(amp, Direction.SOUTH, AmpBlock.SONG)));
        until("shelf", () -> mc.screen != null && mc.screen.getClass().getSimpleName().equals("Shelf") && this.<Integer>field(mc.screen, "mine") >= 120, 30, () -> check("список открылся, своих песен " + field(mc.screen, "mine"), true));
        wait(0.4, () -> { shot("shelf_all"); mc.screen.keyPressed(GLFW.GLFW_KEY_TAB, 0, 1); });
        wait(0.3, () -> { shot("shelf_mine"); for (char c : "елка 7".toCharArray()) mc.screen.charTyped(c, 0); });
        wait(0.4, () -> {
            int n = this.<List<?>>field(mc.screen, "shown").size();
            check("поиск нашёл: " + n, n == 1);
            shot("shelf_search");
            mc.screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        });
        until("plays", () -> desk(amp).playing() && desk(amp).tune() != null, 10, () -> check("заиграла найденная: " + desk(amp).tune().title(), desk(amp).tune().title().startsWith("Ёлка 7")));
        wait(0.4, () -> {
            int[] x = new int[0];
            try {
                var m = mc.screen.getClass().getDeclaredMethod("buttons");
                m.setAccessible(true);
                x = (int[]) m.invoke(mc.screen);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            int y = this.<Integer>field(mc.screen, "top") + this.<Integer>field(mc.screen, "high") - 15;
            mc.screen.mouseClicked(x[2] + 4, y, 0);                         // «потом: следующая»
            mc.screen.mouseClicked(this.<Integer>field(mc.screen, "left") + 10, this.<Integer>field(mc.screen, "listTop") + 6, 0);   // звёздочка
        });
        wait(0.6, () -> { check("порядок дошёл до усилителя: " + desk(amp).order(), desk(amp).order() == 1); shot("shelf_star"); mc.screen.onClose(); });
        server("end it", (lv, p) -> { AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp); shift(a, a.tune().ms() - 1000); });
        until("next one", () -> desk(amp).tune() != null && !desk(amp).tune().title().startsWith("Ёлка 7"), 20, () -> check("следующая пошла сама: " + desk(amp).tune().title(), desk(amp).playing()));
        server("quiet", (lv, p) -> { AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp); set(a, "order", 0); if (a.playing()) press(lv, p, AmpBlock.LAMP); songTo(a, 0); });
        step("clean shelf", () -> {                                         // пробные песни дальше только мешают
            try (var s = java.nio.file.Files.walk(mc.gameDirectory.toPath().resolve("soundgarden/music"))) {
                for (var f : s.filter(java.nio.file.Files::isRegularFile).toList()) java.nio.file.Files.delete(f);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        // огромный интерфейс
        hold(Soundgarden.INSTRUMENTS.get(0).get());
        step("big gui", () -> { mc.options.guiScale().set(3); mc.resizeDisplay(); mc.options.hideGui = false; mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND); });
        wait(0.6, () -> { shot("big_gui_hint"); tap(GLFW.GLFW_KEY_ESCAPE); });
        wait(0.5, () -> { if (mc.screen != null) mc.screen.onClose(); mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, knob(amp, Direction.SOUTH, AmpBlock.SONG)); });
        wait(1, () -> { shot("big_gui_shelf"); if (mc.screen != null) mc.screen.onClose(); mc.options.guiScale().set(2); mc.resizeDisplay(); mc.options.hideGui = true; });
        wait(0.5, () -> {});
    }

    /** С шейдерами: те же лучи, лазеры и экран, ночью и днём. */
    private void shade() {
        rig(false);
        for (int i = 0; i < 2; i++) {
            int n = i;
            server("shade song", (lv, p) -> { lv.setDayTime(n == 0 ? 18000 : 5500); song(lv, p, "elevator", 3, 300); set(gear(lv, CONSOLE_X, 0, 3), "color", 2); lv.sendBlockUpdated(o.offset(CONSOLE_X, 0, 3), lv.getBlockState(o.offset(CONSOLE_X, 0, 3)), lv.getBlockState(o.offset(CONSOLE_X, 0, 3)), 2); });
            view("s_front" + n, 0.5, 7.5, 180, -4, 9, 1.4);
            server("fire", (lv, p) -> { for (int x : new int[]{-5, 5}) p.gameMode.useItemOn(p, lv, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(o.offset(x, 1, -5)), Direction.SOUTH, o.offset(x, 1, -5), false)); });
            view("s_low" + n, -4.5, 3.0, 205, -14, 5, 0.2);
        }
        server("shade modes", (lv, p) -> { lv.setDayTime(18000); song(lv, p, "elevator", 3, 300); });
        view("s_wide", 0.5, 7.5, 180, -4, 6, 1.4);
        wait(4, () -> shot("s_song0"));
        wait(5, () -> shot("s_song1"));
        view("s_hall", 3.5, -3, 20, -6, 3, 1.4);
        wait(4, () -> shot("s_hall"));
        step("iris", () -> check("Iris включён: " + iris(), iris()));
    }

    private static boolean iris() {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            return (boolean) api.getMethod("isShaderPackInUse").invoke(api.getMethod("getInstance").invoke(null));
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /** Педали: наступил — включилась, звук другой, сошёл — осталась, наступил снова — выключилась. */
    private void pedals() {
        server("pedals", (lv, p) -> {
            for (int i = 0; i < 3; i++) lv.setBlock(o.offset(-1 + i, 0, -1), Soundgarden.PEDALS.get(i).get().defaultBlockState(), 3);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        });
        hold(Soundgarden.INSTRUMENTS.get(0).get());
        view("pedals", 0.5, 1.6, 180, 38, 1);
        step("use", () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        wait(0.6, () -> { guitar = bass = 0; tap(GLFW.GLFW_KEY_1); });
        wait(1.6, () -> check("без педалей аккорд один: " + guitar + "/" + bass, guitar == 1 && bass == 0));
        server("step echo", (lv, p) -> p.teleportTo(lv, o.getX() - 0.5, o.getY() + 0.2, o.getZ() - 0.5, 180, 30));
        wait(0.8, () -> { check("эхо включено ногой", pedal(0)); guitar = bass = 0; tap(GLFW.GLFW_KEY_1); });
        wait(1.8, () -> { check("эхо повторило три раза: " + guitar, guitar == 4); });
        server("step wah", (lv, p) -> p.teleportTo(lv, o.getX() + 0.5, o.getY() + 0.2, o.getZ() - 0.5, 180, 30));
        wait(0.6, () -> check("вау включено ногой", pedal(1)));
        server("step octave", (lv, p) -> p.teleportTo(lv, o.getX() + 1.5, o.getY() + 0.2, o.getZ() - 0.5, 180, 30));
        wait(0.8, () -> { check("все три горят", pedal(0) && pedal(1) && pedal(2)); guitar = bass = 0; tap(GLFW.GLFW_KEY_1); mc.options.hideGui = false; });
        wait(0.3, () -> { shot("pedals_on"); mc.options.hideGui = true; });
        wait(1.5, () -> {
            check("октава добавила бас, эхо повторило и его: " + guitar + "/" + bass, guitar == 4 && bass == 4);
            java.util.Map<net.minecraft.resources.ResourceLocation, java.util.concurrent.CompletableFuture<?>> c = this.field(this.field(this.field(mc.getSoundManager(), "soundEngine"), "soundBuffers"), "cache");
            long wah = c.entrySet().stream().filter(e -> e.getKey().getPath().contains("/wah/") && e.getValue().isDone() && !e.getValue().isCompletedExceptionally()).count();
            check("вау посчитано: " + wah, wah >= 2);
        });
        server("step off", (lv, p) -> p.teleportTo(lv, o.getX() + 0.5, o.getY(), o.getZ() + 1.5, 180, 0));
        wait(0.4, () -> check("сошёл — педаль горит", pedal(2)));
        for (int i = 0; i < 3; i++) {
            int n = i;
            server("off " + i, (lv, p) -> p.teleportTo(lv, o.getX() - 0.5 + n, o.getY() + 0.2, o.getZ() - 0.5, 180, 30));
            wait(0.5, () -> check("наступил снова — погасла", !pedal(n)));
        }
        step("guitar away", () -> tap(GLFW.GLFW_KEY_ESCAPE));
    }

    private boolean pedal(int i) { return mc.level.getBlockState(o.offset(-1 + i, 0, -1)).getValue(com.soundgarden.block.PedalBlock.ON); }

    /** Клавиши у игрока: аккорды, ритм, перебор, соло, все звуки. */
    private void piano() {
        hold(Soundgarden.SYNTHS.get(0).get());
        step("hud", () -> mc.options.hideGui = false);
        view("synth_hand", 0.5, 2.5, 180, 0, 0.6);
        step("use", () -> { mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND); pianos = 0; });
        wait(0.8, () -> { check("встал за клавиши", Band.instrument(mc.player) == Hit.KEYS); tap(GLFW.GLFW_KEY_2); });
        wait(0.15, () -> { check("аккорд — четыре ноты: " + pianos, pianos == 4); shot("keys_first"); mc.options.keyUp.setDown(true); before = (int) (mc.player.getZ() * 100); });
        wait(0.5, () -> { check("с клавиатурой не ходят", Math.abs(mc.player.getZ() * 100 - before) < 3); mc.options.keyUp.setDown(false); pianos = 0; press(0, 1); });
        wait(2.05, () -> { check("зажал — аккомпанемент сам: " + pianos, pianos >= 12 && pianos < 60); press(0, 0); mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); });
        wait(0.4, () -> { pianos = 0; press(1, 1); });
        wait(1.6, () -> { check("ПКМ — перебор: " + pianos, pianos >= 6); shot("keys_third"); press(1, 0); mc.options.setCameraType(CameraType.FIRST_PERSON); });
        for (int i = 0; i < 4; i++) {
            int n = i;
            wait(0.5, () -> { tap(GLFW.GLFW_KEY_RIGHT_BRACKET); pianos = 0; key(GLFW.GLFW_KEY_1, 1); });
            wait(1, () -> check("звук " + com.soundgarden.music.Bank.KEYS[(n + 1) % 4] + " слышен", pianos >= 4 && soundsLike("keys." + com.soundgarden.music.Bank.KEYS[(n + 1) % 4]) > 0));
            step("up", () -> key(GLFW.GLFW_KEY_1, 0));
            wait(1.6, () -> check("отпустил — стихло: " + soundsLike("keys."), soundsLike("keys.") == 0));
        }
        step("solo mode", () -> { tap(GLFW.GLFW_KEY_TAB); pianos = 0; key(GLFW.GLFW_KEY_3, 1); });
        wait(2, () -> { check("готовое соло: " + pianos, pianos >= 6); shot("keys_licks"); key(GLFW.GLFW_KEY_3, 0); tap(GLFW.GLFW_KEY_TAB); });
        wait(0.3, () -> { pianos = 0; for (int k : new int[]{GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_G}) key(k, 1); });
        wait(0.2, () -> { check("три ноты разом: " + pianos, pianos == 3 && soundsLike("keys.") >= 3); shot("keys_solo"); for (int k : new int[]{GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_G}) key(k, 0); tap(GLFW.GLFW_KEY_TAB); });
        wait(0.3, () -> { pianos = 0; for (int k : new int[]{GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_Q, GLFW.GLFW_KEY_2}) tap(k); });
        wait(0.3, () -> { check("как на рояле: " + pianos, pianos == 4); tap(GLFW.GLFW_KEY_ESCAPE); });
        wait(0.3, () -> { check("убрал клавиши", Band.instrument(mc.player) < 0 && mc.screen == null); mc.options.hideGui = true; });
    }

    /** Портастудия: записал бас, он играет по кругу, поверх — клавиши; музыкант подхватывает свою дорожку. */
    private void studio() {
        BlockPos[] at = {null};
        server("studio", (lv, p) -> {
            at[0] = o.offset(2, 0, 1);
            lv.setBlock(at[0], Soundgarden.STUDIO.get().defaultBlockState(), 3);
            check("портастудия стоит", lv.getBlockEntity(at[0]) instanceof com.soundgarden.block.StudioBlockEntity);
            // басист уходит: сначала послушаем саму плёнку
            for (Person m : lv.getEntitiesOfClass(Person.class, new AABB(o).inflate(30), q -> q.playing() == Hit.BASS)) m.discard();
            p.teleportTo(lv, o.getX() + 0.5, o.getY(), o.getZ() + 2.5, 180, 10);
        });
        hold(Soundgarden.INSTRUMENTS.get(5).get());
        step("use", () -> { mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND); mc.options.hideGui = false; });
        wait(0.6, () -> { shot("studio_hint"); tap(GLFW.GLFW_KEY_ENTER); });
        wait(1, () -> shot("studio_count"));
        until("rec", () -> this.<Number>still("com.soundgarden.client.Tape", "state").intValue() == 2, 6, () -> { bass = 0; press(0, 1); });
        wait(2, () -> shot("studio_rec"));
        wait(1.9, () -> { press(0, 0); before = bass; tap(GLFW.GLFW_KEY_ENTER); });
        wait(0.6, () -> {
            var b = (com.soundgarden.block.StudioBlockEntity) mc.level.getBlockEntity(at[0]);
            check("записано: тактов " + b.bars() + ", касаний " + b.track(Hit.BASS).length / 2 + ", сыграно " + before, b.bars() == 2 && b.playing() && b.track(Hit.BASS).length / 2 >= before);
            tap(GLFW.GLFW_KEY_ESCAPE);
            bass = 0;
        });
        wait(4, () -> { check("плёнка играет сама: " + bass + " из " + before, Math.abs(bass - before) <= 2); shot("studio_play"); });
        hold(Soundgarden.SYNTHS.get(1).get());
        step("use", () -> { mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND); tap(GLFW.GLFW_KEY_ENTER); });
        until("rec over", () -> this.<Number>still("com.soundgarden.client.Tape", "state").intValue() == 2, 12, () -> { bass = 0; key(GLFW.GLFW_KEY_1, 1); });
        wait(1.9, () -> { key(GLFW.GLFW_KEY_1, 0); key(GLFW.GLFW_KEY_6, 1); shot("studio_over"); });
        wait(1, () -> key(GLFW.GLFW_KEY_6, 0));
        until("kept", () -> ((com.soundgarden.block.StudioBlockEntity) mc.level.getBlockEntity(at[0])).track(Hit.KEYS).length > 8, 8, () -> LOG.info("SHOTS ok: клавиши легли на готовый круг, бас под ними играл: {}", bass));
        step("away", () -> { tap(GLFW.GLFW_KEY_ESCAPE); pianos = bass = 0; });
        wait(3, () -> check("круг из двух дорожек: бас " + bass + ", клавиши " + pianos, bass > 4 && pianos > 8));
        server("bass player", (lv, p) -> { person(lv, p, true, 2.6, 1, -5.3, Soundgarden.INSTRUMENTS.get(6).get()); p.teleportTo(lv, o.getX() + 2.5, o.getY(), o.getZ() + 2.4, 180, 48); });
        wait(4, () -> {
            java.util.Map<?, ?> all = still("com.soundgarden.client.Tape", "REELS");
            Person[] who = this.field(all.values().iterator().next(), "who");
            check("басист и клавишник взяли свои дорожки", who[Hit.BASS] != null && who[Hit.KEYS] != null);
            shot("studio_block");
        });
        view("studio_band", 0.5, 0.4, 180, -4, 1.5);
        server("crowd came", (lv, p) -> {
            check("публика слушает плёнку", fans(lv).stream().filter(f -> f.mood() == Person.WATCH).count() >= 6);
            var b = (com.soundgarden.block.StudioBlockEntity) lv.getBlockEntity(at[0]);
            BlockHitResult pad = new BlockHitResult(Vec3.atBottomCenterOf(at[0]).add(1.3 / 16, 4.4 / 16, 2 / 16.0), Direction.UP, at[0], false);
            p.gameMode.useItemOn(p, lv, ItemStack.EMPTY, InteractionHand.MAIN_HAND, pad);
            check("дорожку заглушили", b.muted(Hit.BASS));
            p.setShiftKeyDown(true);
            p.gameMode.useItemOn(p, lv, ItemStack.EMPTY, InteractionHand.MAIN_HAND, pad);
            p.setShiftKeyDown(false);
            check("присев — стёрли", b.track(Hit.BASS).length == 0 && b.track(Hit.KEYS).length > 0);
            List<ItemStack> drop = net.minecraft.world.level.block.Block.getDrops(lv.getBlockState(at[0]), lv, at[0], b);
            lv.setBlock(at[0], Blocks.AIR.defaultBlockState(), 3);
            p.setItemInHand(InteractionHand.MAIN_HAND, drop.getFirst());
            p.setYRot(180.01F);
            p.gameMode.useItemOn(p, lv, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atBottomCenterOf(at[0]), Direction.UP, at[0].below(), false));
            check("сломал и поставил — запись цела", lv.getBlockEntity(at[0]) instanceof com.soundgarden.block.StudioBlockEntity n && n.track(Hit.KEYS).length > 0 && !n.playing());
            p.getInventory().clearContent();
        });
        step("bare", () -> { mc.options.hideGui = true; pianos = 0; });
        wait(1.5, () -> check("стоит — молчит: " + pianos, pianos == 0));
    }

    /** Каждая песня звучит, доигрывается сама, концерт переходит дальше, красный камень включает. */
    private void songs() {
        for (int i = 0; i < com.soundgarden.music.Songs.ALL.size(); i++) {
            int n = i;
            server("song " + i, (lv, p) -> {
                AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp);
                if (a.playing()) press(lv, p, AmpBlock.LAMP);
                songTo(a, n);
                press(lv, p, AmpBlock.LAMP);
                shift(a, n == 1 ? 15000 : 9000);
            });
            wait(0.5, () -> { guitar = bass = drums = 0; });
            wait(3, () -> check("песня " + com.soundgarden.music.Songs.get(n).id + ": гитара " + guitar + ", бас " + bass + ", барабаны " + drums, guitar + soundsLike("solo.") > 0 && bass > 0 && drums > 0));
        }
        server("the solo", (lv, p) -> {
            AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp);
            if (a.playing()) press(lv, p, AmpBlock.LAMP);
            songTo(a, 0);
            press(lv, p, AmpBlock.LAMP);
            shift(a, a.song().takes.stream().filter(t -> t.id().equals("yard_3")).findFirst().orElseThrow().ms() - 1500);
        });
        wait(1, () -> { takes = legato = 0; });
        wait(9, () -> { check("большое соло идёт одной записью: записей " + takes + ", отдельных связных нот " + legato, takes == 1 && legato == 0); });
        server("solo off", (lv, p) -> press(lv, p, AmpBlock.LAMP));
        wait(0.6, () -> check("выключили — соло оборвалось", soundsLike("solo.") == 0));
        wait(8, () -> {});                                                 // дать публике дохлопать
        server("solo on", (lv, p) -> press(lv, p, AmpBlock.LAMP));
        server("to the end", (lv, p) -> { AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp); shift(a, a.song().lengthMs - 6500); });
        wait(9, () -> {});
        server("ended", (lv, p) -> {
            check("песня доиграла и выключилась сама", !lv.getBlockState(amp).getValue(AmpBlock.ON));
            check("после неё хлопают", fans(lv).stream().filter(f -> f.mood() == Person.APPLAUD).count() >= 6);
        });
        server("concert", (lv, p) -> {
            AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp);
            songTo(a, a.concert());
            lv.setBlock(amp.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            check("красный камень включил концерт", lv.getBlockState(amp).getValue(AmpBlock.ON) && a.song().id.equals("yard"));
            shift(a, a.song().lengthMs - 1500);
        });
        wait(9, () -> {});
        server("next song", (lv, p) -> {
            AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp);
            check("концерт перешёл к следующей: " + (a.song() == null ? "нет" : a.song().id), a.song() != null && a.song().id.equals("evening"));
            press(lv, p, AmpBlock.LAMP);
            lv.setBlock(amp.above(), Blocks.AIR.defaultBlockState(), 3);
            check("камень убрали — само не включилось", !lv.getBlockState(amp).getValue(AmpBlock.ON));
        });
        // Shift + колесо по ручке
        view("wheel", -2.62, -7.3, 180, 0, 0.8, 1);
        server("land", (lv, p) -> { p.getAbilities().flying = false; p.onUpdateAbilities(); });
        step("sneak", () -> mc.options.keyShift.setDown(true));
        wait(0.8, () -> mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, knob(amp, Direction.SOUTH, AmpBlock.SONG).getLocation()));
        wait(0.6, () -> { before = ((AmpBlockEntity) mc.level.getBlockEntity(amp)).choice(); LOG.info("SHOTS wheel: shift {}, слот {}, под прицелом {}", mc.player.isShiftKeyDown(), mc.player.getInventory().selected, mc.hitResult.getLocation()); invoke(mc.mouseHandler, "onScroll", mc.getWindow().getWindow(), 0.0, 1.0); LOG.info("SHOTS wheel: слот стал {}", mc.player.getInventory().selected); });
        wait(0.6, () -> {
            check("Shift и колесо крутят ручку", ((AmpBlockEntity) mc.level.getBlockEntity(amp)).choice() == before - 1);
            mc.options.keyShift.setDown(false);
            mc.options.hideGui = false;
        });
        wait(0.3, () -> { shot("amp_song"); mc.options.hideGui = true; });
    }

    /** Сколько звуков с таким началом играет прямо сейчас. */
    private int soundsLike(String s) {
        int n = 0;
        for (var i : mc.getSoundManager().soundEngine.instanceToChannel.keySet()) if (i.getLocation().toString().startsWith("soundgarden:" + s) && mc.getSoundManager().isActive(i)) n++;
        return n;
    }

    /** Поставить ручку сразу на нужное место, не листая. */
    private void songTo(AmpBlockEntity a, int n) {
        set(a, "choice", n);
        if (a.playing()) invoke(a, "begin", false);
        invoke(a, "sync");
    }

    /** Промотать песню вперёд. */
    private void shift(AmpBlockEntity a, int ms) {
        set(a, "start", a.start() - ms / 50);
        invoke(a, "sync");
    }

    /** Что группа услышала в песне игрока; null — ещё учит. */
    private com.soundgarden.ears.Score score() {
        java.util.Map<?, ?> all = still("com.soundgarden.client.Show", "STAGES");
        for (Object st : all.values()) return field(st, "score");
        return null;
    }

    // ---------------------------------------------------------------- своя музыка: файл бросили в окно
    private com.soundgarden.block.DeskBlockEntity desk(BlockPos p) { return (com.soundgarden.block.DeskBlockEntity) mc.level.getBlockEntity(p); }
    private void drop(java.nio.file.Path... f) { invoke(mc.mouseHandler, "onDrop", mc.getWindow().getWindow(), List.of(f), 0); }

    private java.nio.file.Path waltz() {
        java.nio.file.Path mid = mc.gameDirectory.toPath().resolve("drop/Мой вальс.mid");
        try (var in = com.soundgarden.music.Classics.home.getResourceAsStream("/soundgarden_pieces/rag.mid")) {
            java.nio.file.Files.createDirectories(mid.getParent());
            java.nio.file.Files.write(mid, in.readAllBytes());
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return mid;
    }

    private double beatWas, partFrom;
    private int first;

    /** Место в записи, мс. */
    private double time() {
        java.util.Map<?, ?> all = still("com.soundgarden.client.Show", "STAGES");
        for (Object st : all.values()) return field(st, "ms");
        return -1;
    }

    /** Нажать кнопку в строке слуха: номера — как в Shelf. */
    private void ear(int id) { ear(id, 0); }

    private void ear(int id, int button) {
        try {
            var f = Class.forName("com.soundgarden.client.Show").getDeclaredMethod("file", com.soundgarden.block.DeskBlockEntity.class);
            f.setAccessible(true);
            var k = Class.forName("com.soundgarden.client.Learn").getDeclaredMethod("fix", java.nio.file.Path.class);
            k.setAccessible(true);
            Object fix = k.invoke(null, f.invoke(null, desk(amp)));
            var m = mc.screen.getClass().getDeclaredMethod("cells", com.soundgarden.ears.Score.class, fix.getClass());
            m.setAccessible(true);
            for (Object c : (List<?>) m.invoke(mc.screen, score(), fix)) if (this.<Integer>field(c, "id") == id) {
                mc.screen.mouseClicked(this.<Integer>field(c, "x") + 3, this.<Integer>field(mc.screen, "top") + this.<Integer>field(mc.screen, "high") - 32, button);
                return;
            }
            check("кнопка слуха " + id + " на месте", false);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private boolean sung;

    /** Рот вокалиста на сцене: открыт ли. */
    private float mouth() {
        try {
            var of = Class.forName("com.soundgarden.client.Band").getDeclaredMethod("of", net.minecraft.world.entity.LivingEntity.class);
            of.setAccessible(true);
            for (Person q : mc.level.getEntitiesOfClass(Person.class, new AABB(amp).inflate(20))) if (q.playing() == Hit.VOICE) {
                Object st = of.invoke(null, q);
                if (st == null) continue;
                var f = st.getClass().getDeclaredField("mouth");
                f.setAccessible(true);
                return f.getFloat(st);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return -1;
    }

    /** Песня с настоящим голосом с 12-й по 20-ю секунду: певец молчит до него, поёт с ним и слушается «тут не поют». */
    private void singer() {
        server("near the amp", (lv, p) -> {
            p.teleportTo(lv, amp.getX() + 2.5, amp.getY(), amp.getZ() + 3.5, 130, 20);
            if (lv.getBlockState(amp).getValue(AmpBlock.ON)) press(lv, p, AmpBlock.LAMP);
        });
        wait(1, () -> { mc.options.hideGui = false; drop(mc.gameDirectory.toPath().resolve("paranoid/music/sung.ogg")); });
        until("sung on the amp", () -> desk(amp).tune() != null && desk(amp).tune().title().equals("sung"), 15, () -> {});
        server("play it", (lv, p) -> press(lv, p, AmpBlock.LAMP));
        until("voice found", () -> score() != null && score().sings, 60, () -> LOG.info("SHOTS bench: голос найден через {} с после пуска", String.format("%.1f", (System.nanoTime() - stepAt) / 1e9)));
        until("listened", () -> score() != null && score().deep, 240, () -> {
            var h = score();
            check("голос расслышан на своём месте", h.sings && h.voice(5000) == 0 && h.voice(9000) == 0 && h.voice(15000) > 0 && h.voice(18500) > 0 && h.voice(27000) == 0);
        });
        server("from start", (lv, p) -> { AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp); set(a, "start", lv.getGameTime() - 100); invoke(a, "sync"); });
        view("singer_waits", 0.9, -2.6, 172, 2, 1.5, 1.0);
        step("quiet", () -> check("пока голоса нет, вокалист молчит: " + mouth(), mouth() >= 0 && mouth() < 0.1F));
        until("sings", () -> time() > 13600, 40, () -> { check("запел голос — запел и вокалист: " + mouth(), mouth() > 0.3F); shot("singer_sings"); });
        server("back to the amp", (lv, p) -> p.teleportTo(lv, amp.getX() + 2.5, amp.getY(), amp.getZ() + 3.5, 130, 20));
        wait(0.3, () -> mc.options.hideGui = false);
        step("shelf", () -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, knob(amp, Direction.SOUTH, AmpBlock.SONG)));
        wait(0.6, () -> { check("список открыт", mc.screen != null); shot("ear_sung"); ear(10, 1); });
        wait(0.8, () -> check("«тут не поют» — замолчал: " + mouth(), score().voice(15000) == 0 && score().voice(18000) == 0));
        step("again", () -> ear(10, 1));
        wait(0.3, () -> { check("нажал ещё раз — вернулся", score().voice(15000) > 0); if (mc.screen != null) mc.screen.onClose(); });
        server("off", (lv, p) -> { if (lv.getBlockState(amp).getValue(AmpBlock.ON)) press(lv, p, AmpBlock.LAMP); press(lv, p, AmpBlock.SONG); });
        for (int i = 0; i < 2; i++) {
            wait(1, () -> {});
            server("flip", (lv, p) -> press(lv, p, AmpBlock.SONG));
        }
        wait(1, () -> check("после записи ручка вернулась к песням", !desk(amp).isOwn()));
    }

    // ---------------------------------------------------------------- трюки
    private Object state(net.minecraft.world.entity.LivingEntity e) {
        try {
            var of = Class.forName("com.soundgarden.client.Band").getDeclaredMethod("of", net.minecraft.world.entity.LivingEntity.class);
            of.setAccessible(true);
            return of.invoke(null, e);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private Object trick(net.minecraft.world.entity.LivingEntity e) {
        try {
            Object st = e == null ? null : state(e);
            return st == null ? null : find(st.getClass(), "trick").get(st);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private int kind(net.minecraft.world.entity.LivingEntity e) {
        try {
            Object t = trick(e);
            return t == null ? -1 : find(t.getClass(), "kind").getInt(t);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Начать трюк и застыть в нём на t мс (still) или идти дальше. */
    private void freeze(net.minecraft.world.entity.LivingEntity e, int kind, int variant, int t, boolean still) {
        try {
            var c = Class.forName("com.soundgarden.client.Tricks$Run").getDeclaredConstructors()[0];
            c.setAccessible(true);
            Object st = state(e);
            float k = still ? 1e6F : 1;
            find(st.getClass(), "trick").set(st, kind < 0 ? null : c.newInstance(kind, variant, net.minecraft.Util.getMillis() - (long) (t * (double) k), k, 0.8F));
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private Person musician(int inst) {
        return mc.level.getEntitiesOfClass(Person.class, new AABB(amp).inflate(20)).stream().filter(q -> q.playing() == inst).min(java.util.Comparator.comparingInt(w -> w.getId())).orElse(null);
    }

    /** Встать перед музыкантом: side — сбоку, градусы от его лица; far — дальше, up — выше груди. */
    private void before(String name, int inst, double side, double far, double up) {
        server(name, (lv, p) -> {
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            Person q = lv.getEntitiesOfClass(Person.class, new AABB(amp).inflate(20)).stream().filter(w -> w.playing() == inst).min(java.util.Comparator.comparingInt(w -> w.getId())).orElseThrow();
            double a = Math.toRadians(q.yBodyRot + side), x = q.getX() - Math.sin(a) * far, z = q.getZ() + Math.cos(a) * far;
            float pitch = (float) Math.toDegrees(Math.atan2(up, far));
            p.teleportTo(lv, x, q.getY() + 1.15 + up - p.getEyeHeight(), z, (float) Math.toDegrees(a) + 180, pitch);
        });
        wait(0.7, () -> {});
    }

    private void strip(String name, int inst, int kind, int variant, int... times) {
        for (int i = 0; i < times.length; i++) {
            int t = times[i], n = i;
            step("freeze", () -> freeze(musician(inst), kind, variant, t, true));
            wait(0.25, () -> shot(name + n));
        }
        step("thaw", () -> freeze(musician(inst), -1, 0, 0, true));
    }

    private void tricks() {
        step("no hud", () -> mc.options.hideGui = true);
        server("play", (lv, p) -> { if (!lv.getBlockState(amp).getValue(AmpBlock.ON)) press(lv, p, AmpBlock.LAMP); });
        wait(5, () -> {});
        before("at guitar", Hit.GUITAR, -35, 2.6, 0.1);
        strip("t00_jump", Hit.GUITAR, 0, 0, 200, 380, 580, 800, 940);
        strip("t00_split", Hit.GUITAR, 0, 1, 420, 580, 760);
        strip("t01_mill", Hit.GUITAR, 1, 0, 300, 560, 700, 820, 930, 1020, 1100);
        strip("t02_spin", Hit.GUITAR, 2, 0, 250, 430, 540, 630, 730, 850, 1000);
        strip("t03_knees", Hit.GUITAR, 3, 0, 180, 270, 360, 700, 2600);
        strip("t04_hero", Hit.GUITAR, 4, 0, 300, 480, 1100);
        strip("t05_behind", Hit.GUITAR, 5, 0, 300, 400, 470, 560, 650, 1600);
        before("at guitar's side", Hit.GUITAR, 95, 2.6, 0.1);
        strip("t03_side", Hit.GUITAR, 3, 0, 1, 180, 270, 360, 700);
        strip("t05_side", Hit.GUITAR, 5, 0, 300, 400, 470, 560, 650, 1600);
        before("behind guitar", Hit.GUITAR, 160, 2.6, 0.3);
        strip("t05_back", Hit.GUITAR, 5, 0, 1600);
        strip("t02_back", Hit.GUITAR, 2, 0, 540, 630, 730);
        strip("t03_back", Hit.GUITAR, 3, 0, 1, 700);
        before("at singer", Hit.VOICE, 25, 2.6, 0.1);
        strip("t10_mic", Hit.VOICE, 10, 0, 240, 400, 620, 850, 1000);
        strip("t11_turn", Hit.VOICE, 11, 0, 150, 400, 520, 640, 900);
        strip("t13_knees", Hit.VOICE, 3, 0, 900);
        strip("t14_jump", Hit.VOICE, 0, 1, 580);
        before("at drums", Hit.DRUMS, 50, 2.5, 0.9);
        strip("t06_twirl", Hit.DRUMS, 6, 0, 250, 450, 600, 750);
        strip("t07_toss", Hit.DRUMS, 7, 0, 300, 450, 670, 900, 1000);
        strip("t08_cross", Hit.DRUMS, 8, 0, 460, 520);
        // в движении: песня сама
        int[] seen = new int[17];
        int[] last = new int[1];
        long[] from = new long[1];
        server("song from the start", (lv, p) -> {
            AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp);
            press(lv, p, AmpBlock.LAMP);
            songTo(a, 0);
            press(lv, p, AmpBlock.LAMP);
        });
        view("t20_band", 0.5, 0.2, 180, -4, 1);
        step("clock", () -> from[0] = System.nanoTime());
        until("song", () -> {
            for (int i : new int[]{Hit.GUITAR, Hit.BASS, Hit.DRUMS, Hit.VOICE}) {
                Person q = musician(i);
                int k = q == null ? -1 : kind(q);
                if (k >= 0) { seen[k]++; last[0] = Math.max(last[0], k); }
            }
            return System.nanoTime() - from[0] > 62e9;
        }, 90, () -> {
            StringBuilder b = new StringBuilder();
            int n = 0;
            for (int i = 0; i < 16; i++) if (seen[i] > 0) { n++; b.append(com.soundgarden.motion.Trick.NAMES[i]).append(' '); }
            check("за минуту песни группа показала разное: " + b, n >= 3);
        });
        server("to the end", (lv, p) -> { AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp); var d = a.song().parts.get(com.soundgarden.music.Song.DRUMS); shift(a, d.get(d.size() - 1).ms() - 5200 - (int) (lv.getGameTime() - a.start()) * 50); });
        until("last chord", () -> kind(musician(Hit.DRUMS)) == 8, 15, () -> LOG.info("SHOTS ok: на последнем ударе барабанщик скрестил палочки"));
        wait(0.45, () -> shot("t21_end"));
        wait(4, () -> check("после песни все вернулись в обычную позу", trick(musician(Hit.DRUMS)) == null && trick(musician(Hit.GUITAR)) == null));
        server("again", (lv, p) -> { if (!lv.getBlockState(amp).getValue(AmpBlock.ON)) press(lv, p, AmpBlock.LAMP); AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp); songTo(a, 0); });
        view("t22_hall", -5.5, -2.2, -30, 12, 5, 1.6);
        step("wow", () -> freeze(musician(Hit.GUITAR), 0, 0, 800, false));
        for (int i = 0; i < 5; i++) { int n = i; wait(0.28, () -> shot("t23_wow" + n)); }
        wait(3.5, () -> shot("t23_calm"));
        server("off", (lv, p) -> { if (lv.getBlockState(amp).getValue(AmpBlock.ON)) press(lv, p, AmpBlock.LAMP); });
        // сам игрок
        double[] high = new double[2];
        hold(Soundgarden.INSTRUMENTS.get(0).get());
        step("hud", () -> mc.options.hideGui = false);
        view("t30_hand", -0.5, -1.2, 180, 0, 0.6);
        step("use", () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        wait(0.6, () -> { shot("t30_hint"); mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); high[0] = high[1] = mc.player.getY(); before = guitar; tap(GLFW.GLFW_KEY_UP); });
        until("jumped", () -> { high[1] = Math.max(high[1], mc.player.getY()); return trick(mc.player) == null; }, 6, () -> {
            check("стрелка вверх — прыгнул на " + String.format("%.2f", high[1] - high[0]), high[1] - high[0] > 0.9);
            check("приземлился с аккордом", guitar > before);
        });
        for (int i = 0; i < 3; i++) {
            int n = i, k = new int[]{GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_DOWN}[i];
            step("arrow", () -> { tap(k); check("трюк " + com.soundgarden.motion.Trick.NAMES[n + 1], kind(mc.player) == n + 1); });
            wait(0.55, () -> shot("t31_me" + n));
            if (i == 2) {
                step("walk", () -> { mc.options.keyUp.setDown(true); before = (int) (mc.player.getZ() * 100); });
                wait(0.6, () -> { check("на коленях не ходят", Math.abs(mc.player.getZ() * 100 - before) < 12); mc.options.keyUp.setDown(false); shot("t31_knees"); });
            }
            until("done", () -> trick(mc.player) == null, 8, () -> {});
        }
        step("shift", () -> { key(GLFW.GLFW_KEY_LEFT_SHIFT, 1); });
        step("first person", () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        step("let go", () -> key(GLFW.GLFW_KEY_LEFT_SHIFT, 0));
        mine("t32_mill", 1, 300, 700, 930, 1060);
        mine("t32_spin", 2, 300, 430, 850, 980);
        mine("t32_behind", 5, 300, 420);
        mine("t32_hero", 4, 1000);
        step("away", () -> tap(GLFW.GLFW_KEY_ESCAPE));
        hold(Soundgarden.SYNTHS.get(0).get());
        view("t33_synth", 0.5, 2.5, 180, 0, 0.6);
        step("use", () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        wait(0.8, () -> { pianos = 0; tap(GLFW.GLFW_KEY_LEFT); });
        wait(0.45, () -> shot("t33_gliss"));
        until("done", () -> trick(mc.player) == null, 8, () -> check("рука проехала по клавишам, нот " + pianos, pianos >= 12 && pianos <= 15));
        mine("t33_slam", 12, 400, 800);
        step("third", () -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        mine("t34_turn", 11, 300, 520, 640);
        mine("t34_slam", 12, 450, 820);
        mine("t34_gliss", 13, 300, 650, 860);
        mine("t34_fist", 14, 420, 630);
        step("first", () -> { mc.options.setCameraType(CameraType.FIRST_PERSON); tap(GLFW.GLFW_KEY_ESCAPE); });
        hold(Soundgarden.MICROPHONE.get());
        step("use", () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        wait(0.6, () -> check("микрофон в руках", Band.instrument(mc.player) == Hit.VOICE));
        mine("t35_mic", 10, 300, 450, 620);
        server("armour", (lv, p) -> p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new ItemStack(net.minecraft.world.item.Items.IRON_LEGGINGS)));
        step("third", () -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        wait(0.5, () -> {});
        mine("t36_armour", 3, 200, 430, 900);
        mine("t36_jump", 15, 300);
        step("first", () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        server("armour off", (lv, p) -> { p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, ItemStack.EMPTY); p.setHealth(p.getMaxHealth()); });
        step("drop", () -> { tap(GLFW.GLFW_KEY_ESCAPE); mc.options.hideGui = true; });
        server("empty hands", (lv, p) -> p.getInventory().clearContent());
        wait(0.5, () -> {});
    }

    private void mine(String name, int kind, int... times) {
        for (int i = 0; i < times.length; i++) {
            int t = times[i], n = i;
            step("freeze", () -> freeze(mc.player, kind, 0, t, true));
            wait(0.25, () -> shot(name + n));
        }
        step("thaw", () -> freeze(mc.player, -1, 0, 0, true));
    }

    /** Движения и ноги вблизи: барабанщик за обеими установками, вокалист в проигрыше, зал. */
    private void motion() {
        server("play", (lv, p) -> { if (!lv.getBlockState(amp).getValue(AmpBlock.ON)) press(lv, p, AmpBlock.LAMP); });
        wait(6, () -> {});
        view("m1_right", -1.5, -9.1, -88, 24, 1.5, 0.9);
        for (int i = 2; i < 5; i++) { int n = i; wait(0.14, () -> shot("m1_right" + n)); }
        view("m2_left", 2.5, -9.1, 88, 24, 1.5, 0.9);
        for (int i = 2; i < 8; i++) { int n = i; wait(0.11, () -> shot("m2_left" + n)); }
        view("m3_top", 0.5, -8.1, 180, 62, 1.5, 2.2);
        view("m4_back", 1.9, -11.3, 38, 26, 1.5, 1.2);
        server("to the break", (lv, p) -> {
            AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp);
            int song = 0, from = 0, best = 0;                              // самый длинный проигрыш из всех песен
            for (int k = 0; k < com.soundgarden.music.Songs.ALL.size(); k++) {
                int last = -1;
                for (var e : com.soundgarden.music.Songs.get(k).parts.get(com.soundgarden.music.Song.VOICE)) {
                    if (Hit.kind(e.hit()) == Hit.CUT) continue;
                    if (last >= 0 && e.ms() - last > best) { best = e.ms() - last; from = last; song = k; }
                    last = e.ms();
                }
            }
            LOG.info("SHOTS проигрыш {} мс с {} в песне {}", best, from, com.soundgarden.music.Songs.get(song).id);
            press(lv, p, AmpBlock.LAMP);
            songTo(a, song);
            press(lv, p, AmpBlock.LAMP);
            shift(a, from + 2600);
        });
        wait(1, () -> {});
        view("m5_break", -1.4, -2.0, 205, 2, 1.2, 1.2);
        for (int i = 2; i < 9; i++) { int n = i; wait(2.4, () -> shot("m5_break" + n)); }
        view("m6_guitar", -2.5, -3.6, 180, 6, 1.2, 1.0);
        for (int i = 2; i < 4; i++) { int n = i; wait(0.14, () -> shot("m6_guitar" + n)); }
        view("m7_crowd", -6.6, -3.2, -40, 10, 2);
        for (int i = 2; i < 5; i++) { int n = i; wait(0.14, () -> shot("m7_crowd" + n)); }
        view("m8_smoke", 2.8, -5.8, 150, 14, 2, 1.2);
        server("song off", (lv, p) -> press(lv, p, AmpBlock.LAMP));
        wait(1, () -> {});
        bigKit();
    }

    private void own() {
        java.nio.file.Path ogg = mc.gameDirectory.toPath().resolve("paranoid/music/yard.ogg");
        server("near the amp", (lv, p) -> {
            p.teleportTo(lv, amp.getX() + 2.5, amp.getY(), amp.getZ() + 3.5, 130, 20);
            if (lv.getBlockState(amp).getValue(AmpBlock.ON)) press(lv, p, AmpBlock.LAMP);
        });
        wait(1, () -> { mc.options.hideGui = false; before = guitar + bass + drums + voices; drop(ogg); });
        until("on the amp", () -> desk(amp).tune() != null, 15, () -> check("брошенная запись уже на усилителе: " + desk(amp).tune(), desk(amp).tune().title().equals("yard") && !desk(amp).tune().notes()));
        wait(0.6, () -> { shot("dropped"); mc.options.hideGui = true; });
        server("play it", (lv, p) -> press(lv, p, AmpBlock.LAMP));
        until("learned", () -> score() != null, 60, () -> {
            var g = com.soundgarden.music.Songs.get(0);
            var h = score();
            LOG.info("SHOTS bench: песня разучена через {} с, темп {}, {}, ударов {}", String.format("%.1f", (System.nanoTime() - stepAt) / 1e9), Math.round(60000 / h.beatMs(15000)), h.key.name(), h.drums.size());
            check("темп на слух верный", Math.abs(60000 / h.beatMs(15000) - g.bpm) < 4);
            check("тональность на слух: " + h.key.name(), h.key.root() == g.key.root() || h.key.root() == (g.key.root() + 3) % 12 && !h.key.minor());
        });
        view("own_ogg", 0.5, 0.2, 180, -4, 9);
        step("mime", () -> {
            DrumKit k = kit();
            long now = net.minecraft.Util.getMillis();
            int parts = 0;
            for (int d : new int[]{Hit.KICK, Hit.SNARE, Hit.HAT}) if (k != null && now - k.struck[d] < 4000) parts++;
            check("запись звучит из самой игры", soundsLike("disc") == 1);
            check("руки попадают в запись, видов ударов: " + parts, parts == 3);
            check("инструменты при этом молчат", guitar + bass + drums + voices == before);
        });
        hold(Soundgarden.INSTRUMENTS.get(0).get());
        step("own guitar", () -> { before = guitar; mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND); });
        wait(1, () -> { chords.clear(); press(0, 1); });
        for (int i = 0; i < 25; i++) wait(0.2, () -> chords.add(this.<Integer>still("com.soundgarden.client.Jam", "chord")));
        step("own song", () -> { shot("own_song_guitar"); press(0, 0); check("поверх своей песни слышно мою гитару: " + (guitar - before) + ", аккорды " + chords, guitar - before >= 10 && chords.size() >= 2); tap(GLFW.GLFW_KEY_ESCAPE); });
        // глубокий слух: настоящие ноты, строка поправок и своя партия под ЛКМ
        wait(0.5, () -> {});
        server("loop it", (lv, p) -> { AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp); set(a, "order", 2); invoke(a, "sync"); });
        server("back to the amp", (lv, p) -> p.teleportTo(lv, amp.getX() + 2.5, amp.getY(), amp.getZ() + 3.5, 130, 20));
        wait(0.5, () -> {});
        step("deep shelf", () -> { mc.options.hideGui = false; mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, knob(amp, Direction.SOUTH, AmpBlock.SONG)); });
        wait(1, () -> shot("ear_learning"));
        until("listened", () -> score() != null && score().deep, 240, () -> {
            var h = score();
            LOG.info("SHOTS bench: песня прослушана как следует через {} с после полки: гитара {}, бас {}, мелодия {}, удары {}", String.format("%.1f", (System.nanoTime() - stepAt) / 1e9), h.guitar.size(), h.bass.size(), h.melody.size(), h.drums.size());
            check("в записи услышаны ноты баса и гитары", h.bass.size() > 20 && h.guitar.size() > 20);
        });
        server("again from start", (lv, p) -> { AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp); set(a, "start", lv.getGameTime()); invoke(a, "sync"); });
        wait(2.5, () -> { beatWas = score().beatMs(8000); shot("ear_row"); check("список и строка слуха на экране", mc.screen != null && mc.screen.getClass().getSimpleName().equals("Shelf")); ear(2); });
        wait(0.4, () -> { check("кнопка ×2 удвоила доли: " + beatWas + " и " + score().beatMs(8000), Math.abs(score().beatMs(8000) * 2 - beatWas) < 3); ear(11); });
        wait(0.4, () -> { check("сброс вернул темп", Math.abs(score().beatMs(8000) - beatWas) < 1); first = score().first; ear(5); });
        wait(0.4, () -> { check("«раз» переехал на третий огонёк", score().first == (first + 2) % 4); ear(8); });
        wait(0.3, () -> shot("ear_fixed"));
        wait(0.4, () -> { ear(11); });
        wait(0.3, () -> { sung = score().sings; ear(10); });
        wait(0.4, () -> {
            boolean now = false;
            for (byte b : score().voice) now |= b > 0;
            check("кнопка «Вокал» работает: было " + sung + ", стало " + now, sung ? !now : score().sings == sung);
            shot("ear_vocal");
            ear(11);
        });
        wait(0.3, () -> { check("всё вернулось", score().first == first); if (mc.screen != null) mc.screen.onClose(); });
        for (int inst : new int[]{0, 5}) {
            hold(Soundgarden.INSTRUMENTS.get(inst).get());
            step("take", () -> { before = guitar + bass; mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND); });
            wait(0.8, () -> shot("own_hint" + inst));
            step("hold", () -> { before = guitar + bass; partFrom = time(); press(0, 1); });
            wait(6, () -> {
                press(0, 0);
                double to = time();
                var l = com.soundgarden.item.InstrumentItem.kind(mc.player.getMainHandItem()) == Hit.BASS ? score().bass : score().guitar;
                long want = l.stream().filter(e -> e.ms() > partFrom && e.ms() <= to).count();
                check("своя партия из песни: сыграно " + (guitar + bass - before) + ", в песне " + want, want > 4 && guitar + bass - before >= want * 0.8);
                tap(GLFW.GLFW_KEY_ESCAPE);
            });
            wait(0.3, () -> {});
        }
        server("no loop", (lv, p) -> { AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp); set(a, "order", 0); invoke(a, "sync"); });
        step("gui off", () -> mc.options.hideGui = true);
        // ноты .mid рок-группе
        step("midi", () -> {
            drop(waltz());
        });
        until("midi on the amp", () -> desk(amp).tune() != null && desk(amp).tune().notes(), 15, () -> check("ноты на усилителе: " + desk(amp).tune().title(), desk(amp).tune().title().equals("Мой вальс") && desk(amp).playing()));
        step("zero", () -> before = guitar + bass + pianos);
        wait(5, () -> { check("запись смолкла, рок-группа играет ноты: " + (guitar + bass + pianos - before), soundsLike("disc") == 0 && guitar + bass + pianos - before > 10); });
        server("back to songs", (lv, p) -> { press(lv, p, AmpBlock.LAMP); AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp); check("выключилась", !a.playing()); press(lv, p, AmpBlock.SONG); });
        wait(1, () -> {});
        server("flip", (lv, p) -> press(lv, p, AmpBlock.SONG));
        wait(1, () -> {});
        server("flip", (lv, p) -> press(lv, p, AmpBlock.SONG));
        wait(1, () -> check("после своей музыки ручка вернулась к песням: " + desk(amp).choice(), !desk(amp).isOwn()));
    }

    // ---------------------------------------------------------------- оркестр: свой зал в сорока блоках
    private static final int HALL = 40;
    private BlockPos podium;

    private Person musician(ServerLevel lv, double x, double z, float yaw, Item tool) {
        Person e = new Person(Soundgarden.PERSON.get(), lv);
        e.moveTo(o.getX() + 0.5 + HALL + x, o.getY(), o.getZ() + 0.5 + z, yaw, 0);
        e.arrive(Person.ORCHESTRA, yaw);
        lv.addFreshEntity(e);
        if (tool != null) e.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(tool));
        return e;
    }

    private static float to(double x, double z, double tx, double tz) { return (float) Math.toDegrees(Math.atan2(-(tx - x), tz - z)); }

    private void podium(ServerLevel lv, ServerPlayer p, int part) { ((com.soundgarden.block.PodiumBlockEntity) lv.getBlockEntity(podium)).use(part, 1, p); }

    private void rewind(ServerLevel lv, int ms) {
        var a = (com.soundgarden.block.DeskBlockEntity) lv.getBlockEntity(podium);
        set(a, "start", a.start() - ms / 50);
        invoke(a, "sync");
    }

    private void orchestra() {
        server("hall", (lv, p) -> {
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(lv, o.getX() + HALL + 0.5, o.getY() + 2, o.getZ() + 4, 180, 10);
        });
        wait(3, () -> {});
        server("orchestra", (lv, p) -> {
            for (int x = -12; x <= 12; x++) for (int z = -15; z <= 14; z++) lv.setBlock(o.offset(HALL + x, -1, z), (z < 1 ? Blocks.SPRUCE_PLANKS : Blocks.STONE_BRICKS).defaultBlockState(), 2);
            for (int x = -12; x <= 12; x++) for (int y = 0; y <= 6; y++) lv.setBlock(o.offset(HALL + x, y, -16), (x + 12) % 4 < 2 ? Blocks.RED_WOOL.defaultBlockState() : Blocks.RED_TERRACOTTA.defaultBlockState(), 2);
            podium = o.offset(HALL, 0, -2);
            place(lv, p, Orchestra.PODIUM_ITEM.get(), podium, 180);
            check("пульт стоит страницами к дирижёру", lv.getBlockState(podium).getBlock() instanceof com.soundgarden.block.PodiumBlock && lv.getBlockState(podium).getValue(AmpBlock.FACING) == Direction.SOUTH);
            place(lv, p, Orchestra.STAND_ITEMS.get(0).get(), o.offset(HALL - 9, 0, -3), -90);
            place(lv, p, Orchestra.STAND_ITEMS.get(2).get(), o.offset(HALL - 7, 0, -8), 180);
            place(lv, p, Orchestra.STAND_ITEMS.get(3).get(), o.offset(HALL - 3, 0, -12), 180);
            place(lv, p, Orchestra.STAND_ITEMS.get(4).get(), o.offset(HALL + 3, 0, -12), 180);
            place(lv, p, Orchestra.STAND_ITEMS.get(1).get(), o.offset(HALL + 9, 0, -6), 90);
            check("пять больших инструментов встали", lv.getEntitiesOfClass(com.soundgarden.entity.Stand.class, new AABB(podium).inflate(20)).size() == 5);
            double[][] at = {{-2.8, -4.4}, {2.8, -4.4}, {6.4, -5.6}, {-1.7, -6.6}, {0, -6.9}, {1.7, -6.6}, {3.4, -6.4}, {5.2, -7.8}, {-1.2, -8.8}, {-3.2, -8.6}, {1.0, -8.8}, {3.1, -8.8}};
            for (int i = 0; i < at.length; i++) musician(lv, at[i][0], at[i][1], to(at[i][0], at[i][1], 0, -1), Orchestra.ORCHESTRA.get(i).get());
            for (double[] v : new double[][]{{-4.5, -3.8}, {-3.7, -5.9}, {-5.4, -5.3}}) musician(lv, v[0], v[1], to(v[0], v[1], 0, -1), Orchestra.ORCHESTRA.get(0).get());
            musician(lv, 4.5, -4.0, to(4.5, -4.0, 0, -1), Orchestra.ORCHESTRA.get(1).get());
            musician(lv, -9, -1, 0, null);
            musician(lv, -7, -5.6, 0, null);
            musician(lv, -3, -14.2, 0, null);
            musician(lv, 3, -14.2, 0, null);
            musician(lv, 9, -3.6, 0, null);
            Person lady = musician(lv, -2.3, -1.2, -12, null), sir = musician(lv, 2.3, -1.2, 12, null);
            for (Person q : new Person[]{lady, sir}) {
                for (int i = 0; i < 20 && (q.look() >= 30 || q.lady() != (q == lady)); i++) q.arrive(Person.ORCHESTRA, q.getYRot());
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Orchestra.ROSE.get()));
                p.interactOn(q, InteractionHand.MAIN_HAND);
                check("с розой вышли на сцену: " + q.lookName(), q.playing() == Hit.OPERA && q.lookName().startsWith("star"));
            }
            p.getInventory().clearContent();
            musician(lv, 1.5, 0.2, 180, Orchestra.BATON.get());
            for (int i = 0; i < 12; i++) {
                Person f = new Person(Soundgarden.PERSON.get(), lv);
                f.moveTo(o.getX() + HALL - 6 + i * 1.1, o.getY(), o.getZ() + 7 + i % 3, 180, 0);
                f.arrive(Person.FAN, 180);
                lv.addFreshEntity(f);
            }
        });
        step("hud", () -> mc.options.hideGui = true);
        wait(7, () -> {});
        server("seated", (lv, p) -> {
            var l = lv.getEntitiesOfClass(com.soundgarden.entity.Stand.class, new AABB(podium).inflate(20));
            check("к роялю, арфе, литаврам и ударным подошли сами: " + l.stream().filter(s -> s.getFirstPassenger() instanceof Person).count(), l.stream().allMatch(s -> s.getFirstPassenger() instanceof Person));
            check("дирижёр у пульта", lv.getEntitiesOfClass(Person.class, new AABB(podium).inflate(1.7), q -> q.playing() == Hit.BATON).size() == 1);
        });
        server("start", (lv, p) -> { orch = 0; family.clear(); podium(lv, p, com.soundgarden.block.PodiumBlock.PLAY); check("пульт играет", lv.getBlockState(podium).getValue(AmpBlock.ON)); });
        server("lights", (lv, p) -> {
            lv.setDayTime(13500);
            for (int x = -9; x <= 9; x += 6) {
                place(lv, p, Soundgarden.STAGE_ITEMS.get(1).get(), o.offset(HALL + x, 0, 3), 0);
            }
            p.getInventory().clearContent();
        });
        view("o00_evening", HALL + 0.5, 6.5, 180, 20, 6, 4.6);
        view("o01_evening", HALL - 7.5, 2.5, 215, 24, 2, 3.6);
        server("day", (lv, p) -> {
            lv.setDayTime(5500);
            for (int x = -9; x <= 9; x += 6) lv.setBlock(o.offset(HALL + x, 0, 3), Blocks.AIR.defaultBlockState(), 3);
        });
        view("o0_hall", HALL + 0.5, 6.5, 180, 14, 5, 2.6);
        server("loud", (lv, p) -> rewind(lv, 60000));
        view("o1_orchestra", HALL + 0.5, 1.8, 180, 24, 4, 3.4);
        step("families", () -> check("играют: " + family, family.size() >= 8));
        view("o2_strings", HALL - 1.0, -2.2, 130, 14, 2, 0.6);
        view("o3_cellos", HALL + 1.2, -2.6, 232, 14, 2, 0.5);
        view("o4_winds", HALL + 0.4, -4.3, 180, 8, 2, 0.4);
        view("o5_brass", HALL + 0.2, -6.9, 180, 2, 2, 0.5);
        view("o6_timpani", HALL - 0.6, -9.6, 145, 20, 2, 1.0);
        view("o7_percussion", HALL + 0.6, -9.6, 215, 18, 2, 1.0);
        view("o8_conductor", HALL + 0.5, -4.6, 0, 4, 2, 0.2);
        view("o9_harp", HALL - 4.4, -5.8, 118, 10, 2, 0.8);
        view("o10_grand", HALL - 5.6, -0.4, 118, 20, 2, 1.4);
        view("o11_upright", HALL + 6.2, -4.0, 245, 14, 2, 0.8);
        view("o12_back", HALL + 0.5, -13.4, 0, 20, 2, 3.0);
        view("o13_crowd", HALL + 0.5, -0.4, 0, 12, 2, 1.0);
        view("o14_podium", HALL + 0.5, -0.3, 180, 36, 2, 0.1);
        server("aria", (lv, p) -> {
            var a = (com.soundgarden.block.PodiumBlockEntity) lv.getBlockEntity(podium);
            for (int i = 0; i < 30 && !a.choiceId().equals("brindisi"); i++) podium(lv, p, com.soundgarden.block.PodiumBlock.NEXT);
            check("страницы листаются: " + a.choiceId(), a.choiceId().equals("brindisi") && a.playing());
            rewind(lv, 24000);
            family.clear();
        });
        view("o15_opera", HALL + 0.5, 1.6, 180, 2, 5, 0.2);
        view("o16_soprano", HALL - 1.6, 1.0, 168, 0, 3, 0.1);
        view("o17_tenor", HALL + 2.6, 1.0, 184, 0, 3, 0.1);
        step("sings", () -> check("певцы поют: " + family, family.getOrDefault("opera", 0) > 3));
        // играем сами, вместе с оркестром
        server("king again", (lv, p) -> {
            var a = (com.soundgarden.block.PodiumBlockEntity) lv.getBlockEntity(podium);
            for (int i = 0; i < 30 && !a.choiceId().equals("king"); i++) podium(lv, p, com.soundgarden.block.PodiumBlock.BACK);
            check("листается и назад: " + a.choiceId(), a.choiceId().equals("king"));
            rewind(lv, 40000);
        });
        for (int i = 0; i < 12; i++) mine(Orchestra.ORCHESTRA.get(i).get(), Hit.VIOLIN + i, i == 0);
        mine(Orchestra.ROSE.get(), Hit.OPERA, false);
        server("still on", (lv, p) -> { if (!lv.getBlockState(podium).getValue(AmpBlock.ON)) podium(lv, p, com.soundgarden.block.PodiumBlock.PLAY); p.getInventory().clearContent(); });
        wait(4, () -> {});
        server("stop", (lv, p) -> podium(lv, p, com.soundgarden.block.PodiumBlock.PLAY));
        wait(2.5, () -> { check("оркестр смолк", soundsLike("orch.") == 0); });
        server("bravo", (lv, p) -> check("хлопают", lv.getEntitiesOfClass(Person.class, new AABB(podium).inflate(20), f -> f.mood() == Person.APPLAUD).size() >= 6));
        view("o18_applause", HALL + 0.5, -0.4, 0, 12, 1, 1.0);
        until("bravo", () -> mc.level.getEntitiesOfClass(Person.class, new AABB(podium).inflate(20), f -> f.mood() == Person.BRAVO).size() >= 6, 25, () -> LOG.info("SHOTS ok: кричат «браво»"));
        wait(0.8, () -> shot("o19_bravo"));
        // дирижёр — я
        hold(Orchestra.BATON.get());
        server("to the podium", (lv, p) -> p.teleportTo(lv, o.getX() + HALL + 1.6, o.getY(), o.getZ() + 0.4, 168, 12));
        wait(1, () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        wait(0.6, () -> { mc.options.hideGui = false; click(0); });
        wait(4, () -> { check("по взмаху заиграли", desk(podium).playing()); shot("me_baton"); click(0); });
        wait(1.5, () -> { check("по взмаху смолкли", !desk(podium).playing()); tap(GLFW.GLFW_KEY_ESCAPE); });
        // сам за рояль, арфу, литавры
        for (int i = 0; i < 5; i++) sit(i);
        // свои ноты на пульт
        server("close to the podium", (lv, p) -> p.teleportTo(lv, o.getX() + HALL + 0.5, o.getY(), o.getZ() + 2.5, 180, 20));
        wait(1, () -> drop(waltz()));
        until("own notes", () -> desk(podium).tune() != null, 15, () -> check("свои ноты на пульте: " + desk(podium).title().getString(), desk(podium).tune().notes()));
        server("play own", (lv, p) -> { orch = pianos = 0; podium(lv, p, com.soundgarden.block.PodiumBlock.PLAY); });
        wait(5, () -> { check("оркестр играет мои ноты: " + orch + " и рояль " + pianos, orch + pianos > 20); shot("own_midi"); });
        server("stop", (lv, p) -> podium(lv, p, com.soundgarden.block.PodiumBlock.PLAY));
        step("hud", () -> mc.options.hideGui = true);
    }

    /** Взять инструмент и сыграть свою партию, а потом гамму. */
    private void mine(Item it, int kind, boolean all) {
        String n = Hit.KIND_NAMES[kind];
        hold(it);
        server(n, (lv, p) -> p.teleportTo(lv, o.getX() + HALL + 1.4, o.getY(), o.getZ() + 0.8, 170, 6));
        wait(0.4, () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        wait(0.8, () -> { mc.options.hideGui = false; before = mineHits(); press(0, 1); });
        wait(2.6, () -> shot("me_" + n));
        step("part", () -> { press(0, 0); check(n + ": своя партия, касаний " + (mineHits() - before), mineHits() - before >= 1); });
        wait(0.4, () -> { before = orch; try { var f = find(Class.forName("com.soundgarden.client.Jam"), "lineEnd"); f.setAccessible(true); f.set(null, 0L); } catch (ReflectiveOperationException e) { LOG.warn("SHOTS {}", e.toString()); } key(GLFW.GLFW_KEY_3, 1); });
        wait(0.3, () -> { check(n + ": нота под цифрой", mineHeld() > 0); if (all) shot("me_notes"); key(GLFW.GLFW_KEY_3, 0); if (!all) tap(GLFW.GLFW_KEY_ESCAPE); });
        if (all) {
            wait(0.3, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
            wait(1, () -> { shot("me_violin_front"); mc.options.setCameraType(CameraType.FIRST_PERSON); tap(GLFW.GLFW_KEY_ESCAPE); });
        }
        wait(0.3, () -> { check(n + ": убран", Band.instrument(mc.player) < 0); mc.options.hideGui = true; });
    }

    /** Сколько раз игрок сам коснулся инструмента: счётчик записей его рук. */
    private int mineHits() {
        Object st = this.<java.util.Map<?, ?>>still("com.soundgarden.client.Band", "STATES").get(mc.player.getId());
        return st == null ? 0 : this.<Integer>field(st, "pickTake");
    }

    private int mineHeld() { return this.<java.util.Map<?, ?>>still("com.soundgarden.client.Jam", "held").size(); }

    private void sit(int kind) {
        String n = com.soundgarden.entity.Stand.NAMES[kind];
        server("sit " + n, (lv, p) -> {
            for (var s : lv.getEntitiesOfClass(com.soundgarden.entity.Stand.class, new AABB(podium).inflate(20), s -> s.kind() == kind)) {
                if (s.getFirstPassenger() instanceof Person q) q.discard();
                p.startRiding(s, true);
            }
        });
        until("sat", () -> mc.player.getVehicle() instanceof com.soundgarden.entity.Stand, 10, () -> { mc.player.setXRot(28); mc.options.hideGui = false; });
        wait(1, () -> { orch = pianos = 0; press(0, 1); });
        wait(2, () -> shot("me_" + n));
        step("sat", () -> { press(0, 0); check(n + " звучит: " + (orch + pianos), orch + pianos >= 3); });
        server("leave", (lv, p) -> p.stopRiding());
        wait(0.5, () -> { check(n + ": встал", Band.instrument(mc.player) < 0); mc.options.hideGui = true; });
    }

    private void orchestraBench() {
        server("orchestra bench", (lv, p) -> {
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(lv, o.getX() + HALL + 0.5, o.getY() + 3, o.getZ() + 9, 180, 14);
            podium(lv, p, com.soundgarden.block.PodiumBlock.PLAY);
        });
        wait(8, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(5, () -> report("оркестр из двадцати с лишним и зал"));
        versus("оркестр и зал");
        server("stop", (lv, p) -> podium(lv, p, com.soundgarden.block.PodiumBlock.PLAY));
    }

    private void script() {
        String role = System.getProperty("soundgarden.duet");
        if (role != null) {
            duet(role);
            return;
        }
        until("title", () -> mc.screen instanceof TitleScreen && mc.getOverlay() == null, 300, () -> mc.createWorldOpenFlows().createFreshLevel("shots", new LevelSettings("shots", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(7, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen));
        inWorld();
        stage();
        if (java.nio.file.Files.exists(java.nio.file.Path.of("../quick"))) {  // короткая проверка: только новое
            if (System.getenv("SOUNDGARDEN_SHADE") != null) shade();
            else {
                if (Orchestra.here) tricks();
                else alone();
            }
            step("done", () -> { LOG.info("SHOTS finished: {} shots", shots); mc.stop(); });
            return;
        }
        tricks();
        concert();
        knobs();
        playGuitar();
        playBass();
        moods();
        playMic();
        playDrums();
        leave();
        solo();
        bigKit();
        songs();
        lights();
        same();
        sets();
        faces();
        crew();
        rig22();
        shelf();
        speakers();
        jerk();
        pedals();
        piano();
        studio();
        own();
        singer();
        orchestra();
        orchestraBench();
        reload();
        items();
        bench();
        jerks();
        step("done", () -> { LOG.info("SHOTS finished: {} shots", shots); mc.stop(); });
    }

    // ---------------------------------------------------------------- сцена (лицом на юг, +z)
    private void stage() {
        server("stage", (lv, p) -> {
            var srv = lv.getServer();
            lv.setDayTime(5500);
            lv.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, srv);
            lv.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, srv);
            lv.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, srv);
            o = p.blockPosition();
            for (int x = -9; x <= 9; x++) for (int z = -12; z <= 14; z++) lv.setBlock(o.offset(x, -1, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            for (int x = -6; x <= 6; x++) for (int z = -11; z <= -4; z++) lv.setBlock(o.offset(x, 0, z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
            for (int x = -6; x <= 6; x++) for (int y = 1; y <= 6; y++) lv.setBlock(o.offset(x, y, -12), (x + 6) % 4 < 2 ? Blocks.RED_WOOL.defaultBlockState() : Blocks.RED_TERRACOTTA.defaultBlockState(), 2);
            amp = o.offset(-3, 1, -9);
            place(lv, p, Soundgarden.AMP_CREAM_ITEM.get(), amp, 180);
            place(lv, p, Soundgarden.AMP_GRAPHITE_ITEM.get(), o.offset(3, 1, -10), 180);
            place(lv, p, Soundgarden.RACK_ITEM.get(), o.offset(-5, 1, -8), 180);
            place(lv, p, Soundgarden.RACK_ITEM.get(), o.offset(5, 1, -8), 180);
            check("усилитель стоит лицом в зал", lv.getBlockState(amp).getBlock() instanceof AmpBlock && lv.getBlockState(amp).getValue(AmpBlock.FACING) == Direction.SOUTH);
            use(lv, p, Soundgarden.INSTRUMENTS.get(1).get(), o.offset(-5, 1, -8));
            use(lv, p, Soundgarden.INSTRUMENTS.get(6).get(), o.offset(5, 1, -8));
            check("гитара встала на стойку", lv.getBlockEntity(o.offset(-5, 1, -8)) instanceof RackBlockEntity r && r.get().is(Soundgarden.INSTRUMENTS.get(1).get()));
            place(lv, p, Soundgarden.KITS.get(0).get(), o.offset(0, 1, -8), 180);
            check("установка стоит", kits(lv).size() == 1 && Math.abs(net.minecraft.util.Mth.wrapDegrees(kits(lv).getFirst().getYRot())) < 1);
            person(lv, p, true, -2.5, 1, -5.5, Soundgarden.INSTRUMENTS.get(0).get());
            person(lv, p, true, 2.6, 1, -5.3, Soundgarden.INSTRUMENTS.get(5).get());
            person(lv, p, true, 4.2, 1, -6.6, Soundgarden.INSTRUMENTS.get(3).get());
            person(lv, p, true, 0.1, 1, -4.6, Soundgarden.MICROPHONE.get());
            person(lv, p, true, 1.8, 1, -9.5, Soundgarden.DRUMSTICKS.get());
            for (int i = 0; i < 12; i++) person(lv, p, false, -7 + i * 1.2, 0, 8 + i % 3, null);
        });
        step("hud", () -> mc.options.hideGui = true);
        wait(5, () -> {});
        server("drummer sat", (lv, p) -> check("барабанщик сам сел за установку", kits(lv).getFirst().getFirstPassenger() instanceof Person));
        view("idle", 0.5, 4, 180, 2, 1);
        step("still silent", () -> { check("без песни тихо", guitar + bass + drums == 0); before = 0; });
    }

    private void concert() {
        server("lamp", (lv, p) -> {
            press(lv, p, AmpBlock.LAMP);
            check("лампа горит", lv.getBlockState(amp).getValue(AmpBlock.ON));
        });
        view("c0_start", 0.5, 4.5, 180, 0, 6);
        view("c1_band", 0.5, 0.2, 180, -4, 5);
        view("c2_guitar", -3.6, -3.4, 205, 2, 1.5);
        view("c3_bass", 3.4, -3.2, 160, 4, 1.5);
        view("c4_drums", 2.6, -6.2, 122, 18, 1.5);
        view("c5_drums_back", -2.4, -10.4, -52, 22, 1.5);
        step("sounds", () -> check("играют гитара " + guitar + ", бас " + bass + ", барабаны " + drums, guitar > 20 && bass > 20 && drums > 60));
        server("to the sung part", (lv, p) -> { AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp); var v = a.song().parts.get(com.soundgarden.music.Song.VOICE); shift(a, Math.max(0, v.get(v.size() / 3).ms() - (int) (lv.getGameTime() - a.start()) * 50 - 2500)); });
        step("listen", () -> voices = 0);
        view("singer1", 0.9, -2.6, 172, 2, 3.4, 1.0);
        view("singer2", -1.3, -3.1, 222, 4, 1.1, 1.0);
        view("singer3", 1.9, -3.9, 118, 4, 1.4, 1.0);
        step("sings", () -> check("вокалист поёт, нот: " + voices, voices >= 3));
        server("crowd", (lv, p) -> {
            int near = 0, watch = 0;
            for (Person f : fans(lv)) {
                if (f.mood() == Person.WATCH) watch++;
                if (f.distanceToSqr(Vec3.atBottomCenterOf(o.offset(0, 0, -6))) < 11 * 11) near++;
            }
            check("зрители смотрят: " + watch + ", подошли: " + near, watch == 12 && near >= 10);
        });
        view("c6_crowd", 0.5, -5, 0, 14, 3);
        view("c7_crowd2", -6.6, -3.2, -40, 10, 3);
        view("c6b_stage", 0.5, -8.9, 0, 12, 1.5, 1.6);
        view("c6c_top", -7.5, 1.5, -128, 18, 1.5, 4.5);
        view("c6d_drummer", -1.9, -9.6, -62, 14, 1.5, 1.3);
        view("c8_behind", 0.5, 7.5, 180, -4, 3);
        server("stop", (lv, p) -> press(lv, p, AmpBlock.LAMP));
        wait(1.6, () -> before = guitar + bass + drums);
        view("c9_applause", 0.5, -5, 0, 14, 1.2);
        server("clap", (lv, p) -> check("после песни хлопают", fans(lv).stream().filter(f -> f.mood() == Person.APPLAUD).count() >= 8));
        step("silent", () -> check("после выключения тихо", guitar + bass + drums == before));
    }

    private void knobs() {
        server("knobs", (lv, p) -> {
            AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp);
            int c = a.choice(), t = a.tone();
            press(lv, p, AmpBlock.SONG);
            press(lv, p, AmpBlock.TONE);
            check("ручка песни крутится", a.choice() == c + 1 && a.tone() == (t + 1) % com.soundgarden.music.Tone.ALL.length);
            while (a.tone() != t) press(lv, p, AmpBlock.TONE);
            String k = a.key().name();
            press(lv, p, AmpBlock.KEY);
            check("ручка тональности: " + k + " -> " + a.key().name(), !k.equals(a.key().name()));
            float v = a.volume();
            press(lv, p, AmpBlock.VOLUME);
            check("громкость: " + v + " -> " + a.volume(), a.volume() > v);
            for (Direction d : Direction.Plane.HORIZONTAL) for (int i = 0; i < 5; i++) if (AmpBlock.part(lv.getBlockState(amp).setValue(AmpBlock.FACING, d), amp, knob(amp, d, i)) != i) check("ручка " + i + " при повороте " + d, false);
            songTo(a, 5);
        });
        step("hud on", () -> mc.options.hideGui = false);
        view("amp_close", -2.64, -6.6, 180, 17, 1);
    }

    // ---------------------------------------------------------------- сам играю
    private void hold(Item i) {
        server("hold", (lv, p) -> {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.getInventory().clearContent();
            p.getInventory().selected = 0;
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(i));
        });
        wait(0.6, () -> mc.player.getInventory().selected = 0);
    }

    private void playGuitar() {
        hold(Soundgarden.INSTRUMENTS.get(0).get());
        view("hand", -0.5, -1.2, 180, 0, 0.6);
        step("third", () -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        wait(0.5, () -> shot("hand_third"));
        step("first", () -> { mc.options.setCameraType(CameraType.FIRST_PERSON); before = guitar; });
        step("use", () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        wait(0.5, () -> check("встал в стойку", Band.instrument(mc.player) == Hit.GUITAR));
        step("chord", () -> tap(GLFW.GLFW_KEY_3));
        wait(0.4, () -> { check("аккорд прозвучал, слот не сменился", guitar == before + 1 && mc.player.getInventory().selected == 0); shot("play_light"); });
        step("mouse", () -> { before = guitar; click(0); });
        wait(0.2, () -> click(1));
        wait(0.2, () -> { check("ЛКМ и ПКМ бьют по струнам", guitar == before + 2); check("блоки целы", mc.level.getBlockState(o.offset(0, -1, -2)).is(Blocks.STONE_BRICKS)); });
        step("solo", () -> { before = guitar; key(GLFW.GLFW_KEY_LEFT_SHIFT, 1); tap(GLFW.GLFW_KEY_5); });
        wait(0.2, () -> { check("соло звучит, не присел", guitar == before + 1 && !mc.player.isShiftKeyDown()); key(GLFW.GLFW_KEY_LEFT_SHIFT, 0); });
        step("hold", () -> { before = guitar; press(0, 1); });
        wait(2.05, () -> { check("зажал ЛКМ — ритм сам, ударов " + (guitar - before), guitar - before >= 8 && guitar - before <= 20); press(0, 0); before = guitar; });
        wait(0.5, () -> check("отпустил — новых ударов нет, а струны звенят: " + soundsLike("guitar."), guitar == before && soundsLike("guitar.") > 0));
        step("hold digit", () -> { before = guitar; key(GLFW.GLFW_KEY_4, 1); });
        wait(1.05, () -> { check("держу 4 — ритм на своём аккорде: " + (guitar - before), guitar - before >= 4); key(GLFW.GLFW_KEY_4, 0); before = guitar; invoke(mc.mouseHandler, "onScroll", mc.getWindow().getWindow(), 0.0, 1.0); });
        wait(0.4, () -> check("отпустил — ритм встал", guitar == before));
        // с группой: подсказка аккорда на грифе
        server("with band", (lv, p) -> press(lv, p, AmpBlock.LAMP));
        view("with_band", 0.5, -1.6, 180, 0, 7);
        step("strum", () -> { tap(GLFW.GLFW_KEY_1); });
        wait(0.05, () -> shot("with_band_strum"));
        step("follow", () -> { before = guitar; chords.clear(); press(0, 1); });
        for (int i = 0; i < 30; i++) wait(0.2, () -> chords.add(this.<Integer>still("com.soundgarden.client.Jam", "chord")));
        step("followed", () -> { press(0, 0); check("под песню аккорды сами: " + chords, chords.size() >= 2); });
        step("tab", () -> { before = guitar; tap(GLFW.GLFW_KEY_TAB); tap(GLFW.GLFW_KEY_TAB); tap(GLFW.GLFW_KEY_TAB); });
        wait(0.3, () -> { key(GLFW.GLFW_KEY_A, 1); key(GLFW.GLFW_KEY_E, 1); key(GLFW.GLFW_KEY_5, 1); });
        wait(0.3, () -> { check("настоящий режим: три струны, инвентарь не открылся, стою на месте", mc.screen == null && mc.player.getDeltaMovement().horizontalDistance() < 0.01 && guitar >= before + 3); shot("play_real"); });
        server("on stage", (lv, p) -> p.teleportTo(lv, o.getX() + 0.5, o.getY() + 1, o.getZ() - 4.6, 0, 8));
        step("release", () -> { key(GLFW.GLFW_KEY_A, 0); key(GLFW.GLFW_KEY_E, 0); key(GLFW.GLFW_KEY_5, 0); mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); });
        wait(0.3, () -> { tap(GLFW.GLFW_KEY_Z); });
        wait(0.2, () -> shot("play_third"));
        step("back", () -> { mc.options.setCameraType(CameraType.FIRST_PERSON); });
        server("stop band", (lv, p) -> press(lv, p, AmpBlock.LAMP));
        step("walk", () -> { tap(GLFW.GLFW_KEY_TAB); key(GLFW.GLFW_KEY_S, 1); before = (int) (mc.player.getZ() * 100); });
        wait(0.6, () -> { key(GLFW.GLFW_KEY_S, 0); check("в лёгком режиме можно ходить", Math.abs(mc.player.getZ() * 100 - before) > 60); });
        step("esc", () -> tap(GLFW.GLFW_KEY_ESCAPE));
        wait(0.5, () -> check("Esc убрал гитару, меню нет: " + mc.screen, mc.screen == null && Band.instrument(mc.player) < 0));
    }

    private void playBass() {
        hold(Soundgarden.INSTRUMENTS.get(5).get());
        step("third idle", () -> { mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); });
        wait(0.4, () -> { shot("idle_bass_third"); mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); });
        wait(0.4, () -> { shot("idle_bass_back"); mc.options.setCameraType(CameraType.FIRST_PERSON); });
        step("use bass", () -> { before = bass; mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND); });
        wait(0.4, () -> { tap(GLFW.GLFW_KEY_2); });
        wait(0.2, () -> { click(1); });
        wait(0.2, () -> { check("бас звучит", bass == before + 2); shot("play_bass"); });
        step("swap", () -> mc.player.getInventory().selected = 4);
        wait(0.6, () -> check("сменил предмет — стойка снята", Band.instrument(mc.player) < 0));
    }

    private int tempo;

    private void scroll(int d) { invoke(mc.mouseHandler, "onScroll", mc.getWindow().getWindow(), 0.0, (double) d); }

    /** Готовые соло по настроениям и все звуки баса; потом с песней, а в конце память освобождается и звук возвращается. */
    private void moods() {
        step("tempo", () -> tempo = still("com.soundgarden.client.Groove", "tempo"));
        for (int inst = Hit.GUITAR; inst <= Hit.BASS; inst++) {
            int i = inst;
            hold(Soundgarden.INSTRUMENTS.get(i == Hit.GUITAR ? 0 : 5).get());
            view("moods " + i, 0.5, -1.2, 180, 0, 0.6);
            step("use", () -> { mc.options.hideGui = false; mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND); });
            wait(0.5, () -> check("взял в руки " + i, Band.instrument(mc.player) == i));
            if (i == Hit.BASS) for (int b = 1; b < com.soundgarden.music.BassTone.IDS.length; b++) {
                String id = com.soundgarden.music.BassTone.IDS[b];
                step("bass " + id, () -> { tap(GLFW.GLFW_KEY_RIGHT_BRACKET); });
                wait(0.4, () -> { before = bass; press(0, 1); });
                wait(1.7, () -> { check("бас " + id + ": ударов " + (bass - before), bass - before >= 3 && soundsLike("bass." + id) > 0); if (id.equals("slap")) shot("bass_slap"); press(0, 0); });
                wait(0.3, () -> { before = bass; press(1, 1); });
                wait(1.2, () -> { check("плотнее на ПКМ: " + (bass - before), bass - before >= 3); press(1, 0); });
            }
            if (i == Hit.BASS) step("bass auto", () -> { tap(GLFW.GLFW_KEY_RIGHT_BRACKET); check("круг звуков замкнулся", this.<Integer>still("com.soundgarden.client.Jam", "bassTone") == 0); });
            wait(0.5, () -> tap(GLFW.GLFW_KEY_TAB));
            for (int m = 0; m < com.soundgarden.music.Licks.moods(i).length; m++) {
                com.soundgarden.music.Licks.Mood q = com.soundgarden.music.Licks.moods(i)[m];
                String like = i == Hit.BASS ? "bass." + com.soundgarden.music.BassTone.IDS[q.sound()] : "guitar." + (q.sound() > 0 ? com.soundgarden.music.Tone.of(q.sound() - 1).id : "");
                if (m > 0) step("next mood", () -> scroll(-1));
                wait(0.5, () -> { before = guitar + bass; press(0, 1); });
                wait(2.6, () -> { check("соло " + q.id() + ": нот " + (guitar + bass - before) + ", " + like, guitar + bass - before >= 4 && soundsLike(like) > 0); shot("mood_" + (i == Hit.BASS ? "bass_" : "") + q.id()); press(0, 0); });
                wait(0.3, () -> { before = guitar + bass; key(GLFW.GLFW_KEY_5, 1); });
                wait(1.2, () -> { check("своя фраза: " + (guitar + bass - before), guitar + bass - before >= 1); key(GLFW.GLFW_KEY_5, 0); });
            }
            step("own sound", () -> { tap(GLFW.GLFW_KEY_RIGHT_BRACKET); tap(GLFW.GLFW_KEY_GRAVE_ACCENT); });
            wait(0.5, () -> check("круг настроений замкнулся", this.<int[]>still("com.soundgarden.client.Jam", "MOOD")[i] == 0));
            // под песню: соло встаёт в её такт
            server("band on", (lv, p) -> { AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp); songTo(a, 3); if (!a.playing()) press(lv, p, AmpBlock.LAMP); });
            wait(6, () -> { before = guitar + bass; scroll(-1); press(0, 1); });
            wait(4, () -> { check("соло под песню: " + (guitar + bass - before), guitar + bass - before >= 6); shot("mood_song_" + i); press(0, 0); });
            server("band off", (lv, p) -> { AmpBlockEntity a = (AmpBlockEntity) lv.getBlockEntity(amp); if (a.playing()) press(lv, p, AmpBlock.LAMP); });
            wait(0.5, () -> { scroll(1); tap(GLFW.GLFW_KEY_ESCAPE); });
            wait(0.5, () -> check("убрал, темп вернулся: " + still("com.soundgarden.client.Groove", "tempo"), Band.instrument(mc.player) < 0 && mc.screen == null && this.<Integer>still("com.soundgarden.client.Groove", "tempo") == tempo));
        }
        wait(6, () -> {
            try {
                var t = Band.class.getDeclaredMethod("tidy", long.class);
                t.setAccessible(true);
                int had = mc.getSoundManager().soundEngine.soundBuffers.cache.size(), freed = (int) t.invoke(null, 0L);
                check("память освободилась: " + freed + " из " + had, freed > 100 && mc.getSoundManager().soundEngine.soundBuffers.cache.size() == had - freed);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        });
        wait(1, () -> { before = bass; click(0); });
        wait(0.4, () -> { check("после уборки звук на месте", bass == before + 1 && soundsLike("bass.") > 0); tap(GLFW.GLFW_KEY_ESCAPE); mc.options.hideGui = true; });
        wait(0.5, () -> {});
    }

    private final java.util.Set<Integer> chords = new java.util.TreeSet<>();

    @SuppressWarnings("unchecked")
    private <T> T still(String cls, String name) {
        try {
            var f = Class.forName(cls).getDeclaredField(name);
            f.setAccessible(true);
            return (T) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void press(int button, int down) { invoke(mc.mouseHandler, "onPress", mc.getWindow().getWindow(), button, down, 0); }

    /** Повернуть голову точно на барабан. */
    private void aimAt(int kind) {
        try {
            var m = Class.forName("com.soundgarden.client.PlayState").getDeclaredMethod("point", boolean.class, int.class);
            m.setAccessible(true);
            DrumKit k = kit();
            float[] q = (float[]) m.invoke(null, k.big(), kind);
            double t = Math.toRadians(180 - k.getYRot()), x = q[0] / 16, z = (q[2] + (k.big() ? 4.25 : 3)) / 16;
            mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, k.position().add(x * Math.cos(t) + z * Math.sin(t), q[1] / 16, z * Math.cos(t) - x * Math.sin(t)));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Микрофон в руках игрока. */
    private void playMic() {
        hold(Soundgarden.MICROPHONE.get());
        view("mic_hand", 0.5, -1.2, 180, 0, 0.6);
        server("mic place", (lv, p) -> p.teleportTo(lv, o.getX() - 6.5, o.getY(), o.getZ() + 0.5, 180, 4));
        wait(0.4, () -> {});
        step("use mic", () -> { voices = 0; mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND); });
        wait(0.5, () -> { check("взял микрофон", Band.instrument(mc.player) == Hit.VOICE); press(0, 1); });
        wait(0.6, () -> { shot("mic_sing"); check("держу ЛКМ — поёт: " + voices, voices == 1); });
        wait(2.2, () -> { check("вдох и снова: " + voices, voices == 2); mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); });
        wait(0.4, () -> { shot("mic_third"); press(0, 0); mc.options.setCameraType(CameraType.FIRST_PERSON); });
        wait(0.6, () -> { check("отпустил — допел и замолчал: " + soundsLike("voice."), soundsLike("voice.") == 0); click(1); });
        wait(0.2, () -> { check("ПКМ — эй: " + soundsLike("voice.hey"), soundsLike("voice.hey") == 1); tap(GLFW.GLFW_KEY_5); check("цифра — своя нота, слот прежний", voices == 4 && mc.player.getInventory().selected == 0); });
        wait(0.4, () -> tap(GLFW.GLFW_KEY_ESCAPE));
        wait(0.4, () -> check("Esc убрал микрофон", mc.screen == null && Band.instrument(mc.player) < 0));
    }

    private void playDrums() {
        server("free kit", (lv, p) -> {
            DrumKit k = kits(lv).getFirst();
            if (k.getFirstPassenger() instanceof Person m) m.standUp();
            check("музыкант встал и не застрял", k.getPassengers().isEmpty());
            p.getInventory().clearContent();
            p.teleportTo(lv, k.getX(), k.getY(), k.getZ() - 1.6, 0, 10);
            check("сел за барабаны", k.interact(p, InteractionHand.MAIN_HAND).consumesAction() && p.getVehicle() == k);
        });
        wait(7, () -> { before = drums; shot("drums_first"); });
        for (int[] a : new int[][]{{Hit.SNARE, 0}, {Hit.CRASH, 0}, {Hit.RIDE, 0}, {Hit.TOM1, 0}, {Hit.HAT, 0}, {Hit.TOM3, 0}}) {
            step("aim " + a[0], () -> aimAt(a[0]));
            wait(0.35, () -> { int got = this.<Integer>still("com.soundgarden.client.Jam", "aimed"); click(0); long at = kit().struck[a[0]]; check("смотрю на барабан " + a[0] + " — бью в него: " + got, got == a[0] && net.minecraft.Util.getMillis() - at < 100); });
        }
        step("hud", () -> mc.options.hideGui = false);
        wait(0.3, () -> { shot("drums_aim"); before = drums; press(0, 1); });
        wait(1.05, () -> { press(0, 0); check("держу ЛКМ — бьёт сам: " + (drums - before), drums - before >= 5); before = drums; });
        // круг: колесо, цифры, запись
        wait(0.3, () -> { check("отпустил — встал", drums == before); invoke(mc.mouseHandler, "onScroll", mc.getWindow().getWindow(), 0.0, -1.0); });
        wait(2.1, () -> { check("колесо — бочка по кругу: " + (drums - before) + " " + still("com.soundgarden.client.Loop", "on"), drums - before >= 3 && drums - before <= 5 && this.<Boolean>still("com.soundgarden.client.Loop", "on")); before = drums; tap(GLFW.GLFW_KEY_3); tap(GLFW.GLFW_KEY_3); });
        wait(0.4, () -> shot("drums_loop"));
        wait(1.7, () -> { check("цифра добавила удары: " + (drums - before), drums - before >= 5); for (int i = 0; i < 4; i++) invoke(mc.mouseHandler, "onScroll", mc.getWindow().getWindow(), 0.0, -1.0); before = drums; });
        wait(2.1, () -> { shot("drums_beat"); check("готовый бит: " + (drums - before), drums - before >= 10); tap(GLFW.GLFW_KEY_BACKSPACE); before = drums; });
        wait(0.6, () -> { check("Backspace — тишина", drums == before); tap(GLFW.GLFW_KEY_ENTER); });
        wait(2.12, () -> { check("счёт палочками: " + (drums - before), drums - before == 4); before = drums; });
        for (int i = 0; i < 8; i++) { int n = i; wait(i == 0 ? 0 : 0.5, () -> tap(n % 2 == 0 ? GLFW.GLFW_KEY_SPACE : GLFW.GLFW_KEY_F)); if (i == 3) wait(0.02, () -> shot("drums_rec")); }
        wait(1.2, () -> { before = drums; });
        wait(4, () -> { check("записанное крутится само: " + (drums - before), drums - before >= 7 && drums - before <= 9); tap(GLFW.GLFW_KEY_BACKSPACE); mc.options.hideGui = true; mc.player.setXRot(12); });
        wait(0.4, () -> before = drums);
        step("hits", () -> { key(GLFW.GLFW_KEY_SPACE, 1); key(GLFW.GLFW_KEY_SPACE, 0); click(0); click(1); tap(GLFW.GLFW_KEY_A); tap(GLFW.GLFW_KEY_J); });
        wait(0.05, () -> shot("drums_hit"));
        wait(0.3, () -> { check("пять ударов: " + (drums - before), drums - before == 5); mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); mc.player.setXRot(20); });
        wait(0.3, () -> tap(GLFW.GLFW_KEY_K));
        wait(0.03, () -> shot("drums_third"));
        step("stand", () -> { mc.options.setCameraType(CameraType.FIRST_PERSON); key(GLFW.GLFW_KEY_LEFT_SHIFT, 1); });
        wait(0.5, () -> { key(GLFW.GLFW_KEY_LEFT_SHIFT, 0); check("Shift — встал", mc.player.getVehicle() == null); });
        wait(12, () -> {});
        server("back to drums", (lv, p) -> check("барабанщик вернулся за установку", kits(lv).getFirst().getFirstPassenger() instanceof Person));
    }

    private void leave() {
        server("leave", (lv, p) -> {
            Person f = fans(lv).getFirst();
            int n = fans(lv).size(), look = f.look();
            p.getInventory().clearContent();
            f.interact(p, InteractionHand.MAIN_HAND);
            check("пустой рукой меняется вид", f.look() != look);
            f.hurt(lv.damageSources().playerAttack(p), 5);
            check("просто удар не вредит", f.isAlive() && f.getHealth() == f.getMaxHealth());
            p.setShiftKeyDown(true);
            f.hurt(lv.damageSources().playerAttack(p), 5);
            p.setShiftKeyDown(false);
            check("присев и ударив — попрощались", fans(lv).size() == n - 1);
            ItemStack g = new ItemStack(Soundgarden.INSTRUMENTS.get(4).get());
            p.setItemInHand(InteractionHand.MAIN_HAND, g);
            Person m = lv.getEntitiesOfClass(Person.class, new AABB(o).inflate(30), q -> q.playing() == Hit.GUITAR).getFirst();
            m.interact(p, InteractionHand.MAIN_HAND);
            check("музыканту сменили гитару", m.getMainHandItem().is(Soundgarden.INSTRUMENTS.get(4).get()));
            p.getInventory().clearContent();
        });
    }

    private void reload() {
        server("play on", (lv, p) -> press(lv, p, AmpBlock.LAMP));
        wait(3, () -> {});
        step("quit", () -> { mc.level.disconnect(); mc.disconnect(new TitleScreen()); });
        until("title again", () -> mc.screen instanceof TitleScreen && mc.getSingleplayerServer() == null, 90, () -> {});
        wait(4, () -> { before = drums; mc.createWorldOpenFlows().openWorld("shots", () -> {}); });
        inWorld();
        wait(6, () -> {});
        server("after reload", (lv, p) -> {
            check("после перезахода все на месте: " + fans(lv).size(), fans(lv).size() >= 11);
            check("барабанщик сидит", kits(lv).size() == 1 && kits(lv).getFirst().big() && kits(lv).getFirst().getFirstPassenger() instanceof Person);
            check("на стойке гитара", lv.getBlockEntity(o.offset(-5, 1, -8)) instanceof RackBlockEntity r && !r.get().isEmpty());
        });
        step("still plays", () -> check("песня продолжилась", drums > before));
        step("no hud", () -> mc.options.hideGui = true);
        view("after_reload", 0.5, 2.5, 180, -2, 3);
        server("night", (lv, p) -> { lv.setDayTime(18000); for (int x = -5; x <= 5; x += 5) lv.setBlock(o.offset(x, 6, -5), Blocks.SEA_LANTERN.defaultBlockState(), 2); });
        view("night", 0.5, 4.5, 180, -4, 3);
        server("off", (lv, p) -> { press(lv, p, AmpBlock.LAMP); lv.setDayTime(5500); });
    }

    private void items() {
        step("tab", () -> {
            mc.options.hideGui = false;
            mc.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), true));
            for (var t : BuiltInRegistries.CREATIVE_MODE_TAB) if (t.getDisplayName().getString().equals(Component.translatable("itemGroup.soundgarden").getString())) invoke(mc.screen, "selectTab", t);
        });
        wait(1, () -> shot("tab"));
        step("scroll", () -> invoke(((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) mc.screen).getMenu(), "scrollTo", 0.5F));
        wait(0.6, () -> shot("tab2"));
        step("orchestra tab", () -> {
            for (var t : BuiltInRegistries.CREATIVE_MODE_TAB) if (t.getDisplayName().getString().equals(Component.translatable("itemGroup.soundgarden_philharmonic").getString())) {
                check("у оркестра своя вкладка: " + t.getDisplayItems().size(), t.getDisplayItems().size() == 21);
                invoke(mc.screen, "selectTab", t);
            }
        });
        wait(1, () -> shot("tab_orchestra"));
        step("close", () -> { mc.setScreen(null); mc.options.hideGui = true; });
        server("kinds", (lv, p) -> {
            p.getAbilities().flying = false;
            int n = 0;
            for (Item i : List.of(Soundgarden.KITS.get(1).get(), Soundgarden.KITS.get(5).get())) place(lv, p, i, o.offset(-3 + 6 * n++, 0, 31), 0);
            n = 0;
            for (var i : Soundgarden.INSTRUMENTS) {
                lv.setBlock(o.offset(-3 + n, 0, 26), Soundgarden.RACK.get().defaultBlockState().setValue(com.soundgarden.block.RackBlock.FACING, Direction.NORTH), 2);
                use(lv, p, i.get(), o.offset(-3 + n++, 0, 26));
            }
            place(lv, p, Soundgarden.AMP_GRAPHITE_ITEM.get(), o.offset(5, 0, 26), 0);
            place(lv, p, Soundgarden.AMP_CREAM_ITEM.get(), o.offset(-5, 0, 26), 0);
        });
        view("kinds", 0.5, 22, 0, 12, 1.5);
    }

    /** Мод без аддона: ни одного оркестрового предмета, а рокеры и зрители на месте; приглашённый в оркестр гость не роняет игру. */
    private void alone() {
        server("alone", (lv, p) -> {
            for (String n : new String[]{"violin", "podium", "grand_piano", "orchestra_pass"}) check("без аддона нет soundgarden:" + n, !BuiltInRegistries.ITEM.containsKey(Soundgarden.id(n)));
            Person g = new Person(Soundgarden.PERSON.get(), lv);
            g.moveTo(o.getX() + 3, o.getY(), o.getZ() + 3, 180, 0);
            g.arrive(Person.ORCHESTRA, 180);
            lv.addFreshEntity(g);
        });
        wait(2, () -> shot("alone"));
        server("gone", (lv, p) -> {
            for (Person g : lv.getEntitiesOfClass(Person.class, new AABB(o).inflate(20))) if (g.formal()) g.hurt(lv.damageSources().playerAttack(p), 1);
        });
        step("tab", () -> {
            mc.options.hideGui = false;
            mc.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), true));
            int n = 0;
            for (var t : BuiltInRegistries.CREATIVE_MODE_TAB) if (BuiltInRegistries.CREATIVE_MODE_TAB.getKey(t).getNamespace().equals("soundgarden")) { invoke(mc.screen, "selectTab", t); n++; }
            check("вкладка одна: " + n, n == 1);
        });
        wait(1, () -> shot("alone_tab"));
        step("close", () -> { mc.setScreen(null); mc.options.hideGui = true; });
    }

    /** Сколько стоят десятки людей и полный концерт. */
    private void bench() {
        server("far", (lv, p) -> p.teleportTo(lv, o.getX() + 0.5, o.getY() + 4, o.getZ() + 6, 0, -20));
        wait(3, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(4, () -> report("пусто"));
        server("more", (lv, p) -> {
            for (int i = 0; i < 20; i++) person(lv, p, false, -8 + i * 0.8, 0, 4 + i % 4 * 1.3, null);
            press(lv, p, AmpBlock.LAMP);
            p.teleportTo(lv, o.getX() + 0.5, o.getY() + 3, o.getZ() + 9, 180, 14);
        });
        wait(8, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(5, () -> { report("группа и 31 зритель"); shot("bench"); });
        versus("группа и 31 зритель");
        server("no gear", (lv, p) -> {
            for (BlockPos q : BlockPos.betweenClosed(o.offset(-8, 0, -12), o.offset(8, 7, -3))) if (lv.getBlockState(q).getBlock() instanceof com.soundgarden.block.GearBlock) lv.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
        });
        wait(9, () -> { cpuSum = 0; frames = 0; measure = true; });
        wait(5, () -> report("то же без света и дыма"));
        server("server time", (lv, p) -> LOG.info("SHOTS bench: такт сервера {} мс", String.format("%.2f", lv.getServer().getAverageTickTimeNanos() / 1e6)));
    }

    /** Старая и новая отрисовка деталей вперемежку, в одной сцене: машина та же, сравнение честное. */
    private void versus(String what) {
        long[] sum = new long[2];
        int[] n = new int[2];
        for (int i = 0; i < 12; i++) {
            int k = i % 2;
            step("way", () -> reach(k == 0 ? 1e6F : 16));
            wait(0.3, () -> { cpuSum = 0; frames = 0; measure = true; });
            wait(1.5, () -> { measure = false; sum[k] += cpuSum; n[k] += frames; });
        }
        step("compare", () -> { reach(16); LOG.info("SHOTS bench {}: без дальних копий {} мс на кадр, с ними {} мс", what, String.format("%.2f", sum[0] / 1e6 / Math.max(1, n[0])), String.format("%.2f", sum[1] / 1e6 / Math.max(1, n[1]))); });
    }

    private void reach(float r) {
        try {
            var f = Class.forName("com.soundgarden.client.Baked").getDeclaredField("reach");
            f.setAccessible(true);
            f.setFloat(null, r);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Новые лица: парад шестнадцати и четверо с инструментами; номер вида хранится в мире, клик перебирает свою компанию по кругу. */
    private void faces() {
        server("faces", (lv, p) -> {
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            for (int x = -9; x <= 9; x++) for (int z = -5; z <= 6; z++) lv.setBlock(o.offset(x, -1, 64 + z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
            for (int i = 0; i < 20; i++) {
                int look = i < 16 ? 34 + i : new int[]{34, 37, 41, 36}[i - 16];
                Person e = new Person(Soundgarden.PERSON.get(), lv);
                e.moveTo(o.getX() + 0.5 + (i < 16 ? -5.6 + i % 8 * 1.6 : -2.7 + (i - 16) * 1.8), o.getY(), o.getZ() + (i < 8 ? 64 : i < 16 ? 66.2 : 68.4), 180, 0);
                e.arrive(look < 44 ? Person.ROCK : Person.FAN, 180);
                var t = new net.minecraft.nbt.CompoundTag();
                e.saveWithoutId(t);
                t.putInt("look", look);
                e.load(t);
                lv.addFreshEntity(e);
                if (i >= 16) e.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(new Item[]{Soundgarden.INSTRUMENTS.get(0).get(), Soundgarden.INSTRUMENTS.get(6).get(), Soundgarden.MICROPHONE.get(), Soundgarden.SYNTHS.get(0).get()}[i - 16]));
                String want = look < 44 ? "punk" + (look - 34) : "mosh" + (look - 44);
                check("лицо " + look + ": " + e.lookName(), e.lookName().equals(want) && !e.formal() && e.lady() == (look % 2 == 0));
            }
            Person q = new Person(Soundgarden.PERSON.get(), lv);
            for (int who = 0; who < 2; who++) {
                q.arrive(who, 0);
                java.util.Set<String> seen = new java.util.TreeSet<>();
                for (int i = 0; i < 40; i++) { seen.add(q.lookName()); p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); q.interact(p, InteractionHand.MAIN_HAND); }
                check("клик перебирает всех своих: " + seen.size(), seen.size() == 18 && seen.stream().noneMatch(n -> n.startsWith("orch") || n.startsWith("star")));
            }
        });
        step("no hud", () -> mc.options.hideGui = true);
        view("f_left", -2.6, 60.4, 0, 6, 2, 0.5);
        view("f_right", 3.8, 60.4, 0, 6, 1, 0.5);
        view("f_back_row", -2.6, 62.0, 0, 22, 1, 1.6);
        view("f_back_row2", 3.8, 62.0, 0, 22, 1, 1.6);
        view("f_band", 0.5, 66.0, 0, 8, 1, 0.5);
        view("f_backs", 0.5, 71.8, 180, 14, 1, 1.2);
        server("faces off", (lv, p) -> lv.getEntitiesOfClass(Person.class, new AABB(o.offset(0, 0, 65)).inflate(11)).forEach(net.minecraft.world.entity.Entity::discard));
    }

    /** Остальные лица: рокеры, зрители, оркестр и певцы — спереди, сзади и за делом. */
    private void crew() {
        server("crew", (lv, p) -> {
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            for (int x = -11; x <= 11; x++) for (int z = -4; z <= 9; z++) lv.setBlock(o.offset(x, -1, 64 + z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
            for (int i = 0; i < 34; i++) {
                Person e = new Person(Soundgarden.PERSON.get(), lv);
                e.moveTo(o.getX() + 0.5 + (i % 9 - 4) * 1.5, o.getY(), o.getZ() + 64 + i / 9 * 2.0, 180, 0);
                e.arrive(i < 8 ? Person.ROCK : i < 20 ? Person.FAN : Person.ORCHESTRA, 180);
                var t = new net.minecraft.nbt.CompoundTag();
                e.saveWithoutId(t);
                t.putInt("look", i);
                e.load(t);
                lv.addFreshEntity(e);
                check("лицо " + i + ": " + e.lookName() + ", дама " + e.lady(), e.lookName().startsWith(i < 8 ? "rock" : i < 20 ? "fan" : i < 30 ? "orch" : "star"));
            }
        });
        step("no hud", () -> mc.options.hideGui = true);
        for (int r = 0; r < 4; r++) {
            view("w_left" + r, -2.6, 60.6 + r * 2, 0, 8, r == 0 ? 2 : 1, r == 0 ? 0.5 : 0.9);
            view("w_right" + r, 3.6, 60.6 + r * 2, 0, 8, 1, r == 0 ? 0.5 : 0.9);
        }
        view("w_backs", 0.5, 75.5, 180, 20, 1, 2.4);
        server("crew off", (lv, p) -> lv.getEntitiesOfClass(Person.class, new AABB(o.offset(0, 0, 67)).inflate(13)).forEach(net.minecraft.world.entity.Entity::discard));
    }

    /** Малая и большая установки рядом, с четырёх сторон: барабаны не должны заходить друг в друга. */
    private void sets() {
        server("sets", (lv, p) -> {
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            for (int x = -6; x <= 6; x++) for (int z = -5; z <= 6; z++) lv.setBlock(o.offset(x, -1, 46 + z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
            place(lv, p, Soundgarden.KITS.get(0).get(), o.offset(-2, 0, 46), 0);
            place(lv, p, Soundgarden.KITS.get(3).get(), o.offset(3, 0, 46), 0);
            p.teleportTo(lv, o.getX() + 0.5, o.getY() + 1, o.getZ() + 50, 180, 20);
        });
        step("no hud", () -> mc.options.hideGui = true);
        view("set_small", -1.5, 43.4, 0, 28, 1.5, 1.2);
        view("set_small_back", -1.5, 48.9, 180, 34, 1, 1.4);
        view("set_small_side", -4.4, 46.2, 270, 14, 1, 0.3);
        view("set_big_back", 3.5, 49.2, 180, 34, 1, 1.5);
        // та же установка вблизи и упрощённая издалека, через подзорную трубу
        for (int k = 0; k < 2; k++) {
            int f = k;
            step("way", () -> reach(f == 0 ? 1e6F : 1));
            view("set_far" + k, 0.9, 52.5, 180, 14, 1, 1.6);
        }
        step("way back", () -> reach(16));
    }

    private void flag(String cls, String name, boolean v) {
        try {
            var f = Class.forName(cls).getDeclaredField(name);
            f.setAccessible(true);
            f.setBoolean(null, v);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Все рывки за прогон, кроме тех, что устроил сам сценарий. */
    private void jerks() {
        step("jerks", () -> {
            try {
                for (String s : java.nio.file.Files.readString(mc.gameDirectory.toPath().resolve("soundgarden/jerks.txt")).split("\n\n")) if (!s.contains("ShotsMod")) LOG.info("SHOTS рывок {}", s.replace("\n", " | ").substring(0, Math.min(600, s.replace("\n", " | ").length())));
            } catch (java.io.IOException e) {
                LOG.info("SHOTS рывков не было");
            }
        });
    }

    private void report(String what) {
        measure = false;
        LOG.info("SHOTS bench {}: {} мс процессора на кадр, кадров {}, fps {}", what, String.format("%.2f", cpuSum / 1e6 / Math.max(1, frames)), frames, mc.getFps());
    }

    // ------------------------------------------------------------------ руки
    private List<DrumKit> kits(ServerLevel lv) { return lv.getEntitiesOfClass(DrumKit.class, new AABB(o).inflate(20)); }
    private List<Person> fans(ServerLevel lv) { return lv.getEntitiesOfClass(Person.class, new AABB(o).inflate(40), f -> !f.artist()); }

    /** Поставить предмет на пол, стоя лицом к месту. */
    private void place(ServerLevel lv, ServerPlayer p, Item i, BlockPos at, float yaw) {
        p.setYRot(yaw + 0.01F);
        p.setYHeadRot(yaw);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(i));
        p.gameMode.useItemOn(p, lv, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atBottomCenterOf(at), Direction.UP, at.below(), false));
        p.getInventory().clearContent();
    }

    private void use(ServerLevel lv, ServerPlayer p, Item i, BlockPos at) {
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(i));
        p.gameMode.useItemOn(p, lv, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
        p.getInventory().clearContent();
    }

    private void person(ServerLevel lv, ServerPlayer p, boolean artist, double x, int y, double z, Item tool) {
        BlockPos under = BlockPos.containing(o.getX() + 0.5 + x, o.getY() + y - 1, o.getZ() + 0.5 + z);
        Vec3 at = new Vec3(o.getX() + 0.5 + x, o.getY() + y, o.getZ() + 0.5 + z);
        p.setYRot(180.01F);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack((artist ? Soundgarden.PASS : Soundgarden.TICKET).get()));
        int n = lv.getEntitiesOfClass(Person.class, new AABB(o).inflate(40)).size();
        p.gameMode.useItemOn(p, lv, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(at, Direction.UP, under, false));
        List<Person> all = lv.getEntitiesOfClass(Person.class, new AABB(at, at).inflate(0.6));
        if (all.isEmpty() || lv.getEntitiesOfClass(Person.class, new AABB(o).inflate(40)).size() != n + 1) {
            check("человек пришёл на " + at, false);
            return;
        }
        if (tool != null) {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
            all.getFirst().interact(p, InteractionHand.MAIN_HAND);
            check("дали инструмент: " + tool, all.getFirst().getMainHandItem().is(tool));
        }
        p.getInventory().clearContent();
    }

    private static final double[] KNOB = {-5.3, -2.6, -0.2, 2.2, 4.6};

    private static BlockHitResult knob(BlockPos p, Direction d, int part) {
        double x = KNOB[part] / 16;
        return new BlockHitResult(Vec3.atBottomCenterOf(p).add(x * d.getStepZ() + d.getStepX() * 0.28, 11.9 / 16, -x * d.getStepX() + d.getStepZ() * 0.28), d, p, false);
    }

    private void press(ServerLevel lv, ServerPlayer p, int part) {
        if (part == AmpBlock.SONG) {                                       // клик по ней открывает список, а листает колесо
            ((AmpBlockEntity) lv.getBlockEntity(amp)).use(part, 1, p);
            return;
        }
        p.gameMode.useItemOn(p, lv, ItemStack.EMPTY, InteractionHand.MAIN_HAND, knob(amp, Direction.SOUTH, part));
    }

    private void key(int k, int action) { mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), k, GLFW.glfwGetKeyScancode(k), action, 0); }

    private void tap(int k) {
        key(k, 1);
        key(k, 0);
    }

    private void click(int button) {
        invoke(mc.mouseHandler, "onPress", mc.getWindow().getWindow(), button, 1, 0);
        invoke(mc.mouseHandler, "onPress", mc.getWindow().getWindow(), button, 0, 0);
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
    private static java.lang.reflect.Field find(Class<?> c, String name) throws NoSuchFieldException {
        for (; c != null; c = c.getSuperclass()) try {
            var f = c.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException e) { }
        throw new NoSuchFieldException(name);
    }

    private <T> T field(Object on, String name) {
        try {
            var f = find(on.getClass(), name);
            f.setAccessible(true);
            return (T) f.get(on);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void set(Object on, String name, Object v) {
        try {
            var f = find(on.getClass(), name);
            f.setAccessible(true);
            f.set(on, v);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void invoke(Object on, String name, Object... args) {
        try {
            for (Class<?> c = on.getClass(); c != null; c = c.getSuperclass()) for (var m : c.getDeclaredMethods()) if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                m.setAccessible(true);
                m.invoke(on, args);
                return;
            }
            throw new IllegalStateException(name);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void view(String name, double x, double z, float yaw, float pitch, double sec, double up) {
        server(name, (lv, p) -> {
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(lv, o.getX() + x, o.getY() + up, o.getZ() + z, yaw, pitch);
        });
        wait(sec, () -> shot(name));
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

    private double worst;
    private void frame(RenderFrameEvent.Post e) {
        worst = Math.max(worst, (System.nanoTime() - alive) / 1e6);
        alive = System.nanoTime();
        if (!scripted) {                                                   // предметы уже есть только после загрузки
            scripted = true;
            script();
        }
        if (measure) {
            cpuSum += cpu() - cpu0;
            frames++;
        }
        if (failed || steps.isEmpty()) return;
        Step s = steps.peek();
        try {
            if (s.when.getAsBoolean()) {
                steps.poll();
                if (!s.name.equals("wait")) LOG.info("SHOTS step {}", s.name);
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

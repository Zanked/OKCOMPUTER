package com.cinematicspawn.client;

import com.cinematicspawn.Kind;
import com.cinematicspawn.CinematicSpawn;
import com.cinematicspawn.Show;
import com.cinematicspawn.Spot;
import com.cinematicspawn.Stage;
import com.cinematicspawn.Style;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Все сценки, которые сейчас видны: своя и чужие. */
public final class Scenes {
    private static final List<Scene> ALL = new ArrayList<>();
    /** Игроки, которых только что убрали из мира: их ещё нужно показать рассыпающимися. */
    private record Gone(AbstractClientPlayer who, long at) {}
    private static final Map<UUID, Gone> GONE = new HashMap<>();
    private static long ticks;
    private static ClientLevel world;
    private static final int READY = 34, ENOUGH = 75, LONG = 140;

    static void show(Show v) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        boolean self = v.who().equals(mc.player.getUUID());
        add(new Scene(v, mc.level, self), mc.player);
    }

    /** Показать себе для примера, без сервера. */
    static void preview(Kind k) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || Film.on()) return;
        Scene q = new Scene(Stage.plan(mc.level, p, k, Settings.prefs(), turn = !turn, Settings.prefs().rate(), false), mc.level, true);
        q.example = true;
        add(q, p);
    }
    private static boolean turn;

    private static void add(Scene q, LocalPlayer me) {
        ALL.removeIf(o -> o.s.who().equals(q.s.who()) && (o.s.in() || o.s.kind() == q.s.kind() && !q.s.in()));
        ALL.add(q);
        if (!q.self) return;
        q.actor = me;
        if (q.s.kind() == Kind.DEATH) q.started = true;
        Film.start(q);
    }

    static boolean preview() { return Film.on() && Film.scene().example; }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world) {
            world = mc.level;
            ALL.removeIf(o -> o.level != world);
            if (Film.on() && Film.scene().level != world) Film.clear();
            Shards.forget();
        }
        if (mc.level == null || mc.player == null) return;
        ticks++;
        GONE.values().removeIf(g -> ticks - g.at > 40);
        for (Scene q : List.copyOf(ALL)) {
            if (q.self) {
                if (!q.s.in() && q.s.kind() == Kind.DEATH) {
                    if (q.actor != mc.player) q.over = true;
                } else q.actor = mc.player;
                if (!q.started && q.sky) {                                   // небо видно сразу, ждать землю не нужно
                    if (mc.screen instanceof ReceivingLevelScreen) mc.setScreen(null);
                    if (!(mc.screen instanceof ProgressScreen)) {
                        q.started = true;
                        q.wait = 0;
                        Film.began();
                        Title.enter(q);
                        mc.getSoundManager().play(new Birds.Song(q, Birds.night(mc.level)));
                        if (!q.example) mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(CinematicSpawn.sound("descend"), 1, 0.35F));
                    }
                    continue;
                }
                if (q.sky && !q.ready) {
                    q.wait++;
                    Title.place();
                    Film.rise();
                    if (q.wait > LONG || q.time(0) >= Show.SKY - 3 && (Film.far() ? q.wait > 50 && mc.level.hasChunkAt(mc.player.blockPosition()) : mc.levelRenderer.isSectionCompiled(mc.player.blockPosition())) && (q.wait > ENOUGH || mc.levelRenderer.hasRenderedAllSections())) {
                        q.ready = true;
                        calm(q);
                        Film.again();
                    }
                }
                if (!q.started) {
                    boolean loading = mc.screen instanceof ReceivingLevelScreen || mc.screen instanceof ProgressScreen;
                    if (!loading) q.wait++;
                    boolean here = mc.levelRenderer.isSectionCompiled(mc.player.blockPosition()) || mc.player.getY() < mc.level.getMinBuildHeight();
                    if (!loading && (q.wait > READY || here && q.wait >= (q.s.kind() == Kind.WAKE || q.example ? 0 : 5) && (q.s.kind() != Kind.JOIN || q.wait > 12 && mc.levelRenderer.hasRenderedAllSections()))) q.started = true;
                    if (q.started && q.s.kind() == Kind.JOIN) Title.enter(q);
                    if (q.started && q.s.kind() == Kind.PORTAL) Title.world(q);
                    if (q.started && q.s.kind() != Kind.WAKE && !q.example) mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(CinematicSpawn.sound(q.s.kind() == Kind.JOIN ? "descend" : "veil"), 1, 0.7F));
                    if (q.started) continue;
                }
            } else if (q.actor == null) {
                AbstractClientPlayer a = null;
                for (AbstractClientPlayer o : mc.level.players()) if (o.getUUID().equals(q.s.who())) a = o;
                if (a == null && !q.s.in() && GONE.get(q.s.who()) != null) a = GONE.get(q.s.who()).who;
                if (a != null) {
                    q.actor = a;
                    q.started = true;
                    calm(q);
                } else if (++q.wait > 60) q.over = true;
            } else if (q.s.in() && q.actor.isRemoved()) q.over = true;
            if (!q.skipped) q.tick();
        }
        Film.tick();
        ALL.removeIf(q -> (q.over || q.skipped) && !Film.holds(q));
    }

    /** Пока такси ехало, его место могли занять: тогда обойдёмся без машины. */
    private static void calm(Scene q) {
        Show v = q.s;
        if (v.style() == Style.TAXI && !Spot.free(q.level, q.place(1), v.plan(), q.actor))
            q.s = new Show(v.who(), v.entity(), v.kind(), Style.LIGHT, v.in(), v.at(), v.yaw(), 0, v.color(), v.delay(), v.rate(), v.first());
    }

    static void left(Entity e) { if (e instanceof AbstractClientPlayer p && !(e instanceof LocalPlayer)) GONE.put(p.getUUID(), new Gone(p, ticks)); }

    static void clear() {
        ALL.clear();
        GONE.clear();
        world = null;
        Film.clear();
    }

    /** Обычный рисунок этого игрока сейчас не нужен. */
    public static boolean hides(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        if (e == mc.player && Film.busy() && !Film.wakes()) return true;
        if (ALL.isEmpty()) return false;
        for (Scene q : ALL) if (q.started && q.s.style() == Style.TAXI && e instanceof LivingEntity && !(e instanceof Player) && City.inside(q, e, 0)) return true;
        if (!(e instanceof Player)) return false;
        for (Scene q : ALL) if (q.s.who().equals(e.getUUID()) && q.hides() && (q.s.in() || q.actor == e)) return true;
        return false;
    }

    static void draw(RenderLevelStageEvent e) {
        if (ALL.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(true);
        for (Scene q : ALL) q.draw(e.getPoseStack(), buf, pt);
        Film.birds(buf, e.getPoseStack().last().pose());
        buf.endBatch();
    }

    static int count() { return ALL.size(); }

    private Scenes() {}
}

package com.soundgarden.client;

import com.soundgarden.block.StudioBlockEntity;
import com.soundgarden.entity.Person;
import com.soundgarden.music.Hit;
import com.soundgarden.net.Net;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** Портастудия: крутит записанные дорожки по кругу и пишет новую — ту, что игрок играет сейчас. */
public final class Tape {
    /** Одна крутящаяся плёнка. */
    static final class Reel {
        final StudioBlockEntity be;
        /** Место на круге, мс. */
        double ms;
        private long start = Long.MIN_VALUE, frameAt;
        private int version = -1, scan;
        /** Рядом играет песня — плёнка ждёт. */
        boolean hushed = true;
        private final int[] next = new int[Hit.TRACKS];
        private final Person[] who = new Person[Hit.TRACKS];
        private final PlayState[] ghost = new PlayState[Hit.TRACKS];
        /** Когда дорожка последний раз прозвучала: её огонёк моргает. */
        final long[] blink = new long[Hit.TRACKS];
        private double[] answer;
        private long answered;

        Reel(StudioBlockEntity b) { be = b; }

        boolean turning() { return !hushed && be.playing(); }

        private void quiet(int i) {
            if (ghost[i] != null) ghost[i].quiet();
            PlayState s = who[i] == null ? null : Band.of(who[i]);
            if (s != null) s.quiet();
        }
    }

    private static final Map<StudioBlockEntity, Reel> REELS = new HashMap<>();
    /** Дальше этого плёнку не слышно. */
    private static final double FAR = 72;

    static void clear() {
        REELS.clear();
        state = FREE;
        target = null;
    }

    static Reel of(StudioBlockEntity b) { return REELS.get(b); }

    /** Ближайшая к игроку портастудия, у которой он может писать. */
    static StudioBlockEntity near() {
        LocalPlayer p = Minecraft.getInstance().player;
        StudioBlockEntity best = null;
        double d = StudioBlockEntity.RANGE * StudioBlockEntity.RANGE;
        if (p != null) for (StudioBlockEntity b : StudioBlockEntity.CLIENT) {
            if (b.isRemoved() || b.getLevel() != p.level()) continue;
            double q = b.getBlockPos().getCenter().distanceToSqr(p.position());
            if (q < d) {
                d = q;
                best = b;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- воспроизведение
    static void frame(float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        long now = Util.getMillis();
        REELS.entrySet().removeIf(en -> {
            StudioBlockEntity b = en.getKey();
            if (!b.isRemoved() && b.getLevel() == mc.level) return false;
            for (int i = 0; i < Hit.TRACKS; i++) en.getValue().quiet(i);
            return true;
        });
        if (mc.isPaused()) return;
        for (StudioBlockEntity b : StudioBlockEntity.CLIENT) {
            if (b.isRemoved() || b.getLevel() != mc.level || b.getBlockPos().getCenter().distanceToSqr(mc.player.position()) > FAR * FAR) continue;
            turn(REELS.computeIfAbsent(b, Reel::new), mc, now, pt);
        }
        for (Reel r : REELS.values()) for (PlayState g : r.ghost) if (g != null) g.sound(now);
        writing(now);
    }

    private static void turn(Reel r, Minecraft mc, long now, float pt) {
        StudioBlockEntity b = r.be;
        Vec3 at = b.getBlockPos().getCenter();
        if (--r.scan <= 0) {
            r.scan = 12;
            cast(r, mc, at);
        }
        boolean hush = !b.playing() || b.bars() == 0 || Show.busy(at);
        if (hush) {
            if (!r.hushed) for (int i = 0; i < Hit.TRACKS; i++) r.quiet(i);
            r.hushed = true;
            r.start = Long.MIN_VALUE;
            return;
        }
        double loop = b.loopMs(), want = (mc.level.getGameTime() - b.start() + pt) * 50, was = r.ms;
        boolean jump = r.start != b.start() || r.hushed;
        r.hushed = false;
        if (want < 0) {                                                    // плёнка вот-вот пойдёт
            r.ms = 0;
            Arrays.fill(r.next, 0);
            return;
        }
        want %= loop;
        if (jump) {
            r.start = b.start();
            r.ms = want;
        } else {
            r.ms = (r.ms + Math.min(250, now - r.frameAt)) % loop;
            double off = want - r.ms;
            off -= Math.rint(off / loop) * loop;
            if (Math.abs(off) > 200) {
                r.ms = want;
                jump = true;
            } else r.ms = ((r.ms + off * 0.03) % loop + loop) % loop;      // к часам мира подтягивается мягко
        }
        r.frameAt = now;
        if (r.version != b.version()) {
            r.version = b.version();
            jump = true;
            for (int i = 0; i < Hit.TRACKS; i++) if (b.muted(i) || b.track(i).length == 0) r.quiet(i);
        }
        boolean round = !jump && r.ms < was - loop / 2;
        for (int i = 0; i < Hit.TRACKS; i++) {
            int[] t = b.track(i);
            if (jump) {
                r.next[i] = 0;
                while (r.next[i] < t.length && t[r.next[i]] < r.ms - 25) r.next[i] += 2;
            }
            boolean silent = b.muted(i) || state != FREE && target == b && inst == i;          // эту дорожку как раз переписывают
            if (round) {
                for (; r.next[i] < t.length; r.next[i] += 2) if (!silent) play(r, i, t[r.next[i] + 1], at, now);
                r.next[i] = 0;
            }
            for (; r.next[i] < t.length && t[r.next[i]] <= r.ms; r.next[i] += 2) if (!silent) play(r, i, t[r.next[i] + 1], at, now);
        }
    }

    /** Кто из музыкантов рядом сыграет какую дорожку. */
    private static void cast(Reel r, Minecraft mc, Vec3 at) {
        List<Person> l = new ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Person p && p.playing() >= 0 && p.position().distanceToSqr(at) < StudioBlockEntity.RANGE * StudioBlockEntity.RANGE) l.add(p);
        l.sort(Comparator.comparingInt(Entity::getId));
        for (int i = 0; i < Hit.TRACKS; i++) {
            int k = i;
            Person now = l.stream().filter(p -> p.playing() == k).findFirst().orElse(null);
            if (now == r.who[i]) continue;
            r.quiet(i);
            r.who[i] = now;
        }
    }

    private static void play(Reel r, int i, int hit, Vec3 at, long now) {
        if (i == Hit.DRUMS || Hit.kind(hit) != Hit.CUT && Hit.kind(hit) != Hit.BEND) r.blink[i] = now;
        if (r.who[i] != null && !r.who[i].isRemoved()) {
            Band.strike(r.who[i], i, hit, Band.HELD, true);
            return;
        }
        if (r.ghost[i] == null) {
            r.ghost[i] = new PlayState();
            r.ghost[i].inst = i;
            r.ghost[i].big = true;
        }
        Band.play(r.ghost[i], at, null, hit, Band.HELD, true);
    }

    /** Музыка с плёнки для публики и света: чем больше дорожек звучит, тем сильнее. */
    static double[] beat(Vec3 at) {
        Reel best = null;
        double d = 40 * 40;
        for (Reel r : REELS.values()) {
            double q = r.be.getBlockPos().getCenter().distanceToSqr(at);
            if (r.turning() && r.be.count() > 0 && q < d) {
                d = q;
                best = r;
            }
        }
        if (best == null) return null;
        long now = Util.getMillis();
        if (best.answer != null && best.answered == now) return best.answer;
        best.answered = now;
        double beat = best.be.stepMs() * 4;
        // доли считаются от начала плёнки, а не круга: иначе зал каждые пару тактов начинал бы сначала
        long rounds = Math.round(((best.be.getLevel().getGameTime() - best.be.start()) * 50 - best.ms) / best.be.loopMs());
        return best.answer = new double[]{(rounds * best.be.loopMs() + best.ms) / beat, Math.min(3, 0.4 + best.be.count() * 0.8), Show.mood(Band.desk(best.be.getBlockPos().getCenter())), beat};
    }

    private static Reel here() {
        StudioBlockEntity b = near();
        Reel r = b == null ? null : REELS.get(b);
        return r != null && r.turning() ? r : null;
    }

    /** Место в такте у игрока, шестнадцатые: по записи, которую он пишет, или по плёнке рядом; NaN — их нет. */
    static double place() {
        if (state != FREE && target != null && zero > 0 && first) return (Util.getMillis() - zero) / (15000.0 / tempo);
        Reel r = here();
        return r == null ? Double.NaN : r.ms / r.be.stepMs();
    }

    /** Шестнадцатая, мс, или 0. */
    static double step() {
        if (state != FREE && first) return 15000.0 / tempo;
        Reel r = here();
        return r == null ? 0 : r.be.stepMs();
    }

    // ---------------------------------------------------------------- запись
    private static final int FREE = 0, COUNT = 1, REC = 2;
    private static int state = FREE, inst, tempo, clicked;
    private static StudioBlockEntity target;
    /** Первая дорожка сама задаёт темп и длину, остальные ложатся на готовый круг. */
    private static boolean first;
    /** Миг, с которого пишется: начало такта. */
    private static long zero, asked;
    private static final List<int[]> TAKEN = new ArrayList<>();

    static boolean recording(StudioBlockEntity b) { return state == REC && target == b; }

    /** Enter: счёт и запись; ещё раз — готово (или передумал, если запись не началась). false — портастудии рядом нет. */
    static boolean record() {
        LocalPlayer p = Minecraft.getInstance().player;
        StudioBlockEntity b = near();
        if (b == null || p == null) return false;
        long now = Util.getMillis();
        if (state == REC && first) finish(now);
        else if (state != FREE) {
            stop();
            tell(p, "msg.soundgarden.tape_off");
        } else if (Show.busy(b.getBlockPos().getCenter())) {
            if (Jam.drums()) return false;                                 // под песню барабанщик пишет свой круг, как и раньше
            tell(p, "msg.soundgarden.tape_song");
        }
        else {
            target = b;
            inst = Jam.inst();
            first = !b.any();
            tempo = first ? Groove.tempo : b.tempo();
            TAKEN.clear();
            clicked = -99;
            zero = 0;
            asked = now;
            state = COUNT;
            if (first) {
                double step = 15000.0 / tempo;
                zero = now + Math.round(16 * step);
                if (Loop.on) {                                             // барабанный круг уже крутится — начать с его такта
                    double at = (now - Loop.zero) / step;
                    zero = Loop.zero + Math.round(Math.ceil((at + 7) / 16) * 16 * step);
                }
            } else if (!b.playing()) PacketDistributor.sendToServer(new Net.Roll(b.getBlockPos()));
        }
        return true;
    }

    private static void tell(LocalPlayer p, String key, Object... a) { p.displayClientMessage(Component.translatable(key, a), true); }

    /** Передумал, убрал инструмент, ушёл: ничего не сохраняется. */
    static void stop() {
        state = FREE;
        target = null;
        TAKEN.clear();
    }

    /** Касание игрока: на плёнку. */
    static void heard(int i, int hit, long now) {
        if (state == FREE || zero == 0 || i != inst || TAKEN.size() >= StudioBlockEntity.MAX_HITS - 2) return;
        double t = now - zero;
        if (t < -15000.0 / tempo * 0.8) return;                            // чуть раньше первой доли — это уже первая доля
        TAKEN.add(new int[]{(int) Math.max(0, t), hit});
    }

    private static void writing(long now) {
        if (state == FREE) return;
        Minecraft mc = Minecraft.getInstance();
        if (target == null || target.isRemoved() || near() != target || Jam.inst() != inst || !Jam.strings() && !Jam.drums()) {
            stop();
            return;
        }
        double step = 15000.0 / tempo;
        if (!first && zero == 0) {                                         // со следующего круга плёнки, но не раньше чем через такт
            Reel r = here();
            if (r == null || r.start == Long.MIN_VALUE || target.getLevel().getGameTime() < target.start()) {
                if (now - asked > 4000) stop();
                return;
            }
            double left = target.loopMs() - r.ms;
            while (left < 8 * step) left += target.loopMs();
            zero = now + Math.round(left);
        }
        double at = (now - zero) / step;
        if (state == COUNT) {
            int beat = (int) Math.floor(at / 4);
            if (beat >= -4 && beat < 0 && beat != clicked) {
                clicked = beat;
                mc.getSoundManager().play(new ToneSound("drums.metal.stick1_1", mc.player.position().add(0, 1, 0), 0.5F, 1, 0));
            }
            if (at >= 0) state = REC;
        }
        if (state == REC && now >= zero + (first ? StudioBlockEntity.MAX_BARS * 16 * step : target.loopMs() - 12)) finish(now);
    }

    /** Собрать партию: ровное число тактов, касания — ближе к шестнадцатым, но не по линейке, чтобы осталась живой. */
    private static void finish(long now) {
        LocalPlayer p = Minecraft.getInstance().player;
        StudioBlockEntity b = target;
        double step = 15000.0 / tempo;
        int bars = first ? (int) Math.max(1, Math.min(StudioBlockEntity.MAX_BARS, Math.round((now - zero) / (16 * step)))) : b.bars();
        int loop = (int) Math.floor(bars * 16 * step);
        List<int[]> l = new ArrayList<>();
        boolean any = false;
        int last = 0;
        for (int[] e : TAKEN) {
            int k = Hit.kind(e[1]);
            boolean note = inst == Hit.DRUMS || k != Hit.CUT && k != Hit.BEND;
            double t = e[0];
            if (note) t += (Math.round(t / step) * step - t) * 0.6;
            any |= note;
            if (t >= loop) {
                if (!note || t > loop + step * 0.5) continue;
                t = 0;                                                     // сыграл на волосок раньше следующего круга — это его первая доля
            } else t = last = (int) Math.max(t, note ? 0 : last);
            l.add(new int[]{(int) t, e[1]});
        }
        if (inst != Hit.DRUMS) l.add(new int[]{loop - 1, Hit.cut(7, true)});
        l.sort(Comparator.comparingInt(e -> e[0]));
        boolean was = first;
        long from = zero;
        int which = inst;
        stop();
        if (!any) {
            tell(p, "msg.soundgarden.tape_empty");
            return;
        }
        List<Integer> d = new ArrayList<>(l.size() * 2);
        for (int[] e : l) {
            d.add(Math.min(loop - 1, e[0]));
            d.add(e[1]);
        }
        if (was) Loop.stop();                                              // дальше бит играет плёнка
        PacketDistributor.sendToServer(new Net.Tape(b.getBlockPos(), which, tempo, bars, (int) Math.max(0, now - from - loop), d));
        tell(p, "msg.soundgarden.tape_done", bars, Component.translatable("inst.soundgarden." + which));
    }

    // ---------------------------------------------------------------- что видит игрок
    static int height() { return state == FREE ? 0 : 20; }

    /** Полоска сверху: счёт, потом красный огонёк, такт и что нажать. */
    static void hud(GuiGraphics g, Minecraft mc, int y) {
        if (state == FREE) return;
        long now = Util.getMillis();
        double step = 15000.0 / tempo, at = zero == 0 ? -99 : (now - zero) / step;
        String s;
        float done = 0;
        if (state == COUNT) {
            int n = (int) Math.ceil(-at / 4);
            s = zero == 0 || n > 4 ? Component.translatable("studio.soundgarden.wait").getString() : Component.translatable("loop.soundgarden.count", Math.max(1, n)).getString();
        } else {
            int bar = (int) Math.floor(at / 16) + 1;
            s = first ? Component.translatable("studio.soundgarden.rec", bar).getString() : Component.translatable("studio.soundgarden.rec_over", bar, target.bars()).getString();
            done = first ? (float) (at % 16 / 16) : (float) Math.min(1, at / (target.bars() * 16));
        }
        int w = mc.font.width(s) + 26, x = (Jam.wide() - w) / 2;
        g.fill(x, y, x + w, y + 16, state == REC ? 0xD0601820 : 0xB0241A1E);
        g.fill(x + 1, y - 1, x + w - 1, y, state == REC ? 0xD0601820 : 0xB0241A1E);
        g.fill(x + 1, y + 16, x + w - 1, y + 17, state == REC ? 0xD0601820 : 0xB0241A1E);
        if (state == REC) g.fill(x + 1, y + 15, x + 1 + Math.round((w - 2) * done), y + 17, 0xFFFFC44A);
        boolean lamp = state == REC && now / 400 % 2 == 0;
        g.fill(x + 7, y + 5, x + 13, y + 11, lamp ? 0xFFFF5040 : 0xFF7A2A26);
        g.fill(x + 8, y + 4, x + 12, y + 12, lamp ? 0xFFFF5040 : 0xFF7A2A26);
        g.drawString(mc.font, s, x + 19, y + 4, 0xFFF5E9CE, false);
    }

    private Tape() {}
}

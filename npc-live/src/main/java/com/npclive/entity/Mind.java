package com.npclive.entity;

import com.npclive.Money;
import com.npclive.NpcLive;
import com.npclive.net.Net;
import com.npclive.talk.Act;
import com.npclive.talk.Journal;
import com.npclive.talk.Route;
import com.npclive.talk.Rule;
import com.npclive.talk.Talks;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Ум жителя на сервере: разговор важнее дела, дело важнее маршрута, маршрут важнее домашних привычек. */
public final class Mind {
    private record Job(Act act, @Nullable UUID who) {}

    private final Resident me;
    public Vec3 home = Vec3.ZERO;
    public float homeYaw;
    private boolean settled;

    /** Кто сейчас с ним разговаривает. */
    private final Set<UUID> talkers = new HashSet<>();
    private final Deque<Job> jobs = new ArrayDeque<>();
    private int busy;
    private String jobAnim, jobFace;
    private int faceEnd = -1;

    /** Маршрут по приказу: -1 — по часам, -2 — стоять дома. */
    private int forced = -1;
    private int route = -1, point, step, waiting;
    private boolean back, stopped, done;
    private double along;
    private List<Vec3> way;
    private int stuck;
    private long fresh;
    @Nullable private UUID guest;

    private int idle = -1, idleLeft;
    private final List<BlockPos> doors = new ArrayList<>();
    private long[] rested = new long[0];
    private final Set<UUID> close = new HashSet<>();
    private boolean rained;
    private int hour = -1;

    Mind(Resident me) { this.me = me; }

    // ---------------------------------------------------------------- снаружи
    /** Поселить здесь. */
    public void settle(Vec3 at, float yaw) {
        home = at;
        homeYaw = yaw;
        settled = true;
        me.moveTo(at.x, at.y, at.z, yaw, 0);
        me.yBodyRot = yaw;
        reset();
    }

    /** Страницу альбома переписали: всё начинается сначала. */
    public void reset() {
        jobs.clear();
        busy = 0;
        jobAnim = jobFace = null;
        forced = -1;
        route = -1;
        way = null;
        waiting = 0;
        idle = -1;
        idleLeft = 0;
        guest = null;
        rested = new long[me.bio.rules.size()];
        close.clear();
        hour = -1;
        me.flag(Resident.HIDDEN, false);
    }

    public void talk(ServerPlayer p, boolean on) {
        if (on) talkers.add(p.getUUID());
        else if (talkers.remove(p.getUUID()) && talkers.isEmpty()) {
            jobAnim = null;
            me.setFace(me.bio.face);
            faceEnd = -1;
        }
    }

    public boolean talking() { return !talkers.isEmpty(); }

    public void act(List<Act> l, @Nullable ServerPlayer who) {
        for (Act a : l) if (jobs.size() < 64) jobs.add(new Job(a, who == null ? null : who.getUUID()));
    }

    /** Проводить: пойти по маршруту и ждать, если игрок отстал. */
    public boolean guide(ServerPlayer p, int n) {
        if (n < 0 || n >= me.bio.routes.size() || me.bio.routes.get(n).points.isEmpty()) return false;
        if (guest != null && !guest.equals(p.getUUID())) return false;
        if (guest != null && route == n) return true;
        guest = p.getUUID();
        go(n);
        return true;
    }

    public boolean guides(UUID p) { return p.equals(guest); }
    public void unguide(UUID p) {
        if (!p.equals(guest)) return;
        guest = null;
        go(-1);
    }

    public void go(int n) {
        forced = n;
        route = -1;
        way = null;
        hour = -1;
        done = false;
    }

    public void on(Rule.When w, @Nullable ServerPlayer p, int n) {
        List<Rule> l = me.bio.rules;
        if (l.isEmpty()) return;
        if (rested.length != l.size()) rested = new long[l.size()];
        long now = me.level().getGameTime();
        for (int i = 0; i < l.size(); i++) {
            Rule r = l.get(i);
            if (r.when != w || rested[i] > now) continue;
            if ((w == Rule.When.TAKEN || w == Rule.When.DONE || w == Rule.When.FAILED) && r.n != n && r.n != 0) continue;
            if (w == Rule.When.HOUR && r.n != n) continue;
            rested[i] = now + r.rest * 20L;
            act(r.acts, p);
        }
    }

    // ---------------------------------------------------------------- такт
    void tick(ServerLevel lv) {
        if (!settled) {
            home = me.position();
            homeYaw = me.getYRot();
            settled = true;
        }
        int t = me.tickCount + me.getId();
        if (t % 10 == 0) senses(lv);
        if (!doors.isEmpty() && t % 4 == 0) shut(lv);
        if (faceEnd >= 0 && me.tickCount >= faceEnd) {
            faceEnd = -1;
            me.setFace(me.bio.face);
        }
        if (t % 200 == 0) Journal.get(lv.getServer()).seen(me);
        boolean moving = false;
        if (talking()) chat(lv);
        else if (busy > 0) busy--;
        else {
            if (jobAnim != null && jobs.isEmpty()) jobAnim = null;
            while (busy == 0 && !jobs.isEmpty() && !talking()) busy = run(lv, jobs.poll());
            while (busy > 1 && !jobs.isEmpty() && along(jobs.peek().act.kind)) run(lv, jobs.poll());     // машет и говорит разом
            if (busy == 0) moving = live(lv);
        }
        me.flag(Resident.MOVING, moving);
        if (!moving && !talking() && jobAnim != null) me.setAnim(Anim.of(jobAnim));
        if (!moving && t % 40 == 0) ground(lv);
    }

    private void chat(ServerLevel lv) {
        ServerPlayer near = null;
        for (Iterator<UUID> i = talkers.iterator(); i.hasNext(); ) {
            ServerPlayer p = lv.getServer().getPlayerList().getPlayer(i.next());
            if (p == null || p.level() != lv || !Talks.with(p, me)) i.remove();
            else near = p;
        }
        if (near != null && !me.anim().sit && me.anim() != Anim.SLEEP) me.turn(yaw(near.position()), 12);
        while (!jobs.isEmpty() && busy == 0) busy = Math.min(1, run(lv, jobs.poll()));
        busy = 0;
    }

    private float yaw(Vec3 to) { return (float) Math.toDegrees(Math.atan2(me.getX() - to.x, to.z - me.getZ())); }

    /** Что житель замечает раз в полсекунды. */
    private void senses(ServerLevel lv) {
        if (me.bio.rules.isEmpty()) return;
        int h = hourOf(lv);
        if (h != hour) {
            if (hour >= 0) {
                on(Rule.When.HOUR, null, h);
                if (h == 6) on(Rule.When.DAWN, null, h);
                if (h == 19) on(Rule.When.DUSK, null, h);
            }
            hour = h;
        }
        boolean rain = lv.isRaining();
        if (rain && !rained) on(Rule.When.RAIN, null, 0);
        rained = rain;
        on(Rule.When.EVERY, null, 0);
        int far = 0;
        for (Rule r : me.bio.rules) if (r.when == Rule.When.NEAR || r.when == Rule.When.FAR) far = Math.max(far, Math.max(1, r.n));
        if (far == 0) return;
        for (ServerPlayer p : lv.players()) {
            if (p.isSpectator()) continue;
            double d = p.distanceToSqr(me);
            if (d <= far * far) {
                if (close.contains(p.getUUID())) continue;
                boolean any = false;
                for (Rule r : me.bio.rules) any |= r.when == Rule.When.NEAR && d > r.n * r.n;
                if (any) continue;
                close.add(p.getUUID());
                on(Rule.When.NEAR, p, 0);
            } else if (d > (far + 2) * (far + 2) && close.remove(p.getUUID())) on(Rule.When.FAR, p, 0);
        }
        if (close.size() > 200) close.clear();
    }

    public static int hourOf(ServerLevel lv) { return (int) ((lv.getDayTime() / 1000 + 6) % 24); }

    // ---------------------------------------------------------------- дела
    /** Делается вместе с движением, а не после него. */
    private static boolean along(Act.Kind k) { return k == Act.Kind.SAY || k == Act.Kind.SOUND || k == Act.Kind.FACE || k == Act.Kind.GIVE || k == Act.Kind.TAKE || k == Act.Kind.MONEY || k == Act.Kind.NAME; }

    /** Сделать одно дело; возвращает, сколько тактов оно длится. */
    private int run(ServerLevel lv, Job j) {
        Act a = j.act;
        ServerPlayer p = j.who == null ? null : lv.getServer().getPlayerList().getPlayer(j.who);
        switch (a.kind) {
            case ANIM -> {
                jobAnim = a.s;
                me.setAnim(Anim.of(a.s));
                return Math.round(a.f * 20);
            }
            case FACE -> {
                me.setFace(a.s);
                faceEnd = a.f > 0 ? me.tickCount + Math.round(a.f * 20) : -1;
            }
            case SAY -> say(words(a.s, p), Math.max(30, Math.round(a.f * 20)));
            case SOUND -> sound(lv, a.s, a.n / 100F, a.f);
            case WAIT -> { return Math.round(a.f * 20); }
            case TURN -> {
                if (p != null && p.level() == lv) {
                    me.turn(yaw(p.position()), 40);
                    if (Math.abs(Mth.wrapDegrees(yaw(p.position()) - me.getYRot())) > 5) {
                        jobs.addFirst(j);
                        return 1;
                    }
                }
            }
            case WALK -> go(a.n >= 0 && a.n < me.bio.routes.size() ? a.n : -1);
            case HOME -> go(-2);
            case TALK -> { if (p != null && p.distanceToSqr(me) < 144) Talks.open(p, me, a.n); }
            case QUEST -> { if (p != null) Journal.get(lv.getServer()).take(p, me, a.n); }
            case GIVE -> { if (p != null && !a.item.isEmpty()) Money.give(p, a.item.copy()); }
            case TAKE -> {
                if (p != null && !a.item.isEmpty()) {
                    ItemStack w = a.item;
                    p.getInventory().clearOrCountMatchingItems(s -> ItemStack.isSameItem(s, w), w.getCount(), p.inventoryMenu.getCraftSlots());
                }
            }
            case MONEY -> { if (p != null) Money.move(p, a.n, me.title()); }
            case NAME -> me.setTitle(com.npclive.talk.Tags.cut(a.s, 32));
            case HIDE -> me.flag(Resident.HIDDEN, true);
            case SHOW -> me.flag(Resident.HIDDEN, false);
            case COMMAND -> {
                String c = words(a.s, p);
                CommandSourceStack src = new CommandSourceStack(net.minecraft.commands.CommandSource.NULL, me.position(), me.getRotationVector(), lv, 2, me.title(), Component.literal(me.title()), lv.getServer(), p == null ? me : p);
                if (!c.isBlank()) lv.getServer().getCommands().performPrefixedCommand(src.withSuppressedOutput(), c);
            }
        }
        return 0;
    }

    public static String words(String s, @Nullable Player p) { return p == null ? s.replace("{player}", "").trim() : s.replace("{player}", p.getGameProfile().getName()); }
    public void say(String s, int ticks) { if (!s.isEmpty()) Net.near(me, new Net.Bubble(me.getId(), s, ticks)); }

    public void sound(ServerLevel lv, String id, float vol, float pitch) {
        ResourceLocation r = ResourceLocation.tryParse(id);
        if (r == null || id.isEmpty() || vol <= 0) return;
        SoundEvent e = BuiltInRegistries.SOUND_EVENT.getOptional(r).orElseGet(() -> SoundEvent.createVariableRangeEvent(r));
        lv.playSound(null, me.getX(), me.getEyeY(), me.getZ(), e, SoundSource.NEUTRAL, Math.min(4, vol), Mth.clamp(pitch, 0.5F, 2));
    }

    // ---------------------------------------------------------------- маршрут и дом
    /** Обычная жизнь; возвращает true, если идёт. */
    private boolean live(ServerLevel lv) {
        if (route < 0 && me.tickCount % 40 == 0 || route == -1 || me.tickCount % 100 == 0) choose(lv);
        if (route >= 0 && route < me.bio.routes.size()) return walk(lv, me.bio.routes.get(route));
        if (me.position().distanceToSqr(home) > 0.09) return homeward(lv);
        me.turn(homeYaw, 12);
        habit(lv);
        return false;
    }

    private void choose(ServerLevel lv) {
        int want = -2;
        if (forced >= 0) want = forced;
        else if (forced == -1) {
            int h = hourOf(lv);
            for (int i = 0; i < me.bio.routes.size(); i++) {
                Route r = me.bio.routes.get(i);
                if (r.points.isEmpty() || !r.now(h)) continue;
                if (want < 0 || r.from >= 0 && me.bio.routes.get(want).from == -1) want = i;
            }
        }
        if (want >= me.bio.routes.size() || want >= 0 && me.bio.routes.get(want).points.isEmpty()) want = -2;
        if (want == route) return;
        route = want;
        way = null;
        stopped = false;
        back = false;
        done = false;
        idle = -1;
        idleLeft = 0;
        waiting = 0;
        if (route >= 0) {                                                     // начинает с ближайшей точки, а провожая — с первой
            Route r = me.bio.routes.get(route);
            point = 0;
            if (guest == null) for (int i = 1; i < r.points.size(); i++) if (r.points.get(i).at().distanceToSqr(me.position()) < r.points.get(point).at().distanceToSqr(me.position()) - 0.5) point = i;
        }
    }

    /** Дома по очереди делает то, что записано в альбоме. */
    private void habit(ServerLevel lv) {
        List<Act> l = me.bio.idle;
        if (jobAnim != null) return;
        if (l.isEmpty()) {
            me.setAnim(Anim.STAND);
            return;
        }
        if (idleLeft > 0) {
            idleLeft--;
            if (idle >= 0 && idle < l.size() && l.get(idle).kind == Act.Kind.ANIM) me.setAnim(Anim.of(l.get(idle).s));
            return;
        }
        for (int i = 0; i < l.size(); i++) {
            idle = (idle + 1) % l.size();
            Act a = l.get(idle);
            if (a.kind == Act.Kind.ANIM) {
                me.setAnim(Anim.of(a.s));
                idleLeft = Math.max(20, Math.round(a.f * 20));
                return;
            }
            if (a.kind == Act.Kind.WAIT) {
                idleLeft = Math.max(1, Math.round(a.f * 20));
                return;
            }
            run(lv, new Job(a, null));
            idleLeft = 20;
            return;
        }
    }

    private boolean homeward(ServerLevel lv) {
        if (way == null) start(lv, home, true);
        if (follow(lv, Route.Gait.WALK, true)) {
            me.setPos(home);
            way = null;
            return false;
        }
        return true;
    }

    private boolean walk(ServerLevel lv, Route r) {
        if (point >= r.points.size()) point = 0;
        Route.Point p = r.points.get(point);
        if (guest != null) {
            ServerPlayer g = lv.getServer().getPlayerList().getPlayer(guest);
            if (g == null || g.level() != lv) {
                unguide(guest);
                return false;
            }
            double d = g.distanceToSqr(me);
            if (d > 100 && !stopped) {
                me.setAnim(d > 170 ? Anim.WAVE : Anim.LOOK);
                me.turn(yaw(g.position()), 10);
                return false;
            }
        }
        if (stopped) {
            if (waiting > 0) {
                waiting--;
                me.setAnim(Anim.of(p.anim));
                if (!Float.isNaN(p.yaw)) me.turn(p.yaw, 12);
                return false;
            }
            next(lv, r);
            return false;
        }
        if (way == null) start(lv, p.at(), r.doors);
        if (!follow(lv, r.gait, r.doors)) return true;
        me.setPos(p.x, p.y, p.z);
        way = null;
        if (p.stop() || r.points.size() == 1 || r.mode == Route.Mode.ONCE && point == r.points.size() - 1) {
            stopped = true;
            waiting = p.wait * 20;
            me.setAnim(Anim.of(p.anim));
            if (!p.acts.isEmpty() && !done) act(p.acts, guest == null ? null : lv.getServer().getPlayerList().getPlayer(guest));
        } else next(lv, r);
        return false;
    }

    private void next(ServerLevel lv, Route r) {
        int n = r.points.size();
        if (n == 1 || r.mode == Route.Mode.ONCE && point == n - 1) {
            if (guest != null) {
                UUID g = guest;
                guest = null;
                ServerPlayer p = lv.getServer().getPlayerList().getPlayer(g);
                if (p != null) Journal.get(lv.getServer()).arrived(p, me);
            }
            done = true;                                                     // стоит на последней точке, пока маршрут не сменится
            Route.Point p = r.points.get(point);
            me.setAnim(Anim.of(p.anim));
            if (!Float.isNaN(p.yaw)) me.turn(p.yaw, 12);
            waiting = 20;
            return;
        }
        if (guest != null && point == n - 1) {
            UUID g = guest;
            guest = null;
            ServerPlayer p = lv.getServer().getPlayerList().getPlayer(g);
            if (p != null) Journal.get(lv.getServer()).arrived(p, me);
            go(-1);
            return;
        }
        stopped = false;
        way = null;
        if (r.mode == Route.Mode.BACK) {
            if (point == n - 1) back = true;
            if (point == 0) back = false;
            point += back ? -1 : 1;
        } else point = (point + 1) % n;
    }

    private void start(ServerLevel lv, Vec3 to, boolean doors) {
        way = Paths.find(lv, me.position(), to, doors);
        step = 0;
        along = 0;
        stuck = 0;
        fresh = lv.getGameTime();
    }

    /** Шаг по готовой дороге; true — дошёл. */
    private boolean follow(ServerLevel lv, Route.Gait g, boolean canOpen) {
        double left = g.speed * Math.sqrt(me.getScale());
        me.setGait(g.ordinal());
        me.setAnim(Anim.STAND);
        while (left > 0) {
            if (step >= way.size() - 1) return true;
            Vec3 a = way.get(step), b = way.get(step + 1);
            double len = Math.hypot(b.x - a.x, b.z - a.z);
            if (len < 1e-3) {
                step++;
                along = 0;
                continue;
            }
            double d = Math.min(left, len - along), k = (along + d) / len;
            Vec3 at = new Vec3(a.x + (b.x - a.x) * k, Paths.height(lv, a, b, k), a.z + (b.z - a.z) * k);
            BlockPos cell = BlockPos.containing(at);
            if (!lv.isPositionEntityTicking(cell)) return false;                // дальше мир не загружен: подождёт
            if (me.tickCount % 3 == 0) {
                Vec3 dir = new Vec3(b.x - a.x, 0, b.z - a.z).scale(0.9 / len);
                BlockPos front = BlockPos.containing(at.x + dir.x, at.y + 0.1, at.z + dir.z);
                if (canOpen) {
                    open(lv, front);
                    open(lv, cell);
                }
                BlockState s = lv.getBlockState(front.above()), f = lv.getBlockState(front);
                boolean wall = !s.getCollisionShape(lv, front.above()).isEmpty() && !(Paths.door(s) && (canOpen || Paths.open(s))) && !(Paths.door(f) && Paths.open(f));
                if (wall && k < 0.97) {
                    if (stuck < 2 && lv.getGameTime() - fresh > 60) {          // путь загородили: ищет другой, но не чаще раза в три секунды
                        Vec3 end = way.get(way.size() - 1);
                        int n = stuck;
                        start(lv, end, canOpen);
                        stuck = n + 1;
                        return false;
                    }
                }
            }
            float to = (float) Math.toDegrees(Math.atan2(a.x - b.x, b.z - a.z));
            me.turn(to, 18);
            me.setPos(at);
            along += d;
            left -= d;
            if (along >= len - 1e-4) {
                step++;
                along = 0;
            }
        }
        return step >= way.size() - 1;
    }

    // ---------------------------------------------------------------- двери и земля
    private void open(ServerLevel lv, BlockPos p) {
        BlockState s = lv.getBlockState(p);
        if (!Paths.door(s) || Paths.open(s)) return;
        if (s.getBlock() instanceof DoorBlock d) d.setOpen(me, lv, s, p, true);
        else {
            lv.setBlock(p, s.setValue(BlockStateProperties.OPEN, true), 10);
            lv.playSound(null, p, net.minecraft.sounds.SoundEvents.FENCE_GATE_OPEN, SoundSource.BLOCKS, 1, 1);
        }
        if (doors.size() < 8) doors.add(p.immutable());
    }

    private void shut(ServerLevel lv) {
        for (Iterator<BlockPos> i = doors.iterator(); i.hasNext(); ) {
            BlockPos p = i.next();
            if (Vec3.atBottomCenterOf(p).distanceToSqr(me.position()) < 1.7) continue;
            BlockState s = lv.getBlockState(p);
            if (!Paths.door(s) || !Paths.open(s)) {
                i.remove();
                continue;
            }
            if (!lv.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(p).inflate(0.2)).isEmpty()) continue;
            if (s.getBlock() instanceof DoorBlock d) d.setOpen(me, lv, s, p, false);
            else {
                lv.setBlock(p, s.setValue(BlockStateProperties.OPEN, false), 10);
                lv.playSound(null, p, net.minecraft.sounds.SoundEvents.FENCE_GATE_CLOSE, SoundSource.BLOCKS, 1, 1);
            }
            i.remove();
        }
    }

    /** Если из-под ног убрали пол, житель опускается, а не висит. */
    private void ground(ServerLevel lv) {
        if (me.anim().sit || me.anim() == Anim.SLEEP) return;
        double y = me.getY();
        for (int i = 0; i < 24; i++) {
            BlockPos p = BlockPos.containing(me.getX(), y - 0.05 - i, me.getZ());
            if (p.getY() < lv.getMinBuildHeight()) return;
            var c = lv.getBlockState(p).getCollisionShape(lv, p);
            if (c.isEmpty()) continue;
            double top = p.getY() + c.max(Direction.Axis.Y);
            if (top < y - 0.3) {
                if (me.position().distanceToSqr(home) < 0.09) home = new Vec3(home.x, top, home.z);
                me.setPos(me.getX(), top, me.getZ());
                way = null;
            }
            return;
        }
    }

    // ---------------------------------------------------------------- сохранение
    void save(CompoundTag t) {
        if (!settled) return;
        t.putDouble("HomeX", home.x);
        t.putDouble("HomeY", home.y);
        t.putDouble("HomeZ", home.z);
        t.putFloat("HomeYaw", homeYaw);
        t.putInt("Forced", guest == null ? forced : -1);
        t.putBoolean("Hidden", me.flag(Resident.HIDDEN));
    }

    void load(CompoundTag t) {
        reset();
        if (!t.contains("HomeX")) return;
        home = new Vec3(t.getDouble("HomeX"), t.getDouble("HomeY"), t.getDouble("HomeZ"));
        homeYaw = t.getFloat("HomeYaw");
        settled = true;
        forced = t.getInt("Forced");
        me.flag(Resident.HIDDEN, t.getBoolean("Hidden"));
    }
}

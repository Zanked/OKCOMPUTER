package com.cityvehicles.rail;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.world.Network;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Рельсы в мире: поставить план, снять кусок, найти место для начала и конца. */
public final class Rails {
    /** Начало будущего пути. dir — куда он обязан идти (от уже лежащих рельс); −1 — свободно. */
    public record Start(net.minecraft.resources.ResourceKey<Level> dim, Vec3 at, int dir, int look) {}

    private static final Map<UUID, Start> SERVER = new HashMap<>(), CLIENT = new HashMap<>();
    private static boolean busy, dirty = true;
    private static BlockPos lastPos;
    private static int lastDrop;
    private static BlockPos whole;

    /** Сейчас сломают эту клетку и хотят убрать весь кусок. */
    static void whole(BlockPos p) { whole = p == null ? null : p.immutable(); }

    private static Map<UUID, Start> side(Level l) { return l.isClientSide ? CLIENT : SERVER; }

    public static Start start(Player p) {
        Start s = side(p.level()).get(p.getUUID());
        return s != null && s.dim == p.level().dimension() ? s : null;
    }

    /** Куда путь должен прийти: −1 — сам решит, иначе одно из восьми направлений (Shift + колесо). */
    private static final Map<UUID, Integer> SIDE_S = new HashMap<>(), SIDE_C = new HashMap<>();

    public static int into(Player p) { return (p.level().isClientSide ? SIDE_C : SIDE_S).getOrDefault(p.getUUID(), -1); }
    public static void into(Player p, int h) { (p.level().isClientSide ? SIDE_C : SIDE_S).put(p.getUUID(), Mth.clamp(h, -1, 7)); }

    static void start(Player p, Start s) {
        into(p, -1);
        if (s == null) side(p.level()).remove(p.getUUID());
        else side(p.level()).put(p.getUUID(), s);
    }

    public static void clear() {
        SERVER.clear();
        SIDE_S.clear();
        dirty = true;
        lastPos = null;
    }

    public static void changed() { dirty = true; }

    /** Линии метро пересчитываются один раз после всех правок, а не на каждый блок. */
    public static void tick(MinecraftServer s) { if (dirty) lines(s); }

    public static void lines(MinecraftServer s) {
        dirty = false;
        Network net = Network.get(s);
        for (ServerLevel lv : s.getAllLevels()) if (net.stops().stream().anyMatch(q -> q.metro && q.dim == lv.dimension())) RailData.get(lv).lines(lv, net);
        net.metroLines(s);
    }

    // ================================================================ выбор места
    /** Куски пути рядом: по блокам, поэтому одинаково на клиенте и на сервере. */
    static Collection<RailPiece> near(Level lv, Vec3 v, int r) {
        Map<Integer, RailPiece> o = new HashMap<>();
        BlockPos c = BlockPos.containing(v);
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -1, -r), c.offset(r, 1, r))) {
            BlockState s = lv.getBlockState(p);
            if (s.getBlock() instanceof RailBlock && s.getValue(RailBlock.DRAWS) && lv.getBlockEntity(p) instanceof RailBlockEntity be) for (RailPiece q : be.pieces()) o.put(q.id, q);
        }
        return o.values();
    }

    /** Место под прицелом: свободный конец рельс рядом, стык на прямом пути или середина клетки. */
    public record Node(Vec3 at, int out, boolean open) {}

    public static Node node(Level lv, BlockPos hit, Direction face, int look) {
        BlockState s = lv.getBlockState(hit);
        boolean rail = s.getBlock() instanceof RailBlock;
        BlockPos cell = rail || s.canBeReplaced() || RailPlan.weed(lv, hit, s) ? hit : hit.relative(face);
        Vec3 v = Vec3.atBottomCenterOf(cell);
        Collection<RailPiece> all = near(lv, v, 6);
        Node best = null;
        double d = rail ? 3.2 : 1.8;
        for (RailPiece p : all) for (int e = 0; e < 2; e++) {
            Vec3 at = e == 0 ? p.a : p.b;
            int out = e == 0 ? RailPlan.heading(-p.ax, -p.az) : RailPlan.heading(p.bx, p.bz);
            if (out < 0 || Math.abs(at.y - Math.round(at.y)) > 1e-3) continue;
            boolean open = true;
            Vec3 o = RailPlan.dir(out);
            for (RailPiece q : all) if (q != p && (q.a.distanceToSqr(at) < 1e-3 && q.ax * o.x + q.az * o.z > 0.9 || q.b.distanceToSqr(at) < 1e-3 && -q.bx * o.x - q.bz * o.z > 0.9)) open = false;
            double far = Math.hypot(at.x - v.x, at.z - v.z) + (open ? 0 : 0.6);
            if (far >= d || Math.abs(at.y - v.y) > 1.1 || !open && !rail) continue;
            d = far;
            best = new Node(at, open || o.dot(RailPlan.dir(look)) >= 0 ? out : out + 4 & 7, open);
        }
        return best != null ? best : new Node(v, -1, false);
    }

    /** План от начала до места под прицелом: лучший путь, а если ему мешают блоки — следующий, который ложится. */
    public static RailPlan plan(Level lv, Start s, Node to, int look, int into) {
        List<RailPlan> all = new ArrayList<>();
        if (to.out < 0) all.addAll(RailPlan.make(s.at, s.dir, s.look, to.at, into, look));
        else for (int k = to.open ? 1 : 0; k < 2; k++) all.addAll(RailPlan.make(s.at, s.dir, s.look, to.at, k == 0 ? to.out : to.out + 4 & 7, look));
        if (to.out >= 0 && !to.open) all.sort((a, b) -> Double.compare(a.length, b.length));
        RailPlan first = null;
        for (RailPlan r : all) {
            if (r.check(lv).error == null) return r;
            if (first == null || !"blocked".equals(first.error) && "blocked".equals(r.error)) first = r;
        }
        return first;
    }

    /** Всё, что лежит вместе с рельсами в этой клетке: по блокам, для подсветки. */
    public static Collection<RailPiece> run(Level lv, BlockPos pos) {
        Map<Integer, RailPiece> o = new java.util.LinkedHashMap<>();
        java.util.ArrayDeque<RailPiece> q = new java.util.ArrayDeque<>();
        for (RailPiece p : near(lv, Vec3.atBottomCenterOf(pos), 5)) if (p.cells().containsKey(pos)) q.add(p);
        while (!q.isEmpty() && o.size() < 120) {
            RailPiece p = q.poll();
            if (o.put(p.id, p) != null) continue;
            for (Vec3 e : new Vec3[]{p.a, p.b}) for (RailPiece n : near(lv, e, 4)) if (!o.containsKey(n.id) && p.mate(n)) q.add(n);
        }
        return o.values();
    }

    // ================================================================ постановка и снятие
    public static void place(ServerLevel lv, RailPlan plan) {
        RailData data = RailData.get(lv);
        Set<BlockPos> cells = new LinkedHashSet<>();
        int run = data.next();
        for (RailPiece p : plan.pieces) cells.addAll(data.add(p, run).cells().keySet());
        for (BlockPos c : cells) if (RailPlan.weed(lv, c, lv.getBlockState(c))) lv.destroyBlock(c, true);
        refresh(lv, data, cells);
        dirty = true;
    }

    /** Приводит клетки к тому, что записано: высота, кто рисует, а лишние убирает. */
    private static void refresh(ServerLevel lv, RailData data, Set<BlockPos> cells) {
        busy = true;
        try {
            for (BlockPos c : cells) {
                List<RailPiece> here = data.at(c), draws = new ArrayList<>();
                BlockState now = lv.getBlockState(c);
                if (here.isEmpty()) {
                    if (now.getBlock() instanceof RailBlock) lv.setBlock(c, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    continue;
                }
                float y = 0;
                for (RailPiece p : here) {
                    y = Math.max(y, p.cells().get(c) - c.getY());
                    if (p.carriers().contains(c)) draws.add(p);
                }
                BlockState want = CityVehicles.RAIL.get().defaultBlockState().setValue(RailBlock.RISE, Mth.clamp(Math.round(y * 16), 0, 15)).setValue(RailBlock.DRAWS, !draws.isEmpty());
                if (now != want) lv.setBlock(c, want, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                if (draws.isEmpty()) lv.removeBlockEntity(c);
                else if (lv.getBlockEntity(c) instanceof RailBlockEntity be) be.set(draws);
            }
        } finally {
            busy = false;
        }
    }

    /** Клетку сломали: снимаем все куски, которые через неё идут. */
    static void broken(ServerLevel lv, BlockPos pos) {
        if (busy) return;
        RailData data = RailData.get(lv);
        Collection<RailPiece> gone = data.at(pos);
        if (gone.isEmpty()) return;
        if (pos.equals(whole)) {                                             // Shift: весь кусок, который положили за раз
            Set<RailPiece> all = new LinkedHashSet<>();
            for (RailPiece p : gone) all.addAll(data.run(p));
            gone = all;
            whole = null;
        }
        Set<BlockPos> cells = new HashSet<>();
        lastPos = pos.immutable();
        lastDrop = 0;
        for (RailPiece p : gone) {
            lastDrop += p.items;
            data.remove(p);
            cells.addAll(p.cells().keySet());
        }
        cells.remove(pos);
        refresh(lv, data, cells);
        dirty = true;
    }

    /** Сколько рельс вернуть за клетку: её только что сняли или вот-вот снимут (взрыв). */
    static int drops(ServerLevel lv, BlockPos pos) {
        if (pos.equals(lastPos)) {
            lastPos = null;
            return lastDrop;
        }
        int n = 0;
        for (RailPiece p : RailData.get(lv).at(pos)) n += p.items;
        return n;
    }

    private Rails() {}
}

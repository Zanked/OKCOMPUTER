package com.marshrut.rail;

import com.marshrut.Marshrut;
import com.marshrut.world.Network;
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
    /** Начало будущего пути. dir — куда он обязан идти (от уже лежащих рельс); null — свободно. */
    public record Start(net.minecraft.resources.ResourceKey<Level> dim, Vec3 at, Direction dir, Direction look) {}

    private static final Map<UUID, Start> SERVER = new HashMap<>(), CLIENT = new HashMap<>();
    private static boolean busy, dirty = true;
    private static BlockPos lastPos;
    private static int lastDrop;

    private static Map<UUID, Start> side(Level l) { return l.isClientSide ? CLIENT : SERVER; }

    public static Start start(Player p) {
        Start s = side(p.level()).get(p.getUUID());
        return s != null && s.dim == p.level().dimension() ? s : null;
    }

    static void start(Player p, Start s) {
        if (s == null) side(p.level()).remove(p.getUUID());
        else side(p.level()).put(p.getUUID(), s);
    }

    public static void clear() {
        SERVER.clear();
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

    private static Direction cardinal(double x, double z) { return Math.abs(x) > 0.999 ? x > 0 ? Direction.EAST : Direction.WEST : Math.abs(z) > 0.999 ? z > 0 ? Direction.SOUTH : Direction.NORTH : null; }

    /** Место под прицелом: свободный конец рельс рядом, стык на прямом пути или середина клетки. */
    public record Node(Vec3 at, Direction out, boolean open) {}

    public static Node node(Level lv, BlockPos hit, Direction face, Direction look) {
        BlockState s = lv.getBlockState(hit);
        boolean rail = s.getBlock() instanceof RailBlock;
        BlockPos cell = rail || s.canBeReplaced() || RailPlan.weed(lv, hit, s) ? hit : hit.relative(face);
        Vec3 v = Vec3.atBottomCenterOf(cell);
        Collection<RailPiece> all = near(lv, v, 6);
        Node best = null;
        double d = rail ? 3.2 : 1.8;
        for (RailPiece p : all) for (int e = 0; e < 2; e++) {
            Vec3 at = e == 0 ? p.a : p.b;
            Direction out = e == 0 ? cardinal(-p.ax, -p.az) : cardinal(p.bx, p.bz);
            if (out == null || Math.abs(at.y - Math.round(at.y)) > 1e-3) continue;
            boolean open = true;
            for (RailPiece q : all) if (q != p && (q.a.distanceToSqr(at) < 1e-3 && q.ax * out.getStepX() + q.az * out.getStepZ() > 0.9 || q.b.distanceToSqr(at) < 1e-3 && -q.bx * out.getStepX() - q.bz * out.getStepZ() > 0.9)) open = false;
            double far = Math.hypot(at.x - v.x, at.z - v.z) + (open ? 0 : 0.6);
            if (far >= d || Math.abs(at.y - v.y) > 1.1 || !open && !rail) continue;
            d = far;
            best = new Node(at, open || out == look || out.getAxis() != look.getAxis() ? out : out.getOpposite(), open);
        }
        return best != null ? best : new Node(v, null, false);
    }

    /** План от начала до места под прицелом. */
    public static RailPlan plan(Level lv, Start s, Node to, Direction look) {
        RailPlan best = null;
        Direction[] into = to.out == null ? new Direction[]{null} : to.open ? new Direction[]{to.out.getOpposite()} : new Direction[]{to.out, to.out.getOpposite()};
        for (Direction d : into) {
            RailPlan r = RailPlan.make(s.at, s.dir, s.look, to.at, d, look);
            if (best == null || best.error != null && r.error == null || r.error == null && r.length < best.length) best = r;
        }
        return best.check(lv);
    }

    // ================================================================ постановка и снятие
    public static void place(ServerLevel lv, RailPlan plan) {
        RailData data = RailData.get(lv);
        Set<BlockPos> cells = new LinkedHashSet<>();
        for (RailPiece p : plan.pieces) cells.addAll(data.add(p).cells().keySet());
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
                BlockState want = Marshrut.RAIL.get().defaultBlockState().setValue(RailBlock.RISE, Mth.clamp(Math.round(y * 16), 0, 15)).setValue(RailBlock.DRAWS, !draws.isEmpty());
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
        List<RailPiece> gone = data.at(pos);
        if (gone.isEmpty()) return;
        Set<BlockPos> cells = new HashSet<>();
        lastPos = pos.immutable();
        lastDrop = 0;
        for (RailPiece p : gone) {
            lastDrop += p.items;
            data.remove(p);
            for (BlockPos c : p.cells().keySet()) if (lv.isLoaded(c)) cells.add(c);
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

package com.cityvehicles.shots;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.block.StopSignBlockEntity;
import com.cityvehicles.block.TallBlock;
import com.cityvehicles.rail.RailBlock;
import com.cityvehicles.rail.RailData;
import com.cityvehicles.rail.RailPiece;
import com.cityvehicles.world.Network;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Ветка метро для проверки: станция под небом, поворот, мост, туннель со станцией, сдвиг вбок и конечная. */
final class Subway {
    final ServerLevel lv;
    final BlockPos o, a, b, c, kiosk;
    /** Узлы пути: куда нажимает игрок и в какую сторону смотрит. */
    static final int[][] NODES = {{-30, 0, 20, -90}, {30, 0, 20, -90}, {54, 0, 44, 0}, {54, 6, 72, 0}, {54, 6, 92, 0}, {54, 0, 120, 0}, {54, 0, 230, 0}, {60, 0, 262, 0}, {60, 0, 330, 0}, {60, 0, 400, 0}, {60, 0, 440, 0}};

    Subway(ServerLevel lv, BlockPos o) {
        this.lv = lv;
        this.o = o;
        a = o.offset(0, 1, 24);
        b = o.offset(49, 1, 200);
        c = o.offset(55, 1, 422);
        kiosk = o.offset(-6, 1, 24);
    }

    Vec3 at(int[] n) { return new Vec3(o.getX() + n[0] + 0.5, o.getY() + n[1], o.getZ() + n[2] + 0.5); }

    void set(int x, int y, int z, Block bl) { lv.setBlock(o.offset(x, y, z), bl.defaultBlockState(), 2); }

    void ground() {
        for (int z = 44; z <= 120; z++) {
            int h = z < 72 ? (z - 44) * 6 / 28 : z < 92 ? 6 : (120 - z) * 6 / 28;
            for (int x = 52; x <= 56; x++) if (h > 0) {
                set(x, h - 1, z, Blocks.STONE_BRICKS);
                if (z % 12 < 2 && x % 4 == 0) for (int y = 0; y < h - 1; y++) set(x, y, z, Blocks.STONE_BRICKS);
            }
        }
        java.util.Random r = new java.util.Random(3);
        for (int i = 0; i < 46; i++) {
            int x = r.nextInt(120) - 34, z = r.nextInt(100) - 20;
            if (z > 10 && z < 34 && x < 60 || x > 24 && x < 64 && z > 10) continue;
            int h = 4 + r.nextInt(3);
            for (int y = 0; y < h; y++) set(x, y, z, Blocks.OAK_LOG);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = -1; dy <= 2; dy++) if (Math.abs(dx) + Math.abs(dz) + Math.max(0, dy) < 4 && lv.getBlockState(o.offset(x + dx, h + dy, z + dz)).isAir())
                lv.setBlock(o.offset(x + dx, h + dy, z + dz), Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), 2);
        }
    }

    void stations() {
        for (int x = -16; x <= 14; x++) for (int z = 22; z <= 27; z++) set(x, 0, z, z == 22 ? Blocks.YELLOW_TERRACOTTA : Blocks.SMOOTH_STONE);
        for (int x = -16; x <= 14; x++) for (int y = 1; y < 5; y++) set(x, y, 28, y == 2 || y == 3 ? x % 5 == 0 ? Blocks.WHITE_CONCRETE : Blocks.GLASS : Blocks.WHITE_CONCRETE);
        for (int x = -16; x <= 14; x++) for (int z = 23; z <= 28; z++) set(x, 5, z, x % 6 == 0 && z == 25 ? Blocks.SEA_LANTERN : Blocks.WHITE_CONCRETE);
        put(a, CityVehicles.METRO_SIGN.get(), Direction.NORTH);
        put(kiosk, CityVehicles.METRO_KIOSK.get(), Direction.NORTH);
    }

    /** Туннель вокруг уже лежащих рельсов. */
    void tunnel() {
        Set<BlockPos> in = new HashSet<>(), out = new HashSet<>();
        for (RailPiece p : RailData.get(lv).pieces()) if (p.a.z - o.getZ() > 124) for (int i = 0; i <= 8; i++) {
            Vec3 v = p.at(i / 8.0), d = p.dir(i / 8.0);
            for (double k = -4.4; k <= 4.4; k += 0.4) {
                BlockPos q = BlockPos.containing(v.x - d.z * k, o.getY(), v.z + d.x * k);
                if (Math.abs(k) <= 2.4) in.add(q);
                else out.add(q);
            }
        }
        for (BlockPos st : new BlockPos[]{b, c}) for (int x = -3; x <= 3; x++) for (int z = -15; z <= 15; z++) {
            BlockPos q = new BlockPos(st.getX() + x, o.getY(), st.getZ() + z);
            in.add(q);
            out.add(q.offset(-1, 0, 0));
            out.add(q.offset(0, 0, 1));
            out.add(q.offset(0, 0, -1));
        }
        for (BlockPos q : out) if (!in.contains(q)) for (int y = -1; y < 6; y++) if (!(lv.getBlockState(q.above(y)).getBlock() instanceof RailBlock)) lv.setBlock(q.above(y), (y == 2 ? Blocks.CYAN_TERRACOTTA : Blocks.LIGHT_GRAY_CONCRETE).defaultBlockState(), 2);
        for (BlockPos q : in) lv.setBlock(q.above(5), ((q.getZ() - o.getZ()) % 9 == 0 && Math.floorMod(q.getX() - o.getX(), 4) == 2 ? Blocks.SEA_LANTERN : Blocks.GRAY_CONCRETE).defaultBlockState(), 2);
        for (BlockPos st : new BlockPos[]{b, c}) for (int x = -3; x <= 2; x++) for (int z = -15; z <= 15; z++) {
            BlockPos q = new BlockPos(st.getX() + x, o.getY(), st.getZ() + z);
            if (!(lv.getBlockState(q).getBlock() instanceof RailBlock)) lv.setBlock(q, (x == 2 ? Blocks.YELLOW_TERRACOTTA : Blocks.SMOOTH_STONE).defaultBlockState(), 2);
        }
        put(b, CityVehicles.METRO_SIGN.get(), Direction.EAST);
        put(c, CityVehicles.METRO_SIGN.get(), Direction.EAST);
    }

    void put(BlockPos p, Block bl, Direction f) {
        var st = bl.defaultBlockState().setValue(TallBlock.FACING, f);
        lv.setBlock(p, st, 3);
        bl.setPlacedBy(lv, p, st, null, net.minecraft.world.item.ItemStack.EMPTY);
    }

    StopSignBlockEntity sign(BlockPos p) { return lv.getBlockEntity(p) instanceof StopSignBlockEntity be ? be : null; }
    Network net() { return Network.get(lv.getServer()); }
    void name(BlockPos p, String s, int color, int number) { net().edit(lv.getServer(), net().adopt(lv, sign(p)), s, color, number); }

    private final java.util.Map<BlockPos, Integer> ids = new java.util.concurrent.ConcurrentHashMap<>();
    int id(BlockPos p) { return ids.computeIfAbsent(p, q -> sign(q).stopId()); }
}

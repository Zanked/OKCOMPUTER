package com.cityvehicles.shots;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.block.StopSignBlock;
import com.cityvehicles.block.StopSignBlockEntity;
import com.cityvehicles.block.TallBlock;
import com.cityvehicles.world.Network;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Улица для проверки: дорога буквой Г, потом длинный прямой кусок, деревья и домики. */
final class Scene {
    final ServerLevel lv;
    final BlockPos o;
    final int far;
    final BlockPos a, b, c, kiosk;

    Scene(ServerLevel lv, BlockPos o, int far) {
        this.lv = lv;
        this.o = o;
        this.far = far;
        a = o.offset(0, 0, 13);
        b = o.offset(84, 0, 60);
        c = o.offset(84, 0, 60 + far);
        kiosk = o.offset(-4, 0, 14);
    }

    private void flat(int x0, int z0, int x1, int z1, Block bl) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) lv.setBlock(o.offset(x, -1, z), bl.defaultBlockState(), 2);
    }

    void build() {
        flat(-40, 4, 94, 12, Blocks.GRAY_CONCRETE);
        flat(86, 4, 94, 60 + far + 36, Blocks.GRAY_CONCRETE);
        flat(-40, 13, 85, 15, Blocks.SMOOTH_STONE);
        flat(83, 13, 85, 60 + far + 36, Blocks.SMOOTH_STONE);
        for (int x = -40; x < 84; x++) if (x % 4 < 2) lv.setBlock(o.offset(x, -1, 8), Blocks.WHITE_CONCRETE.defaultBlockState(), 2);
        for (int z = 14; z < 60 + far + 36; z++) if (z % 4 < 2) lv.setBlock(o.offset(90, -1, z), Blocks.WHITE_CONCRETE.defaultBlockState(), 2);
        Random r = new Random(5);
        for (int i = 0; i < 70 + far / 6; i++) {
            boolean one = i % 3 != 0;
            int x = one ? r.nextInt(110) - 36 : r.nextBoolean() ? 100 + r.nextInt(16) : 64 + r.nextInt(14), z = one ? (r.nextBoolean() ? -4 - r.nextInt(14) : 21 + r.nextInt(12)) : 26 + r.nextInt(60 + far);
            if (one && x > 76 && z > 0) continue;
            if (i % 6 == 1) house(x, z, r);
            else tree(x, z, 4 + r.nextInt(3));
        }
        put(a, CityVehicles.STOP_SIGN.get(), Direction.NORTH);
        put(b, CityVehicles.STOP_SIGN.get(), Direction.EAST);
        put(c, CityVehicles.STOP_SIGN.get(), Direction.EAST);
        put(kiosk, CityVehicles.KIOSK.get(), Direction.NORTH);
        for (BlockPos p : List.of(a, b, c)) id(p);
    }

    private void tree(int x, int z, int h) {
        for (int y = 0; y < h; y++) lv.setBlock(o.offset(x, y, z), Blocks.OAK_LOG.defaultBlockState(), 2);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = -1; dy <= 2; dy++)
            if (Math.abs(dx) + Math.abs(dz) + Math.max(0, dy) < 4 && lv.getBlockState(o.offset(x + dx, h + dy, z + dz)).isAir()) lv.setBlock(o.offset(x + dx, h + dy, z + dz), Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), 2);
    }

    private void house(int x, int z, Random r) {
        Block w = new Block[]{Blocks.WHITE_TERRACOTTA, Blocks.PINK_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.LIGHT_BLUE_TERRACOTTA}[r.nextInt(4)];
        for (int dx = 0; dx < 6; dx++) for (int dz = 0; dz < 6; dz++) for (int y = 0; y < 5; y++) {
            boolean wall = dx == 0 || dz == 0 || dx == 5 || dz == 5;
            if (y == 4) lv.setBlock(o.offset(x + dx, y, z + dz), Blocks.BRICKS.defaultBlockState(), 2);
            else if (wall) lv.setBlock(o.offset(x + dx, y, z + dz), (y == 1 || y == 2) && (dx == 2 || dx == 3 || dz == 2 || dz == 3) ? Blocks.GLASS.defaultBlockState() : w.defaultBlockState(), 2);
        }
    }

    void put(BlockPos p, Block bl, Direction f) {
        var st = bl.defaultBlockState().setValue(TallBlock.FACING, f);
        lv.setBlock(p, st, 3);
        bl.setPlacedBy(lv, p, st, null, net.minecraft.world.item.ItemStack.EMPTY);
    }

    StopSignBlockEntity sign(BlockPos p) { return lv.getBlockEntity(p) instanceof StopSignBlockEntity be ? be : null; }

    Network net() { return Network.get(lv.getServer()); }

    void name(BlockPos p, String s, int color) { net().edit(lv.getServer(), net().adopt(lv, sign(p)), s, color, 0); }

    private final java.util.Map<BlockPos, Integer> ids = new java.util.concurrent.ConcurrentHashMap<>();

    /** Номер остановки; запоминается, потому что из потока картинки блок сервера не прочитать. */
    int id(BlockPos p) { return ids.computeIfAbsent(p, q -> sign(q).stopId()); }

    private static void line(List<Vec3> l, Vec3 a, Vec3 b, double step) {
        int n = (int) Math.ceil(a.distanceTo(b) / step);
        for (int i = 0; i <= n; i++) l.add(a.lerp(b, i / (double) n));
    }

    private Vec3 at(double x, double z) { return new Vec3(o.getX() + x + 0.5, o.getY(), o.getZ() + z + 0.5); }

    /** Как идёт игрок: от знака на дорогу, по полосе, в конце — к знаку на тротуар. */
    List<Vec3> walkAB(double step) {
        List<Vec3> l = new ArrayList<>();
        line(l, at(0, 12), at(3, 10), step);
        line(l, at(3, 10), at(88, 10), step);
        line(l, at(88, 10), at(88, 61), step);
        line(l, at(88, 61), at(86, 61), step);
        return l;
    }

    List<Vec3> walkBC(double step) {
        List<Vec3> l = new ArrayList<>();
        line(l, at(86, 61), at(88, 63), step);
        line(l, at(88, 63), at(88, 60 + far - 2), step);
        line(l, at(88, 60 + far - 2), at(85, 60 + far - 1), step);
        return l;
    }
}

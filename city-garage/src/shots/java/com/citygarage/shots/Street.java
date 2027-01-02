package com.citygarage.shots;

import com.citygarage.CityGarage;
import com.citygarage.entity.CarEntity;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Улица для проверки: длинная дорога вдоль z, домики, ступеньки, стена, вода. */
final class Street {
    final ServerLevel lv;
    final BlockPos o;

    Street(ServerLevel lv, BlockPos o) {
        this.lv = lv;
        this.o = o;
    }

    void fill(int x0, int y0, int z0, int x1, int y1, int z1, Block b) { for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) lv.setBlock(o.offset(x, y, z), b.defaultBlockState(), 2); }

    void build() {
        fill(-14, -1, -20, 13, -1, 260, Blocks.GRAY_CONCRETE);
        for (int z = -20; z < 260; z++) if (z % 5 < 3) for (int x = -1; x <= 0; x++) lv.setBlock(o.offset(x, -1, z), Blocks.WHITE_CONCRETE.defaultBlockState(), 2);
        fill(-19, -1, -20, -15, -1, 260, Blocks.SMOOTH_STONE);
        fill(14, -1, -20, 18, -1, 260, Blocks.SMOOTH_STONE);
        Random r = new Random(3);
        for (int z = -16; z < 240; z += 12) {
            house(-28, z, r);
            house(20, z + 3, r);
        }
        // горка: три ступени по блоку и спуск, потом плиты
        fill(4, 0, 60, 10, 0, 80, Blocks.SMOOTH_STONE);
        fill(4, 1, 64, 10, 1, 80, Blocks.SMOOTH_STONE);
        fill(4, 2, 68, 10, 2, 76, Blocks.SMOOTH_STONE);
    }

    private void house(int x, int z, Random r) {
        Block w = new Block[]{Blocks.WHITE_TERRACOTTA, Blocks.PINK_TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.LIGHT_BLUE_TERRACOTTA}[r.nextInt(4)];
        int h = 5 + r.nextInt(3) * 3;
        for (int dx = 0; dx < 8; dx++) for (int dz = 0; dz < 9; dz++) for (int y = 0; y <= h; y++) {
            boolean wall = dx == 0 || dz == 0 || dx == 7 || dz == 8;
            if (y == h) lv.setBlock(o.offset(x + dx, y, z + dz), Blocks.BRICKS.defaultBlockState(), 2);
            else if (wall) lv.setBlock(o.offset(x + dx, y, z + dz), y % 3 != 0 && (dz % 3 == 1 || dx % 3 == 1) ? Blocks.GLASS.defaultBlockState() : w.defaultBlockState(), 2);
        }
    }

    CarEntity car(double x, double y, double z, float yaw) { return car(com.citygarage.Kind.BUMBLEBEE, x, y, z, yaw); }

    CarEntity car(com.citygarage.Kind kind, double x, double y, double z, float yaw) {
        CarEntity c = new CarEntity(kind.type(), lv);
        c.place(o.getX() + x, o.getY() + y, o.getZ() + z, yaw);
        lv.addFreshEntity(c);
        return c;
    }
}

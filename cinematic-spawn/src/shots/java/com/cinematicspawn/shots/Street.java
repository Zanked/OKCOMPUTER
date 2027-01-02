package com.cinematicspawn.shots;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

/** Кусочек города для проверки: дорога, тротуары, дома, фонари. */
final class Street {
    private static final Block[] WALL = {Blocks.TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.CYAN_TERRACOTTA, Blocks.LIGHT_GRAY_CONCRETE, Blocks.BRICKS, Blocks.YELLOW_TERRACOTTA};

    static void street(ServerLevel lv, BlockPos o) {
        for (int x = -34; x <= 34; x++) for (int z = -30; z <= 30; z++) {
            boolean road = Math.abs(z) <= 3 || Math.abs(x + 26) <= 2, line = z == 0 && Math.floorMod(x, 5) < 3 && Math.abs(x + 26) > 2;
            put(lv, o, x, -1, z, line ? Blocks.WHITE_CONCRETE : road ? Blocks.GRAY_CONCRETE : (x + z) % 2 == 0 ? Blocks.SMOOTH_STONE : Blocks.POLISHED_ANDESITE);
            for (int y = 0; y < 14; y++) if (!lv.getBlockState(o.offset(x, y, z)).isAir()) put(lv, o, x, y, z, Blocks.AIR);
        }
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 6; i++) {
            int x0 = -22 + i * 9, h = 6 + (i * 5 + s * 3 & 7), z0 = s > 0 ? 9 : -17;
            Block w = WALL[(i * 2 + (s > 0 ? 1 : 4)) % WALL.length];
            for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) for (int y = 0; y <= h; y++) {
                boolean side = x == 0 || x == 7 || z == 0 || z == 7;
                if (!side && y != h) continue;
                boolean win = side && y % 3 == 1 && (x % 7 != 0 ? x % 3 != 0 : z % 3 != 0) && y < h;
                put(lv, o, x0 + x, y, z0 + z, y == h ? Blocks.LIGHT_GRAY_CONCRETE : win ? Blocks.LIGHT_BLUE_STAINED_GLASS : w);
            }
        }
        for (int x = -20; x <= 30; x += 10) for (int s = -1; s <= 1; s += 2) {
            for (int y = 0; y < 4; y++) put(lv, o, x, y, s * 7, Blocks.IRON_BARS);
            put(lv, o, x, 4, s * 7, Blocks.SEA_LANTERN);
        }
        // комната с кроватью
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) for (int y = 0; y <= 4; y++) put(lv, o, 40 + x, y, z, x == 0 || x == 6 || z == 0 || z == 6 || y == 4 ? Blocks.WHITE_CONCRETE : Blocks.AIR);
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) put(lv, o, 40 + x, -1, z, Blocks.CYAN_TERRACOTTA);
        put(lv, o, 43, 3, 3, Blocks.SEA_LANTERN);
        BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
        lv.setBlock(o.offset(42, 0, 2), bed.setValue(BedBlock.PART, BedPart.FOOT), 2);
        lv.setBlock(o.offset(42, 0, 1), bed.setValue(BedBlock.PART, BedPart.HEAD), 2);
    }

    private static void put(ServerLevel lv, BlockPos o, int x, int y, int z, Block b) { lv.setBlock(o.offset(x, y, z), b.defaultBlockState(), 2); }
}

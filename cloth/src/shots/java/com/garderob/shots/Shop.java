package com.garderob.shots;

import com.garderob.Garderob;
import com.garderob.block.WideBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Магазин для проверки: комната, прилавок, две вешалки, зеркало. */
final class Shop {
    final ServerLevel lv;
    final BlockPos o, counter, rack, rack2, mirror;

    Shop(ServerLevel lv, BlockPos o) {
        this.lv = lv;
        this.o = o;
        counter = o.offset(0, 0, -3);
        rack = o.offset(-5, 0, -1);
        rack2 = o.offset(-5, 0, 3);
        mirror = o.offset(5, 0, 0);
    }

    void fill(int x0, int y0, int z0, int x1, int y1, int z1, Block b) { for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) lv.setBlock(o.offset(x, y, z), b.defaultBlockState(), 2); }

    void build() {
        fill(-20, -1, -20, 40, -1, 40, Blocks.SMOOTH_STONE);
        fill(-7, 0, -7, 7, 5, 7, Blocks.WHITE_TERRACOTTA);
        fill(-6, 0, -6, 6, 4, 6, Blocks.AIR);
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) lv.setBlock(o.offset(x, -1, z), ((x + z & 1) == 0 ? Blocks.POLISHED_DIORITE : Blocks.POLISHED_GRANITE).defaultBlockState(), 2);
        for (int x = -4; x <= 4; x += 4) for (int z = -4; z <= 4; z += 4) lv.setBlock(o.offset(x, 5, z), Blocks.SEA_LANTERN.defaultBlockState(), 3);
        fill(-1, 0, 7, 1, 2, 7, Blocks.AIR);
        put(Garderob.COUNTER.get(), counter, Direction.SOUTH);
        put(Garderob.RACK.get(), rack, Direction.EAST);
        put(Garderob.RACK.get(), rack2, Direction.EAST);
        put(Garderob.MIRROR.get(), mirror, Direction.WEST);
    }

    void put(WideBlock b, BlockPos p, Direction f) {
        BlockState s = b.defaultBlockState().setValue(WideBlock.FACING, f);
        lv.setBlock(p, s, 3);
        b.setPlacedBy(lv, p, s, null, ItemStack.EMPTY);
    }
}

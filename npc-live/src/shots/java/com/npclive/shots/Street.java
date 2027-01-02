package com.npclive.shots;

import com.npclive.entity.Resident;
import com.npclive.look.Parts;
import com.npclive.net.Net;
import com.npclive.talk.Bio;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.Vec3;

/** Улица для проверки. */
final class Street {
    /** Улица: тротуар, дом с дверью, лавка из ступенек. */
    static void street(ServerLevel lv, BlockPos o) {
        for (int x = -24; x <= 24; x++) for (int z = -12; z <= 24; z++) {
            lv.setBlock(o.offset(x, -1, z), (z > 7 ? Blocks.GRAY_CONCRETE : (x + z) % 2 == 0 ? Blocks.SMOOTH_STONE : Blocks.POLISHED_ANDESITE).defaultBlockState(), 2);
            for (int y = 0; y < 8; y++) lv.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        }
        for (int x = -6; x <= 6; x++) for (int z = -9; z <= -2; z++) for (int y = 0; y <= 4; y++) {
            boolean wall = x == -6 || x == 6 || z == -9 || z == -2 || y == 4;
            if (wall) lv.setBlock(o.offset(x, y, z), (y == 4 ? Blocks.WHITE_CONCRETE : (x + y) % 5 == 0 ? Blocks.CYAN_TERRACOTTA : Blocks.TERRACOTTA).defaultBlockState(), 2);
            else lv.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        }
        for (int i = 0; i < 2; i++) lv.setBlock(o.offset(0, i, -2), Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, i == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER), 2);
        for (int x : new int[]{-4, -3, 3, 4}) lv.setBlock(o.offset(x, 1, -2), Blocks.GLASS.defaultBlockState(), 2);
        for (int x = 3; x <= 5; x++) lv.setBlock(o.offset(x, 0, 1), Blocks.QUARTZ_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH), 2);
        lv.setBlock(o.offset(0, 2, -5), Blocks.SEA_LANTERN.defaultBlockState(), 2);
    }

    static Resident put(ServerPlayer p, String preset, double x, double y, double z, float yaw, java.util.function.Consumer<Bio> more) {
        Parts.Preset k = Parts.PRESETS.stream().filter(q -> q.id().equals(preset)).findFirst().orElseThrow();
        Bio b = Bio.preset(k, "", "");
        more.accept(b);
        return Net.place(p, new Vec3(x, y, z), yaw, b);
    }
}

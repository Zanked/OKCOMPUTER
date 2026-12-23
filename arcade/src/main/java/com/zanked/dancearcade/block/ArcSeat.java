package com.zanked.dancearcade.block;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Кто сейчас играет: за одним автоматом — один игрок, второй ждёт и видит подсказку. */
final class ArcSeat {
    private ArcSeat() {}

    /** Точка модели (вправо, вперёд от середины) — в мировые сдвиги. */
    static double[] turn(net.minecraft.core.Direction f, double x, double z) {
        return switch (f) {
            case NORTH -> new double[]{-x, -z};
            case EAST -> new double[]{z, -x};
            case WEST -> new double[]{-z, x};
            default -> new double[]{x, z};
        };
    }

    static boolean near(@Nullable Player p, BlockPos pos) {
        return p != null && !p.isRemoved() && p.isAlive() && p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0;
    }

    /** Свободно ли место для игрока; если нет — говорит, кем занято. */
    static boolean free(@Nullable Level level, BlockPos pos, @Nullable UUID active, Player player) {
        if (active == null || active.equals(player.getUUID()) || level == null) return true;
        Player other = level.getPlayerByUUID(active);
        if (!near(other, pos)) return true;
        player.displayClientMessage(Component.translatable("message.dancearcade.busy", other.getDisplayName()), true);
        return false;
    }
}

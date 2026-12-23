package com.zanked.dancearcade.shots;

import com.zanked.dancearcade.DanceArcadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.List;

/** Выделенный сервер для проверки: ставит автоматы рядом с вошедшим игроком. */
@Mod(value = "dancearcade_shots", dist = Dist.DEDICATED_SERVER)
public class ShotsServer {
    public static BlockPos at(BlockPos o, int i) { return o.offset(i * 3 - 6, 0, -6); }

    public ShotsServer(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            p.setGameMode(GameType.CREATIVE);
            p.server.getPlayerList().op(p.getGameProfile());
            BlockPos o = new BlockPos(8, p.serverLevel().getMinBuildHeight() + 4, 8);
            p.serverLevel().setDayTime(5000);
            var all = List.of(DanceArcadeMod.CLAW_MACHINE.get(), DanceArcadeMod.AIR_HOCKEY.get(), DanceArcadeMod.DUCK_PARTY.get(), DanceArcadeMod.KING_HAMMER.get(), DanceArcadeMod.DINO_DENTIST.get());
            for (int i = 0; i < all.size(); i++) p.serverLevel().setBlock(at(o, i), all.get(i).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH), 3);
            var shop = DanceArcadeMod.PRIZE_SHOP.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
            p.serverLevel().setBlock(at(o, 5), shop, 2);
            p.serverLevel().setBlock(at(o, 5).east(), shop.setValue(com.zanked.dancearcade.block.PrizeShopBlock.PART, com.zanked.dancearcade.block.PrizeShopBlock.Part.RIGHT), 2);
            p.teleportTo(o.getX() + 0.5, o.getY(), o.getZ() + 0.5);
        });
    }
}

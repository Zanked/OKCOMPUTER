package com.retrotech.shots;

import com.mojang.logging.LogUtils;
import com.retrotech.block.ComputerBlockEntity;
import com.retrotech.games.RetroGames;
import com.retrotech.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Серверная половина проверки «с друзьями»: каждому вошедшему — компьютер с диском «Бомберы» или «Кото-ралли». */
@Mod(value = "retrotech_shots", dist = Dist.DEDICATED_SERVER)
public class ShotsServer {
    public ShotsServer(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            ServerPlayer p = (ServerPlayer) e.getEntity();
            ServerLevel lv = p.serverLevel();
            boolean host = p.getGameProfile().getName().equals("Murzik");
            BlockPos pos = new BlockPos(host ? 0 : 6, -59, 3);
            lv.setBlock(pos.below(), Blocks.STRIPPED_CHERRY_WOOD.defaultBlockState(), 3);
            lv.setBlock(pos, ModBlocks.COMPUTERS.get(host ? 0 : 1).get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH), 3);
            if (lv.getBlockEntity(pos) instanceof ComputerBlockEntity be) be.setDisc(new ItemStack(("race".equals(System.getenv("SHOTS_GAME")) ? RetroGames.DISC_RACE : "tower".equals(System.getenv("SHOTS_GAME")) ? RetroGames.DISC_TOWER : RetroGames.DISC_BOMBERS).get()));
            p.server.getPlayerList().op(p.getGameProfile());
            p.setGameMode(GameType.CREATIVE);
            p.teleportTo(lv, pos.getX() + 0.5, -60, pos.getZ() - 1.8, 0, 4);
            LogUtils.getLogger().info("SHOTS server: {} sits at {}", p.getGameProfile().getName(), pos);
        });
    }
}

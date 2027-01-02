package com.citycoins.shots;

import com.citycoins.CityCoins;
import com.citycoins.block.TallBlock;
import com.citycoins.block.VendingBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Выделенный сервер для проверки: ставит автомат и банкомат рядом с вошедшим игроком и даёт денег. */
@Mod(value = "city_coins_shots", dist = Dist.DEDICATED_SERVER)
public class ShotsServer {
    public ShotsServer(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            var lv = p.serverLevel();
            lv.setDayTime(5000);
            BlockPos o = new BlockPos(8, lv.getMinBuildHeight() + 4, 8);
            BlockPos[] at = {o.offset(-2, 0, -3), o.offset(2, 0, -3), o.offset(-5, 0, -3)};
            for (int i = 0; i < 3; i++) {
                var st = (i != 1 ? CityCoins.VENDING.get(3).get() : CityCoins.ATMS.get(3).get()).defaultBlockState().setValue(TallBlock.FACING, Direction.SOUTH);
                lv.setBlock(at[i], st, 2);
                lv.setBlock(at[i].above(), st.setValue(TallBlock.HALF, DoubleBlockHalf.UPPER), 2);
            }
            if (lv.getBlockEntity(at[0]) instanceof VendingBlockEntity v) v.add(new ItemStack(Items.APPLE, 2), 150, p.getUUID());
            p.getInventory().add(new ItemStack(CityCoins.BILL_10.get(), 5));
            p.getInventory().add(new ItemStack(CityCoins.CARD_SAKURA.get()));
            p.teleportTo(o.getX() + 0.5, o.getY(), o.getZ() + 0.5);
        });
    }
}

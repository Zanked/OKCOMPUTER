package com.retrotech.delivery;

import com.retrotech.block.ParcelBlock;
import com.retrotech.registry.ModBlocks;
import com.retrotech.shop.Catalog;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Посылка-предмет: коробка нужного магазина с товарами внутри и именем получателя. */
public final class Parcels {
    public static final int SLOTS = 27;

    public static ItemStack make(Order o) {
        ItemStack box = new ItemStack(switch (o.shop) {
            case Order.TOOLS -> ModBlocks.PARCEL_TOOLS.get();
            case Order.GAMES -> ModBlocks.PARCEL_GAMES.get();
            default -> ModBlocks.PARCEL_FOOD.get();
        });
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack st : o.gift) if (items.size() < SLOTS - 1 && !st.isEmpty()) items.add(st.copy());
        for (int[] line : o.lines) {
            Catalog.Entry e = Catalog.get(line[0]);
            if (e == null) continue;
            int left = e.count() * line[1];
            while (left > 0 && items.size() < SLOTS - 1) {
                ItemStack s = new ItemStack(e.item());
                int n = Math.min(left, s.getMaxStackSize());
                s.setCount(n);
                left -= n;
                items.add(s);
            }
        }
        if (o.tip >= 0) items.add(new ItemStack(Items.COOKIE, 4));     // подарок от котика за чаевые
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Owner", o.owner);
        tag.putString("OwnerName", o.ownerName);
        tag.putBoolean("Gift", o.tip >= 0);
        if (o.isGift()) tag.putString("Sender", o.senderName);
        box.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return box;
    }

    public static void give(ServerPlayer p, ItemStack stack) {
        if (!p.getInventory().add(stack) && !stack.isEmpty()) p.drop(stack, false);
        p.containerMenu.broadcastChanges();
    }

    /** Ставит коробку рядом с компьютером (сверху или сбоку), иначе кладёт предметом. */
    public static void placeNear(ServerLevel level, BlockPos computer, ItemStack parcel) {
        level.getChunkAt(computer);   // догружаем чанк, если игрок далеко
        BlockPos[] spots = {computer.above(), computer.north(), computer.south(), computer.east(), computer.west(),
                computer.north().east(), computer.north().west(), computer.south().east(), computer.south().west(), computer.above(2)};
        for (BlockPos p : spots) {
            if (!level.getBlockState(p).canBeReplaced() || !level.getFluidState(p).isEmpty()) continue;
            if (!level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) continue;
            Block block = ((net.minecraft.world.item.BlockItem) parcel.getItem()).getBlock();
            BlockState state = block.defaultBlockState().setValue(ParcelBlock.FACING, Direction.from2DDataValue(level.random.nextInt(4)));
            if (!level.setBlock(p, state, Block.UPDATE_ALL)) continue;
            if (level.getBlockEntity(p) != null) {
                level.getBlockEntity(p).applyComponentsFromItemStack(parcel);
                level.getBlockEntity(p).setChanged();
            }
            level.playSound(null, p, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 0.8F, 1.1F);
            return;
        }
        ItemEntity e = new ItemEntity(level, computer.getX() + 0.5, computer.getY() + 1.2, computer.getZ() + 0.5, parcel);
        e.setDefaultPickUpDelay();
        level.addFreshEntity(e);
    }

    private Parcels() {}
}

package com.garderob.wear;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Вещь в руке: правая кнопка — надеть, а то, что было на этом месте, окажется в руке. */
public final class ClothItem extends Item {
    public final Cloth cloth;

    public ClothItem(Cloth cloth, Properties props) {
        super(props);
        this.cloth = cloth;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.success(s);
        return InteractionResultHolder.success(Wardrobe.put(p, s));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(cloth.setName().copy().withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("tip.garderob.wear").withStyle(ChatFormatting.DARK_GRAY));
    }
}

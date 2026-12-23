package com.retrotech.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Телефон-раскладушка: в руке — 3D-модель, по ПКМ поднимается к лицу, раскрывается и показывает свою ОС. */
public class PhoneItem extends Item {
    /** Расцветка, как у компьютеров: sakura, sky, honey, cream, mint. */
    public final String color;

    public PhoneItem(String color, Properties props) {
        super(props);
        this.color = color;
    }

    /** У каждого телефона свой номер — выдаёт сервер, когда телефон впервые оказался у игрока. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        if (!level.isClientSide && !stack.has(com.retrotech.registry.ModComponents.PHONE_ID.get())) {
            int id;
            do id = level.getRandom().nextInt(); while (id == 0);
            stack.set(com.retrotech.registry.ModComponents.PHONE_ID.get(), id);
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) com.retrotech.client.ClientAccess.openPhone(hand);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, ctx, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.retrotech.phone.hint").withStyle(ChatFormatting.GRAY));
    }
}

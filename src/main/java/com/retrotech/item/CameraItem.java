package com.retrotech.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * Фотоаппарат-лисичка: пока зажата ПКМ, поднят к глазу (видоискатель на весь экран), ЛКМ — снимок в полном
 * разрешении окна. Сам снимок делается на клиенте; серверу достаточно знать, что предмет «используется» —
 * так другие игроки видят, как фотоаппарат держат двумя руками у лица.
 */
public class CameraItem extends Item {
    /** Расцветка, как у телефонов: sakura, sky, honey, cream, mint. */
    public final String color;

    public CameraItem(String color, Properties props) {
        super(props);
        this.color = color;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, ctx, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.retrotech.camera.hint").withStyle(ChatFormatting.GRAY));
    }
}

package com.neonandwood.kit;

import com.neonandwood.NeonAndWood;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/** Набор вывесок: в меню пишешь слово и выбираешь стиль/цвет, ПКМ по стене или полу — слово встаёт целиком. */
public class SignKitItem extends Item {
    public SignKitItem(Properties props) {
        super(props);
    }

    public static SignText text(ItemStack stack) {
        return stack.getOrDefault(NeonAndWood.SIGN_TEXT.get(), SignText.DEFAULT);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) com.neonandwood.client.ClientHooks.openKit(hand);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        Level level = ctx.getLevel();
        if (player == null) return InteractionResult.PASS;
        SignText t = text(ctx.getItemInHand());
        if (player.isSecondaryUseActive() || t.letters() == 0) {
            if (level.isClientSide) com.neonandwood.client.ClientHooks.openKit(ctx.getHand());
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        BlockHitResult hit = new BlockHitResult(ctx.getClickLocation(), ctx.getClickedFace(), ctx.getClickedPos(), ctx.isInside());
        SignPlacer.Plan plan = SignPlacer.plan(level, player, hit, ctx.getItemInHand(), t);
        if (!plan.ok()) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("gui.neon_and_wood.kit.noroom").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide) {
            SignPlacer.place(level, player, plan);
            player.displayClientMessage(Component.translatable("gui.neon_and_wood.kit.placed", t.text()), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        SignText t = text(stack);
        if (t.letters() > 0) {
            tooltip.add(Component.literal("«" + t.text() + "» · ").withStyle(ChatFormatting.LIGHT_PURPLE)
                    .append(Component.translatable("gui.neon_and_wood.kit.style." + t.style()).withStyle(ChatFormatting.GRAY)));
        }
        tooltip.add(Component.translatable("item.neon_and_wood.sign_kit.desc").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.neon_and_wood.sign_kit.use").withStyle(ChatFormatting.DARK_GRAY));
    }
}

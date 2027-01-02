package com.neonandwood.sign;

import com.neonandwood.NeonAndWood;
import com.neonandwood.studio.Design;
import com.neonandwood.studio.Presets;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Мастерская вывесок: ПКМ по стене — повесить, Shift+ПКМ или в воздух — редактор, ПКМ по готовой вывеске — править её. */
public class SignStudioItem extends Item {
    public SignStudioItem(Properties props) {
        super(props);
    }

    public static Design design(ItemStack stack) {
        return stack.getOrDefault(NeonAndWood.DESIGN.get(), Presets.ALL.get("cafe"));
    }

    public static ItemStack of(Design d) {
        ItemStack s = new ItemStack(NeonAndWood.SIGN_STUDIO.get());
        s.set(NeonAndWood.DESIGN.get(), d);
        return s;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) com.neonandwood.client.ClientHooks.openStudio(hand, null);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        Level level = ctx.getLevel();
        if (player == null) return InteractionResult.PASS;
        BlockPos pos = ctx.getClickedPos();
        boolean onSign = level.getBlockEntity(pos) instanceof SignPanelBlockEntity;
        if (onSign || player.isSecondaryUseActive()) {
            if (level.isClientSide) com.neonandwood.client.ClientHooks.openStudio(ctx.getHand(), onSign ? pos : null);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        Design d = design(ctx.getItemInHand());
        SignPlacement.Plan plan = SignPlacement.plan(level, player, pos, ctx.getClickedFace(), d);
        if (plan == null || !plan.ok()) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable(plan == null && !ctx.getClickedFace().getAxis().isHorizontal()
                    ? "gui.neon_and_wood.studio.wall" : plan == null ? "gui.neon_and_wood.studio.blank" : "gui.neon_and_wood.studio.noroom").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide) {
            SignPlacement.place(level, player, plan, d);
            level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1F, 0.9F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Первая надпись дизайна — для подсказки. */
    public static String caption(Design d) {
        for (Design.Layer l : d.layers()) if (l instanceof Design.Text t && !t.text().isBlank()) return t.text();
        return "";
    }

    /** Во вкладке у каждой готовой вывески своё имя. */
    @Override
    public Component getName(ItemStack stack) {
        Design d = design(stack);
        String name = caption(d);
        if (!name.isEmpty()) return Component.translatable("item.neon_and_wood.sign_studio.named", name);
        for (Design.Layer l : d.layers()) if (l instanceof Design.Icon i) return Component.translatable("gui.neon_and_wood.studio.icon." + i.icon());
        return super.getName(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        Design d = design(stack);
        tooltip.add(Component.translatable("gui.neon_and_wood.studio.blocks", d.w(), d.h()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("item.neon_and_wood.sign_studio.desc").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.neon_and_wood.sign_studio.use").withStyle(ChatFormatting.DARK_GRAY));
    }
}

package com.neonandwood.paint;

import com.neonandwood.NeonAndWood;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.decoration.PaintingVariant;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * Ящик художника: в меню выбираешь любую картину (мода, обычные и из других модов), ПКМ по стене — вешаешь её.
 * В выживании на каждую тратится одна обычная картина из инвентаря.
 */
public class ArtistBoxItem extends Item {
    public static final ResourceLocation DEFAULT = ResourceLocation.fromNamespaceAndPath(NeonAndWood.MODID, "klimt_kiss");

    public ArtistBoxItem(Properties props) {
        super(props);
    }

    public static ResourceLocation choice(ItemStack stack) {
        return com.neonandwood.Legacy.painting(stack.getOrDefault(NeonAndWood.PAINTING_CHOICE.get(), DEFAULT));
    }

    public static Optional<Holder.Reference<PaintingVariant>> variant(Level level, ResourceLocation id) {
        return level.registryAccess().registryOrThrow(Registries.PAINTING_VARIANT).getHolder(ResourceKey.create(Registries.PAINTING_VARIANT, id));
    }

    /** Картина, которая повиснет на грани face блока clicked (или пусто, если грань не стена). */
    public static Optional<Painting> make(Level level, BlockPos clicked, Direction face, Holder<PaintingVariant> v) {
        if (!face.getAxis().isHorizontal()) return Optional.empty();
        return Optional.of(new Painting(level, clicked.relative(face), face, v));
    }

    private static int paintingSlot(Player player) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(Items.PAINTING)) return i;
        }
        return -1;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) com.neonandwood.client.ClientHooks.openBox(hand);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        Level level = ctx.getLevel();
        if (player == null) return InteractionResult.PASS;
        if (player.isSecondaryUseActive() || !ctx.getClickedFace().getAxis().isHorizontal()) {
            if (level.isClientSide) com.neonandwood.client.ClientHooks.openBox(ctx.getHand());
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        Optional<Holder.Reference<PaintingVariant>> v = variant(level, choice(ctx.getItemInHand()));
        if (v.isEmpty()) return InteractionResult.FAIL;
        Painting painting = make(level, ctx.getClickedPos(), ctx.getClickedFace(), v.get()).orElse(null);
        if (painting == null || !painting.survives()) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("gui.neon_and_wood.box.noroom").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        boolean creative = player.getAbilities().instabuild;
        int slot = creative ? -1 : paintingSlot(player);
        if (!creative && slot < 0) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("gui.neon_and_wood.box.need").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide) {
            if (!creative) player.getInventory().getItem(slot).shrink(1);
            painting.playPlacementSound();
            level.gameEvent(player, GameEvent.ENTITY_PLACE, painting.position());
            level.addFreshEntity(painting);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        ResourceLocation id = choice(stack);
        tooltip.add(Component.translatable(id.toLanguageKey("painting", "title")).withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("item.neon_and_wood.artist_box.desc").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.neon_and_wood.artist_box.use").withStyle(ChatFormatting.DARK_GRAY));
    }
}

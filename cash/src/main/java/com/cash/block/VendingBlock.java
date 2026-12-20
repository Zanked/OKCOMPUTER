package com.cash.block;

import com.cash.Cash;
import com.cash.bank.AtmServer;
import com.cash.bank.Bank;
import com.cash.bank.CardData;
import com.cash.item.MoneyItem;
import com.mojang.serialization.MapCodec;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Торговый автомат в один блок (модель 1.5 блока): ПКМ — банка газировки за $1. Платит своя привязанная карта в руке (бесконтактно, со счёта),
 * иначе наличные из инвентаря (со сдачей). Банка выпадает из лотка.
 */
public class VendingBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<VendingBlock> CODEC = simpleCodec(VendingBlock::new);
    public static final long PRICE = 100;
    /** Модель выше блока (1.5, как забор): форма тоже 24 px — через верх не пройти, выделение по модели. */
    private static final VoxelShape NORTH = Shapes.or(Block.box(0.6, 0, 2.2, 15.4, 1.2, 13.8), Block.box(1.0, 1.2, 2.2, 15.0, 21.0, 13.4),
            Block.box(2.0, 21.0, 2.8, 14.0, 22.4, 13.4));
    private static final Map<Direction, VoxelShape> SHAPES = new java.util.EnumMap<>(Direction.class);
    static {
        for (Direction d : Direction.Plane.HORIZONTAL) SHAPES.put(d, TallBlock.rotateFromNorth(NORTH, d));
    }
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

    public VendingBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext ctx) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            buy(sp, (ServerLevel) level, pos, state.getValue(FACING));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void buy(ServerPlayer p, ServerLevel level, BlockPos lower, Direction facing) {
        long now = level.getGameTime();
        Long last = COOLDOWN.get(p.getUUID());
        if (last != null && now - last < 12) return;                       // автомат выдаёт по одной банке
        COOLDOWN.put(p.getUUID(), now);
        if (COOLDOWN.size() > 256) COOLDOWN.entrySet().removeIf(e -> now - e.getValue() > 200);

        boolean byCard = false;
        Bank bank = Bank.get(p.server);
        ItemStack card = ownCardInHand(p);
        if (!card.isEmpty() && bank.balance(p.getUUID()) >= PRICE) {
            bank.withdraw(p.getUUID(), PRICE);
            byCard = true;
        } else if (!AtmServer.payCash(p, PRICE)) {
            p.displayClientMessage(Component.translatable("msg.cash.vending_need", MoneyItem.usd(PRICE)).withStyle(ChatFormatting.RED), true);
            level.playSound(null, lower, SoundEvents.VILLAGER_NO, SoundSource.BLOCKS, 0.5F, 1.2F);
            return;
        }
        Item soda = Cash.SODAS.get(level.random.nextInt(Cash.SODAS.size())).get();
        ItemStack out = new ItemStack(soda);
        if (byCard) bank.log(p.getUUID(), Bank.K_PURCHASE, PRICE, out.getHoverName().getString(), level.getDayTime());
        // банка выкатывается из лотка внизу передней панели
        Vec3 tray = AtmGeo.rotatePoint(9.1 / 16, 3.0 / 16, 1.6 / 16, facing);
        Vec3 at = Vec3.atLowerCornerOf(lower).add(tray);
        ItemEntity e = new ItemEntity(level, at.x, at.y, at.z, out);
        e.setDeltaMovement(facing.getStepX() * 0.12, 0.05, facing.getStepZ() * 0.12);
        e.setPickUpDelay(6);
        level.addFreshEntity(e);
        level.playSound(null, lower, SoundEvents.DISPENSER_DISPENSE, SoundSource.BLOCKS, 0.6F, 1.35F);
        level.playSound(null, lower, SoundEvents.CHAIN_FALL, SoundSource.BLOCKS, 0.5F, 1.6F);
        p.displayClientMessage(Component.translatable(byCard ? "msg.cash.vending_card" : "msg.cash.vending_cash", out.getHoverName(), MoneyItem.usd(PRICE))
                .withStyle(ChatFormatting.GREEN), true);
    }

    private static ItemStack ownCardInHand(ServerPlayer p) {
        for (ItemStack s : new ItemStack[] {p.getMainHandItem(), p.getOffhandItem()}) {
            if (s.getItem() instanceof MoneyItem m && m.isCard()) {
                CardData d = s.get(Cash.CARD_DATA.get());
                if (d != null && d.owner().equals(p.getUUID())) return s;
            }
        }
        return ItemStack.EMPTY;
    }
}

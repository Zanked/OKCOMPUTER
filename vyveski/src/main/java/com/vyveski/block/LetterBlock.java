package com.vyveski.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Буква или знак: на стену (спиной к блоку, по которому кликнули) или на пол (на подставке, лицом к игроку).
 * Цвет — номер красителя: ПКМ красителем перекрашивает. Текстура серая, цвет накладывает клиент (VyveskiClient).
 */
public class LetterBlock extends HorizontalDirectionalBlock {
    public static final BooleanProperty WALL = BooleanProperty.create("wall");
    public static final IntegerProperty COLOR = IntegerProperty.create("color", 0, 15);
    public static final MapCodec<LetterBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            propertiesCodec(), Codec.INT.fieldOf("color").forGetter(b -> b.defColor)).apply(i, LetterBlock::new));

    private static final Map<Direction, VoxelShape> ON_WALL = Shapes4.of(Block.box(1, 0.5, 13, 15, 15.5, 16));
    private static final Map<Direction, VoxelShape> ON_FLOOR = Shapes4.of(Block.box(1, 0, 6, 15, 15.5, 10));

    /** Цвет, с которым ставится (как на иконке во вкладке). */
    public final int defColor;

    public LetterBlock(Properties props, int defColor) {
        super(props);
        this.defColor = defColor;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(WALL, true).setValue(COLOR, defColor));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WALL, COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction clicked = ctx.getClickedFace();
        BlockState s = defaultBlockState().setValue(COLOR, defColor);
        if (clicked.getAxis().isHorizontal()) return s.setValue(WALL, true).setValue(FACING, clicked);
        return s.setValue(WALL, false).setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return (state.getValue(WALL) ? ON_WALL : ON_FLOOR).get(state.getValue(FACING));
    }

    /** Краситель — новый цвет (в выживании краситель тратится). */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (stack.getItem() instanceof com.vyveski.kit.SignKitItem) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;   // слово — дальше набору
        if (!(stack.getItem() instanceof DyeItem dye)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        int c = dye.getDyeColor().getId();
        if (state.getValue(COLOR) == c) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(COLOR, c), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1F, 1F);
            if (!player.getAbilities().instabuild) stack.shrink(1);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}

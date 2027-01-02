package com.neonandwood.kit;

import com.neonandwood.NeonAndWood;
import com.neonandwood.block.LetterBlock;
import com.neonandwood.gen.SignSpecs;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Раскладка слова по блокам: куда встанет каждая буква и свободно ли там. Одна и та же на клиенте (подсветка) и сервере. */
public final class SignPlacer {
    /** Клетка слова: позиция, будущий блок, его цвет (номер красителя), свободна ли. */
    public record Cell(BlockPos pos, BlockState state, int color, boolean free) {}

    /** Буква слова: блок и цвет. */
    public record Letter(BlockState state, int color) {}

    public record Plan(List<Cell> cells, boolean ok) {
        static final Plan EMPTY = new Plan(List.of(), false);
    }

    /** Блоки букв слова по порядку (null — пробел). Стена/пол и сторона здесь не важны — для превью в меню. */
    public static List<Letter> states(SignText t, Direction facing, boolean wall) {
        List<Letter> out = new ArrayList<>(t.text().length());
        int k = 0;
        for (int i = 0; i < t.text().length(); i++) {
            char c = t.text().charAt(i);
            int idx = c == ' ' ? -1 : SignSpecs.CHARS.indexOf(c);
            Block b = idx < 0 ? null : NeonAndWood.letter(t.style() + "_" + SignSpecs.KEYS.get(idx));
            if (!(b instanceof LetterBlock)) {
                out.add(null);
                continue;
            }
            int color = t.color() == SignText.RAINBOW ? SignSpecs.RAINBOW[k % SignSpecs.RAINBOW.length] : t.color();
            k++;
            out.add(new Letter(b.defaultBlockState().setValue(LetterBlock.FACING, facing).setValue(LetterBlock.WALL, wall), color));
        }
        return out;
    }

    /** Кликнули по стене — слово ложится на неё; по полу — встаёт лицом к игроку. Буквы идут слева направо для смотрящего. */
    public static Plan plan(Level level, Player player, BlockHitResult hit, ItemStack stack, SignText t) {
        if (t.letters() == 0) return Plan.EMPTY;
        Direction face = hit.getDirection();
        BlockPos start = level.getBlockState(hit.getBlockPos()).canBeReplaced() ? hit.getBlockPos() : hit.getBlockPos().relative(face);
        boolean wall = face.getAxis().isHorizontal();
        Direction facing = wall ? face : player.getDirection().getOpposite();
        Direction right = facing.getCounterClockWise();
        List<Letter> states = states(t, facing, wall);
        int first = t.center() ? -(states.size() - 1) / 2 : 0;
        List<Cell> cells = new ArrayList<>(states.size());
        boolean ok = true;
        for (int i = 0; i < states.size(); i++) {
            Letter l = states.get(i);
            if (l == null) continue;
            BlockState s = l.state();
            BlockPos p = start.relative(right, first + i);
            boolean free = level.isInWorldBounds(p) && level.getWorldBorder().isWithinBounds(p)
                    && level.getBlockState(p).canBeReplaced()
                    && level.isUnobstructed(s, p, CollisionContext.empty())
                    && player.mayUseItemAt(p, face, stack);
            ok &= free;
            cells.add(new Cell(p, s, l.color(), free));
        }
        return new Plan(cells, ok);
    }

    /** Поставить всё слово (только сервер, план должен быть ok). */
    public static void place(Level level, Player player, Plan plan) {
        for (Cell c : plan.cells()) {
            BlockState st = c.state();
            if (st.hasProperty(com.neonandwood.block.LitLetterBlock.LIT))                 // свет по времени суток
                st = st.setValue(com.neonandwood.block.LitLetterBlock.LIT, com.neonandwood.block.LitLetterBlock.dark(level, c.pos(), false));
            level.setBlock(c.pos(), st, Block.UPDATE_ALL);
            if (level.getBlockEntity(c.pos()) instanceof com.neonandwood.block.LetterBlockEntity be) be.setColor(c.color());
            level.gameEvent(player, GameEvent.BLOCK_PLACE, c.pos());
        }
        Cell mid = plan.cells().get(plan.cells().size() / 2);
        SoundType st = mid.state().getSoundType();
        level.playSound(null, mid.pos(), st.getPlaceSound(), SoundSource.BLOCKS, (st.getVolume() + 1F) / 2F, st.getPitch() * 0.8F);
    }

    private SignPlacer() {}
}

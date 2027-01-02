package com.neonandwood.sign;

import com.neonandwood.NeonAndWood;
import com.neonandwood.block.LitLetterBlock;
import com.neonandwood.studio.Design;
import com.neonandwood.studio.SignInfo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

/** Куда встанет вывеска, установка, снятие и замена целиком. План одинаков на клиенте (рамка) и сервере. */
public final class SignPlacement {
    public record Cell(BlockPos pos, int x, int y, boolean free) {}

    /** origin — левая верхняя клетка для смотрящего. */
    public record Plan(BlockPos origin, Direction facing, List<Cell> cells, boolean ok) {}

    /** Вывеска серединой там, куда кликнули. null — это не стена или дизайн пустой. */
    public static Plan plan(Level level, Player player, BlockPos clicked, Direction face, Design d) {
        if (!face.getAxis().isHorizontal()) return null;
        BlockPos at = level.getBlockState(clicked).canBeReplaced() ? clicked : clicked.relative(face);
        BlockPos origin = at.relative(face.getCounterClockWise(), -((d.w() - 1) / 2)).above((d.h() - 1) / 2);
        return planAt(level, player, origin, face, d, null);
    }

    /** old — вывеска, которую меняем: её клетки считаются свободными. */
    static Plan planAt(Level level, Player player, BlockPos origin, Direction face, Design d, BlockPos old) {
        SignInfo info = SignInfo.of(d);
        if (info.filled() == 0) return null;
        List<Cell> cells = new ArrayList<>();
        boolean ok = true;
        for (int y = 0; y < d.h(); y++) for (int x = 0; x < d.w(); x++) {
            if (!info.has(d, x, y)) continue;
            BlockPos p = origin.relative(face.getCounterClockWise(), x).below(y);
            boolean free = level.isLoaded(p) && level.isInWorldBounds(p) && level.getWorldBorder().isWithinBounds(p) && level.mayInteract(player, p)
                    && (level.getBlockState(p).canBeReplaced() || old != null && level.getBlockEntity(p) instanceof SignPanelBlockEntity be && be.mainPos().equals(old));
            ok &= free;
            cells.add(new Cell(p, x, y, free));
        }
        return new Plan(origin, face, cells, ok);
    }

    /** Поставить (только сервер, план должен быть ok). */
    static void place(Level level, Player player, Plan plan, Design d) {
        SignInfo info = SignInfo.of(d);
        Cell main = plan.cells().getFirst();
        boolean lit = info.glows() && LitLetterBlock.dark(level, main.pos(), false);
        BlockState st = NeonAndWood.SIGN_PANEL.get().defaultBlockState().setValue(SignPanelBlock.FACING, plan.facing())
                .setValue(SignPanelBlock.GLOWS, info.glows()).setValue(SignPanelBlock.LIT, lit);
        for (Cell c : plan.cells()) {
            level.setBlock(c.pos(), st, Block.UPDATE_ALL);
            if (level.getBlockEntity(c.pos()) instanceof SignPanelBlockEntity be) {
                be.setup(c.x(), c.y(), main.x(), main.y(), d);
                level.sendBlockUpdated(c.pos(), st, st, Block.UPDATE_CLIENTS);
            }
            level.gameEvent(player, GameEvent.BLOCK_PLACE, c.pos());
        }
    }

    /** Все клетки той же вывески, которые сейчас на месте. */
    static List<SignPanelBlockEntity> parts(Level level, SignPanelBlockEntity any) {
        BlockPos main = any.mainPos();
        List<SignPanelBlockEntity> out = new ArrayList<>();
        for (int y = 0; y < Design.MAX_H; y++) for (int x = 0; x < Design.MAX_W; x++) {
            BlockPos p = any.cell(x, y);
            if (level.isLoaded(p) && level.getBlockEntity(p) instanceof SignPanelBlockEntity be && be.mainPos().equals(main) && be.facing() == any.facing()) out.add(be);
        }
        return out;
    }

    static void remove(Level level, SignPanelBlockEntity any) {
        List<SignPanelBlockEntity> all = parts(level, any);
        all.forEach(SignPanelBlockEntity::leave);
        for (SignPanelBlockEntity be : all) if (be != any) level.setBlock(be.getBlockPos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }

    static void light(Level level, SignPanelBlockEntity any, boolean lit) {
        for (SignPanelBlockEntity be : parts(level, any)) {
            BlockState s = be.getBlockState();
            if (s.getValue(SignPanelBlock.LIT) != lit) level.setBlock(be.getBlockPos(), s.setValue(SignPanelBlock.LIT, lit), Block.UPDATE_ALL);
        }
    }

    /** Заменить дизайн на месте. false — новая вывеска не помещается, старая остаётся как была. */
    static boolean replace(Level level, Player player, SignPanelBlockEntity any, Design d) {
        Plan plan = planAt(level, player, any.cell(0, 0), any.facing(), d, any.mainPos());
        if (plan == null || !plan.ok()) return false;
        List<SignPanelBlockEntity> old = parts(level, any);
        old.forEach(SignPanelBlockEntity::leave);
        for (SignPanelBlockEntity be : old) level.setBlock(be.getBlockPos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        place(level, player, plan, d);
        return true;
    }

    private SignPlacement() {}
}

package com.mycloset.client;

import com.mycloset.MyCloset;
import com.mycloset.block.CounterBlockEntity;
import com.mycloset.block.MirrorBlockEntity;
import com.mycloset.block.RackBlockEntity;
import com.mycloset.block.WideBlock;
import com.mycloset.net.Net;
import com.mycloset.wear.Cloth;
import com.mycloset.wear.Shops;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** На что смотрит игрок и что будет по нажатию. Окон нет, поэтому всё решает взгляд. */
final class Aim {
    /** Что под прицелом: вид действия (Net) или -1, где стоит и что именно. */
    static int what = -1, arg;
    static BlockPos pos = BlockPos.ZERO;
    /** Куда попал взгляд, в осях мебели. */
    static double hx, hy;

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        int was = what, wasArg = arg;
        BlockPos wasPos = pos;
        what = -1;
        if (mc.player == null || mc.level == null || mc.screen != null || mc.player.isSpectator()) return;
        HitResult h = mc.hitResult;
        double reach = 4.5 * 4.5;
        if (h instanceof BlockHitResult b && h.getType() == HitResult.Type.BLOCK) {
            reach = Math.min(reach, h.getLocation().distanceToSqr(mc.player.getEyePosition()));
            BlockState s = mc.level.getBlockState(b.getBlockPos());
            if (s.getBlock() instanceof WideBlock w) {
                BlockPos main = w.main(s, b.getBlockPos());
                BlockEntity be = mc.level.getBlockEntity(main);
                Vec3 v = WideBlock.local(s, main, h.getLocation());
                hx = v.x;
                hy = v.y;
                pos = main;
                if (be instanceof RackBlockEntity) {
                    what = Net.RACK;
                    boolean same = was == Net.RACK && wasPos.equals(main);
                    if (hy < 0.80) {
                        arg = RackBlockEntity.HANGERS + Math.max(0, Math.min(2, (int) Math.floor((hx * 16 + 13.8) / 9.2)));
                        if (same && wasArg >= RackBlockEntity.HANGERS && Math.abs(hx * 16 + 9.2 - (wasArg - RackBlockEntity.HANGERS) * 9.2) < 5.4) arg = wasArg;
                    } else {
                        arg = Math.max(0, Math.min(5, (int) Math.round((hx * 16 + 11.5) / 4.6)));
                        if (same && wasArg < RackBlockEntity.HANGERS && Math.abs(hx * 16 + 11.5 - wasArg * 4.6) < 3.3) arg = wasArg;      // выбранная вещь шире соседних — не перескакиваем
                    }
                } else if (be instanceof MirrorBlockEntity m && Reflection.active == m && m.wake > 0.6F) mirror(mc, s, main);
                else if (be instanceof CounterBlockEntity && ClientHooks.total() > 0) {
                    what = Net.PAY;
                    arg = 0;
                }
            }
        }
        day(mc, reach);
        if (what == Net.RACK && (was != what || wasArg != arg || !wasPos.equals(pos)) && mc.level.getBlockEntity(pos) instanceof RackBlockEntity r && r.view(arg) >= 0) sound(MyCloset.HANGER.get(), 1.25F + arg * 0.03F, 0.25F);
    }

    /** Отражения: середина — ты сам, справа и слева — другие наряды. */
    private static void mirror(Minecraft mc, BlockState s, BlockPos main) {
        Vec3 me = WideBlock.local(s, main, mc.player.position()), eye = WideBlock.local(s, main, mc.player.getEyePosition());
        double dx = hx - (me.x + eye.x) / 2;
        boolean shop = Shops.near(mc.level, main) != null;
        if (shop && Math.abs(dx) > 0.33) {
            what = Net.MIRROR_SET;
            arg = Math.floorMod(Reflection.pick + (dx > 0 ? 1 : -1), Cloth.SETS.length + 1);
            return;
        }
        double y = 2 * hy - eye.y - me.y;                                    // высота на теле, в которую попал взгляд
        int k = y > 1.38 ? Cloth.HEAD : y > 0.72 ? Cloth.TOP : Cloth.BOTTOM;
        Net.Wear v = ClientOutfits.mine();
        if (Math.abs(dx) < 0.33 && v != null && (v.worn()[k] >= 0 || v.trial()[k] >= 0)) {
            what = Net.MIRROR_PART;
            arg = k;
        }
    }

    /** Наряд дня в руках продавщицы: блока там нет, поэтому луч считаем сами. */
    private static void day(Minecraft mc, double reach) {
        BlockPos c = Shops.near(mc.level, mc.player.blockPosition());
        if (c == null || !(mc.level.getBlockEntity(c) instanceof CounterBlockEntity)) return;
        BlockState s = mc.level.getBlockState(c);
        Vec3 a = mc.player.getEyePosition(), b = a.add(mc.player.getLookAngle().scale(4.5)), la = WideBlock.local(s, c, a), lb = WideBlock.local(s, c, b);
        var hit = new AABB(CounterRenderer.HOLD_X - 0.36, 0.98, CounterRenderer.HOLD_Z - 0.16, CounterRenderer.HOLD_X + 0.36, 1.56, CounterRenderer.HOLD_Z + 0.2).clip(la, lb);
        if (la.z < 0.2 || hit.isEmpty() || hit.get().distanceToSqr(la) > reach) return;
        what = Net.DAY;
        arg = 0;
        pos = c;
    }

    /** Правая кнопка; true — нажатие наше, игре его не отдаём. */
    static boolean use() {
        if (what < 0) return false;
        Minecraft mc = Minecraft.getInstance();
        if (what == Net.MIRROR_SET) Reflection.go(arg);
        if (what == Net.RACK && mc.level.getBlockEntity(pos) instanceof RackBlockEntity r) r.swing[arg] = 1;
        PacketDistributor.sendToServer(new Net.Act(what, pos, arg));
        return true;
    }

    static void sound(net.minecraft.sounds.SoundEvent s, float pitch, float volume) { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume)); }

    private Aim() {}
}

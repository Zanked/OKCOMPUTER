package com.garderob.client;

import com.garderob.Garderob;
import com.garderob.block.CounterBlockEntity;
import com.garderob.block.MirrorBlockEntity;
import com.garderob.block.WideBlock;
import com.garderob.net.Net;
import com.garderob.wear.Cloth;
import com.garderob.wear.Outfit;
import com.garderob.wear.Shops;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** То, что общий код просит у клиента. */
public final class ClientHooks {
    public static void wear(Net.Wear v) {
        ClientOutfits.put(v);
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null && p.getId() == v.entity()) Reflection.changed(v);
    }

    public static void bag(java.util.List<net.minecraft.world.item.ItemStack> items) { Satchel.items = items; }

    public static Vec3 eye() { return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(); }

    /** Сколько стоит то, что на примерке. */
    static long total() {
        Net.Wear v = ClientOutfits.mine();
        return v == null ? 0 : Outfit.total(v.trial(), today());
    }

    static int today() { return Cloth.today(Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getDayTime()); }

    /** Зеркало просыпается, когда игрок перед ним: лампочки загораются по одной. */
    public static void mirror(MirrorBlockEntity m) {
        LocalPlayer p = Minecraft.getInstance().player;
        m.wakeO = m.wake;
        if (p == null) return;
        Vec3 v = WideBlock.local(m.getBlockState(), m.getBlockPos(), p.position());
        boolean near = v.z > 0 && v.z < (m.wake > 0 ? 6 : 5) && Math.abs(v.x) < 3 && Math.abs(v.y) < 2;
        if (near && (Reflection.active == null || Reflection.active == m || Reflection.active.isRemoved() || v.z < Reflection.dist - 0.5)) Reflection.active = m;
        if (Reflection.active == m) Reflection.dist = near ? v.z : 99;
        near &= Reflection.active == m;
        int lit = (int) (m.wake * MirrorRenderer.LAMPS);
        m.wake = Mth.clamp(m.wake + (near ? 0.05F : -0.08F), 0, 1);
        if (near && (int) (m.wake * MirrorRenderer.LAMPS) > lit) p.level().playLocalSound(m.getBlockPos(), Garderob.LAMP.get(), SoundSource.BLOCKS, 0.22F, 0.95F + lit * 0.04F, false);
        if (m.wake == 0 && Reflection.active == m) Reflection.active = null;
    }

    /** Продавщица смотрит на ближайшего покупателя, здоровается с вошедшим и печатает чек. */
    public static void counter(CounterBlockEntity c) {
        var level = c.getLevel();
        LocalPlayer me = Minecraft.getInstance().player;
        c.yawO = c.yaw;
        c.pitchO = c.pitch;
        c.paperO = c.paper;
        c.wave++;
        c.thanks++;
        if (me == null) return;
        Vec3 at = WideBlock.world(c.getBlockState(), c.getBlockPos(), 0, 1.5, CounterRenderer.STAND);
        var p = level.getNearestPlayer(at.x, at.y, at.z, 9, false);
        float yaw = 0, pitch = 0;
        if (p != null) {
            Vec3 v = WideBlock.local(c.getBlockState(), c.getBlockPos(), p.getEyePosition());
            double z = v.z - CounterRenderer.STAND;
            if (z > 0) {
                yaw = (float) Mth.clamp(Math.toDegrees(Math.atan2(v.x, z)), -65, 65);
                pitch = (float) Mth.clamp(Math.toDegrees(Math.atan2(1.5 - v.y, Math.hypot(v.x, z))), -25, 25);
            }
        }
        c.yaw += (yaw - c.yaw) * 0.18F;
        c.pitch += (pitch - c.pitch) * 0.18F;
        double d = me.position().distanceToSqr(at);
        if (!c.guest && d < 5.5 * 5.5) {
            c.guest = true;
            c.wave = 0;
        } else if (c.guest && d > 14 * 14) c.guest = false;
        int lines = c.getBlockPos().equals(Shops.near(level, me.blockPosition())) ? CounterRenderer.lines().size() : 0;
        float want = lines == 0 ? 0 : 0.7F + lines * 0.95F;
        if (want > c.paper) {
            if (level.getGameTime() % 4 == 0) level.playLocalSound(c.getBlockPos(), Garderob.PRINT.get(), SoundSource.BLOCKS, 0.3F, 1, false);
            c.paper = Math.min(want, c.paper + 0.32F);
        } else c.paper = Math.max(want, c.paper - 0.9F);
    }

    private ClientHooks() {}
}

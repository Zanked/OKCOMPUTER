package com.npclive.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.npclive.NpcLive;
import com.npclive.entity.Anim;
import com.npclive.entity.Resident;
import com.npclive.look.Look;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** Фигурки в окнах: те же жители, но не из мира. */
public final class Dolls {
    private static final Map<String, Resident> ALL = new HashMap<>();
    private static ClientLevel level;

    private static Resident get(String id) {
        ClientLevel lv = Minecraft.getInstance().level;
        if (lv != level) {
            ALL.clear();
            level = lv;
        }
        return ALL.computeIfAbsent(id, n -> {
            Resident r = NpcLive.RESIDENT.get().create(lv);
            r.show.doll = true;
            r.setId(-1000 - Math.floorMod(n.hashCode(), 5000));
            return r;
        });
    }

    public static void clear() { ALL.clear(); }

    /** Фигурка стоит ногами в (x, y); s — точек окна на блок. */
    public static void draw(GuiGraphics g, String id, Look k, Anim a, int face, ItemStack main, ItemStack off, ItemStack head, float x, float y, float s, float yaw, float pitch, float age) {
        if (Minecraft.getInstance().level == null) return;
        Resident r = get(id);
        if (!r.look().key().equals(k.key())) r.setLook(k);
        r.setFace(com.npclive.look.Parts.FACES.get(face));
        if (r.anim() != a) r.setAnim(a);
        r.show.from = r.show.to = a;
        r.show.since = -1000;
        r.setItemSlot(EquipmentSlot.MAINHAND, main);
        r.setItemSlot(EquipmentSlot.OFFHAND, off);
        r.setItemSlot(EquipmentSlot.HEAD, head);
        r.tickCount = (int) age;
        r.yBodyRot = r.yBodyRotO = r.yHeadRot = r.yHeadRotO = 0;
        r.setYRot(0);
        PoseStack p = g.pose();
        g.flush();
        p.pushPose();
        p.translate(x, y, 120);
        p.scale(s, s, -s);
        p.mulPose(Axis.ZP.rotationDegrees(180));
        p.mulPose(Axis.XP.rotationDegrees(pitch));
        p.mulPose(Axis.YP.rotationDegrees(180 + yaw));
        Lighting.setupForEntityInInventory();
        EntityRenderDispatcher d = Minecraft.getInstance().getEntityRenderDispatcher();
        d.setRenderShadow(false);
        var buf = Minecraft.getInstance().renderBuffers().bufferSource();
        d.render(r, 0, 0, 0, 0, age - (int) age, p, buf, 0xF000F0);
        buf.endBatch();
        d.setRenderShadow(true);
        p.popPose();
        Lighting.setupFor3DItems();
    }

    public static void draw(GuiGraphics g, String id, Look k, Anim a, int face, float x, float y, float s, float yaw, float age) { draw(g, id, k, a, face, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, x, y, s, yaw, 4, age); }

    /** Время для движений в окнах, такты. */
    public static float age() { return (net.minecraft.Util.getMillis() % 100_000_000L) / 50F; }

    private Dolls() {}
}

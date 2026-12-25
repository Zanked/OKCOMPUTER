package com.zanked.dancearcade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.item.BubbleWandItem;
import com.zanked.dancearcade.item.CottonCandyItem;
import com.zanked.dancearcade.item.CroissantSquishyItem;
import com.zanked.dancearcade.item.DessertSquishyItem;
import com.zanked.dancearcade.item.FidgetToyItem;
import com.zanked.dancearcade.item.GummyBearItem;
import com.zanked.dancearcade.item.KeycapClickerItem;
import com.zanked.dancearcade.item.KineticSandItem;
import com.zanked.dancearcade.item.PlushieToyItem;
import com.zanked.dancearcade.item.SlimeJarItem;
import com.zanked.dancearcade.item.TamagotchiItem;
import com.zanked.dancearcade.item.WaterRingGameItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Все игрушки: одна сетка (meshes/toys.bin), одна картинка в атласе блоков и два готовых слоя игры — обычный и прозрачный.
 * Координаты в методах — в единицах модели (1/64 блока), как на чертеже; плюшевые берут сетку хваталки.
 */
public class ToyRenderer extends BlockEntityWithoutLevelRenderer {
    private static final float U = 1f / 64f;

    private static ArcMesh.Part p(String name) { return ArcMesh.get("toys").part(name); }

    private static ArcMesh.Part[] row(String name, int n) {
        ArcMesh.Part[] a = new ArcMesh.Part[n];
        for (int i = 0; i < n; i++) a[i] = p(name + i);
        return a;
    }

    /** Части сетки. Отдельным классом, чтобы прочитать их заранее. */
    private static final class M {
        static final ArcMesh.Part[] PET = row("pet", 5), BTN = row("petbtn", 5), SEL = row("petsel", 5), RING = row("wring", 4), KEYS = row("keys", 2), KEY = row("key", 4),
                UP = row("pup", 4), DOWN = row("pdn", 4), GUM = row("gum", 4), GUM_JELLY = row("gumj", 4), WAND = row("wand", 4), HEAD = row("whead", 4), LOOP = row("wloop", 4);
        static final ArcMesh.Part[][] LCD = new ArcMesh.Part[5][], MACARON = new ArcMesh.Part[3][];
        static final ArcMesh.Part WATER = p("water"), WATER_GLASS = p("wglass"), WATER_BTN = p("wbtn"), WATER_BUB = p("wbub"), BUTTER = p("butter"), CHOCO = p("choco"), PAW = p("paw"),
                CHEESE = p("cheese"), CROISSANT = p("croi"), SLIME = p("slime"), SLIME_JELLY = p("slimej"), POPIT = p("popit"), SAND = p("sand"), SLICE = p("slice"), KNIFE = p("knife"),
                JAR = p("jar"), JAR_TOP = p("jartop"), JAR_DRIP = p("jardrip"), JAR_GLASS = p("jarglass"), JAR_LID = p("jarlid");
        static final ArcMesh.Part[] COOKIE = {p("cookb"), p("cookc"), p("cookt")}, PLUSH = new ArcMesh.Part[9];

        /** Вата в руке — то же облачко, что крутится в автомате. */
        static final ArcMesh.Part[] COTTON = new ArcMesh.Part[4];

        static {
            for (int i = 0; i < 5; i++) LCD[i] = row("lcd" + i + "_", 4);
            for (int i = 0; i < 3; i++) MACARON[i] = new ArcMesh.Part[]{p("mac" + i + "b"), p("mac" + i + "c"), p("mac" + i + "t")};
            for (int i = 0; i < 4; i++) COTTON[i] = ArcMesh.get("vata").part("cot" + i);
            for (int i = 0; i < 9; i++) PLUSH[i] = ArcMesh.get("plush").part("plush" + i);
        }

        static void touch() {}
    }

    private static ArcMesh.Press press(boolean front, float cx, float cw, float lo, float hi, float depth, float bend, float rx, float rw) {
        return new ArcMesh.Press(front, cx * U, cw * U, lo * U, hi * U, depth * U, bend * U, rx * U, rw * U);
    }

    private static final ArcMesh.Press ON_BUTTER = press(false, 0, 0, 0, 14, 6f, 0.6f, 8f, 10f), ON_CHOCO = press(true, 0, 18, -2.4f, 2.9f, 2.2f, 3.2f, 11f, 12f),
            ON_PAW = press(true, 0, 14, -7, 9.6f, 7f, 0, 12f, 11f), ON_CROISSANT = press(false, 0, 15.5f, 0, 14, 6f, 0, 11f, 10f), ON_CHEESE = press(false, 0, 0, 0, 25, 9f, 0, 11f, 11f);

    /** Колечки в покое: на левом колышке три, на правом одно, два плавают. x, y, наклон, цвет. */
    private static final float[][] REST_RINGS = {{-6f, 18.3f, 0, 1}, {-6f, 19.85f, 3, 2}, {-6f, 21.4f, -4, 3}, {6f, 18.3f, 0, 0}, {5f, 31f, 24, 2}, {-3.4f, 32.6f, -28, 3}};
    private static final Quaternionf KNIFE_REST = new Quaternionf().rotateY(20f * Mth.DEG_TO_RAD).rotateX(94f * Mth.DEG_TO_RAD), KNIFE_CUT = new Quaternionf().rotateY(90f * Mth.DEG_TO_RAD), TURN = new Quaternionf();

    // то, что рисуется прямо сейчас (отрисовка однопоточная)
    private PoseStack ps;
    private MultiBufferSource buffer;
    private VertexConsumer vc;
    private int light, overlay;
    private final Vector3f up = new Vector3f();
    private ArcMesh.Cull cull = ArcMesh.Cull.NONE;
    private static boolean inWorld;

    public ToyRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static void load() { M.touch(); }

    /** Идёт отрисовка мира: камера стоит в начале координат, и лишние грани можно отбросить заранее. */
    public static void world(boolean on) { inWorld = on; }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        Minecraft mc = Minecraft.getInstance();
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(true);
        float time = mc.level != null ? mc.level.getGameTime() % 1_000_000L + pt : 0f;
        InteractionHand hand = liveHand(mc, stack, ctx);

        ps = poseStack;
        buffer = buffers;
        light = packedLight;
        overlay = packedOverlay;
        cull = ctx == ItemDisplayContext.GUI ? ArcMesh.Cull.FLAT : !ArcMesh.CULL ? ArcMesh.Cull.NONE : ctx.firstPerson() ? ArcMesh.Cull.EYE : inWorld ? ArcMesh.Cull.WORLD : ArcMesh.Cull.NONE;
        vc = buffers.getBuffer(Sheets.cutoutBlockSheet());

        ps.pushPose();
        ps.translate(0.5f, 0.5f, 0.5f);
        up.set(0f, 1f, 0f);
        if (ctx == ItemDisplayContext.GUI) ps.last().normal().transform(up).normalize();
        Item item = stack.getItem();
        if (item instanceof FidgetToyItem f) fidget(f.fidgetType, stack, hand, pt, time);
        else if (item instanceof DessertSquishyItem d) dessert(d.dessertType, hand == null ? 0f : RetroToysAnimState.getDessertSquish(hand, pt));
        else if (item instanceof CroissantSquishyItem) croissant(hand == null ? 0f : RetroToysAnimState.getCroissantSquish(hand, pt));
        else if (item instanceof TamagotchiItem t) pet(Math.floorMod(t.variant, 5), stack, hand, time);
        else if (item instanceof WaterRingGameItem) water(hand, pt, time);
        else if (item instanceof KeycapClickerItem k) keys(k.isBlack, hand, pt);
        else if (item instanceof KineticSandItem) sand(hand == null ? 0f : RetroToysAnimState.getSandSlice(hand, pt));
        else if (item instanceof SlimeJarItem) jar(hand == null ? 0f : SweetToysAnimState.getSlimeOpen(hand, pt), time);
        else if (item instanceof GummyBearItem g) gummy(Math.floorMod(g.variant, 4), hand == null ? 0f : SweetToysAnimState.getGummySquish(hand, pt), time);
        else if (item instanceof CottonCandyItem c) {
            base(M.COTTON[Math.floorMod(c.flavor, 4)]);
            part(M.COTTON[Math.floorMod(c.flavor, 4)]);
        } else if (item instanceof BubbleWandItem w) wand(Math.floorMod(w.variant, 4), hand == null ? 0f : ToyAnimState.getWandLift(hand, pt), time);
        else if (item instanceof PlushieToyItem pl) plush(Math.floorMod(pl.variant, 9), hand == null ? 0f : RetroToysAnimState.getPlushSquish(hand, pt), time);
        ps.popPose();
        ps = null;
        buffer = null;
        vc = null;
    }

    /** Рука, в которой игрушку мнёт сам игрок. У остальных игроков с такой же игрушкой она не должна шевелиться вместе с нашей. */
    @Nullable
    private static InteractionHand liveHand(Minecraft mc, ItemStack stack, ItemDisplayContext ctx) {
        if (mc.player == null) return null;
        InteractionHand h = switch (ctx) {
            case FIRST_PERSON_RIGHT_HAND, FIRST_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> {
                boolean left = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
                boolean lefty = mc.player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
                yield left == lefty ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            }
            default -> null;
        };
        if (h == null) return null;
        ItemStack held = mc.player.getItemInHand(h);
        return held == stack || ctx.firstPerson() && held.is(stack.getItem()) ? h : null;
    }

    // ------------------------------------------------------------------ на полке лавки
    private static final java.util.Map<Item, float[]> SIZE = new java.util.IdentityHashMap<>();

    /** Игрушка стоит на полу текущей точки лицом к +Z и целиком помещается в место width x height (в блоках). */
    public void shelf(ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, float width, float height) {
        float[] b = SIZE.computeIfAbsent(stack.getItem(), ToyRenderer::bounds);
        boolean flat = stack.getItem() instanceof KeycapClickerItem || stack.getItem() instanceof KineticSandItem;
        float k = Math.min(width / (b[1] - b[0]), height / (b[3] - b[2]));
        pose.pushPose();
        pose.scale(k, k, k);
        if (flat) pose.mulPose(Axis.XP.rotationDegrees(14f));
        pose.translate(-0.5f - (b[0] + b[1]) / 2f, -0.5f - b[2], -0.5f);
        renderByItem(stack, ItemDisplayContext.FIXED, pose, buffers, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    /** Границы игрушки в покое относительно её середины: x от и до, y от и до. */
    private static float[] bounds(Item item) {
        float[] b = {9f, -9f, 9f, -9f};
        if (item instanceof PlushieToyItem p) {
            add(b, M.PLUSH[Math.floorMod(p.variant, 9)], 0f, 0f, 1.12f);
            b[2] -= 0.1875f * 1.12f;
            b[3] -= 0.1875f * 1.12f;
            return b;
        }
        ArcMesh.Part[] a;
        if (item instanceof FidgetToyItem f) a = switch (f.fidgetType) {
            case MESH_SLIME -> new ArcMesh.Part[]{M.SLIME, M.SLIME_JELLY};
            case POP_IT -> new ArcMesh.Part[]{M.POPIT};
            case TABA_PAW -> new ArcMesh.Part[]{M.PAW};
            case BUTTER_SQUISHY -> new ArcMesh.Part[]{M.BUTTER};
            case CHOCOLATE_SQUISHY -> new ArcMesh.Part[]{M.CHOCO};
        };
        else if (item instanceof DessertSquishyItem d) a = d.dessertType == DessertSquishyItem.DessertType.CHEESE ? new ArcMesh.Part[]{M.CHEESE} : d.dessertType == DessertSquishyItem.DessertType.OREO ? M.COOKIE : M.MACARON[d.dessertType.id];
        else if (item instanceof CroissantSquishyItem) a = new ArcMesh.Part[]{M.CROISSANT};
        else if (item instanceof TamagotchiItem t) a = new ArcMesh.Part[]{M.PET[Math.floorMod(t.variant, 5)]};
        else if (item instanceof WaterRingGameItem) a = new ArcMesh.Part[]{M.WATER};
        else if (item instanceof KeycapClickerItem k) a = new ArcMesh.Part[]{M.KEYS[k.isBlack ? 1 : 0]};
        else if (item instanceof KineticSandItem) a = new ArcMesh.Part[]{M.SAND};
        else if (item instanceof SlimeJarItem) a = new ArcMesh.Part[]{M.JAR};
        else if (item instanceof GummyBearItem g) a = new ArcMesh.Part[]{M.GUM[Math.floorMod(g.variant, 4)], M.GUM_JELLY[Math.floorMod(g.variant, 4)]};
        else if (item instanceof CottonCandyItem c) a = new ArcMesh.Part[]{M.COTTON[Math.floorMod(c.flavor, 4)]};
        else if (item instanceof BubbleWandItem w) a = new ArcMesh.Part[]{M.WAND[Math.floorMod(w.variant, 4)], M.HEAD[Math.floorMod(w.variant, 4)]};
        else return new float[]{-0.3f, 0.3f, -0.3f, 0.3f};
        for (ArcMesh.Part p : a) add(b, p, a[0].px, a[0].py, 1f);
        if (item instanceof SlimeJarItem) b[1] = 23.5f * U - M.JAR.px;       // рядом прислонена крышка
        return b;
    }

    private static void add(float[] b, ArcMesh.Part p, float cx, float cy, float k) {
        for (int i = 0; i < p.pos.length; i += 3) {
            float x = (p.pos[i] - cx) * k, y = (p.pos[i + 1] - cy) * k;
            b[0] = Math.min(b[0], x);
            b[1] = Math.max(b[1], x);
            b[2] = Math.min(b[2], y);
            b[3] = Math.max(b[3], y);
        }
    }

    // ------------------------------------------------------------------ помощники
    private void part(ArcMesh.Part p) { ArcMesh.drawToy(p, ps.last(), vc, light, overlay, 0xFFFFFF, up, cull, null); }
    private void part(ArcMesh.Part p, int li) { ArcMesh.drawToy(p, ps.last(), vc, li, overlay, 0xFFFFFF, up, cull, null); }
    private void soft(ArcMesh.Part p, ArcMesh.Press press, float force) { ArcMesh.drawToy(p, ps.last(), vc, light, overlay, 0xFFFFFF, up, cull, press.with(Mth.clamp(force, 0f, 1.15f))); }

    /** Дальше — только прозрачное. Вызывать один раз и после всего обычного. */
    private void clear() { vc = buffer.getBuffer(Sheets.translucentCullBlockSheet()); }

    /** Середина игрушки — в начало координат. */
    private void base(ArcMesh.Part p) { ps.translate(-p.px, -p.py, -p.pz); }
    private void at(float x, float y, float z) { ps.translate(x * U, y * U, z * U); }
    private void rx(float a) { ps.mulPose(Axis.XP.rotationDegrees(a)); }
    private void ry(float a) { ps.mulPose(Axis.YP.rotationDegrees(a)); }
    private void rz(float a) { ps.mulPose(Axis.ZP.rotationDegrees(a)); }

    // ------------------------------------------------------------------ игрушки
    private void fidget(FidgetToyItem.FidgetType type, ItemStack stack, @Nullable InteractionHand hand, float pt, float time) {
        float sq = hand == null ? 0f : FidgetAnimState.getSquish(hand, pt);
        switch (type) {
            case MESH_SLIME -> {
                rz(sq * Mth.sin(time * 1.4f) * 4.5f);
                ps.scale(1f + sq * 0.10f, 1f - sq * 0.20f, 1f + sq * 0.10f);
                base(M.SLIME);
                part(M.SLIME);
                // сетка нарисована прямо на желе; при сжатии пузыри раздаются сильнее, чем горловина
                float b = 1f + Math.max(0f, sq) * (0.13f + 0.02f * Mth.sin(time * 0.9f));
                at(0, 13.2f, 0);
                ps.scale(b, b, b);
                at(0, -13.2f, 0);
                part(M.SLIME_JELLY);
            }
            case POP_IT -> {
                int mask = stack.getOrDefault(DanceArcadeMod.POP_MASK.get(), 0);
                float flip = hand == null ? 0f : FidgetAnimState.getFlip(hand, pt);
                at(0, 0, -sq * 1.6f);
                rx(-sq * 5f - flip * 360f);
                base(M.POPIT);
                part(M.POPIT);
                for (int i = 0; i < 16; i++) {
                    int r = i / 4;
                    ps.pushPose();
                    at(-10.575f + i % 4 * 7.05f, 26.07f - r * 7.05f, 0);
                    part((mask & 1 << i) != 0 ? M.DOWN[r] : M.UP[r]);
                    ps.popPose();
                }
            }
            case TABA_PAW -> {
                rz(sq * Mth.sin(time * 1.6f) * 3f);
                ps.scale(1f + sq * 0.06f, 1f - sq * 0.05f, 1f);
                base(M.PAW);
                soft(M.PAW, ON_PAW, sq);
            }
            case BUTTER_SQUISHY -> {
                rx(sq * 5f);
                base(M.BUTTER);
                soft(M.BUTTER, ON_BUTTER, sq);
            }
            case CHOCOLATE_SQUISHY -> {
                rx(-sq * 5f);
                base(M.CHOCO);
                soft(M.CHOCO, ON_CHOCO, sq);
            }
        }
    }

    private void dessert(DessertSquishyItem.DessertType type, float sq) {
        rx(sq * 5f);
        if (type == DessertSquishyItem.DessertType.CHEESE) {
            base(M.CHEESE);
            soft(M.CHEESE, ON_CHEESE, sq);
            return;
        }
        ArcMesh.Part[] a = type == DessertSquishyItem.DessertType.OREO ? M.COOKIE : M.MACARON[type.id];
        float k = 1f - sq * 0.32f, w = 1f + sq * 0.10f, cream = 1f + sq * 0.20f;
        ps.scale(1f, k, 1f);
        base(a[0]);
        ps.pushPose();
        ps.scale(w, 1f, w);
        part(a[0]);
        part(a[2]);
        ps.popPose();
        ps.scale(cream, 1f, cream);
        part(a[1]);
    }

    private void croissant(float sq) {
        rx(-sq * 5f);
        base(M.CROISSANT);
        soft(M.CROISSANT, ON_CROISSANT, sq);
    }

    private void pet(int v, ItemStack stack, @Nullable InteractionHand hand, float time) {
        base(M.PET[v]);
        part(M.PET[v]);
        int frame = 0, pressed = -1, mode = TamagotchiItem.getMode(stack);
        if (hand != null) {
            int forced = SweetToysAnimState.getTamaLcdPose(hand);
            frame = forced >= 0 ? Math.min(forced, 3) : time % 58f < 5f ? 1 : 0;
            pressed = SweetToysAnimState.getPressedTamaBtn(hand);
        }
        part(M.LCD[v][frame], LightTexture.FULL_BRIGHT);
        for (int b = 0; b < 3; b++) {
            ps.pushPose();
            at((b - 1) * 5f, b == 1 ? 7.8f : 8.7f, b == pressed ? 4f : 4.8f);
            part(hand != null && (b == pressed || b == mode) ? M.SEL[v] : M.BTN[v]);
            ps.popPose();
        }
    }

    private void water(@Nullable InteractionHand hand, float pt, float time) {
        base(M.WATER);
        part(M.WATER);
        ps.pushPose();
        if (hand != null) at(0, 0, -RetroToysAnimState.getWaterBtn(hand, pt) * 0.9f);
        part(M.WATER_BTN);
        ps.popPose();
        for (int i = 0; i < RetroToysAnimState.RING_COUNT; i++) {
            boolean live = hand != null;
            ps.pushPose();
            if (live) {
                at(RetroToysAnimState.getRingX(i, pt) * 88.46f, 18.3f + (RetroToysAnimState.getRingY(i, pt) + 0.044f) * 145.8f, RetroToysAnimState.isRingHooked(i) ? 1f : 1f + (i - 2.5f) * 0.3f);
                rz(RetroToysAnimState.getRingTilt(i, pt));
                if (!RetroToysAnimState.isRingHooked(i)) rx(16f);
            } else {
                float[] r = REST_RINGS[i];
                at(r[0], r[1], 1f);
                rz(r[2]);
                if (i > 3) rx(34f);
            }
            part(M.RING[live ? RetroToysAnimState.RING_COLORS[i] : (int) REST_RINGS[i][3]], LightTexture.FULL_BRIGHT);
            ps.popPose();
        }
        clear();
        float burst = hand == null ? 0f : RetroToysAnimState.getBubbleBurst(pt);
        if (burst > 0.05f) for (int b = 0; b < 5; b++) {
            float t = ((1f - burst) * 1.1f + b * 0.23f) % 1f, s = 0.6f + b % 3 * 0.18f;
            ps.pushPose();
            at(-8.4f + b * 4.2f + Mth.sin(time * 0.8f + b) * 0.6f, 17.5f + t * 17f, 3.2f);
            ps.scale(s, s, s);
            part(M.WATER_BUB, LightTexture.FULL_BRIGHT);
            ps.popPose();
        }
        part(M.WATER_GLASS);
    }

    private void keys(boolean black, @Nullable InteractionHand hand, float pt) {
        ArcMesh.Part b = M.KEYS[black ? 1 : 0];
        base(b);
        part(b);
        for (int i = 0; i < 4; i++) {
            ps.pushPose();
            at(-16.8f + i * 11.2f, 8.6f - (hand == null ? 0f : RetroToysAnimState.getKeyDepress(hand, i, pt) * 2.6f), 0);
            part(M.KEY[(i + (black ? 2 : 0)) & 3]);
            ps.popPose();
        }
    }

    private static float step(float t, float a, float b) {
        float k = Mth.clamp((t - a) / (b - a), 0f, 1f);
        return k * k * (3f - 2f * k);
    }

    /** t идёт от 0 до 1: ломтик возвращается к брусочку, ножик режет, ломтик снова отваливается. В начале и в конце всё лежит одинаково. */
    private void sand(float t) {
        base(M.SAND);
        part(M.SAND);
        float whole = step(t, 0f, 0.24f) * (1f - step(t, 0.62f, 1f)), up = step(t, 0f, 0.26f) * (1f - step(t, 0.70f, 1f)), cut = step(t, 0.28f, 0.58f) * (1f - step(t, 0.60f, 0.74f));
        ps.pushPose();
        at(Mth.lerp(whole, 1.2f, -0.98f), Mth.lerp(whole, 2.2f, 2f), 0);
        rz(-24f * (1f - whole));
        part(M.SLICE);
        ps.popPose();
        ps.pushPose();
        at(Mth.lerp(up, 12.6f, -0.9f), Mth.lerp(up, 4.7f, 35f - 19.2f * cut), Mth.lerp(up, -1.5f, -0.4f));
        ps.mulPose(KNIFE_REST.slerp(KNIFE_CUT, up, TURN));
        part(M.KNIFE);
        ps.popPose();
    }

    private void jar(float open, float time) {
        base(M.JAR);
        part(M.JAR);
        float pull = open * (1f + 0.10f * Mth.sin(time * 0.85f));
        ps.pushPose();
        at(-5, 20.4f, 0);
        ps.pushPose();
        ps.scale(1f - open * 0.04f, 1f + pull * 0.95f, 1f - open * 0.04f);
        part(M.JAR_TOP);
        ps.popPose();
        ps.scale(1f, 1f + pull * 0.18f, 1f);
        part(M.JAR_DRIP);
        ps.popPose();
        ps.pushPose();
        at(14.6f + open * 1.6f, 10.4f, 3.4f);
        ry(-24f);
        rx(74f - open * 7f);
        part(M.JAR_LID);
        ps.popPose();
        clear();
        part(M.JAR_GLASS);
    }

    private void gummy(int v, float sq, float time) {
        rz(sq * Mth.sin(time * 1.55f) * 6f);
        ps.scale(1f + sq * 0.16f, 1f - sq * 0.26f, 1f + sq * 0.16f);
        base(M.GUM[v]);
        part(M.GUM[v]);
        clear();
        part(M.GUM_JELLY[v]);
    }

    private void wand(int v, float lift, float time) {
        if (lift > 0.01f) {
            at(0, lift * 3f, 0);
            rz(Mth.sin(time * 0.55f) * 5f * lift);
            rx(-lift * 14f);
        }
        base(M.WAND[v]);
        part(M.WAND[v]);
        at(0, lift * 11f, 0);
        part(M.HEAD[v]);
        if (lift > 0.02f) part(M.LOOP[v]);
    }

    /** Та же модель, что лежит в хваталке. */
    private void plush(int v, float sq, float time) {
        ps.translate(0f, -sq * 0.022f, 0f);
        rz(sq * Mth.sin(time * 1.5f) * 7f);
        ps.scale((1f + sq * 0.18f) * 1.12f, (1f - sq * 0.28f) * 1.12f, (1f + sq * 0.18f) * 1.12f);
        ps.translate(0f, -0.1875f, 0f);
        part(M.PLUSH[v]);
    }
}

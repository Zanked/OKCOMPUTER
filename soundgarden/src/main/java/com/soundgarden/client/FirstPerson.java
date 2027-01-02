package com.soundgarden.client;

import com.soundgarden.motion.Act;
import com.soundgarden.motion.Trick;
import com.soundgarden.music.Hit;
import com.soundgarden.music.Key;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/** Инструмент глазами игрока: гриф уходит влево, видны обе руки, аккорды подписаны прямо над грифом. */
final class FirstPerson {
    private static final Vector3f POS = new Vector3f(0.27F, -0.40F, -0.78F);
    /** Оси гитары перед камерой: поперёк, вдоль грифа, лицом к игроку. */
    private static final Matrix3f F = axes(new Vector3f(-0.93F, 0.20F, -0.24F), new Vector3f(0.10F, 0.52F, 0.84F));
    private static final int CREAM = 0xFFF5E9CE, AMBER = 0xFFFFC44A, GREEN = 0xFFA6F08C, DARK = 0xFF2A1C1A;

    private static Matrix3f axes(Vector3f y, Vector3f hint) {
        y = new Vector3f(y).normalize();
        Vector3f z = new Vector3f(hint).sub(new Vector3f(y).mul(hint.dot(y))).normalize(), x = new Vector3f(y).cross(z);
        return new Matrix3f(x, y, z);
    }

    /** Где гитара сейчас: в трюке она поднимает гриф, улетает за спину и возвращается с другой стороны или уходит за голову. */
    private static final Vector3f HUNG = new Vector3f();
    private static final Matrix3f HELD = new Matrix3f();

    private static void hang(Act a) {
        HUNG.set(POS);
        HELD.set(F);
        if (a == null) return;
        if (a.flip > 0) {
            HUNG.mul(1 + 0.35F * a.flip).rotateX(Mth.PI * a.flip);
            HELD.rotateLocalX(Mth.PI * a.flip);
        } else if (a.neck != 0) {
            HELD.rotateLocalZ(-0.55F * a.neck);
            HUNG.add(0.05F * a.neck, 0.05F * a.neck, 0);
        }
        if (a.orbit != 0) {
            HUNG.mul(1 + 0.5F * a.out, 1, 1 + 0.5F * a.out).rotateY(-a.orbit);
            HELD.rotateLocalY(-a.orbit);
        }
    }

    private static Vector3f at(float x, float y, float z) { return HELD.transform(new Vector3f(x, y, z).mul(Poses.SCALE / 16)).add(HUNG); }

    /** Кисть в трюке: её место на корпусе, каким его видят глаза. */
    private static Vector3f let(Act a, int i, Vector3f t) {
        if (a == null || a.free[i] <= 0) return t;
        float[] h = a.hand[i];
        return t.lerp(new Vector3f(-h[0] / 17, -(h[1] + 4) / 17, h[2] / 17), a.free[i]);
    }

    static void render(RenderHandEvent e) {
        if (!Jam.strings() && !Jam.drums()) return;
        LocalPlayer p = Minecraft.getInstance().player;
        PlayState s = p == null ? null : Band.of(p);
        if (s == null || p.isInvisible()) return;
        e.setCanceled(true);
        if (e.getHand() != InteractionHand.MAIN_HAND) return;
        s.smooth();
        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        if (s.inst == Hit.BATON || s.inst == Hit.OPERA) hold(p, s, pose, e.getMultiBufferSource(), e.getPackedLight());
        else if (s.stand >= 0) stand(p, s, pose, e.getMultiBufferSource(), e.getPackedLight());
        else if (Hit.orchestra(s.inst)) orchestra(p, s, pose, e.getMultiBufferSource(), e.getPackedLight());
        else if (s.inst == Hit.VOICE) mic(p, s, pose, e.getMultiBufferSource(), e.getPackedLight());
        else if (s.inst == Hit.KEYS) keys(p, s, pose, e.getMultiBufferSource(), e.getPackedLight());
        else if (s.inst == Hit.DRUMS) sticks(p, s, "stick", pose, e.getMultiBufferSource(), e.getPackedLight());
        else guitar(p, s, pose, e.getMultiBufferSource(), e.getPackedLight());
        pose.popPose();
    }

    private static void guitar(LocalPlayer p, PlayState s, PoseStack pose, MultiBufferSource buf, int light) {
        long now = Util.getMillis();
        float off = 2.4F * s.strum, jolt = 0.006F * s.strum;
        pose.translate(0, -jolt + Mth.sin(now / 900F) * 0.004F, 0);
        pose.pushPose();
        Act a = Tricks.act(s, now);
        hang(a);
        pose.translate(HUNG.x, HUNG.y, HUNG.z);
        Baked.axes(pose, HELD);
        pose.pushPose();
        pose.translate(0, Poses.MID * Poses.SCALE / 16, 0);
        Baked.item(p.getMainHandItem(), pose, buf, light);
        pose.popPose();
        float k = Poses.SCALE / 16;
        pose.scale(k, k, k);
        if (Jam.mode >= Jam.SOLO) dots(pose, buf, s.inst);
        else labels(pose, buf, s.inst);
        pose.popPose();
        boolean thrown = a != null && s.trick.kind == Trick.SPIN;
        arm(p, true, let(thrown ? a : null, 1, at(-s.bend * 0.5F, s.neck, -0.6F).add(0, 0.02F, 0.03F)), new Vector3f(-0.22F, -0.90F, 0.36F), new Vector3f(1, 0, 0.3F), pose, buf, light);
        Vector3f pick = at(-1.2F + off * 0.9F, -1.6F, 2.4F).add(-0.02F, 0, 0.01F);
        if (a != null && s.trick.kind == Trick.MILL) pick.lerp(new Vector3f(0.36F, -0.20F - 0.040F * (a.hand[0][1] - 2), -0.64F + 0.030F * a.hand[0][2]), a.free[0]);   // круги рукой видно и самому
        else let(a, 0, pick);
        arm(p, false, pick, new Vector3f(0.72F, -0.66F, 0.12F), new Vector3f(0.10F, 0.52F, 0.84F), pose, buf, light);
    }

    /** Смычковые и духовые: инструмент стоит перед глазами так, чтобы его было видно целиком, а руки подходят снизу. */
    private static void orchestra(LocalPlayer p, PlayState s, PoseStack pose, MultiBufferSource buf, int light) {
        long now = Util.getMillis();
        Play q = Play.of(s, now, true);
        float size = q.hold.size(true);
        pose.translate(0, Mth.sin(now / 900F) * 0.004F + s.blow * Mth.sin(now / 260F) * 0.002F, 0);
        q.draw(s, pose, buf, light);
        for (int i = 0; i < 2; i++) {
            Vector3f to = (i == 0 ? q.right : q.left).add(0, -size, -0.6F * size);
            float k = i == 1 && q.hold.bow() > 0 ? Mth.clamp(-to.z * 0.062F, 0.42F, 1.3F) : Mth.clamp(-to.z * 0.046F, 0.42F, 0.85F);
            pose.pushPose();
            pose.translate(to.x / 16, to.y / 16, to.z / 16);
            pose.scale(k, k, k);
            arm(p, i == 1, new Vector3f(), new Vector3f(i == 0 ? 0.42F : -0.42F, -0.80F, 0.36F), new Vector3f(0, 0.6F, 0.8F), pose, buf, light);
            pose.popPose();
        }
    }

    /** Дирижёрская палочка или роза певца. */
    private static void hold(LocalPlayer p, PlayState s, PoseStack pose, MultiBufferSource buf, int light) {
        long now = Util.getMillis();
        boolean rose = s.inst == Hit.OPERA;
        double[] b = Show.beat(p.position());
        Vector3f t = rose ? new Vector3f() : Play.baton(b), hand = rose ? new Vector3f(0.30F, -0.42F + 0.05F * s.mouth, -0.72F) : new Vector3f(-t.x * 0.055F + 0.02F, -0.10F - t.y * 0.034F, -0.72F);
        hand.add(0, Mth.sin(now / 900F) * 0.005F, 0);
        pose.pushPose();
        pose.translate(hand.x, hand.y + 0.02F, hand.z);
        Baked.axes(pose, axes(rose ? new Vector3f(-0.15F, 0.9F, 0.2F) : new Vector3f(-0.25F, 0.75F, -0.60F), new Vector3f(0, 0.4F, 0.9F)));
        pose.scale(0.66F, 0.66F, 0.66F);
        Baked.draw(rose ? "held_opera_rose" : "held_baton", pose, buf, light);
        pose.popPose();
        arm(p, false, hand, new Vector3f(0.42F, -0.80F, 0.44F), new Vector3f(0, 0.5F, 0.86F), pose, buf, light);
        if (!rose && b != null && b[1] >= 2) arm(p, true, new Vector3f(-hand.x - 0.04F, hand.y - 0.04F, hand.z), new Vector3f(-0.42F, -0.80F, 0.44F), new Vector3f(0, 0.5F, 0.86F), pose, buf, light);
    }

    /** За большим инструментом: он стоит в мире, а руки лежат ровно на его клавишах и струнах, куда бы игрок ни смотрел. */
    private static void stand(LocalPlayer p, PlayState s, PoseStack pose, MultiBufferSource buf, int light) {
        if (s.inst == Hit.TIMPANI || s.inst == Hit.PERCUSSION) {
            sticks(p, s, "held_mallet", pose, buf, light);
            return;
        }
        if (!(p.getVehicle() instanceof com.soundgarden.entity.Stand t)) return;
        float pt = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        long now = Util.getMillis();
        pose.mulPose(Axis.XP.rotationDegrees(p.getViewXRot(pt)));
        pose.mulPose(Axis.YP.rotationDegrees(Mth.wrapDegrees(p.getViewYRot(pt) - t.getYRot())));
        pose.translate(0, -25.3F / 16, 0);                                 // дальше — пиксели от пола под стулом, зал впереди
        if (s.inst == Hit.HARP) {
            Play q = Play.of(s, now);
            for (int i = 0; i < 2; i++) {
                Vector3f h = i == 0 ? q.right : q.left;
                arm(p, i == 1, new Vector3f(-h.x, 24 - h.y, h.z).mul(0.9375F / 16), new Vector3f(i == 0 ? 0.35F : -0.35F, -0.35F, 0.85F), new Vector3f(0, 1, 0), pose, buf, light);
            }
            return;
        }
        float z = -7.6F;
        pose.pushPose();
        pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
        for (Map.Entry<Integer, Long> e : s.pressed.entrySet()) if (now - e.getValue() < 260) dotAt(pose, buf, s, e.getKey(), z, 0.34F, AMBER);
        for (int h : Jam.held.values()) dotAt(pose, buf, s, Hit.value(h), z, 0.34F, AMBER);
        Key k = Jam.key();
        int hint = Jam.hint();
        if (Jam.mode == Jam.CHORDS || Jam.mode == Jam.LICKS) for (int i = 0; i < 8; i++) {
            float x = -9.4F + i * 2.69F;
            boolean lick = Jam.mode == Jam.LICKS, is = i == (lick ? Jam.lick : Jam.chord), next = !lick && i == hint;
            String n = lick ? lick(i) : k.chordName(i);
            board(pose, buf, String.valueOf(i + 1), x, 19.2F + (lick ? i % 2 * 1.4F : 0), z - 3.2F, 0.09F, next ? GREEN : is ? AMBER : 0xFFBFAF98);
            board(pose, buf, n, x, 18.0F + (lick ? i % 2 * 1.4F : 0), z - 3.2F, lick ? fit(n, 0.06F, 5.1F) : 0.125F, next ? GREEN : is ? AMBER : CREAM);
        } else if (Jam.mode == Jam.SOLO) for (int n = 36; n <= 83; n++) if (k.fits(Jam.scale, n)) dotAt(pose, buf, s, n, z, 0.24F, k.tonic(n) ? AMBER : 0xFFE0D2BA);
        pose.popPose();
        for (int h = 0; h < 2; h++) {
            float down = s.dip[h].down();
            arm(p, h == 1, new Vector3f(-s.keyX[h] * 0.9375F, 15.9F + 1.0F * (1 - down), z + 1.2F).div(16), new Vector3f(h == 0 ? 0.42F : -0.42F, -0.42F, 0.80F), new Vector3f(0, 1, 0), pose, buf, light);
        }
    }

    private static void dotAt(PoseStack pose, MultiBufferSource buf, PlayState s, int note, float z, float size, int color) {
        boolean black = PlayState.black(note);
        pose.pushPose();
        pose.translate(-s.keyX(note) * 0.9375F, black ? 15.0F : 14.55F, z + (black ? -1.2F : 1.1F));
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        mark(pose, buf, "\u25CF", size * 0.5F, color);
        pose.popPose();
    }

    private static void board(PoseStack pose, MultiBufferSource buf, String s, float x, float y, float z, float size, int color) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.XP.rotationDegrees(-25));
        mark(pose, buf, s, size, color);
        pose.popPose();
    }

    /** Глаза над клавиатурой: пиксели её модели и наклон взгляда. */
    private static final float EYE_Y = 27.5F, EYE_Z = 13, LOOK = 22.1F;

    /** Клавиатура перед игроком, обе руки на клавишах, аккорды подписаны над ними, нажатые клавиши светятся. */
    private static void keys(LocalPlayer p, PlayState s, PoseStack pose, MultiBufferSource buf, int light) {
        long now = Util.getMillis();
        Act a = Tricks.act(s, now);
        pose.translate(0, Mth.sin(now / 900F) * 0.003F, 0);
        pose.mulPose(Axis.XP.rotationDegrees(LOOK));
        pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
        pose.translate(0, -EYE_Y, -EYE_Z);                                 // дальше — пиксели модели клавиатуры
        pose.pushPose();
        pose.scale(16, 16, 16);
        pose.translate(0, 0.5F, 0);
        Baked.item(p.getMainHandItem(), pose, buf, light);
        pose.popPose();
        for (Map.Entry<Integer, Long> e : s.pressed.entrySet()) if (now - e.getValue() < 260) key(pose, buf, e.getKey(), 0.34F, AMBER);
        for (int h : Jam.held.values()) key(pose, buf, PlayState.shown(Hit.value(h)), 0.34F, AMBER);
        Key k = Jam.key();
        int hint = Jam.hint();
        if (Jam.mode == Jam.CHORDS || Jam.mode == Jam.LICKS) {
            float pulse = 0.5F + 0.5F * Mth.sin(now / 110F);
            for (int i = 0; i < 8; i++) {
                float x = -9.4F + i * 2.69F;
                if (Jam.mode == Jam.LICKS) {
                    String n = lick(i);
                    flat(pose, buf, String.valueOf(i + 1), x, 19.4F + i % 2 * 1.5F, 0.10F, i == Jam.lick ? AMBER : 0xFFBFAF98);
                    flat(pose, buf, n, x, 18.3F + i % 2 * 1.5F, fit(n, i == Jam.lick ? 0.068F : 0.058F, 5.1F), i == Jam.lick ? AMBER : CREAM);
                    continue;
                }
                boolean is = i == Jam.chord, next = i == hint;
                float up = next ? 0.3F + pulse * 0.3F : 0;
                flat(pose, buf, String.valueOf(i + 1), x, 19.9F + up, 0.095F, next ? GREEN : is ? AMBER : 0xFFBFAF98);
                flat(pose, buf, k.chordName(i), x, 18.3F + up, next ? 0.16F : 0.135F, next ? GREEN : is ? AMBER : CREAM);
            }
        } else if (Jam.mode == Jam.SOLO) for (int n = 48; n <= 84; n++) {    // ноты гаммы точками; тоника янтарная, ноты аккорда зелёные
            if (!k.fits(Jam.scale, n)) continue;
            int up = hint < 0 ? -1 : Math.floorMod(n - k.chordPitch(hint), 12);
            boolean chord = up == 0 || up == 7 || up >= 0 && up == (k.chordQ(hint) == 1 ? 3 : 4);
            key(pose, buf, n, chord ? 0.27F : 0.22F, chord ? 0xFF6FD45C : k.tonic(n) ? AMBER : 0xFFE0D2BA);
        }
        for (int h = 0; h < 2; h++) {
            float down = s.dip[h].down(), x = -s.keyX[h];
            Vector3f to = new Vector3f(x, 15.6F + 1.2F * (1 - down), 3.4F);
            if (a != null && a.free[h] > 0) {
                float high = Mth.clamp((Poses.KEYS_Y - a.hand[h][1]) / 16, 0, 1);   // поднятые руки остаются на виду
                to.lerp(new Vector3f(-a.hand[h][0], 24.5F - a.hand[h][1] - 7 * high, a.hand[h][2] - Poses.KEYS_Z + 1 - 6 * high), a.free[h]);
            }
            pose.pushPose();
            pose.scale(16, 16, 16);
            arm(p, h == 1, to.div(16), new Vector3f(h == 0 ? 0.52F : -0.52F, -0.50F, 0.72F), new Vector3f(0, 1, 0), pose, buf, light);
            pose.popPose();
        }
    }

    /** Огонёк на клавише. */
    private static void key(PoseStack pose, MultiBufferSource buf, int note, float size, int color) {
        boolean black = PlayState.black(note);
        pose.pushPose();
        pose.translate(-PlayState.keyAt(note), black ? 15.55F : 15.02F, black ? 1.5F : 3.1F);
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        mark(pose, buf, "\u25CF", size * 0.5F, color);
        pose.popPose();
    }

    /** Подпись над клавиатурой, лицом к игроку. */
    private static void flat(PoseStack pose, MultiBufferSource buf, String s, float x, float y, float size, int color) {
        pose.pushPose();
        pose.translate(x, y, -3.0F);
        pose.mulPose(Axis.XP.rotationDegrees(-LOOK));
        mark(pose, buf, s, size, color);
        pose.popPose();
    }

    private static void mark(PoseStack pose, MultiBufferSource buf, String s, float size, int color) {
        Font f = Minecraft.getInstance().font;
        pose.scale(size, -size, size);
        f.drawInBatch8xOutline(Component.literal(s).getVisualOrderText(), -f.width(s) / 2F + 0.5F, -4, color, DARK, pose.last().pose(), buf, LightTexture.FULL_BRIGHT);
    }

    /** Микрофон: внизу справа, а пока поёшь — у самого рта. */
    private static void mic(LocalPlayer p, PlayState s, PoseStack pose, MultiBufferSource buf, int light) {
        long now = Util.getMillis();
        float up = s.mic, shake = s.shout ? s.mouth * 0.006F * Mth.sin(now * 0.05F) : 0;
        Vector3f hand = new Vector3f(0.46F, -0.52F, -0.74F).lerp(new Vector3f(0.25F, -0.45F, -0.66F), up).add(shake, Mth.sin(now / 900F) * 0.004F + shake, 0), to = new Vector3f(-0.10F, 0.92F, 0.10F).lerp(new Vector3f(-0.34F, 0.80F, 0.28F), up).normalize();
        Act a = s.trick != null && s.trick.kind == Trick.MIC ? Tricks.act(s, now) : null;
        float fly = 0;
        if (a != null) {
            hand.lerp(new Vector3f(0.27F, -0.42F - 0.03F * (a.hand[0][1] - 5), -0.78F), a.free[0]);
            fly = a.fly[0] * 0.034F;
            if (fly > 0) to.rotateX(-a.twirl[0]);
        }
        pose.pushPose();
        pose.translate(hand.x, hand.y + 0.02F + fly, hand.z);
        Baked.mic(pose, buf, light, to, 0.62F);
        pose.popPose();
        arm(p, false, hand, new Vector3f(0.42F, -0.80F, 0.44F), new Vector3f(0, 0.5F, 0.86F), pose, buf, light);
    }

    /** Кисть в точку, рука уходит в сторону elbow. */
    private static void arm(LocalPlayer p, boolean left, Vector3f hand, Vector3f elbow, Vector3f roll, PoseStack pose, MultiBufferSource buf, int light) {
        PlayerRenderer r = (PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().<net.minecraft.client.player.AbstractClientPlayer>getRenderer(p);
        pose.pushPose();
        pose.translate(hand.x, hand.y, hand.z);
        Baked.axes(pose, axes(new Vector3f(elbow).negate(), roll));
        pose.translate((left ? -6 : 6) / 16F, -12 / 16F, 0);
        Poses.off = true;
        try {
            if (left) r.renderLeftHand(pose, buf, light, p);
            else r.renderRightHand(pose, buf, light, p);
        } finally {
            Poses.off = false;
        }
        pose.popPose();
    }

    // ---------------------------------------------------------------- подписи на грифе (оси и единицы гитары)
    private static void text(PoseStack pose, MultiBufferSource buf, String s, float x, float y, float z, float size, int color) {
        Font f = Minecraft.getInstance().font;
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.ZP.rotationDegrees(-90));                        // читается вдоль грифа, от головы к деке
        pose.scale(size, -size, size);
        f.drawInBatch8xOutline(Component.literal(s).getVisualOrderText(), -f.width(s) / 2F, -4, color, DARK, pose.last().pose(), buf, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    private static String lick(int i) { return Component.translatable(com.soundgarden.music.Licks.name(Jam.inst(), Jam.mood(), i)).getString(); }

    /** Длинное слово — помельче, чтобы не налезало на соседнее. */
    private static float fit(String s, float size, float room) { return Math.min(size, room / Math.max(1, Minecraft.getInstance().font.width(s))); }

    private static void labels(PoseStack pose, MultiBufferSource buf, int inst) {
        if (Jam.mode == Jam.LICKS) {
            for (int i = 0; i < 8; i++) {
                float y = Jam.labelY(i);
                String n = (i + 1) + " " + lick(i);
                text(pose, buf, n, 4.0F - i % 3 * 1.05F, y, 2.2F, fit(n, i == Jam.lick ? 0.105F : 0.09F, 5.6F), i == Jam.lick ? AMBER : CREAM);
            }
            return;
        }
        Key k = Jam.key();
        int hint = Jam.hint();
        float pulse = 0.5F + 0.5F * Mth.sin(Util.getMillis() / 110F);
        for (int i = 0; i < 8; i++) {
            boolean now = i == Jam.chord, next = i == hint;
            String n = k.chordName(i);
            if (inst == Hit.BASS) n = n.replace("m", "");
            float y = Jam.labelY(i), up = next ? 0.35F + pulse * 0.25F : 0;
            text(pose, buf, String.valueOf(i + 1), 4.1F + up, y, 2.2F, 0.10F, next ? GREEN : now ? AMBER : 0xFFBFAF98);
            text(pose, buf, n, 2.6F + up, y, 2.2F, next ? 0.15F : 0.125F, next ? GREEN : now ? AMBER : CREAM);
        }
    }

    /** Ноты под клавишами: в соло — точки гаммы (тоника янтарная, ноты звучащего аккорда зелёные); прижатые светятся. */
    private static void dots(PoseStack pose, MultiBufferSource buf, int inst) {
        Key k = Jam.key();
        int hint = Jam.hint();
        if (Jam.mode == Jam.SOLO) for (int r = 0; r < 4; r++) for (int c = 0; c < 10; c++) {
            int n = Jam.note(r, c), fret = n - Jam.open(r), up = hint < 0 ? -1 : Math.floorMod(n - k.chordPitch(hint), 12);
            if (fret < 0 || fret > 19) continue;
            boolean chord = up == 0 || up == 7 || up >= 0 && up == (k.chordQ(hint) == 1 ? 3 : 4);
            dot(pose, buf, r, fret, chord ? 0.10F : 0.08F, chord ? GREEN : k.tonic(n) ? AMBER : 0xFFE9DCC4);
        }
        for (Map.Entry<Integer, Integer> e : Jam.held.entrySet()) {
            int r = Jam.place(e.getKey()) / 10;
            dot(pose, buf, r, Hit.value(e.getValue()) - Jam.open(r), 0.17F, AMBER);
        }
        String s = Jam.mode == Jam.SOLO ? k.name() + "  " + Component.translatable("scale.soundgarden." + Key.SCALES[Jam.scale]).getString() : String.valueOf(Jam.neck);
        text(pose, buf, s, 3.0F, Jam.mode == Jam.SOLO ? 14 : PlayState.fretY(Math.min(16, Jam.neck)), 2.2F, 0.12F, CREAM);
    }

    private static void dot(PoseStack pose, MultiBufferSource buf, int string, int fret, float size, int color) {
        text(pose, buf, "\u25CF", -0.75F + string * 0.5F, PlayState.fretY(Math.max(0, Math.min(19, fret))) + 0.4F, 2.35F + size, size, color);
    }

    // ---------------------------------------------------------------- палочки
    private static void sticks(LocalPlayer p, PlayState s, String what, PoseStack pose, MultiBufferSource buf, int light) {
        Act a = Tricks.act(s, Util.getMillis());
        for (int h = 0; h < 2; h++) {
            int d = h == 0 ? 1 : -1;
            float down = s.sticks.low(h), lift = (1 - down) * 4;              // tip уже поднят замахом: высоту самого барабана берём без него
            float side = Mth.clamp(-s.tip[h].x * 0.012F, -0.16F, 0.16F), high = Mth.clamp((9 - s.tip[h].y - lift) * 0.012F, -0.05F, 0.12F);
            Vector3f hand = new Vector3f(d * 0.40F + side, -0.44F + high * 0.8F - down * 0.10F, -0.72F - down * 0.05F);
            Vector3f to = new Vector3f(-d * 0.34F + side * 1.4F, 0.62F - down * 0.72F + high, -0.80F).normalize();
            float fly = 0;
            if (a != null && a.free[h] > 0) {                              // крутится и летает прямо перед глазами
                boolean cross = s.trick.kind == Trick.CROSS;
                hand.lerp(cross ? new Vector3f(d * (0.20F + 0.02F * (3.6F - a.hand[0][0])), -0.16F, -0.74F) : new Vector3f(d * 0.33F, -0.24F, -0.76F), a.free[h]);
                to.lerp(cross ? new Vector3f(-d * 0.78F, 0.60F, -0.15F) : new Vector3f(-d * 0.12F, 0.95F, -0.20F), a.free[h]).normalize();
                if (a.twirl[h] != 0) to.rotateZ(d * a.twirl[h]);
                fly = a.fly[h] * 0.030F;
            }
            pose.pushPose();
            pose.translate(hand.x, hand.y + 0.05F + fly, hand.z - 0.02F);
            Baked.axes(pose, axes(to, new Vector3f(0, 0, 1)));
            pose.scale(0.9F, 0.9F, 0.9F);
            pose.translate(0, -2.2F / 16, 0);
            Baked.draw(what, pose, buf, light);
            pose.popPose();
            arm(p, h == 1, hand, new Vector3f(d * 0.42F, -0.75F, 0.52F), new Vector3f(0, 0.5F, 0.86F), pose, buf, light);
        }
    }

    private FirstPerson() {}
}

package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.DuckPartyBlockEntity;
import com.zanked.dancearcade.client.arc.ArcCam;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.block.BoxingMachineBlock;
import com.zanked.dancearcade.block.CatSlapBlock;
import com.zanked.dancearcade.block.DuckPartyBlock;
import com.zanked.dancearcade.block.FeedCapybaraBlock;
import com.zanked.dancearcade.block.KingHammerBlock;
import com.zanked.dancearcade.network.ArcadeMiniActionPayload;
import com.zanked.dancearcade.network.ArcadeMiniFocusPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = DanceArcadeMod.MODID, value = Dist.CLIENT)
public class MiniArcadeCameraController {
    @Nullable private static BlockPos activePos = null;
    @Nullable private static BlockPos animPos = null;
    private static int activeKind = 0;
    private static float zoom = 0f, prevZoom = 0f;

    private static final ArcCam CAM = new ArcCam();
    @Nullable private static Vec3 aim = null;

    public static void startFocus(BlockPos pos, int kind) {
        DinoCameraController.stopFocus(true);
        MoleCameraController.stopFocus(true);
        AirHockeyCameraController.stopFocus(true);
        ClawCameraController.stopFocus(true);
        activePos = pos.immutable();
        animPos = activePos;
        activeKind = kind;
        aim = null;
        Minecraft.getInstance().setScreen(kind == ArcadeMiniFocusPayload.KIND_SHOP ? new PrizeShopScreen(activePos) : new MiniArcadeScreen(activePos, kind));
    }

    public static void stopFocus(boolean notifyServer) {
        if (notifyServer && activePos != null && activeKind != ArcadeMiniFocusPayload.KIND_SHOP) {
            PacketDistributor.sendToServer(new ArcadeMiniActionPayload(activePos, ArcadeMiniActionPayload.ACTION_LEAVE, 0f, 0f));
        }
        activePos = null;
    }

    public static boolean isCameraActive() {
        return animPos != null && (zoom > 0.001f || prevZoom > 0.001f);
    }

    public static float getSmoothProgress(float pt) {
        float t = Mth.clamp(Mth.lerp(pt, prevZoom, zoom), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    @Nullable
    private static Direction getFacing(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        BlockState st = mc.level.getBlockState(pos);
        if (st.hasProperty(DuckPartyBlock.FACING)) return st.getValue(DuckPartyBlock.FACING);
        if (st.hasProperty(KingHammerBlock.FACING)) return st.getValue(KingHammerBlock.FACING);
        if (st.hasProperty(BoxingMachineBlock.FACING)) return st.getValue(BoxingMachineBlock.FACING);
        if (st.hasProperty(CatSlapBlock.FACING)) return st.getValue(CatSlapBlock.FACING);
        if (st.hasProperty(FeedCapybaraBlock.FACING)) return st.getValue(FeedCapybaraBlock.FACING);
        return null;
    }

    private static double[] getCamParams(int kind) {
        // {forwardDist, camHeight, lookHeight}
        return switch (kind) {
            case ArcadeMiniFocusPayload.KIND_DUCK      -> new double[]{1.66, 1.52, 1.06};
            case ArcadeMiniFocusPayload.KIND_HAMMER    -> new double[]{2.75, 1.60, 1.36};
            case ArcadeMiniFocusPayload.KIND_BOXING    -> new double[]{2.10, 1.66, 1.46};
            case ArcadeMiniFocusPayload.KIND_CAT_SLAP  -> new double[]{1.52, 1.38, 0.98};
            case ArcadeMiniFocusPayload.KIND_FEED_CAPY -> new double[]{1.66, 1.42, 1.06};
            case ArcadeMiniFocusPayload.KIND_SHOP      -> new double[]{2.45, 1.50, 1.16};
            default -> new double[]{1.60, 1.50, 1.10};
        };
    }

    /** Середина автомата по горизонтали: у лавки она на границе двух блоков. */
    private static Vec3 middle(BlockPos p, Direction facing) {
        return ArcCam.world(p, facing, activeKind == ArcadeMiniFocusPayload.KIND_SHOP ? 0.5 : 0, 0, 0);
    }

    @Nullable public static BlockPos getActivePos() { return activePos; }

    /** Приз под курсором или -1. */
    public static int pickPrize(double mouseX, double mouseY, int guiW, int guiH) {
        if (activePos == null || guiW <= 0 || guiH <= 0 || zoom < 0.95f) return -1;
        Direction facing = getFacing(activePos);
        if (facing == null) return -1;
        int best = -1;
        double miss = 1.0;
        for (int i = 0; i < com.zanked.dancearcade.game.PrizeShelf.SIZE; i++) {
            float room = PrizeShopRenderer.room(i);
            double m = CAM.miss(activePos, facing, PrizeShopRenderer.slotX(i), PrizeShopRenderer.slotY(i) + 0.02, PrizeShopRenderer.slotZ(i), room * 0.7, 0.17, mouseX, mouseY, guiW, guiH);
            if (m < miss) {
                miss = m;
                best = i;
            }
        }
        return best;
    }

    /** Куда смотрит прицел (в осях модели, в блоках) — за ним поворачиваются бластеры в тире. */
    @Nullable public static Vec3 getAim() { return aim; }

    public static void updateAim(double mouseX, double mouseY, int guiW, int guiH) {
        if (activePos == null || activeKind != ArcadeMiniFocusPayload.KIND_DUCK) return;
        Direction facing = getFacing(activePos);
        if (facing == null) return;
        Vec3 hit = CAM.onDepth(activePos, facing, -0.12, mouseX, mouseY, guiW, guiH);
        if (hit != null) aim = hit;
    }

    /** Где курсор указывает на ленту: сдвиг вдоль прилавка в блоках; null — мимо. */
    @Nullable
    public static Float pickBelt(double mouseX, double mouseY, int guiW, int guiH) {
        if (activePos == null || guiW <= 0 || guiH <= 0) return null;
        Direction facing = getFacing(activePos);
        if (facing == null) return null;
        Vec3 hit = CAM.onHeight(activePos, facing, CatSlapRenderer.PLANE, mouseX, mouseY, guiW, guiH);
        return hit == null ? null : (float) hit.x;
    }

    /** Утка под прицелом или -1. */
    public static int pickDuck(DuckPartyBlockEntity be, double mouseX, double mouseY, int guiW, int guiH, float pt) {
        if (activePos == null || guiW <= 0 || guiH <= 0) return -1;
        Direction facing = getFacing(activePos);
        if (facing == null) return -1;
        int best = -1;
        double miss = 1.35;
        for (int i = 0; i < DuckPartyBlockEntity.DUCK_COUNT; i++) {
            if (be.isKnocked(i)) continue;
            Vec3 d = DuckPartyRenderer.duckAt(be, i, pt);
            double m = CAM.miss(activePos, facing, d.x, d.y, d.z, 0.0, 0.13, mouseX, mouseY, guiW, guiH);
            if (m < miss) {
                miss = m;
                best = i;
            }
        }
        return best;
    }

    @Nullable
    public static Vec3 computeBlendedCameraPos(Vec3 normalPos, float partialTick) {
        if (animPos == null) return null;
        Direction facing = getFacing(animPos);
        if (facing == null) return null;
        float ease = getSmoothProgress(partialTick);
        if (ease <= 0.001f) return null;

        double[] cp = getCamParams(activeKind);
        Vec3 mid = middle(animPos, facing);
        double tx = mid.x + facing.getStepX() * cp[0];
        double ty = animPos.getY() + cp[1];
        double tz = mid.z + facing.getStepZ() * cp[0];

        Vec3 pos = new Vec3(Mth.lerp(ease, normalPos.x, tx), Mth.lerp(ease, normalPos.y, ty), Mth.lerp(ease, normalPos.z, tz));
        CAM.setPos(pos);
        return pos;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        prevZoom = zoom;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.player.isAlive()) {
            activePos = null; animPos = null; zoom = 0f; prevZoom = 0f;
            return;
        }
        if (activePos != null) {
            double dSq = mc.player.distanceToSqr(activePos.getX() + 0.5, activePos.getY() + 0.5, activePos.getZ() + 0.5);
            if (getFacing(activePos) == null || dSq > 49.0 || !(mc.screen instanceof MiniArcadeScreen || mc.screen instanceof PrizeShopScreen)) {
                stopFocus(true);
            }
        }
        if (activePos != null) {
            zoom = Math.min(1.0f, zoom + 0.14f);
        } else if (zoom > 0f) {
            zoom = Math.max(0f, zoom - 0.15f);
            if (zoom <= 0.001f) { zoom = 0f; animPos = null; }
        }
    }

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (isCameraActive()) CAM.setFov(event.getFOV());
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!isCameraActive() || animPos == null) return;
        Direction facing = getFacing(animPos);
        if (facing == null) return;
        float pt = (float) event.getPartialTick();
        float ease = getSmoothProgress(pt);
        if (ease <= 0.001f) return;

        double[] cp = getCamParams(activeKind);
        Vec3 mid = middle(animPos, facing);
        double bx = mid.x, by = animPos.getY(), bz = mid.z;
        double camX = bx + facing.getStepX() * cp[0], camY = by + cp[1], camZ = bz + facing.getStepZ() * cp[0];
        double dx = bx - camX, dy = (by + cp[2]) - camY, dz = bz - camZ;
        double horiz = Math.sqrt(dx * dx + dz * dz);

        float targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float targetPitch = (float) Math.toDegrees(-Math.atan2(dy, horiz));
        float finalYaw = event.getYaw() + Mth.wrapDegrees(targetYaw - event.getYaw()) * ease;
        float finalPitch = Mth.lerp(ease, event.getPitch(), targetPitch);
        event.setYaw(finalYaw);
        event.setPitch(finalPitch);
        CAM.setAngles(finalYaw, finalPitch);
    }

    @SubscribeEvent public static void onRenderHand(RenderHandEvent event) { if (zoom > 0.15f) event.setCanceled(true); }

    @SubscribeEvent
    public static void onRenderGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (activePos == null) return;
        String path = event.getName().getPath();
        if (path.equals("crosshair") || path.equals("hotbar") || path.equals("experience_bar")
                || path.equals("experience_level") || path.equals("player_health")
                || path.equals("food_level") || path.equals("armor_level")
                || path.equals("selected_item_name") || path.equals("chat")) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (activePos != null) {
            var in = event.getInput();
            in.forwardImpulse = 0f; in.leftImpulse = 0f;
            in.up = false; in.down = false; in.left = false; in.right = false;
            in.jumping = false; in.shiftKeyDown = false;
        }
    }
}

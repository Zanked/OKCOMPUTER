package com.zanked.dancearcade.client;

import com.zanked.dancearcade.client.arc.ArcCam;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.block.WhacAMoleBlock;
import com.zanked.dancearcade.block.WhacAMoleBlockEntity;
import com.zanked.dancearcade.network.MoleActionPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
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
public class MoleCameraController {
    @Nullable
    private static BlockPos activePos = null;
    @Nullable
    private static BlockPos animPos = null;
    private static float zoom = 0.0f;
    private static float prevZoom = 0.0f;

    // Mouse-selected hole & smooth 3D hammer interpolation!
    private static int selectedHole = 3;
    private static float hammerX = 0.0f, prevHammerX = 0.0f;
    private static float hammerZ = 0.05f, prevHammerZ = 0.05f;
    private static float hammerY = 0.7f, prevHammerY = 0.7f;
    private static float localStrike = 0.0f, prevLocalStrike = 0.0f;

    private static final ArcCam CAM = new ArcCam();
    private static final double DIST = 1.36, HEIGHT = 1.66;

    public static void startFocus(BlockPos pos) {
        DinoCameraController.stopFocus(true);
        AirHockeyCameraController.stopFocus(true);
        ClawCameraController.stopFocus(true);
        MiniArcadeCameraController.stopFocus(true);
        activePos = pos.immutable();
        animPos = activePos;
        selectedHole = 3;
        hammerX = prevHammerX = WhacAMoleRenderer.holeX(3);
        hammerY = prevHammerY = WhacAMoleRenderer.holeY(3);
        hammerZ = prevHammerZ = WhacAMoleRenderer.holeZ(3);
        localStrike = prevLocalStrike = 0f;

        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new WhacAMoleScreen(activePos));
    }

    public static void stopFocus(boolean notifyServer) {
        if (notifyServer && activePos != null) {
            PacketDistributor.sendToServer(new MoleActionPayload(activePos, MoleActionPayload.ACTION_LEAVE, 0));
        }
        activePos = null;
    }

    @Nullable
    public static BlockPos getActivePos() { return activePos; }

    public static int getSelectedHole() { return selectedHole; }

    public static float getSmoothHammerX(float pt) { return Mth.lerp(pt, prevHammerX, hammerX); }
    public static float getSmoothHammerY(float pt) { return Mth.lerp(pt, prevHammerY, hammerY); }
    public static float getSmoothHammerZ(float pt) { return Mth.lerp(pt, prevHammerZ, hammerZ); }
    public static float getLocalStrike(float pt) { return Mth.lerp(pt, prevLocalStrike, localStrike); }

    public static void updateHoveredHole(int hole) {
        if (hole < 0 || hole >= WhacAMoleBlockEntity.HOLE_COUNT) return;
        if (selectedHole != hole) {
            selectedHole = hole;
            if (activePos != null) {
                PacketDistributor.sendToServer(new MoleActionPayload(activePos, MoleActionPayload.ACTION_HOVER, hole));
            }
        }
    }

    public static void triggerLocalStrike(int hole) {
        if (hole >= 0 && hole < WhacAMoleBlockEntity.HOLE_COUNT) {
            selectedHole = hole;
            // Snap hammer fast toward clicked hole so strike lands squarely!
            hammerX = Mth.lerp(0.65f, hammerX, WhacAMoleRenderer.holeX(hole));
            hammerY = Mth.lerp(0.65f, hammerY, WhacAMoleRenderer.holeY(hole));
            hammerZ = Mth.lerp(0.65f, hammerZ, WhacAMoleRenderer.holeZ(hole));
        }
        localStrike = 1.0f;
        prevLocalStrike = 1.0f;
    }

    public static boolean isCameraActive() {
        return animPos != null && (zoom > 0.001f || prevZoom > 0.001f);
    }

    public static float getSmoothProgress(float pt) {
        float t = Mth.clamp(Mth.lerp(pt, prevZoom, zoom), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    @Nullable
    private static WhacAMoleBlockEntity getMoleAt(@Nullable BlockPos pos) {
        if (pos == null) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        return (mc.level.getBlockEntity(pos) instanceof WhacAMoleBlockEntity be) ? be : null;
    }

    /** Норка под курсором: можно целиться и в саму норку, и в хомяка, который из неё торчит. */
    public static int pickHoleFromScreen(double mouseX, double mouseY, int guiW, int guiH) {
        if (activePos == null || guiW <= 0 || guiH <= 0) return -1;
        WhacAMoleBlockEntity be = getMoleAt(activePos);
        if (be == null) return -1;
        Direction facing = be.getBlockState().getValue(WhacAMoleBlock.FACING);
        int best = -1;
        double miss = 1.35;
        for (int i = 0; i < WhacAMoleBlockEntity.HOLE_COUNT; i++) {
            double m = CAM.miss(activePos, facing, WhacAMoleRenderer.holeX(i), WhacAMoleRenderer.holeY(i), WhacAMoleRenderer.holeZ(i), 0.14 * be.getMoleAnim(i, 1f), 0.125, mouseX, mouseY, guiW, guiH);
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
        WhacAMoleBlockEntity be = getMoleAt(animPos);
        if (be == null) return null;
        float ease = getSmoothProgress(partialTick);
        if (ease <= 0.001f) return null;

        Direction facing = be.getBlockState().getValue(WhacAMoleBlock.FACING);
        double bx = animPos.getX() + 0.5;
        double by = animPos.getY();
        double bz = animPos.getZ() + 0.5;

        float shake = be.getCabinetShake(partialTick);
        float time = be.getLevel() != null ? (be.getLevel().getGameTime() + partialTick) : 0f;
        double sx = Mth.sin(time * 3.1f) * 0.024 * shake;
        double sy = Mth.cos(time * 3.5f) * 0.018 * shake;

        // Perfect ergonomic close-up over the large 1.18x cabinet (all 7 holes + LED score crystal clear!)
        double targetX = bx + facing.getStepX() * DIST + sx;
        double targetY = by + HEIGHT + sy;
        double targetZ = bz + facing.getStepZ() * DIST;

        Vec3 pos = new Vec3(
                Mth.lerp(ease, normalPos.x, targetX),
                Mth.lerp(ease, normalPos.y, targetY),
                Mth.lerp(ease, normalPos.z, targetZ)
        );
        CAM.setPos(pos);
        return pos;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        prevZoom = zoom;
        prevHammerX = hammerX;
        prevHammerZ = hammerZ;
        prevHammerY = hammerY;
        prevLocalStrike = localStrike;

        localStrike *= 0.65f;
        if (localStrike < 0.008f) localStrike = 0f;

        if (selectedHole >= 0 && selectedHole < WhacAMoleBlockEntity.HOLE_COUNT) {
            float tx = WhacAMoleRenderer.holeX(selectedHole), ty = WhacAMoleRenderer.holeY(selectedHole);
            float tz = WhacAMoleRenderer.holeZ(selectedHole);
            hammerX += (tx - hammerX) * 0.45f;
            hammerY += (ty - hammerY) * 0.45f;
            hammerZ += (tz - hammerZ) * 0.45f;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.player.isAlive()) {
            activePos = null;
            animPos = null;
            zoom = 0f;
            prevZoom = 0f;
            return;
        }

        if (activePos != null) {
            WhacAMoleBlockEntity be = getMoleAt(activePos);
            double distSq = mc.player.distanceToSqr(activePos.getX() + 0.5, activePos.getY() + 0.5, activePos.getZ() + 0.5);
            if (be == null || distSq > 36.0 || !(mc.screen instanceof WhacAMoleScreen)) {
                stopFocus(true);
            }
        }

        if (activePos != null) {
            zoom = Math.min(1.0f, zoom + 0.14f);
        } else if (zoom > 0.0f) {
            zoom = Math.max(0.0f, zoom - 0.15f);
            if (zoom <= 0.001f) {
                zoom = 0.0f;
                animPos = null;
            }
        }
    }

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (isCameraActive()) {
            CAM.setFov(event.getFOV());
        }
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!isCameraActive() || animPos == null) return;
        WhacAMoleBlockEntity be = getMoleAt(animPos);
        if (be == null) return;

        float pt = (float) event.getPartialTick();
        float ease = getSmoothProgress(pt);
        if (ease <= 0.001f) return;

        Direction facing = be.getBlockState().getValue(WhacAMoleBlock.FACING);
        double bx = animPos.getX() + 0.5;
        double by = animPos.getY();
        double bz = animPos.getZ() + 0.5;

        double camX = bx + facing.getStepX() * DIST;
        double camY = by + HEIGHT;
        double camZ = bz + facing.getStepZ() * DIST;

        double lookX = bx;
        double lookY = by + 0.98;
        double lookZ = bz;

        double dx = lookX - camX;
        double dy = lookY - camY;
        double dz = lookZ - camZ;
        double horiz = Math.sqrt(dx * dx + dz * dz);

        float targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float targetPitch = (float) Math.toDegrees(-Math.atan2(dy, horiz));

        float baseYaw = event.getYaw();
        float basePitch = event.getPitch();
        float deltaYaw = Mth.wrapDegrees(targetYaw - baseYaw);

        float finalYaw = baseYaw + deltaYaw * ease;
        float finalPitch = Mth.lerp(ease, basePitch, targetPitch);

        event.setYaw(finalYaw);
        event.setPitch(finalPitch);
        CAM.setAngles(finalYaw, finalPitch);

        float shake = be.getCabinetShake(pt);
        if (shake > 0.01f) {
            float time = be.getLevel() != null ? (be.getLevel().getGameTime() + pt) : 0f;
            event.setRoll(event.getRoll() + Mth.sin(time * 2.9f) * 3.2f * shake * ease);
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (zoom > 0.15f) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRenderGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (activePos == null) return;
        // Hide crosshair, hotbar, and survival bars so the arcade screen is 100% clean & uncluttered!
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

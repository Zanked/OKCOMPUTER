package com.zanked.dancearcade.client;

import com.zanked.dancearcade.client.arc.ArcCam;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.block.AirHockeyBlock;
import com.zanked.dancearcade.block.AirHockeyBlockEntity;
import com.zanked.dancearcade.network.AirHockeyActionPayload;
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
public class AirHockeyCameraController {
    @Nullable private static BlockPos activePos = null;
    @Nullable private static BlockPos animPos = null;
    private static int localSide = 1; // 1 = +Z front (Red), 2 = -Z far (Cyan)
    private static float zoom = 0.0f;
    private static float prevZoom = 0.0f;

    // Local mallet client prediction + throttled server sync
    private static float predX = 0f, prevPredX = 0f, targetX = 0f;
    private static float predZ = 0.42f, prevPredZ = 0.42f, targetZ = 0.42f;
    private static float lastSentX = 999f, lastSentZ = 999f;

    private static final ArcCam CAM = new ArcCam();
    /** Смотрим на стол из-под табло. */
    private static final double DIST = 1.62, HEIGHT = 2.12;

    public static void startFocus(BlockPos pos, int side) {
        DinoCameraController.stopFocus(true);
        MoleCameraController.stopFocus(true);
        ClawCameraController.stopFocus(true);
        MiniArcadeCameraController.stopFocus(true);
        activePos = pos.immutable();
        animPos = activePos;
        localSide = (side == 2) ? 2 : 1;
        float startZ = (localSide == 1) ? 0.42f : -0.42f;
        predX = prevPredX = targetX = 0f;
        predZ = prevPredZ = targetZ = startZ;
        lastSentX = 999f; lastSentZ = 999f;

        Minecraft.getInstance().setScreen(new AirHockeyScreen(activePos));
    }

    public static void stopFocus(boolean notifyServer) {
        if (notifyServer && activePos != null) {
            PacketDistributor.sendToServer(new AirHockeyActionPayload(activePos, AirHockeyActionPayload.ACTION_LEAVE, 0f, 0f));
        }
        activePos = null;
    }

    @Nullable public static BlockPos getActivePos() { return activePos; }
    public static int getLocalSide() { return localSide; }
    public static float getPredictedX(float pt) { return Mth.lerp(pt, prevPredX, predX); }
    public static float getPredictedZ(float pt) { return Mth.lerp(pt, prevPredZ, predZ); }

    public static boolean isCameraActive() {
        return animPos != null && (zoom > 0.001f || prevZoom > 0.001f);
    }

    public static float getSmoothProgress(float pt) {
        float t = Mth.clamp(Mth.lerp(pt, prevZoom, zoom), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    @Nullable
    private static AirHockeyBlockEntity getTableAt(@Nullable BlockPos pos) {
        if (pos == null) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        return (mc.level.getBlockEntity(pos) instanceof AirHockeyBlockEntity be) ? be : null;
    }

    public static void updateCursorFromScreen(double mouseX, double mouseY, int guiW, int guiH, AirHockeyBlockEntity be) {
        if (activePos == null || guiW <= 0 || guiH <= 0) return;

        Vec3 hit = CAM.onHeight(activePos, be.getBlockState().getValue(AirHockeyBlock.FACING), AirHockeyRenderer.PLANE, mouseX, mouseY, guiW, guiH);
        if (hit == null) return;
        double lx = hit.x / AirHockeyRenderer.RINK, lz = hit.z / AirHockeyRenderer.RINK;

        boolean isSide1 = (localSide == 1);
        targetX = AirHockeyBlockEntity.clampMalletX((float) lx);
        targetZ = AirHockeyBlockEntity.clampMalletZ((float) lz, isSide1);
    }

    @Nullable
    public static Vec3 computeBlendedCameraPos(Vec3 normalPos, float partialTick) {
        if (animPos == null) return null;
        AirHockeyBlockEntity be = getTableAt(animPos);
        if (be == null) return null;
        float ease = getSmoothProgress(partialTick);
        if (ease <= 0.001f) return null;

        Direction facing = be.getBlockState().getValue(AirHockeyBlock.FACING);
        float sideSign = (localSide == 1) ? 1.0f : -1.0f;

        double bx = animPos.getX() + 0.5;
        double by = animPos.getY();
        double bz = animPos.getZ() + 0.5;

        // Ergonomic arcade viewpoint behind the player's own goal looking smoothly over the entire neon rink!
        double targetX = bx + facing.getStepX() * DIST * sideSign;
        double targetY = by + HEIGHT;
        double targetZ = bz + facing.getStepZ() * DIST * sideSign;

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
        prevPredX = predX;
        prevPredZ = predZ;

        predX += (targetX - predX) * 0.78f;
        predZ += (targetZ - predZ) * 0.78f;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.player.isAlive()) {
            activePos = null;
            animPos = null;
            zoom = 0f;
            prevZoom = 0f;
            return;
        }

        if (activePos != null) {
            AirHockeyBlockEntity be = getTableAt(activePos);
            double distSq = mc.player.distanceToSqr(activePos.getX() + 0.5, activePos.getY() + 0.5, activePos.getZ() + 0.5);
            if (be == null || distSq > 49.0 || !(mc.screen instanceof AirHockeyScreen)) {
                stopFocus(true);
            } else {
                // Send mallet position to server whenever cursor moves (at most 20/sec)
                if (Math.abs(targetX - lastSentX) > 0.002f || Math.abs(targetZ - lastSentZ) > 0.003f) {
                    lastSentX = targetX;
                    lastSentZ = targetZ;
                    PacketDistributor.sendToServer(new AirHockeyActionPayload(activePos, AirHockeyActionPayload.ACTION_MOVE, targetX, targetZ));
                }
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
        AirHockeyBlockEntity be = getTableAt(animPos);
        if (be == null) return;

        float pt = (float) event.getPartialTick();
        float ease = getSmoothProgress(pt);
        if (ease <= 0.001f) return;

        Direction facing = be.getBlockState().getValue(AirHockeyBlock.FACING);
        float sideSign = (localSide == 1) ? 1.0f : -1.0f;

        double bx = animPos.getX() + 0.5;
        double by = animPos.getY();
        double bz = animPos.getZ() + 0.5;

        double camX = bx + facing.getStepX() * DIST * sideSign;
        double camY = by + HEIGHT;
        double camZ = bz + facing.getStepZ() * DIST * sideSign;

        double lookX = bx - facing.getStepX() * 0.06 * sideSign;
        double lookY = by + 0.88;
        double lookZ = bz - facing.getStepZ() * 0.06 * sideSign;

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
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (zoom > 0.15f) event.setCanceled(true);
    }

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

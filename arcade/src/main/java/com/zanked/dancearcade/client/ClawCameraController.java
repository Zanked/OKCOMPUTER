package com.zanked.dancearcade.client;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.block.ClawMachineBlock;
import com.zanked.dancearcade.block.ClawMachineBlockEntity;
import com.zanked.dancearcade.network.ClawActionPayload;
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
public class ClawCameraController {
    @Nullable private static BlockPos activePos = null;
    @Nullable private static BlockPos animPos = null;
    private static float zoom = 0f, prevZoom = 0f;

    private static float predX = 0f, prevPredX = 0f, targetX = 0f;
    private static float predZ = 0f, prevPredZ = 0f, targetZ = 0f;
    private static float joyX = 0f, prevJoyX = 0f;
    private static float joyZ = 0f, prevJoyZ = 0f;
    private static float lastSentX = 999f, lastSentZ = 999f;

    public static void startFocus(BlockPos pos) {
        DinoCameraController.stopFocus(true);
        MoleCameraController.stopFocus(true);
        AirHockeyCameraController.stopFocus(true);
        MiniArcadeCameraController.stopFocus(true);
        activePos = pos.immutable();
        animPos = activePos;
        predX = prevPredX = targetX = 0f;
        predZ = prevPredZ = targetZ = 0f;
        joyX = prevJoyX = joyZ = prevJoyZ = 0f;
        lastSentX = 999f; lastSentZ = 999f;
        Minecraft.getInstance().setScreen(new ClawMachineScreen(activePos));
    }

    public static void stopFocus(boolean notifyServer) {
        if (notifyServer && activePos != null) {
            PacketDistributor.sendToServer(new ClawActionPayload(activePos, ClawActionPayload.ACTION_LEAVE, 0f, 0f));
        }
        activePos = null;
    }

    @Nullable public static BlockPos getActivePos() { return activePos; }
    public static float getPredictedX(float pt) { return Mth.lerp(pt, prevPredX, predX); }
    public static float getPredictedZ(float pt) { return Mth.lerp(pt, prevPredZ, predZ); }
    public static float getPredictedJoyX(float pt) { return Mth.lerp(pt, prevJoyX, joyX); }
    public static float getPredictedJoyZ(float pt) { return Mth.lerp(pt, prevJoyZ, joyZ); }

    public static boolean isCameraActive() {
        return animPos != null && (zoom > 0.001f || prevZoom > 0.001f);
    }

    public static float getSmoothProgress(float pt) {
        float t = Mth.clamp(Mth.lerp(pt, prevZoom, zoom), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    @Nullable
    private static ClawMachineBlockEntity getAt(@Nullable BlockPos pos) {
        if (pos == null) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        return (mc.level.getBlockEntity(pos) instanceof ClawMachineBlockEntity be) ? be : null;
    }

    public static void updateCursor(double mouseX, double mouseY, int guiW, int guiH) {
        if (guiW <= 0 || guiH <= 0) return;
        // Map centered play window smoothly to claw X/Z bounds
        float nx = (float) ((mouseX / guiW - 0.5) * 2.5);
        float ny = (float) ((mouseY / guiH - 0.5) * 2.5);
        targetX = ClawMachineBlockEntity.clampX(nx * 0.35f);
        targetZ = ClawMachineBlockEntity.clampZ(ny * 0.22f);
    }

    @Nullable
    public static Vec3 computeBlendedCameraPos(Vec3 normalPos, float partialTick) {
        if (animPos == null) return null;
        ClawMachineBlockEntity be = getAt(animPos);
        if (be == null) return null;
        float ease = getSmoothProgress(partialTick);
        if (ease <= 0.001f) return null;

        Direction facing = be.getBlockState().getValue(ClawMachineBlock.FACING);
        double bx = animPos.getX() + 0.5;
        double by = animPos.getY();
        double bz = animPos.getZ() + 0.5;

        double tx = bx + facing.getStepX() * 1.74;
        double ty = by + 1.72;
        double tz = bz + facing.getStepZ() * 1.74;

        return new Vec3(
                Mth.lerp(ease, normalPos.x, tx),
                Mth.lerp(ease, normalPos.y, ty),
                Mth.lerp(ease, normalPos.z, tz)
        );
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        prevZoom = zoom;
        prevPredX = predX; prevPredZ = predZ;
        prevJoyX = joyX;   prevJoyZ = joyZ;

        float dx = targetX - predX;
        float dz = targetZ - predZ;
        predX += dx * 0.56f;
        predZ += dz * 0.56f;
        joyX += (Mth.clamp(dx * 5.0f, -1f, 1f) - joyX) * 0.40f;
        joyZ += (Mth.clamp(dz * 5.0f, -1f, 1f) - joyZ) * 0.40f;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.player.isAlive()) {
            activePos = null; animPos = null; zoom = 0f; prevZoom = 0f;
            return;
        }

        if (activePos != null) {
            ClawMachineBlockEntity be = getAt(activePos);
            double distSq = mc.player.distanceToSqr(activePos.getX() + 0.5, activePos.getY() + 0.5, activePos.getZ() + 0.5);
            if (be == null || distSq > 49.0 || !(mc.screen instanceof ClawMachineScreen)) {
                stopFocus(true);
            } else if (be.getPhase() == 0) {
                if (Math.abs(targetX - lastSentX) > 0.002f || Math.abs(targetZ - lastSentZ) > 0.002f) {
                    lastSentX = targetX; lastSentZ = targetZ;
                    PacketDistributor.sendToServer(new ClawActionPayload(activePos, ClawActionPayload.ACTION_MOVE, targetX, targetZ));
                }
            } else {
                predX = be.getClawX(1.0f);
                predZ = be.getClawZ(1.0f);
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
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!isCameraActive() || animPos == null) return;
        ClawMachineBlockEntity be = getAt(animPos);
        if (be == null) return;

        float pt = (float) event.getPartialTick();
        float ease = getSmoothProgress(pt);
        if (ease <= 0.001f) return;

        Direction facing = be.getBlockState().getValue(ClawMachineBlock.FACING);
        double bx = animPos.getX() + 0.5;
        double by = animPos.getY();
        double bz = animPos.getZ() + 0.5;

        double camX = bx + facing.getStepX() * 1.74;
        double camY = by + 1.72;
        double camZ = bz + facing.getStepZ() * 1.74;

        double lookX = bx;
        double lookY = by + 1.40;
        double lookZ = bz;

        double dx = lookX - camX, dy = lookY - camY, dz = lookZ - camZ;
        double horiz = Math.sqrt(dx * dx + dz * dz);

        float targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float targetPitch = (float) Math.toDegrees(-Math.atan2(dy, horiz));
        float deltaYaw = Mth.wrapDegrees(targetYaw - event.getYaw());

        event.setYaw(event.getYaw() + deltaYaw * ease);
        event.setPitch(Mth.lerp(ease, event.getPitch(), targetPitch));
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

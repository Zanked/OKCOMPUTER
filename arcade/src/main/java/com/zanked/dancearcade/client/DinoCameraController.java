package com.zanked.dancearcade.client;

import com.zanked.dancearcade.client.arc.ArcCam;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.block.DinoDentistBlock;
import com.zanked.dancearcade.block.DinoDentistBlockEntity;
import com.zanked.dancearcade.network.DinoActionPayload;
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
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = DanceArcadeMod.MODID, value = Dist.CLIENT)
public class DinoCameraController {
    @Nullable
    private static BlockPos activePos = null;
    @Nullable
    private static BlockPos animPos = null;
    private static float zoom = 0.0f;
    private static float prevZoom = 0.0f;
    private static int selectedTooth = 5;

    private static final ArcCam CAM = new ArcCam();
    /** Камера над столом: видны все 11 нижних зубов. */
    private static final double DIST = 0.68, HEIGHT = 0.58;

    public static void startFocus(BlockPos pos) {
        MoleCameraController.stopFocus(true);
        AirHockeyCameraController.stopFocus(true);
        ClawCameraController.stopFocus(true);
        MiniArcadeCameraController.stopFocus(true);
        activePos = pos.immutable();
        animPos = activePos;
        DinoDentistBlockEntity be = getDinoAt(activePos);
        if (be != null) {
            selectedTooth = be.getHoveredTooth();
            ensureValidSelection(be);
        }
        Minecraft.getInstance().setScreen(new DinoDentistScreen(activePos));
    }

    public static void stopFocus(boolean notifyServer) {
        if (notifyServer && activePos != null) {
            PacketDistributor.sendToServer(new DinoActionPayload(activePos, DinoActionPayload.ACTION_LEAVE, 0));
        }
        activePos = null;
    }

    @Nullable
    public static BlockPos getActivePos() { return activePos; }

    public static int getSelectedTooth() { return selectedTooth; }

    public static void updateHoveredTooth(int tooth) {
        if (tooth < 0 || tooth >= DinoDentistBlockEntity.TOOTH_COUNT) return;
        if (selectedTooth != tooth) {
            selectedTooth = tooth;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                mc.player.playSound(DanceArcadeMod.DINO_TICK.get(), 0.35f, 0.96f + tooth * 0.025f);
            }
            if (activePos != null) {
                PacketDistributor.sendToServer(new DinoActionPayload(activePos, DinoActionPayload.ACTION_HOVER, tooth));
            }
        }
    }

    public static boolean isCameraActive() {
        return animPos != null && (zoom > 0.001f || prevZoom > 0.001f);
    }

    public static float getSmoothProgress(float partialTick) {
        float t = Mth.clamp(Mth.lerp(partialTick, prevZoom, zoom), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    @Nullable
    private static DinoDentistBlockEntity getDinoAt(@Nullable BlockPos pos) {
        if (pos == null) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        return (mc.level.getBlockEntity(pos) instanceof DinoDentistBlockEntity be) ? be : null;
    }

    /** Зуб под курсором: ближайший на экране из ещё не нажатых. */
    public static int pickToothFromScreen(double mouseX, double mouseY, int guiW, int guiH, DinoDentistBlockEntity be) {
        if (activePos == null || guiW <= 0 || guiH <= 0) return -1;
        Direction facing = be.getBlockState().getValue(DinoDentistBlock.FACING);
        int best = -1;
        double miss = 1.6;
        for (int i = 0; i < DinoDentistBlockEntity.TOOTH_COUNT; i++) {
            if (be.isToothPressed(i)) continue;
            double m = CAM.miss(activePos, facing, DinoDentistRenderer.toothX(i), DinoDentistRenderer.toothY(), DinoDentistRenderer.toothZ(i), 0.0, 0.035, mouseX, mouseY, guiW, guiH);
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
        DinoDentistBlockEntity be = getDinoAt(animPos);
        if (be == null) return null;

        float ease = getSmoothProgress(partialTick);
        if (ease <= 0.001f) return null;

        Direction facing = be.getBlockState().getValue(DinoDentistBlock.FACING);
        double bx = animPos.getX() + 0.5;
        double by = animPos.getY();
        double bz = animPos.getZ() + 0.5;

        float shake = be.getBiteShake(partialTick);
        float time = be.getLevel() != null ? (be.getLevel().getGameTime() + partialTick) : 0f;
        double shakeX = Mth.sin(time * 3.1f) * 0.025 * shake;
        double shakeY = Mth.cos(time * 3.7f) * 0.020 * shake;

        // Elevated crisp tabletop angle so ALL 11 lower teeth are wide open & super easy to click!
        double targetX = bx + facing.getStepX() * DIST + shakeX;
        double targetY = by + HEIGHT + shakeY;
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

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.player.isAlive()) {
            activePos = null;
            animPos = null;
            zoom = 0.0f;
            prevZoom = 0.0f;
            return;
        }

        if (activePos != null) {
            DinoDentistBlockEntity be = getDinoAt(activePos);
            double distSq = mc.player.distanceToSqr(activePos.getX() + 0.5, activePos.getY() + 0.5, activePos.getZ() + 0.5);
            if (be == null || distSq > 36.0 || !(mc.screen instanceof DinoDentistScreen)) {
                stopFocus(true);
            } else {
                ensureValidSelection(be);
            }
        }

        if (activePos != null) {
            zoom = Math.min(1.0f, zoom + 0.13f);
        } else if (zoom > 0.0f) {
            zoom = Math.max(0.0f, zoom - 0.14f);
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
        DinoDentistBlockEntity be = getDinoAt(animPos);
        if (be == null) return;

        float pt = (float) event.getPartialTick();
        float ease = getSmoothProgress(pt);
        if (ease <= 0.001f) return;

        Direction facing = be.getBlockState().getValue(DinoDentistBlock.FACING);
        double bx = animPos.getX() + 0.5;
        double by = animPos.getY();
        double bz = animPos.getZ() + 0.5;

        double camX = bx + facing.getStepX() * DIST;
        double camY = by + HEIGHT;
        double camZ = bz + facing.getStepZ() * DIST;

        double lookX = bx + facing.getStepX() * 0.10;
        double lookY = by + 0.15;
        double lookZ = bz + facing.getStepZ() * 0.10;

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

        float shake = be.getBiteShake(pt);
        if (shake > 0.01f) {
            float time = be.getLevel() != null ? (be.getLevel().getGameTime() + pt) : 0f;
            event.setRoll(event.getRoll() + Mth.sin(time * 2.8f) * 3.8f * shake * ease);
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (zoom > 0.15f) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRenderBlockHighlight(RenderHighlightEvent.Block event) {
        // Hide the black Minecraft block selection wireframe while focused on Dino OR Whac-A-Mole!
        if (isCameraActive() || MoleCameraController.isCameraActive() || AirHockeyCameraController.isCameraActive() || ClawCameraController.isCameraActive() || MiniArcadeCameraController.isCameraActive()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (activePos == null) return;
        // Hide crosshair, hotbar, survival bars & chat so the minigame view is 100% clean!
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
            var input = event.getInput();
            input.forwardImpulse = 0.0f;
            input.leftImpulse = 0.0f;
            input.up = false; input.down = false; input.left = false; input.right = false;
            input.jumping = false; input.shiftKeyDown = false;
        }
    }

    private static void ensureValidSelection(DinoDentistBlockEntity be) {
        if (selectedTooth >= 0 && selectedTooth < DinoDentistBlockEntity.TOOTH_COUNT && !be.isToothPressed(selectedTooth)) {
            return;
        }
        for (int step = 1; step < DinoDentistBlockEntity.TOOTH_COUNT; step++) {
            int next = (selectedTooth + step) % DinoDentistBlockEntity.TOOTH_COUNT;
            if (!be.isToothPressed(next)) {
                selectedTooth = next;
                return;
            }
        }
    }
}

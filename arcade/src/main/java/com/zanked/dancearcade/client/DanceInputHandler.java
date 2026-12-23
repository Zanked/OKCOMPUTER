package com.zanked.dancearcade.client;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.block.ArcadeMachineBlock;
import com.zanked.dancearcade.block.ArcadeMachineBlockEntity;
import com.zanked.dancearcade.game.SongRegistry;
import com.zanked.dancearcade.network.DanceActionPayload;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Dance Live Arcade Controller & Auto-Fitted Neon Rhythm HUD:
 * - In FIRST_PERSON: smoothly frames the widescreen 16:9 monitor.
 * - When player switches perspective (F5 -> THIRD_PERSON_BACK / THIRD_PERSON_FRONT):
 *   immediately releases camera override so vanilla 3rd-person works cleanly with ZERO glitches!
 * - Exit is strictly via SHIFT (Left/Right Shift or mapped Sneak key). ESC does NOT exit the dance!
 */
@EventBusSubscriber(modid = DanceArcadeMod.MODID, value = Dist.CLIENT)
public class DanceInputHandler {
    private static final java.util.Map<java.util.UUID, ArcadeMachineBlockEntity> DANCERS = new java.util.HashMap<>();
    @Nullable private static BlockPos activePos = null;
    @Nullable private static BlockPos animPos = null;
    private static float zoom = 0f, prevZoom = 0f;

    private static boolean isFirstPerson() {
        return Minecraft.getInstance().options.getCameraType() == CameraType.FIRST_PERSON;
    }

    public static boolean isCameraActive() {
        return isFirstPerson() && animPos != null && (zoom > 0.001f || prevZoom > 0.001f);
    }

    public static float getSmoothProgress(float pt) {
        float t = Mth.clamp(Mth.lerp(pt, prevZoom, zoom), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    @Nullable
    public static Vec3 computeBlendedCameraPos(Vec3 normalPos, float pt) {
        if (!isFirstPerson() || animPos == null) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getBlockEntity(animPos) instanceof ArcadeMachineBlockEntity be)) return null;
        float ease = getSmoothProgress(pt);
        if (ease <= 0.001f) return null;

        Direction facing = be.getBlockState().getValue(ArcadeMachineBlock.FACING);
        double tx = animPos.getX() + 0.5 + facing.getStepX() * 1.18;
        double ty = animPos.getY() + 1.50;
        double tz = animPos.getZ() + 0.5 + facing.getStepZ() * 1.18;
        return new Vec3(Mth.lerp(ease, normalPos.x, tx), Mth.lerp(ease, normalPos.y, ty), Mth.lerp(ease, normalPos.z, tz));
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        prevZoom = zoom;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            activePos = null; animPos = null; zoom = 0f; prevZoom = 0f;
            DanceSoundManager.stopAll();
            DANCERS.clear();
            return;
        }
        // кто где танцует, узнаём раз в тик, а не для каждой модели игрока на каждом кадре
        DANCERS.clear();
        for (Player p : mc.level.players()) {
            ArcadeMachineBlockEntity m = search(p);
            if (m != null) DANCERS.put(p.getUUID(), m);
        }
        ArcadeMachineBlockEntity be = findActiveMachine(mc.player);
        if (be != null) {
            activePos = be.getBlockPos().immutable();
            animPos = activePos;
            if (isFirstPerson()) {
                zoom = Math.min(1.0f, zoom + 0.14f);
            } else {
                // Immediately yield camera cleanly when user switches to 3rd-person (F5) -> zero flicker/snap!
                zoom = 0f;
                prevZoom = 0f;
            }
        } else {
            activePos = null;
            if (isFirstPerson() && zoom > 0f) {
                zoom = Math.max(0f, zoom - 0.16f);
                if (zoom <= 0.001f) { zoom = 0f; animPos = null; }
            } else {
                zoom = 0f; prevZoom = 0f; animPos = null;
            }
        }
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!isCameraActive() || animPos == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getBlockEntity(animPos) instanceof ArcadeMachineBlockEntity be)) return;
        float pt = (float) event.getPartialTick();
        float ease = getSmoothProgress(pt);
        if (ease <= 0.001f) return;

        Direction facing = be.getBlockState().getValue(ArcadeMachineBlock.FACING);
        double bx = animPos.getX() + 0.5, by = animPos.getY(), bz = animPos.getZ() + 0.5;
        double camX = bx + facing.getStepX() * 1.18, camY = by + 1.50, camZ = bz + facing.getStepZ() * 1.18;
        double dx = bx - camX, dy = (by + 1.46) - camY, dz = bz - camZ;
        double horiz = Math.sqrt(dx * dx + dz * dz);

        float targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float targetPitch = (float) Math.toDegrees(-Math.atan2(dy, horiz));
        event.setYaw(event.getYaw() + Mth.wrapDegrees(targetYaw - event.getYaw()) * ease);
        event.setPitch(Mth.lerp(ease, event.getPitch(), targetPitch));
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (isFirstPerson() && zoom > 0.15f) event.setCanceled(true);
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
    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        if (activePos == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getBlockEntity(activePos) instanceof ArcadeMachineBlockEntity be) || !be.isPlaying()) return;

        GuiGraphics gg = event.getGuiGraphics();
        Font font = mc.font;
        int w = gg.guiWidth(), h = gg.guiHeight();
        int cx = w / 2;

        SongRegistry.Song song = SongRegistry.get(be.getSongIndex());
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(true);
        float beat = be.getCurrentBeat() + (pt / 20.0f) * (song.bpm() / 60.0f);
        float prog = Mth.clamp(beat / song.totalBeats(), 0f, 1f);

        String topStr = song.name() + "  •  " + be.getScore() + (be.getCombo() >= 2 ? ("  •  " + be.getCombo() + "x") : "");
        int boxW = Math.min(w - 28, Math.max(176, font.width(topStr) + 28));
        int x0 = cx - boxW / 2, y0 = 10;
        gg.fill(x0, y0, x0 + boxW, y0 + 22, 0xCC16102A);
        gg.fill(x0, y0, x0 + boxW, y0 + 1, 0xFFD96BFF);
        gg.fill(x0, y0 + 20, x0 + boxW, y0 + 22, 0xFF281E46);
        gg.fill(x0, y0 + 20, x0 + Math.round(boxW * prog), y0 + 22, 0xFF4BE0FF);
        drawFittedCentered(gg, font, topStr, cx, y0 + 6, boxW - 14, 0xFFF5FF);

        int keyW = 42, keyH = 22, gap = 6;
        int totalW = keyW * 4 + gap * 3;
        int kx0 = cx - totalW / 2;
        int ky0 = h - 38;
        String[] labels = {"← A", "↓ S", "↑ W", "→ D"};
        int[] cols = {0xFFE05CFF, 0xFF42B8FF, 0xFF44F2CA, 0xFFFF5EA8};

        for (int i = 0; i < 4; i++) {
            int kx = kx0 + i * (keyW + gap);
            boolean lit = be.getPadGlow(i) > 0;
            int bg = lit ? (cols[i] & 0x00FFFFFF) | 0xD0000000 : 0xB816102A;
            gg.fill(kx, ky0, kx + keyW, ky0 + keyH, bg);
            gg.fill(kx, ky0, kx + keyW, ky0 + 1, cols[i]);
            gg.fill(kx, ky0 + keyH - 2, kx + keyW, ky0 + keyH, cols[i]);
            drawFittedCentered(gg, font, labels[i], kx + keyW / 2, ky0 + 7, keyW - 6, lit ? 0xFFFFFF : (cols[i] & 0x00FFFFFF));
        }

        Component exitHint = Component.translatable("hud.dancearcade.dance_exit");
        drawFittedCentered(gg, font, exitHint.getString(), cx, h - 13, w - 24, 0xB8B0D4);
    }

    private static void drawFittedCentered(GuiGraphics gg, Font font, String text, int cx, int y, int maxW, int color) {
        int rawW = font.width(text);
        if (rawW <= 0) return;
        float sc = rawW > maxW ? (maxW / (float) rawW) : 1.0f;
        gg.pose().pushPose();
        gg.pose().translate(cx, y, 0);
        gg.pose().scale(sc, sc, 1.0f);
        gg.drawCenteredString(font, text, 0, 0, color);
        gg.pose().popPose();
    }

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        Player player = event.getEntity();
        if (findActiveMachine(player) != null) {
            var input = event.getInput();
            input.forwardImpulse = 0.0f; input.leftImpulse = 0.0f;
            input.up = false; input.down = false; input.left = false; input.right = false;
            input.jumping = false; input.shiftKeyDown = false;
        }
    }

    @SubscribeEvent
    public static void onKeyInput(InputEvent.Key event) {
        if (event.getAction() != GLFW.GLFW_PRESS) return;
        if (DinoCameraController.getActivePos() != null || MoleCameraController.getActivePos() != null
                || AirHockeyCameraController.getActivePos() != null || ClawCameraController.getActivePos() != null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null) return;

        ArcadeMachineBlockEntity activeMachine = findActiveMachine(mc.player);
        if (activeMachine == null) return;

        // Exit ONLY via SHIFT (Left Shift, Right Shift, or player's custom Sneak key)!
        int key = event.getKey();
        if (key == GLFW.GLFW_KEY_LEFT_SHIFT || key == GLFW.GLFW_KEY_RIGHT_SHIFT
                || mc.options.keyShift.matches(key, event.getScanCode())) {
            DanceSoundManager.stop(activeMachine.getBlockPos());
            PacketDistributor.sendToServer(new DanceActionPayload(activeMachine.getBlockPos(), -1));
            return;
        }

        int lane = mapKeyToLane(key);
        if (lane != -1) {
            activeMachine.triggerLocalPadGlow(lane);
            PacketDistributor.sendToServer(new DanceActionPayload(activeMachine.getBlockPos(), lane));
        }
    }

    private static int mapKeyToLane(int key) {
        return switch (key) {
            case GLFW.GLFW_KEY_LEFT,  GLFW.GLFW_KEY_A -> 0;
            case GLFW.GLFW_KEY_DOWN,  GLFW.GLFW_KEY_S -> 1;
            case GLFW.GLFW_KEY_UP,    GLFW.GLFW_KEY_W -> 2;
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> 3;
            default -> -1;
        };
    }

    @Nullable
    public static ArcadeMachineBlockEntity findActiveMachine(Player player) {
        ArcadeMachineBlockEntity be = DANCERS.get(player.getUUID());
        return be != null && !be.isRemoved() && be.isPlaying() ? be : null;
    }

    @Nullable
    private static ArcadeMachineBlockEntity search(Player player) {
        BlockPos center = player.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-2, -1, -2), center.offset(2, 1, 2))) {
            if (player.level().getBlockEntity(p) instanceof ArcadeMachineBlockEntity be) {
                if (be.isPlaying() && player.getUUID().equals(be.getActivePlayer())) return be;
            }
        }
        return null;
    }
}

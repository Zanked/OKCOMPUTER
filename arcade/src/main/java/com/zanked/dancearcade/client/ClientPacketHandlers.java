package com.zanked.dancearcade.client;

import com.zanked.dancearcade.network.AirHockeyFocusPayload;
import com.zanked.dancearcade.network.ArcadeMiniFocusPayload;
import com.zanked.dancearcade.network.ClawFocusPayload;
import com.zanked.dancearcade.network.DanceAudioPayload;
import com.zanked.dancearcade.network.DinoFocusPayload;
import com.zanked.dancearcade.network.MoleFocusPayload;

public final class ClientPacketHandlers {
    public static void handleDinoFocus(DinoFocusPayload payload) {
        if (payload.active()) {
            MoleCameraController.stopFocus(true);
            AirHockeyCameraController.stopFocus(true);
            ClawCameraController.stopFocus(true);
            MiniArcadeCameraController.stopFocus(true);
            DinoCameraController.startFocus(payload.pos());
        } else {
            DinoCameraController.stopFocus(false);
        }
    }

    public static void handleMoleFocus(MoleFocusPayload payload) {
        if (payload.active()) {
            DinoCameraController.stopFocus(true);
            AirHockeyCameraController.stopFocus(true);
            ClawCameraController.stopFocus(true);
            MiniArcadeCameraController.stopFocus(true);
            MoleCameraController.startFocus(payload.pos());
        } else {
            MoleCameraController.stopFocus(false);
        }
    }

    public static void handleAirHockeyFocus(AirHockeyFocusPayload payload) {
        if (payload.active()) {
            DinoCameraController.stopFocus(true);
            MoleCameraController.stopFocus(true);
            ClawCameraController.stopFocus(true);
            MiniArcadeCameraController.stopFocus(true);
            AirHockeyCameraController.startFocus(payload.pos(), payload.side());
        } else {
            AirHockeyCameraController.stopFocus(false);
        }
    }

    public static void handleClawFocus(ClawFocusPayload payload) {
        if (payload.active()) {
            DinoCameraController.stopFocus(true);
            MoleCameraController.stopFocus(true);
            AirHockeyCameraController.stopFocus(true);
            MiniArcadeCameraController.stopFocus(true);
            ClawCameraController.startFocus(payload.pos());
        } else {
            ClawCameraController.stopFocus(false);
        }
    }

    public static void handleDanceAudio(DanceAudioPayload payload) {
        if (payload.play()) DanceSoundManager.play(payload.pos(), payload.songIndex());
        else                DanceSoundManager.stop(payload.pos());
    }

    public static void handleMiniArcadeFocus(ArcadeMiniFocusPayload payload) {
        if (payload.active()) {
            MiniArcadeCameraController.startFocus(payload.pos(), payload.kind());
        } else {
            MiniArcadeCameraController.stopFocus(false);
        }
    }
}

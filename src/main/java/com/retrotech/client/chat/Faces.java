package com.retrotech.client.chat;

import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;

/** Лицо игрока из его скина (8×8 + слой шапки): для аватарок в «Чирике». Не в сети — скин по умолчанию. */
public final class Faces {
    public static ResourceLocation skin(UUID id) {
        ResourceLocation guest = com.retrotech.api.OsGuests.face(id);
        if (guest != null) return guest;
        var conn = Minecraft.getInstance().getConnection();
        PlayerInfo info = conn != null ? conn.getPlayerInfo(id) : null;
        return info != null ? info.getSkin().texture() : DefaultPlayerSkin.get(id).texture();
    }

    private Faces() {}
}

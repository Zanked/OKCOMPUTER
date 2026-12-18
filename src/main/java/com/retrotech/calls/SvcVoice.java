package com.retrotech.calls;

import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** Звонок через Simple Voice Chat: двое попадают в закрытую группу без пароля для посторонних, после — обратно. */
final class SvcVoice implements Voice {
    private final VoicechatServerApi api;
    /** В какой группе игрок был до звонка (вернём после). */
    private final Map<UUID, Group> before = new HashMap<>();

    SvcVoice(VoicechatServerApi api) {
        this.api = api;
    }

    @Override
    public boolean connect(UUID call, ServerPlayer a, ServerPlayer b) {
        VoicechatConnection ca = api.getConnectionOf(a.getUUID()), cb = api.getConnectionOf(b.getUUID());
        if (ca == null || cb == null || !ca.isConnected() || !cb.isConnected()) return false;
        Group g = api.groupBuilder()
                .setName("Phone call")
                .setPassword(UUID.randomUUID().toString())
                .setPersistent(false)
                .setType(Group.Type.ISOLATED)
                .build();
        if (g == null) return false;
        before.put(a.getUUID(), ca.getGroup());
        before.put(b.getUUID(), cb.getGroup());
        ca.setGroup(g);
        cb.setGroup(g);
        return true;
    }

    @Override
    public void disconnect(UUID call, ServerPlayer a, ServerPlayer b) {
        for (ServerPlayer p : new ServerPlayer[] {a, b}) {
            if (p == null) continue;
            VoicechatConnection c = api.getConnectionOf(p.getUUID());
            Group prev = before.remove(p.getUUID());
            if (c != null) c.setGroup(prev);
        }
    }
}

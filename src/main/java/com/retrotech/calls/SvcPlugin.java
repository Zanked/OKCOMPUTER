package com.retrotech.calls;

import com.retrotech.RetroTech;
import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;

/**
 * Плагин для Simple Voice Chat: его находит и создаёт сам голосовой мод. Без Simple Voice Chat этот класс никто
 * не загружает, поэтому мод работает и без него (звонки тогда текстовые).
 */
@ForgeVoicechatPlugin
public class SvcPlugin implements VoicechatPlugin {
    @Override
    public String getPluginId() {
        return RetroTech.MODID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, e -> Voice.Holder.impl = new SvcVoice(e.getVoicechat()));
    }
}

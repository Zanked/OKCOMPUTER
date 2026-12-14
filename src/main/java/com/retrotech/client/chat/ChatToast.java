package com.retrotech.client.chat;

import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

/** Новое сообщение, пока компьютер закрыт: карточка в углу экрана с лицом отправителя. */
final class ChatToast implements Toast {
    private static final ResourceLocation BG = ResourceLocation.withDefaultNamespace("toast/advancement");
    private final UUID from;
    private final String title, body;

    ChatToast(UUID from, String title, String body) {
        this.from = from;
        this.title = title;
        this.body = body;
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent toasts, long time) {
        g.blitSprite(BG, 0, 0, width(), height());
        ResourceLocation skin = Faces.skin(from);
        g.blit(skin, 8, 8, 16, 16, 8, 8, 8, 8, 64, 64);
        g.blit(skin, 8, 8, 16, 16, 40, 8, 8, 8, 64, 64);
        Font font = Minecraft.getInstance().font;
        g.drawString(font, Component.literal(title), 30, 7, 0xFF7FD3FF, false);
        FormattedCharSequence line = font.split(Component.literal(body), width() - 38).stream().findFirst().orElse(FormattedCharSequence.EMPTY);
        g.drawString(font, line, 30, 18, 0xFFFFFFFF, false);
        return time >= 5000L * toasts.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
    }
}

package com.retrotech.api;

import com.mojang.blaze3d.platform.NativeImage;
import com.retrotech.apps.AppData;
import com.retrotech.chat.ChatData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Разъём для аддонов, которые вмешиваются в жизнь компьютера и телефона (только клиент): свой собеседник в «Чирике», свои
 * письма и звонки, помехи поверх экрана, поправка к снимку. Всё это видит только этот игрок, серверу ничего не
 * отправляется. Пока никто ничего не заявил, система работает как обычно.
 */
public final class OsGuests {
    /** Рисует поверх готового кадра: экран монитора 480x320 или телефона 124x160. */
    public interface Overlay {
        void draw(GuiGraphics g, int w, int h, boolean phone);
    }

    /** Поправка к снимку фотоаппарата. */
    public interface Photo {
        /**
         * Поток игры, кадр только что взят: fw x fh — весь кадр, (x0, y0) — угол снимка в нём. Вернуть, что дорисовать на
         * готовом снимке (это уже в фоне), или null — ничего.
         */
        Consumer<NativeImage> paint(int x0, int y0, int fw, int fh, boolean selfie);
    }

    /** Собеседник в «Чирике». Беседа с ним — номер {@link #ROOM}. */
    public interface Chatter {
        UUID id();

        String name();

        boolean online();

        boolean typing();

        /** Вся переписка, старые — первые. Пусто — беседы в списке нет. */
        List<ChatData.Msg> history();

        /** Игрок написал ему (вид и поля — как у обычного сообщения). */
        void said(int kind, String text, int[] ints, String[] strs);

        void react(long msg, int kind);

        /** Беседа прочитана. */
        void read();

        /** Звук нового сообщения вместо обычного. */
        void chime();
    }

    /** Письма, которые лежат только у этого игрока. Номера писем — отрицательные. */
    public interface Mail {
        List<AppData.Letter> letters();

        void op(long id, int op, int arg);
    }

    /** Кто звонит. */
    public interface Caller {
        String name();

        /** Чьё лицо показать. */
        UUID face();

        /** Каждый тик, пока телефон звонит (с нуля). */
        void ring(int tick);

        void answered();

        void said(String text);

        /** Разговор окончен; talked — трубку брали. */
        void ended(boolean talked);
    }

    public static final int ROOM = -13;

    private static final List<Overlay> OVERLAYS = new ArrayList<>();
    private static final Map<UUID, ResourceLocation> FACES = new HashMap<>();
    private static Photo photo;
    private static Chatter chatter;
    private static Mail mail;

    public static void overlay(Overlay o) {
        OVERLAYS.add(o);
    }

    public static void photo(Photo p) {
        photo = p;
    }

    public static void chatter(Chatter c) {
        chatter = c;
    }

    public static void mail(Mail m) {
        mail = m;
    }

    /** Лицо (скин 64x64) для того, кого нет среди игроков. */
    public static void face(UUID id, ResourceLocation skin) {
        FACES.put(id, skin);
    }

    public static Photo photo() {
        return photo;
    }

    public static Chatter chatter() {
        return chatter;
    }

    public static Mail mail() {
        return mail;
    }

    public static ResourceLocation face(UUID id) {
        return FACES.isEmpty() ? null : FACES.get(id);
    }

    public static void draw(GuiGraphics g, int w, int h, boolean phone) {
        for (Overlay o : OVERLAYS) o.draw(g, w, h, phone);
    }

    private OsGuests() {}
}

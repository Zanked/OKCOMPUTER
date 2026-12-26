package com.retrotech.horror.client;

import com.retrotech.api.OsGuests;
import com.retrotech.apps.AppData;
import com.retrotech.client.apps.ClientApps;
import com.retrotech.horror.client.Tale.Letter;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

/** Письма от самого себя с завтрашней датой: три часа тридцать три минуты, следующая ночь. */
final class Letters implements OsGuests.Mail {
    static final int COUNT = 8;
    private static final int TOD = 21550;

    @Override
    public List<AppData.Letter> letters() {
        var p = Minecraft.getInstance().player;
        if (p == null) return List.of();
        List<AppData.Letter> out = new ArrayList<>();
        for (Letter l : Tale.get().mail) if (l.box >= 0) out.add(letter(l));
        return out;
    }

    private static AppData.Letter letter(Letter l) {
        var p = Minecraft.getInstance().player;
        return new AppData.Letter(-l.id, p.getUUID(), l.name, List.of(l.name), Game.tr("mail." + l.n + ".subject"), Game.tr("mail." + l.n + ".body", l.name), l.time, l.day, l.tod, 0, l.box, false, l.read, l.star, List.of(), false);
    }

    /** Следующее письмо; false — пока рано. */
    boolean send() {
        Tale t = Tale.get();
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || t.letters >= COUNT || t.letters > t.run) return false;
        Letter l = new Letter();
        l.id = t.nextId++;
        l.n = t.letters++;
        l.time = System.currentTimeMillis();
        l.day = mc.level.getDayTime() / 24000L + 2;                    // завтра
        l.tod = TOD;
        l.name = mc.player.getGameProfile().getName();
        t.mail.add(l);
        t.save();
        ClientApps.guestMail(letter(l));
        Sounds.play("mail", 0.4F * Sounds.loudness(), 1);
        return true;
    }

    @Override
    public void op(long id, int op, int arg) {
        Tale t = Tale.get();
        for (Letter l : t.mail) {
            if (op == AppData.M_EMPTY_TRASH) {
                if (l.box == AppData.TRASH) l.box = -1;
                continue;
            }
            if (l.id != -id) continue;
            switch (op) {
                case AppData.M_READ -> l.read = arg != 0;
                case AppData.M_STAR -> l.star = arg != 0;
                case AppData.M_TRASH -> l.box = AppData.TRASH;
                case AppData.M_RESTORE -> l.box = AppData.INBOX;
                case AppData.M_DELETE -> l.box = -1;
                default -> {}
            }
        }
        t.save();
        ClientApps.guestMail(null);
    }
}

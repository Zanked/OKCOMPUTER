package com.retrotech.api;

import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.world.item.ItemStack;

/**
 * Разъём ParanoidOS для аддонов (только клиент). Заявлять всё нужно до первого открытия компьютера — в
 * {@code FMLClientSetupEvent}. Без аддонов списки пустые, и ОС ведёт себя как обычно.
 */
public final class OsAddons {
    /** Приложение аддона: стоит на компьютере, пока установлен аддон (из PearStore его ставить не нужно). */
    public record App(String id, Sprite icon, Function<OsScreen, OsApp> make) {}

    /**
     * Программа с диска. title и info — ключи перевода; icon — 28x28 для рабочего стола; cover — картинка 3:2 для карточки
     * диска; note — строка про сам диск (например, рекорд) или пустая строка.
     */
    public record Program(String id, String title, String info, Sprite icon, Sprite cover, Function<ItemStack, String> note,
                          Function<OsScreen, OsProgram> make) {}

    private static final List<App> APPS = new ArrayList<>();
    private static final Map<String, Program> PROGRAMS = new LinkedHashMap<>();

    public static synchronized void app(App app) {
        APPS.removeIf(a -> a.id().equals(app.id()));
        APPS.add(app);
        com.retrotech.client.os.Glass.known(app.id(), app.icon());
    }

    public static synchronized void program(Program program) {
        PROGRAMS.put(program.id(), program);
        com.retrotech.client.os.Glass.known(program.id(), program.icon());
    }

    /** Белый символ 28x28 для значка icon: им он рисуется, когда включено стекло. Без него значок остаётся цветным. */
    public static void glass(Sprite icon, Sprite glyph) {
        com.retrotech.client.os.Glass.extra(icon, glyph);
    }

    public static synchronized List<App> apps() {
        return List.copyOf(APPS);
    }

    /** Программа по номеру с диска; null — такой нет (аддон удалили). */
    public static synchronized Program program(String id) {
        return PROGRAMS.get(id);
    }

    private OsAddons() {}
}

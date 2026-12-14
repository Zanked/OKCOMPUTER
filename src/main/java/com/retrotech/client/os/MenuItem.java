package com.retrotech.client.os;

/**
 * Пункт меню (строки меню и контекстного меню). icon может быть null; danger — красный (удалить);
 * checked — галочка слева. Разделитель — {@link #SEP}.
 */
public record MenuItem(String label, Sprite icon, boolean danger, boolean checked, Runnable action) {
    public static final MenuItem SEP = new MenuItem("", null, false, false, null);

    public static MenuItem of(String label, Sprite icon, Runnable action) {
        return new MenuItem(label, icon, false, false, action);
    }

    public static MenuItem danger(String label, Sprite icon, Runnable action) {
        return new MenuItem(label, icon, true, false, action);
    }

    public static MenuItem check(String label, boolean on, Runnable action) {
        return new MenuItem(label, null, false, on, action);
    }

    public boolean separator() {
        return action == null && label.isEmpty();
    }
}

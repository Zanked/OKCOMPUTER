package com.retrotech.client.phone;

import com.retrotech.client.os.SpriteBatch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Открытый телефон. Как и у компьютера, это не окно поверх игры: кадр ОС рисуется в начале кадра игры в слой
 * экрана, а телефон у лица показывает его на дисплее. Сам Screen ловит мышь и клавиши; ПКМ или Esc — закрыть.
 */
public class PhoneScreen extends Screen {
    /** Система живёт между открытиями (открытое приложение и страница остаются), своя для каждой расцветки. */
    private static final java.util.Map<String, PhoneOs> SYSTEMS = new java.util.HashMap<>();
    private final PhoneOs os;
    private int mouseX = -999, mouseY = -999;
    private double fx = -999, fy = -999;
    private boolean cursorHidden, pressed, finished;

    /** Другой мир — системы телефонов собираются заново со своими данными. */
    static void clearSystems() {
        SYSTEMS.clear();
    }

    /** Прогрев приложений телефона (см. WarmUp): те, что не зависят от номера телефона. */
    public static java.util.List<java.util.function.Consumer<GuiGraphics>> warmSteps() {
        java.util.List<java.util.function.Consumer<GuiGraphics>> out = new java.util.ArrayList<>();
        for (PhoneApp a : new PhoneApp[] {new PhoneMessages(), new PhoneNotes(), new PhoneCalls(), new PhoneBank()}) out.add(g -> a.render(g, -999, -999));
        return out;
    }

    PhoneScreen() {
        super(Component.translatable("item.retrotech.phone"));
        com.retrotech.client.os.OsDraw.clearCaches();
        os = SYSTEMS.computeIfAbsent(Phone.key(), PhoneOs::new);
        os.lockNow();
        PhoneView.LAYER.prepare();
        PhoneView.invalidate();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    /** Кадр ОС телефона (из RenderFrameEvent.Pre, до мира). */
    public void renderFrame() {
        if (Phone.closed()) {
            finish();
            return;
        }
        if (!Phone.holding() && !Phone.closing()) Phone.close();       // телефон убрали из руки
        var mc = Minecraft.getInstance();
        var win = mc.getWindow();
        double gx = mc.mouseHandler.xpos() * win.getGuiScaledWidth() / Math.max(1, win.getScreenWidth());
        double gy = mc.mouseHandler.ypos() * win.getGuiScaledHeight() / Math.max(1, win.getScreenHeight());
        double[] m = Phone.raise() > 0.98F && !Phone.closing() ? PhoneView.map(gx, gy) : null;
        mouseX = m != null ? (int) Math.floor(m[0]) : -999;
        mouseY = m != null ? (int) Math.floor(m[1]) : -999;
        fx = m != null ? m[0] : -999;
        fy = m != null ? m[1] : -999;
        setCursorHidden(m != null);
        os.setPressed(pressed);
        GuiGraphics g = PhoneView.LAYER.begin();
        g.drawManaged(() -> os.render(g, mouseX, mouseY, fx, fy));
        SpriteBatch.flush();
        PhoneView.LAYER.opaque(g);
        PhoneView.LAYER.end(g);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            Phone.close();
            return true;
        }
        if (Phone.closing()) return true;
        if (Phone.raise() > 0.98F && PhoneView.overButton(x, y)) {          // сердечко под экраном — «Домой»
            os.homeButton();
            return true;
        }
        if (mouseX < -100) return true;
        pressed = true;
        os.press(mouseX, mouseY);
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (mouseX > -100) os.drag(mouseX, mouseY);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        pressed = false;
        os.release(mouseX, mouseY);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        os.scroll(dy);
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        os.typed(c);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (!os.back()) Phone.close();                              // сначала назад в приложении / домой
            return true;
        }
        if (os.key(key)) return true;
        if (os.wantsText()) return true;                                // идёт набор текста — клавиши только в поле
        // клавиша «использовать» (ПКМ на клавиатуре не бывает) и инвентарь тоже закрывают телефон
        if (Minecraft.getInstance().options.keyInventory.matches(key, scan)) {
            Phone.close();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void onClose() {
        Phone.close();
    }

    private void finish() {
        if (finished) return;
        finished = true;
        setCursorHidden(false);
        Minecraft.getInstance().setScreen(null);
    }

    @Override
    public void removed() {
        setCursorHidden(false);
        PhonePrefs.flush();
        PhoneNotes.flush();
        com.retrotech.client.puzzle.PuzzleStore.saveAll();
        com.retrotech.client.english.Progress.flush();
        com.retrotech.client.jigsaw.JigSave.flush();
        if (!finished) Phone.reset();                                   // экран сменили чем-то другим (смерть, чат)
        PhoneView.invalidate();
    }

    private void setCursorHidden(boolean hide) {
        if (hide == cursorHidden) return;
        cursorHidden = hide;
        long handle = Minecraft.getInstance().getWindow().getWindow();
        GLFW.glfwSetInputMode(handle, GLFW.GLFW_CURSOR, hide ? GLFW.GLFW_CURSOR_HIDDEN : GLFW.GLFW_CURSOR_NORMAL);
    }
}

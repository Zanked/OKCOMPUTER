package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.InputConstants;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.OsAtlas;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Калькулятор: обычный, а в широком окне — научный. Выражение видно целиком, ответ считается сразу; история,
 * память, градусы/радианы, клавиатура. Для майнкрафтера: под ответом — сколько это стаков и шалкеров.
 */
public final class CalcApp implements OsApp {
    private static final int BG = 0xFF1C1C1E, NUM = 0xFF3A3A3E, NUM_H = 0xFF505056, FN = 0xFF5C5C62, FN_H = 0xFF76767E,
            OP = 0xFFFF9500, OP_H = 0xFFFFB040, SCI = 0xFF2A2A2E, SCI_H = 0xFF3C3C42, TXT = 0xFFF5F5F7, TXT2 = 0xFF98989F;

    private final OsScreen os;
    private int w = 176, h = 238;
    private final StringBuilder expr = new StringBuilder();
    /** Показан результат (после «=»): следующая цифра начнёт новое выражение, оператор — продолжит от ответа. */
    private boolean shown;
    private String shownExpr = "";
    private double memory;
    private boolean degrees = true, historyOpen;
    private static final List<String[]> HISTORY = new ArrayList<>();      // {выражение, ответ}
    private String pressed;
    private long pressedAt;
    private char sep = ',';

    private record Key(String label, String input, int kind, int span) {}

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>();
    private final com.retrotech.client.os.Smooth histScroll = new com.retrotech.client.os.Smooth();

    // виды кнопок
    private static final int K_NUM = 0, K_FN = 1, K_OP = 2, K_SCI = 3;

    private static final Key[][] BASIC = {
            {k("C", "C", K_FN), k("⌫", "BK", K_FN), k("%", "%", K_FN), k("÷", "÷", K_OP)},
            {k("7", "7", K_NUM), k("8", "8", K_NUM), k("9", "9", K_NUM), k("×", "×", K_OP)},
            {k("4", "4", K_NUM), k("5", "5", K_NUM), k("6", "6", K_NUM), k("-", "−", K_OP)},
            {k("1", "1", K_NUM), k("2", "2", K_NUM), k("3", "3", K_NUM), k("+", "+", K_OP)},
            {new Key("0", "0", K_NUM, 2), k(",", ".", K_NUM), k("=", "=", K_OP)}};

    private static final Key[][] SCIENCE = {
            {k("(", "(", K_SCI), k(")", ")", K_SCI), k("mc", "MC", K_SCI), k("m+", "M+", K_SCI), k("m−", "M-", K_SCI)},
            {k("x²", "²", K_SCI), k("x^y", "^", K_SCI), k("√", "√(", K_SCI), k("mr", "MR", K_SCI), k("±", "NEG", K_SCI)},
            {k("sin", "sin(", K_SCI), k("cos", "cos(", K_SCI), k("tan", "tan(", K_SCI), k("DEG", "DEG", K_SCI), k("π", "π", K_SCI)},
            {k("ln", "ln(", K_SCI), k("log", "log(", K_SCI), k("x!", "!", K_SCI), k("1/x", "INV", K_SCI), k("e", "e", K_SCI)},
            {k("Rand", "RAND", K_SCI), k("x^3", "³", K_SCI), k("3√", "∛(", K_SCI), k("10^x", "10^", K_SCI), k("e^x", "e^", K_SCI)}};

    private static Key k(String label, String input, int kind) {
        return new Key(label, input, kind, 1);
    }

    public CalcApp(OsScreen os) {
        this.os = os;
    }

    @Override public String title() { return tr("os.retrotech.app.calc"); }
    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public void setSize(int w, int h) { this.w = w; this.h = h; }
    @Override public int defaultWidth() { return 176; }
    @Override public int defaultHeight() { return 238; }
    @Override public int minWidth() { return 150; }
    @Override public int minHeight() { return 196; }

    /** Научные кнопки — когда для кнопок (без панели истории) хватает ширины. */
    private boolean science() {
        return w - histW() >= 330;
    }

    /** Ширина панели истории сбоку; в узком окне история накрывает калькулятор целиком (overlay). */
    private int histW() {
        return historyOpen && !overlay() ? Math.min(130, w - 176) : 0;
    }

    private boolean overlay() {
        return historyOpen && w - 176 < 96;
    }

    // ------------------------------------------------------------------ ввод выражения
    private void press(String in) {
        pressed = in;
        pressedAt = System.nanoTime();
        switch (in) {
            case "C" -> {
                expr.setLength(0);
                shown = false;
                shownExpr = "";
            }
            case "BK" -> {
                if (shown) {
                    shown = false;
                    shownExpr = "";
                }
                backspace();
            }
            case "=" -> equals();
            case "MC" -> memory = 0;
            case "M+" -> memory += valueOr0();
            case "M-" -> memory -= valueOr0();
            case "MR" -> append(plain(memory));
            case "DEG" -> degrees = !degrees;
            case "RAND" -> append(plain(Math.round(Math.random() * 1e6) / 1e6));
            case "NEG" -> negate();
            case "INV" -> {
                if (shown) continueFromResult();
                if (expr.length() == 0) return;
                expr.insert(0, "1÷(").append(")");
            }
            default -> {
                boolean op = in.equals("+") || in.equals("−") || in.equals("×") || in.equals("÷") || in.equals("^") || in.equals("%")
                        || in.equals("!") || in.equals("²") || in.equals("³");
                if (shown) {
                    if (op) continueFromResult();
                    else {
                        expr.setLength(0);
                        shown = false;
                        shownExpr = "";
                    }
                }
                append(in);
            }
        }
    }

    private void continueFromResult() {
        shown = false;
        shownExpr = "";
    }

    private void append(String in) {
        if (expr.length() > 120) return;
        // два оператора подряд — заменяем (кроме минуса после × ÷ ^: «2×−3»)
        if (in.length() == 1 && "+×÷^".contains(in) && expr.length() > 0 && "+−×÷^".indexOf(expr.charAt(expr.length() - 1)) >= 0) {
            expr.setLength(expr.length() - 1);
        }
        if (in.equals("−") && expr.length() > 0 && expr.charAt(expr.length() - 1) == '−') return;
        if (in.equals(".")) {                         // вторая запятая в числе не нужна
            int k = expr.length() - 1;
            while (k >= 0 && Character.isDigit(expr.charAt(k))) k--;
            if (k >= 0 && expr.charAt(k) == '.') return;
            if (k < 0 || !Character.isDigit(expr.charAt(expr.length() - 1 < 0 ? 0 : Math.max(0, expr.length() - 1)))) {
                if (expr.length() == 0 || !Character.isDigit(expr.charAt(expr.length() - 1))) expr.append('0');
            }
        }
        if (expr.length() == 0 && "×÷^%!²³".contains(in)) expr.append('0');
        expr.append(in);
    }

    private void backspace() {
        if (expr.length() == 0) return;
        for (String f : new String[] {"sin(", "cos(", "tan(", "log(", "ln(", "√(", "∛("}) {
            if (expr.toString().endsWith(f)) {
                expr.setLength(expr.length() - f.length());
                return;
            }
        }
        expr.setLength(expr.length() - 1);
    }

    private void negate() {
        if (shown) continueFromResult();
        int k = expr.length();
        while (k > 0 && (Character.isDigit(expr.charAt(k - 1)) || expr.charAt(k - 1) == '.')) k--;
        if (k == expr.length()) {
            if (expr.length() == 0) expr.append('−');
            return;
        }
        if (k > 0 && expr.charAt(k - 1) == '−' && (k == 1 || "(+−×÷^".indexOf(expr.charAt(k - 2)) >= 0)) expr.deleteCharAt(k - 1);
        else expr.insert(k, '−');
    }

    private double valueOr0() {
        try {
            return expr.length() == 0 ? 0 : Calc.eval(expr.toString(), degrees);
        } catch (Calc.Error e) {
            return 0;
        }
    }

    private void equals() {
        if (expr.length() == 0 || shown) return;
        String e = expr.toString();
        try {
            double v = Calc.eval(e, degrees);
            HISTORY.add(0, new String[] {e, plain(v)});
            while (HISTORY.size() > 40) HISTORY.remove(HISTORY.size() - 1);
            shownExpr = e;
            expr.setLength(0);
            expr.append(plain(v));
            shown = true;
        } catch (Calc.Error err) {
            shownExpr = e;
            expr.setLength(0);
            shown = true;
            error = err.divZero ? "div0" : "err";
        }
    }

    private String error;

    /** Число для подстановки в выражение (без порядка «e»: e — это константа). */
    private static String plain(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return "0";
        java.math.BigDecimal bd = new java.math.BigDecimal(v).round(new java.math.MathContext(12)).stripTrailingZeros();
        String s = bd.toPlainString();
        if (s.length() > 40) s = String.valueOf((long) v);
        return v < 0 ? "−" + s.substring(1) : s;
    }

    // ------------------------------------------------------------------ отрисовка
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        sep = tr("os.retrotech.calc.sep").isEmpty() ? ',' : tr("os.retrotech.calc.sep").charAt(0);
        rect(g, 0, 0, w, h, OsDraw.winR, BG);
        int histW = histW();
        int dispW = w - histW;
        if (science()) text(g, degrees ? "DEG" : "RAD", dispW - 30, 7, TXT2, true, 26);
        display(g, dispW);
        int top = 64, gap = 3, pad = 6;
        int cols = science() ? 9 : 4;
        int kw = dispW - pad * 2;
        int bw = (kw - gap * (cols - 1)) / cols, bh = Math.max(14, (h - top - pad - gap * 4) / 5);
        int x0 = pad + (kw - (bw * cols + gap * (cols - 1))) / 2;
        for (int r = 0; r < 5; r++) {
            int x = x0;
            int y = top + r * (bh + gap);
            if (science()) {
                for (Key k : SCIENCE[r]) {
                    key(g, k, x, y, bw, bh, mx, my);
                    x += bw + gap;
                }
            }
            for (Key k : BASIC[r]) {
                int kwid = bw * k.span() + gap * (k.span() - 1);
                key(g, k, x, y, kwid, bh, mx, my);
                x += kwid + gap;
            }
        }
        if (overlay()) history(g, 0, w, mx, my);
        else if (historyOpen) history(g, dispW, histW, mx, my);
        // кнопка истории — поверх панели: ей же панель и закрывается
        boolean overH = in(w - 19, 4, 15, 13, mx, my);
        if (overH || historyOpen) rect(g, w - 19, 4, 15, 13, 4, overH ? 0xFF4A4A50 : 0xFF3A3A3E);
        glyphCentered(g, OsAtlas.G_HISTORY, w - 12, 10, historyOpen ? OP : TXT2);
        hits.add(new Hit(w - 19, 4, 15, 13, () -> {
            os.click();
            historyOpen = !historyOpen;
            histScroll.reset();
        }));
    }

    private void display(GuiGraphics g, int dw) {
        int right = dw - 9;
        String small = shown ? shownExpr.isEmpty() ? "" : pretty(shownExpr) + " =" : "";
        String big;
        if (shown && error != null) big = tr(error.equals("div0") ? "os.retrotech.calc.div0" : "os.retrotech.calc.error");
        else big = expr.length() == 0 ? "0" : shown ? pretty(format(expr.toString())) : pretty(expr.toString());
        if (!shown) {
            // пока набираешь — снизу мелко ответ, если выражение уже считается
            error = null;
            if (expr.length() > 0 && !isPlainNumber(expr.toString())) {
                try {
                    small = "= " + pretty(Calc.format(Calc.eval(expr.toString(), degrees), '.'));
                } catch (Calc.Error e) {
                    small = "";
                }
            }
        }
        text(g, OsDraw.fit(small, dw - 18, false), right - OsDraw.width(OsDraw.fit(small, dw - 18, false), false), 24, TXT2, false, dw);
        // крупно, а если не влезает — обычным размером, а дальше «…» слева
        int bigW = OsDraw.width(big, false) * 2;
        if (bigW <= dw - 18 && big.length() < 14) textBig(g, big, right - bigW, 35, TXT, 2, false, dw);
        else {
            String fit = big;
            while (OsDraw.width(fit, true) > dw - 18 && fit.length() > 1) fit = fit.substring(1);
            if (!fit.equals(big)) fit = "…" + fit.substring(Math.min(fit.length(), 1));
            text(g, fit, right - OsDraw.width(fit, true), 40, TXT, true, dw);
        }
        // стаки для майнкрафтера
        if (shown && error == null) {
            String st = stacks(expr.toString());
            if (st != null) text(g, st, right - OsDraw.width(st, false), 53, OP, false, dw);
        }
    }

    private static boolean isPlainNumber(String s) {
        return s.matches("−?[0-9]*\\.?[0-9]*");
    }

    private String format(String plain) {
        try {
            return Calc.format(Calc.eval(plain, degrees), sep);
        } catch (Calc.Error e) {
            return plain;
        }
    }

    /** «200» → «3 ст. + 8 · 0,1 шалк.» (только для целых от 64). */
    private String stacks(String plain) {
        try {
            double v = Calc.eval(plain, degrees);
            if (v < 64 || v > 1e9 || v != Math.floor(v)) return null;
            long n = (long) v, st = n / 64, rest = n % 64;
            String s = tr("os.retrotech.calc.stacks", st) + (rest > 0 ? " + " + rest : "");
            if (n >= 27 * 64) s += " · " + tr("os.retrotech.calc.shulkers", Calc.format(n / (27.0 * 64), sep).replaceAll("(\\d+[,.]\\d)\\d+", "$1"));
            return s;
        } catch (Calc.Error e) {
            return null;
        }
    }

    /** Точка → запятая, минус — длинный. */
    private String pretty(String s) {
        return s.replace('.', sep).replace('−', '-').replace("∛", "3√").replace("³", "^3");
    }

    private void key(GuiGraphics g, Key k, int x, int y, int bw, int bh, int mx, int my) {
        boolean over = in(x, y, bw, bh, mx, my);
        boolean active = k.input().equals("DEG") ? degrees : false;
        float press = k.input().equals(pressed) ? Math.max(0, 1 - (System.nanoTime() - pressedAt) / 1.6e8F) : 0;
        int base = switch (k.kind()) {
            case K_FN -> over ? FN_H : FN;
            case K_OP -> over ? OP_H : OP;
            case K_SCI -> over ? SCI_H : SCI;
            default -> over ? NUM_H : NUM;
        };
        if (press > 0) base = Theme.mix(base, 0xFFFFFFFF, press * 0.35F);
        int r = Math.min(bh / 2, 7);
        rect(g, x, y, bw, bh, r, base);
        String label = k.input().equals("C") && expr.length() > 0 && !shown ? "C" : k.label();
        if (k.input().equals("DEG")) label = degrees ? "Deg" : "Rad";
        boolean bold = k.kind() != K_SCI;
        int ty = y + (bh - 7) / 2;
        if (k.input().equals("BK")) glyphCentered(g, OsAtlas.G_BKSP, x + bw / 2, y + bh / 2, TXT);
        else if (k.span() > 1) text(g, label, x + Math.min(bh / 2, 10) + 1, ty, TXT, bold, bw);
        else textCentered(g, label, x + bw / 2, ty, active ? OP : TXT, bold, bw - 2);
        hits.add(new Hit(x, y, bw, bh, () -> {
            os.click();
            press(k.input());
        }));
    }

    private static int rowStep() {
        return 28;
    }

    private void history(GuiGraphics g, int x, int hw, int mx, int my) {
        fill(g, x, 0, hw, h, 0xFF252528);
        if (x > 0) fill(g, x, 0, 1, h, 0xFF3A3A3E);
        else hits.add(new Hit(0, 0, w, h, () -> {}));          // поверх кнопок: щелчки не проходят насквозь
        text(g, tr("os.retrotech.calc.history"), x + 8, 22, TXT2, true, hw - 16);
        if (HISTORY.isEmpty()) {
            text(g, tr("os.retrotech.calc.no_history"), x + 8, 36, TXT2, false, hw - 16);
            return;
        }
        int rowH = 22, y0 = 34;
        int top = y0 - 1, low = h - 19, off = histScroll.step(HISTORY.size() * rowH - (low - top));
        clip(g, x + 1, top, hw - 1, low - top);
        for (int i = off / rowH; i < HISTORY.size() && y0 + i * rowH - off < low; i++) {
            String[] e = HISTORY.get(i);
            int y = y0 + i * rowH - off, t0 = Math.max(top, y - 1), t1 = Math.min(low, y + rowH - 2);
            if (t1 <= t0) continue;
            boolean over = in(x + 3, t0, hw - 6, t1 - t0, mx, my);
            if (over) rect(g, x + 3, y - 1, hw - 6, rowH - 1, 4, 0xFF3A3A3E);
            textRight(g, pretty(e[0]), x + hw - 8, y + 1, TXT2, false, hw - 16);
            textRight(g, pretty(format(e[1])), x + hw - 8, y + 10, TXT, true, hw - 16);
            String val = e[1];
            hits.add(new Hit(x + 3, t0, hw - 6, t1 - t0, () -> {
                os.click();
                if (shown || expr.length() == 0) {
                    expr.setLength(0);
                    shown = false;
                    shownExpr = "";
                }
                append(val);
                if (overlay()) historyOpen = false;
            }));
        }
        unclip(g);
        String clear = tr("os.retrotech.calc.clear");
        boolean over = in(x + 3, h - 16, hw - 6, 12, mx, my);
        text(g, clear, x + 8, h - 13, over ? OP_H : OP, false, hw - 16);
        hits.add(new Hit(x + 3, h - 16, hw - 6, 12, () -> {
            os.click();
            HISTORY.clear();
        }));
    }

    // ------------------------------------------------------------------ события
    @Override
    public boolean click(int mx, int my) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hh = hits.get(i);
            if (in(hh.x(), hh.y(), hh.w(), hh.h(), mx, my)) {
                hh.action().run();
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (historyOpen) histScroll.by((float) -delta * rowStep());
        return true;
    }

    @Override
    public boolean back() {
        if (expr.length() > 0 || shown) {
            press("C");
            return true;
        }
        return false;
    }

    @Override
    public boolean key(int key, int mods) {
        boolean ctrl = (mods & 2) != 0 || (mods & 8) != 0;
        switch (key) {
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> press("=");
            case InputConstants.KEY_BACKSPACE -> press("BK");
            case InputConstants.KEY_DELETE -> press("C");
            case InputConstants.KEY_C -> {
                if (!ctrl) return false;
                Minecraft.getInstance().keyboardHandler.setClipboard(shown ? expr.toString() : expr.toString());
            }
            case InputConstants.KEY_V -> {
                if (!ctrl) return false;
                String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
                if (clip != null) for (char c : clip.toCharArray()) typed(c);
            }
            case InputConstants.KEY_SPACE -> {}
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean typed(char c) {
        String in = switch (c) {
            case '0', '1', '2', '3', '4', '5', '6', '7', '8', '9' -> String.valueOf(c);
            case '.', ',' -> ".";
            case '+' -> "+";
            case '-', '−' -> "−";
            case '*', 'x', 'х', '×' -> "×";
            case '/', ':', '÷' -> "÷";
            case '^' -> "^";
            case '(' -> "(";
            case ')' -> ")";
            case '%' -> "%";
            case '!' -> "!";
            case '=' -> "=";
            case 'p', 'з' -> "π";
            case 'e', 'у' -> "e";
            case 'c', 'C', 'с', 'С' -> "C";
            default -> null;
        };
        if (in == null) return false;
        press(in);
        return true;
    }
}

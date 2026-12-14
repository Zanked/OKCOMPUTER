package com.retrotech.client.os.apps;

/**
 * Разбор и счёт выражений калькулятора: + − × ÷ ^, скобки, проценты, факториал, квадрат/куб, π и e, функции
 * sin cos tan ln log √ ∛ и неявное умножение («2π», «3(4)»). Без классов Minecraft — проверяется отдельно.
 */
final class Calc {
    static final class Error extends RuntimeException {
        final boolean divZero;

        Error(boolean divZero) {
            super(null, null, false, false);
            this.divZero = divZero;
        }
    }

    private final String s;
    private int i;
    private final boolean deg;

    private Calc(String s, boolean deg) {
        this.s = s;
        this.deg = deg;
    }

    /** Значение выражения; незакрытые скобки закрываются сами. Бросает Error. */
    static double eval(String expr, boolean degrees) {
        StringBuilder b = new StringBuilder(expr);
        int open = 0;
        for (int k = 0; k < expr.length(); k++) {
            char c = expr.charAt(k);
            if (c == '(') open++;
            else if (c == ')') open--;
        }
        for (; open > 0; open--) b.append(')');
        Calc c = new Calc(b.toString(), degrees);
        double v = c.expr();
        if (c.i != c.s.length()) throw new Error(false);
        if (Double.isNaN(v) || Double.isInfinite(v)) throw new Error(false);
        return v;
    }

    private char peek() {
        return i < s.length() ? s.charAt(i) : '\0';
    }

    private double expr() {
        double v = term();
        while (true) {
            char c = peek();
            if (c == '+') {
                i++;
                v += termPercent(v);
            } else if (c == '−' || c == '-') {
                i++;
                v -= termPercent(v);
            } else return v;
        }
    }

    /** «200 + 10%» = 220, как в обычных калькуляторах: процент от левой части. */
    private double termPercent(double left) {
        int start = i;
        double t = term();
        if (i > start && s.charAt(i - 1) == '%' && isPlainPercent(start)) return left * t;
        return t;
    }

    private boolean isPlainPercent(int start) {
        for (int k = start; k < i - 1; k++) {
            char c = s.charAt(k);
            if (!(Character.isDigit(c) || c == '.')) return false;
        }
        return true;
    }

    private double term() {
        double v = power();
        while (true) {
            char c = peek();
            if (c == '×' || c == '*') {
                i++;
                v *= power();
            } else if (c == '÷' || c == '/') {
                i++;
                double d = power();
                if (d == 0) throw new Error(true);
                v /= d;
            } else if (startsValue(c)) {
                v *= power();                       // неявное умножение: 2π, 3(4), (1)(2)
            } else return v;
        }
    }

    private boolean startsValue(char c) {
        return Character.isDigit(c) || c == '.' || c == '(' || c == 'π' || c == 'e' || c == '√' || c == '∛' || Character.isLetter(c) && c != 'e';
    }

    private double power() {
        double base = unary();
        if (peek() == '^') {
            i++;
            double ex = power();                    // справа налево: 2^3^2 = 2^9
            return Math.pow(base, ex);
        }
        return base;
    }

    private double unary() {
        char c = peek();
        if (c == '−' || c == '-') {
            i++;
            return -unary();
        }
        if (c == '+') {
            i++;
            return unary();
        }
        return postfix();
    }

    private double postfix() {
        double v = primary();
        while (true) {
            char c = peek();
            if (c == '!') {
                i++;
                v = factorial(v);
            } else if (c == '%') {
                i++;
                v /= 100;
            } else if (c == '²') {
                i++;
                v = v * v;
            } else if (c == '³') {
                i++;
                v = v * v * v;
            } else return v;
        }
    }

    private static double factorial(double v) {
        if (v < 0 || v != Math.floor(v) || v > 170) throw new Error(false);
        double r = 1;
        for (int k = 2; k <= (int) v; k++) r *= k;
        return r;
    }

    private double primary() {
        char c = peek();
        if (c == '(') {
            i++;
            double v = expr();
            if (peek() != ')') throw new Error(false);
            i++;
            return v;
        }
        if (Character.isDigit(c) || c == '.') return number();
        if (c == 'π') {
            i++;
            return Math.PI;
        }
        if (c == '√' || c == '∛') {
            i++;
            double v = peek() == '(' ? primary() : postfix();
            if (c == '√') {
                if (v < 0) throw new Error(false);
                return Math.sqrt(v);
            }
            return Math.cbrt(v);
        }
        for (String f : new String[] {"sin", "cos", "tan", "ln", "log"}) {
            if (s.startsWith(f, i)) {
                i += f.length();
                double v = peek() == '(' ? primary() : postfix();
                return fn(f, v);
            }
        }
        if (c == 'e') {
            i++;
            return Math.E;
        }
        throw new Error(false);
    }

    private double fn(String f, double v) {
        double a = deg ? Math.toRadians(v) : v;
        return switch (f) {
            case "sin" -> clean(Math.sin(a));
            case "cos" -> clean(Math.cos(a));
            case "tan" -> {
                if (Math.abs(Math.cos(a)) < 1e-12) throw new Error(false);
                yield clean(Math.tan(a));
            }
            case "ln" -> {
                if (v <= 0) throw new Error(false);
                yield Math.log(v);
            }
            default -> {
                if (v <= 0) throw new Error(false);
                yield Math.log10(v);
            }
        };
    }

    /** sin(180°) = 0, а не 1.2e-16. */
    private static double clean(double v) {
        return Math.abs(v) < 1e-13 ? 0 : v;
    }

    private double number() {
        int start = i;
        boolean dot = false;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isDigit(c)) i++;
            else if (c == '.' && !dot) {
                dot = true;
                i++;
            } else break;
        }
        String n = s.substring(start, i);
        if (n.equals(".")) throw new Error(false);
        return Double.parseDouble(n);
    }

    /** Число для показа: до 10 значащих цифр, без хвостовых нулей; очень большие и маленькие — с порядком. */
    static String format(double v, char sep) {
        if (v == 0) return "0";
        double a = Math.abs(v);
        String out;
        if (a >= 1e12 || a < 1e-9) {
            String e = String.format(java.util.Locale.ROOT, "%.6e", v);
            String mant = e.substring(0, e.indexOf('e')), exp = e.substring(e.indexOf('e') + 1);
            if (mant.contains(".")) mant = mant.replaceAll("0+$", "").replaceAll("\\.$", "");
            out = mant + "e" + Integer.parseInt(exp);
        } else {
            java.math.BigDecimal bd = new java.math.BigDecimal(v).round(new java.math.MathContext(10));
            out = bd.stripTrailingZeros().toPlainString();
        }
        return out.replace('.', sep).replace('-', '−');
    }
}

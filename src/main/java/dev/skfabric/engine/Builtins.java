package dev.skfabric.engine;

import java.util.*;
import org.joml.Quaternionf;

/**
 * Built-in script functions that vanilla Skript ships with: round, floor, ceil, abs, sqrt, min, max, mod, clamp, trig
 * (degrees, like Skript), ln/log/exp, signum and concat. A script function with the same name always wins.
 */
public final class Builtins {
    private Builtins() {}

    private static double num(List<List<Object>> a, int i, String fn) {
        if (i >= a.size() || a.get(i).isEmpty()) throw new SkriptException("Function " + fn + "() is missing argument " + (i + 1));
        Object o = a.get(i).get(0);
        if (o instanceof Number n) return n.doubleValue();
        Double d = null;
        try { d = Double.parseDouble(String.valueOf(o).trim()); } catch (NumberFormatException ignored) {}
        if (d == null) throw new SkriptException("Function " + fn + "() expects a number, got '" + Types.str(o) + "'");
        return d;
    }
    private static List<Double> all(List<List<Object>> a, String fn) {
        List<Double> out = new ArrayList<>();
        for (int i = 0; i < a.size(); i++) for (Object o : a.get(i)) {
            if (o instanceof Number n) out.add(n.doubleValue());
            else throw new SkriptException("Function " + fn + "() expects numbers, got '" + Types.str(o) + "'");
        }
        if (out.isEmpty()) throw new SkriptException("Function " + fn + "() needs at least one number");
        return out;
    }
    private static List<Object> one(Object v) { return new ArrayList<>(List.of(v)); }
    private static void arity(List<List<Object>> a, String fn, int min, int max) {
        if (a.size() < min || a.size() > max)
            throw new SkriptException("Function " + fn + "() takes " + (min == max ? String.valueOf(min) : min + " to " + max) + " argument(s), got " + a.size());
    }

    public static boolean exists(String name) { return NAMES.contains(name.toLowerCase(Locale.ROOT)); }
    private static final Set<String> NAMES = Set.of("round", "floor", "ceil", "ceiling", "abs", "sqrt", "min", "max", "mod", "clamp",
            "sin", "cos", "tan", "asin", "acos", "atan", "atan2", "ln", "log", "exp", "signum", "sign", "concat", "cbrt", "trunc", "vector", "quaternion");

    /** @return the result list, or null when no built-in has that name. */
    public static List<Object> call(String name, List<List<Object>> a) {
        String fn = name.toLowerCase(Locale.ROOT);
        switch (fn) {
            case "round" -> {
                arity(a, fn, 1, 2);
                double v = num(a, 0, fn);
                if (a.size() == 1) return one((double) Math.round(v));
                double m = Math.pow(10, (int) num(a, 1, fn));
                return one(Math.round(v * m) / m);
            }
            case "floor" -> { arity(a, fn, 1, 1); return one(Math.floor(num(a, 0, fn))); }
            case "ceil", "ceiling" -> { arity(a, fn, 1, 1); return one(Math.ceil(num(a, 0, fn))); }
            case "trunc" -> { arity(a, fn, 1, 1); double v = num(a, 0, fn); return one(v < 0 ? Math.ceil(v) : Math.floor(v)); }
            case "abs" -> { arity(a, fn, 1, 1); return one(Math.abs(num(a, 0, fn))); }
            case "sqrt" -> { arity(a, fn, 1, 1); return one(Math.sqrt(num(a, 0, fn))); }
            case "cbrt" -> { arity(a, fn, 1, 1); return one(Math.cbrt(num(a, 0, fn))); }
            case "min" -> { return one(Collections.min(all(a, fn))); }
            case "max" -> { return one(Collections.max(all(a, fn))); }
            case "mod" -> { arity(a, fn, 2, 2); double d = num(a, 1, fn); return one(d == 0 ? Double.NaN : ((num(a, 0, fn) % d) + d) % d); }
            case "clamp" -> {
                arity(a, fn, 3, 3);
                double lo = Math.min(num(a, 1, fn), num(a, 2, fn)), hi = Math.max(num(a, 1, fn), num(a, 2, fn));
                return one(Math.max(lo, Math.min(hi, num(a, 0, fn))));
            }
            // Skript's trig functions work in degrees
            case "sin" -> { arity(a, fn, 1, 1); return one(Math.sin(Math.toRadians(num(a, 0, fn)))); }
            case "cos" -> { arity(a, fn, 1, 1); return one(Math.cos(Math.toRadians(num(a, 0, fn)))); }
            case "tan" -> { arity(a, fn, 1, 1); return one(Math.tan(Math.toRadians(num(a, 0, fn)))); }
            case "asin" -> { arity(a, fn, 1, 1); return one(Math.toDegrees(Math.asin(num(a, 0, fn)))); }
            case "acos" -> { arity(a, fn, 1, 1); return one(Math.toDegrees(Math.acos(num(a, 0, fn)))); }
            case "atan" -> { arity(a, fn, 1, 1); return one(Math.toDegrees(Math.atan(num(a, 0, fn)))); }
            case "atan2" -> { arity(a, fn, 2, 2); return one(Math.toDegrees(Math.atan2(num(a, 0, fn), num(a, 1, fn)))); }
            case "ln" -> { arity(a, fn, 1, 1); return one(Math.log(num(a, 0, fn))); }
            case "log" -> {
                arity(a, fn, 1, 2);
                if (a.size() == 1) return one(Math.log10(num(a, 0, fn)));
                return one(Math.log(num(a, 0, fn)) / Math.log(num(a, 1, fn)));
            }
            case "exp" -> { arity(a, fn, 1, 1); return one(Math.exp(num(a, 0, fn))); }
            case "signum", "sign" -> { arity(a, fn, 1, 1); return one(Math.signum(num(a, 0, fn))); }
            case "concat" -> {
                StringBuilder sb = new StringBuilder();
                for (List<Object> l : a) for (Object o : l) sb.append(Types.str(o));
                return one(sb.toString());
            }
            case "vector" -> {
                arity(a, fn, 3, 3);
                return one(new Types.Vector(num(a, 0, fn), num(a, 1, fn), num(a, 2, fn)));
            }
            case "quaternion" -> {
                arity(a, fn, 4, 4);
                return one(new Quaternionf((float) num(a, 0, fn), (float) num(a, 1, fn), (float) num(a, 2, fn), (float) num(a, 3, fn)));
            }
            default -> { return null; }
        }
    }
}

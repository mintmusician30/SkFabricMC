package dev.skfabric.engine;

import java.util.*;

/** Engine-level SkBee syntax from the remaining-syntax list, part 1: task ids, runtime effect parsing, log effect, class info check. */
public final class SkBeeRemainingEngine {
    private SkBeeRemainingEngine() {}

    private static void classInfo(String verb, boolean registered) {
        Syntax.cond("class info (by class|with codename) %string% " + verb, (c, a) -> {
            Object v = a[0].one(c);
            return v != null && Types.knownType(Types.str(v)) == registered;
        });
    }

    public static void register() {
        Syntax.expr("[the] last [started|scheduled|created] task id", a -> Expr.fn(c -> (double) Sched.lastTaskId));
        Syntax.effect("(stop|cancel) task[s] with id[s] %numbers%", (c, a) -> { for (Object o : a[0].all(c)) Sched.cancelTask((int) Types.toNum(o)); });

        Syntax.effectDetailed("skbee [test] (log|debug) %strings%", (c, a, src) -> {
            String tag = src.toLowerCase(Locale.ROOT).contains("debug") ? "[SkBee debug] " : "[SkBee] ";
            for (Object o : a[0].all(c)) Bus.error(tag + Types.str(o), null);
        });

        Syntax.effect("parse effect[s] %strings% [from %-commandsender%]", (c, a) -> {
            List<String> lines = new ArrayList<>();
            for (Object o : a[0].all(c)) lines.add(Types.str(o));
            Block b;
            try { b = Parser.compileEffects(c.script, lines); }
            catch (SkriptException e) { c.set("parse-error", e.getMessage()); return; }
            if (a[1] != null) { Object s = a[1].one(c); if (s != null) c.set("sender", s); }
            b.run(c, () -> {});
        });
        Syntax.expr("[the] last effect parse error", a -> Expr.fn(c -> c.get("parse-error")));

        Syntax.expr("parse condition[s] %strings%", a -> Expr.fn(c -> {
            boolean ok = true;
            for (Object o : a[0].all(c)) {
                try { ok &= Parser.compileCondition(c.script, Types.str(o)).test(c); }
                catch (SkriptException e) { c.set("parse-error", e.getMessage()); return false; }
            }
            return ok;
        }));
        Syntax.expr("parse effect[s] %strings% [from %-commandsender%]", a -> Expr.fn(c -> {
            List<String> lines = new ArrayList<>(); for (Object o : a[0].all(c)) lines.add(Types.str(o));
            try { Parser.compileEffects(c.script, lines).run(c, () -> {}); return true; }
            catch (SkriptException e) { c.set("parse-error", e.getMessage()); return false; }
        }));
        Syntax.expr("(current|last [created]) task id", a -> Expr.fn(c -> (double) Sched.lastTaskId));
        classInfo("(is|are) registered", true);
        classInfo("(isn't|is not|aren't|are not) registered", false);
    }
}

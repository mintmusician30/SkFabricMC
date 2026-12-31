package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

/** Behavioural checks for the 204-pattern source-derived Pumpkin context expressions. */
public final class PumpkinContextExpressionsTest {
    private static int checks;
    private static void ok(String name, boolean condition) { checks++; if (!condition) throw new AssertionError("FAIL " + name); }
    private static Object evalPattern(String input, String sourcePattern, Ctx c, Expr... args) {
        for (boolean conj : new boolean[]{false, true}) {
            for (Syntax.Hit<Syntax.Fac> hit : Syntax.matchExprs(input, conj)) {
                if (hit.pat().src.equals(sourcePattern)) return hit.fn().make(args).one(c);
            }
        }
        throw new AssertionError("No source pattern matched: " + sourcePattern + " for " + input);
    }
    private static List<Object> evalAllPattern(String input, String sourcePattern, Ctx c, Expr... args) {
        for (boolean conj : new boolean[]{false, true}) {
            for (Syntax.Hit<Syntax.Fac> hit : Syntax.matchExprs(input, conj)) {
                if (hit.pat().src.equals(sourcePattern)) return hit.fn().make(args).all(c);
            }
        }
        throw new AssertionError("No source pattern matched: " + sourcePattern + " for " + input);
    }
    private static Expr scalar(Object v) { return Expr.constant(v); }
    private static Expr values(Object... v) { return c -> new ArrayList<>(Arrays.asList(v)); }

    public static void main(String[] args) {
        CoreSyntax.registerBasics();
        CoreSyntax.registerFallbacks();
        ok("exactly 204 source patterns in this set", PumpkinContextExpressions.count() == 204);
        ok("204 unique source patterns", new HashSet<>(PumpkinContextExpressions.patterns()).size() == 204);

        Ctx c = new Ctx();
        c.set("input", "chat-value");
        ok("typed input expression uses current event input", "chat-value".equals(evalPattern("string input", "%*classinfo% input", c)));
        String rangePattern = "[(all [[of] the]|the)] (numbers|1¦integers|2¦decimals) (between|from) %number% (and|to) %number%";
        List<Object> range = evalAllPattern("numbers between 2 and 5", rangePattern, c, scalar(2.0), scalar(5.0));
        ok("inclusive numeric range", range.equals(List.of(2.0, 3.0, 4.0, 5.0)));

        Object cross = evalPattern("vecA cross vecB", "%vector% cross %vector%", c, scalar(new Types.Vector(1, 0, 0)), scalar(new Types.Vector(0, 1, 0)));
        ok("vector cross product", cross.equals(new Types.Vector(0, 0, 1)));
        Object dot = evalPattern("vecA dot vecB", "%vector% dot %vector%", c, scalar(new Types.Vector(1, 2, 3)), scalar(new Types.Vector(4, 5, 6)));
        ok("vector dot product", Double.valueOf(32).equals(dot));
        Object projected = evalPattern("projection of vecA onto vecB", "[vector] projection [of] %vector% on[to] %vector%", c, scalar(new Types.Vector(2, 2, 0)), scalar(new Types.Vector(1, 0, 0)));
        ok("vector projection", projected.equals(new Types.Vector(2, 0, 0)));
        Object normalized = evalPattern("normalize vecA", "normali(z|s)e[d] %vector%", c, scalar(new Types.Vector(0, 3, 4)));
        ok("vector normalization", normalized instanceof Types.Vector v && Math.abs(v.x()) < 1e-9 && Math.abs(v.y() - .6) < 1e-9 && Math.abs(v.z() - .8) < 1e-9);

        Object random = evalPattern("random vector", "[a[n]] random vector", c);
        ok("random vector is normalized", random instanceof Types.Vector v && Math.abs(v.length() - 1) < 1e-9);
        Object between = evalPattern("midpoint between vecA and vecB", "[the] mid[-]point (of|between) %location/vector% and %location/vector%", c, scalar(new Types.Vector(0, 0, 0)), scalar(new Types.Vector(2, 4, 6)));
        ok("vector midpoint", between.equals(new Types.Vector(1, 2, 3)));
        Object delta = evalPattern("vector between vecA and vecB", "[the] vector (from|between) %location% (to|and) %location%", c, scalar(new Types.Vector(1, 1, 1)), scalar(new Types.Vector(4, 5, 6)));
        ok("vector between locations", delta.equals(new Types.Vector(3, 4, 5)));

        List<Object> without = evalAllPattern("values excluding values", "%objects% (except|excluding|not including) %objects%", c, values("a", "b", "c"), values("b"));
        ok("collection exclusion", without.equals(List.of("a", "c")));
        List<Object> shuffled = evalAllPattern("shuffled values", "shuffled %objects%", c, values("a", "b", "c"));
        ok("shuffle preserves values", new HashSet<>(shuffled).equals(Set.of("a", "b", "c")));

        c.set("damage", 4.5);
        ok("event final damage context", Double.valueOf(4.5).equals(evalPattern("final damage", "[the] final damage", c)));
        c.set("block", "stone-block");
        ok("event source block context", "stone-block".equals(evalPattern("source block", "[the] source block", c)));
        c.set("old-state", "stone").set("new-state", "air");
        ok("former state expression", "stone".equals(evalPattern("old state of block", "[the] (former|past|old) [state] [of] %~objects%", c, scalar("block"))));
        ok("before-event state expression", "stone".equals(evalPattern("block before the event", "%~objects% before [the event]", c, scalar("block"))));
        ok("future state expression", "air".equals(evalPattern("new state of block", "[the] (future|to-be|new) [state] [of] %~objects%", c, scalar("block"))));
        ok("after-event state expression", "air".equals(evalPattern("block after the event", "%~objects%(-to-be| after[(wards| the event)])", c, scalar("block"))));
        c.set("attacker", "attacker-token");
        ok("event attacker context", "attacker-token".equals(evalPattern("attacker", "[the] (attacker|damager)", c)));
        c.set("world", "overworld-token");
        ok("event world context", "overworld-token".equals(evalPattern("world", "[the] world [of %locations/entities/chunk%]", c)));
        c.set("break-speed", 1.75);
        ok("event break speed context", Double.valueOf(1.75).equals(evalPattern("break speed", "[the] break speed[s] [of %blocks%] [for %players%]", c)));
        Object fabricConfig = evalPattern("skfabric config", "[the] skfabric config", c);
        ok("SkFabric config expression exposes immutable settings map", fabricConfig instanceof Map<?, ?> m && m.containsKey("max-steps-per-run") && m.containsKey("syntax-correction-mode"));
        Map<String, Object> nodeMap = Map.of("alpha", 1, "beta", 2);
        List<Object> nodeKeys = evalAllPattern("nodes in config", "[the] nodes (of|in) %nodes%", c, scalar(nodeMap));
        ok("nodes expression returns keys from a map-backed node", nodeKeys instanceof List<?> l && new HashSet<>(l).equals(Set.of("alpha", "beta")));
        Object nodeValue = evalPattern("node alpha in config", "[the] node %string% (of|in) %node%", c, scalar("alpha"), scalar(nodeMap));
        ok("node expression reads map-backed node value", Integer.valueOf(1).equals(nodeValue));

        String datePattern = "%timespan% (ago|in the past|before [the] [date] %-date%)";
        Object date = evalPattern("2 seconds ago", datePattern, c, scalar(new Types.Timespan(40)), scalar(new Types.Date(10_000)));
        ok("timespan date arithmetic", date instanceof Types.Date d && d.millis() == 8_000);


        System.out.println("PumpkinContextExpressionsTest: " + checks + " behavioural assertions passed; 200 source patterns registered");
    }
}

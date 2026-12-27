package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

/** Bounds mapped onto regions: coordinates, direction-aware contains, lookup at a location, create bound. */
public final class BoundSyntaxTest {
    private static final List<String> OUT = new ArrayList<>(), ERR = new ArrayList<>();
    private static int checks;
    private static void test(String name, String body, String expected) {
        Bus.clear(); OUT.clear(); ERR.clear();
        StringBuilder src = new StringBuilder("on b3test:\n");
        for (String line : body.split("\\n")) src.append("    ").append(line).append('\n');
        List<String> errors = Parser.load("bound.sk", src.toString());
        if (errors.isEmpty()) Bus.fire("b3test", c -> {});
        String actual = String.join("|", OUT);
        if (!errors.isEmpty() || !actual.equals(expected) || !ERR.isEmpty()) throw new AssertionError(name + " load=" + errors + " expected=" + expected + " actual=" + actual + " errors=" + ERR);
        checks++; System.out.println("ok   " + name);
    }
    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("b3test", "b3test", null);
        Syntax.effect("b3out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        Syntax.expr("b3pt %number%, %number%, %number%", a -> Expr.fn(c -> new Regions.Point("w", Types.toNum(a[0].one(c)), Types.toNum(a[1].one(c)), Types.toNum(a[2].one(c)))));
        CoreSyntax.registerFallbacks();
        Regions.clear();
        Regions.create("r1", new Regions.Point("w", 0, 0, 0), new Regions.Point("w", 10, 20, 30));
        test("greater x", "b3out greater x coordinate of (region named \"r1\")", "10");
        test("greater y", "b3out greater y coord of (region named \"r1\")", "20");
        test("lesser z", "b3out lesser z coordinate of (region named \"r1\")", "0");
        test("contains above (inside)", "if (region named \"r1\") contains above b3pt 5, 19, 5:\n    b3out \"yes\"", "yes");
        test("contains above (outside)", "if (region named \"r1\") contains above b3pt 5, 20, 5:\n    b3out \"yes\"\nelse:\n    b3out \"no\"", "no");
        test("does not contain above", "if (region named \"r1\") does not contain above b3pt 5, 20, 5:\n    b3out \"outside\"", "outside");
        test("bound ids at location", "b3out bound ids at (b3pt 1, 1, 1)", "r1");
        test("temporary bounds are empty", "set {_a::*} to temporary bounds at (b3pt 1, 1, 1)\nb3out size of {_a::*}", "0");
        test("create bound", "create bound with id \"made\" between (b3pt 0, 0, 0) and (b3pt 4, 4, 4)\nb3out size of (all bound ids in \"w\")", "2");
        System.out.println("BoundSyntaxTest: " + checks + " checks passed");
    }
}

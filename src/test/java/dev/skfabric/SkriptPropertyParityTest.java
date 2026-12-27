package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

public final class SkriptPropertyParityTest {
    static int fails = 0, checks = 0;
    static void ok(String n, boolean c) { checks++; if (c) System.out.println("ok   " + n); else { fails++; System.out.println("FAIL " + n); } }
    static List<String> out = new ArrayList<>();
    static List<String> run(String body) {
        out.clear(); Bus.clear();
        List<String> errs = Parser.load("t.sk", "on go:\n    " + body.replace("\n", "\n    ") + "\n");
        if (!errs.isEmpty()) { out.add("LOADERR " + errs); return new ArrayList<>(out); }
        Bus.fire("go", c -> {});
        return new ArrayList<>(out);
    }
    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> out.add("ERR " + m);
        CoreSyntax.registerBasics();
        Syntax.effect("out %objects%", (c, a) -> out.add(Types.join(a[0].all(c))));
        Syntax.event("go", "go", null);
        Syntax.expr("vec %number% by %number% by %number%", a -> Expr.fn(c -> new Types.Vector(Types.toNum(a[0].one(c)), Types.toNum(a[1].one(c)), Types.toNum(a[2].one(c)))));
        Syntax.expr("date from %number%", a -> Expr.fn(c -> new Types.Date((long) Types.toNum(a[0].one(c)))));
        Syntax.expr("span %number% ticks", a -> Expr.fn(c -> new Types.Timespan((long) Types.toNum(a[0].one(c)))));
        SkriptPropertyParity.register();
        CoreSyntax.registerFallbacks();

        ok("length of string", run("out length of \"hello\"").equals(List.of("5")));
        ok("string's length", run("out \"hey\"'s length").equals(List.of("3")));
        ok("length of vector", run("out length of vec 3 by 4 by 0").equals(List.of("5")));
        ok("squared length", run("out squared length of vec 1 by 2 by 2").equals(List.of("9")));
        ok("code point", run("out unicode code point of \"A\"").equals(List.of("65")));
        ok("unix timestamp", run("out unix timestamp of date from 5000").equals(List.of("5")));
        ok("unix date round trip", run("out unix timestamp of unix date of 100").equals(List.of("100")));
        System.out.println(checks + " checks, " + fails + " failed");
        if (fails > 0) System.exit(1);
    }
}

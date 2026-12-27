package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

public final class SkriptTextVectorParityTest {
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
        SkriptPropertyParity.register();
        SkriptTextVectorParity.register();
        CoreSyntax.registerFallbacks();

        ok("raw", run("out raw \"\u00a7aHi\"").equals(List.of("&aHi")));
        ok("uncolored", run("out uncolored \"&aHi&lx\"").equals(List.of("Hix")));
        ok("colored", run("out colored \"&aHi\"").equals(List.of("\u00a7aHi")));
        ok("first string color", run("out first string color of \"&aHi &cX\"").equals(List.of("green")));
        ok("last string color code", run("out last string color code of \"&aHi &cX\"").equals(List.of("c")));
        ok("all string colors", run("out all of the string colors of \"&1a&4b\"").equals(List.of("dark blue, dark red")) || run("out all of the string colors of \"&1a&4b\"").equals(List.of("dark blue and dark red")));
        ok("contents contain", run("set {_l::*} to 1, 2, 3\nout contents of {_l::*} contain 2").equals(List.of("true")));
        ok("contents not contain", run("set {_l::*} to 1, 2, 3\nout contents of {_l::*} don't contain 2").equals(List.of("false")));
        ok("first instance replace", run("out \"a-b-c\" where first instance of \"-\" is replaced with \"+\"").equals(List.of("a+b-c")));
        ok("regex replace", run("out \"a1b22\" where regex \"[0-9]+\" is replaced with \"#\"").equals(List.of("a#b#")));
        ok("rotate around y axis", run("set {_v} to (vec 1 by 0 by 0) rotated around the y-axis by 90\nout z component of {_v}").equals(List.of("-1")));
        ok("rotate around vector", run("set {_a} to vec 0 by 0 by 1\nset {_v} to (vec 1 by 0 by 0) rotated around {_a} by 90\nout y component of {_v}").equals(List.of("1")));
        ok("x component", run("set {_v} to vec 5 by 6 by 7\nout x component of {_v}").equals(List.of("5")));
        System.out.println(checks + " checks, " + fails + " failed");
        if (fails > 0) System.exit(1);
    }
}

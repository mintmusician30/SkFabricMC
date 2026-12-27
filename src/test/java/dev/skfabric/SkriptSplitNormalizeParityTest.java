package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

public final class SkriptSplitNormalizeParityTest {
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
        SkriptSplitNormalizeParity.register();
        CoreSyntax.registerFallbacks();

        ok("split by", run("set {_l::*} to split \"a,b,c\" by \",\"\nout size of {_l::*}\nout {_l::2}").equals(List.of("3", "b")));
        ok("split using delimiter", run("set {_l::*} to \"a-b\" split using the delimiter \"-\"\nout {_l::1}").equals(List.of("a")));
        ok("split case sensitivity", run("set {_l::*} to split \"aXbxc\" at \"x\" with case sensitivity\nout size of {_l::*}").equals(List.of("2")));
        ok("split case insensitive", run("set {_l::*} to split \"aXbxc\" at \"x\"\nout size of {_l::*}").equals(List.of("3")));
        ok("first characters", run("out 2 first characters of \"hello\"").equals(List.of("he")));
        ok("last characters", run("out 3 last characters of \"hello\"").equals(List.of("llo")));
        ok("substring between", run("out part of \"abcdef\" from index 2 to 4").equals(List.of("bcd")));
        ok("normalized length", run("set {_v} to normalized (vec 3 by 4 by 0)\nout length of {_v}").equals(List.of("1")));
        ok("is normalized", run("set {_v} to vec 0 by 5 by 0\nif {_v} is normalized:\n    out \"yes\"\nelse:\n    out \"no\"").equals(List.of("no")));
        ok("async every header", Parser.load("e1.sk", "async every 5 seconds:\n    stop\nevery 2 seconds async:\n    stop\n").isEmpty());
        System.out.println(checks + " checks, " + fails + " failed");
        if (fails > 0) System.exit(1);
    }
}

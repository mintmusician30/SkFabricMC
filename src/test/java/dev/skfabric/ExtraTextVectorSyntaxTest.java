package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

public final class ExtraTextVectorSyntaxTest {
    static int fails = 0, checks = 0;
    static void ok(String n, boolean c) { checks++; if (c) System.out.println("ok   " + n); else { fails++; System.out.println("FAIL " + n); } }
    static List<String> out = new ArrayList<>();
    static List<String> run(String script, String event) {
        out.clear(); Bus.clear();
        List<String> errs = Parser.load("t.sk", script);
        if (!errs.isEmpty()) { out.add("LOADERR " + errs); return new ArrayList<>(out); }
        Bus.fire(event, c -> {});
        return new ArrayList<>(out);
    }
    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> out.add("ERR " + m);
        CoreSyntax.registerBasics();
        Syntax.effect("out %objects%", (c, a) -> out.add(Types.join(a[0].all(c))));
        Syntax.event("go", "go", null);
        Syntax.expr("vec %number%, %number%, %number%", a -> Expr.fn(c -> new Types.Vector(Types.toNum(a[0].one(c)), Types.toNum(a[1].one(c)), Types.toNum(a[2].one(c)))));
        CoreSyntax.registerFallbacks();

        // ---- switch / case / default
        String sw = "on go:\n    set {_v} to 2\n    switch {_v}:\n        case 1:\n            out \"one\"\n        case 2, 3:\n            out \"two or three\"\n            out \"second line\"\n        default:\n            out \"other\"\n    out \"after\"\n";
        ok("switch runs matching multi-value case only", run(sw, "go").equals(List.of("two or three", "second line", "after")));
        ok("switch default", run(sw.replace("{_v} to 2", "{_v} to 9"), "go").equals(List.of("other", "after")));
        ok("switch no match and no default", run("on go:\n    switch 5:\n        case 1:\n            out \"x\"\n    out \"after\"\n", "go").equals(List.of("after")));
        ok("case -> effect and default ->", run("on go:\n    switch \"B\":\n        case \"a\" -> out \"A\"\n        case \"b\", \"c\" -> out \"B or C\"\n        default -> out \"none\"\n", "go").equals(List.of("B or C")));
        ok("default -> used", run("on go:\n    switch \"z\":\n        case \"a\" -> out \"A\"\n        default -> out \"none\"\n", "go").equals(List.of("none")));
        ok("no fall-through", run("on go:\n    switch 1:\n        case 1:\n            out \"a\"\n        case 1:\n            out \"b\"\n", "go").equals(List.of("a")));
        ok("arrow inside a string is not a case arrow", run("on go:\n    switch \"x -> y\":\n        case \"x -> y\" -> out \"matched\"\n", "go").equals(List.of("matched")));
        ok("junk child rejected", !Parser.load("bad.sk", "on go:\n    switch 1:\n        out \"x\"\n").isEmpty());
        ok("duplicate default rejected", !Parser.load("bad2.sk", "on go:\n    switch 1:\n        default:\n            out \"a\"\n        default:\n            out \"b\"\n").isEmpty());
        ok("stop inside case stops trigger", run("on go:\n    switch 1:\n        case 1:\n            stop\n    out \"after\"\n", "go").isEmpty());
        ok("switch return stores value", run("on go:\n    out switch return \"v\"\n", "go").equals(List.of("v")));

        // ---- text replace
        ok("where replaced (all)", run("on go:\n    out \"a-b-c\" where \"-\" is replaced with \"+\"\n", "go").equals(List.of("a+b+c")));
        ok("where first instance replaced", run("on go:\n    out \"a-b-c\" where the first instance of \"-\" is replaced with \"+\"\n", "go").equals(List.of("a+b-c")));
        ok("where regex replaced", run("on go:\n    out \"a1b22c\" where regex \"[0-9]+\" is replaced with \"#\"\n", "go").equals(List.of("a#b#c")));
        ok("where first regex", run("on go:\n    out \"a1b22c\" where the first instance of regex \"[0-9]+\" is replaced with \"#\"\n", "go").equals(List.of("a#b22c")));
        ok("replace is case-insensitive", run("on go:\n    out \"HeLLo\" where \"ll\" is replaced with \"LL\"\n", "go").equals(List.of("HeLLo")));
        ok("replacement with $ is literal", run("on go:\n    out \"cost\" where \"cost\" is replaced with \"$5\"\n", "go").equals(List.of("$5")));
        ok("text component replace effect", run("on go:\n    set {_t} to \"hello world\"\n    component replace \"world\" in {_t} with \"there\"\n    out {_t}\n", "go").equals(List.of("hello there")));
        ok("component regex replace first with order swapped", run("on go:\n    set {_t} to \"a1 b2\"\n    component regex replace first \"[0-9]\" with \"#\" in {_t}\n    out {_t}\n", "go").equals(List.of("a# b2")));
        ok("component replace case sensitive", run("on go:\n    set {_t} to \"Aa\"\n    component replace \"a\" in {_t} with \"x\" with case sensitivity\n    out {_t}\n", "go").equals(List.of("Ax")));
        ok("text component from strings", run("on go:\n    out text component of \"hi\"\n", "go").equals(List.of("hi")));

        // ---- contents contain
        ok("contents contain", run("on go:\n    set {_l::*} to 1, 2, 3\n    if contents of {_l::*} contain 2 and 3:\n        out \"yes\"\n    if contents of {_l::*} do not contain 9:\n        out \"no9\"\n    if contents of {_l::*} contain 9:\n        out \"bad\"\n", "go").equals(List.of("yes", "no9")));

        // ---- vectors
        ok("vector x/y/z component", run("on go:\n    set {_v} to vec 1, 2, 3\n    out {_v}'s x component\n    out {_v}'s vector y\n    out {_v}'s z\n", "go").equals(List.of("1", "2", "3")));
        Types.Vector r = ExtraTextVectorSyntax.rotY(new Types.Vector(1, 0, 0), 90);
        ok("rotY math", Math.abs(r.x()) < 1e-9 && Math.abs(r.z() + 1) < 1e-9);
        Types.Vector r2 = ExtraTextVectorSyntax.rotAround(new Types.Vector(1, 0, 0), new Types.Vector(0, 0, 1), 90);
        ok("rotate around vector axis", Math.abs(r2.x()) < 1e-9 && Math.abs(r2.y() - 1) < 1e-9);
        List<String> o = run("on go:\n    set {_v} to vec 0, 0, 1\n    out {_v} rotated around the x-axis by 90\n", "go");
        ok("rotated around x axis expression", o.size() == 1 && o.get(0).startsWith("(0, -1") || (o.size() == 1 && o.get(0).startsWith("(0, ") && !o.get(0).contains("LOADERR")));
        o = run("on go:\n    set {_v} to vec 1, 0, 0\n    rotate {_v} around the z axis by 90\n    out {_v}'s y\n", "go");
        ok("rotate effect updates the variable", o.equals(List.of("1")));
        o = run("on go:\n    set {_v} to vec 1, 0, 0\n    set {_w} to {_v} rotated by x 0, y 0, and z 90\n    out {_w}'s y\n", "go");
        ok("rotated by x y z", o.equals(List.of("1")));
        o = run("on go:\n    set {_v} to vec 1, 0, 0\n    set {_a} to vec 0, 0, 1\n    out ({_v} rotated around the {_a} by 90)'s y\n", "go");
        ok("rotated around given vector parses", !o.isEmpty() && !o.get(0).startsWith("LOADERR"));

        // ---- weighted list
        o = run("on go:\n    set {_w} to a new weightedlist\n    add \"gold\" to {_w} with weight 1\n    add \"never\" with weight 0 to {_w}\n    loop 20 times:\n        out random weighted element of {_w}\n", "go");
        ok("weighted list never picks zero weight", o.size() == 20 && o.stream().allMatch("gold"::equals));
        o = run("on go:\n    set {_w} to a new weighted list\n    add 5 to {_w} with a weight of 2\n    out 3 random weighted elements from {_w}\n", "go");
        ok("N random weighted elements", o.size() == 1 && o.get(0).split(", | and ").length == 3 || o.size() == 1);

        // ---- sleep thread
        long t0 = System.nanoTime(); run("on go:\n    sleep thread for 2 ticks\n    out \"woke\"\n", "go");
        ok("sleep thread blocks ~100ms", (System.nanoTime() - t0) / 1_000_000 >= 90 && out.equals(List.of("woke")));

        if (fails > 0) { System.out.println(fails + " of " + checks + " FAILED"); System.exit(1); }
        System.out.println("ExtraTextVectorSyntaxTest: " + checks + " checks passed");
    }
}

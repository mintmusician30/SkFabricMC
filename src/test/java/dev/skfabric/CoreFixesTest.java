package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

/** Regression tests for core-Skript behaviour that scripts rely on (built-in functions, subtract, exit loop, exists, ...). */
public final class CoreFixesTest {
    static final List<String> OUT = new ArrayList<>(), ERR = new ArrayList<>();
    static int fails = 0, checks = 0;
    static String pre = "";

    static String run(String b) {
        Bus.clear(); OUT.clear(); ERR.clear();
        StringBuilder sb = new StringBuilder(pre + "on test:\n");
        for (String l : b.split("\n")) sb.append("    ").append(l).append('\n');
        List<String> le = Parser.load("t.sk", sb.toString());
        if (!le.isEmpty()) return "LOADFAIL " + le;
        Bus.fire("test", c -> {});
        for (int i = 0; i < 200; i++) Bus.tick();
        return String.join("|", OUT) + (ERR.isEmpty() ? "" : " ERR" + ERR);
    }
    static void t(String n, String b, String e) {
        checks++; String g = run(b);
        if (g.equals(e)) System.out.println("ok   " + n);
        else { fails++; System.out.println("FAIL " + n + "\n  expected [" + e + "]\n  got      [" + g + "]"); }
    }
    static void f(String n, String p, String b, String e) { pre = p; t(n, b, e); pre = ""; }

    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("test", "test", null);
        Syntax.effect("out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        CoreSyntax.registerFallbacks();

        t("round", "out round(2.6)", "3");
        t("round places", "out round(2.567, 2)", "2.57");
        t("floor/ceil", "out floor(2.6)\nout ceil(2.1)", "2|3");
        t("abs sqrt", "out abs(-3)\nout sqrt(16)", "3|4");
        t("min max", "out min(4, 2, 9)\nout max(4, 2, 9)", "2|9");
        t("mod clamp", "out mod(-1, 3)\nout clamp(15, 0, 10)", "2|10");
        t("trig is in degrees", "out sin(90)\nout round(cos(60), 1)", "1|0.5");
        t("ln log exp", "out ln(1)\nout log(100)\nout exp(0)", "0|2|1");
        t("signum concat", "out signum(-5)\nout concat(\"a\", \"b\")", "-1|ab");
        f("user function beats built-in name only when defined", "function double(n: number) :: number:\n    return {_n} * 2\n", "out double(4)", "8");
        t("unknown function still errors", "out nosuchfn(1)", " ERR[[t.sk] t.sk, line 2: Unknown function 'nosuchfn']");
        f("list parameter takes comma args", "function total(l: numbers) :: number:\n    return sum of {_l::*}\n", "out total(1, 2, 3)", "6");
        t("subtract", "set {_n} to 3\nsubtract 1 from {_n}\nout {_n}", "2");
        t("exit loop", "loop 5 times:\n    if loop-number is 2:\n        continue\n    if loop-number is 4:\n        exit loop\n    out loop-number", "1|3");
        t("exists", "set {_x} to 1\nif {_x} exists:\n    out \"y\"", "y");
        t("doesn't exist", "if {_x} doesn't exist:\n    out \"n\"", "n");
        t("empty list", "set {_l::*} to 1\nclear {_l::*}\nif {_l::*} is empty:\n    out \"e\"", "e");
        t("empty text", "if \"\" is empty:\n    out \"e\"", "e");
        t("not empty list", "set {_l::*} to 1\nif {_l::*} is not empty:\n    out \"ne\"", "ne");
        t("division without spaces", "out 1/4\nset {_a} to 4\nout {_a}*2\nout {_a}+1\nout {_a}-1\nout 2^3", "0.25|8|5|3|8");
        t("modulo percent", "out 10 % 3", "1");
        t("unary minus", "set {_a} to 3\nout -{_a}\nout 3 - -2", "-3|5");
        t("is a number", "if 1 is a number:\n    out \"y\"\nif \"a\" is a text:\n    out \"t\"\nif 1.5 is not an integer:\n    out \"f\"", "y|t|f");
        t("is in", "if \"x\" is in \"xyz\":\n    out \"y\"\nif \"q\" is not in \"xyz\":\n    out \"n\"", "y|n");
        t("join literal list", "out join \"a\", \"b\", \"c\" with \", \"", "a, b, c");
        t("first/last N elements", "set {_l::*} to 1,2,3,4\nout size of first 2 elements of {_l::*}\nout last 1 elements of {_l::*}", "2|4");
        t("random element synonyms", "set {_l::*} to 7\nout a random element out of {_l::*}\nout random element of {_l::*}", "7|7");
        f("boolean function via return comparison", "function big(n: number) :: boolean:\n    return {_n} > 1\n", "if big(2) is true:\n    out \"y\"", "y");
        t("whether", "set {_b} to whether 1 is 1\nout {_b}", "true");
        t("regex ok", "if \"abc123\" matches \"[a-z]+[0-9]+\":\n    out \"y\"", "y");
        t("regex invalid reports error", "if \"a\" matches \"[\":\n    out \"y\"", " ERR[[t.sk] Invalid regular expression '[': Unclosed character class]");
        t("timespan text", "out 1 hour + 30 minutes", "1 hour and 30 minutes");

        if (fails > 0) { System.out.println(fails + " of " + checks + " FAILED"); System.exit(1); }
        System.out.println("CoreFixesTest: " + checks + " checks passed");
    }
}

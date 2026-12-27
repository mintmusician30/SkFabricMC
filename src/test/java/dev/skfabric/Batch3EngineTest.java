package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

/** Batch 3 engine checks: lambda-style higher-order forms, recursive size, vector length aliases, timespan unit details, filter section. */
public final class Batch3EngineTest {
    private static final List<String> OUT = new ArrayList<>(), ERR = new ArrayList<>();
    private static int checks;

    private static void test(String name, String body, String expected) {
        Bus.clear(); OUT.clear(); ERR.clear();
        StringBuilder src = new StringBuilder("on b3test:\n");
        for (String line : body.split("\\n")) src.append("    ").append(line).append('\n');
        List<String> errors = Parser.load("b3.sk", src.toString());
        if (errors.isEmpty()) Bus.fire("b3test", c -> {});
        String actual = String.join("|", OUT);
        if (!errors.isEmpty() || !actual.equals(expected) || !ERR.isEmpty())
            throw new AssertionError(name + " load=" + errors + " expected=" + expected + " actual=" + actual + " errors=" + ERR);
        checks++;
        System.out.println("ok   " + name);
    }

    private static void raw(String name, String source, String expected) {
        Bus.clear(); OUT.clear(); ERR.clear();
        List<String> errors = Parser.load("b3raw.sk", source);
        if (errors.isEmpty()) Bus.fire("b3test", c -> {});
        String actual = String.join("|", OUT);
        if (!errors.isEmpty() || !actual.equals(expected) || !ERR.isEmpty())
            throw new AssertionError(name + " load=" + errors + " expected=" + expected + " actual=" + actual + " errors=" + ERR);
        checks++;
        System.out.println("ok   " + name);
    }

    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("b3test", "b3test", null);
        Syntax.effect("b3out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        Syntax.expr("b3vec %number%, %number%, %number%", a -> Expr.fn(c -> new Types.Vector(Types.toNum(a[0].one(c)), Types.toNum(a[1].one(c)), Types.toNum(a[2].one(c)))));
        CoreSyntax.registerFallbacks();

        test("transform with _input in parentheses", "b3out (1, 2, 3) transformed using (_input * 2)", "2, 4 and 6");
        test("transform with brackets", "b3out (1, 2, 3) mapped with [_input + 1]", "2, 3 and 4");
        test("where with _input in parentheses", "b3out (1, 2, 3, 4) where (_input > 2)", "3 and 4");
        test("where with brackets", "b3out (1, 2, 3, 4) where [_input is 1]", "1");
        test("that match with parentheses", "b3out (1, 2, 3, 4) that match (_input < 3)", "1 and 2");
        test("reduce with _input/_result", "b3out (1, 2, 3, 4) reduced with (_input + _result)", "10");
        test("fold with brackets", "b3out (2, 3, 4) folded to [_input * _result]", "24");
        test("recursive size counts nested leaves", "set {_x::a} to 1\nset {_x::b::c} to 2\nset {_x::b::d} to 3\nb3out the recursive size of {_x::*}", "3");
        test("recursive amount of a flat list", "set {_x::*} to 4, 5, 6, 7\nb3out recursive amount of {_x::*}", "4");
        test("vector standard length", "set {_v} to b3vec 3, 4, 0\nb3out the standard length of {_v}", "5");
        test("vector normal length possessive", "set {_v} to b3vec 0, 0, 2\nb3out {_v}'s normal length", "2");
        test("timespan hours is the remainder", "set {_t} to 1 day and 3 hours and 20 minutes\nb3out {_t}'s hours", "3");
        test("timespan days", "set {_t} to 1 day and 3 hours and 20 minutes\nb3out {_t}'s days", "1");
        test("timespan minutes (possessive)", "set {_t} to 1 day and 3 hours and 20 minutes\nb3out {_t}'s minutes", "20");
        test("existing total-minutes expression unchanged", "b3out minutes of 2 hours", "120");
        test("timespan weeks and days split", "set {_t} to 10 days\nb3out {_t}'s weeks, {_t}'s days", "1 and 3");
        test("filter to match (all)", "set {_l::*} to 1, 2, 3, 4\nfilter {_l::*} to match:\n    input > 1\n    input < 4\nb3out {_l::*}", "2 and 3");
        test("filter to match any", "set {_l::*} to 1, 2, 3, 4\nfilter {_l::*} to match any:\n    input is 1\n    input is 4\nb3out {_l::*}", "1 and 4");
        // --- rows that already worked under their real pattern; pinned here so the ledger reconciliation has evidence
        test("loop key", "loop index {_k} in 7, 8:\n    b3out {_k}", "1|2");
        test("loop key and value", "loop {_k}, {_v} in 7, 8:\n    b3out {_v}", "7|8");
        test("for each value", "for each {_v} in 7, 8:\n    b3out {_v}", "7|8");
        test("for index/value", "for index {_k}, value {_v} in 7, 8:\n    b3out {_v}", "7|8");
        test("do while runs once", "do while 1 is 2:\n    b3out \"x\"", "x");
        test("while counts", "set {_i} to 0\nwhile {_i} < 3:\n    add 1 to {_i}\nb3out {_i}", "3");
        test("catch runtime errors continues", "catch runtime errors:\n    throw error \"boom\"\nb3out \"after\"", "after");
        test("whether condition", "b3out whether 2 > 1", "true");
        test("ternary with otherwise", "set {_y} to 3 if 1 is 2, otherwise 9\nb3out {_y}", "9");
        test("assert with error passes", "assert 1 is 1 with error \"x\"", "");
        test("assert to fail passes", "assert 2 is 1 to fail", "");
        test("try runs catch on error", "try:\n    throw error \"boom\"\ncatch:\n    b3out \"caught\"\nb3out \"after\"", "caught|after");
        test("try skips catch without error", "try:\n    b3out \"ok\"\ncatch:\n    b3out \"caught\"\nb3out \"after\"", "ok|after");
        test("try without catch swallows the error", "try:\n    throw error \"boom\"\nb3out \"after\"", "after");
        test("last caught error is set", "try:\n    throw error \"boom\"\ncatch:\n    b3out the last caught error", "b3.sk, line 3: boom");
        test("effect if condition (true)", "b3out \"x\" if 1 is 1", "x");
        test("effect if condition (false)", "b3out \"x\" if 1 is 2", "");
        test("filter to match already existed", "set {_l::*} to 1, 2, 3, 4\nfilter {_l::*} to match:\n    input > 2\nb3out {_l::*}", "3 and 4");
        raw("variables structure sets defaults", "variables:\n    {b3v} = 5\n    {b3l::*} = 1, 2\non b3test:\n    b3out {b3v}, {b3l::*}\n", "5, 1 and 2");
        raw("variables structure keeps an existing value", "on b3test:\n    set {b3k} to 9\nvariables:\n    {b3k} = 1\non b3test:\n    b3out {b3k}\n", "9");
        raw("options structure substitutes", "options:\n    greeting: hi\non b3test:\n    b3out \"{@greeting}\"\n", "hi");
        raw("function structure", "function b3double(n: number) :: number:\n    return {_n} * 2\non b3test:\n    b3out b3double(4)\n", "8");
        raw("switch/case/default", "on b3test:\n    set {_x} to 9\n    switch {_x}:\n        case 1:\n            b3out \"one\"\n        default:\n            b3out \"other\"\n", "other");
        raw("transform effect with _input", "on b3test:\n    set {_l::*} to 1, 2\n    transform {_l::*} using (_input * 3)\n    b3out {_l::*}\n", "3 and 6");
        // structures and sections that must load without errors (execution of timers/commands needs a running server)
        for (String[] t : new String[][]{
                {"every timespan event", "every 5 seconds:\n    b3out \"t\"\n"},
                {"at time event", "at 6:00:\n    b3out \"t\"\n"},
                {"command structure", "command /b3cmd:\n    trigger:\n        b3out \"c\"\n"},
                {"example structure", "example:\n    just documentation\n"},
                {"run later section", "on b3test:\n    run 1 second later:\n        b3out \"later\"\n"},
                {"run later repeating section", "on b3test:\n    run 1 second later repeating every 2 ticks:\n        b3out \"tick\"\n"},
                {"while repeating section", "on b3test:\n    while 1 is 1 repeating every 1 tick:\n        stop\n"},
                {"halt as wait alias", "on b3test:\n    halt for 1 tick\n"}}) {
            Bus.clear(); List<String> errs = Parser.load("b3load.sk", t[1]);
            if (!errs.isEmpty()) throw new AssertionError(t[0] + " failed to load: " + errs);
            checks++; System.out.println("ok   " + t[0] + " loads");
        }
        List<String> bad = Parser.load("b3bad.sk", "on b3test:\n    set {_l::*} to 1, 2\n    filter {_l::*} to match:\n        pout nonsense\n");
        if (bad.isEmpty()) throw new AssertionError("filter with a non-condition child must fail to load");
        checks++; System.out.println("ok   filter with a non-condition child is rejected");
        System.out.println("Batch3EngineTest: " + checks + " checks passed");
    }
}

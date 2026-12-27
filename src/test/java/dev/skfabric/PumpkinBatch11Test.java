package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

/** Batch 11: language sections/structures (367, 369, 370, 373, 047, 541, 556, 360-366) and list/string expressions. */
public final class PumpkinBatch11Test {
    static final List<String> OUT = new ArrayList<>(), ERR = new ArrayList<>();
    static int fails = 0, checks = 0;

    static String run(String script) {
        Bus.clear(); OUT.clear(); ERR.clear();
        List<String> le = Parser.load("t.sk", script);
        if (!le.isEmpty()) return "LOADFAIL " + le;
        Bus.fire("test", c -> {});
        return String.join("|", OUT) + (ERR.isEmpty() ? "" : " ERR" + ERR);
    }
    static String body(String b) {
        StringBuilder sb = new StringBuilder("on test:\n");
        for (String l : b.split("\n")) sb.append("    ").append(l).append('\n');
        return sb.toString();
    }
    static void t(String name, String b, String expect) {
        checks++;
        String got = run(body(b));
        if (got.equals(expect)) System.out.println("ok   " + name);
        else { fails++; System.out.println("FAIL " + name + "\n  expected [" + expect + "]\n  got      [" + got + "]"); }
    }
    static void has(String name, String b, String frag) {
        checks++;
        String got = run(body(b));
        if (got.contains(frag)) System.out.println("ok   " + name);
        else { fails++; System.out.println("FAIL " + name + "\n  expected to contain [" + frag + "]\n  got [" + got + "]"); }
    }

    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("test", "test", null);
        Syntax.effect("out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        CoreSyntax.registerFallbacks();

        // ---- 367 for each ----
        t("for each value", "set {_l::*} to 1, 2, 3\nfor each {_v} in {_l::*}:\n    out {_v}", "1|2|3");
        t("for each value keyword", "set {_l::*} to 4, 5\nfor each value {_v} in {_l::*}:\n    out {_v}", "4|5");
        t("for (no each)", "set {_l::*} to 7, 8\nfor {_v} in {_l::*}:\n    out {_v}", "7|8");
        t("for each key", "set {_l::a} to 1\nset {_l::b} to 2\nfor each key {_k} in {_l::*}:\n    out {_k}", "a|b");
        t("for each index alias", "set {_l::a} to 1\nfor each index {_k} in {_l::*}:\n    out {_k}", "a");
        t("for each key and value (comma)", "set {_l::a} to 10\nset {_l::b} to 20\nfor each {_k}, {_v} in {_l::*}:\n    out \"%{_k}%=%{_v}%\"", "a=10|b=20");
        t("for each key and value (and)", "set {_l::a} to 10\nfor each key {_k} and value {_v} in {_l::*}:\n    out \"%{_k}%=%{_v}%\"", "a=10");
        t("for each break", "set {_l::*} to 1, 2, 3\nfor each {_v} in {_l::*}:\n    if {_v} is 2:\n        stop loop\n    out {_v}", "1");
        t("for each continue", "set {_l::*} to 1, 2, 3\nfor each {_v} in {_l::*}:\n    if {_v} is 2:\n        continue\n    out {_v}", "1|3");
        t("for each empty", "set {_l::*} to 1\ndelete {_l::*}\nfor each {_v} in {_l::*}:\n    out {_v}\nout \"end\"", "end");
        t("loop still works (no var)", "loop 3 times:\n    out loop-value", "1|2|3");
        t("for each nested", "for each {_a} in 1, 2:\n    for each {_b} in 5, 6:\n        out \"%{_a}%%{_b}%\"", "15|16|25|26");

        // ---- 370 do while ----
        t("do while runs once when false", "set {_i} to 10\ndo while {_i} < 5:\n    out {_i}\n    add 1 to {_i}", "10");
        t("do while loops", "set {_i} to 0\ndo while {_i} < 3:\n    add 1 to {_i}\n    out {_i}", "1|2|3");
        t("do while break", "set {_i} to 0\ndo while {_i} < 10:\n    add 1 to {_i}\n    if {_i} is 2:\n        stop loop\n    out {_i}", "1");
        t("plain while unchanged", "set {_i} to 10\nwhile {_i} < 5:\n    out {_i}\nout \"done\"", "done");

        // ---- 369 catch runtime errors ----
        t("catch runtime errors continues", "catch runtime errors:\n    set {_x} to 5\n    assert {_x} is 6 with error \"boom\"\n    out \"unreached\"\nout \"after\"", "after");
        t("last caught error text", "catch run time errors:\n    assert 1 is 2 with error \"boom\"\nout last caught error", "t.sk, line 3: Assertion failed: boom");
        t("no error clears last error", "catch runtime errors:\n    set {_x} to 1\nout last caught error", "<none>");
        t("uncaught error surfaces", "assert 1 is 2 with error \"bad\"\nout \"nope\"", " ERR[[t.sk] t.sk, line 2: Assertion failed: bad]");

        // ---- 541 assert ----
        t("assert passes", "assert 1 is 1\nout \"ok\"", "ok");
        has("assert default message", "assert 1 is 2", "Assertion failed: 1 is 2");
        t("assert to fail passes", "assert 1 is 2 to fail\nout \"ok\"", "ok");
        has("assert to fail fails", "assert 1 is 1 to fail", "was expected to fail");
        has("assert with expected/got", "assert 1 is 2 with error \"mismatch\", expected value 2, and received value 1", "mismatch (expected 2, got 1)");
        t("assert unsafely", "assert unsafely 3 > 2\nout \"ok\"", "ok");
        has("assert with plain 'with' string", "assert 1 is 2 with \"custom\"", "Assertion failed: custom");

        // ---- 373 filter ----
        t("filter all", "set {_l::*} to 1, 5, 8, 12\nfilter {_l::*} to match:\n    input is greater than 3\n    input is less than 10\nout {_l::*}", "5 and 8");
        t("filter any", "set {_l::*} to 1, 5, 20\nfilter {_l::*} to match any:\n    input is less than 2\n    input is greater than 10\nout {_l::*}", "1 and 20");
        t("filter none left", "set {_l::*} to 1, 2\nfilter {_l::*} to match:\n    input is greater than 100\nout size of {_l::*}", "0");

        // ---- 047 halt ----
        t("halt for parses", "halt for 0 ticks\nout \"x\"", "");   // scheduled; no synchronous output
        has("halt rejects bad timespan at load", "halt for banana", "LOADFAIL");

        // ---- 556 debug ----
        List<String> dbg = new ArrayList<>(); PumpkinBatch10.debugSink = dbg::add;
        t("debug-effect runs effect", "debug-effect out \"hi\"", "hi");
        t("debug-effect logs", "debug-effect out \"hi\"", "hi");
        checks++; if (dbg.stream().anyMatch(x -> x.startsWith("[debug-effect] ran: out"))) System.out.println("ok   debug-effect sink"); else { fails++; System.out.println("FAIL debug-effect sink " + dbg); }
        dbg.clear();
        t("debug-condition logs", "debug-condition 1 is 1\nout \"after\"", "after");
        checks++; if (dbg.contains("[debug-condition] 1 is 1 = true")) System.out.println("ok   debug-condition sink"); else { fails++; System.out.println("FAIL debug-condition sink " + dbg); }
        PumpkinBatch10.debugSink = System.out::println;

        // ---- 536/549/548/555 ----
        t("new runnable runs", "set {_r} to a new runnable\nrun runnable {_r}\nrun runnable {_r}\nout \"ok\"", "ok");
        has("run runnable rejects non-runnable", "run runnable 5", "Expected a runnable");
        t("test string literal", "out test string literal \"abc\"", "abc");
        t("running junit false", "if running junit:\n    out \"junit\"\nelse:\n    out \"no\"", "no");

        // ---- 243 positions ----
        t("first position", "set {_l::*} to 5, 6, 7, 6\nout first position of 6 in {_l::*}", "2");
        t("last position", "set {_l::*} to 5, 6, 7, 6\nout last position of value 6 in {_l::*}", "4");
        t("all positions", "set {_l::*} to 5, 6, 7, 6\nout all positions of 6 in {_l::*}", "2 and 4");
        t("position missing", "set {_l::*} to 1, 2\nout first position of 9 in {_l::*}", "<none>");
        t("first index keyed", "set {_l::a} to 1\nset {_l::b} to 2\nout first index of 2 in {_l::*}", "b");
        t("all indices keyed", "set {_l::a} to 1\nset {_l::b} to 1\nout all indices of 1 in {_l::*}", "a and b");
        t("text position still works", "out first position of \"l\" in \"hello\"", "3");
        t("text last position", "out last position of \"l\" in \"hello\"", "4");
        t("text all positions", "out all positions of \"l\" in \"hello\"", "3 and 4");
        t("last index", "set {_l::a} to 1\nset {_l::b} to 1\nout last index of 1 in {_l::*}", "b");

        // ---- 278 cases ----
        t("upper case", "out \"abC\" in upper case", "ABC");
        t("lower case prefix", "out lower case \"AbC\"", "abc");
        t("title lenient keeps caps", "out \"hello wORLD\" in lenient title case", "Hello WORLD");
        t("title strict lowercases", "out strict title case \"hello wORLD\"", "Hello World");
        t("proper case default", "out proper case \"foo-bar baz\"", "Foo-Bar Baz");

        // ---- 340 indices ----
        t("indices of", "set {_l::x} to 1\nset {_l::y} to 2\nout indices of {_l::*}", "x and y");
        t("all of the indexes of", "set {_l::x} to 1\nout all of the indexes of {_l::*}", "x");
        t("sorted indices desc", "set {_l::x} to 1\nset {_l::y} to 9\nset {_l::z} to 5\nout sorted indices of {_l::*} in descending order", "y, z and x");
        t("sorted indices asc", "set {_l::x} to 5\nset {_l::y} to 9\nset {_l::z} to 1\nout sorted indices of {_l::*} in ascending order", "z, x and y");

        // ---- structures 360/361/362/363/366 ----
        checks++;
        List<String> le = Parser.load("s.sk", "using experiment foo\nauto reload\nexample:\n    ignored\nlocal function add2(n: number) :: number:\n    return {_n} + 2\non uncancelled test:\n    out add2(1)\n");
        Bus.clear();
        le = Parser.load("s.sk", "using experiment foo\nauto reload this script\nexample:\n    ignored\nlocal function add2(n: number) :: number:\n    return {_n} + 2\non uncancelled test:\n    out add2(1)\n");
        OUT.clear(); Bus.fire("test", c -> {});
        if (le.isEmpty() && OUT.equals(List.of("3")) && PumpkinBatch11.EXPERIMENTS.getOrDefault("s.sk", Set.of()).contains("foo") && PumpkinBatch11.AUTO_RELOAD.contains("s.sk"))
            System.out.println("ok   structures: using/auto reload/example/local function/uncancelled");
        else { fails++; System.out.println("FAIL structures load=" + le + " out=" + OUT); }
        checks++;
        Bus.clear(); OUT.clear();
        le = Parser.load("p.sk", "on cancelled test:\n    out \"saw cancelled\"\non test with priority highest:\n    out \"prio\"\n");
        Bus.fire("test", c -> {});
        if (le.isEmpty() && OUT.equals(List.of("prio"))) System.out.println("ok   cancelled filter skips uncancelled; priority suffix parses");
        else { fails++; System.out.println("FAIL cancelled/priority load=" + le + " out=" + OUT); }

        if (fails > 0) { System.out.println(fails + " of " + checks + " FAILED"); System.exit(1); }
        System.out.println("PumpkinBatch11Test: " + checks + " checks passed");
    }
}

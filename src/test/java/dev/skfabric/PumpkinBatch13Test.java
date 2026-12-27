package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

public final class PumpkinBatch13Test {
    static final List<String> OUT = new ArrayList<>(), ERR = new ArrayList<>();
    static int fails = 0, checks = 0;
    static String run(String script) {
        Bus.clear(); OUT.clear(); ERR.clear();
        List<String> le = Parser.load("t.sk", script);
        if (!le.isEmpty()) return "LOADFAIL " + le;
        Bus.fire("test", c -> {});
        return String.join("|", OUT) + (ERR.isEmpty() ? "" : " ERR" + ERR);
    }
    static void t(String n, String b, String e) {
        checks++;
        StringBuilder sb = new StringBuilder("on test:\n"); for (String l : b.split("\n")) sb.append("    ").append(l).append('\n');
        String g = run(sb.toString());
        if (g.equals(e)) System.out.println("ok   " + n); else { fails++; System.out.println("FAIL " + n + "\n  expected [" + e + "]\n  got      [" + g + "]"); }
    }
    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("test", "test", null);
        Syntax.effect("out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        CoreSyntax.registerFallbacks();

        t("where [..]", "set {_l::*} to 1, 5, 9\nout {_l::*} where [input > 3]", "5 and 9");
        t("where (..)", "set {_l::*} to 1, 5, 9\nout {_l::*} where (input < 6)", "1 and 5");
        t("that match [..]", "set {_l::*} to 1, 5, 9\nout {_l::*} that match [input is 5]", "5");
        t("that match (..)", "set {_l::*} to 1, 5, 9\nout {_l::*} that match (input > 1)", "5 and 9");
        t("transformed using [..]", "set {_l::*} to 1, 2, 3\nout {_l::*} transformed using [input * 10]", "10, 20 and 30");
        t("mapped with (..)", "set {_l::*} to 1, 2\nout {_l::*} mapped with (input + 1)", "2 and 3");
        t("reduced with sum", "set {_l::*} to 1, 2, 3, 4\nout {_l::*} reduced with [result + input]", "10");
        t("folded to (..) product", "set {_l::*} to 2, 3, 4\nout {_l::*} folded to (result * input)", "24");
        t("reduce single element", "set {_l::*} to 7\nout {_l::*} reduced by [result + input]", "7");
        t("reduce empty", "set {_l::*} to 1\ndelete {_l::*}\nout {_l::*} reduced by [result + input]", "<none>");
        t("input restored after map", "set {_l::*} to 1, 2\nset {_x::*} to {_l::*} transformed using [input + 1]\nout size of {_x::*}", "2");
        t("transform effect", "set {_l::*} to 1, 2, 3\ntransform {_l::*} using input * 2\nout {_l::*}", "2, 4 and 6");
        t("map effect bracketed", "set {_l::*} to 1, 2\nmap {_l::*} with [input + 100]\nout {_l::*}", "101 and 102");
        t("transform non-variable rejected", "transform 5 using input", "LOADFAIL [t.sk, line 2: Can only transform a variable or property]");
        t("ternary otherwise", "set {_x} to 3\nout \"big\" if {_x} > 2, otherwise \"small\"", "big");
        t("ternary otherwise (false)", "set {_x} to 1\nout \"big\" if {_x} > 2 otherwise \"small\"", "small");
        t("random number out of", "set {_l::*} to \"a\", 5, true\nout a random number out of {_l::*}", "5");
        t("random string none", "set {_l::*} to 1, 2\nout random text of {_l::*}", "<none>");
        t("numbers in list", "set {_l::*} to \"a\", 5, 6\nout numbers in {_l::*}", "5 and 6");
        t("strings within list", "set {_l::*} to \"a\", 5, \"b\"\nout strings within {_l::*}", "a and b");
        t("booleans in", "set {_l::*} to true, 1, false\nout size of booleans in {_l::*}", "2");

        Bus.clear();
        Parser.load("u.sk", "using experiment alpha\non test:\n    stop\n");
        Bus.clear(); Parser.load("u.sk", "using experiment alpha\n"); // sets EXPERIMENTS
        OUT.clear(); ERR.clear();
        Bus.clear();
        Parser.load("chk.sk", "using experiment alpha\non test:\n    if \"chk.sk\" is using \"alpha\":\n        out \"using\"\n    if \"chk.sk\" isn't using \"beta\":\n        out \"not-beta\"\n    if \"chk.sk\" is using \"alpha\", \"beta\":\n        out \"both\"\n    else:\n        out \"missing\"\n");
        Bus.fire("test", c -> {});
        checks++;
        if (OUT.equals(List.of("using", "not-beta", "missing"))) System.out.println("ok   script using conditions"); else { fails++; System.out.println("FAIL script using " + OUT + ERR); }
        if (fails > 0) { System.out.println(fails + " of " + checks + " FAILED"); System.exit(1); }
        System.out.println("PumpkinBatch13Test: " + checks + " checks passed");
    }
}

package dev.skfabric;

import dev.skfabric.engine.*;

import java.util.*;

/** Plain-main language-feature tests (arithmetic, conditions, loops, list ops, interpolation). No Minecraft needed. */
public class EngineLanguageTest {
    static final List<String> OUT = new ArrayList<>(), ERR = new ArrayList<>();
    static int fails = 0;

    static void t(String name, String body, String expect) {
        Bus.clear(); OUT.clear(); ERR.clear();
        StringBuilder sb = new StringBuilder("on test:\n");
        for (String l : body.split("\n")) sb.append("    ").append(l).append('\n');
        List<String> le = Parser.load("t.sk", sb.toString());
        String got;
        if (!le.isEmpty()) got = "LOADFAIL " + le;
        else { Bus.fire("test", c -> {}); got = String.join("|", OUT) + (ERR.isEmpty() ? "" : " ERR" + ERR); }
        if (got.equals(expect)) System.out.println("ok   " + name);
        else { fails++; System.out.println("FAIL " + name + "\n  expected [" + expect + "]\n  got      [" + got + "]"); }
    }

    /** The body must be rejected at load time with a message containing 'frag'. */
    static void rejects(String name, String body, String frag) {
        Bus.clear();
        StringBuilder sb = new StringBuilder("on test:\n");
        for (String l : body.split("\n")) sb.append("    ").append(l).append('\n');
        List<String> le = Parser.load("t.sk", sb.toString());
        boolean ok = !le.isEmpty() && le.toString().contains(frag);
        if (ok) System.out.println("ok   " + name); else { fails++; System.out.println("FAIL " + name + " got " + le); }
    }

    /** The body loads, but running it must report an error containing 'frag'. */
    static void runErr(String name, String body, String frag) {
        Bus.clear(); ERR.clear();
        StringBuilder sb = new StringBuilder("on test:\n");
        for (String l : body.split("\n")) sb.append("    ").append(l).append('\n');
        List<String> le = Parser.load("t.sk", sb.toString());
        if (le.isEmpty()) Bus.fire("test", c -> {});
        boolean ok = le.isEmpty() ? ERR.toString().contains(frag) : le.toString().contains(frag);
        if (ok) System.out.println("ok   " + name); else { fails++; System.out.println("FAIL " + name + " load=" + le + " err=" + ERR); }
    }

    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("test", "test", null);
        Syntax.effect("out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        CoreSyntax.registerFallbacks();

        // ---- arithmetic ----
        t("precedence * over +", "out 2 + 3 * 4", "14");
        t("parentheses", "out (2 + 3) * 4", "20");
        t("power", "out 2 ^ 3", "8");
        t("power right-assoc", "out 2 ^ 3 ^ 2", "512");
        t("power binds tighter than *", "out 2 * 3 ^ 2", "18");
        t("modulo", "out 10 mod 3", "1");
        t("modulo of negative is non-negative", "out -1 mod 3", "2");
        t("floor division", "out 7 // 2", "3");
        t("division", "out 7 / 2", "3.5");
        t("left-assoc subtraction", "out 10 - 2 - 3", "5");
        t("left-assoc division", "out 8 / 2 / 2", "2");
        t("mixed + - *", "out 100 - 2 * 3 + 4", "98");
        t("* and mod same tier, left-assoc", "out 7 * 3 mod 4", "1");
        t("unary minus", "out -5 + 2", "-3");
        t("division by zero doesn't throw", "set {_x} to 1 / 0\nout \"ok\"", "ok");
        t("sqrt/min helpers", "out sqrt of 16", "4");
        t("average collection", "set {_nums::*} to 2, 4, 6\nout average of {_nums::*}", "4");
        t("median even collection", "set {_nums::*} to 1, 9, 3, 7\nout median of {_nums::*}", "5");
        t("clamp numeric value", "out clamp 15 between 1 and 10", "10");
        t("character extraction", "out character at 2 of \"hello\"", "e");
        t("append and prepend text", "set {_s} to \"world\"\nappend \"!\" to {_s}\nprepend \"hello \" to {_s}\nout {_s}", "hello world!");
        t("unicode character list", "set {_chars::*} to characters of \"a😀b\"\nout size of {_chars::*}", "3");
        t("empty string condition", "if \"\" is empty:\n    out \"empty\"", "empty");
        t("trigonometric helper", "out round sine of 0", "0");
        t("power helper", "out power of 2 to 5", "32");
        t("positive modulo helper", "out modulo of -1 by 3", "2");
        t("count occurrences helper", "out count occurrences of \"ana\" in \"banana\"", "2");
        t("regex match helper", "if regex match \"b.n\" in \"banana\":\n    out \"yes\"", "yes");
        t("regex replace helper", "out regex replace \"[0-9]+\" in \"a12b3\" with \"#\"", "a#b#");
        t("left padding helper", "out left padded \"7\" to length 3 with \"0\"", "007");
        t("right padding helper", "out right padded \"x\" to length 4 with \"ab\"", "xaba");
        t("title case helper", "out title case of \"hELLO wORLD\"", "Hello World");
        t("string reverse helper", "out string reversed \"desserts\"", "stressed");
        t("percentage helper", "out percentage 15 of 200", "30");

        // ---- conditions ----
        t("else if chain", "set {_x} to 2\nif {_x} is 1:\n    out \"a\"\nelse if {_x} is 2:\n    out \"b\"\nelse:\n    out \"c\"", "b");
        t("parenthesised or + and", "set {_a} to 1\nif ({_a} is 2 or {_a} is 1) and {_a} < 5:\n    out \"p\"", "p");
        t("parenthesised false case", "set {_a} to 9\nif ({_a} is 2 or {_a} is 1) and {_a} < 5:\n    out \"p\"\nelse:\n    out \"n\"", "n");
        t("or binds looser than and (a or b and c)", "set {_a} to 1\nif {_a} is 1 or {_a} is 2 and {_a} is 3:\n    out \"y\"\nelse:\n    out \"n\"", "y");
        t("or binds looser than and (a and b or c)", "set {_a} to 1\nif {_a} is 2 and {_a} is 3 or {_a} is 1:\n    out \"y\"\nelse:\n    out \"n\"", "y");
        t("not (a or b)", "set {_a} to 5\nif not ({_a} is 1 or {_a} is 2):\n    out \"neither\"", "neither");
        t("if any: true", "set {_a} to 1\nif any:\n    {_a} is 2\n    {_a} is 1\nthen:\n    out \"any\"", "any");
        t("if any: false -> else", "set {_a} to 9\nif any:\n    {_a} is 2\n    {_a} is 1\nthen:\n    out \"any\"\nelse:\n    out \"none\"", "none");
        t("if all: true", "set {_a} to 1\nif all:\n    {_a} is 1\n    {_a} < 5\nthen:\n    out \"all\"", "all");
        t("if all: one fails -> else", "set {_a} to 1\nif all:\n    {_a} is 1\n    {_a} > 5\nthen:\n    out \"all\"\nelse:\n    out \"not all\"", "not all");
        rejects("if any: without then", "if any:\n    1 is 1\nout \"x\"", "then:");
        rejects("if any: unknown condition reports its own line", "if any:\n    1 is 1\n    frobnicate the widget\nthen:\n    out \"x\"", "line 4");

        // ---- loops ----
        t("loop-value nested", "loop 2 times:\n    loop 2 times:\n        out loop-value", "1|2|1|2");
        t("loop keyed index (text keys)", "set {_l::x} to 1\nset {_l::y} to 2\nloop {_l::*}:\n    out loop-index", "x|y");
        t("loop numeric index is a number", "set {_l::*} to \"a\", \"b\"\nloop {_l::*}:\n    if loop-index is 2:\n        out loop-value", "b");
        t("loop integers", "loop integers from 1 to 3:\n    out loop-value", "1|2|3");
        t("loop integers empty when reversed", "loop integers from 3 to 1:\n    out loop-value\nout \"end\"", "end");
        t("indexes of", "set {_l::a} to 5\nset {_l::b} to 6\nloop indexes of {_l::*}:\n    out loop-value", "a|b");
        t("exit section in loop", "loop 5 times:\n    if loop-index is 3:\n        stop loop\n    out loop-index", "1|2");

        // ---- lists / variables ----
        t("remove all keeps other keys", "set {_l::a} to 1\nset {_l::b} to 2\nset {_l::c} to 1\nremove all 1 from {_l::*}\nout size of {_l::*}\nout {_l::b}", "1|2");
        t("remove (single) removes first only", "set {_l::*} to 1, 2, 2, 3\nremove 2 from {_l::*}\nout size of {_l::*}", "3");
        t("remove all on repeated values", "set {_l::*} to 1, 2, 2, 3\nremove all 2 from {_l::*}\nout size of {_l::*}", "2");
        t("sorted expression", "set {_l::*} to 3, 1, 2\nloop sorted {_l::*}:\n    out loop-value", "1|2|3");
        t("where filter (brackets)", "set {_l::*} to 1, 5, 9\nloop {_l::*} where [input > 3]:\n    out loop-value", "5|9");
        t("where filter (no brackets) + restores input", "set {_l::*} to 1, 5, 9\nset {_f::*} to {_l::*} where input is 5\nout size of {_f::*}", "1");
        t("increase", "set {_n} to 1\nincrease {_n} by 2\nout {_n}", "3");
        t("decrease", "set {_n} to 5\ndecrease {_n} by 2\nout {_n}", "3");
        t("multiply", "set {_n} to 5\nmultiply {_n} by 3\nout {_n}", "15");
        t("divide", "set {_n} to 9\ndivide {_n} by 3\nout {_n}", "3");
        t("increase unset var counts as 0", "increase {_nope} by 4\nout {_nope}", "4");
        t("increase a list var applies to each", "set {_l::*} to 1, 2\nincrease {_l::*} by 10\nout {_l::*}", "11 and 12");
        runErr("increase a non-variable is a clear runtime error", "increase 5 by 1", "Can only increase a variable");
        t("delete var", "set {_a} to 1\ndelete {_a}\nif {_a} is not set:\n    out \"gone\"", "gone");

        // ---- strings / conversion ----
        t("parsed as number", "out (\"5\" parsed as number) + 1", "6");
        t("parsed as number failing -> unset", "set {_x} to \"abc\" parsed as number\nif {_x} is not set:\n    out \"unset\"", "unset");
        t("parsed as boolean", "if (\"yes\" parsed as boolean) is true:\n    out \"t\"", "t");
        t("nested interpolation in var name", "set {_l::a} to 7\nset {_k} to \"a\"\nout \"%{_l::%{_k}%}%\"", "7");
        t("interpolated arithmetic", "set {_x} to 4\nout \"v=%{_x} * 2%\"", "v=8");
        t("escaped quotes", "out \"say \"\"hi\"\"\"", "say \"hi\"");
        t("percent literal", "out \"100%%\"", "100%");
        t("list in string", "set {_l::*} to 1, 2\nout \"%{_l::*}%\"", "1 and 2");

        // ---- ternary / bare boolean conditions ----
        t("ternary true", "set {_x} to 5\nout (\"big\" if {_x} > 3 else \"small\")", "big");
        t("ternary false", "set {_x} to 1\nout (\"big\" if {_x} > 3 else \"small\")", "small");
        t("ternary arithmetic arms", "set {_x} to 2\nset {_y} to 10 + 1 if {_x} is 2 else 0\nout {_y}", "11");
        t("ternary nested in string", "set {_x} to 0\nout \"r=%1 if {_x} is 1 else 2%\"", "r=2");
        t("bare boolean var true", "set {_b} to true\nif {_b}:\n    out \"yes\"", "yes");
        t("bare boolean var false", "set {_b} to false\nif {_b}:\n    out \"yes\"\nelse:\n    out \"no\"", "no");
        t("bare boolean parsed", "if \"yes\" parsed as boolean:\n    out \"t\"", "t");
        t("bare boolean negated", "set {_b} to false\nif not {_b}:\n    out \"n\"", "n");
        t("bare boolean with and", "set {_a} to true\nset {_b} to true\nif {_a} and {_b}:\n    out \"both\"", "both");
        rejects("garbage condition still rejected", "if frobnicate the widget:\n    out \"x\"", "Can't understand");

        // ---- Pumpkin syntax regression coverage ----
        t("factorial", "out factorial of 6", "720");
        t("gcd", "out greatest common divisor of 54 and 24", "6");
        t("lcm", "out least common multiple of 6 and 8", "24");
        t("degrees and radians", "out round degrees of 3.141592653589793", "180");
        t("hypotenuse", "out hypotenuse of 3 and 4", "5");
        t("linear interpolation", "out lerp from 10 to 20 by 0.25", "12.5");
        t("substring before", "out substring before \"-\" in \"alpha-beta\"", "alpha");
        t("substring after", "out substring after \"-\" in \"alpha-beta\"", "beta");
        t("word extraction", "out word 2 of \"one two three\"", "two");
        t("integer condition", "if 4 is an integer:\n    out \"yes\"", "yes");
        t("divisibility condition", "if 12 is divisible by 3:\n    out \"yes\"", "yes");
        t("alphanumeric condition", "if \"abc123\" is alphanumeric:\n    out \"yes\"", "yes");
        t("toggle false to true", "set {_flag} to false\ntoggle {_flag}\nif {_flag}:\n    out \"true\"", "true");
        t("swap variables", "set {_a} to \"left\"\nset {_b} to \"right\"\nswap {_a} with {_b}\nout {_a}\nout {_b}", "right|left");
        runErr("factorial rejects fractional input at runtime", "out factorial of 2.5", "Factorial requires an integer");

        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}

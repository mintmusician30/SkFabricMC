package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

/** Native Skript syntax added in SkriptNativeSyntax, checked through real script parsing. */
public class SkriptNativeTest {
    static final List<String> OUT = new ArrayList<>(), ERR = new ArrayList<>();
    static int pass, fails;
    static String prelude = "";

    static String run(String body) {
        Bus.clear(); OUT.clear(); ERR.clear();
        StringBuilder sb = new StringBuilder(prelude + "on test:\n");
        for (String l : body.split("\n")) sb.append("    ").append(l).append('\n');
        List<String> le = Parser.load("n.sk", sb.toString());
        if (!le.isEmpty()) return "LOADFAIL " + le;
        Bus.fire("test", c -> {});
        return String.join("|", OUT) + (ERR.isEmpty() ? "" : " ERR" + ERR);
    }
    static void eq(String body, String expect) {
        String got = run(body);
        if (expect.startsWith("~") ? got.contains(expect.substring(1)) : got.equals(expect)) pass++; else { fails++; System.out.println("FAIL [" + body.replace("\n", " / ") + "] expected '" + expect + "' got '" + got + "'"); }
    }
    static void between(String body, double lo, double hi) {
        String got = run(body);
        try { double v = Double.parseDouble(got); if (v >= lo && v <= hi) { pass++; return; } } catch (NumberFormatException ignored) {}
        fails++; System.out.println("FAIL [" + body + "] expected number in [" + lo + "," + hi + "] got '" + got + "'");
    }

    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("test", "test", null);
        Syntax.effect("out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        CoreSyntax.registerFallbacks();

        for (int i = 0; i < 30; i++) {
            between("out a random number between 1 and 5", 1, 5);
            between("out a random integer between 1 and 3", 1, 3);
            between("out a random integer from 2 to 4", 2, 4);
        }
        eq("out type of 5", "number"); eq("out class of \"x\"", "text"); eq("out type of true", "boolean");
        eq("out 1.5 rounded down", "1"); eq("out rounded up 1.2", "2"); eq("out 1.4 rounded", "1"); eq("out rounded down 2.9", "2");
        eq("out trimmed \"  hi  \"", "hi"); eq("out \"  hi \" trimmed", "hi");
        eq("out subtext of \"Hello\" from characters 2 to 4", "ell");
        eq("out substring of \"Hello\" from 1 to 99", "Hello");
        eq("out the 2nd element of (1, 2, 3)", "2"); eq("out the 3rd element of (1, 2, 3)", "3"); eq("out the 9th element of (1, 2, 3)", "<none>");
        eq("out size of (2 random elements out of (1, 2, 3, 4))", "2");
        eq("out unique (1, 1, 2, 2)", "1 and 2");
        eq("out sin of 30", "0.5"); eq("out cos of 0", "1"); eq("out asin of 1", "90"); eq("out ln of e", "1"); eq("out log of 1000", "3");
        eq("out log base 2 of 8", "3");
        eq("out 1 hour in seconds", "3600"); eq("out minutes of 2 hours", "120"); eq("out 2 days in hours", "48");
        eq("set {_l::*} to 3, 1, 2\nsort {_l::*} in descending order\nout {_l::*}", "3, 2 and 1");
        eq("set {_l::*} to 3, 1, 2\nsort {_l::*} in ascending order\nout {_l::*}", "1, 2 and 3");
        eq("set {_l::*} to 1, 2, 3\nreverse {_l::*}\nout {_l::*}", "3, 2 and 1");
        eq("set {_l::*} to 1, 2, 3, 4\nshuffle {_l::*}\nout size of {_l::*}", "4");
        eq("set {_x} to 1\nset {_y} to 2\nswap {_x} and {_y}\nout {_x}", "2");
        eq("if 5 is within 1 and 10:\n    out \"y\"", "y"); eq("if 11 is within 1 and 10:\n    out \"y\"\nelse:\n    out \"n\"", "n");
        eq("if 1, 2 are numbers:\n    out \"y\"", "y"); eq("if 1, \"a\" are numbers:\n    out \"y\"\nelse:\n    out \"n\"", "n");
        eq("if 1, 2 are integers:\n    out \"y\"", "y"); eq("if \"a\", \"b\" are texts:\n    out \"y\"", "y");
        eq("if \"a\" equals \"a\":\n    out \"y\"", "y"); eq("if 1 equals 2:\n    out \"y\"\nelse:\n    out \"n\"", "n");
        eq("out unicode of \"a\"", "97"); eq("out character from code 98", "b");
        eq("out number of characters in \"abc\"", "3");
        eq("out e", "2.72");

        // functions by name, throw
        prelude = "function twice(n: number) :: number:\n    return {_n} * 2\n";
        eq("run function \"twice\" with arguments 4", "");
        eq("out the result of running function \"twice\" with argument 21", "42");
        eq("run function \"nope_fn\"", "~Unknown function 'nope_fn'");
        eq("throw \"boom\"", "~boom");
        eq("throw a runtime error \"bam\"\nout \"unreached\"", "~bam");
        prelude = "";

        System.out.println("SkriptNativeTest: " + pass + " passed, " + fails + " failed");
        if (fails > 0) System.exit(1);
    }
}

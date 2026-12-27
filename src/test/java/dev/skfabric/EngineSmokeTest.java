package dev.skfabric;

import dev.skfabric.engine.*;

import java.util.*;

/** Plain-main smoke test: run with the engine classes on the classpath, no Minecraft needed. */
public class EngineSmokeTest {
    static final List<String> OUT = new ArrayList<>();
    static int fails = 0;

    static void check(String what, Object expected) {
        String exp = String.valueOf(expected);
        String got = OUT.isEmpty() ? "<nothing>" : OUT.remove(0);
        if (!got.equals(exp)) { fails++; System.out.println("FAIL " + what + ": expected [" + exp + "] got [" + got + "]"); }
        else System.out.println("ok   " + what);
    }

    static void eq(String what, String expected, String got) {
        if (!expected.equals(got)) { fails++; System.out.println("FAIL " + what + ":\n  expected " + expected + "\n  got      " + got); }
        else System.out.println("ok   " + what);
    }

    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> { System.out.println("ERR  " + m); if (e != null && !(e instanceof SkriptException)) e.printStackTrace(System.out); };
        CoreSyntax.registerBasics();
        Syntax.event("test", "test", null);
        Syntax.event("test2", "test2", null);
        Syntax.event("sub", "sub[ with %number%]", a -> a[0] == null ? null : c -> Types.toNum(c.get("n")) == Types.toNum(a[0].one(c)));
        Syntax.effect("out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        CoreSyntax.registerFallbacks();

        String script = String.join("\n",
                "options:",
                "    greeting: Hello",
                "",
                "function double(x: number) :: number:",
                "    return {_x} * 2",
                "",
                "function fact(n: number) :: number:",
                "    if {_n} <= 1:",
                "        return 1",
                "    return {_n} * fact({_n} - 1)",
                "",
                "on test:",
                "    set {a} to 5",
                "    add 3 to {a}",
                "    out \"{@greeting} world, a=%{a}%\"",
                "    set {list::*} to 1, 2 and 3",
                "    add 4 to {list::*}",
                "    out \"size=%size of {list::*}%\"",
                "    remove 2 from {list::*}",
                "    out {list::*}",
                "    set {sum} to 0",
                "    loop {list::*}:",
                "        add loop-value to {sum}",
                "    out \"sum=%{sum}%\"",
                "    if {sum} is 8:",
                "        out \"sum is 8\"",
                "    else:",
                "        out \"wrong\"",
                "    if {sum} is not 8 or {a} is 8:",
                "        out \"or-works\"",
                "    out double(21)",
                "    out fact(5)",
                "    set {_s} to \"go to town\"",
                "    out \"go to town and back\"",
                "    loop 3 times:",
                "        if loop-index is 2:",
                "            exit 1 section",
                "        out loop-index",
                "    set {_i} to 0",
                "    while {_i} < 3:",
                "        add 1 to {_i}",
                "        if {_i} is 2:",
                "            exit 2 sections",
                "    out \"i=%{_i}%\"",
                "    set {k::%{a}%} to \"keyed\"",
                "    out {k::8}",
                "    if \"Hello There\" contains \"there\":",
                "        out \"contains\"",
                "    if {a} is between 1 and 10:",
                "        out \"between\"",
                "    out 1 minute and 30 seconds",
                "    out random integer between 5 and 5",
                "    out first element of {list::*}",
                "    wait 2 seconds",
                "    out \"after wait\"",
                "    wait 1 tick",
                "    out \"after second wait\"",
                "",
                "on sub with 7:",
                "    out \"sub7\"",
                "",
                "command /pay <number> [<text>]:",
                "    permission: a.b",
                "    aliases: /p, /give",
                "    trigger:",
                "        out \"pay %arg-1% %arg-2%\"",
                "",
                "on bogus event:",
                "    out 1",
                "",
                "on test:",
                "    this is not an effect"
        );
        List<String> errs = Parser.load("t.sk", script);
        System.out.println("load errors: " + errs);
        if (errs.size() != 2) { fails++; System.out.println("FAIL expected exactly 2 load errors"); }

        Bus.fire("test", c -> {});
        String expected = "[Hello world, a=8, size=4, 1, 3 and 4, sum=8, sum is 8, or-works, 42, 120, go to town and back, "
                + "1, 2, 3, i=2, keyed, contains, between, 1 minute and 30 seconds, 5, 1]";
        eq("main trigger output", expected, OUT.toString());
        OUT.clear();

        Bus.fire("sub", c -> c.set("n", 7.0));
        check("event filter pass", "sub7");
        Bus.fire("sub", c -> c.set("n", 8.0));
        check("event filter reject", "<nothing>");

        Bus.SkCommand cmd = Bus.command("give");
        eq("alias lookup", "true", String.valueOf(cmd != null));
        List<Object> pa = Bus.parseArgs(cmd, "50 thanks a lot");
        eq("args parse", "true", String.valueOf(pa != null && pa.size() == 2));
        Bus.execute(cmd, pa, "50 thanks a lot", c -> {});
        check("command body", "pay 50 thanks a lot");
        eq("bad args rejected", "true", String.valueOf(Bus.parseArgs(cmd, "abc") == null));

        OUT.clear();
        for (int i = 0; i < 39; i++) Bus.tick();
        eq("nothing before 2s (40 ticks) elapsed", "[]", OUT.toString());
        Bus.tick();
        eq("first wait resumes at tick 40", "[after wait]", OUT.toString());
        OUT.clear();
        Bus.tick();
        eq("second wait resumes one tick later", "[after second wait]", OUT.toString());

        // ---- extras: continue / stop loop / temp vars / sort / replace / string exprs / "every second"
        String s2 = String.join("\n",
                "on test2:",
                "    loop 6 times:",
                "        if loop-index is 2:",
                "            continue",
                "        if loop-index is 5:",
                "            stop loop",
                "        out loop-index",
                "    set {-tmp} to 9",
                "    out {-tmp}",
                "    set {n::*} to 3, 1 and 2",
                "    sort {n::*}",
                "    out {n::*}",
                "    set {t} to \"a-b-c\"",
                "    replace \"-\" with \"+\" in {t}",
                "    out {t}",
                "    out first 3 characters of \"abcdef\"",
                "    out last 2 characters of \"abcdef\"",
                "    out capitalized \"hello\"",
                "    out \"ab\" repeated 3 times",
                "    out 3.14159 rounded to 2 decimals",
                "    out index of \"c\" in \"abc\"",
                "    out difference between 3 and 10",
                "",
                "every second:",
                "    out \"tick-second\"");
        eq("extras load cleanly", "[]", Parser.load("t2.sk", s2).toString());
        OUT.clear();
        Bus.fire("test2", c -> {});
        eq("extras output", "[1, 3, 4, 9, 1, 2 and 3, a+b+c, abc, ef, Hello, ababab, 3.14, 3, 7]", OUT.toString());
        OUT.clear();
        for (int i = 0; i < 40; i++) Bus.tick();
        eq("every second fires twice in 40 ticks", "[tick-second, tick-second]", OUT.toString());
        java.nio.file.Path tmp;
        try {
            tmp = java.nio.file.Files.createTempFile("vars", ".tsv");
            Vars.GLOBAL.set("keep", 5.0); Vars.GLOBAL.set("-drop", 6.0);
            Vars.save(tmp);
            String saved = java.nio.file.Files.readString(tmp);
            eq("temp vars not persisted", "true", String.valueOf(saved.contains("keep") && !saved.contains("drop")));
        } catch (java.io.IOException e) { fails++; System.out.println("FAIL io " + e); }
        OUT.clear();

        // reload must kill pending waits from the old generation
        Bus.fire("test", c -> {});
        OUT.clear();
        Bus.clear();
        for (int i = 0; i < 100; i++) Bus.tick();
        eq("reload drops pending waits", "[]", OUT.toString());
        System.out.println(fails == 0 ? "ALL PASSED" : (fails + " FAILED"));
        System.exit(fails == 0 ? 0 : 1);
    }
}

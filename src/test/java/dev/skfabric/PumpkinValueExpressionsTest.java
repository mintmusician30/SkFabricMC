package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

/** Behavioural tests for the first 50 exact Pumpkin expression pattern ports. */
public final class PumpkinValueExpressionsTest {
    private static int checks;
    private static void ok(String name, boolean condition) {
        checks++;
        if (!condition) throw new AssertionError("FAIL " + name);
        System.out.println("ok   " + name);
    }
    private static Object eval(String input, Expr... args) {
        Syntax.Hit<Syntax.Fac> hit = Syntax.matchExpr(input, false);
        if (hit == null) hit = Syntax.matchExpr(input, true);
        if (hit == null) throw new AssertionError("No expression matched: " + input);
        Ctx context = new Ctx(); context.script = "pumpkin-test.sk";
        return hit.fn().make(args).one(context);
    }
    private static List<Object> evalAll(String input, Expr... args) {
        Syntax.Hit<Syntax.Fac> hit = Syntax.matchExpr(input, false);
        if (hit == null) hit = Syntax.matchExpr(input, true);
        if (hit == null) throw new AssertionError("No expression matched: " + input);
        Ctx context = new Ctx(); context.script = "pumpkin-test.sk";
        return hit.fn().make(args).all(context);
    }
    private static Expr scalar(Object value) { return Expr.constant(value); }
    private static Expr values(Object... values) { return c -> new ArrayList<>(Arrays.asList(values)); }

    private static boolean throwsScript(Runnable action) {
        try { action.run(); return false; } catch (SkriptException expected) { return true; }
    }

    public static void main(String[] args) {
        CoreSyntax.registerBasics();
        ok("eternity is represented as an indefinite timespan", eval("forever") instanceof Types.Timespan t && t.ticks() == Long.MAX_VALUE);
        ok("minimum double constant", Double.valueOf(Double.MIN_VALUE).equals(eval("minimum double value")));
        ok("maximum long constant", Double.valueOf((double) Long.MAX_VALUE).equals(eval("max long value")));
        ok("positive infinity constant", eval("infinity value").equals(Double.POSITIVE_INFINITY));
        ok("negative infinity constant", eval("minus infinity value").equals(Double.NEGATIVE_INFINITY));
        ok("pi constant", Math.abs((double) eval("pi") - Math.PI) < 1e-12);
        ok("newline constant", "\n".equals(eval("newline")));
        ok("NaN constant", Double.isNaN((double) eval("NaN value")));
        ok("amount of list values", Double.valueOf(3).equals(eval("amount of objects", values("a", "b", "c"))));
        ok("uppercase character count", Double.valueOf(2).equals(eval("number of uppercase characters in text", scalar("AbCde"))));
        ok("lowercase character count", Double.valueOf(3).equals(eval("number of lowercase characters in text", scalar("AbCde"))));
        ok("digit character count", Double.valueOf(3).equals(eval("number of digit characters in text", scalar("a1b2c3"))));
        ok("alphabetical sort", evalAll("alphabetically sorted values", values("z", "A", "b")).equals(List.of("A", "b", "z")));
        ok("repeat strings", evalAll("a string repeated 2 times", values("x", "y"), scalar(2.0)).equals(List.of("xx", "yy")));
        ok("Unicode code point conversion", "😀".equals(eval("character from code point 128512", scalar(128512.0))));
        ok("percentage over numeric list", evalAll("25 percent of values", scalar(25.0), values(4.0, 8.0)).equals(List.of(1.0, 2.0)));
        ok("inverse boolean list", evalAll("inverse of booleans", values(true, false)).equals(List.of(false, true)));
        ok("capitalization", evalAll("capitalized strings", values("hELLO", "wORLD")).equals(List.of("Hello", "World")));
        ok("current script value", "pumpkin-test.sk".equals(eval("current script")));
        ok("default number fallback", Double.valueOf(0).equals(eval("default number")));
        ok("random UUID format", UUID.fromString((String) eval("random uuid")) != null);
        ok("numeric difference", Double.valueOf(5).equals(eval("difference between 9 and 4", scalar(9.0), scalar(4.0))));
        ok("shuffled returns all source values", new HashSet<>(evalAll("shuffled values", values("a", "b", "c"))).equals(Set.of("a", "b", "c")));
        ok("date formatting", "1970-01-01".equals(eval("1970-01-01 formatted with yyyy-MM-dd", scalar(new Types.Date(0)), scalar("yyyy-MM-dd"))));
        ok("location identity expression", "location-token".equals(eval("location of loc", scalar("location-token"))));
        ok("last returned values", evalAll("last returned values").equals(List.of()));
        ok("infinite duration alias", eval("an infinite duration") instanceof Types.Timespan);
        ok("infinity symbol alias", eval("∞") .equals(Double.POSITIVE_INFINITY));
        ok("positive infinity phrase alias", eval("value of positive infinity").equals(Double.POSITIVE_INFINITY));
        ok("minimum float constant", Double.valueOf((double) Float.MIN_VALUE).equals(eval("minimum float value")));
        ok("negative infinity phrase alias", eval("value of negative infinity").equals(Double.NEGATIVE_INFINITY));
        ok("minimum long constant", Double.valueOf((double) Long.MIN_VALUE).equals(eval("minimum long value")));
        ok("maximum integer constant", Double.valueOf((double) Integer.MAX_VALUE).equals(eval("maximum integer value")));
        ok("maximum double constant", Double.valueOf(Double.MAX_VALUE).equals(eval("maximum double value")));
        ok("minimum integer constant", Double.valueOf((double) Integer.MIN_VALUE).equals(eval("minimum integer value")));
        ok("maximum float constant", Double.valueOf((double) Float.MAX_VALUE).equals(eval("maximum float value")));
        ok("second date format ordering", "1970-01-01".equals(eval("formatted 1970-01-01 with yyyy-MM-dd", scalar(new Types.Date(0)), scalar("yyyy-MM-dd"))));
        ok("alphanumeric character range", evalAll("characters between a and c", scalar("a"), scalar("c")).equals(List.of("a", "b", "c")));
        ok("single-letter code point alias", "A".equals(eval("character at code position 65", scalar(65.0))));
        ok("last substring expression", evalAll("part of text from index 2 to index 4", values("abcdef"), scalar(2.0), scalar(4.0)).equals(List.of("bcd")));
        ok("character-at-indices expression", evalAll("characters at positions 1 and 3 in strings", values(1.0, 3.0), values("abcd")).equals(List.of("a", "c")));
        ok("location possessive alias", "location-token".equals(eval("loc's position", scalar("location-token"))));
        ok("fallback chooses second list", evalAll("empty otherwise fallback", values(), values("fallback")).equals(List.of("fallback")));
        ok("default number supplied", Double.valueOf(8).equals(eval("default number 8", scalar(8.0))));
        ok("host name resolves", eval("host name") instanceof String);
        ok("amount alias", Double.valueOf(2).equals(eval("size of objects", values("x", "y"))));
        ok("difference alias", Double.valueOf(5).equals(eval("difference of 9 and 4", scalar(9.0), scalar(4.0))));
        ok("join alias with delimiter", "a-b".equals(eval("join strings with delimiter -", values("a", "b"), scalar("-"))));
        ok("positive infinity value alias", eval("positive infinity value").equals(Double.POSITIVE_INFINITY));
        ok("infinity symbol value alias", eval("∞ value").equals(Double.POSITIVE_INFINITY));
        ok("line break alias", "\n".equals(eval("line break")));
        ok("negative infinity value alias", eval("negative infinity value").equals(Double.NEGATIVE_INFINITY));
        Ctx returnContext = new Ctx(); returnContext.ret = List.of("returned", 7.0);
        Syntax.Hit<Syntax.Fac> returnHit = Syntax.matchExpr("last returned values", false);
        ok("last returned values preserve the function result", returnHit.fn().make(new Expr[0]).all(returnContext).equals(List.of("returned", 7.0)));
        ok("reused eternity alias", eval("an eternity") instanceof Types.Timespan);
        ok("reused infinity constant", eval("infinity value").equals(Double.POSITIVE_INFINITY));
        ok("reused nl alias", "\n".equals(eval("nl")));
        ok("reused NaN alias", Double.isNaN((double) eval("value of NaN")));
        ok("repeat limit rejects excessive expansion", throwsScript(() -> evalAll("text repeated 10001 times", scalar("x"), scalar(10001.0))));
        ok("invalid Unicode code point is rejected", throwsScript(() -> eval("character from code point 2000000", scalar(2000000.0))));
        ok("invalid date pattern is rejected", throwsScript(() -> eval("1970-01-01 formatted with bbbb", scalar(new Types.Date(0)), scalar("bbbb"))));
        ok("large alphanumeric range is rejected", throwsScript(() -> evalAll("characters between a and  ", scalar("a"), scalar(" "))));
        System.out.println("PumpkinValueExpressionsTest: " + checks + " behavioural/edge checks passed (42 new catalog registrations)");
    }
}

package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

/** Behavioural tests for Pumpkin Batch 8/9 pure-engine expression records. */
public final class PumpkinBatch9ExpressionsTest {
    private static void ok(String name, boolean cond) { if (!cond) throw new AssertionError("FAIL " + name); System.out.println("ok   " + name); }
    private static List<Object> all(String input, Expr... args) {
        Syntax.Hit<Syntax.Fac> hit = Syntax.matchExpr(input, false);
        if (hit == null) hit = Syntax.matchExpr(input, true);
        if (hit == null) throw new AssertionError("No expression matched: " + input);
        Ctx c = new Ctx(); c.script = "b9.sk";
        return hit.fn().make(args).all(c);
    }
    private static Object one(String input, Expr... args) { List<Object> l = all(input, args); return l.isEmpty() ? null : l.get(0); }
    private static Expr k(Object v) { return Expr.constant(v); }
    private static Expr vals(Object... v) { return c -> new ArrayList<>(Arrays.asList(v)); }
    private static boolean near(Object o, double d) { return o instanceof Double x && Math.abs(x - d) < 1e-9; }

    public static void main(String[] args) {
        CoreSyntax.registerBasics();
        ok("md5", "5d41402abc4b2a76b9719d911017c592".equals(one("text hashed with MD5", k("hello"))));
        ok("sha256", "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824".equals(one("text hashed with SHA-256", k("hello"))));
        ok("sha384 length", ((String) one("text hashed with SHA-384", k("a"))).length() == 96);
        ok("sha512 length", ((String) one("text hashed with SHA-512", k("a"))).length() == 128);
        ok("hash multiple", all("texts hashed with MD5", vals("a", "b")).size() == 2);

        Types.Vector v = (Types.Vector) one("a new vector with yaw 0 and pitch 0", k(0.0), k(0.0));
        ok("yaw0 pitch0 -> +z", near(v.x(), 0) && near(v.y(), 0) && near(v.z(), 1));
        Types.Vector v2 = (Types.Vector) one("a new vector with yaw 90 and pitch 0", k(90.0), k(0.0));
        ok("yaw90 -> -x", near(v2.x(), -1) && near(v2.z(), 0));
        Types.Vector v3 = (Types.Vector) one("a new vector with pitch -90 and yaw 0", k(-90.0), k(0.0));
        ok("pitch-90 -> +y", near(v3.y(), 1));
        Types.Vector v4 = (Types.Vector) one("spherical vector radius 3, yaw 0, pitch 0", k(3.0), k(0.0), k(0.0));
        ok("spherical radius scales", near(v4.z(), 3));

        ok("free memory nonneg", one("free memory") instanceof Double d && d >= 0);
        ok("max memory >= total", (double) one("max memory") >= (double) one("total memory"));

        List<Object> ri = all("5 random integers from 1 to 3", k(5.0), k(1.0), k(3.0));
        ok("5 random ints in range", ri.size() == 5 && ri.stream().allMatch(o -> (double) o >= 1 && (double) o <= 3 && (double) o == Math.floor((double) o)));
        ok("swapped bounds ok", all("a random integer between 9 and 7", k(9.0), k(7.0)).size() == 1);
        ok("empty int range", all("a random integer from 1.2 to 1.8", k(1.2), k(1.8)).isEmpty());
        ok("random count cap", throwsScript(() -> all("99999 random integers from 1 to 2", k(99999.0), k(1.0), k(2.0))));
        ok("random numbers continuous", all("2 random numbers from 0 to 1", k(2.0), k(0.0), k(1.0)).size() == 2);

        ok("to degrees", near(one("number in degrees", k(Math.PI)), 180));
        ok("to radians", near(one("number in radians", k(180.0)), Math.PI));
        ok("degrees list", all("numbers in degrees", vals(0.0, Math.PI)).size() == 2);

        List<Object> rc = all("4 random alphanumeric characters from \"0\" to \"z\"", k(4.0), k("0"), k("z"));
        ok("alnum chars", rc.size() == 4 && rc.stream().allMatch(o -> Character.isLetterOrDigit(((String) o).charAt(0))));
        ok("single random char", ((String) one("a random character from text to text", k("a"), k("c"))).matches("[a-c]"));
        ok("empty char bound", all("a random character from text to text", k(""), k("c")).isEmpty());

        ok("camel", "helloWorldFoo".equals(one("text in camel case", k("hello world_foo"))));
        ok("pascal", "HelloWorldFoo".equals(one("pascal case text", k("hello world-foo"))));
        ok("strict camel lowers inner caps", "helloWorld".equals(one("strict camel case text", k("HELLO WORLD"))));
        ok("lenient camel normalises shouting", "helloWorld".equals(one("camel case text", k("HELLO WORLD"))));
        ok("lenient camel keeps mixed case", "helloWorldFoo".equals(one("camel case text", k("hello wOrldFoo"))) || "helloWOrldFoo".equals(one("camel case text", k("hello wOrldFoo"))));
        ok("snake", "hello_world_foo".equals(one("text in snake case", k("helloWorld Foo"))));
        ok("kebab", "hello-world".equals(one("text in kebab case", k("HelloWorld"))));
        ok("screaming snake", "HELLO_WORLD".equals(one("text in screaming snake case", k("helloWorld"))));
        ok("capital snake", "Hello_World".equals(one("text in capital snake case", k("hello world"))));
        ok("upper kebab", "HELLO-WORLD".equals(one("upper kebab case text", k("hello world"))));
        ok("acronym boundary", "http_server".equals(one("text in snake case", k("HTTPServer"))));

        ok("substring", "ell".equals(one("part of text between index 2 and index 4", k("hello"), k(2.0), k(4.0))));
        ok("substring clamped", "hello".equals(one("substring of text between index 0 and index 99", k("hello"), k(0.0), k(99.0))));
        ok("first chars", "he".equals(one("first 2 characters of text", k(2.0), k("hello"))));
        ok("last chars", "llo".equals(one("last 3 characters of text", k(3.0), k("hello"))));
        ok("first char", "h".equals(one("first character of text", k("hello"))));
        ok("char at", all("characters at 1, 5 in text", vals(1.0, 5.0, 9.0), k("hello")).equals(List.of("h", "o")));

        ok("first position", near(one("first position of text in text", k("l"), k("hello")), 3));
        ok("last position", near(one("last index of text in text", k("l"), k("hello")), 4));
        ok("no position", one("first position of text in text", k("z"), k("hello")) == null);
        ok("all positions", all("all positions of text in text", k("l"), k("hello")).equals(List.of(3.0, 4.0)));

        long now = System.currentTimeMillis();
        ok("time since", one("time since date", k(new Types.Date(now - 5000))) instanceof Types.Timespan t && t.ticks() >= 99 && t.ticks() <= 110);
        ok("time until", one("time remaining until date", k(new Types.Date(now + 5000))) instanceof Types.Timespan t && t.ticks() >= 90 && t.ticks() <= 101);
        ok("time until past clamps", one("time remaining until date", k(new Types.Date(now - 5000))) instanceof Types.Timespan t && t.ticks() == 0);
        System.out.println("PumpkinBatch9ExpressionsTest passed");
    }
    private static boolean throwsScript(Runnable r) { try { r.run(); return false; } catch (SkriptException e) { return true; } }
}

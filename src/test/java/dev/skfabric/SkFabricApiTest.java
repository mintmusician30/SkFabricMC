package dev.skfabric;

import dev.skfabric.api.*;
import dev.skfabric.engine.*;

import java.util.*;

/** Tests the public addon API (dev.skfabric.api) end to end through real script parsing. No Minecraft needed. */
public class SkFabricApiTest {
    static final List<String> OUT = new ArrayList<>(), ERR = new ArrayList<>();
    static int pass = 0, fails = 0;

    static void check(String name, boolean ok, String detail) {
        if (ok) { pass++; System.out.println("ok   " + name); } else { fails++; System.out.println("FAIL " + name + " " + detail); }
    }
    static List<String> load(String src) { Bus.clear(); OUT.clear(); ERR.clear(); return Parser.load("api.sk", src); }

    record Ruby(int carats) {}
    static final class Demo implements SkAddon {
        boolean loaded, scriptsLoaded, unloaded;
        @Override public void onSkFabricLoad(AddonContext c) {
            loaded = true;
            c.effect("demo shout %string%", a -> OUT.add(a.string(0).toUpperCase()), Doc.of("Shout", "Upper-cases text.", "demo shout \"hi\""))
             .effect("demo add %number% to counter", a -> { double v = Types.toNum(Optional.ofNullable(SkFabricAPI.getVariable("demo.counter")).orElse(0.0)); SkFabricAPI.setVariable("demo.counter", v + a.number(0)); })
             .condition("%number% is demo even", a -> a.integer(0) % 2 == 0)
             .expression("demo double %number%", a -> a.number(0) * 2)
             .expressionList("demo range %number% to %number%", a -> { List<Object> l = new ArrayList<>(); for (int i = a.integer(0); i <= a.integer(1); i++) l.add((double) i); return l; })
             .expression("demo greeting [for %-string%]", a -> "Hello, " + a.string(0, "world"))
             .event("ping", "demo ping")
             .eventFiltered("tagged", "demo tagged %string%", a -> Objects.equals(a.string(0), String.valueOf(a.context().get("tag"))), Doc.NONE)
             .function("demo_len", args -> List.of((double) Types.str(args.get(0).get(0)).length()))
             .function("demo_boom", args -> { throw new IllegalStateException("kaput"); })
             .type("ruby|rubies", t -> t.equalsIgnoreCase("ruby") ? new Ruby(5) : null, o -> o instanceof Ruby ? "a ruby" : null)
             .placeholder("demo_ph", ctx -> "ph-value")
             .expression("demo throws", a -> { throw new IllegalArgumentException("nope"); });
        }
        @Override public void onScriptsLoaded(AddonContext c) { scriptsLoaded = true; }
        @Override public void onSkFabricUnload(AddonContext c) { unloaded = true; }
    }

    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("load", "load", null);
        Syntax.effect("out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        CoreSyntax.registerFallbacks();

        Demo demo = new Demo();
        check("addon loads", SkFabricAPI.loadAddon("demo", demo) && demo.loaded, "");
        check("duplicate id rejected", !SkFabricAPI.loadAddon("demo", new Demo()), "");
        check("invalid id rejected", !SkFabricAPI.loadAddon("Bad Id", new Demo()), "");
        check("addon listed", SkFabricAPI.addons().contains("demo") && SkFabricAPI.isAddonLoaded("demo"), "" + SkFabricAPI.addons());
        check("registrations counted", SkFabricAPI.registrationCount("demo") > 20, "" + SkFabricAPI.registrationCount("demo"));

        List<String> le;
        le = load("""
            on demo ping:
                out "pinged %event-who%"
            on demo tagged "a":
                out "tag-a"
            on demo tagged "b":
                out "tag-b"
            on load:
                demo shout "hello"
                demo add 5 to counter
                demo add 2 to counter
                out demo double 4
                out demo range 1 to 4
                out demo greeting
                out demo greeting for "bob"
                out demo_len("four")
                if 4 is demo even:
                    out "even"
                if 3 is not demo even:
                    out "odd"
            """);
        check("script loads", le.isEmpty(), le.toString());
        Bus.fire("load", c -> {});
        check("effect/expr/cond/function results", String.join("|", OUT).equals("HELLO|8|1, 2, 3 and 4|Hello, world|Hello, bob|4|even|odd"), String.join("|", OUT) + " " + ERR);
        check("variable written by addon effect", Types.toNum(SkFabricAPI.getVariable("demo.counter")) == 7.0, "" + SkFabricAPI.getVariable("demo.counter"));

        OUT.clear();
        Map<String, Object> vals = new HashMap<>(); vals.put("who", "steve");
        SkFabricAPI.EventResult r = SkFabricAPI.fire("demo:ping", vals);
        check("custom event fires with values", OUT.equals(List.of("pinged steve")) && !r.cancelled(), OUT + " " + ERR);
        check("hasListeners", SkFabricAPI.hasListeners("demo:ping") && !SkFabricAPI.hasListeners("demo:nothing"), "");

        OUT.clear();
        SkFabricAPI.fire("demo:tagged", Map.of("tag", "b"));
        check("filtered event only runs matching trigger", OUT.equals(List.of("tag-b")), OUT.toString());

        // script cancels and edits an event value
        load("""
            on demo ping:
                cancel event
                set event-who to "edited"
            """);
        r = SkFabricAPI.fire("demo:ping", Map.of("who", "orig"));
        check("script can cancel event", r.cancelled(), "");
        check("script edits are visible to Java", "edited".equals(r.get("who")), "" + r.values());

        // functions
        check("callFunction java", SkFabricAPI.callFunction("demo_len", "abcdef").get(0).equals(6.0), "");
        check("callFunction builtin", SkFabricAPI.callFunction("floor", 3.7).get(0).equals(3.0), "");
        check("callFunction unknown is null", SkFabricAPI.callFunction("no_such_fn_xyz") == null, "");
        check("functionExists", SkFabricAPI.functionExists("demo_len") && SkFabricAPI.functionExists("sqrt") && !SkFabricAPI.functionExists("zzz"), "");
        load("""
            function twice(n: number) :: number:
                return {_n} * 2
            """);
        check("callFunction script function", SkFabricAPI.callFunction("twice", 21.0).get(0).equals(42.0), "");
        check("java function survives Bus.clear", JavaFunctions.exists("demo_len"), "");
        load("on load:\n    out demo_boom()\n");
        Bus.fire("load", c -> {});
        check("addon exception is attributed", ERR.stream().anyMatch(m -> m.contains("[demo]") && m.contains("kaput")), ERR.toString());
        load("on load:\n    out demo throws\n");
        Bus.fire("load", c -> {});
        check("expression exception is attributed", ERR.stream().anyMatch(m -> m.contains("[demo]") && m.contains("nope")), ERR.toString());

        // variables API
        SkFabricAPI.setVariable("kills::steve", 3.0); SkFabricAPI.setVariable("kills::alex", 5.0);
        check("getList", SkFabricAPI.getList("kills").size() == 2, "" + SkFabricAPI.getList("kills"));
        check("listKeys", new HashSet<>(SkFabricAPI.listKeys("kills")).equals(Set.of("steve", "alex")), "" + SkFabricAPI.listKeys("kills"));
        SkFabricAPI.deleteVariable("kills");
        check("deleteVariable clears list", SkFabricAPI.getList("kills").isEmpty(), "");

        // type and placeholder
        check("custom type resolves", new Ruby(5).equals(Types.resolve("ruby", "ruby")), "" + Types.resolve("ruby", "ruby"));
        check("custom type stringifies", "a ruby".equals(Types.str(new Ruby(5))), Types.str(new Ruby(5)));
        check("placeholder registered", PlaceholderRegistry.contains("demo_ph"), "");

        // docs + introspection
        String md = SkFabricAPI.docsMarkdown();
        check("docs markdown has documented effect", md.contains("## demo") && md.contains("Upper-cases text.") && md.contains("demo shout %string%"), md);
        check("patterns introspection", SkFabricAPI.patterns("effect").contains("demo shout %string%") && SkFabricAPI.patterns("event").contains("demo ping"), "");

        // notify + unload
        SkFabricAPI.notifyScriptsLoaded();
        check("onScriptsLoaded called", demo.scriptsLoaded, "");
        check("unload succeeds", SkFabricAPI.unloadAddon("demo") && demo.unloaded && !SkFabricAPI.isAddonLoaded("demo"), "");
        check("unload removes effect", !SkFabricAPI.patterns("effect").contains("demo shout %string%"), "");
        check("unload removes event", !SkFabricAPI.patterns("event").contains("demo ping"), "");
        check("unload removes function", !JavaFunctions.exists("demo_len"), "");
        check("unload removes placeholder", !PlaceholderRegistry.contains("demo_ph"), "");
        check("unload removes type", Types.resolve("ruby", "ruby") == null, "" + Types.resolve("ruby", "ruby"));
        check("unload removes docs", !SkFabricAPI.docsMarkdown().contains("Upper-cases text."), "");
        check("unload unknown is false", !SkFabricAPI.unloadAddon("demo"), "");
        le = load("on load:\n    demo shout \"x\"\n");
        check("removed syntax no longer parses", !le.isEmpty(), le.toString());

        // failing addon is rolled back
        boolean ok = SkFabricAPI.loadAddon("broken", c -> { c.effect("broken fx", a -> {}); throw new RuntimeException("startup failure"); });
        check("failing addon refused", !ok && !SkFabricAPI.isAddonLoaded("broken"), "");
        check("failing addon registrations rolled back", !SkFabricAPI.patterns("effect").contains("broken fx"), "");

        // closed context refuses new registrations
        AddonContext[] keep = new AddonContext[1];
        SkFabricAPI.loadAddon("late", c -> keep[0] = c);
        SkFabricAPI.unloadAddon("late");
        boolean threw = false; try { keep[0].effect("late fx", a -> {}); } catch (IllegalStateException e) { threw = true; }
        check("closed context rejects registration", threw, "");

        // duplicate java function names
        SkFabricAPI.loadAddon("f1", c -> c.function("dup_fn", a -> List.of(1.0)));
        boolean dupRejected = !SkFabricAPI.loadAddon("f2", c -> c.function("dup_fn", a -> List.of(2.0)));
        check("duplicate function name rejected", dupRejected && SkFabricAPI.callFunction("dup_fn").get(0).equals(1.0), "");
        SkFabricAPI.unloadAddon("f1");

        System.out.println("SkFabricApiTest: " + pass + " passed, " + fails + " failed");
        if (fails > 0) System.exit(1);
    }
}

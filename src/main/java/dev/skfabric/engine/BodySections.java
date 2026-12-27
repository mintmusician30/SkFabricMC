package dev.skfabric.engine;

import java.util.*;

/** Sections whose indented body is executable script code rather than key/value entries (locate, callbacks, NBT modify...). */
public final class BodySections {
    private BodySections() {}

    public interface Handler { void run(Ctx c, Expr[] args, Block body, Runnable next); }
    private record Sec(Pat pat, Handler handler) {}
    private static final List<Sec> ALL = new ArrayList<>();

    public static void register(String pattern, Handler handler) {
        ALL.add(new Sec(new Pat(pattern), handler));
    }

    static boolean section(Parser p, Parser.Node n, String body, List<Block.Stmt> out) {
        for (Sec s : ALL) {
            String[] g = s.pat.match(body);
            if (g == null) continue;
            Expr[] args = p.args(s.pat, g);
            Block child = p.compileKids(n);
            out.add((c, next) -> s.handler.run(c, args, child, next));
            return true;
        }
        return false;
    }

    /** Runs a section body with temporary event values, restoring the previous context afterwards. */
    public static void runWith(Ctx parent, Map<String, Object> values, Block body, Runnable next) {
        Map<String, Object> saved = new HashMap<>();
        for (var e : values.entrySet()) {
            saved.put(e.getKey(), parent.ev.get(e.getKey()));
            if (e.getValue() == null) parent.ev.remove(e.getKey()); else parent.ev.put(e.getKey(), e.getValue());
        }
        body.run(parent, () -> {
            for (var e : saved.entrySet()) {
                if (e.getValue() == null) parent.ev.remove(e.getKey()); else parent.ev.put(e.getKey(), e.getValue());
            }
            next.run();
        });
    }
}

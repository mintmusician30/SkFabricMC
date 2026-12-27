package dev.skfabric.engine;

import java.util.*;

/**
 * SkBee-style `switch <value>:` section with `case a, b:` / `case a -> <effect>` / `default:` / `default -> <effect>` children,
 * plus the `switch return <value>` expression. Matching uses {@link Types#equal} (case-insensitive text, numeric equality), runs the
 * first matching case only (no fall-through) and falls back to the default case when nothing matches.
 */
public final class SwitchCaseSyntax {
    private SwitchCaseSyntax() {}

    private record Case(Expr values, Block body) {}   // values == null marks the default case

    /** Index of the first top-level " -> " (outside quotes and %...%), or -1. */
    private static int arrow(String s) {
        boolean q = false;
        for (int i = 0; i + 4 <= s.length(); i++) {
            if (s.charAt(i) == '"') q = !q;
            if (!q && s.startsWith(" -> ", i)) return i;
        }
        return -1;
    }

    static boolean section(Parser p, Parser.Node n, String body, List<Block.Stmt> out) {
        String lb = body.toLowerCase(Locale.ROOT);
        if (!lb.startsWith("switch ") || lb.startsWith("switch return")) return false;
        Expr subject = p.expr(body.substring(7).trim(), "object");
        List<Case> cases = new ArrayList<>();
        Block dflt = null;
        for (Parser.Node k : n.kids()) {
            String t = k.text().trim(), lt = t.toLowerCase(Locale.ROOT);
            boolean sec = t.endsWith(":");
            int ar = arrow(t);
            String head = ar >= 0 ? t.substring(0, ar).trim() : sec ? t.substring(0, t.length() - 1).trim() : null;
            if (head == null) throw new SkriptException("line " + k.line() + ": a switch can only contain 'case ...:' and 'default:' entries");
            Block b;
            if (ar >= 0) b = p.block(List.of(new Parser.Node(k.line(), t.substring(ar + 4).trim(), List.of())));
            else b = p.block(k.kids());
            String lh = head.toLowerCase(Locale.ROOT);
            if (lh.equals("default") || lh.equals("default case") || lh.equals("case default")) {
                if (dflt != null) throw new SkriptException("line " + k.line() + ": a switch can only have one default case");
                dflt = b;
            } else if (lh.startsWith("case ")) {
                cases.add(new Case(p.expr(head.substring(5).trim(), "object"), b));
            } else throw new SkriptException("line " + k.line() + ": a switch can only contain 'case ...:' and 'default:' entries");
        }
        final Block fallback = dflt;
        out.add((c, next) -> {
            Object v = subject.one(c);
            for (Case cs : cases) {
                for (Object o : cs.values().all(c)) {
                    if (Types.equal(v, o) || (v != null && o != null && Types.str(v).equalsIgnoreCase(Types.str(o)))) { cs.body().run(c, next); return; }
                }
            }
            if (fallback != null) fallback.run(c, next); else next.run();
        });
        return true;
    }

    /** `switch return <value>`: records the value for the enclosing trigger (read back with `switch return` after the switch ran). */
    public static void register() {
        Syntax.expr("(switch return|return switch) %object%", a -> c -> {
            List<Object> v = a[0].all(c);
            c.ev.put("switch-return", v.size() == 1 ? v.get(0) : new ArrayList<>(v));
            return v;
        });
    }
}

package dev.skfabric.engine;

import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Pumpkin record 016: inline conditional effect, `<effect> if <condition>`. */
public final class PumpkinBatch15 {
    private PumpkinBatch15() {}
    private static final Pattern ELSE = Pattern.compile("(?i)\\s(else|otherwise)\\s");

    static boolean statement(Parser p, Parser.Node n, String t, List<Block.Stmt> out) {
        if (t.regionMatches(true, 0, "if ", 0, 3) || t.regionMatches(true, 0, "else", 0, 4)) return false;
        int i = Parser.indexOfTop(t, " if ", 0);
        if (i <= 0 || ELSE.matcher(t.substring(i)).find()) return false;
        String left = t.substring(0, i).trim(), right = t.substring(i + 4).trim();
        Block effect; Predicate<Ctx> cond;
        try { effect = p.blockStrict(List.of(new Parser.Node(n.line(), left, List.of()))); cond = p.cond(right); }
        catch (SkriptException e) { return false; }      // not an `<effect> if <condition>`; let normal parsing report the real error
        out.add((c, nx) -> { if (cond.test(c)) effect.run(c, nx); else nx.run(); });
        return true;
    }
}

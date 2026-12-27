package dev.skfabric.engine;

import java.util.*;
import java.util.regex.Pattern;

/** String splitting/substrings and vector normalisation wordings from Skript. Pure engine code covered by SkriptSplitNormalizeParityTest. */
public final class SkriptSplitNormalizeParity {
    private SkriptSplitNormalizeParity() {}

    static List<Object> split(String s, String delim, boolean caseSensitive) {
        List<Object> out = new ArrayList<>();
        if (delim.isEmpty()) { s.codePoints().forEach(cp -> out.add(new String(Character.toChars(cp)))); return out; }
        Pattern p = Pattern.compile(Pattern.quote(delim), caseSensitive ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        out.addAll(Arrays.asList(p.split(s, -1)));
        return out;
    }

    public static void register() {
        Syntax.expr("split %string% (at|using|by) [[the] delimiter] %string%", a -> c -> split(Types.str(a[0].one(c)), Types.str(a[1].one(c)), false));
        Syntax.expr("split %string% (at|using|by) [[the] delimiter] %string% with case sensitivity", a -> c -> split(Types.str(a[0].one(c)), Types.str(a[1].one(c)), true));
        Syntax.expr("%string% split (at|using|by) [[the] delimiter] %string%", a -> c -> split(Types.str(a[0].one(c)), Types.str(a[1].one(c)), false));
        Syntax.expr("%string% split (at|using|by) [[the] delimiter] %string% with case sensitivity", a -> c -> split(Types.str(a[0].one(c)), Types.str(a[1].one(c)), true));

        Syntax.expr("[the] %number% first character[s] of %strings%", a -> c -> { List<Object> o = new ArrayList<>(); int n = (int) Types.toNum(a[0].one(c));
            for (Object v : a[1].all(c)) { String s = Types.str(v); int[] cps = s.codePoints().toArray(); o.add(new String(cps, 0, Math.max(0, Math.min(n, cps.length)))); } return o; });
        Syntax.expr("[the] %number% last character[s] of %strings%", a -> c -> { List<Object> o = new ArrayList<>(); int n = (int) Types.toNum(a[0].one(c));
            for (Object v : a[1].all(c)) { String s = Types.str(v); int[] cps = s.codePoints().toArray(); int k = Math.max(0, Math.min(n, cps.length)); o.add(new String(cps, cps.length - k, k)); } return o; });
        Syntax.expr("(part|subtext|substring|sub text|sub string) of %strings% (between|from) (index|indices|character|characters) %number% (and|to) %number%", a -> c -> { List<Object> o = new ArrayList<>();
            int from = (int) Types.toNum(a[1].one(c)), to = (int) Types.toNum(a[2].one(c));
            for (Object v : a[0].all(c)) { int[] cps = Types.str(v).codePoints().toArray(); int lo = Math.max(1, Math.min(from, to)), hi = Math.min(cps.length, Math.max(from, to));
                o.add(lo > hi ? "" : new String(cps, lo - 1, hi - lo + 1)); } return o; });

        Syntax.expr("normali(z|s)e[d] %vector%", a -> Expr.fn(c -> { Object v = a[0].one(c); return v instanceof Types.Vector x ? x.normalize() : null; }));
        Syntax.expr("%vector% normali(z|s)ed", a -> Expr.fn(c -> { Object v = a[0].one(c); return v instanceof Types.Vector x ? x.normalize() : null; }));
        Syntax.cond("%vectors% (is|are) normali(s|z)ed", (c, a) -> { List<Object> l = a[0].all(c); for (Object o : l) if (!(o instanceof Types.Vector v && Math.abs(v.length() - 1.0) < 1.0E-5)) return false; return !l.isEmpty(); });
    }
}

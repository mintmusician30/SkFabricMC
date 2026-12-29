package dev.skfabric.engine;

import java.util.*;
import java.util.regex.*;

/** Compiles Skript-style patterns: %type%, [optional], (a|b), \x escapes. Quote/brace aware. */
public final class Pat {
    // one capture group; consumes quoted strings and {vars} atomically so "go to town" never splits on " to "
    private static final String CAP_LAZY = "((?:\"(?:[^\"]|\"\")*\"|\\{(?:[^{}]|\\{[^{}]*\\})*\\}|[^\"{}])+?)";
    // Same capture, greedy. Used as a second reading when the lazy split leaves a placeholder holding a
    // fragment (for example `%blocks%` reading "b" and a trailing `%-direction%` taking "lock ...").
    private static final String CAP_GREEDY = "((?:\"(?:[^\"]|\"\")*\"|\\{(?:[^{}]|\\{[^{}]*\\})*\\}|[^\"{}])+)";
    public final String src;
    public final List<String> types = new ArrayList<>();
    public final Pattern re, reGreedy;
    public final boolean conj;

    public Pat(String p) { this(p, p); }

    /** Keeps the exact public pattern text while matching with a safer equivalent (used for catalogued section wordings). */
    public Pat(String display, String matchPattern) {
        src = display;
        String p = matchPattern;
        // ` (a|b|) ` in Skript means "optional word a or b". Move the leading space inside the
        // optional group so the empty branch does not require two spaces.
        p = p.replaceAll("\\s+\\(([^()]*)\\|\\)", "\u0002$1\u0003");
        StringBuilder sb = new StringBuilder("^");
        int tagStart = -1;
        Deque<Integer> optStarts = new ArrayDeque<>();
        for (int i = 0; i < p.length(); i++) {
            char ch = p.charAt(i);
            // Skript's numeric branch priorities (e.g. 1¦foo|2¦bar) are
            // parser metadata, not literal text. Ignore the prefix while
            // retaining the selected alternatives in the generated regex.
            if (Character.isDigit(ch)) {
                int j = i; while (j < p.length() && Character.isDigit(p.charAt(j))) j++;
                if (j < p.length() && p.charAt(j) == '¦') { i = j; continue; }
            }
            switch (ch) {
                case '\u0002' -> { tagStart = -1; sb.append("(?:(?:\\s+(?:"); }
                case '\u0003' -> { tagStart = -1; sb.append(")))?") ; }
                case '%' -> { tagStart = -1; int j = p.indexOf('%', i + 1); if (j < 0) throw new IllegalArgumentException("Unmatched % in syntax pattern: " + display); types.add(p.substring(i + 1, j)); sb.append('\u0001'); i = j; }
                case '[' -> { tagStart = -1; optStarts.push(i); sb.append("(?:"); }
                case '(' -> { tagStart = -1; sb.append("(?:"); }
                case ']' -> {
                    tagStart = -1;
                    int start = optStarts.isEmpty() ? i : optStarts.pop();
                    int next = i + 1; while (next < p.length() && p.charAt(next) == ' ') next++;
                    boolean lazyAdjacent = next < p.length() && p.charAt(next) == '[' && p.substring(start, i).contains("%");
                    sb.append(lazyAdjacent ? ")??" : ")?");
                    if (i + 1 < p.length() && p.charAt(i + 1) == ' ') { sb.append("\\s*"); i++; }
                }
                case ')' -> { tagStart = -1; sb.append(')'); }
                case '|' -> { tagStart = -1; sb.append('|'); }
                case ':' -> { if (tagStart >= 0) sb.setLength(tagStart); tagStart = -1; }
                case '\\' -> { tagStart = -1; sb.append(Pattern.quote(String.valueOf(p.charAt(++i)))); }
                case '<' -> {
                    int end = p.indexOf('>', i + 1);
                    if (end > i + 1 && p.indexOf(' ', i + 1) != -1 && p.indexOf(' ', i + 1) < end) { tagStart = -1; sb.append(Pattern.quote("<")); }
                    else if (end > i + 1) { tagStart = -1; String inner = p.substring(i + 1, end).replace("(", "(?:"); sb.append("(?:").append(inner).append(")"); i = end; }
                    else { tagStart = -1; sb.append(Pattern.quote("<")); }
                }
                case ' ' -> { tagStart = -1; sb.append(i + 1 < p.length() && p.charAt(i + 1) == '[' ? "\\s*" : "\\s+"); }
                default -> { if (tagStart < 0) tagStart = sb.length(); sb.append(Pattern.quote(String.valueOf(ch))); }
            }
        }
        String regex = sb.append('$').toString();
        re = Pattern.compile(regex.replace("\u0001", CAP_LAZY), Pattern.CASE_INSENSITIVE);
        reGreedy = Pattern.compile(regex.replace("\u0001", CAP_GREEDY), Pattern.CASE_INSENSITIVE);
        conj = matchPattern.contains(" and ") || matchPattern.contains(" or ") || matchPattern.contains(",");
    }

    public String[] match(String s) {
        return run(re, s);
    }

    /** Alternative reading with greedy placeholders; use only when {@link #match} produced arguments that do not parse. */
    public String[] matchGreedy(String s) {
        return run(reGreedy, s);
    }

    private String[] run(Pattern pattern, String s) {
        Matcher m = pattern.matcher(s);
        if (!m.matches()) return null;
        String[] g = new String[types.size()];
        for (int i = 0; i < g.length; i++) g[i] = m.group(i + 1);
        return g;
    }
}

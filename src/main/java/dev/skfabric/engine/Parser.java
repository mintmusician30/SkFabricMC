package dev.skfabric.engine;

import java.util.*;
import java.util.function.Predicate;
import java.util.regex.*;

public final class Parser {
    public record Node(int line, String text, List<Node> kids) {}

    private final String file;
    private static final Pattern NUM = Pattern.compile("-?\\d+(\\.\\d+)?");
    private static final Pattern CALL = Pattern.compile("^([A-Za-z_][A-Za-z0-9_:.\\-]*)\\((.*)\\)$", Pattern.DOTALL);
    private static final Pattern ARGSPEC = Pattern.compile("(\\[)?\\s*<([^>]+)>\\s*\\]?");

    private final List<String> errors = new ArrayList<>();
    private boolean collectErrors = false;
    private Parser(String file) { this.file = file; }
    private void addError(int line, String msg) {
        if (msg == null) msg = "";
        errors.add(msg.startsWith("line ") ? file + ", " + msg : file + ", line " + line + ": " + msg);
    }
    /** `file, line N: ` prefix for runtime errors raised by parser-level statements. */
    String file() { return file; }
    String where(int line) { return file + ", line " + line + ": "; }

    // =====================================================================
    //  tree
    // =====================================================================
    public static List<Node> tree(String src) {
        List<Node> roots = new ArrayList<>();
        Deque<Node> nodes = new ArrayDeque<>();
        Deque<Integer> indents = new ArrayDeque<>();
        String[] lines = src.split("\r?\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = stripComment(lines[i]);
            if (line.isBlank()) continue;
            int ind = 0;
            for (char ch : line.toCharArray()) { if (ch == ' ') ind++; else if (ch == '\t') ind += 4; else break; }
            String text = line.strip();
            while (!indents.isEmpty() && indents.peek() >= ind) { indents.pop(); nodes.pop(); }
            Node n = new Node(i + 1, text, new ArrayList<>());
            if (nodes.isEmpty()) roots.add(n); else nodes.peek().kids.add(n);
            nodes.push(n); indents.push(ind);
        }
        return roots;
    }

    private static String stripComment(String s) {
        boolean q = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '"') { q = !q; continue; }
            if (ch != '#' || q) continue;
            // A '#' at the start of a line is always a comment. Inside a line, keep tag/namespace
            // arguments such as `#minecraft:planks` (after `=`, `,`, `is`, `biome`, `structure`, ...)
            // and strip ordinary inline comments (`# comment`, `#comment`).
            if (i == 0) return "";
            if (!Character.isWhitespace(s.charAt(i - 1))) continue;
            int j = i + 1;
            if (j >= s.length() || Character.isWhitespace(s.charAt(j)) || s.charAt(j) == '#' || s.charAt(j) == '!') return s.substring(0, i);
            String token = s.substring(j).split("\\s+", 2)[0];
            boolean tagLike = token.matches("[A-Za-z0-9_./:-]+");
            String before = s.substring(0, i).replaceAll("\\s+$", "").toLowerCase(Locale.ROOT);
            boolean tagContext = before.endsWith("=") || before.endsWith(",") || before.matches(".*\\b(is|are|biome|biomes|structure|structures|tag|tags|tagkey|key|alias|aliases|give|of|with|to|from|in|into|type|block|blocks|item|items)$");
            if (tagLike && (token.indexOf(':') >= 0 || tagContext)) continue;
            return s.substring(0, i);
        }
        return s;
    }

    // =====================================================================
    //  script
    // =====================================================================
    /** Compiles effect lines at runtime (used by `parse effect`). Throws SkriptException when a line is not understood. */
    public static Block compileEffects(String name, List<String> lines) {
        Parser p = new Parser(name);
        List<Node> ns = new ArrayList<>(); int i = 1;
        for (String l : lines) if (!l.isBlank()) ns.add(new Node(i++, l.trim(), List.of()));
        return p.block(ns);
    }

    /** Compiles a condition at runtime (used by `parse condition`). Throws SkriptException when it is not understood. */
    private record EffCand(Syntax.Eff eff, Expr[] args) {}
    public static java.util.function.Predicate<Ctx> compileCondition(String name, String text) { return new Parser(name).cond(text.trim()); }

    /** Parses a script and registers its triggers. Returns error messages (empty = success). */
    /** Resolves `import "x.sk"` to source text, or null if there is no such script. Set by the platform layer. */
    public static java.util.function.Function<String, String> importResolver = n -> null;
    /** Hook installed by the Minecraft layer to store `register chunk generator with id ...` structures. */
    public interface ChunkGenHandler { void handle(Parser parser, String script, String id, Node section); }
    public static volatile ChunkGenHandler chunkGenHandler;
    private static final Set<String> LOADED = new HashSet<>();
    public static Runnable chunkGenReset;
    public static void resetLoaded() { LOADED.clear(); Aliases.clear(); if (chunkGenReset != null) chunkGenReset.run(); }
    static void forget(String name) { LOADED.remove(name); }

    public static List<String> load(String name, String src) {
        List<String> errors = new ArrayList<>();
        if (!LOADED.add(name)) return errors;          // already loaded this reload (e.g. via import)
        Parser p = new Parser(name);
        // Collect every line error in the script instead of stopping at the first one.
        p.collectErrors = true;
        Aliases.beginScript(name);
        try {
        List<Node> roots = tree(src);
        Bus.META.putIfAbsent(name, new LinkedHashMap<>());

        // Metadata is collected before parsing sections so namespace/dependency declarations
        // work regardless of where the script: block appears in the file.
        for (Node section : roots) {
            String label = section.text.toLowerCase(Locale.ROOT);
            if (label.equals("script:") || label.equals("metadata:")) {
                Map<String, String> meta = Bus.META.computeIfAbsent(name, k -> new LinkedHashMap<>());
                for (Node entry : section.kids) {
                    int colon = entry.text.indexOf(':');
                    if (colon > 0) meta.put(entry.text.substring(0, colon).trim().toLowerCase(Locale.ROOT),
                            unquote(entry.text.substring(colon + 1).trim()));
                }
            }
        }

        Map<String, String> opts = new HashMap<>();
        for (Node n : roots) if (n.text.equalsIgnoreCase("options:"))
            for (Node k : n.kids) { int i = k.text.indexOf(':'); if (i > 0) opts.put(k.text.substring(0, i).trim(), unquote(k.text.substring(i + 1).trim())); }
        if (!opts.isEmpty()) roots = subst(roots, opts);

        List<Runnable> deferredLoad = new ArrayList<>();
        for (Node n : roots) {
            try {
                String t = n.text;
                if (t.toLowerCase(Locale.ROOT).startsWith("import ")) {
                    String target = unquote(t.substring(7).trim());
                    if (LOADED.contains(target)) continue;
                    String isrc = importResolver.apply(target);
                    if (isrc == null) throw new SkriptException("can't import '" + target + "': no such script");
                    errors.addAll(load(target, isrc));
                    continue;
                }
                if (t.toLowerCase(Locale.ROOT).startsWith("using ")) { PumpkinBatch11.recordExperiment(name, t.substring(6).trim()); continue; }
                if (t.toLowerCase(Locale.ROOT).matches("auto(matically)? reload( (this|the) script)?")) { PumpkinBatch11.markAutoReload(name); continue; }
                if (!t.endsWith(":")) throw new SkriptException("expected a ':' at the end of this line");
                String head = t.substring(0, t.length() - 1).trim(), lh = head.toLowerCase(Locale.ROOT);
                if (lh.equals("variables")) { Batch3Engine.variables(p, n); continue; }
                if (lh.equals("aliases")) { parseAliases(n, false, false); continue; }
                if (lh.matches("(global |local )?((block|item) )?tag aliases")) {
                    boolean block = lh.contains("block"); boolean tag = true;
                    parseAliases(n, block, tag); continue;
                }
                if (lh.startsWith("register chunk generator with id ")) {
                    String idRaw = head.substring("register chunk generator with id ".length()).trim();
                    String id = unquote(idRaw);
                    if (chunkGenHandler != null) chunkGenHandler.handle(p, name, id, n);
                    continue;
                }
                if (lh.equals("options")) continue;
                if (lh.equals("script") || lh.equals("metadata")) continue; // collected in the metadata pre-pass
                if (lh.startsWith("command ")) p.command(head.substring(8).trim(), n);
                else if (lh.startsWith("function ") || lh.startsWith("local function ")) p.function(lh.startsWith("local ") ? head.substring(6).trim() : head, n);
                else if (lh.equals("example") || lh.startsWith("auto reload") || lh.startsWith("automatically reload")) continue;
                else if (lh.startsWith("async every ")) p.timer(stripAsync(head.substring(12)), n);
                else if (lh.startsWith("every ")) p.timer(stripAsync(head.substring(6)), n);
                else if (lh.startsWith("at ") && PumpkinBatch14.clock(p, head.substring(3).trim(), n)) continue;
                else if (lh.startsWith("on ")) p.event(head.substring(3).trim(), n);
                else throw new SkriptException("unknown section '" + head + "'");
            } catch (SkriptException e) {
                p.addError(n.line, e.getMessage());
            }
        }
        errors.addAll(p.errors);
        PumpkinBatch12.lastParseLogs = new ArrayList<>(errors);
        } finally { Aliases.endScript(); }
        return errors;
    }

    private static void parseAliases(Node section, boolean block, boolean tag) {
        for (Node k : section.kids) {
            String t = k.text;
            int eq = t.indexOf('=');
            if (eq < 1) continue;
            String key = t.substring(0, eq).trim();
            String val = t.substring(eq + 1).trim();
            if (!key.isEmpty() && !val.isEmpty()) Aliases.parseEntry(key, val, block, tag);
        }
    }

    private static final Pattern OPTION_TAG = Pattern.compile("\\{@([^{}]+)\\}");

    private static List<Node> subst(List<Node> ns, Map<String, String> o) {
        List<Node> out = new ArrayList<>();
        for (Node n : ns) out.add(new Node(n.line, substText(n.text, o), subst(n.kids, o)));
        return out;
    }

    private static String substText(String t, Map<String, String> o) {
        Matcher m = OPTION_TAG.matcher(t);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String body = m.group(1);
            String rep = null;
            if (o.containsKey(body)) rep = o.get(body);
            else {
                String ex = body;
                for (String k : o.keySet()) ex = ex.replaceAll("(?<![A-Za-z0-9_])" + Pattern.quote(k) + "(?![A-Za-z0-9_])", Matcher.quoteReplacement(o.get(k)));
                rep = evalConst(ex);
            }
            if (rep != null && rep.contains("'") && !rep.startsWith("\"") && !insideQuotes(t, m.start())) rep = "\"" + rep + "\"";
            m.appendReplacement(sb, Matcher.quoteReplacement(rep != null ? rep : m.group(0)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static boolean insideQuotes(String t, int pos) {
        boolean q = false;
        for (int i = 0; i < pos && i < t.length(); i++) if (t.charAt(i) == '"' && (i == 0 || t.charAt(i - 1) != '\\')) q = !q;
        return q;
    }

    /** Evaluates simple constant arithmetic (+ - * / parentheses) in an option reference, or returns null. */
    private static String evalConst(String s) {
        try {
            double v = new Object() {
                int i;
                double parse() { double x = sum(); if (i != s.length()) throw new IllegalArgumentException(); return x; }
                void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
                double sum() { double x = prod(); while (true) { ws(); if (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-')) { char op = s.charAt(i++); double y = prod(); x = op == '+' ? x + y : x - y; } else return x; } }
                double prod() { double x = atom(); while (true) { ws(); if (i < s.length() && (s.charAt(i) == '*' || s.charAt(i) == '/')) { char op = s.charAt(i++); double y = atom(); x = op == '*' ? x * y : x / y; } else return x; } }
                double atom() { ws(); if (i < s.length() && s.charAt(i) == '(') { i++; double x = sum(); ws(); if (i >= s.length() || s.charAt(i++) != ')') throw new IllegalArgumentException(); return x; } if (i < s.length() && (s.charAt(i) == '-' || s.charAt(i) == '+')) { char c = s.charAt(i++); double x = atom(); return c == '-' ? -x : x; } int st = i; while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++; if (st == i) throw new IllegalArgumentException(); return Double.parseDouble(s.substring(st, i)); }
            }.parse();
            return v == Math.rint(v) && Math.abs(v) < 1e15 ? Long.toString((long) v) : Double.toString(v);
        } catch (RuntimeException e) { return null; }
    }

    private static String unquote(String s) { return s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"") ? s.substring(1, s.length() - 1) : s; }

    // ---- sections ----
    private void event(String rest, Node n) {
        // Pumpkin record 361: `on [uncancelled|cancelled|any|all] <event> [with priority <p>]`
        Matcher pm = Pattern.compile("^(?:(uncancelled|cancelled|any|all)\\s+)?(.+?)(?:\\s+with\\s+priority\\s+(lowest|low|normal|high|highest|monitor))?$", Pattern.CASE_INSENSITIVE).matcher(rest);
        String cancelFilter = null, priority = null;
        if (pm.matches()) { cancelFilter = pm.group(1); priority = pm.group(3); if (cancelFilter != null || priority != null) { String bare = pm.group(2); if (Syntax.matchEvent(bare) != null) rest = bare; else cancelFilter = priority = null; } }
        final String cf = cancelFilter == null ? null : cancelFilter.toLowerCase(Locale.ROOT);
        String candidate = Config.syntaxCorrectionMode.equals("auto") ? Syntax.autoCorrect("event", rest) : rest;
        List<Syntax.EvHit> hits = Syntax.matchEvents(candidate);
        if (hits.isEmpty()) {
            String hint = Config.syntaxCorrectionMode.equals("off") ? "" : Syntax.suggestions("event", rest, 2).stream().findFirst().map(v -> "; did you mean '" + v + "'?" ).orElse("");
            throw new SkriptException("Unknown event '" + rest + "'" + hint);
        }
        // Try every matching registration: a broad pattern such as `spawn[ of %entitytype%]` must not hide
        // `spawn of xp orb` just because it was registered first. The first one whose arguments/filter build wins.
        Syntax.EvHit h = null; Predicate<Ctx> built = null; SkriptException firstErr = null;
        for (Syntax.EvHit cand : hits) {
            try { Predicate<Ctx> f = cand.flt() == null ? null : cand.flt().make(args(cand.pat(), cand.groups())); h = cand; built = f; break; }
            catch (SkriptException e) { if (firstErr == null) firstErr = e; }
        }
        if (h == null) throw firstErr;
        Bus.Trigger t = new Bus.Trigger(h.name(), file);
        t.filter = built;
        if ("cancelled".equals(cf)) t.filter = PumpkinBatch11.and(t.filter, c -> c.cancelled);
        else if ("uncancelled".equals(cf)) t.filter = PumpkinBatch11.and(t.filter, c -> !c.cancelled);
        t.body = block(n.kids);
        Bus.add(t);
    }

    private void timer(String rest, Node n) {
        Matcher m = Pattern.compile("^(.+?)(?:\\s+in\\s+(.+))?$", Pattern.CASE_INSENSITIVE).matcher(rest);
        if (!m.matches()) throw new SkriptException("bad 'every' header");
        String unit = m.group(1).trim().toLowerCase(Locale.ROOT);
        if (unit.matches("tick|second|minute|hour|day")) m = Pattern.compile("^(.+?)(?:\\s+in\\s+(.+))?$").matcher("1 " + unit + (m.group(2) == null ? "" : " in " + m.group(2)));
        if (!m.matches()) throw new SkriptException("bad 'every' header");
        Object ts = expr(m.group(1), "timespan").one(new Ctx());
        long ticks = ts instanceof Types.Timespan t ? t.ticks() : (long) Types.toNum(ts);
        Expr world = m.group(2) == null ? null : expr(m.group(2), "world");
        Bus.Trigger t = new Bus.Trigger("every", file);
        t.body = block(n.kids);
        Bus.addTimer(new Bus.Timer(Math.max(1, ticks), t, world));
    }

    private void function(String head, Node n) {
        Matcher m = Pattern.compile("^function\\s+([\\w:.-]+)\\s*\\((.*?)\\)\\s*(?:::\\s*(.+))?$", Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(head);
        if (!m.matches()) throw new SkriptException("bad function header; expected: function name(arg: type, ...) [:: type]");
        Func f = new Func(m.group(1));
        f.script = file; f.returnType = m.group(3);
        if (!m.group(2).isBlank()) for (String part : splitCommas(m.group(2))) {
            Matcher pm = Pattern.compile("^\\s*(\\w+)\\s*:\\s*([\\w ]+?)\\s*(?:=\\s*(.+))?$").matcher(part);
            if (!pm.matches()) throw new SkriptException("bad parameter '" + part.trim() + "'");
            f.pnames.add(pm.group(1)); f.ptypes.add(pm.group(2).trim().toLowerCase(Locale.ROOT));
            f.defaults.add(pm.group(3) == null ? null : expr(pm.group(3), pm.group(2)));
        }
        String namespace = Bus.META.getOrDefault(file, Map.of()).getOrDefault("namespace", "").trim();
        String registryName = namespace.isEmpty() ? f.name : namespace + "::" + f.name;
        Bus.FUNCS.put(registryName.toLowerCase(Locale.ROOT), f); // register before body so recursion parses
        f.body = block(n.kids);
    }

    private void command(String head, Node n) {
        Matcher m = Pattern.compile("^/?(\\S+)\\s*(.*)$").matcher(head);
        if (!m.matches()) throw new SkriptException("bad command header");
        Bus.SkCommand c = new Bus.SkCommand();
        c.name = m.group(1).toLowerCase(Locale.ROOT); c.script = file;
        Matcher am = ARGSPEC.matcher(m.group(2));
        while (am.find()) {
            Bus.ArgSpec a = new Bus.ArgSpec();
            String spec = am.group(2); int eq = spec.indexOf('=');
            if (eq >= 0) { a.def = unquote(spec.substring(eq + 1).trim()); spec = spec.substring(0, eq).trim(); }
            a.type = spec; a.optional = am.group(1) != null || a.def != null;
            c.args.add(a);
        }
        for (Node k : n.kids) {
            String t = k.text, lt = t.toLowerCase(Locale.ROOT);
            if (lt.equals("trigger:")) {
                if (k.kids.isEmpty()) throw new SkriptException("line " + k.line + ": Empty configuration section! You might want to indent one or more of the subsequent lines to make them belong to this section or remove the colon at the end of the line if you don't want this line to start a section.");
                c.body = block(k.kids); continue;
            }
            int i = t.indexOf(':');
            if (i < 0) throw new SkriptException("line " + k.line + ": '" + t + "' is not an entry (like 'name: value')");
            String key = t.substring(0, i).trim().toLowerCase(Locale.ROOT), val = unquote(t.substring(i + 1).trim());
            switch (key) {
                case "permission" -> c.permission = val;
                case "permission message" -> c.permMessage = val;
                case "usage" -> c.usage = val;
                case "description" -> c.description = val;
                case "executable by" -> c.executableBy = val.toLowerCase(Locale.ROOT);
                case "cooldown" -> { Types.Timespan ts = Types.timespan(val); if (ts == null) throw new SkriptException("bad cooldown '" + val + "'"); c.cooldownTicks = ts.ticks(); }
                case "cooldown message" -> c.cooldownMessage = val;
                case "cooldown bypass" -> c.cooldownBypass = val;
                case "aliases" -> { for (String a : val.split(",")) { a = a.trim(); if (a.startsWith("/")) a = a.substring(1); if (!a.isEmpty()) c.aliases.add(a.toLowerCase(Locale.ROOT)); } }
                default -> throw new SkriptException("line " + k.line + ": unknown command option '" + key + "'");
            }
        }
        if (c.body == null) throw new SkriptException("command has no 'trigger:' section");
        Bus.COMMANDS.put(c.name, c);
        for (String a : c.aliases) Bus.COMMANDS.put(a, c);
    }

    // =====================================================================
    //  statements
    // =====================================================================
    /** Compiles the indented child statements of a section node. */
    public Block compileKids(Node n) { return block(n.kids); }
    /** Compiles a speculative line and throws on error even while a script load collects errors. */
    public Block blockStrict(List<Node> ns) {
        boolean old = collectErrors; collectErrors = false;
        try { return block(ns); } finally { collectErrors = old; }
    }

    public Block block(List<Node> ns) {
        List<Block.Stmt> out = new ArrayList<>();
        for (int i = 0; i < ns.size(); i++) {
            Node n = ns.get(i);
            try { i = stmt(ns, i, out); }
            catch (SkriptException e) {
                if (collectErrors) { addError(n.line, e.getMessage()); continue; }
                throw new SkriptException(e.getMessage().startsWith("line ") ? e.getMessage() : "line " + n.line + ": " + e.getMessage());
            }
        }
        return new Block(out);
    }

    private Block.Stmt loopSection(String keyVar, String valVar, String src, Node n) {
        Expr source = expr(src.trim(), "object");
        Expr kv = keyVar == null ? null : expr(keyVar.trim(), "object"), vv = valVar == null ? null : expr(valVar.trim(), "object");
        for (Expr e : new Expr[]{kv, vv}) if (e != null && !e.changeable()) throw new SkriptException("The loop variable must be a variable");
        Block body = block(n.kids());
        Block.Stmt assign = (c, nx) -> {
            if (kv != null) kv.change(c, Expr.Mode.SET, Types.list(c.ev.get("loop-index")));
            if (vv != null) vv.change(c, Expr.Mode.SET, Types.list(c.ev.get("loop-value")));
            nx.run();
        };
        return Block.loop(source, new Block(List.of(assign, (c, nx) -> body.run(c, nx))));
    }
    private static boolean starts(String t, String p) { return t.regionMatches(true, 0, p, 0, p.length()); }

    private int stmt(List<Node> ns, int i, List<Block.Stmt> out) {
        Node n = ns.get(i);
        String t = n.text, lt = t.toLowerCase(Locale.ROOT);
        boolean section = t.endsWith(":");
        String body = section ? t.substring(0, t.length() - 1).trim() : t;

        if (section && SwitchCaseSyntax.section(this, n, body, out)) return i;
        if (section && TaskSections.section(this, n, body, out)) return i;
        if (section && BodySections.section(this, n, body, out)) return i;
        if (section && EntrySections.section(this, n, body, out)) return i;
        if (section && PumpkinBatch11.section(this, n, body, out)) return i;
        if (section && body.equalsIgnoreCase("try")) return Batch3Engine.tryCatch(this, ns, i, out);
        if (starts(lt, "if ") && section) {
            List<Predicate<Ctx>> conds = new ArrayList<>(); List<Block> blocks = new ArrayList<>(); Block els = null;
            if (lt.equals("if any:") || lt.equals("if all:")) {
                if (n.kids.isEmpty()) throw new SkriptException("'" + body + "' needs at least one condition below it");
                if (i + 1 >= ns.size() || !ns.get(i + 1).text.equalsIgnoreCase("then:"))
                    throw new SkriptException("'" + body + "' must be followed by a 'then:' block");
                List<Predicate<Ctx>> subs = new ArrayList<>();
                for (Node k : n.kids) {
                    try { subs.add(cond(k.text)); }
                    catch (SkriptException e) { throw new SkriptException("line " + k.line + ": " + e.getMessage()); }
                }
                final boolean any = lt.equals("if any:");
                conds.add(c -> { for (Predicate<Ctx> p : subs) { boolean r = p.test(c); if (any && r) return true; if (!any && !r) return false; } return !any; });
                blocks.add(block(ns.get(i + 1).kids)); i++;
            } else { conds.add(cond(body.substring(3))); blocks.add(block(n.kids)); }
            while (i + 1 < ns.size()) {
                Node nx = ns.get(i + 1); String nl = nx.text.toLowerCase(Locale.ROOT);
                if (starts(nl, "else if ") && nl.endsWith(":")) {
                    conds.add(cond(nx.text.substring(8, nx.text.length() - 1))); blocks.add(block(nx.kids)); i++;
                } else if (nl.equals("else:")) { els = block(nx.kids); i++; break; }
                else break;
            }
            out.add(Block.ifChain(conds, blocks, els));
            return i;
        }
        if (starts(lt, "else") && section) throw new SkriptException("'else' without a matching 'if'");
        if (section && (starts(lt, "for each ") || starts(lt, "for ") || starts(lt, "loop "))) {
            Matcher fb = Pattern.compile("^(?:for each|for|loop)\\s+(?:key|index)\\s+(\\{[^}]+\\}|[A-Za-z_][\\w-]*)\\s*(?:,|\\s+and)\\s*(?:value\\s+)?(\\{[^}]+\\}|[A-Za-z_][\\w-]*)\\s+in\\s+(.+)$", Pattern.CASE_INSENSITIVE).matcher(body);
            Matcher fk = Pattern.compile("^(?:for each|for|loop)\\s+(?:key|index)\\s+(\\{[^}]+\\}|[A-Za-z_][\\w-]*)\\s+in\\s+(.+)$", Pattern.CASE_INSENSITIVE).matcher(body);
            Matcher fv = Pattern.compile("^(?:for each|for|loop)\\s+(?:value\\s+)?(\\{[^}]+\\}|[A-Za-z_][\\w-]*)\\s+in\\s+(.+)$", Pattern.CASE_INSENSITIVE).matcher(body);
            try {
                if (fb.matches()) { out.add(loopSection(fb.group(1), fb.group(2), fb.group(3), n)); return i; }
                if (fk.matches()) { out.add(loopSection(fk.group(1), null, fk.group(2), n)); return i; }
                if (fv.matches()) { out.add(loopSection(null, fv.group(1), fv.group(2), n)); return i; }
            } catch (SkriptException e) {
                // `loop blocks in radius 2 of player:` looks like `loop <var> in <expr>` but the left side is the loop source.
                if (!String.valueOf(e.getMessage()).contains("loop variable must be a variable")) throw e;
            }
        }
        if (starts(lt, "loop ") && section) {
            String src = body.substring(5).trim();
            Matcher times = Pattern.compile("^(.+?)\\s+times$", Pattern.CASE_INSENSITIVE).matcher(src);
            Expr e;
            if (times.matches()) { Expr cnt = expr(times.group(1), "number"); e = c -> { List<Object> r = new ArrayList<>(); int k = (int) Types.toNum(cnt.one(c)); for (int x = 1; x <= k; x++) r.add((double) x); return r; }; }
            else e = expr(src, "object");
            out.add(Block.loop(e, block(n.kids)));
            return i;
        }
        if (starts(lt, "while ") && section) { out.add(Block.whileLoop(cond(body.substring(6)), block(n.kids))); return i; }
        if (section) throw new SkriptException("'" + body + "' can't have an indented block");

        if (starts(lt, "wait ")) { String ws = t.substring(5).trim(); if (ws.toLowerCase().startsWith("for ")) ws = ws.substring(4).trim(); out.add(Block.waitFor(expr(ws, "timespan"))); return i; }
        if (lt.equals("stop") || lt.equals("stop trigger") || lt.equals("stop the trigger")) {
            out.add((c, nx) -> { c.stopped = true; }); return i;
        }
        if (lt.equals("continue") || lt.equals("continue loop") || lt.equals("continue the loop")) { out.add((c, nx) -> { c.cont = true; nx.run(); }); return i; }
        if (lt.equals("stop loop") || lt.equals("stop the loop") || lt.equals("break") || lt.equals("break loop")) { out.add((c, nx) -> { c.brk = true; nx.run(); }); return i; }
        if (lt.equals("cancel event") || lt.equals("cancel the event")) { out.add((c, nx) -> { c.cancelled = true; nx.run(); }); return i; }
        if (lt.equals("uncancel event") || lt.equals("uncancel the event")) { out.add((c, nx) -> { c.cancelled = false; nx.run(); }); return i; }
        if (lt.matches("exit (the |this |all )?loops?")) { out.add((c, nx) -> { c.brk = true; nx.run(); }); return i; }
        Matcher ex = Pattern.compile("^exit(?:\\s+(\\d+))?(?:\\s+sections?)?(?:\\s+the\\s+loop)?$", Pattern.CASE_INSENSITIVE).matcher(t);
        if (ex.matches()) { int cnt = ex.group(1) == null ? 1 : Integer.parseInt(ex.group(1)); out.add((c, nx) -> { c.exit = cnt; nx.run(); }); return i; }
        if (starts(lt, "return ")) { Expr r = valueOrCondition(t.substring(7)); out.add((c, nx) -> { c.ret = r.all(c); c.stopped = true; }); return i; }

        if (PumpkinBatch11.statement(this, n, t, out)) return i;

        // function call as statement
        Matcher cm = CALL.matcher(t);
        if (cm.matches()) {
            Expr call = expr(t, "object");
            if (call instanceof Exprs.Call functionCall) out.add(functionCall::statement);
            else out.add((c, nx) -> { call.all(c); nx.run(); });
            return i;
        }

        String effectText = Config.syntaxCorrectionMode.equals("auto") ? Syntax.autoCorrect("effect", t) : t;
        List<Syntax.Hit<Syntax.Eff>> hits = Syntax.matchEffects(effectText);
        if (hits.isEmpty()) {
            // Skript allows a bare condition as a statement: stop the trigger/event when it is false.
            try {
                Predicate<Ctx> bareCond = cond(t);
                out.add((c, nx) -> { if (!bareCond.test(c)) { c.stopped = true; return; } nx.run(); });
                return i;
            } catch (SkriptException ignored) { /* not a condition either */ }

            String hint = Config.syntaxCorrectionMode.equals("off") ? "" : Syntax.suggestions("effect", t, 2).stream().findFirst().map(v -> "; closest pattern: '" + v + "'" ).orElse("");
            throw new SkriptException("Can't understand this effect: " + t + hint);
        }
        List<Syntax.Eff> effs = new ArrayList<>(); List<Expr[]> effArgs = new ArrayList<>(); SkriptException firstErr = null;
        for (Syntax.Hit<Syntax.Eff> h : hits) {
            try { EffCand cnd = new EffCand(h.fn(), argsLenient(h.pat(), h.groups(), effectText)); effs.add(cnd.eff); effArgs.add(cnd.args); }
            catch (SkriptException e) { if (firstErr == null) firstErr = e; }
        }
        { var tr = Syntax.trace; if (tr != null && !effs.isEmpty()) tr.accept("F|" + effectText); }
        if (effs.isEmpty()) {
            // A spurious effect pattern can match a condition line (for example `message contains "a" or "b"`)
            // and fail to parse its arguments. Before reporting that, read the line as a bare condition.
            try {
                Predicate<Ctx> bareCond = cond(t);
                out.add((c, nx) -> { if (!bareCond.test(c)) { c.stopped = true; return; } nx.run(); });
                return i;
            } catch (SkriptException ignored) { /* not a condition either */ }

            throw firstErr;
        }
        final String matchedSource = effectText;
        out.add((c, nx) -> {
            SkriptException firstThrown = null; boolean ran = false;
            for (int k = 0; k < effs.size(); k++) {
                try { effs.get(k).run(c, effArgs.get(k), matchedSource); ran = true; break; }
                catch (SkriptException e) { if (firstThrown == null) firstThrown = e; }
            }
            if (!ran && firstThrown != null) throw new SkriptException(file + ", line " + n.line + ": " + firstThrown.getMessage());
            nx.run();
        });
        return i;
    }

    // =====================================================================
    //  conditions
    // =====================================================================
    private static final String[][] NEG = {
            {" is not ", " is "}, {" isn't ", " is "}, {" are not ", " are "}, {" aren't ", " are "},
            {" does not have ", " has "}, {" doesn't have ", " has "}, {" do not have ", " has "}, {" don't have ", " has "},
            {" does not contain ", " contains "}, {" doesn't contain ", " contains "},
            {" does not start with ", " starts with "}, {" doesn't start with ", " starts with "},
            {" does not end with ", " ends with "}, {" doesn't end with ", " ends with "},
            {" does not match ", " matches "}, {" doesn't match ", " matches "},
            {" cannot ", " can "}, {" can't ", " can "}, {" can not ", " can "}
    };

    public Predicate<Ctx> cond(String s) {
        s = s.trim();
        if (s.startsWith("(") && s.endsWith(")") && outerParens(s)) return cond(s.substring(1, s.length() - 1));
        // `a is 1 or b is 2`: a catch-all pattern (`%objects% is %objects%`) would read the whole line as one comparison against the list `1 or b is 2`.
        // So first try splitting at a top-level " or " / " and " where BOTH sides are real conditions (never a bare value, so `x contains 1 and 2` stays one condition).
        Predicate<Ctx> split = splitOnConjunction(s);
        if (split != null) return split;
        Predicate<Ctx> p = tryCond(s);
        if (p != null) return p;
        // split on top-level " or " first (lowest precedence), then " and "; retry other split points on failure
        for (String conj : new String[]{" or ", " and "}) {
            for (int i = 0; i < s.length(); i++) {
                if (s.regionMatches(true, i, conj, 0, conj.length()) && depth0(s, i)) {
                    try {
                        Predicate<Ctx> l = cond(s.substring(0, i)), r = cond(s.substring(i + conj.length()));
                        return conj.equals(" or ") ? c -> l.test(c) || r.test(c) : c -> l.test(c) && r.test(c);
                    } catch (SkriptException ignored) { /* try next split point */ }
                }
            }
        }
        if (starts(s, "not ")) return cond(s.substring(4)).negate();
        // Only boolean-ish bare values (for example `{_flag}` or `true`) are valid conditions. Parsing as
        // "object" would accept any unresolved line (such as an unknown effect) as a string literal,
        // which then evaluated as false and silently stopped the trigger. Do not run every expression
        // pattern on arbitrary long text: some patterns backtrack badly on unknown statements.
        String t = s.trim();
        if (t.equalsIgnoreCase("true")) return c -> true;
        if (t.equalsIgnoreCase("false")) return c -> false;
        Expr bare = null;
        if (t.startsWith("{") && t.endsWith("}") && braceBalanced(t)) {
            try { bare = var(t); } catch (SkriptException ignored) { }
        } else if (t.length() <= 64 && !looksLikeConditionStatement(t)) {
            try { bare = tryExpr(t, "boolean"); } catch (SkriptException ignored) { }
        }
        if (bare != null) { final Expr be = bare; return c -> Boolean.TRUE.equals(be.one(c)); }
        throw new SkriptException("Can't understand this condition: " + s);
    }

    /** Text that uses condition words must be parsed by a condition pattern; do not pass it to expression patterns as a bare value. */
    private static boolean looksLikeConditionStatement(String t) {
        String low = " " + t.toLowerCase(Locale.ROOT) + " ";
        for (String w : new String[]{" doesn't ", " don't ", " does not ", " do not ", " has ", " have ", " contains ", " contain ", " cannot ", " can not "})
            if (low.contains(w)) return true;
        return false;
    }

    private Predicate<Ctx> splitOnConjunction(String s) {
        for (String conj : new String[]{" or ", " and "}) {
            for (int i = 0; i < s.length(); i++) {
                if (!(s.regionMatches(true, i, conj, 0, conj.length()) && depth0(s, i))) continue;
                Predicate<Ctx> l = strictCond(s.substring(0, i).trim()), r = l == null ? null : strictCond(s.substring(i + conj.length()).trim());
                if (l != null && r != null) return conj.equals(" or ") ? c -> l.test(c) || r.test(c) : c -> l.test(c) && r.test(c);
            }
        }
        return null;
    }
    /** A condition built only from registered condition patterns (or a conjunction of them); null when the text would need the bare-value fallback. */
    private Predicate<Ctx> strictCond(String s) {
        if (s.isEmpty()) return null;
        Predicate<Ctx> split = splitOnConjunction(s);
        if (split != null) return split;
        try { return tryCond(s); } catch (SkriptException e) { return null; }
    }

    private Predicate<Ctx> tryCond(String s) {
        if (starts(s, "not ")) { Predicate<Ctx> p = tryCond(s.substring(4).trim()); return p == null ? null : p.negate(); }
        if (s.startsWith("(") && s.endsWith(")") && outerParens(s)) return tryCond(s.substring(1, s.length() - 1).trim());
        String[] directSrc = new String[1];
        Predicate<Ctx> d = direct(s, directSrc);
        // A catch-all such as `%blocks% is %itemtype%` can accept "1 is not 2" with "not 2" as its right-hand side. If the winning pattern has no negation
        // of its own but the text does, read the negation first (positive reading, then negate) and only fall back to the direct match.
        if (d != null && directSrc[0] != null && NEG_WORDS.matcher(s).find() && !NEG_WORDS.matcher(directSrc[0]).find()) {
            for (String[] n : NEG) {
                int i = indexOfTop(s.toLowerCase(Locale.ROOT), n[0], 0);
                if (i < 0) continue;
                Predicate<Ctx> p = direct(s.substring(0, i) + n[1] + s.substring(i + n[0].length()));
                if (p != null) return p.negate();
            }
        }
        if (d != null) return d;
        for (String[] n : NEG) {
            int i = indexOfTop(s.toLowerCase(Locale.ROOT), n[0], 0);
            if (i < 0) continue;
            Predicate<Ctx> p = direct(s.substring(0, i) + n[1] + s.substring(i + n[0].length()));
            if (p != null) return p.negate();
        }
        // "x != y"
        int ne = indexOfTop(s, " != ", 0);
        if (ne > 0) { Predicate<Ctx> p = direct(s.substring(0, ne) + " = " + s.substring(ne + 4)); if (p != null) return p.negate(); }
        return null;
    }

    private static final java.util.regex.Pattern NEG_WORDS = java.util.regex.Pattern.compile("(?i)\\b(isn't|is not|aren't|are not|doesn't|does not|do not|don't|can't|cannot|can not|won't|will not|hasn't|has not|haven't|have not)\\b");
    private Predicate<Ctx> direct(String s) { return direct(s, null); }
    private Predicate<Ctx> direct(String s, String[] winner) {
        List<Syntax.Cond> fns = new ArrayList<>(); List<Expr[]> fargs = new ArrayList<>();
        for (Syntax.Hit<Syntax.Cond> h : Syntax.matchConds(s)) {
            Expr[] a;
            try { a = argsLenient(h.pat(), h.groups(), s); }
            catch (SkriptException e) { continue; }   // this reading didn't parse; try the next pattern
            fns.add(h.fn()); fargs.add(a);
            { var tr = Syntax.trace; if (tr != null) tr.accept("C|" + h.pat().src); }
            if (winner != null) winner[0] = h.pat().src;
        }
        if (fns.isEmpty()) return null;
        return c -> {
            SkriptException firstThrown = null;
            for (int k = 0; k < fns.size(); k++) {
                try { return fns.get(k).test(c, fargs.get(k), s); }
                catch (SkriptException e) { if (firstThrown == null) firstThrown = e; }
            }
            throw firstThrown;
        };
    }

    // =====================================================================
    //  expressions
    // =====================================================================
    public Expr[] args(Pat pat, String[] g) {
        Expr[] a = new Expr[g.length];
        for (int i = 0; i < g.length; i++) if (g[i] != null) a[i] = expr(g[i], pat.types.get(i));
        return a;
    }

    /** Parses arguments; when the lazy placeholder split does not parse, retries the same line with greedy placeholders. */
    private Expr[] argsLenient(Pat pat, String[] g, String source) {
        try { return args(pat, g); }
        catch (SkriptException first) {
            // Greedy reading is only safe (and fast) on patterns with a few placeholders; on long
            // patterns with many optional groups it backtracks exponentially.
            if (source != null && pat.types.size() <= 8) {
                String[] alt = pat.matchGreedy(source);
                if (alt != null && !java.util.Arrays.equals(alt, g)) {
                    try { return args(pat, alt); } catch (SkriptException ignored) { }
                }
            }
            throw first;
        }
    }

    public Expr expr(String s, String type) {
        Expr e = tryExpr(s.trim(), type == null ? "object" : type);
        if (e == null) throw new SkriptException("Can't understand this expression: '" + s.trim() + "'");
        return e;
    }

    Expr tryExpr(String s, String type) {
        if (s.isEmpty()) return null;
        if (starts(s, "the ")) s = s.substring(4).trim();
        Types.Timespan ts = Types.timespan(s);
        if (ts != null) return Expr.constant(ts);
        if (type != null && type.contains("*")) {
            String tsx = s.trim();
            if (tsx.length() >= 2 && tsx.startsWith("\"") && tsx.endsWith("\"")) return Expr.constant(tsx.substring(1, tsx.length() - 1).replace("\"\"", "\""));
            if (tsx.startsWith("{") && tsx.endsWith("}") && braceBalanced(tsx)) return var(tsx);
            Object raw = Types.resolve(type, tsx);
            return raw == null ? null : Expr.constant(raw);
        }

        // A bare literal that resolves to the requested type wins over broad expression patterns.
        // Example: `spawn cow at ...` must read `cow` as an entity type in the %entitytype% slot,
        // not as the catch-all "all cows" entity-list expression.
        // Entity-type slots always read their text as a type, even when it is also an event value name:
        // `on death of player` must filter by the player entity type, not by the event's `player`.
        if (type != null && typedLiteralFirst(type) && (Exprs.eventKey(s) == null || isEntityTypeSlot(type))) {
            Object lit = literalValue(type, s);
            if (lit != null) return Expr.constant(lit);
        }

        Expr r = registered(s, true);
        if (r != null) return r;

        if (indexOfTop(s, " if ", 0) > 0) { Matcher om = Pattern.compile(",?\\s+otherwise\\s+", Pattern.CASE_INSENSITIVE).matcher(s); if (om.find()) s = om.replaceFirst(" else "); }
        // A compound expression with a trailing value list (`item named ... with lore "a" and "b"`) owns its
        // top-level ` and ` list as its last argument, so try it before splitting the whole text into a list.
        for (Syntax.Hit<Syntax.Fac> h : Syntax.matchExprs(s, false)) {
            String ps = h.pat().src.toLowerCase(Locale.ROOT);
            if (!(ps.contains("with") && (ps.endsWith("%objects%") || ps.endsWith("%strings%")))) continue;
            try {
                Expr made = h.fn().make(argsLenient(h.pat(), h.groups(), s), s);
                if (made != null) { var tr = Syntax.trace; if (tr != null) tr.accept("W|" + h.pat().src + " <= " + s); return made; }
            } catch (SkriptException ignored) { /* try next */ }
        }
        List<String> parts = splitList(s);
        if (parts.size() > 1) {
            // `join "a", "b" with ", "`: a keyword pattern with a trailing argument owns the comma list before that argument
            for (Syntax.Hit<Syntax.Fac> h : Syntax.matchExprs(s, false)) {
                if (h.pat().types.size() < 2 || h.groups().length < 2 || h.groups()[0] == null || splitList(h.groups()[0]).size() < 2) continue;
                try {
                    Expr made = h.fn().make(argsLenient(h.pat(), h.groups(), s));
                    if (made != null) return made;
                }
                catch (SkriptException ignored) { /* fall back to plain list splitting */ }
            }
            List<Expr> es = new ArrayList<>();
            for (String p : parts) es.add(expr(p, type));
            return new Exprs.ListE(es);
        }
        int ti = indexOfTop(s, " if ", 0);
        if (ti > 0) {
            int ei = indexOfTop(s, " else ", ti + 4);
            if (ei > ti) {
                try {
                    Expr a = tryExpr(s.substring(0, ti).trim(), type), b = tryExpr(s.substring(ei + 6).trim(), type);
                    if (a != null && b != null) {
                        final Predicate<Ctx> pc = cond(s.substring(ti + 4, ei));
                        return new Expr() {
                            public boolean isList() { return a.isList() || b.isList(); }
                            public List<Object> all(Ctx c) { return pc.test(c) ? a.all(c) : b.all(c); }
                        };
                    }
                } catch (SkriptException ignored) { /* not a ternary; fall through */ }
            }
        }
        Expr hof = PumpkinBatch13.higherOrder(this, s);
        if (hof != null) return hof;
        int wi = indexOfTop(s, " where ", 0);
        // `text where "x" is replaced with "y"` is a registered text expression, not a filter
        if (wi > 0 && s.substring(wi + 7).matches("(?is).*\\s(is|are) replaced with\\s.*")) wi = -1;
        if (wi > 0) {
            Expr src = tryExpr(s.substring(0, wi).trim(), type);
            String rhs = s.substring(wi + 7).trim();
            if ((rhs.startsWith("[") && rhs.endsWith("]")) || (rhs.startsWith("(") && rhs.endsWith(")") && rhs.length() > 2)) rhs = PumpkinBatch13.lambda(rhs.substring(1, rhs.length() - 1));
            if (src != null) {
                final Predicate<Ctx> pred = cond(rhs);
                return new Expr() {
                    public boolean isList() { return true; }
                    public List<Object> all(Ctx c) {
                        List<Object> out = new ArrayList<>(); Object prev = c.ev.get("input");
                        for (Object o : src.all(c)) { c.ev.put("input", o); if (pred.test(c)) out.add(o); }
                        if (prev == null) c.ev.remove("input"); else c.ev.put("input", prev);
                        return out;
                    }
                };
            }
        }
        // precedence tiers, loosest first: + -  <  * / // mod  <  ^   (left-associative except ^)
        final String[][] tierOps = {{" + ", " - "}, {" * ", " / ", " // ", " mod ", " % "}, {" ^ "}};
        final char[][] tierCodes = {{'+', '-'}, {'*', '/', 'f', 'm', 'm'}, {'^'}};
        for (int t = 0; t < tierOps.length; t++) {
            List<int[]> cands = new ArrayList<>();
            for (int o = 0; o < tierOps[t].length; o++) {
                int from = 0;
                while (true) { int p = indexOfTop(s, tierOps[t][o], from); if (p < 0) break; if (p > 0) cands.add(new int[]{p, o}); from = p + 1; }
            }
            final boolean rightAssoc = t == 2;
            cands.sort((x, y) -> rightAssoc ? Integer.compare(x[0], y[0]) : Integer.compare(y[0], x[0]));
            for (int[] cd : cands) {
                String op = tierOps[t][cd[1]];
                Expr l = tryExpr(s.substring(0, cd[0]).trim(), type), rr = tryExpr(s.substring(cd[0] + op.length()).trim(), type);
                if (l != null && rr != null) return new Exprs.Arith(tierCodes[t][cd[1]], l, rr);
            }
        }
        if (s.startsWith("(") && s.endsWith(")") && outerParens(s)) return tryExpr(s.substring(1, s.length() - 1).trim(), type);
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"") && closesAtEnd(s)) return str(s.substring(1, s.length() - 1));
        if (NUM.matcher(s).matches()) return Expr.constant(Double.parseDouble(s));
        String ls = s.toLowerCase(Locale.ROOT);
        if (ls.equals("true") || ls.equals("yes")) return Expr.constant(true);
        if (ls.equals("false") || ls.equals("no")) return Expr.constant(false);
        if (s.startsWith("{") && s.endsWith("}") && braceBalanced(s)) return var(s);
        Matcher cm = CALL.matcher(s);
        if (cm.matches()) {
            List<Expr> as = new ArrayList<>();
            if (!cm.group(2).isBlank()) for (String p : splitCommas(cm.group(2))) as.add(expr(p, "object"));
            return new Exprs.Call(cm.group(1), as);
        }
        Expr first = prop(s, true);
        if (first != null) { var tr = Syntax.trace; if (tr != null) tr.accept("P|priority prop <= " + s); Expr alt = registered(s, false); return alt == null ? first : new Exprs.PropFirst(first, alt); }
        // A property such as `x of location of player` must not be swallowed by a broad registered pattern
        // (for example the NBT tag lookup `%string% of %nbtcompound%`). Try the property first and fall back to
        // the registered expression at runtime when the property has no value for the target.
        r = registered(s, false);
        Expr p = prop(s, false);
        if (p != null) return r == null ? p : new Exprs.PropFirst(p, r);
        if (r != null) return r;
        String key = Exprs.eventKey(s);
        if (key != null) { var tr = Syntax.trace; if (tr != null) tr.accept("K|" + key + " <= " + s); return new Exprs.Ev(key); }
        // Skript reads an unquoted single word in a text slot as text (for example option values used
        // without quotes: `player has permission {@perm}` becomes `... permission some.node.name`).
        if (type != null && isTextType(type) && s.matches("[A-Za-z0-9_.:/+-]+")) { var tr = Syntax.trace; if (tr != null) tr.accept("T|" + type + " <= " + s); return Expr.constant(s); }
        if (s.length() > 1 && s.charAt(0) == '-' && !Character.isWhitespace(s.charAt(1))) {
            Expr inner = tryExpr(s.substring(1).trim(), type);
            if (inner != null) return new Exprs.Arith('-', Expr.constant(0.0), inner);
        }
        if (starts(s, "whether ") || starts(s, "if ")) {
            Predicate<Ctx> wc = tryCond(s.substring(s.indexOf(' ') + 1).trim());
            if (wc != null) return c -> List.of(wc.test(c));
        }
        if (s.startsWith("(") && s.endsWith(")") && outerParens(s)) {
            Predicate<Ctx> pc2 = tryCond(s.substring(1, s.length() - 1).trim());
            if (pc2 != null) return c -> List.of(pc2.test(c));
        }
        // Operators without spaces (`{_a}/{_b}`, `2*3`, `x^2`) are tried before a catch-all text resolver, so a
        // complex expression in a generic %objects% slot is read as math, not as one long text literal.
        Expr ns = noSpaceArith(s, type);
        if (ns != null) return ns;
        Object lit = literalValue(type, s);
        if (lit != null) return Expr.constant(lit);
        return null;
    }

    private static boolean isEntityTypeSlot(String type) {
        for (String t : type.split("/")) {
            String n = Types.norm(t);
            if (n.equals("entitytype") || n.equals("entitytypes") || n.equals("entitydata") || n.equals("entitydatas") || n.equals("minecraftentitytypes")) return true;
        }
        return false;
    }

    private static boolean isTextType(String type) {
        for (String t : type.split("/")) {
            String n = Types.norm(t);
            if (n.equals("string") || n.equals("strings") || n.equals("text") || n.equals("texts")) return true;
        }
        return false;
    }

    private static boolean typedLiteralFirst(String type) {
        // Generic value/list slots (objects, strings, numbers, ...) must keep normal expression parsing:
        // literal-first there would let a comma list or generic resolver swallow patterns like `location ... at x, y, z`.
        for (String t : type.split("/")) {
            String n = Types.norm(t);
            if (n.equals("object") || n.equals("objects") || n.equals("~object") || n.equals("~objects")
                    || n.equals("string") || n.equals("strings") || n.equals("number") || n.equals("numbers")
                    || n.equals("boolean") || n.equals("booleans") || n.equals("text") || n.equals("texts")) continue;
            return true;
        }
        return false;
    }

    /** Resolves a bare word/phrase for a typed slot; accepts a/an articles like Skript does (`spawn a cow`). */
    private static Object literalValue(String type, String s) {
        if (type == null) return null;
        if (s.startsWith("{") && s.endsWith("}")) return null;
        Object lit = Types.resolve(type, s);
        if (lit == null) {
            String low = s.toLowerCase(java.util.Locale.ROOT);
            if (low.startsWith("a ")) lit = Types.resolve(type, s.substring(2).trim());
            else if (low.startsWith("an ")) lit = Types.resolve(type, s.substring(3).trim());
        }
        var tr = Syntax.trace; if (tr != null && lit != null) tr.accept("L|" + type + " <= " + s + " => " + lit.getClass().getSimpleName() + ":" + Types.str(lit));
        return lit;
    }

    /** A value expression, or (for `return a > b`, `return x is set`) a condition evaluated to true/false. */
    private Expr valueOrCondition(String s) {
        Expr e = tryExpr(s.trim(), "object");
        if (e != null) return e;
        Predicate<Ctx> p = tryCond(s.trim());
        if (p != null) return c -> List.of(p.test(c));
        return expr(s, "object");   // throws the usual "Can't understand this expression"
    }

    /** `1/3`, `{_a}+{_b}`, `2*3`, `x^2`: operators written without surrounding spaces (last resort, after every other reading failed). */
    private Expr noSpaceArith(String s, String type) {
        final String[][] ops = {{"+", "-"}, {"*", "/"}, {"^"}};
        final char[][] codes = {{'+', '-'}, {'*', '/'}, {'^'}};
        for (int t = 0; t < ops.length; t++) {
            List<int[]> cands = new ArrayList<>();
            for (int o = 0; o < ops[t].length; o++) {
                int from = 0;
                while (true) {
                    int p = indexOfTop(s, ops[t][o], from);
                    if (p < 0) break;
                    from = p + 1;
                    if (p == 0 || p == s.length() - 1) continue;
                    char op = ops[t][o].charAt(0);
                    if (op == '/' && (s.charAt(p - 1) == '/' || s.charAt(p + 1) == '/')) continue;
                    if (op == '+' || op == '-') {
                        String left = s.substring(0, p).trim();
                        if (left.isEmpty()) continue;
                        char lc = left.charAt(left.length() - 1);
                        if (!(lc == '}' || lc == ')' || lc == '"' || Character.isDigit(lc))) continue;
                    }
                    cands.add(new int[]{p, o});
                }
            }
            final boolean rightAssoc = t == 2;
            cands.sort((x, y) -> rightAssoc ? Integer.compare(x[0], y[0]) : Integer.compare(y[0], x[0]));
            for (int[] cd : cands) {
                Expr l = tryExpr(s.substring(0, cd[0]).trim(), type), rr = tryExpr(s.substring(cd[0] + 1).trim(), type);
                if (l != null && rr != null) return new Exprs.Arith(codes[t][cd[1]], l, rr);
            }
        }
        return null;
    }

    private Expr registered(String s, boolean conj) {
        for (Syntax.Hit<Syntax.Fac> h : Syntax.matchExprs(s, conj)) {
            Expr[] a;
            try { a = argsLenient(h.pat(), h.groups(), s); } catch (SkriptException e) { continue; }
            Expr made = h.fn().make(a, s);
            if (s.contains("'s drops")) System.out.println("[DBG drops] pat=" + h.pat().src + " made=" + (made != null) + " args=" + java.util.Arrays.toString(h.groups()));
            if (made != null) { var tr = Syntax.trace; if (tr != null) tr.accept("E|" + h.pat().src + " <= " + s); return made; }
        }
        return null;
    }

    private Expr prop(String s, boolean onlyPriority) {
        int from = 0;
        while (true) {
            int i = indexOfTop(s, " of ", from);
            if (i < 0) break;
            Props.Def d = Props.find(s.substring(0, i));
            if (d != null && (!onlyPriority || Props.isPriority(s.substring(0, i)))) { Expr t = tryExpr(s.substring(i + 4).trim(), "object"); if (t != null) { var tr = Syntax.trace; if (tr != null) tr.accept("P|" + s.substring(0, i).trim().toLowerCase()); return new Exprs.Prop(d, t); } }
            from = i + 1;
        }
        from = 0;
        while (true) {
            int i = indexOfTop(s, "'s ", from);
            if (i < 0) break;
            Props.Def d = Props.find(s.substring(i + 3));
            if (d != null && (!onlyPriority || Props.isPriority(s.substring(i + 3)))) { Expr t = tryExpr(s.substring(0, i).trim(), "object"); if (t != null) { var tr = Syntax.trace; if (tr != null) tr.accept("P|" + s.substring(i + 3).trim().toLowerCase()); return new Exprs.Prop(d, t); } }
            from = i + 1;
        }
        return null;
    }

    private Expr var(String s) {
        String name = s.substring(1, s.length() - 1).trim();
        boolean list = name.endsWith("::*");
        if (list) name = name.substring(0, name.length() - 3);
        return new Exprs.Var(interp(name), name.startsWith("_"), list);
    }

    private Expr str(String raw) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch == '"' && i + 1 < raw.length() && raw.charAt(i + 1) == '"') { sb.append('"'); i++; }
            else sb.append(ch);
        }
        List<Object> segs = interp(sb.toString());
        if (segs.size() == 1 && segs.get(0) instanceof String only) return Expr.constant(only);
        return new Exprs.Str(segs);
    }

    /** Index of the '%' closing an interpolation, skipping %..% pairs nested inside {variable names}. */
    private static int closingPercent(String t, int from) {
        int depth = 0;
        for (int k = from; k < t.length(); k++) {
            char ch = t.charAt(k);
            if (ch == '{') depth++; else if (ch == '}') depth--;
            else if (ch == '%' && depth <= 0) return k;
        }
        return -1;
    }

    /** Splits "(a|an) %expr% b" into literal strings and parsed expressions; %% is a literal percent. */
    private List<Object> interp(String t) {
        List<Object> out = new ArrayList<>();
        StringBuilder lit = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            if (ch != '%') { lit.append(ch); continue; }
            if (i + 1 < t.length() && t.charAt(i + 1) == '%') { lit.append('%'); i++; continue; }
            int j = closingPercent(t, i + 1);
            if (j < 0) { lit.append(ch); continue; }
            if (lit.length() > 0) { out.add(lit.toString()); lit.setLength(0); }
            out.add(expr(t.substring(i + 1, j), "object"));
            i = j;
        }
        if (lit.length() > 0 || out.isEmpty()) out.add(lit.toString());
        return out;
    }

    // =====================================================================
    //  scanning helpers (quote / brace / paren aware)
    // =====================================================================
    private static boolean depth0(String s, int pos) {
        int depth = 0; boolean q = false;
        for (int i = 0; i < pos; i++) {
            char ch = s.charAt(i);
            if (ch == '"') q = !q;
            else if (!q) { if (ch == '(' || ch == '{') depth++; else if (ch == ')' || ch == '}') depth--; }
        }
        return !q && depth == 0;
    }

    static int indexOfTop(String s, String sep, int from) {
        int depth = 0; boolean q = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '"') { q = !q; continue; }
            if (q) continue;
            if (ch == '(' || ch == '{') depth++;
            else if (ch == ')' || ch == '}') depth--;
            else if (depth == 0 && i >= from && s.regionMatches(true, i, sep, 0, sep.length())) return i;
        }
        return -1;
    }

    static int lastTop(String s, String sep) {
        int last = -1, from = 0;
        while (true) { int i = indexOfTop(s, sep, from); if (i < 0) return last; last = i; from = i + 1; }
    }

    static List<String> splitCommas(String s) {
        List<String> out = new ArrayList<>(); int depth = 0, start = 0; boolean q = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '"') q = !q;
            else if (!q) {
                if (ch == '(' || ch == '{' || ch == '[') depth++;
                else if (ch == ')' || ch == '}' || ch == ']') depth--;
                else if (ch == ',' && depth == 0) { out.add(s.substring(start, i)); start = i + 1; }
            }
        }
        out.add(s.substring(start));
        return out;
    }

    /** Split at top-level ',' / ' and ' / ' or '. */
    static List<String> splitList(String s) {
        List<String> raw = new ArrayList<>(); int depth = 0, start = 0; boolean q = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (q) { if (ch == '"') { if (i + 1 < s.length() && s.charAt(i + 1) == '"') i++; else q = false; } continue; }
            if (ch == '"') { q = true; continue; }
            if (ch == '(' || ch == '{' || ch == '[') depth++;
            else if (ch == ')' || ch == '}' || ch == ']') depth--;
            else if (depth == 0) {
                if (ch == ',') { raw.add(s.substring(start, i)); start = i + 1; }
                else if (ch == ' ' && s.regionMatches(true, i, " and ", 0, 5)) { raw.add(s.substring(start, i)); start = i + 5; i += 4; }
                else if (ch == ' ' && s.regionMatches(true, i, " or ", 0, 4)) { raw.add(s.substring(start, i)); start = i + 4; i += 3; }
            }
        }
        raw.add(s.substring(start));
        List<String> out = new ArrayList<>();
        for (String p : raw) {
            p = p.trim();
            if (starts(p, "and ")) p = p.substring(4).trim(); else if (starts(p, "or ")) p = p.substring(3).trim();
            if (!p.isEmpty()) out.add(p);
        }
        return out;
    }

    private static boolean outerParens(String s) {
        int depth = 0; boolean q = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '"') q = !q;
            else if (!q) { if (ch == '(') depth++; else if (ch == ')') { depth--; if (depth == 0 && i < s.length() - 1) return false; } }
        }
        return depth == 0;
    }
    private static boolean braceBalanced(String s) {
        int depth = 0;
        for (int i = 0; i < s.length(); i++) { char ch = s.charAt(i); if (ch == '{') depth++; else if (ch == '}') { depth--; if (depth == 0 && i < s.length() - 1) return false; } }
        return depth == 0;
    }
    private static boolean closesAtEnd(String s) {
        for (int i = 1; i < s.length(); i++) {
            if (s.charAt(i) == '"') { if (i + 1 < s.length() && s.charAt(i + 1) == '"') { i++; continue; } return i == s.length() - 1; }
        }
        return false;
    }

    /** Drops a trailing "async" from an every-header ("every 5 seconds async"); SkFabric runs timers on the server thread. */
    private static String stripAsync(String t) {
        t = t.trim();
        return t.toLowerCase().endsWith(" async") ? t.substring(0, t.length() - 6).trim() : t;
    }
}

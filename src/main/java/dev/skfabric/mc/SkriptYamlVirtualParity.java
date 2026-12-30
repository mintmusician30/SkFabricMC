package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Loc;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;

/** YAML document support (skript-yaml wordings) and client-side virtual entities. */
public final class SkriptYamlVirtualParity {
    private SkriptYamlVirtualParity() {}

    // ------------------------------------------------------------------ YAML
    private static final class YamlDoc {
        Path file; Object root; String id;
        YamlDoc(String id, Path file, Object root) { this.id = id; this.file = file; this.root = root; }
    }

    private static final Map<String, YamlDoc> DOCS = new ConcurrentHashMap<>();

    private static YamlDoc doc(String id) { return id == null ? null : DOCS.get(id.toLowerCase(Locale.ROOT)); }

    private static Path serverDir() {
        return Mc.server != null ? Mc.server.getServerDirectory() : Path.of(".");
    }

    private static Path scriptsDir() { return serverDir().resolve("skfabric").resolve("scripts"); }

    private static Path resolveExisting(String raw) {
        if (raw == null) return null;
        String r = raw.trim();
        if (r.isEmpty()) return null;
        if (r.startsWith("/") || r.startsWith("\\")) {
            Path p = Path.of(r);
            if (Files.exists(p)) return p;
            return null;
        }
        for (String cand : new String[]{r, r + ".yml", r + ".yaml"}) {
            Path a = serverDir().resolve(cand);
            if (Files.exists(a)) return a;
            Path b = scriptsDir().resolve(cand);
            if (Files.exists(b)) return b;
        }
        return null;
    }

    private static String unescapeInline(String raw) {
        if (raw.indexOf('\n') < 0 && raw.indexOf('\r') < 0 && raw.indexOf("\\n") < 0) return raw;
        if (raw.indexOf('\n') >= 0 || raw.indexOf('\r') >= 0) return raw;
        return raw.replace("\\r\\n", "\n").replace("\\n", "\n").replace("\\r", "\n").replace("\\t", "\t");
    }

    private static boolean looksInline(String raw) {
        String r = unescapeInline(raw).trim();
        if (r.indexOf('\n') >= 0 || r.indexOf('\r') >= 0) return true;
        String lower = r.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".yml") || lower.endsWith(".yaml") || lower.endsWith(".txt")) return false;
        return r.contains(":");
    }

    private static Path targetFile(String raw) {
        String r = raw.trim();
        Path p = Path.of(r);
        if (r.startsWith("/") || r.startsWith("\\")) return p;
        if (r.contains("/") || r.contains("\\")) return serverDir().resolve(r);
        // plain name: .yml under the server directory unless it exists in the scripts folder
        if (Files.exists(scriptsDir().resolve(r))) return scriptsDir().resolve(r);
        return serverDir().resolve(r.toLowerCase(Locale.ROOT).endsWith(".yml") || r.toLowerCase(Locale.ROOT).endsWith(".yaml") ? r : r + ".yml");
    }

    private static String stripComment(String line) {
        char q = 0;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (q != 0) { if (ch == q) q = 0; continue; }
            if (ch == '\'' || ch == '"') { q = ch; continue; }
            if (ch == '#' && (i == 0 || Character.isWhitespace(line.charAt(i - 1)))) return line.substring(0, i);
        }
        return line;
    }

    private static String unquote(String s) {
        String t = s.trim();
        if (t.length() >= 2 && ((t.startsWith("\"") && t.endsWith("\"")) || (t.startsWith("'") && t.endsWith("'")))) {
            String body = t.substring(1, t.length() - 1);
            if (t.charAt(0) == '"') return body.replace("\\n", "\n").replace("\\t", "\t").replace("\\\"", "\"").replace("\\\\", "\\");
            return body.replace("''", "'");
        }
        return t;
    }

    private static Object scalar(String raw) {
        String s = raw.trim();
        if (s.isEmpty()) return null;
        if (s.startsWith("[") && s.endsWith("]")) {
            List<Object> l = new ArrayList<>();
            String body = s.substring(1, s.length() - 1).trim();
            if (!body.isEmpty()) for (String part : body.split(",")) l.add(scalar(part));
            return l;
        }
        char q = s.charAt(0);
        if (s.length() >= 2 && (q == '"' || q == '\'') && s.endsWith(String.valueOf(q))) {
            String u = unquote(s);
            if (s.matches("\"(?:\\d+|true|false|null)\"")) { /* explicit quoted scalar stays a string */ }
            return u;
        }
        String low = s.toLowerCase(Locale.ROOT);
        if (low.equals("null") || low.equals("~")) return null;
        if (low.equals("true")) return true;
        if (low.equals("false")) return false;
        if (s.matches("-?\\d+")) { try { return Long.parseLong(s); } catch (NumberFormatException ignored) { } }
        if (s.matches("-?\\d+\\.\\d+([eE][+-]?\\d+)?")) { try { return Double.parseDouble(s); } catch (NumberFormatException ignored) { } }
        return s;
    }

    private static int colonOutside(String line) {
        char q = 0;
        int depth = 0;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (q != 0) { if (ch == q) q = 0; continue; }
            if (ch == '\'' || ch == '"') { q = ch; continue; }
            if (ch == '[' || ch == '{') depth++;
            else if (ch == ']' || ch == '}') depth--;
            else if (ch == ':' && depth == 0 && (i + 1 == line.length() || Character.isWhitespace(line.charAt(i + 1)))) return i;
        }
        return -1;
    }

    private static Object parseBlock(List<String> lines, List<Integer> indents, int[] idx, int indent) {
        if (idx[0] >= lines.size()) return null;
        boolean list = lines.get(idx[0]).startsWith("-");
        Object res = list ? new ArrayList<Object>() : new LinkedHashMap<String, Object>();
        while (idx[0] < lines.size()) {
            int ind = indents.get(idx[0]);
            String line = lines.get(idx[0]);
            if (ind < indent) break;
            if (ind > indent) { idx[0]++; continue; }
            if (list) {
                if (!line.startsWith("-")) break;
                String rest = line.substring(1).trim();
                if (rest.isEmpty()) {
                    idx[0]++;
                    if (idx[0] < lines.size() && indents.get(idx[0]) > indent) ((List<Object>) res).add(parseBlock(lines, indents, idx, indents.get(idx[0])));
                    else ((List<Object>) res).add(null);
                } else {
                    int ci = colonOutside(rest);
                    if (ci > 0) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        String key = unquote(rest.substring(0, ci));
                        String val = rest.substring(ci + 1).trim();
                        idx[0]++;
                        if (val.isEmpty() && idx[0] < lines.size() && indents.get(idx[0]) > indent) m.put(key, parseBlock(lines, indents, idx, indents.get(idx[0])));
                        else m.put(key, scalar(val));
                        // consume further same-indent map entries belonging to this list item
                        while (idx[0] < lines.size() && indents.get(idx[0]) > indent) {
                            String l2 = lines.get(idx[0]);
                            int ind2 = indents.get(idx[0]);
                            int c2 = colonOutside(l2);
                            if (c2 <= 0) { idx[0]++; continue; }
                            String k2 = unquote(l2.substring(0, c2)); String v2 = l2.substring(c2 + 1).trim();
                            idx[0]++;
                            if (v2.isEmpty() && idx[0] < lines.size() && indents.get(idx[0]) > ind2) m.put(k2, parseBlock(lines, indents, idx, indents.get(idx[0])));
                            else m.put(k2, scalar(v2));
                        }
                        ((List<Object>) res).add(m);
                    } else { ((List<Object>) res).add(scalar(rest)); idx[0]++; }
                }
            } else {
                if (line.startsWith("-")) break;
                int ci = colonOutside(line);
                if (ci < 0) { idx[0]++; continue; }
                String key = unquote(line.substring(0, ci));
                String val = line.substring(ci + 1).trim();
                idx[0]++;
                if (val.isEmpty()) {
                    if (idx[0] < lines.size() && indents.get(idx[0]) > indent) ((Map<String, Object>) res).put(key, parseBlock(lines, indents, idx, indents.get(idx[0])));
                    else ((Map<String, Object>) res).put(key, null);
                } else ((Map<String, Object>) res).put(key, scalar(val));
            }
        }
        return res;
    }

    private static Object parseYaml(String text) {
        List<String> lines = new ArrayList<>();
        List<Integer> indents = new ArrayList<>();
        for (String raw : text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1)) {
            String l = stripComment(raw);
            if (l.trim().isEmpty()) continue;
            String t = l.stripTrailing();
            if (t.trim().equals("---") || t.trim().equals("...")) continue;
            int ind = 0;
            while (ind < t.length() && t.charAt(ind) == ' ') ind++;
            lines.add(t.substring(ind).trim());
            indents.add(ind);
        }
        if (lines.isEmpty()) return new LinkedHashMap<String, Object>();
        int[] idx = {0};
        return parseBlock(lines, indents, idx, indents.get(0));
    }

    private static void writeYaml(StringBuilder b, Object o, int indent) {
        String pad = "  ".repeat(indent);
        if (o instanceof Map<?, ?> m) {
            if (m.isEmpty()) { b.append("{}\n"); return; }
            for (Map.Entry<?, ?> e : m.entrySet()) {
                String k = String.valueOf(e.getKey());
                Object v = e.getValue();
                b.append(pad).append(yamlKey(k)).append(':');
                if (v instanceof Map<?, ?> || v instanceof List<?>) {
                    b.append('\n');
                    if (v instanceof Map<?, ?> mm && mm.isEmpty()) b.append(pad).append("  {}\n");
                    else if (v instanceof List<?> ll && ll.isEmpty()) b.append(pad).append("  []\n");
                    else writeYaml(b, v, indent + 1);
                } else { b.append(' ').append(yamlScalar(v)).append('\n'); }
            }
        } else if (o instanceof List<?> l) {
            if (l.isEmpty()) { b.append("[]\n"); return; }
            for (Object v : l) {
                if (v instanceof Map<?, ?> || v instanceof List<?>) {
                    b.append(pad).append("-\n");
                    writeYaml(b, v, indent + 1);
                } else b.append(pad).append("- ").append(yamlScalar(v)).append('\n');
            }
        } else b.append(pad).append(yamlScalar(o)).append('\n');
    }

    private static String yamlKey(String k) {
        return k.matches("[A-Za-z0-9_.-]+") && !k.isEmpty() ? k : "\"" + k.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String yamlScalar(Object v) {
        if (v == null) return "null";
        if (v instanceof Boolean || v instanceof Number) return String.valueOf(v);
        String s = Types.str(v);
        if (s == null) return "null";
        if (s.isEmpty() || s.matches("(?i)true|false|null|~|-?\\d+(\\.\\d+)?") || s.matches(".*[:#\\[\\]{},&*!|>'\"%@`\\n].*")) {
            return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\"";
        }
        return s;
    }

    private static Object getPath(Object root, String path) {
        if (root == null) return null;
        if (path == null || path.isEmpty()) return root;
        Object cur = root;
        for (String key : path.split("\\.")) {
            if (cur instanceof Map<?, ?> m) {
                if (!m.containsKey(key)) return null;
                cur = m.get(key);
            } else if (cur instanceof List<?> l) {
                try { int i = Integer.parseInt(key); if (i < 0 || i >= l.size()) return null; cur = l.get(i); }
                catch (NumberFormatException e) { return null; }
            } else return null;
        }
        return cur;
    }

    private static void setPath(Object rootHolder, String path, Object value) {
        @SuppressWarnings("unchecked")
        Map<String, Object> root = (Map<String, Object>) rootHolder;
        String[] parts = path.split("\\.");
        Object cur = root;
        for (int i = 0; i < parts.length - 1; i++) {
            String k = parts[i];
            Object next;
            if (cur instanceof Map<?, ?> m) next = m.get(k);
            else if (cur instanceof List<?> l) {
                try { int ix = Integer.parseInt(k); next = ix >= 0 && ix < l.size() ? l.get(ix) : null; } catch (NumberFormatException e) { next = null; }
            } else next = null;
            if (!(next instanceof Map) && !(next instanceof List)) {
                next = new LinkedHashMap<String, Object>();
                putChild(cur, k, next);
            }
            cur = next;
        }
        putChild(cur, parts[parts.length - 1], value);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void putChild(Object parent, String key, Object value) {
        if (parent instanceof Map m) m.put(key, value);
        else if (parent instanceof List l) {
            try {
                int i = Integer.parseInt(key);
                while (l.size() <= i) l.add(null);
                l.set(i, value);
            } catch (NumberFormatException ignored) { }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void deletePath(Object root, String path) {
        if (!(root instanceof Map) && !(root instanceof List)) return;
        String[] parts = path.split("\\.");
        Object cur = root;
        for (int i = 0; i < parts.length - 1; i++) {
            if (cur instanceof Map m) cur = m.get(parts[i]);
            else if (cur instanceof List l) { try { int ix = Integer.parseInt(parts[i]); cur = ix >= 0 && ix < l.size() ? l.get(ix) : null; } catch (NumberFormatException e) { return; } }
            else return;
        }
        String last = parts[parts.length - 1];
        if (cur instanceof Map m) m.remove(last);
        else if (cur instanceof List l) { try { int ix = Integer.parseInt(last); if (ix >= 0 && ix < l.size()) l.set(ix, null); } catch (NumberFormatException ignored) { } }
    }

    private static Object normalize(Object v) {
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : m.entrySet()) out.put(String.valueOf(e.getKey()), normalize(e.getValue()));
            return out;
        }
        if (v instanceof List<?> l) {
            List<Object> out = new ArrayList<>();
            for (Object x : l) out.add(normalize(x));
            return out;
        }
        if (v instanceof Types.Vector vec) return new LinkedHashMap<String, Object>(Map.of("x", vec.x(), "y", vec.y(), "z", vec.z()));
        if (v instanceof Number || v instanceof Boolean || v instanceof String || v == null) return v;
        return Types.str(v);
    }

    private static Expr yamlValueExpr(Expr key, Expr id, boolean asList) {
        return new Expr() {
            @Override public List<Object> all(Ctx c) {
                YamlDoc d = doc(Types.str(id.one(c))); if (d == null) return List.of();
                Object v = getPath(d.root, Types.str(key.one(c)));
                if (v == null) return List.of();
                if (asList) {
                    if (v instanceof List<?> l) return new ArrayList<Object>(l);
                    return new ArrayList<Object>(List.of(v));
                }
                return new ArrayList<Object>(List.of(v));
            }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) {
                String idn = Types.str(id.one(c)); YamlDoc d = doc(idn);
                if (d == null) throw new SkriptException("YAML document '" + idn + "' is not loaded");
                String path = Types.str(key.one(c));
                if (path == null) return;
                if (!(d.root instanceof Map) && !(d.root instanceof List)) d.root = new LinkedHashMap<String, Object>();
                if (m == Mode.DELETE) { deletePath(d.root, path); return; }
                Object value = v.isEmpty() ? null : normalize(v.size() == 1 || !asList ? v.get(0) : v);
                if (asList) value = new ArrayList<Object>(v);
                if (m == Mode.ADD) {
                    Object cur = getPath(d.root, path);
                    if (asList) {
                        List<Object> l = cur instanceof List<?> l0 ? new ArrayList<>(l0) : new ArrayList<>();
                        l.addAll(v); setPath(d.root, path, l);
                    } else if (cur instanceof List<?> l0) {
                        List<Object> l = new ArrayList<>(l0); l.add(value); setPath(d.root, path, l);
                    } else if (cur instanceof Number n1 && value instanceof Number n2) {
                        setPath(d.root, path, n1.doubleValue() + n2.doubleValue());
                    } else {
                        String s = (cur == null ? "" : Types.str(cur)) + Types.str(value);
                        setPath(d.root, path, s);
                    }
                } else if (m == Mode.REMOVE) {
                    Object cur = getPath(d.root, path);
                    if (cur instanceof List<?> l0) { List<Object> l = new ArrayList<>(l0); l.remove(value); setPath(d.root, path, l); }
                } else setPath(d.root, path, value);
            }
        };
    }

    private static void registerYaml() {
        effect("[re]load [(non[(-| )]relative)] y[a]ml %string% [as %-string%]", (c, a) -> {
            String raw = Types.str(a[0].one(c)); if (raw == null) throw new SkriptException("No YAML file or content given");
            String alias = a[1] == null ? raw : Types.str(a[1].one(c));
            if (alias == null || alias.isEmpty()) alias = raw;
            Object root; Path file = null;
            Path existing = resolveExisting(raw);
            if (existing != null) {
                file = existing;
                try { root = parseYaml(Files.readString(existing, StandardCharsets.UTF_8)); }
                catch (Exception e) { throw new SkriptException("Can't read YAML file '" + raw + "': " + e.getMessage()); }
            } else if (looksInline(raw)) {
                root = parseYaml(unescapeInline(raw));
            } else {
                file = targetFile(raw);
                root = new LinkedHashMap<String, Object>();
            }
            if (!(root instanceof Map) && !(root instanceof List)) root = new LinkedHashMap<String, Object>();
            DOCS.put(alias.toLowerCase(Locale.ROOT), new YamlDoc(alias, file, normalize(root)));
        });
        effect("unload y[a]ml %strings%", (c, a) -> { for (Object o : a[0].all(c)) DOCS.remove(Types.str(o).toLowerCase(Locale.ROOT)); });
        effect("delete y[a]ml %strings%", (c, a) -> { for (Object o : a[0].all(c)) DOCS.remove(Types.str(o).toLowerCase(Locale.ROOT)); });
        effect("save y[a]ml %strings% [to %-string%]", (c, a) -> {
            for (Object o : a[0].all(c)) {
                String id = Types.str(o); YamlDoc d = doc(id); if (d == null) throw new SkriptException("YAML document '" + id + "' is not loaded");
                Path f = a[1] != null ? targetFile(Types.str(a[1].one(c))) : (d.file != null ? d.file : targetFile(id));
                try {
                    if (f.getParent() != null) Files.createDirectories(f.getParent());
                    StringBuilder b = new StringBuilder(); writeYaml(b, d.root, 0);
                    Files.writeString(f, b.toString(), StandardCharsets.UTF_8);
                    d.file = f;
                } catch (Exception e) { throw new SkriptException("Can't save YAML file '" + f + "': " + e.getMessage()); }
            }
        });
        for (String pat : new String[]{
                "[skript-]y[a]ml value %string% (of|in|from) %string% [without string checks]",
                "[skript-]y[a]ml list %string% (of|in|from) %string% [without string checks]"
        }) {
            final boolean asList = pat.contains("y[a]ml list");
            expr(pat, a -> yamlValueExpr(a[0], a[1], asList));
        }
        for (String pat : new String[]{
                "[skript-]y[a]ml (node|path) keys %string% (of|in|from) %string% [without string checks]",
                "[skript-]y[a]ml (node|path)[s] [with] keys %string% (of|in|from) %string% [without string checks]"
        }) {
            expr(pat, a -> c -> {
                YamlDoc d = doc(Types.str(a[a.length - 1].one(c))); if (d == null) return List.of();
                Object v = getPath(d.root, Types.str(a[0].one(c)));
                List<Object> out = new ArrayList<>();
                if (v instanceof Map<?, ?> m) for (Object k : m.keySet()) out.add(String.valueOf(k));
                else if (v instanceof List<?> l) for (int i = 0; i < l.size(); i++) out.add(String.valueOf(i));
                return out;
            });
        }
        // also accept the older "yaml node with keys" wording
        expr("[skript-]y[a]ml node[s] with keys %string% (of|in|from) %string% [without string checks]", a -> c -> {
            YamlDoc d = doc(Types.str(a[1].one(c))); if (d == null) return List.of();
            Object v = getPath(d.root, Types.str(a[0].one(c)));
            List<Object> out = new ArrayList<>();
            if (v instanceof Map<?, ?> m) for (Object k : m.keySet()) out.add(String.valueOf(k));
            else if (v instanceof List<?> l) for (int i = 0; i < l.size(); i++) out.add(String.valueOf(i));
            return out;
        });
    }

    // ------------------------------------------------------------------ virtual entities
    private record VirtualEnt(Entity entity, List<ServerPlayer> viewers) {}
    private static final List<VirtualEnt> VIRTUALS = new CopyOnWriteArrayList<>();

    private static void registerVirtual() {
        for (String pat : new String[]{
                "spawn virtual %entitytype% at %location% [(for|to) %-players%]",
                "spawn virtual %entitytype% [(for|to) %-players%] at %location%"
        }) {
            final boolean playersFirst = pat.indexOf("%-players%") < pat.indexOf("%location%");
            effect(pat, (c, a) -> spawnVirtual(c, a, playersFirst));
        }
        expr("[the] last [spawned] virtual entit(y|ies)", a -> c -> {
            List<Object> out = new ArrayList<>();
            Object ev = c.get("virtual entity"); if (ev instanceof Entity) return List.of(ev);
            if (!VIRTUALS.isEmpty()) out.add(VIRTUALS.get(VIRTUALS.size() - 1).entity());
            return out;
        });
        effect("(remove|delete|kill) all virtual entit(y|ies)", (c, a) -> {
            for (VirtualEnt v : new ArrayList<>(VIRTUALS)) removeVirtual(v);
            VIRTUALS.clear();
        });
        effect("(remove|delete|kill) virtual entit(y|ies)", (c, a) -> {
            for (VirtualEnt v : new ArrayList<>(VIRTUALS)) removeVirtual(v);
            VIRTUALS.clear();
        });
        effect("(remove|delete|kill) virtual entit(y|ies) %objects%", (c, a) -> {
            List<Object> objs = a[0].all(c);
            for (VirtualEnt v : new ArrayList<>(VIRTUALS)) {
                boolean match = objs.isEmpty();
                for (Object o : objs) if (o == v.entity() || o instanceof Entity e && e.getId() == v.entity().getId()) { match = true; break; }
                if (match) { removeVirtual(v); VIRTUALS.remove(v); }
            }
        });
    }

    private static void spawnVirtual(Ctx c, Expr[] a, boolean playersFirst) {
        Object t = a[0].one(c);
        if (!(t instanceof EntityType<?> type)) throw new SkriptException("Unknown virtual entity type");
        Expr locE = playersFirst ? a[2] : a[1];
        Expr playersE = playersFirst ? a[1] : a[2];
        Loc l = Mc.needLoc(locE, c);
        List<ServerPlayer> viewers = playersE != null ? Mc.players(playersE, c) : Mc.online();
        if (viewers == null) viewers = List.of();
        Entity e = Mc.createEntity(type, l.level(), EntitySpawnReason.COMMAND);
        if (e == null) throw new SkriptException("Can't spawn that virtual entity");
        e.setPos(l.x(), l.y(), l.z());
        e.setYRot(l.yaw()); e.setXRot(l.pitch()); e.setYHeadRot(l.yaw());
        ClientboundAddEntityPacket add = new ClientboundAddEntityPacket(e, 0, BlockPos.containing(l.x(), l.y(), l.z()));
        List<net.minecraft.network.syncher.SynchedEntityData.DataValue<?>> data = e.getEntityData().getNonDefaultValues();
        ClientboundSetEntityDataPacket meta = data == null ? null : new ClientboundSetEntityDataPacket(e.getId(), data);
        for (ServerPlayer p : viewers) {
            if (p == null || p.connection == null) continue;
            p.connection.send(add);
            if (meta != null) p.connection.send(meta);
        }
        List<ServerPlayer> copy = new ArrayList<>(viewers);
        VIRTUALS.add(new VirtualEnt(e, copy));
        Mc.lastSpawned = e; c.ev.put("entity", e); c.ev.put("virtual entity", e);
    }

    private static void removeVirtual(VirtualEnt v) {
        ClientboundRemoveEntitiesPacket pkt = new ClientboundRemoveEntitiesPacket(v.entity().getId());
        for (ServerPlayer p : v.viewers()) if (p != null && p.connection != null) p.connection.send(pkt);
    }

    public static void register() {
        registerYaml();
        registerVirtual();
    }
}

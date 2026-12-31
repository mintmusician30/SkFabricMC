package dev.skfabric.mc;

import dev.skfabric.engine.*;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

import static dev.skfabric.engine.Syntax.*;

/** Real handlers for remaining Skript/SkBee wording gaps (resource pack state, build checks, blockstate updates, component replace). Compiled against 26.3. */
public final class SkriptRuntimeBehaviorParity {
    private SkriptRuntimeBehaviorParity() {}

    private static final Map<UUID, String> PACK_STATE = new ConcurrentHashMap<>();

    /** Called by GenResourcePackResponseMixin before the `resource pack response` event fires. */
    public static void onResourcePackResponse(ServerPlayer p, String state) {
        if (p == null || state == null) return;
        PACK_STATE.put(p.getUUID(), state);
    }
    private static boolean hasPack(Expr players, Ctx c) {
        List<ServerPlayer> ps = Mc.players(players, c);
        if (ps.isEmpty()) return false;
        for (ServerPlayer p : ps) {
            String st = PACK_STATE.get(p.getUUID());
            if (!"SUCCESSFULLY_LOADED".equals(st)) return false;
        }
        return true;
    }
    private static double[] offset(Object dir) {
        String s = Types.str(dir).toLowerCase(Locale.ROOT).trim();
        return switch (s) {
            case "above", "up", "upward", "upwards" -> new double[]{0, 1, 0};
            case "below", "down", "downward", "downwards" -> new double[]{0, -1, 0};
            case "north" -> new double[]{0, 0, -1};
            case "south" -> new double[]{0, 0, 1};
            case "east" -> new double[]{1, 0, 0};
            case "west" -> new double[]{-1, 0, 0};
            default -> new double[]{0, 0, 0};
        };
    }
    private static boolean canBuild(Expr players, Expr dirs, Expr locs, Ctx c, boolean want) {
        List<Object> ls = locs.all(c);
        if (ls.isEmpty()) return false;
        double[] d = new double[3];
        if (dirs != null) for (Object o : dirs.all(c)) { double[] x = offset(o); d[0] += x[0]; d[1] += x[1]; d[2] += x[2]; }
        for (ServerPlayer p : Mc.players(players, c)) {
            boolean ok = true;
            for (Object lo : ls) {
                Mc.Loc l = Mc.locOf(lo); if (l == null || !(l.level() instanceof ServerLevel lv)) { ok = false; break; }
                BlockPos pos = BlockPos.containing(l.x() + d[0], l.y() + d[1], l.z() + d[2]);
                if (pos.getY() < lv.getMinY() || pos.getY() > lv.getMaxY() || !lv.getWorldBorder().isWithinBounds(pos)
                        || !lv.mayInteract(p, pos) || p.isSpectator()) { ok = false; break; }
            }
            if (ok != want) return false;
        }
        return true;
    }

    private static Component replaceText(Component comp, UnaryOperator<String> f) {
        MutableComponent out;
        if (comp.getContents() instanceof PlainTextContents pt) out = Component.literal(f.apply(pt.text())).withStyle(comp.getStyle());
        else { out = comp.copy().withStyle(comp.getStyle()); out.getSiblings().clear(); }
        for (Component child : comp.getSiblings()) out.append(replaceText(child, f));
        return out;
    }
    private static String replaceOnce(String text, String needle, String replacement, boolean regex, boolean first, boolean caseSensitive) {
        if (needle.isEmpty()) return text;
        String pat = regex ? needle : Pattern.quote(needle);
        Pattern p = Pattern.compile(pat, caseSensitive ? 0 : (Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
        java.util.regex.Matcher m = p.matcher(text);
        String rep = regex ? replacement : java.util.regex.Matcher.quoteReplacement(replacement);
        return first ? m.replaceFirst(rep) : m.replaceAll(rep);
    }

    private static Object shoulder(net.minecraft.nbt.CompoundTag tag, ServerPlayer p) {
        if (tag == null || tag.isEmpty()) return null;
        return net.minecraft.world.entity.EntityType.loadEntityRecursive(tag, p.level(), new net.minecraft.world.entity.EntitySpawnRequest(net.minecraft.world.entity.EntitySpawnReason.LOAD, true), e -> e);
    }

    public static void register() {
        // Resource pack state conditions (tracked from real client responses).
        cond("%players% (has|have) [a[n]] resource pack [(loaded|installed)]", (c, a) -> hasPack(a[0], c));
        cond("%players% (doesn't|does not|do not|don't) have [a[n]] resource pack [(loaded|installed)]", (c, a) -> !hasPack(a[0], c));

        // Can build conditions: world border, build height, spawn protection and adventure/spectator rules.
        cond("%players% (can|(is|are) allowed to) build %directions% %locations%", (c, a) -> canBuild(a[0], a[1], a[2], c, true));
        cond("%players% (can't|cannot|can not|(is|are)(n't| not) allowed to) build %directions% %locations%", (c, a) -> canBuild(a[0], a[1], a[2], c, false));
        cond("%players% (can('t|not)|(is|are)(n't| not) allowed to) build %directions% %locations%", (c, a) -> canBuild(a[0], a[1], a[2], c, false));

        // SkBee blockstate update effect.
        effectDetailed("[:force] apply %blockstates% (to|into|onto) %block/location% [physics:without (neighbour|physics) updates]", (c, a, src) -> {
            int flags = src.toLowerCase(Locale.ROOT).contains("without") ? 2 : 3;
            List<BlockState> states = new ArrayList<>();
            for (Object o : a[0].all(c)) { if (o instanceof BlockStateAttributeScoreSyntax.BlockSnap s) states.add(s.state()); else if (o instanceof BlockState st) states.add(st); }
            if (states.isEmpty()) throw new SkriptException("Expected one or more block states");
            for (Object target : a[1].all(c)) {
                if (target instanceof Mc.Blk b) { b.level().setBlock(b.pos(), states.get(0), flags); continue; }
                Mc.Loc l = Mc.locOf(target); if (l == null) continue;
                l.level().setBlock(BlockPos.containing(l.x(), l.y(), l.z()), states.get(0), flags);
            }
        });

        // SkBee component replace: both argument orders, literal/regex, first/all, optional case sensitivity.
        for (String order : new String[]{"with-in", "in-with"}) {
            String pat = order.equals("with-in")
                    ? "component [:regex] replace [:first] %strings% with %object% in %~textcomps% [case:with case sensitivity]"
                    : "component [:regex] replace [:first] %strings% in %~textcomps% with %object% [case:with case sensitivity]";
            effectDetailed(pat, (c, a, src) -> {
                String low = src.toLowerCase(Locale.ROOT);
                boolean regex = low.contains("regex"), first = low.contains("first"), cs = low.contains("case sensitivity");
                boolean targetFirst = order.equals("with-in") ? low.indexOf(" in ") < low.indexOf(" with ") : low.indexOf(" in ") < low.indexOf(" with ");
                Expr target = targetFirst ? a[1] : a[2];
                Expr replExpr = targetFirst ? a[2] : a[1];
                if (!target.changeable()) throw new SkriptException("Component replace target must be a changeable variable");
                Object ro = replExpr.one(c);
                String replacement = ro instanceof Component rc ? rc.getString() : Types.str(ro);
                List<String> needles = new ArrayList<>(); for (Object o : a[0].all(c)) needles.add(Types.str(o));
                List<Object> out = new ArrayList<>();
                for (Object o : target.all(c)) {
                    Component comp = SkriptTextComponentParity.toComponent(o);
                    for (String needle : needles) {
                        final String n = needle; final String rep = replacement;
                        comp = replaceText(comp, text -> replaceOnce(text, n, rep, regex, first, cs));
                    }
                    out.add(comp);
                }
                target.change(c, Expr.Mode.SET, out);
            });
        }

        // Region member/owner conditions (built-in region store).
        for (boolean neg : new boolean[]{false, true}) {
            String pat = "%offlineplayers% (is|are)" + (neg ? "(n't| not)" : "") + " (0¦[a[n]] member|1¦[(the|a[n])] owner) of [[the] region] %regions%";
            condDetailed(pat, (c, a, src) -> {
                String low = src.toLowerCase(Locale.ROOT);
                boolean owner = low.contains("owner");
                boolean negative = low.contains("isn't") || low.contains("aren't") || low.contains("is not") || low.contains("are not");
                List<Object> people = a[0].all(c), regs = a[1].all(c);
                if (people.isEmpty() || regs.isEmpty()) return false;
                for (Object ro : regs) {
                    Regions.Region r = ro instanceof Regions.Region rr ? rr : Regions.get(Types.str(ro));
                    if (r == null) return false;
                    for (Object po : people) {
                        String key = Regions.playerKey.apply(po);
                        boolean has = key != null && (owner ? r.isOwner(key) : r.isMember(key));
                        if (has == negative) return false;
                    }
                }
                return true;
            });
        }

        // Resource pack status type + intermediate checks (accepted/downloaded states).
        Types.resolver("resourcepackstatus|resourcepackstatuses", t -> {
            String s2 = t.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
            return switch (s2) {
                case "accepted", "downloaded", "successfullyloaded", "declined", "faileddownload", "failedreload", "discarded", "invalidurl" -> s2;
                default -> null;
            };
        });
        cond("%resourcepackstatus% (is|are) intermediate", (c, a) -> {
            List<Object> l = a[0].all(c); if (l.isEmpty()) return false;
            for (Object o : l) { String s2 = Types.str(o).toLowerCase(Locale.ROOT).replaceAll("[^a-z]", ""); if (!s2.equals("accepted") && !s2.equals("downloaded")) return false; }
            return true;
        });
        cond("%resourcepackstatus% (isn't|is not|aren't|are not) intermediate", (c, a) -> {
            List<Object> l = a[0].all(c); if (l.isEmpty()) return false;
            for (Object o : l) { String s2 = Types.str(o).toLowerCase(Locale.ROOT).replaceAll("[^a-z]", ""); if (s2.equals("accepted") || s2.equals("downloaded")) return false; }
            return true;
        });

        // Populate tree effect at vectors (defaults to event world or first online player's world).
        effect("populate %bukkittreetype% at %vectors%", (c, a) -> {
            String type = Types.str(a[0].one(c));
            ServerLevel lv = c.get("world") instanceof ServerLevel w ? w : (!Mc.online().isEmpty() ? Mc.online().get(0).level() : Mc.server.overworld());
            for (Object o : a[1].all(c)) {
                double x, y, z;
                if (o instanceof Types.Vector v) { x = v.x(); y = v.y(); z = v.z(); }
                else if (o instanceof net.minecraft.world.phys.Vec3 v) { x = v.x; y = v.y; z = v.z; }
                else throw new SkriptException("Expected a vector for tree population, got " + Types.str(o));
                PumpkinBatch18Minecraft.growTree(type, new Mc.Loc(lv, x, y, z, 0f, 0f));
            }
        });

        // SkBee apply resource pack with uuid wording (same packet as the existing apply pack effect).
        effect("apply [resource] pack with url %string% [and] with (uuid|id) %uuid% [and with hash %-string%]", (c, a) -> {
            ServerPlayer p = Mc.eventPlayer(c); if (p == null) throw new SkriptException("No player to apply the resource pack to");
            UUID id = a[1].one(c) instanceof UUID u ? u : UUID.fromString(Types.str(a[1].one(c)));
            p.connection.send(new net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket(id, Mc.str(a[0], c), a[2] == null ? "" : Mc.str(a[2], c), false, Optional.empty()));
        });

        // Real shoulder entity properties (the two property regs for these had no Props key).
        Props.def("left shoulder entity", o -> o instanceof ServerPlayer p ? shoulder(p.getShoulderEntityLeft(), p) : null, null);
        Props.def("right shoulder entity", o -> o instanceof ServerPlayer p ? shoulder(p.getShoulderEntityRight(), p) : null, null);

        // Region members/owners expressions (real region store; role selected from the matched phrase).
        for (String pat : new String[]{"(all|the|) (0¦members|1¦owner[s]) of [[the] region[s]] %regions%", "[[the] region[s]] %regions%'[s] (0¦members|1¦owner[s])"}) {
            exprDetailed(pat, (a, src) -> {
                boolean owners = src.toLowerCase(Locale.ROOT).contains("owner");
                return Expr.fn(c -> {
                    List<Object> out = new ArrayList<>();
                    for (Object ro : a[0].all(c)) {
                        Regions.Region r = ro instanceof Regions.Region rr ? rr : Regions.get(Types.str(ro));
                        if (r == null) continue;
                        for (String key : owners ? r.owners : r.members) out.add(Regions.playerOf.apply(key));
                    }
                    return out;
                });
            });
        }

        // Generic event value expressions: read real values from the event context by key.
        for (String ep : new String[]{"[the] [event-]<.+>", "[the] event-<.+>", "[the] [event-](location|position)"}) {
            exprDetailed(ep, (a, src) -> {
                String raw = src == null ? "" : src.trim();
                String rk = raw.toLowerCase(Locale.ROOT);
                if (rk.startsWith("the ")) rk = rk.substring(4).trim();
                if (Exprs.eventKey(rk.startsWith("event-") ? rk : rk) == null) return null;
                String finalKey = rk;
                return Expr.fn(c -> {
                String key = finalKey;
                if (key.startsWith("event-")) key = key.substring(6).trim();
                java.util.List<String> tries = new java.util.ArrayList<>();
                tries.add(key);
                if (key.equals("position") || key.equals("location")) { tries.add("location"); tries.add("position"); }
                tries.add("event-" + key);
                String mapped = Exprs.eventKey(key);
                if (mapped != null) tries.add(mapped);
                for (String k : tries) {
                    Object v = c.get(k);
                    if (v != null) return v;
                }
                return null;
            });
            });
        }

        // String list replacement expressions.
        for (String sp : new String[]{"%strings% where [(first:[the] first instance[s]|all instances) of] %strings% (is|are) replaced with %string% [regex:using regex|case:with case sensitivity]",
                "%strings% where [(first:[the] first instance[s]|all instances) of] regex [pattern[s]] %strings% (is|are) replaced with %string%"}) {
            exprDetailed(sp, (a, src) -> Expr.fn(c -> {
                String low = src.toLowerCase(Locale.ROOT);
                boolean regex = low.contains("regex"), first = low.contains("first"), cs = low.contains("case sensitivity");
                String repl = Types.str(a[2].one(c));
                List<String> needles = new ArrayList<>(); for (Object o : a[1].all(c)) needles.add(Types.str(o));
                List<Object> out = new ArrayList<>();
                for (Object o : a[0].all(c)) {
                    String text = Types.str(o);
                    for (String n : needles) text = replaceOnce(text, n, repl, regex, first, cs);
                    out.add(text);
                }
                return out;
            }));
        }
        // Block(s) of blockstates.
        for (String bp : new String[]{"[the] block[s] of %blockstates%", "%blockstates%'[s] block[s]"}) {
            expr(bp, a -> Expr.fn(c -> {
                List<Object> out = new ArrayList<>();
                for (Object o : a[0].all(c)) if (o instanceof BlockState st) out.add(st.getBlock());
                return out;
            }));
        }
        // Last resource pack response per player (tracked from real responses).
        for (String rp : new String[]{"[the] [last] resource pack response[s] of %players%", "%players%'[s] [last] resource pack response[s]"}) {
            expr(rp, a -> Expr.fn(c -> {
                List<Object> out = new ArrayList<>();
                for (ServerPlayer p : Mc.players(a[0], c)) { String st = PACK_STATE.get(p.getUUID()); if (st != null) out.add(st.toLowerCase(Locale.ROOT).replace('_', ' ')); }
                return out;
            }));
        }
        // Offline/online players from UUIDs.
        expr("[offline] player[s] from %uuids%", a -> Expr.fn(c -> {
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) {
                UUID id; try { id = o instanceof UUID u ? u : java.util.UUID.fromString(Types.str(o)); } catch (IllegalArgumentException ex) { continue; }
                if (id == null) continue;
                ServerPlayer p = Mc.server == null ? null : Mc.server.getPlayerList().getPlayer(id);
                out.add(p != null ? p : id.toString());
            }
            return out;
        }));

        // Firework effect expressions with real FireworkSpec descriptions.
        for (boolean fade : new boolean[]{false, true}) {
            String fp = "(1¦|2¦flickering|3¦trailing|4¦flickering trailing|5¦trailing flickering) %fireworktype% [firework [effect]] colo[u]red %colors%" + (fade ? " fad(e|ing) [to] %colors%" : "");
            exprDetailed(fp, (a, src) -> Expr.fn(c -> {
                String low = src.toLowerCase(java.util.Locale.ROOT);
                boolean trail = low.contains("trailing") || low.contains("trail"), flicker = low.contains("flickering") || low.contains("flicker");
                String shape = Types.str(a[0].one(c)).trim().toLowerCase(java.util.Locale.ROOT).replace(' ', '_').toUpperCase(java.util.Locale.ROOT);
                List<Integer> colors = new ArrayList<>();
                for (Object o : a[1].all(c)) colors.add((int) Types.toNum(o) & 0xFFFFFF);
                List<Integer> fades = new ArrayList<>();
                if (fade) for (Object o : a[2].all(c)) fades.add((int) Types.toNum(o) & 0xFFFFFF);
                return new dev.skfabric.engine.AdditionalSyntax.FireworkSpec(shape, colors, fades, trail, flicker);
            }));
        }
        // Player chat prefix/suffix from their scoreboard team.
        for (String cp : new String[]{"[the] [chat] (1:prefix|2:suffix) of %players%", "%players%'[s] [chat] (1:prefix|2:suffix)"}) {
            exprDetailed(cp, (a, src) -> {
                boolean suffix = src.toLowerCase(java.util.Locale.ROOT).contains("suffix");
                return Expr.fn(c -> {
                    List<Object> out = new ArrayList<>();
                    for (ServerPlayer p : Mc.players(a[0], c)) {
                        var team = Mc.server == null ? null : Mc.server.getScoreboard().getPlayersTeam(p.getScoreboardName());
                        if (team != null) out.add(suffix ? team.getPlayerSuffix() : team.getPlayerPrefix());
                    }
                    return out;
                });
            });
        }
        // Signed chat message from a chat event context.
        expr("signed [chat] message", a -> Expr.fn(c -> {
            Object o = c.get("signed message"); if (o == null) o = c.get("chat message"); if (o == null) o = c.get("message"); return o;
        }));

        // Positive livingentity saddled condition (same saddle slot check as the entity form).
        cond("%livingentities% (is|are) [:properly] saddled", (c, a) -> {
            List<Entity> es = Mc.entities(a[0], c);
            if (es.isEmpty()) return false;
            for (Entity e : es) if (!(e instanceof LivingEntity le) || le.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.SADDLE).isEmpty()) return false;
            return true;
        });
    }
}

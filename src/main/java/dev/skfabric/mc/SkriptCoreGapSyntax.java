package dev.skfabric.mc;

import java.util.ArrayList;
import java.util.List;
import dev.skfabric.engine.JavaFunctions;
import dev.skfabric.engine.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.BiPredicate;
import java.util.regex.Pattern;

import static dev.skfabric.engine.Syntax.condDetailed;
import static dev.skfabric.engine.Syntax.effectDetailed;
import static dev.skfabric.engine.Syntax.exprDetailed;

/**
 * Skript's own wordings (exact pattern text from the Skript sources) for conditions, string case conversion, coordinates, random values, hashing and
 * entity queries that this project did not accept. Tagged patterns (`:visible`, `1¦dead`, `(0¦upper|1¦lower)`) are decided from the matched text, so
 * one handler serves each Skript pattern exactly. Compiled against 26.3; not run in game.
 */
public final class SkriptCoreGapSyntax {
    private static final java.util.concurrent.atomic.AtomicBoolean LOCATION_FN = new java.util.concurrent.atomic.AtomicBoolean();
    private static Object first(List<Object> l) { return l.isEmpty() ? null : l.get(0); }

    private SkriptCoreGapSyntax() {}

    private static final Pattern NEG = Pattern.compile("isn't|is not|aren't|are not|doesn't|does not|do not|don't|can't|cannot|can not|won't|will not|wasn't|was not|weren't|were not|haven't|hasn't|have not|has not|\\bnot\\b");
    private static ItemStack stackOf(Object o) { if (o instanceof ItemStack s) return s.isEmpty() ? null : s; try { ItemStack s = Mc.stackOf(o); return s == null || s.isEmpty() ? null : s; } catch (RuntimeException e) { return null; } }
    private static Boolean reflectBool(Object o, String method) {
        try { var m = o.getClass().getDeclaredMethod(method); m.setAccessible(true); return (Boolean) m.invoke(o); }
        catch (ReflectiveOperationException e) { return null; }
    }
    private static boolean online(Object o, String src) {
        boolean on = o instanceof ServerPlayer || (o instanceof McTypes.Off f && Mc.server != null && Mc.server.getPlayerList().getPlayer(f.id()) != null);
        return src.contains("offline") ? !on : on;
    }
    /** Condition from an exact Skript pattern: `state` is the positive reading; the matched text decides negation; lists need every element to agree. */
    private static void cd(String pattern, BiPredicate<Object, String> state) {
        condDetailed(pattern, (c, a, src) -> {
            String s = src.toLowerCase(Locale.ROOT); boolean neg = NEG.matcher(s).find();
            List<Object> l = a[0].all(c); if (l.isEmpty()) return false;
            for (Object o : l) if (state.test(o, s) == neg) return false;
            return true; });
    }
    private static String str(Expr e, Ctx c) { Object o = e.one(c); return o == null ? "" : Types.str(o); }
    private static List<String> words(String s) {
        List<String> out = new ArrayList<>();
        for (String part : s.replaceAll("([a-z0-9])([A-Z])", "$1 $2").split("[^A-Za-z0-9]+")) if (!part.isEmpty()) out.add(part);
        return out;
    }
    private static String cap(String w) { return w.isEmpty() ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1).toLowerCase(Locale.ROOT); }
    private static String joined(String s, String sep, String mode) {
        List<String> ws = words(s); StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ws.size(); i++) { if (i > 0) sb.append(sep); String w = ws.get(i);
            sb.append(switch (mode) { case "upper", "screaming" -> w.toUpperCase(Locale.ROOT); case "capital" -> cap(w); default -> w.toLowerCase(Locale.ROOT); }); }
        return sb.toString();
    }
    private static String proper(String s, boolean strict) {
        StringBuilder sb = new StringBuilder(); boolean start = true;
        for (char ch : s.toCharArray()) { if (Character.isLetter(ch)) { sb.append(start ? Character.toUpperCase(ch) : strict ? Character.toLowerCase(ch) : ch); start = false; } else { sb.append(ch); start = !Character.isLetterOrDigit(ch) && ch != '\''; } }
        return sb.toString();
    }
    private static String mode(String src, String... options) { for (String o : options) if (src.contains(o)) return o; return options[0]; }

    private static List<Object> strings(Expr e, Ctx c, java.util.function.Function<String, Object> f) { List<Object> out = new ArrayList<>(); for (Object o : e.all(c)) out.add(f.apply(Types.str(o))); return out; }

    /** Block state for a block or a block item (null for anything else). */
    private static net.minecraft.world.level.block.state.BlockState blockState(Object o) {
        if (o instanceof Mc.Blk b) return b.level().getBlockState(b.pos());
        ItemStack s = stackOf(o); return s != null && s.getItem() instanceof net.minecraft.world.item.BlockItem bi ? bi.getBlock().defaultBlockState() : null;
    }

    public static void register() {
        if (LOCATION_FN.compareAndSet(false, true)) {
            JavaFunctions.register("location", "skfabric", args -> {
                if (args.size() < 3) throw new SkriptException("Function location() needs at least x, y and z");
                double x = Types.toNum(first(args.get(0))), y = Types.toNum(first(args.get(1))), z = Types.toNum(first(args.get(2)));
                ServerLevel world = Mc.server == null ? null : Mc.server.overworld();
                double yaw = 0, pitch = 0;
                if (args.size() == 4) {
                    Object w = first(args.get(3));
                    if (w instanceof ServerLevel sl) world = sl; else world = Mc.world(Types.str(w));
                } else if (args.size() == 5) {
                    yaw = Types.toNum(first(args.get(3))); pitch = Types.toNum(first(args.get(4)));
                } else if (args.size() >= 6) {
                    yaw = Types.toNum(first(args.get(3))); pitch = Types.toNum(first(args.get(4)));
                    Object w = first(args.get(5));
                    world = w instanceof ServerLevel sl ? sl : Mc.world(Types.str(w));
                }
                if (world == null) throw new SkriptException("Function location() needs a loaded world");
                return new ArrayList<>(List.of(new Mc.Loc(world, x, y, z, (float) yaw, (float) pitch)));
            });
        }

        // ---- conditions (exact Skript wordings)
        cd("%livingentities% (is|are) (invisible|:visible)", (o, src) -> o instanceof LivingEntity l && (src.contains("visible") && !src.contains("invisible") ? !l.isInvisible() : l.isInvisible()));
        cd("%livingentities% (isn't|is not|aren't|are not) (invisible|:visible)", (o, src) -> o instanceof LivingEntity l && (src.contains("visible") && !src.contains("invisible") ? !l.isInvisible() : l.isInvisible()));
        cd("%entities% (is|are) ticking", (o, src) -> o instanceof Entity e && e.level() instanceof ServerLevel lv && lv.isPositionEntityTicking(e.blockPosition()));
        cd("%entities% (isn't|is not|aren't|are not) ticking", (o, src) -> o instanceof Entity e && e.level() instanceof ServerLevel lv && lv.isPositionEntityTicking(e.blockPosition()));
        cd("%players% (is|are) (blocking|defending) [with [a[n]] shield]", (o, src) -> o instanceof LivingEntity l && l.isBlocking());
        cd("%players% (isn't|is not|aren't|are not) (blocking|defending) [with [a[n]] shield]", (o, src) -> o instanceof LivingEntity l && l.isBlocking());
        cd("%livingentities% (is|are) scared", (o, src) -> o instanceof net.minecraft.world.entity.animal.panda.Panda p && p.isScared());
        cd("%livingentities% (isn't|is not|aren't|are not) scared", (o, src) -> o instanceof net.minecraft.world.entity.animal.panda.Panda p && p.isScared());
        cd("%livingentities% can pick([ ]up items| items up)", (o, src) -> o instanceof Mob m ? m.canPickUpLoot() : o instanceof net.minecraft.world.entity.player.Player);
        cd("%livingentities% (can't|cannot|can not) pick([ ]up items| items up)", (o, src) -> o instanceof Mob m ? m.canPickUpLoot() : o instanceof net.minecraft.world.entity.player.Player);
        cd("%livingentities% can (duplicate|clone)", (o, src) -> o instanceof net.minecraft.world.entity.animal.allay.Allay a && Boolean.TRUE.equals(reflectBool(a, "canDuplicate")));
        cd("%livingentities% (can't|cannot|can not) (duplicate|clone)", (o, src) -> o instanceof net.minecraft.world.entity.animal.allay.Allay a && Boolean.TRUE.equals(reflectBool(a, "canDuplicate")));
        cd("%entities% (is|are) (burning|ignited|on fire)", (o, src) -> o instanceof Entity e && e.isOnFire());
        cd("%entities% (isn't|is not|aren't|are not) (burning|ignited|on fire)", (o, src) -> o instanceof Entity e && e.isOnFire());
        cd("%entities% (is|are) (tamed|domesticated)", (o, src) -> o instanceof net.minecraft.world.entity.TamableAnimal t ? t.isTame() : o instanceof net.minecraft.world.entity.animal.equine.AbstractHorse h && h.isTamed());
        cd("%entities% (isn't|is not|aren't|are not) (tamed|domesticated)", (o, src) -> o instanceof net.minecraft.world.entity.TamableAnimal t ? t.isTame() : o instanceof net.minecraft.world.entity.animal.equine.AbstractHorse h && h.isTamed());
        cd("%entities% (is|are) (alive|1¦dead)", (o, src) -> o instanceof Entity e && (src.contains("dead") && !src.contains("alive") ? !e.isAlive() : e.isAlive()));
        cd("%entities% (isn't|is not|aren't|are not) (alive|1¦dead)", (o, src) -> o instanceof Entity e && (src.contains("dead") && !src.contains("alive") ? !e.isAlive() : e.isAlive()));
        cd("%entities% (is|are) (charged|powered)", (o, src) -> o instanceof net.minecraft.world.entity.monster.Creeper c && c.isPowered());
        cd("%entities% (isn't|is not|aren't|are not) (charged|powered)", (o, src) -> o instanceof net.minecraft.world.entity.monster.Creeper c && c.isPowered());
        cd("%livingentities% can despawn (on chunk unload|when far away)", (o, src) -> o instanceof Mob m && !m.isPersistenceRequired());
        cd("%livingentities% (can't|cannot|can not) despawn (on chunk unload|when far away)", (o, src) -> o instanceof Mob m && !m.isPersistenceRequired());
        cd("%itemtypes% (is|are) [:un]breakable", (o, src) -> stackOf(o) != null && (src.contains("unbreakable") ? stackOf(o).has(DataComponents.UNBREAKABLE) : !stackOf(o).has(DataComponents.UNBREAKABLE)));
        cd("%itemtypes% (isn't|is not|aren't|are not) [:un]breakable", (o, src) -> stackOf(o) != null && (src.contains("unbreakable") ? stackOf(o).has(DataComponents.UNBREAKABLE) : !stackOf(o).has(DataComponents.UNBREAKABLE)));
        cd("%itemtypes% (is|are) ([a[n]] block|blocks)", (o, src) -> stackOf(o) != null && stackOf(o).getItem() instanceof net.minecraft.world.item.BlockItem);
        cd("%itemtypes% (isn't|is not|aren't|are not) ([a[n]] block|blocks)", (o, src) -> stackOf(o) != null && stackOf(o).getItem() instanceof net.minecraft.world.item.BlockItem);
        cd("%offlineplayers% (is|are) (online|:offline|:connected)", (o, src) -> online(o, src));
        cd("%offlineplayers% (isn't|is not|aren't|are not) (online|:offline|:connected)", (o, src) -> online(o, src));
        cd("%offlineplayers% (is|are) (online|:offline)", (o, src) -> online(o, src));
        cd("%offlineplayers% (isn't|is not|aren't|are not) (online|:offline)", (o, src) -> online(o, src));

        // within radius
        for (int pass = 0; pass < 2; pass++) {
            final boolean negated = pass == 1;
            condDetailed("%locations% (is|are) within %number% (block|metre|meter)[s] (around|of) %locations%", (c, a, src) -> {
                double r = Types.toNum(a[1].one(c)); List<Object> as = a[0].all(c), bs = a[2].all(c); if (as.isEmpty() || bs.isEmpty()) return false;
                for (Object x : as) for (Object y : bs) { Mc.Loc p = Mc.locOf(x), q = Mc.locOf(y); if (p == null || q == null) return false;
                    double d = Math.sqrt((p.x() - q.x()) * (p.x() - q.x()) + (p.y() - q.y()) * (p.y() - q.y()) + (p.z() - q.z()) * (p.z() - q.z()));
                    if ((d <= r) == negated) return false; }
                return true; });
        }

        // ---- case conversion
        for (String p : new String[]{"%strings% in (0¦upper|1¦lower)[ ]case", "(0¦upper|1¦lower)[ ]case %strings%"}) exprDetailed(p, (a, src) -> c -> strings(a[0], c, s -> src.toLowerCase(Locale.ROOT).contains("upper") ? s.toUpperCase(Locale.ROOT) : s.toLowerCase(Locale.ROOT)));
        for (String p : new String[]{"%strings% in [(0¦lenient|1¦strict) ](proper|title)[ ]case", "[(0¦lenient|1¦strict) ](proper|title)[ ]case %strings%"}) exprDetailed(p, (a, src) -> c -> strings(a[0], c, s -> proper(s, src.toLowerCase(Locale.ROOT).contains("strict"))));
        for (String p : new String[]{"%strings% in [(1¦lower|2¦upper|3¦capital|4¦screaming)[ ]]snake[ ]case", "[(1¦lower|2¦upper|3¦capital|4¦screaming)[ ]]snake[ ]case %strings%"}) exprDetailed(p, (a, src) -> c -> strings(a[0], c, s -> joined(s, "_", mode(src.toLowerCase(Locale.ROOT), "lower", "upper", "capital", "screaming"))));
        for (String p : new String[]{"%strings% in [(1¦lower|2¦upper|3¦capital)[ ]]kebab[ ]case", "[(1¦lower|2¦upper|3¦capital)[ ]]kebab[ ]case %strings%"}) exprDetailed(p, (a, src) -> c -> strings(a[0], c, s -> joined(s, "-", mode(src.toLowerCase(Locale.ROOT), "lower", "upper", "capital"))));
        // first / last characters
        exprDetailed("[the] (1¦first|2¦last) [%-number%] character[s] of %strings%", (a, src) -> c -> { int n = a[0] == null ? 1 : (int) Types.toNum(a[0].one(c)); boolean last = src.toLowerCase(Locale.ROOT).contains("last");
            return strings(a[1], c, s -> { int k = Math.max(0, Math.min(n, s.length())); return last ? s.substring(s.length() - k) : s.substring(0, k); }); });
        exprDetailed("[the] %number% (1¦first|2¦last) characters of %strings%", (a, src) -> c -> { int n = (int) Types.toNum(a[0].one(c)); boolean last = src.toLowerCase(Locale.ROOT).contains("last");
            return strings(a[1], c, s -> { int k = Math.max(0, Math.min(n, s.length())); return last ? s.substring(s.length() - k) : s.substring(0, k); }); });
        // hashing
        exprDetailed("%strings% hash[ed] with (:(MD5|SHA-256|SHA-384|SHA-512))", (a, src) -> c -> { String alg = src.toUpperCase(Locale.ROOT).contains("SHA-512") ? "SHA-512" : src.toUpperCase(Locale.ROOT).contains("SHA-384") ? "SHA-384" : src.toUpperCase(Locale.ROOT).contains("SHA-256") ? "SHA-256" : "MD5";
            return strings(a[0], c, s -> { try { byte[] d = MessageDigest.getInstance(alg).digest(s.getBytes(StandardCharsets.UTF_8)); StringBuilder sb = new StringBuilder(); for (byte b : d) sb.append(String.format("%02x", b)); return sb.toString(); } catch (java.security.NoSuchAlgorithmException e) { throw new SkriptException("Hash algorithm " + alg + " is not available"); } }); });

        // ---- numbers, coordinates, random
        for (String p : new String[]{"[the] (0¦x|1¦y|2¦z)(-| )(coord[inate]|pos[ition]|loc[ation])[s] of %locations%", "%locations%'[s] (0¦x|1¦y|2¦z)(-| )(coord[inate]|pos[ition]|loc[ation])[s]"}) exprDetailed(p, (a, src) -> c -> { String s = src.toLowerCase(Locale.ROOT); int axis = s.matches(".*\\by[- ](coord|pos|loc).*") ? 1 : s.matches(".*\\bz[- ](coord|pos|loc).*") ? 2 : 0;
            List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) { Mc.Loc l = Mc.locOf(o); if (l != null) out.add(axis == 0 ? l.x() : axis == 1 ? l.y() : l.z()); } return out; });
        exprDetailed("%locations% with [a[n]] (:yaw|:pitch) [of] %number%", (a, src) -> c -> { boolean pitch = src.toLowerCase(Locale.ROOT).contains("pitch"); float v = (float) Types.toNum(a[1].one(c)); List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) { Mc.Loc l = Mc.locOf(o); if (l != null) out.add(pitch ? new Mc.Loc(l.level(), l.x(), l.y(), l.z(), l.yaw(), v) : new Mc.Loc(l.level(), l.x(), l.y(), l.z(), v, l.pitch())); } return out; });
        exprDetailed("[a[n]|%-integer%] random (:integer|number)[s] (from|between) %number% (to|and) %number%", (a, src) -> c -> { boolean integer = src.toLowerCase(Locale.ROOT).contains("integer"); double lo = Types.toNum(a[1].one(c)), hi = Types.toNum(a[2].one(c)); if (lo > hi) { double t = lo; lo = hi; hi = t; }
            int n = a[0] == null ? 1 : (int) Math.max(0, Types.toNum(a[0].one(c))); List<Object> out = new ArrayList<>(); java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
            for (int i = 0; i < n; i++) out.add(integer ? (Object) (double) (Math.round(lo) + r.nextLong((long) Math.floor(hi) - Math.round(lo) + 1)) : (Object) (lo + r.nextDouble() * (hi - lo))); return out; });
        exprDetailed("[a[n]|%-integer%] random [:alphanumeric] character[s] (from|between) %string% (to|and) %string%", (a, src) -> c -> { boolean alnum = src.toLowerCase(Locale.ROOT).contains("alphanumeric"); String from = str(a[1], c), to = str(a[2], c); if (from.isEmpty() || to.isEmpty()) return List.of();
            char lo = from.charAt(0), hi = to.charAt(0); if (lo > hi) { char t = lo; lo = hi; hi = t; } int n = a[0] == null ? 1 : (int) Math.max(0, Types.toNum(a[0].one(c))); List<Object> out = new ArrayList<>(); java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
            for (int i = 0; i < n; i++) { char ch; int tries = 0; do { ch = (char) (lo + r.nextInt(hi - lo + 1)); } while (alnum && !Character.isLetterOrDigit(ch) && ++tries < 1000); out.add(String.valueOf(ch)); } return out; });
        exprDetailed("%itemtypes/itemstacks/slots%'[s] (damage[s] [value[s]]|1:durabilit(y|ies))", (a, src) -> c -> { boolean dur = src.toLowerCase(Locale.ROOT).contains("durabilit"); List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) { ItemStack s = stackOf(o); if (s != null) out.add((double) (dur ? s.getMaxDamage() - s.getDamageValue() : s.getDamageValue())); } return out; });
        exprDetailed("[the] [server] (:free|max:max[imum]|total) (memory|ram)", (a, src) -> c -> { String s = src.toLowerCase(Locale.ROOT); Runtime rt = Runtime.getRuntime(); long b = s.contains("free") ? rt.freeMemory() : s.contains("max") ? rt.maxMemory() : rt.totalMemory(); return List.of((Object) (b / 1048576.0)); });

        // ---- entities, worlds, inventories
        exprDetailed("[the] vehicle[s] of %entities%", (a, src) -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof Entity e && e.getVehicle() != null) out.add(e.getVehicle()); return out; });
        exprDetailed("[the] difficult(y|ies) of %worlds%", (a, src) -> c -> { List<Object> out = new ArrayList<>(); if (Mc.server != null) for (Object o : a[0].all(c)) if (o instanceof ServerLevel) out.add(Mc.server.getWorldData().getDifficulty().name().toLowerCase(Locale.ROOT)); return out; });
        exprDetailed("%players%'[s] ender[ ]chest[s]", (a, src) -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof ServerPlayer p) out.add(p.getEnderChestInventory()); return out; });
        exprDetailed("[the] [xp|exp[erience]] level of %players%", (a, src) -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof ServerPlayer p) out.add((double) p.experienceLevel); return out; });
        exprDetailed("%livingentities%'[s] (%-*equipmentslots%|[the] armo[u]r[s]) [item:item[s]]", (a, src) -> c -> { List<Object> out = new ArrayList<>(); String slot = a[1] == null ? "" : Types.str(a[1].one(c)).toLowerCase(Locale.ROOT).replace(' ', '_');
            for (Object o : a[0].all(c)) if (o instanceof LivingEntity l) {
                if (slot.isEmpty()) { for (EquipmentSlot s : EquipmentSlot.values()) if (s.isArmor() && !l.getItemBySlot(s).isEmpty()) out.add(l.getItemBySlot(s)); }
                else for (EquipmentSlot s : EquipmentSlot.values()) if (s.getName().equals(slot) || s.name().toLowerCase(Locale.ROOT).equals(slot)) out.add(l.getItemBySlot(s)); }
            return out; });
        exprDetailed("[(all [[of] the]|the)] %*entitydatas% (within|[with]in radius) %number% [(block[s]|met(er|re)[s])] (of|around) %location%", (a, src) -> c -> { List<Object> specs = a[0].all(c); double r = Types.toNum(a[1].one(c)); Mc.Loc l = Mc.locOf(a[2].one(c)); List<Object> out = new ArrayList<>();
            if (l == null || !(l.level() instanceof ServerLevel lv)) return out;
            for (Entity e : lv.getEntities((Entity) null, new AABB(l.x() - r, l.y() - r, l.z() - r, l.x() + r, l.y() + r, l.z() + r), x -> true)) if (e.distanceToSqr(l.x(), l.y(), l.z()) <= r * r && Mc.entityMatches(e, specs)) out.add(e); return out; });

        // ---- block sounds with Skript's tagged wording
        for (String p : new String[]{"[the] (1:break|2:fall|3:hit|4:place|5:step) sound[s] of %blocks/blockdatas/itemtypes%", "%blocks/blockdatas/itemtypes%'[s] (1:break|2:fall|3:hit|4:place|5:step) sound[s]"}) exprDetailed(p, (a, src) -> c -> { String s = src.toLowerCase(Locale.ROOT); String m = s.contains("break") ? "getBreakSound" : s.contains("fall") ? "getFallSound" : s.contains("hit") ? "getHitSound" : s.contains("place") ? "getPlaceSound" : "getStepSound";
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) { net.minecraft.world.level.block.state.BlockState st = o instanceof Mc.Blk b ? b.level().getBlockState(b.pos()) : o instanceof net.minecraft.world.level.block.state.BlockState x ? x : stackOf(o) != null && stackOf(o).getItem() instanceof net.minecraft.world.item.BlockItem bi ? bi.getBlock().defaultBlockState() : null;
                if (st != null && Mc.tryInvoke(st.getSoundType(), m) instanceof net.minecraft.sounds.SoundEvent e) out.add(e.location().toString()); }
            return out; });

        // ---- state conditions for living entities and block items (exact Skript wordings)
        cd("%itemtypes% (is|are) flammable", (o, src) -> blockState(o) != null && blockState(o).ignitedByLava());
        cd("%itemtypes% (isn't|is not|aren't|are not) flammable", (o, src) -> blockState(o) != null && blockState(o).ignitedByLava());
        cd("%itemtypes% (is|are) occluding", (o, src) -> blockState(o) != null && blockState(o).canOcclude());
        cd("%itemtypes% (isn't|is not|aren't|are not) occluding", (o, src) -> blockState(o) != null && blockState(o).canOcclude());
        cd("%itemtypes% (is|are) solid", (o, src) -> blockState(o) != null && blockState(o).isSolid());
        cd("%itemtypes% (isn't|is not|aren't|are not) solid", (o, src) -> blockState(o) != null && blockState(o).isSolid());
        cd("%itemtypes% (is|are) transparent", (o, src) -> blockState(o) != null && !blockState(o).canOcclude());
        cd("%itemtypes% (isn't|is not|aren't|are not) transparent", (o, src) -> blockState(o) != null && !blockState(o).canOcclude());

        // ---- make adult / baby
        for (String p : new String[]{"make %livingentities% [a[n]] (:adult|baby|child)", "force %livingentities% to be[come] a[n] (:adult|baby|child)"}) effectDetailed(p, (c, a, src) -> { boolean adult = src.toLowerCase(Locale.ROOT).contains("adult");
            for (Object o : a[0].all(c)) { if (o instanceof net.minecraft.world.entity.AgeableMob m) m.setBaby(!adult); else if (o instanceof net.minecraft.world.entity.monster.zombie.Zombie z) z.setBaby(!adult); } });
    }
}

package dev.skfabric.mc;

import dev.skfabric.engine.Ctx;
import dev.skfabric.engine.Expr;
import dev.skfabric.engine.PumpkinBatch12;
import dev.skfabric.engine.SkriptException;
import dev.skfabric.engine.Types;
import dev.skfabric.mc.Mc.Blk;
import dev.skfabric.mc.Mc.Loc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.*;

import static dev.skfabric.engine.Syntax.*;

/**
 * Pumpkin catalog batch 12, Minecraft-facing records. Same API discipline as batch 11: only members already used by
 * compile-checked code. NOT compiled against 26.3 jars and NOT run on a live server.
 */
public final class PumpkinBatch12Minecraft {
    private PumpkinBatch12Minecraft() {}
    private static List<LivingEntity> living(Expr e, Ctx c) { return Mc.of(e, c, LivingEntity.class); }
    private static boolean stop(String src) { String l = src.toLowerCase(Locale.ROOT); return l.contains(" stop ") || l.contains(" not ") || l.contains(" un"); }

    public static void register() {
        // ---- 019 playing dead (axolotl) ----
        effect("force %livingentities% to (start playing|play) dead", (c, a) -> dead(living(a[0], c), true));
        effect("make %livingentities% (stop playing|not play) dead", (c, a) -> dead(living(a[0], c), false));
        effect("force %livingentities% to (stop playing|not play) dead", (c, a) -> dead(living(a[0], c), false));
        // ---- 045 rolling (armadillo) ----
        effectDetailed("make %livingentities% (start:(start rolling|roll)|stop rolling)", (c, a, s) -> roll(living(a[0], c), !s.toLowerCase(Locale.ROOT).contains("stop")));
        effectDetailed("force %livingentities% to (:start|stop) rolling", (c, a, s) -> roll(living(a[0], c), !s.toLowerCase(Locale.ROOT).contains("stop")));
        // ---- 053 on back (panda) ----
        effectDetailed("make %livingentities% get (:on|off) (its|their) back[s]", (c, a, s) -> back(living(a[0], c), s.toLowerCase(Locale.ROOT).contains(" get on ")));
        effectDetailed("force %livingentities% to get (:on|off) (its|their) back[s]", (c, a, s) -> back(living(a[0], c), s.toLowerCase(Locale.ROOT).contains(" get on ")));
        // ---- 057 screaming (goat) ----
        effect("force %livingentities% to (start screaming|scream)", (c, a) -> scream(living(a[0], c), true));
        effect("make %livingentities% stop screaming", (c, a) -> scream(living(a[0], c), false));
        effect("force %livingentities% to stop screaming", (c, a) -> scream(living(a[0], c), false));
        // ---- 054 despawn / 039 persistence ----
        effect("force %livingentities% to despawn (on chunk unload|when far away)", (c, a) -> persist(new ArrayList<Entity>(living(a[0], c)), false));
        effect("prevent %livingentities% from despawning [on chunk unload|when far away]", (c, a) -> persist(new ArrayList<Entity>(living(a[0], c)), true));
        effect("make %entities/blocks% [:not] persist[ent]", (c, a) -> persist(Mc.entities(a[0], c), true));
        effect("make %entities/blocks% not persist[ent]", (c, a) -> persist(Mc.entities(a[0], c), false));
        effect("force %entities/blocks% to [:not] persist", (c, a) -> persist(Mc.entities(a[0], c), true));
        effect("force %entities/blocks% to not persist", (c, a) -> persist(Mc.entities(a[0], c), false));
        effect("prevent %entities/blocks% from persisting", (c, a) -> persist(Mc.entities(a[0], c), false));
        // ---- 032 pathfinding ----
        effect("make %livingentities% (pathfind|move) to[wards] %livingentity/location% [at speed %-number%]", (c, a) -> {
            Object t = a[1].one(c); double speed = Mc.num(a.length > 2 ? a[2] : null, c, 1.0);
            double x, y, z;
            if (t instanceof Entity te) { x = te.getX(); y = te.getY(); z = te.getZ(); }
            else { Loc l = Mc.locOf(t); if (l == null) return; x = l.x(); y = l.y(); z = l.z(); }
            for (LivingEntity e : living(a[0], c)) if (e instanceof Mob m) m.getNavigation().moveTo(x, y, z, speed);
        });
        effect("make %livingentities% stop (pathfinding|moving)", (c, a) -> { for (LivingEntity e : living(a[0], c)) if (e instanceof Mob m) Mc.invoke(m.getNavigation(), "stop"); });
        // ---- 082 look at (vector / location / entity) ----
        effect("(force|make) %livingentities% [to] (face [towards]|look [(at|towards)]) %vector/location/entity% [(at|with) [head] [rotation] speed %-number%] [[and] max[imum] [head] pitch %-number%]", (c, a) -> {
            Object t = a[1].one(c); Vec3 v;
            if (t instanceof Types.Vector vec) v = new Vec3(vec.x(), vec.y(), vec.z());
            else if (t instanceof Entity te) v = new Vec3(te.getX(), te.getY() + 1.0, te.getZ());
            else { Loc l = Mc.locOf(t); if (l == null) return; v = l.vec(); }
            for (LivingEntity e : living(a[0], c)) e.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, v);
        });
        // ---- 076 item entities ----
        effect("(prevent|disallow) %itementities% from (naturally despawning|despawning naturally)", (c, a) -> { for (Entity e : Mc.entities(a[0], c)) if (e instanceof ItemEntity i) i.setUnlimitedLifetime(); });
        // ---- 091 teleport towards ----
        effect("make %livingentities% teleport [randomly] towards %entity%", (c, a) -> towards(living(a[0], c), Mc.of(a[1], c, Entity.class)));
        effect("force %livingentities% to teleport [randomly] towards %entity%", (c, a) -> towards(living(a[0], c), Mc.of(a[1], c, Entity.class)));
        // ---- 097 bells (direction argument is accepted for the first hit side only when absent: always NORTH) ----
        effect("ring %blocks% [from [the]] [%-direction%]", (c, a) -> ring(a[0].all(c)));
        effect("(make|let) %entity% ring %blocks% [from [the]] [%-direction%]", (c, a) -> ring(a[1].all(c)));
        // ---- 024 / 070 blocks ----
        effectDetailed("make command block[s] %blocks% [not:(un|not )]conditional", (c, a, s) -> {
            boolean on = !(s.toLowerCase(Locale.ROOT).contains(" unconditional") || s.toLowerCase(Locale.ROOT).contains(" not conditional"));
            for (Object o : a[0].all(c)) if (o instanceof Blk b && b.state().getBlock() instanceof net.minecraft.world.level.block.CommandBlock)
                b.level().setBlock(b.pos(), b.state().setValue(net.minecraft.world.level.block.CommandBlock.CONDITIONAL, on), 3); });
        effectDetailed("update %blocks% (as|to be) %blockdata% [physics:without [neighbo[u]r[ing]|adjacent] [physics] update[s]]", (c, a, s) -> {
            BlockState st = a[1].one(c) instanceof BlockState b ? b : null;
            if (st == null) { ItemStack is = Mc.stackOf(a[1].one(c)); if (!is.isEmpty() && is.getItem() instanceof net.minecraft.world.item.BlockItem bi) st = bi.getBlock().defaultBlockState(); }
            if (st == null) throw new SkriptException("Expected block data");
            int flags = s.toLowerCase(Locale.ROOT).contains(" without ") ? 2 : 3;
            for (Object o : a[0].all(c)) if (o instanceof Blk b) b.level().setBlock(b.pos(), st, flags); });

        // ---- conditions 131: raised hands (main-hand wording registered both with and without 'main') ----
        condDetailed("[:main] hand[s] of %livingentities% (is|are) raised", (c, a, s) -> raised(a[0], c, false, false));
        condDetailed("main hand[s] of %livingentities% (is|are) raised", (c, a, s) -> raised(a[0], c, false, false));
        condDetailed("[:main] hand[s] of %livingentities% (isn't|is not|aren't|are not) raised", (c, a, s) -> raised(a[0], c, false, true));
        condDetailed("main hand[s] of %livingentities% (isn't|is not|aren't|are not) raised", (c, a, s) -> raised(a[0], c, false, true));
        condDetailed("off[ |-]hand[s] of %livingentities% (is|are) raised", (c, a, s) -> raised(a[0], c, true, false));
        condDetailed("off[ |-]hand[s] of %livingentities% (isn't|is not|aren't|are not) raised", (c, a, s) -> raised(a[0], c, true, true));
        // exact catalog (record 131) possessive wordings, same handlers
        condDetailed("%livingentities%'[s] [:main] hand[s] (is|are) raised", (c, a, s) -> raised(a[0], c, false, false));
        condDetailed("%livingentities%'[s] [:main] hand[s] (isn't|is not|aren't|are not) raised", (c, a, s) -> raised(a[0], c, false, true));
        condDetailed("%livingentities%'[s] off[ |-]hand[s] (is|are) raised", (c, a, s) -> raised(a[0], c, true, false));
        condDetailed("%livingentities%'[s] off[ |-]hand[s] (isn't|is not|aren't|are not) raised", (c, a, s) -> raised(a[0], c, true, true));

        // ---- metadata on game objects: expressions/conditions live in the engine (PumpkinBatch12) ----

        // ---- 284 custom model data (numbers, booleans, strings) ----
        expr("%itemtype% with [custom] model data %numbers/booleans/strings/colors%", a -> Expr.fn(c -> {
            ItemStack st = Mc.stackOf(a[0].one(c)); if (st.isEmpty()) return null;
            List<Float> f = new ArrayList<>(); List<Boolean> b = new ArrayList<>(); List<String> s = new ArrayList<>();
            for (Object o : a[1].all(c)) { if (o instanceof Boolean x) b.add(x); else if (o instanceof Number n) f.add(n.floatValue()); else s.add(Types.str(o)); }
            st.set(DataComponents.CUSTOM_MODEL_DATA, new net.minecraft.world.item.component.CustomModelData(f, b, s, List.of()));
            return st; }));

        // ---- 257 directions: "<n> blocks <direction> of <location>" and entity-relative forms ----
        String[][] dirs = {{"north", "north[(-| |)(east|west)][(ward(s|ly|)|er(n|ly|))]"}, {"south", "south[(-| |)(east|west)][(ward(s|ly|)|er(n|ly|))]"},
                {"east", "east[(ward(s|ly|)|er(n|ly|))]"}, {"west", "west[(ward(s|ly|)|er(n|ly|))]"},
                {"up", "(above|over|up[ward(s|ly|)])"}, {"down", "(below|under[neath]|beneath|down[ward(s|ly|)])"}};
        for (String[] d : dirs) {
            final String word = d[0];
            expr("[%-number% [(block|met(er|re))[s]] [to the]] " + d[1] + " [of] %location%", a -> Expr.fn(c -> {
                Loc l = Mc.locOf(a[a.length - 1].one(c)); if (l == null) return null;
                int[] o = PumpkinBatch12.offset(word); double n = Mc.num(a[0], c, 1.0);
                return l.add(o[0] * n, o[1] * n, o[2] * n); }));
        }
        String rel = "[%-number% [(block|met(er|re))[s]]] ";
        expr(rel + "(in[ ]front [of]|forward[s]) %location/entity%", a -> Expr.fn(c -> relative(a[0], a[1], c, 1, 0)));
        expr(rel + "(behind|backwards) %location/entity%", a -> Expr.fn(c -> relative(a[0], a[1], c, -1, 0)));
        expr(rel + "[to the] right [of] %location/entity%", a -> Expr.fn(c -> relative(a[0], a[1], c, 0, 1)));
        expr(rel + "[to the] left [of] %location/entity%", a -> Expr.fn(c -> relative(a[0], a[1], c, 0, -1)));
        for (String pfx : new String[]{"location ", "location at "}) {
            expr(pfx + "%number% block[s] (in[ ]front [of]|forward[s]) %location/entity%", a -> Expr.fn(c -> relative(a[0], a[1], c, 1, 0)));
            expr(pfx + "%number% block[s] (behind|backwards) %location/entity%", a -> Expr.fn(c -> relative(a[0], a[1], c, -1, 0)));
            expr(pfx + "%number% block[s] (to the right of|right of|to the right|right) %location/entity%", a -> Expr.fn(c -> relative(a[0], a[1], c, 0, 1)));
            expr(pfx + "%number% block[s] (to the left of|left of|to the left|left) %location/entity%", a -> Expr.fn(c -> relative(a[0], a[1], c, 0, -1)));
        }
    }

    private static Object relative(Expr num, Expr who, Ctx c, int fwd, int right) {
        Object target = who == null ? null : who.one(c);
        double n = Mc.num(num, c, 1.0);
        if (target instanceof Entity e) {
            if (!(e.level() instanceof ServerLevel lv)) return null;
            double yaw = e.getYRot();
            double[] f = PumpkinBatch12.forward(yaw), r = PumpkinBatch12.right(yaw);
            return new Loc(lv, e.getX() + (f[0] * fwd + r[0] * right) * n, e.getY(), e.getZ() + (f[2] * fwd + r[2] * right) * n, e.getYRot(), e.getXRot());
        }
        Loc l = Mc.locOf(target);
        if (l == null) return null;
        double[] f = PumpkinBatch12.forward(l.yaw()), r = PumpkinBatch12.right(l.yaw());
        return l.add((f[0] * fwd + r[0] * right) * n, 0, (f[2] * fwd + r[2] * right) * n);
    }

    private static void dead(List<LivingEntity> l, boolean on) { for (LivingEntity e : l) if (e instanceof net.minecraft.world.entity.animal.axolotl.Axolotl x) x.setPlayingDead(on); }
    private static void roll(List<LivingEntity> l, boolean on) { for (LivingEntity e : l) if (e instanceof net.minecraft.world.entity.animal.armadillo.Armadillo x) { if (on) x.rollUp(); else x.rollOut(); } }
    private static void back(List<LivingEntity> l, boolean on) { for (LivingEntity e : l) if (e instanceof net.minecraft.world.entity.animal.panda.Panda x) x.setOnBack(on); }
    private static void scream(List<LivingEntity> l, boolean on) { for (LivingEntity e : l) if (e instanceof net.minecraft.world.entity.animal.goat.Goat x) x.setScreamingGoat(on); }
    private static void persist(List<Entity> list, boolean on) {
        for (Entity e : list) if (e instanceof Mob m) { if (on) m.setPersistenceRequired(); else Mc.setField(m, Mob.class, "persistenceRequired", false); }
    }
    /** Moves each entity to a random spot within 2 blocks of the target (a deterministic "teleport towards"). */
    private static void towards(List<LivingEntity> movers, List<Entity> targets) {
        Entity t = targets.isEmpty() ? null : targets.get(0); if (t == null) return;
        Random r = new Random();
        for (LivingEntity e : movers) e.teleportTo(t.getX() + (r.nextDouble() - .5) * 4, t.getY(), t.getZ() + (r.nextDouble() - .5) * 4);
    }
    private static void ring(List<Object> blocks) {
        for (Object o : blocks) if (o instanceof Blk b && b.state().getBlock() instanceof net.minecraft.world.level.block.BellBlock bell)
            bell.attemptToRing(b.level(), b.pos(), net.minecraft.core.Direction.NORTH);
    }
    private static boolean raised(Expr who, Ctx c, boolean offhand, boolean expectedNot) {
        List<Entity> es = Mc.entities(who, c); if (es.isEmpty()) return false;
        for (Entity e : es) {
            if (!(e instanceof LivingEntity l) || !l.isUsingItem()) return expectedNot;
            if (l.getUsedItemHand().name().equalsIgnoreCase("OFF_HAND") != offhand) return expectedNot;
        }
        return !expectedNot;
    }
}

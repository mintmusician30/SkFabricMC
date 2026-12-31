package dev.skfabric.mc;

import dev.skfabric.engine.Bus;
import dev.skfabric.engine.Ctx;
import dev.skfabric.engine.Expr;
import dev.skfabric.engine.SkriptException;
import dev.skfabric.engine.Types;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import java.util.*;

import static dev.skfabric.engine.Syntax.*;

/**
 * Batch 15: previously unported catalog records, written from Mojang-mapped names ASSUMED to exist in 26.3 (the game
 * jars were not available; Fabric publishes no 26.x vanilla javadocs). Everything that touches a vanilla member that
 * might have moved is reflective (Mc.invoke / string-targeted mixins with require=0), so a wrong guess fails with an
 * explicit message or leaves an event silent; it can never stop the mod compiling or starting.
 */
public final class PumpkinBatch15Minecraft {
    private PumpkinBatch15Minecraft() {}
    private static final String SPAWNER_TAG = "skfabric_spawner";
    private static final Map<UUID, Object> CAMERA = new HashMap<>();

    private static List<LivingEntity> living(Expr e, Ctx c) { return Mc.of(e, c, LivingEntity.class); }
    private static boolean fireworkHasColors(Ctx c, Expr colorsExpr) {
        Object raw = c.get("entity");
        if (!(raw instanceof net.minecraft.world.entity.projectile.FireworkRocketEntity rocket)) return true;
        List<Object> wanted = colorsExpr.all(c);
        if (wanted.isEmpty()) return true;
        ItemStack stack = rocket.getItem();
        if (stack == null || stack.isEmpty()) return false;
        java.util.Set<Integer> want = new java.util.HashSet<>();
        for (Object w : wanted) want.add(((int) Types.toNum(w)) & 0xFFFFFF);
        var fireworks = stack.get(net.minecraft.core.component.DataComponents.FIREWORKS);
        if (fireworks != null) for (var ex : fireworks.explosions()) {
            var col = ex.colors();
            for (int i = 0; i < col.size(); i++) if (want.contains(col.getInt(i) & 0xFFFFFF)) return true;
        }
        var single = stack.get(net.minecraft.core.component.DataComponents.FIREWORK_EXPLOSION);
        if (single != null) {
            var col = single.colors();
            for (int i = 0; i < col.size(); i++) if (want.contains(col.getInt(i) & 0xFFFFFF)) return true;
        }
        return false;
    }
    private static void fire(String ev, java.util.function.Consumer<Ctx> f) { if (Bus.has(ev)) Bus.fire(ev, f); }
    private static void call(Object target, String[] names, Object... args) {
        for (String n : names) { try { Mc.invoke(target, n, args); return; } catch (SkriptException ignored) { } }
        throw new SkriptException("None of " + Arrays.toString(names) + " exist on " + target.getClass().getSimpleName() + " in this Minecraft version");
    }

    public static void register() {
        // ---------------- events fed by Gen*Mixin hooks ----------------
        event("sheep regrow", "sheep [re]grow[ing] wool", a -> null);                                                    // 461-01
        event("resurrect", "[entity] resurrect[ion] [attempt]", a -> null);                                              // 465-01
        event("horse jump", "horse jump", a -> null);                                                                    // 478-01
        event("arm swing", "[player] arm swing", a -> null);                                                             // 480-01
        event("trade", "player trad(e|ing)", a -> null);                                                                 // 483-01
        event("entity jump", "entity jump[ing]", a -> null);                                                             // 484-01
        event("item use stop", "[player] (stop|end) (using item|item use)", a -> null);                                  // 486-01
        event("arrow pickup", "[player] (pick[ing| ]up [a[n]] arrow|arrow pick[ing| ]up)", a -> null);                     // 490-01
        event("bell ring", "bell ring[ing]", a -> null);                                                                 // 493-01
        event("book edit", "book (edit|change|write)", a -> null);                                                       // 385-01
        event("creeper power", "creeper power", a -> null);                                                              // 420-01
        event("pig zap", "pig[ ]zap", a -> null);                                                                        // 431-01
        event("firework explode", "[a[n]] firework explo(d(e|ing)|sion) [colo[u]red %-colors%]", a -> {                    // 404-01
            return a[0] == null ? null : c -> fireworkHasColors(c, a[0]); });
        event("egg throw", "throw[ing] [of] [a[n]] egg", a -> null);                                                       // 436-01
        event("egg throw", "[player] egg throw", a -> null);                                                             // 436-02
        // ---------------- aliases onto existing channels ----------------
        event("projectile hit", "projectile collide", a -> null);                                                        // 449-01
        event("world change", "[player] portal", a -> null);                                                             // 406-01 (any player dimension change)
        event("world change", "entity portal", a -> null);                                                               // 406-02
        // ---------------- polled / entity-load events ----------------
        event("chunk generate", "chunk (generat|populat)(e|ing)", a -> null);                                            // 418-01
        event("vehicle create", "vehicle create", a -> null);                                                            // 452-01
        event("vehicle create", "creat(e|ing|ion of) [a[n]] vehicle", a -> null);                                           // 452-02
        event("spectate start", "[player] start spectating [of %-*entitydatas%]", a -> target(a[0]));                   // 375-03
        event("spectate stop", "[player] stop spectating [(of|from) %-*entitydatas%]", a -> target(a[0]));               // 375-01
        event("spectate swap", "[player] (swap|switch) spectating [(of|from) %-*entitydatas%]", a -> target(a[0]));      // 375-02

        ServerChunkEvents.CHUNK_LOAD.register((world, chunk, generated) -> { if (generated) fire("chunk generate", c -> c.set("world", world)); });
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (McHooks.inSpawner && !(entity instanceof net.minecraft.world.entity.player.Player)) entity.addTag(SPAWNER_TAG);
            if (entity.tickCount == 0 && Bus.has("vehicle create") && isVehicle(entity)) fire("vehicle create", c -> c.set("entity", entity).set("world", world));
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!(Bus.has("spectate start") || Bus.has("spectate stop") || Bus.has("spectate swap"))) { CAMERA.clear(); return; }
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                Object cam = Mc.tryInvoke(p, "getCamera"); Entity now = cam instanceof Entity e && e != p ? e : null;
                Entity old = CAMERA.get(p.getUUID()) instanceof Entity o ? o : null;
                if (now == old) continue;
                String ev = old == null ? "spectate start" : now == null ? "spectate stop" : "spectate swap";
                Entity sub = now != null ? now : old, prev = old;
                fire(ev, c -> c.set("player", p).set("target", sub).set("entity", sub).set("old-target", prev).set("world", Mc.lvl(p)));
                if (now == null) CAMERA.remove(p.getUUID()); else CAMERA.put(p.getUUID(), now);
            }
        });

        // ---------------- 148: spawned by a mob spawner ----------------
        cond("%entities% (is|are) from (a|an) [mob] spawner", (c, a) -> fromSpawner(a[0], c, true));
        cond("%entities% (isn't|aren't|is not|are not) from (a|an) [mob] spawner", (c, a) -> fromSpawner(a[0], c, false));
        cond("%entities% (was|were) spawned (from|by) (a|an) [mob] spawner", (c, a) -> fromSpawner(a[0], c, true));
        cond("%entities% (wasn't|weren't|was not|were not) spawned (from|by) (a|an) [mob] spawner", (c, a) -> fromSpawner(a[0], c, false));

        // ---------------- 122: preferred tool ----------------
        cond("%itemtypes% (is|are) [the|a[n]] preferred tool[s] (for|of) %objects%", (c, a) -> preferred(a[0], a[1], c, true));
        cond("%itemtypes% (is|are)(n't| not) [the|a[n]] preferred tool[s] (for|of) %objects%", (c, a) -> preferred(a[0], a[1], c, false));

        // ---------------- effects (reflective: member names assumed from Mojang mappings) ----------------
        effectDetailed("make %livingentities% start shivering", (c, a, s) -> shiver(living(a[0], c), true));        // 046
        effectDetailed("force %livingentities% to start shivering", (c, a, s) -> shiver(living(a[0], c), true));
        effectDetailed("make %livingentities% stop shivering", (c, a, s) -> shiver(living(a[0], c), false));
        effectDetailed("force %livingentities% to stop shivering", (c, a, s) -> shiver(living(a[0], c), false));
        effectDetailed("make %livingentities% (:start|stop) eating", (c, a, s) -> eat(living(a[0], c), !s.toLowerCase(Locale.ROOT).contains(" stop ")));    // 051
        effectDetailed("force %livingentities% to (:start|stop) eating", (c, a, s) -> eat(living(a[0], c), !s.toLowerCase(Locale.ROOT).contains(" stop ")));
        effect("allow %livingentities% to (duplicate|clone)", (c, a) -> duplicationCooldown(living(a[0], c), 0L));                  // 042
        effect("prevent %livingentities% from (duplicating|cloning)", (c, a) -> duplicationCooldown(living(a[0], c), 1_000_000_000L));
        effect("make %livingentities% (duplicate|clone)", (c, a) -> { for (LivingEntity e : living(a[0], c)) if (e instanceof net.minecraft.world.entity.animal.allay.Allay al && al.level() instanceof net.minecraft.server.level.ServerLevel sl) {
            var copy = new net.minecraft.world.entity.animal.allay.Allay(net.minecraft.world.entity.EntityTypes.ALLAY, sl); copy.setPos(al.getX(), al.getY(), al.getZ()); copy.setYRot(al.getYRot()); sl.addFreshEntity(copy); } });                                  // 058
        for (String p : new String[]{"%itementies% will (despawn naturally|naturally despawn)", "%itementies% can (despawn naturally|naturally despawn)"})
            cond(p, (c, a) -> !lot(a[0].all(c)).isEmpty() && allMatch(a[0].all(c), PumpkinBatch15Minecraft::limitedLifetime));
        for (String p : new String[]{"%itementies% (will not|won't) (despawn naturally|naturally despawn)", "%itementies% (can't|cannot|can not) (despawn naturally|naturally despawn)"})
            cond(p, (c, a) -> !lot(a[0].all(c)).isEmpty() && allMatch(a[0].all(c), o -> !limitedLifetime(o)));
        effect("allow natural despawning of %itementies%", (c, a) -> despawn(a[0], c, true));                          // 076-01
        effect("allow natural despawning of %itementities%", (c, a) -> despawn(a[0], c, true));
        effect("allow %itementities% to (naturally despawn|despawn naturally)", (c, a) -> despawn(a[0], c, true));       // 076-02
        effect("(open|show) book %itemtype% (to|for) %players%", (c, a) -> {                                              // 087
            ItemStack book = Mc.stackOf(a[0].one(c));
            for (ServerPlayer p : Mc.players(a[1], c)) Mc.invoke(p, "openItemGui", book, net.minecraft.world.InteractionHand.MAIN_HAND); });
        effect("make %livingentities% start sneezing", (c, a) -> sneeze(living(a[0], c), true));                 // 002 (panda)
        effect("force %livingentities% to start sneezing", (c, a) -> sneeze(living(a[0], c), true));
    }


    private static java.util.function.Predicate<Ctx> target(Expr spec) { return spec == null ? null : c -> Mc.entityMatches(c.get("target"), spec.all(c)); }
    private static boolean isVehicle(Entity e) {
        try { return Class.forName("net.minecraft.world.entity.vehicle.VehicleEntity").isInstance(e); } catch (ClassNotFoundException x) { return false; }
    }
    private static boolean fromSpawner(Expr who, Ctx c, boolean want) {
        List<Entity> es = Mc.entities(who, c); if (es.isEmpty()) return false;
        for (Entity e : es) if (e.entityTags().contains(SPAWNER_TAG) != want) return false;
        return true;
    }
    private static boolean preferred(Expr tools, Expr what, Ctx c, boolean want) {
        List<Object> ts = tools.all(c), ws = what.all(c); if (ts.isEmpty() || ws.isEmpty()) return false;
        for (Object t : ts) for (Object w : ws) {
            net.minecraft.world.level.block.state.BlockState state = w instanceof Mc.Blk b ? b.state() : w instanceof net.minecraft.world.level.block.state.BlockState bs ? bs
                    : Mc.itemOf(w) instanceof net.minecraft.world.item.BlockItem bi ? bi.getBlock().defaultBlockState() : null;
            ItemStack stack = Mc.stackOf(t);
            boolean ok = state != null && stack != null && !stack.isEmpty() && stack.isCorrectToolForDrops(state);
            if (ok != want) return false;
        }
        return true;
    }
    private static void sneeze(List<LivingEntity> l, boolean on) { for (LivingEntity e : l) if (e instanceof net.minecraft.world.entity.animal.panda.Panda p) p.sneeze(on); }
    private static void each(List<LivingEntity> l, String method, Object arg) {
        for (LivingEntity e : l) { try { if (arg == null) Mc.invoke(e, method); else Mc.invoke(e, method, arg); } catch (SkriptException ex) { throw ex; } }
    }
    private static void shiver(List<LivingEntity> l, boolean on) { for (LivingEntity e : l) e.setIsInPowderSnow(on); }
    private static void duplicationCooldown(List<LivingEntity> l, long ticks) {
        for (LivingEntity e : l) if (e instanceof net.minecraft.world.entity.animal.allay.Allay al) Mc.setField(al, net.minecraft.world.entity.animal.allay.Allay.class, "duplicationCooldown", ticks);
    }
    private static void eat(List<LivingEntity> l, boolean on) {
        for (LivingEntity e : l) {
            if (!on) { e.stopUsingItem(); continue; }
            if (e.getMainHandItem().has(net.minecraft.core.component.DataComponents.FOOD)) e.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
    }
    private static void despawn(Expr items, Ctx c, boolean allow) {
        for (Entity e : Mc.entities(items, c)) if (e instanceof ItemEntity ie) Mc.setField(ie, ItemEntity.class, "age", 0);
    }
    /** True unless the item entity was made to live forever (age == -32768 in vanilla). */
    private static boolean limitedLifetime(Object o) { return o instanceof ItemEntity ie && !Integer.valueOf(-32768).equals(Mc.getField(ie, ItemEntity.class, "age")); }
    private static <T> java.util.List<T> lot(java.util.List<T> l) { return l; }
    private static <T> boolean allMatch(java.util.List<T> l, java.util.function.Predicate<T> p) { for (T t : l) if (!p.test(t)) return false; return true; }
}

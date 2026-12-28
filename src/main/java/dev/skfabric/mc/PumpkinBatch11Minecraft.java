package dev.skfabric.mc;

import dev.skfabric.engine.Ctx;
import dev.skfabric.engine.Expr;
import dev.skfabric.engine.SkriptException;
import dev.skfabric.engine.Types;
import dev.skfabric.mc.Mc.Blk;
import dev.skfabric.mc.Mc.Loc;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

import java.util.*;
import java.util.function.Predicate;

import static dev.skfabric.engine.Syntax.*;

/**
 * Pumpkin catalog batch 11, Minecraft-facing records. Reuses only APIs already used by compile-checked batches
 * (Mc helpers, Container, BeehiveBlockEntity, Mob.setLeashedTo, FabricLoader) plus reflection (Mc.tryInvoke) for APIs
 * that moved between 26.x snapshots. NOT compiled against 26.3 jars and NOT run on a live server.
 */
public final class PumpkinBatch11Minecraft {
    private PumpkinBatch11Minecraft() {}

    private static Predicate<Ctx> blockTyped(Expr spec) { return spec == null ? null : c -> Mc.itemMatches(c.get("block"), spec.all(c)); }
    private static Predicate<Ctx> healFilter(Expr[] a, int ei, int ri) {
        Expr ent = a.length > ei ? a[ei] : null, reason = a.length > ri ? a[ri] : null;
        return c -> {
            if (ent != null && !Mc.entityMatches(c.get("entity"), ent.all(c))) return false;
            if (reason == null) return true;
            Object r = c.get("heal-reason"); if (r == null) r = c.get("reason");
            if (r == null) return true;
            String got = Types.str(r);
            for (Object want : reason.all(c)) if (got.equalsIgnoreCase(Types.str(want))) return true;
            return false;
        };
    }
    private static Predicate<Ctx> worldIn(Expr spec) { return spec == null ? null : c -> spec.all(c).contains(c.get("world")); }
    private static Predicate<Ctx> entityIs(Expr spec, String key) { return spec == null ? null : c -> Mc.entityMatches(c.get(key), spec.all(c)); }

    public static void register() {
        // ---------------- events: exact catalog patterns onto live channels, with real filters ----------------
        event("block burn", "[block] burn[ing] [[of] %-itemtypes/blockdatas%]", a -> blockTyped(a[0]));                 // 392-01
        event("block fade", "[block] fad(e|ing) [[of] %-itemtypes/blockdatas%]", a -> blockTyped(a[0]));                // 394-01
        event("block grow", "(plant|crop|block) grow[(th|ing)] [[of] %-itemtypes%]", a -> blockTyped(a[0]));            // 398-01
        event("held slot change", "[player['s]] (tool|item held|held item) chang(e|ing)", a -> null);                    // 439-01
        event("server start", "(server|skript) (start|load|enable)", a -> null);                                         // 505-01
        event("server stop", "(server|skript) (stop|unload|disable)", a -> null);                                        // 505-02
        event("shoot", "%entitydatas% shoot[ing] (bow|projectile)", a -> entityIs(a[0], "shooter"));                     // 380-01
        event("world load", "world load[ing] [of %-worlds%]", a -> worldIn(a[0]));                                       // 531-01
        event("world unload", "world unload[ing] [of %-worlds%]", a -> worldIn(a[0]));                                   // 530-01
        event("teleport", "[%entitytypes%] teleport[ing]", a -> entityIs(a[0], "player"));                               // 376-01
        event("heal", "heal[ing] [of %-entitydatas%] [(from|due to|by) %-healreasons%]", a -> healFilter(a, 0, 1)); // 388-01
        event("heal", "%entitydatas% heal[ing] [(from|due to|by) %-healreasons%]", a -> healFilter(a, 0, 1));         // 388-02

        // ---------------- conditions ----------------
        cond("plugin[s] %strings% (is|are)(n't| not) enabled", (c, a) -> {                                              // 153-01
            List<Object> ids = a[0].all(c); if (ids.isEmpty()) return false;
            for (Object id : ids) if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded(Types.str(id))) return false;
            return true; });
        cond("%offlineplayers% [(has|have|did)] [already] play[ed] [on (this|the) server] (before|already)", (c, a) -> playedBefore(a[0], c, true));            // 133-00
        cond("%offlineplayers% (has not|hasn't|have not|haven't|did not|didn't) [(already|yet)] play[ed] [on (this|the) server] (before|already|yet)", (c, a) -> playedBefore(a[0], c, false)); // 133-01
        cond("%blocks%'[s] entity storage (is|are) full", (c, a) -> beehive(a[0].all(c), true));                         // 119-01
        cond("[the] entity storage of %blocks% (isn't|is not|aren't|are not) full", (c, a) -> beehive(a[0].all(c), false)); // 119-02
        cond("%blocks%'[s] entity storage (isn't|is not|aren't|are not) full", (c, a) -> beehive(a[0].all(c), false));   // 119-03

        // ---------------- effects ----------------
        effect("shear %livingentities%", (c, a) -> shear(Mc.of(a[0], c, LivingEntity.class), true));                    // 094-01
        effect("un[-]shear %livingentities%", (c, a) -> shear(Mc.of(a[0], c, LivingEntity.class), false));              // 094-02
        effect("make %entity% (leash|lead) %entities%", (c, a) -> {                                                      // 037-01
            Entity holder = Mc.of(a[0], c, Entity.class).stream().findFirst().orElse(null);
            if (holder == null) return;
            for (Entity e : Mc.entities(a[1], c)) if (e instanceof Mob m) m.setLeashedTo(holder, true); });
        effect("un(leash|lead) [holder of] %entities%", (c, a) -> {                                                      // 037-02
            for (Entity e : Mc.entities(a[0], c)) if (e instanceof Mob) Mc.tryInvoke(e, "dropLeash"); });
        effect("enable PvP [in %worlds%]", (c, a) -> pvp(true));                                                         // 090-00 (PvP is a server-wide game rule)
        effect("disable PvP [in %worlds%]", (c, a) -> pvp(false));                                                       // 090-01

        // ---------------- expressions ----------------
        expr("[the] [1:(real|default)|2:(fake|shown|displayed)] max[imum] player[s] [count|amount|number|size]", a -> Expr.fn(c -> maxPlayers())); // 215-00
        expr("[the] [1:(real|default)|2:(fake|shown|displayed)] max[imum] (count|amount|number|size) of players", a -> Expr.fn(c -> maxPlayers())); // 215-01
        expr("[the] [(1:(real|default)|2:(fake|shown|displayed))] [online] player (count|amount|number)", a -> Expr.fn(c -> online()));            // 352-00
        expr("[the] [(1:(real|default)|2:(fake|shown|displayed))] (count|amount|number|size) of online players", a -> Expr.fn(c -> online()));    // 352-01
        expr("entit(y|ies) from %uuids%", a -> c -> {                                                                    // 286-01
            List<Object> out = new ArrayList<>(); if (Mc.server == null) return out;
            for (Object o : a[0].all(c)) {
                UUID id; try { id = UUID.fromString(Types.str(o)); } catch (IllegalArgumentException e) { continue; }
                for (ServerLevel l : Mc.server.getAllLevels()) { Entity e = l.getEntity(id); if (e != null) { out.add(e); break; } }
            }
            return out; });
        expr("%inventory%'[s] slot[s] %numbers%", a -> c -> slots(a[0].one(c), a[1].all(c)));                          // 316-01
        exprDetailed("%itemtype% (named|with name[s]) %string%", (a, source) -> {                                         // 198-00 (text input)
            if (source != null && source.contains(" with lore ")) return null; // let the `with lore` expression handle the full item
            return Expr.fn(c -> {
                ItemStack base = Mc.stackOf(a[0].one(c)); if (base == null || base.isEmpty()) return null;
                ItemStack st = base.copy();
                st.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, SkriptTextComponentParity.toComponent(a[1].one(c)));
                return st;
            });
        });
        expr("[the] [amount of] slots of %inventories%", a -> c -> sizes(a[0].all(c), 1));                              // 242 (slots)
        expr("%inventories%'[s] [amount of] slots", a -> c -> sizes(a[0].all(c), 1));
        expr("[the] [amount of] rows of %inventories%", a -> c -> sizes(a[0].all(c), 9));                               // 242 (rows)
        expr("%inventories%'[s] [amount of] rows", a -> c -> sizes(a[0].all(c), 9));
        expr("%vector% [to location] in %world% with yaw %number% and pitch %number%", a -> Expr.fn(c -> vecLoc(a[0].one(c), a[1].one(c), Types.toNum(a[2].one(c)), Types.toNum(a[3].one(c))))); // 304-02
        expr("location (from|of) %vector% in %world%", a -> Expr.fn(c -> vecLoc(a[0].one(c), a[1].one(c), 0, 0)));      // 304-01
        expr("location (from|of) %vector% in %world% with yaw %number% and pitch %number%", a -> Expr.fn(c -> vecLoc(a[0].one(c), a[1].one(c), Types.toNum(a[2].one(c)), Types.toNum(a[3].one(c))))); // 304-03
    }

    private static Object maxPlayers() { return Mc.server == null ? null : (Object) (double) Mc.server.getMaxPlayers(); }
    private static Object online() { return Mc.server == null ? null : (Object) (double) Mc.server.getPlayerCount(); }

    private static Object vecLoc(Object v, Object w, double yaw, double pitch) {
        if (v instanceof Types.Vector vec && w instanceof ServerLevel lv) return new Loc(lv, vec.x(), vec.y(), vec.z(), (float) yaw, (float) pitch);
        return null;
    }
    private static List<Object> slots(Object inv, List<Object> idx) {
        List<Object> out = new ArrayList<>();
        net.minecraft.world.Container ct = inv instanceof net.minecraft.world.Container x ? x : inv instanceof ServerPlayer p ? p.getInventory() : null;
        if (ct == null) return out;
        for (Object n : idx) { int i = (int) Types.toNum(n); if (i >= 0 && i < ct.getContainerSize()) out.add(ct.getItem(i)); }
        return out;
    }
    private static List<Object> sizes(List<Object> invs, int divisor) {
        List<Object> out = new ArrayList<>();
        for (Object o : invs) {
            net.minecraft.world.Container ct = o instanceof net.minecraft.world.Container x ? x : o instanceof ServerPlayer p ? p.getInventory() : null;
            if (ct != null) out.add((double) Math.max(1, ct.getContainerSize() / divisor));
        }
        return out;
    }
    private static boolean playedBefore(Expr who, Ctx c, boolean want) {
        List<Object> all = who.all(c); if (all.isEmpty()) return false;
        for (Object o : all) {
            UUID id = o instanceof ServerPlayer p ? p.getUUID() : null;
            if (id == null) try { id = UUID.fromString(Types.str(o)); } catch (IllegalArgumentException e) { return false; }
            boolean seen = dev.skfabric.engine.Vars.GLOBAL.get("__seen::" + id) != null;   // written by McEvents on every join
            if (seen != want) return false;
        }
        return true;
    }
    private static boolean beehive(List<Object> blocks, boolean full) {
        if (blocks.isEmpty()) return false;
        for (Object o : blocks) {
            if (!(o instanceof Blk b) || !(b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.BeehiveBlockEntity hive)) return false;
            if (hive.isFull() != full) return false;
        }
        return true;
    }
    private static void shear(List<LivingEntity> list, boolean sheared) {
        for (LivingEntity e : list) if (e instanceof net.minecraft.world.entity.animal.sheep.Sheep) Mc.tryInvoke(e, "setSheared", sheared);
    }
    private static void pvp(boolean on) {
        if (Mc.server != null) Mc.server.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.PVP, on, Mc.server);
    }
}

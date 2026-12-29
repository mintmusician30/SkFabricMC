package dev.skfabric.mc;

import dev.skfabric.engine.Ctx;
import dev.skfabric.engine.Expr;
import dev.skfabric.engine.SkriptException;
import dev.skfabric.engine.Types;
import dev.skfabric.mc.Mc.Blk;
import dev.skfabric.mc.Mc.Loc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
 * Pumpkin catalog Batch 8, Minecraft-facing records. Everything here is compiled against the
 * real 26.3 server classes; none of it has been run on a live server.
 */
public final class PumpkinBatch9Minecraft {
    private PumpkinBatch9Minecraft() {}
    private static List<LivingEntity> living(Expr e, Ctx c) { return Mc.of(e, c, LivingEntity.class); }
    private static List<Entity> ents(Expr e, Ctx c) { return Mc.entities(e, c); }
    private static Expr arg(Expr[] a, int i) { return i < a.length ? a[i] : null; }
    private static long ticks(Expr e, Ctx c, long def) {
        if (e == null) return def; Object o = e.one(c);
        return o instanceof Types.Timespan t ? t.ticks() : o == null ? def : (long) (Types.toNum(o) * 20);
    }

    public static void register() {
        dev.skfabric.engine.PumpkinBatch9EventAliases.register();
        registerMore();
        // Effect 26: set fire to entities.
        effect("set fire to %entities% [for %timespan%]", (c, a) -> {
            int t = (int) Math.min(Integer.MAX_VALUE, ticks(arg(a, 1), c, 100));
            for (Entity e : ents(a[0], c)) e.setRemainingFireTicks(Math.max(0, t));
        });
        // Effect 39: persistence of mobs.
        effectDetailed("make %entities% persist[ent]", (c, a, s) -> persist(ents(a[0], c), true));
        effectDetailed("make %entities% not persist[ent]", (c, a, s) -> persist(ents(a[0], c), false));
        effect("make %livingentities% despawn[able] (on chunk unload|when far away)", (c, a) -> persist(new ArrayList<>(living(a[0], c)), false));
        // Effect 37: leash.
        effect("(leash|lead) %entities% to %entity%", (c, a) -> {
            Entity holder = Mc.of(a[1], c, Entity.class).stream().findFirst().orElse(null);
            if (holder == null) return;
            for (Entity e : ents(a[0], c)) if (e instanceof Mob m) m.setLeashedTo(holder, true);
        });
        // Effect 32: pathfind.
        effect("make %livingentities% (pathfind|move) to[wards] %location% [at speed %number%]", (c, a) -> {
            Loc l = Mc.needLoc(a[1], c); double speed = Mc.num(arg(a, 2), c, 1.0);
            for (LivingEntity e : living(a[0], c)) if (e instanceof Mob m) m.getNavigation().moveTo(l.x(), l.y(), l.z(), speed);
        });
        // Effect 82: look at.
        effect("(force|make) %livingentities% [to] (face [towards]|look [(at|towards)]) %location%", (c, a) -> {
            Loc l = Mc.needLoc(a[1], c);
            for (LivingEntity e : living(a[0], c)) e.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, l.vec());
        });
        // Effect 72: stop the server.
        effect("(stop|shut[ ]down) [the] server", (c, a) -> { if (Mc.server != null) Mc.server.halt(false); });
        // Effect 76: item entities never despawn.
        effect("(prevent|disallow) %entities% from (naturally despawning|despawning naturally)", (c, a) -> {
            for (Entity e : ents(a[0], c)) if (e instanceof ItemEntity i) i.setUnlimitedLifetime();
        });
        // Effect 95: dye items.
        effect("(dye|colo[u]r|paint) %itemtypes% %color%", (c, a) -> {
            int rgb = colorRgb(a[1].one(c));
            for (Object o : a[0].all(c)) Mc.liveStack(o, "Dyeing").set(DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(rgb));   // real item, not a copy
        });
        // Effect 70: set block data with/without neighbour updates.
        effect("update %blocks% (as|to be) %blockdata%", (c, a) -> setBlocks(a[0].all(c), a[1].one(c), 3));
        effect("update %blocks% (as|to be) %blockdata% without [neighbo[u]r[ing]|adjacent] [physics] update[s]", (c, a) -> setBlocks(a[0].all(c), a[1].one(c), 2));
        // Effect 90: PvP toggle.
        effect("enable PvP", (c, a) -> { if (Mc.server != null) Mc.server.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.PVP, true, Mc.server); });
        effect("disable PvP", (c, a) -> { if (Mc.server != null) Mc.server.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.PVP, false, Mc.server); });

        // Condition 133/149 style checks that map to server state.
        cond("chunk[s] %location% (is|are) loaded", (c, a) -> chunkLoaded(a[0], c, true));
        cond("chunk[s] %location% (is|are) (n't|not) loaded", (c, a) -> chunkLoaded(a[0], c, false));
        cond("%offlineplayers/strings% (is|are) banned", (c, a) -> banned(a[0], c, true));
        cond("%offlineplayers/strings% (isn't|is not|aren't|are not) banned", (c, a) -> banned(a[0], c, false));

        // Expressions.
        expr("[the] [(real|default)] max[imum] player[s] [count|amount|number|size]", a -> Expr.fn(c -> Mc.server == null ? null : (Object) (double) Mc.server.getMaxPlayers()));
        expr("[the] [online] player (count|amount|number)", a -> Expr.fn(c -> Mc.server == null ? null : (Object) (double) Mc.server.getPlayerCount()));
        expr("%number% of %itemstacks%", a -> c -> {
            Object nv = a[0].one(c);
            if (!(nv instanceof Number)) return List.of();
            List<Object> out = new ArrayList<>(); int n = (int) Types.toNum(nv);
            for (Object o : a[1].all(c)) { ItemStack st = Mc.stackOf(o).copy(); if (st.isEmpty()) continue; st.setCount(Math.max(1, Math.min(st.getMaxStackSize() * 64, n))); out.add(st); }
            return out; });
        expr("[a[n]] (plain|unmodified) %itemtype%", a -> Expr.fn(c -> { ItemStack st = Mc.stackOf(a[0].one(c)); return st.isEmpty() ? null : new ItemStack(st.getItem(), st.getCount()); }));
        expr("unbreakable %itemtypes%", a -> c -> unbreakable(a[0].all(c), true));
        expr("breakable %itemtypes%", a -> c -> unbreakable(a[0].all(c), false));
        expr("%itemtype% with [custom] model data %number%", a -> Expr.fn(c -> {
            ItemStack st = Mc.stackOf(a[0].one(c)).copy(); if (st.isEmpty()) return null;
            st.set(DataComponents.CUSTOM_MODEL_DATA, new net.minecraft.world.item.component.CustomModelData(List.of((float) Types.toNum(a[1].one(c))), List.of(), List.of(), List.of()));
            return st; }));
        expr("[:offline ]player[s] from %strings%", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) { try { ServerPlayer p = Mc.server == null ? null : Mc.server.getPlayerList().getPlayer(UUID.fromString(Types.str(o))); if (p != null) out.add(p); } catch (IllegalArgumentException ignored) {} }
            return out; });
        expr("%vector% to location in %world%", a -> Expr.fn(c -> {
            Object v = a[0].one(c), w = a[1].one(c);
            if (v instanceof Types.Vector vec && w instanceof ServerLevel lv) return new Loc(lv, vec.x(), vec.y(), vec.z(), 0, 0);
            return null; }));
        expr("[the] slot[s] %numbers% of %inventory%", a -> c -> {
            List<Object> out = new ArrayList<>(); Object inv = a[1].one(c);
            if (inv instanceof net.minecraft.world.Container ct) for (Object n : a[0].all(c)) { int i = (int) Types.toNum(n); if (i >= 0 && i < ct.getContainerSize()) out.add(ct.getItem(i)); }
            return out; });
        expr("[the] (nearest|closest) player [[relative] to %location%]", a -> Expr.fn(c -> {
            Loc l;
            if (a[0] != null) l = Mc.needLoc(a[0], c);
            else {
                Object base = c.get("location"); if (base == null) base = c.get("player"); if (base == null) base = c.get("entity");
                if (base == null) {
                    ServerPlayer self = Mc.eventPlayer(c);
                    l = self == null ? null : Mc.loc(self);
                } else l = Mc.locOf(base);
            }
            if (l == null) { var online = Mc.online(); if (!online.isEmpty()) l = Mc.loc(online.get(0)); }
            if (l == null) throw new SkriptException("No location to measure the nearest player from");
            ServerPlayer best = null; double bd = Double.MAX_VALUE;
            for (ServerPlayer p : Mc.online()) { if (p.level() != l.level()) continue; double d = p.distanceToSqr(l.vec()); if (d < bd) { bd = d; best = p; } }
            return best; }));
    }


    // Filtered Pumpkin event variants, registered with real filters (never ignored).
    private static java.util.function.Predicate<Ctx> typed(Expr spec, String key) {
        return spec == null ? null : c -> Mc.itemMatches(c.get(key), spec.all(c));
    }
    private static java.util.function.Predicate<Ctx> entityTyped(Expr spec, String key) {
        return spec == null ? null : c -> Mc.entityMatches(c.get(key), spec.all(c));
    }

    private static void registerMore() {
        event("break", "[block] (break[ing]|1¦min(e|ing)) [[of] %-itemtypes/blockdatas%]", a -> typed(a[0], "block"));
        dev.skfabric.engine.Syntax.alias("event", "[block] (break[ing]|1¦min(e|ing)) [[of] %-itemtypes/blockdatas%]", "[block] break[ing] [[of] %-itemtypes/blockdatas%]", false);
        dev.skfabric.engine.Syntax.alias("event", "[block] (break[ing]|1¦min(e|ing)) [[of] %-itemtypes/blockdatas%]", "[block] min(e|ing) [[of] %-itemtypes/blockdatas%]", false);
        event("place", "[block] (plac(e|ing)|build[ing]) [[of] %-itemtypes/blockdatas%]", a -> typed(a[0], "block"));
        event("consume", "[player] ((eat|drink)[ing]|consum(e|ing)) [[of] %-itemtypes%]", a -> typed(a[0], "item"));
        event("craft", "[player] craft[ing] [[of] %-itemtypes%]", a -> typed(a[0], "item"));
        event("item pickup", "[(player|1¦entity)] (pick[ ]up|picking up) [[of] %-itemtypes%]", a -> typed(a[0], "item"));
        event("item drop", "[player|1:entity] drop[ping] [[of] %-itemtypes%]", a -> typed(a[0], "item"));
        event("death", "death [of %-entitydatas%]", a -> entityTyped(a[0], "victim"));
        event("spawn", "spawn[ing] [of %-entitydatas%]", a -> entityTyped(a[0], "entity"));
        event("damage", "damag(e|ing) [of %-entitydata%] [by %-entitydata%]", a -> {
            if (a[0] == null && a[1] == null) return null;
            return c -> (a[0] == null || Mc.entityMatches(c.get("victim"), a[0].all(c))) && (a[1] == null || Mc.entityMatches(c.get("attacker"), a[1].all(c)));
        });

        // Effects on specific vanilla mobs.
        effect("make %livingentities% (start playing|play) dead", (c, a) -> { for (LivingEntity e : living(a[0], c)) if (e instanceof net.minecraft.world.entity.animal.axolotl.Axolotl x) x.setPlayingDead(true); });
        effect("make %livingentities% stop playing dead", (c, a) -> { for (LivingEntity e : living(a[0], c)) if (e instanceof net.minecraft.world.entity.animal.axolotl.Axolotl x) x.setPlayingDead(false); });
        effect("make %livingentities% (start rolling|roll)", (c, a) -> { for (LivingEntity e : living(a[0], c)) if (e instanceof net.minecraft.world.entity.animal.armadillo.Armadillo x) x.rollUp(); });
        effect("make %livingentities% stop rolling", (c, a) -> { for (LivingEntity e : living(a[0], c)) if (e instanceof net.minecraft.world.entity.animal.armadillo.Armadillo x) x.rollOut(); });
        effect("make %livingentities% get on (its|their) back[s]", (c, a) -> { for (LivingEntity e : living(a[0], c)) if (e instanceof net.minecraft.world.entity.animal.panda.Panda x) x.setOnBack(true); });
        effect("make %livingentities% get off (its|their) back[s]", (c, a) -> { for (LivingEntity e : living(a[0], c)) if (e instanceof net.minecraft.world.entity.animal.panda.Panda x) x.setOnBack(false); });
        effect("make %livingentities% (start screaming|scream)", (c, a) -> { for (LivingEntity e : living(a[0], c)) if (e instanceof net.minecraft.world.entity.animal.goat.Goat x) x.setScreamingGoat(true); });
        // Effect 97: ring bells.
        effect("ring %blocks%", (c, a) -> {
            for (Object o : a[0].all(c)) if (o instanceof Blk b && b.state().getBlock() instanceof net.minecraft.world.level.block.BellBlock bell)
                bell.attemptToRing(b.level(), b.pos(), net.minecraft.core.Direction.NORTH);
        });
        // Effect 24: command-block conditional mode.
        effect("make command block[s] %blocks% conditional", (c, a) -> conditional(a[0].all(c), true));
        effect("make command block[s] %blocks% (un|not )conditional", (c, a) -> conditional(a[0].all(c), false));
        // Effect 91: random teleport within a small radius (chorus-fruit style).
        effect("make %livingentities% (randomly teleport|teleport randomly)", (c, a) -> {
            Random r = new Random();
            for (LivingEntity e : living(a[0], c)) {
                if (!(e.level() instanceof ServerLevel lv)) continue;
                for (int i = 0; i < 16; i++) {
                    double dx = (r.nextDouble() - .5) * 16, dy = r.nextInt(16) - 8, dz = (r.nextDouble() - .5) * 16;
                    if (lv.noCollision(e, e.getBoundingBox().move(dx, dy, dz))) { e.teleportTo(e.getX() + dx, e.getY() + dy, e.getZ() + dz); break; }
                }
            }
        });
        // Effect 71: respawn dead players.
        effect("force %players% to respawn", (c, a) -> {
            if (Mc.server == null) return;
            for (ServerPlayer p : Mc.players(a[0], c)) if (p.isDeadOrDying()) Mc.server.getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
        });
        // Effect 10: resource packs (empty hash = client does not verify).
        effect("send [the] resource pack [from [[the] URL]] %string% to %players%", (c, a) -> {
            String url = Mc.str(a[0], c);
            UUID id = UUID.nameUUIDFromBytes(url.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            for (ServerPlayer p : Mc.players(a[1], c)) p.connection.send(new net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket(id, url, "", false, Optional.empty()));
        });

        // Conditions.
        cond("[the] entity storage of %blocks% (is|are) full", (c, a) -> beehive(a[0].all(c), true));
        cond("[the] entity storage of %blocks% (is|are) (n't|not) full", (c, a) -> beehive(a[0].all(c), false));
        cond("running minecraft %string%", (c, a) -> versionCompare(Mc.str(a[0], c)) == 0);
        cond("running below minecraft %string%", (c, a) -> versionCompare(Mc.str(a[0], c)) < 0);
        cond("plugin[s] %strings% (is|are) enabled", (c, a) -> {
            List<Object> ids = a[0].all(c); if (ids.isEmpty()) return false;
            for (Object id : ids) if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded(Types.str(id))) return false;
            return true; });
    }

    private static void conditional(List<Object> blocks, boolean on) {
        for (Object o : blocks) if (o instanceof Blk b && b.state().getBlock() instanceof net.minecraft.world.level.block.CommandBlock)
            b.level().setBlock(b.pos(), b.state().setValue(net.minecraft.world.level.block.CommandBlock.CONDITIONAL, on), 3);
    }
    private static boolean beehive(List<Object> blocks, boolean full) {
        if (blocks.isEmpty()) return false;
        for (Object o : blocks) {
            if (!(o instanceof Blk b) || !(b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.BeehiveBlockEntity hive)) return false;
            if (hive.isFull() != full) return false;
        }
        return true;
    }
    /** Numeric dotted-version comparison of the running game against the requested one. */
    static int versionCompare(String wanted) {
        String have = net.minecraft.SharedConstants.getCurrentVersion().name();
        String[] x = have.split("[^0-9]+"), y = wanted.trim().split("[^0-9]+");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length && !x[i].isEmpty() ? Integer.parseInt(x[i]) : 0, q = i < y.length && !y[i].isEmpty() ? Integer.parseInt(y[i]) : 0;
            if (p != q) return Integer.compare(p, q);
        }
        return 0;
    }

    private static void persist(List<Entity> list, boolean on) {
        for (Entity e : list) if (e instanceof Mob m) { if (on) m.setPersistenceRequired(); else Mc.setField(m, Mob.class, "persistenceRequired", false); }
    }
    private static int colorRgb(Object o) {
        if (o instanceof Number n) return n.intValue() & 0xFFFFFF;
        String s = Types.str(o).toLowerCase(Locale.ROOT).replace(' ', '_');
        return switch (s) { case "red" -> 0xAA0000; case "green" -> 0x00AA00; case "blue" -> 0x0000AA; case "yellow" -> 0xFFFF55; case "white" -> 0xFFFFFF; case "black" -> 0; case "orange" -> 0xFFAA00; case "purple" -> 0xAA00AA; case "pink" -> 0xFF55FF; case "gray", "grey" -> 0xAAAAAA; case "cyan", "aqua" -> 0x00AAAA; default -> { try { yield Integer.parseInt(s.replace("#", ""), 16) & 0xFFFFFF; } catch (NumberFormatException e) { throw new SkriptException("Unknown colour '" + s + "'"); } } };
    }
    private static void setBlocks(List<Object> blocks, Object data, int flags) {
        BlockState st = data instanceof BlockState b ? b : null;
        if (st == null) { ItemStack is = Mc.stackOf(data); if (!is.isEmpty() && is.getItem() instanceof net.minecraft.world.item.BlockItem bi) st = bi.getBlock().defaultBlockState(); }
        if (st == null) throw new SkriptException("Expected block data");
        for (Object o : blocks) if (o instanceof Blk b) b.level().setBlock(b.pos(), st, flags);
    }
    private static boolean chunkLoaded(Expr locs, Ctx c, boolean want) {
        List<Object> all = locs.all(c); if (all.isEmpty()) return false; boolean res = true;
        for (Object o : all) { Loc l = Mc.locOf(o); boolean loaded = l != null && l.level().hasChunkAt(l.pos()); res &= loaded == want; }
        return res;
    }
    private static boolean banned(Expr who, Ctx c, boolean want) {
        if (Mc.server == null) return false; List<Object> all = who.all(c); if (all.isEmpty()) return false; boolean res = true;
        for (Object o : all) {
            String name = o instanceof ServerPlayer p ? p.getGameProfile().name() : Types.str(o);
            boolean b = Mc.server.getPlayerList().getBans().getEntries().stream().anyMatch(e -> String.valueOf(e.getUser()).contains(name));
            res &= b == want;
        }
        return res;
    }
    private static List<Object> unbreakable(List<Object> in, boolean on) {
        List<Object> out = new ArrayList<>();
        for (Object o : in) { ItemStack st = Mc.stackOf(o).copy(); if (st.isEmpty()) continue; if (on) st.set(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE); else st.remove(DataComponents.UNBREAKABLE); out.add(st); }
        return out;
    }
}

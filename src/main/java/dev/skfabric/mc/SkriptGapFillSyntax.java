package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Blk;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.enchantment.Enchantment;
import java.util.concurrent.ConcurrentHashMap;
import dev.skfabric.mc.Mc.Loc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.nio.charset.StandardCharsets;
import java.util.*;

import static dev.skfabric.engine.Syntax.*;
import static dev.skfabric.engine.SkriptPropertyParity.add;

/**
 * Real handlers for the remaining Skript/SkBee wording gaps that are not property aliases.
 * Compiled against the 26.3 server jar. Everything here is source-tested; item/player-dependent
 * getters still need a live game check for visual behaviour.
 */
public final class SkriptGapFillSyntax {
    private SkriptGapFillSyntax() {}

    public record EnchOffer(Holder<Enchantment> enchantment, int level, int cost) {}
    private static final Map<UUID, UUID> LAST_ATTACK = new ConcurrentHashMap<>(), LAST_INTERACT = new ConcurrentHashMap<>(), LAST_CLICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> TIME_ATTACK = new ConcurrentHashMap<>(), TIME_INTERACT = new ConcurrentHashMap<>(), TIME_CLICK = new ConcurrentHashMap<>();

    private static void recordHit(Entity entity, ServerPlayer p, Map<UUID, UUID> who, Map<UUID, Long> when) {
        if (entity == null || p == null) return;
        who.put(entity.getUUID(), p.getUUID());
        when.put(entity.getUUID(), System.currentTimeMillis());
    }
    public static void registerHooks() {
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (player instanceof ServerPlayer p && hand == InteractionHand.MAIN_HAND) recordHit(entity, p, LAST_ATTACK, TIME_ATTACK);
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (player instanceof ServerPlayer p && hand == InteractionHand.MAIN_HAND) {
                recordHit(entity, p, LAST_INTERACT, TIME_INTERACT);
                recordHit(entity, p, LAST_CLICK, TIME_CLICK);
            }
            return InteractionResult.PASS;
        });
    }
    private static List<Object> lastPlayers(Expr entities, Ctx c, Map<UUID, UUID> who) {
        List<Object> out = new ArrayList<>();
        for (Object o : entities.all(c)) if (o instanceof Entity e && Mc.server != null) {
            UUID id = who.get(e.getUUID());
            ServerPlayer p = id == null ? null : Mc.server.getPlayerList().getPlayer(id);
            if (p != null) out.add(p);
        }
        return out;
    }
    private static EnchantmentMenu enchMenu(Ctx c) {
        Object o = c.get("enchant-menu");
        if (o == null) o = c.get("menu");
        return o instanceof EnchantmentMenu m ? m : null;
    }
    private static List<Object> enchOffers(EnchantmentMenu m) {
        List<Object> out = new ArrayList<>();
        if (m == null) return out;
        for (int i = 0; i < 3; i++) {
            int id = m.enchantClue[i];
            if (id <= 0) continue;
            int level = Math.max(1, m.levelClue[i] + 1);
            int cost = m.costs[i];
            if (Mc.server != null) Mc.server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).get(id).ifPresent(h -> out.add(new EnchOffer(h, level, cost)));
        }
        return out;
    }
    private static Object memoryValue(LivingEntity le, Object mem) {
        if (!(mem instanceof net.minecraft.world.entity.ai.memory.MemoryModuleType<?> mt)) return null;
        Object brain = Mc.tryInvoke(le, "getBrain");
        if (brain == null) return null;
        Object got = Mc.tryInvoke(brain, "getMemory", mt);
        Object v = got instanceof Optional<?> o ? o.orElse(null) : got;
        if (v instanceof BlockPos bp) return new Loc(Mc.lvl(le), bp.getX(), bp.getY(), bp.getZ(), 0f, 0f);
        return v;
    }

    private static Object field(Object o, String name) {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) {
            try { var f = k.getDeclaredField(name); f.setAccessible(true); return f.get(o); }
            catch (ReflectiveOperationException | RuntimeException e) { /* next */ }
        }
        return null;
    }
    private static void setField(Object o, String name, Object v) {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) {
            try { var f = k.getDeclaredField(name); f.setAccessible(true); f.set(o, v); return; }
            catch (ReflectiveOperationException | RuntimeException e) { /* next */ }
        }
    }
    private static ServerLevel level(Expr e, Ctx c) {
        if (e == null) return Mc.overworld();
        Object o = e.one(c);
        if (o instanceof ServerLevel l) return l;
        return Mc.world(Types.str(o));
    }
    private static double num(Object o, double fallback) {
        if (o == null) return fallback;
        try { return Types.toNum(o); } catch (RuntimeException e) { return fallback; }
    }
    private static Objective objective(Object o, Ctx c) {
        if (o instanceof Objective ob) return ob;
        if (Mc.server == null) return null;
        return Mc.server.getScoreboard().getObjective(Types.str(o));
    }
    private static Scoreboard board(Object o) {
        if (o instanceof Scoreboard s) return s;
        return Mc.server == null ? null : Mc.server.getScoreboard();
    }
    private static String entry(Object o) { return o instanceof Entity e ? e.getScoreboardName() : Types.str(o); }
    private static UUID uuidOf(Object o) {
        if (o == null) return UUID.randomUUID();
        if (o instanceof Entity e) return e.getUUID();
        if (o instanceof UUID u) return u;
        String s = Types.str(o).trim();
        try { return UUID.fromString(s); }
        catch (IllegalArgumentException e) { return UUID.nameUUIDFromBytes(("OfflinePlayer:" + s).getBytes(StandardCharsets.UTF_8)); }
    }
    private static Object nbtValue(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        if (o instanceof Boolean b) return b;
        if (o instanceof String s) return s;
        return o;
    }
    private static void collectNbt(Object tag, String path, List<Object> out) {
        if (tag instanceof CompoundTag ct) {
            int idx = path.indexOf(';');
            if (idx < 0) idx = path.indexOf(':');
            if (idx > 0) {
                String head = path.substring(0, idx), tail = path.substring(idx + 1);
                if (ct.contains(head)) collectNbt(ct.get(head), tail, out);
                return;
            }
            if (ct.contains(path)) out.add(nbtTagValue(ct.get(path)));
        }
    }
    private static Object nbtTagValue(net.minecraft.nbt.Tag tag) {
        if (tag instanceof net.minecraft.nbt.ByteArrayTag a) { List<Object> l = new ArrayList<>(); for (byte b : a.getAsByteArray()) l.add((double) b); return l; }
        if (tag instanceof net.minecraft.nbt.IntArrayTag a) { List<Object> l = new ArrayList<>(); for (int b : a.getAsIntArray()) l.add((double) b); return l; }
        if (tag instanceof net.minecraft.nbt.LongArrayTag a) { List<Object> l = new ArrayList<>(); for (long b : a.getAsLongArray()) l.add((double) b); return l; }
        if (tag instanceof net.minecraft.nbt.ListTag a) { List<Object> l = new ArrayList<>(); for (int i = 0; i < a.size(); i++) l.add(nbtTagValue(a.get(i))); return l; }
        return AdditionalMinecraft.nbtValue(tag);
    }
    private static List<Object> toList(Object v) {
        if (v instanceof Collection<?> col) return new ArrayList<>(col);
        if (v instanceof Object[] arr) return new ArrayList<>(Arrays.asList(arr));
        List<Object> l = new ArrayList<>(); l.add(v); return l;
    }
    private static byte[] toByteArray(Object v) {
        List<Object> l = toList(v); byte[] a = new byte[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = (byte) Types.toNum(l.get(i));
        return a;
    }
    private static int[] toIntArray(Object v) {
        List<Object> l = toList(v); int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = (int) Types.toNum(l.get(i));
        return a;
    }
    private static long[] toLongArray(Object v) {
        List<Object> l = toList(v); long[] a = new long[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = (long) Types.toNum(l.get(i));
        return a;
    }

    public static void register() {
        // ------------------------------------------------------------------ engine-level location wording
        expr("[the] (location|position) at [\\(][x[ ][=[ ]]]%number%, [y[ ][=[ ]]]%number%, [and] [z[ ][=[ ]]]%number%[\\)] [[(in|of) [[the] world]] %string%]",
                a -> Expr.fn(c -> new Loc(level(a[3], c), Types.toNum(a[0].one(c)), Types.toNum(a[1].one(c)), Types.toNum(a[2].one(c)), 0f, 0f)));

        // ------------------------------------------------------------------ item fire resistance wording
        exprDetailed("%itemtype% with[:out] fire[ ]resistance", (a, src) -> Expr.fn(c -> {
            boolean on = !src.toLowerCase(Locale.ROOT).contains("without");
            ItemStack base = Mc.stackOf(a[0].one(c));
            if (base == null) return null;
            ItemStack copy = base.copy();
            Mc.setFireResistant(copy, on);
            return copy;
        }));

        // ------------------------------------------------------------------ dust/brush state on suspicious blocks
        String dustKeys = "dusted stage|dust stage|brushing stage|brush stage|dusted value|dusted progress|dusted progression|brushing value|brushing progress|brushing progression|brush value|brush progress|brush progression|dust value|dust progress|dust progression|maximum dusted stage|max dusted stage|maximum dust stage|max dust stage|maximum brushing stage|max brushing stage|maximum brush stage|max brush stage|maximum brushed stage|max brushed stage|maximum dusted value|max dusted value|maximum brush value|max brush value|maximum dust value|max dust value|maximum dusted progress|max dusted progress|maximum dusted progression|max dusted progression|maximum dust progress|max dust progress|maximum dust progression|max dust progression|maximum brushing progress|max brushing progress|maximum brushing progression|max brushing progression|maximum brush progress|max brush progress|maximum brush progression|max brush progression";
        Props.def(dustKeys, o -> {
            if (!(o instanceof Blk b)) return null;
            Object be = b.level().getBlockEntity(b.pos());
            if (!(be instanceof BrushableBlockEntity)) return null;
            int count = field(be, "brushCount") instanceof Number n ? n.intValue() : 0;
            return (double) Math.min(3, Math.max(0, count / 3));
        }, (o, v) -> {
            if (!(o instanceof Blk b) || v == null) return;
            Object be = b.level().getBlockEntity(b.pos());
            if (!(be instanceof BrushableBlockEntity)) return;
            int stage = (int) Math.max(0, Math.min(3, Types.toNum(v)));
            setField(be, "brushCount", stage * 3);
            if (be instanceof net.minecraft.world.level.block.entity.BlockEntity blockEntity) blockEntity.setChanged();
        });

        // ------------------------------------------------------------------ projectile hit/attached block
        Props.def("attached block|attached blocks|hit block|hit blocks", o ->
                o instanceof Projectile p && p.onGround() ? new Blk(Mc.lvl(p), p.blockPosition()) : null, null);

        // ------------------------------------------------------------------ bee target flower / allay target jukebox
        Props.def("target flower|target flowers", o -> {
            if (!(o instanceof Blk b)) return null;
            Object be = b.level().getBlockEntity(b.pos());
            if (!(be instanceof BeehiveBlockEntity)) return null;
            Object pos = field(be, "savedFlowerPos");
            if (!(pos instanceof BlockPos bp)) return null;
            return new Loc(b.level(), bp.getX(), bp.getY(), bp.getZ(), 0f, 0f);
        }, null);
        Props.def("target jukebox|target jukeboxes", o -> {
            if (!(o instanceof Allay a)) return null;
            Object pos = field(a, "jukeboxPos");
            if (!(pos instanceof BlockPos bp)) return null;
            return new Loc(Mc.lvl(a), bp.getX(), bp.getY(), bp.getZ(), 0f, 0f);
        }, null);

        // ------------------------------------------------------------------ anvil repair cost on inventories/items/menus
        add("anvil repair cost|anvil item repair cost|maximum repair cost|max repair cost|anvil maximum repair cost|anvil item maximum repair cost|repair cost", o -> {
            if (o instanceof net.minecraft.world.inventory.AnvilMenu m) return (Object) (double) m.getCost();
            if (o instanceof ItemStack s) return s.isEmpty() ? null : (Object) (double) s.getOrDefault(DataComponents.REPAIR_COST, 0);
            if (o instanceof Container cont) {
                ItemStack s = cont.getContainerSize() > 1 ? cont.getItem(1) : ItemStack.EMPTY;
                return s.isEmpty() ? null : (Object) (double) s.getOrDefault(DataComponents.REPAIR_COST, 0);
            }
            return null;
        }, (o, v) -> {
            if (v == null) return;
            if (o instanceof ItemStack s) { if (!s.isEmpty()) s.set(DataComponents.REPAIR_COST, Math.max(0, (int) Types.toNum(v))); return; }
            if (o instanceof Container cont) {
                ItemStack s = cont.getContainerSize() > 1 ? cont.getItem(1) : ItemStack.EMPTY;
                if (!s.isEmpty()) s.set(DataComponents.REPAIR_COST, Math.max(0, (int) Types.toNum(v)));
            }
        });

        Props.def("maximum charges|max charges", o -> o instanceof Blk b && b.level().getBlockState(b.pos()).hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.RESPAWN_ANCHOR_CHARGES) ? (Object) 4d : null, null);
        Props.def("maximum sea pickles|max sea pickles|maximum sea pickle|max sea pickle|maximum sea pickle count|max sea pickle count|maximum sea pickle amount|max sea pickle amount", o -> o instanceof Blk b && b.level().getBlockState(b.pos()).hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.PICKLES) ? (Object) 4d : null, null);
        Props.def("minimum sea pickles|min sea pickles|minimum sea pickle|min sea pickle|minimum sea pickle count|min sea pickle count|minimum sea pickle amount|min sea pickle amount", o -> o instanceof Blk b && b.level().getBlockState(b.pos()).hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.PICKLES) ? (Object) 1d : null, null);

        // ------------------------------------------------------------------ armor slots expression
        for (String pat : new String[]{
                "[the] (%-*equipmentslots%|[the] armo[u]r[s]) [item:item[s]] of %livingentities%",
                "%livingentities%'[s] (%-*equipmentslots%|[the] armo[u]r[s]) [item:item[s]]"}) {
            exprDetailed(pat, (a, src) -> Expr.fn(c -> {
                List<LivingEntity> living = Mc.of(a[1], c, LivingEntity.class);
                List<Object> out = new ArrayList<>();
                if (living.isEmpty()) return out;
                List<net.minecraft.world.entity.EquipmentSlot> slots = new ArrayList<>();
                if (src.toLowerCase(Locale.ROOT).contains("armor") || src.toLowerCase(Locale.ROOT).contains("armour")) {
                    slots.addAll(List.of(net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                            net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET));
                } else {
                    for (Object o : a[0].all(c)) {
                        String s = Types.str(o).trim().toLowerCase(Locale.ROOT).replace(' ', '_');
                        try {
                            slots.add(s.contains("_") ? net.minecraft.world.entity.EquipmentSlot.valueOf(s.toUpperCase(Locale.ROOT))
                                    : net.minecraft.world.entity.EquipmentSlot.valueOf(s.equals("hand") ? "MAINHAND" : s.toUpperCase(Locale.ROOT)));
                        } catch (IllegalArgumentException ignored) { }
                    }
                }
                for (LivingEntity le : living) for (var sl : slots) {
                    ItemStack st = le.getItemBySlot(sl);
                    if (!st.isEmpty()) out.add(st);
                }
                return out;
            }));
        }

        // ------------------------------------------------------------------ merchant recipe exact wording
        exprDetailed("(ingredients|1:result [item]) of merchant recipe %merchantrecipe%", (a, src) -> Expr.fn(c -> {
            List<Object> out = new ArrayList<>();
            boolean result = src.toLowerCase(Locale.ROOT).contains("result");
            for (Object o : a[0].all(c)) {
                if (!(o instanceof MerchantOffer m)) continue;
                if (result) out.add(m.getResult());
                else {
                    out.add(m.getBaseCostA());
                    if (!m.getCostB().isEmpty()) out.add(m.getCostB());
                }
            }
            return out;
        }));

        // ------------------------------------------------------------------ scoreboard additions
        for (String pat : new String[]{"(:string|entity) team entries of %teams%", "%teams%'[s] (:string|entity) team entries"}) {
            exprDetailed(pat, (a, src) -> new Expr() {
                @Override public List<Object> all(Ctx c) {
                    List<Object> out = new ArrayList<>();
                    boolean entities = src.toLowerCase(Locale.ROOT).contains("entity");
                    for (Object o : a[0].all(c)) {
                        if (!(o instanceof PlayerTeam t)) continue;
                        for (String s : t.getPlayers()) {
                            if (entities && Mc.server != null) {
                                ServerPlayer p = Mc.server.getPlayerList().getPlayerByName(s);
                                out.add(p != null ? p : s);
                            } else out.add(s);
                        }
                    }
                    return out;
                }
                @Override public boolean changeable() { return true; }
                @Override public void change(Ctx c, Expr.Mode m, List<Object> v) {
                    if (Mc.server == null) return;
                    Scoreboard sb = Mc.server.getScoreboard();
                    for (Object o : a[0].all(c)) {
                        if (!(o instanceof PlayerTeam t)) continue;
                        if (m == Mode.SET || m == Mode.DELETE) for (String s : new ArrayList<>(t.getPlayers())) sb.removePlayerFromTeam(s, t);
                        for (Object x : v) {
                            if (m == Mode.REMOVE) sb.removePlayerFromTeam(entry(x), t);
                            else if (m != Mode.DELETE) sb.addPlayerToTeam(entry(x), t);
                        }
                    }
                }
            });
        }
        expr("%teams%'[s] team option %teamoption%", a -> c -> {
            String opt = Types.str(a[1].one(c)).toLowerCase(Locale.ROOT).replace('_', ' ');
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) if (o instanceof PlayerTeam t) out.add(switch (opt) {
                case "name tag visibility" -> t.getNameTagVisibility().name;
                case "death message visibility" -> t.getDeathMessageVisibility().name;
                case "collision rule" -> t.getCollisionRule().name;
                default -> throw new SkriptException("Unknown team option '" + opt + "'");
            });
            return out;
        });
        expr("objectives (from|by) criteria[s] %criterias% [(of|from) %scoreboards%]", a -> Expr.fn(c -> {
            List<Object> out = new ArrayList<>();
            if (Mc.server == null) return out;
            List<Scoreboard> boards = new ArrayList<>();
            if (a[1] == null) boards.add(Mc.server.getScoreboard());
            else for (Object o : a[1].all(c)) { Scoreboard sb = board(o); if (sb != null) boards.add(sb); }
            for (Object o : a[0].all(c)) {
                ObjectiveCriteria cr = o instanceof ObjectiveCriteria x ? x : ObjectiveCriteria.byName(Types.str(o)).orElse(null);
                if (cr == null) continue;
                for (Scoreboard sb : boards) for (Objective ob : sb.getObjectives()) if (ob.getCriteria().equals(cr)) out.add(ob);
            }
            return out;
        }));
        expr("objective with id %string% with [criteria] %criteria/string% named %string% [(for|of|from) %scoreboard%] [with render[ ]type %-rendertype%] [(with|in) [display[ ]slot] %-displayslot%]", a -> Expr.fn(c -> {
            if (Mc.server == null) throw new SkriptException("The server is not running");
            Scoreboard sb = a[3] == null ? Mc.server.getScoreboard() : board(a[3].one(c));
            if (sb == null) sb = Mc.server.getScoreboard();
            String id = Types.str(a[0].one(c));
            Objective existing = sb.getObjective(id);
            if (existing != null) return existing;
            Object co = a[1].one(c);
            ObjectiveCriteria crit = co instanceof ObjectiveCriteria oc ? oc : ObjectiveCriteria.byName(Types.str(co)).orElseThrow(() -> new SkriptException("Unknown criteria '" + Types.str(co) + "'"));
            ObjectiveCriteria.RenderType rt = ObjectiveCriteria.RenderType.INTEGER;
            if (a[4] != null) {
                String rs = Types.str(a[4].one(c)).trim().toUpperCase(Locale.ROOT);
                try { rt = ObjectiveCriteria.RenderType.valueOf(rs); } catch (IllegalArgumentException ignored) { }
            }
            Objective ob = sb.addObjective(id, crit, Mc.text(Types.str(a[2].one(c))), rt, true, null);
            if (a[5] != null) {
                String ds = Types.str(a[5].one(c)).trim().toLowerCase(Locale.ROOT).replace(' ', '_').replace("playerlist", "list").replace("belowname", "below_name");
                for (DisplaySlot slot : DisplaySlot.values()) if (slot.getSerializedName().equals(ds)) sb.setDisplayObjective(slot, ob);
            }
            return ob;
        }));
        expr("number format of %objective% [for %-entities/strings%]", a -> Expr.fn(c -> {
            Objective ob = objective(a[0].one(c), c);
            if (ob == null) return null;
            Object fmt = ob.numberFormat();
            if (fmt == null) return "blank";
            String n = fmt.getClass().getSimpleName().toLowerCase(Locale.ROOT);
            return n.contains("blank") ? "blank" : n.contains("fixed") ? "fixed" : n.contains("styled") ? "styled" : n;
        }));

        // ------------------------------------------------------------------ game event radius
        expr("game[ ]event radius", a -> new Expr() {
            @Override public List<Object> all(Ctx c) { Object v = c.get("radius"); return List.of(v == null ? 0d : num(v, 0)); }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Expr.Mode m, List<Object> v) {
                double old = num(c.get("radius"), 0), d = v.isEmpty() ? 0 : num(v.get(0), 0);
                double next = switch (m) { case SET -> d; case ADD -> old + d; case REMOVE -> old - d; case DELETE -> 0; };
                c.set("radius", Math.max(0, next));
            }
        });

        // ------------------------------------------------------------------ advancement progress for players
        Types.resolver("advancement|advancements", raw -> {
            if (Mc.server == null) return null;
            Identifier key = Identifier.parse(raw.trim().contains(":") ? raw.trim() : "minecraft:" + raw.trim());
            return Mc.server.getAdvancements().get(key);
        });
        expr("advancement progress of %advancement% (for|of) %players%", a -> Expr.fn(c -> {
            List<Object> out = new ArrayList<>();
            Object ao = a[0].one(c);
            net.minecraft.advancements.AdvancementHolder h = ao instanceof net.minecraft.advancements.AdvancementHolder x ? x : null;
            if (h == null && Mc.server != null) {
                String raw = Types.str(ao);
                try { Identifier id = Identifier.parse(raw.contains(":") ? raw : "minecraft:" + raw); h = Mc.server.getAdvancements().get(id); }
                catch (RuntimeException e) { h = null; }
            }
            if (h == null) return out;
            for (ServerPlayer p : Mc.players(a[1], c)) {
                var pr = p.getAdvancements().getOrStartProgress(h);
                out.add((double) (pr.getPercent() * 100f));
            }
            return out;
        }));

        // ------------------------------------------------------------------ NBT uuid + tag value
        exprDetailed("uuid (int array[(1: as string)]|2:most[ bits]|3:least[ bits]) [(from|of) %-offlineplayer/entity%]", (a, src) -> Expr.fn(c -> {
            UUID u = uuidOf(a[0] == null ? null : a[0].one(c));
            String low = src.toLowerCase(Locale.ROOT);
            if (low.contains("most")) return (double) u.getMostSignificantBits();
            if (low.contains("least")) return (double) u.getLeastSignificantBits();
            List<Object> ints = new ArrayList<>();
            ints.add((double) ((u.getMostSignificantBits() >> 32) & 0xFFFFFFFFL));
            ints.add((double) (u.getMostSignificantBits() & 0xFFFFFFFFL));
            ints.add((double) ((u.getLeastSignificantBits() >> 32) & 0xFFFFFFFFL));
            ints.add((double) (u.getLeastSignificantBits() & 0xFFFFFFFFL));
            if (low.contains("as string")) return ints.stream().map(x -> String.valueOf((long) ((Number) x).doubleValue())).reduce((x, y) -> x + "," + y).orElse("");
            return ints;
        }));
        Types.resolver("nbttype|nbttypes", raw -> {
            String t = raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+tag$", "").replaceAll("\\s+data$", "");
            t = t.replaceAll("\\s+", " ");
            return switch (t) {
                case "integer" -> "int";
                case "number" -> "double";
                case "byte", "short", "int", "long", "float", "double", "string", "boolean",
                     "compound", "byte array", "int array", "long array", "uuid",
                     "double list", "float list", "long list", "int list", "compound list", "string list" -> t;
                default -> null;
            };
        });
        for (String typedPattern : new String[]{"%nbttype% %string% of %nbtcompound%", "%nbttype% tag %string% of %nbtcompound%"}) {
        expr(typedPattern, a -> new Expr() {
            private String key(Ctx c) { return Types.str(a[1].one(c)); }
            @Override public List<Object> all(Ctx c) {
                List<Object> out = new ArrayList<>();
                for (Object o : a[2].all(c)) collectNbt(o, key(c), out);
                return out;
            }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Expr.Mode m, List<Object> v) {
                String rawType = Types.str(a[0].one(c)).toLowerCase(Locale.ROOT).replaceAll("\\s+tag$", "").trim();
                List<CompoundTag> touched = new ArrayList<>();
                for (Object o : a[2].all(c)) {
                    if (!(o instanceof CompoundTag ct)) continue;
                    touched.add(ct);
                    String k = key(c);
                    if (m == Mode.DELETE) { ct.remove(k); continue; }
                    Object val = v.isEmpty() ? null : v.get(0);
                    if (val == null) { ct.remove(k); continue; }
                    if (rawType.equals("string")) { ct.putString(k, Types.str(val)); continue; }
                    if (rawType.equals("boolean")) { ct.putBoolean(k, Types.truthy(val)); continue; }
                    if (rawType.equals("byte")) { ct.putByte(k, (byte) num(val, 0)); continue; }
                    if (rawType.equals("short")) { ct.putShort(k, (short) num(val, 0)); continue; }
                    if (rawType.equals("int")) { ct.putInt(k, (int) num(val, 0)); continue; }
                    if (rawType.equals("long")) { ct.putLong(k, (long) num(val, 0)); continue; }
                    if (rawType.equals("float")) { ct.putFloat(k, (float) num(val, 0)); continue; }
                    if (rawType.equals("double")) { ct.putDouble(k, num(val, 0)); continue; }
                    if (rawType.equals("compound")) { ct.put(k, val instanceof CompoundTag t ? t.copy() : AdditionalMinecraft.toNbtTag(val)); continue; }
                    if (rawType.equals("byte array")) {
                        if (val instanceof net.minecraft.nbt.ByteArrayTag b) { ct.put(k, b); continue; }
                        byte[] arr = toByteArray(val); ct.putByteArray(k, arr); continue;
                    }
                    if (rawType.equals("int array")) {
                        if (val instanceof net.minecraft.nbt.IntArrayTag b) { ct.put(k, b); continue; }
                        ct.putIntArray(k, toIntArray(val)); continue;
                    }
                    if (rawType.equals("long array")) {
                        if (val instanceof net.minecraft.nbt.LongArrayTag b) { ct.put(k, b); continue; }
                        ct.putLongArray(k, toLongArray(val)); continue;
                    }
                    if (rawType.equals("uuid")) {
                        try {
                            UUID u = val instanceof UUID x ? x : UUID.fromString(Types.str(val));
                            ct.putIntArray(k, new int[]{(int) (u.getMostSignificantBits() >> 32), (int) u.getMostSignificantBits(), (int) (u.getLeastSignificantBits() >> 32), (int) u.getLeastSignificantBits()});
                        } catch (IllegalArgumentException e) { ct.putString(k, Types.str(val)); }
                        continue;
                    }
                    String elem = rawType.endsWith(" list") ? rawType.substring(0, rawType.length() - 5) : "";
                    if (!elem.isEmpty()) {
                        List<Object> items = new ArrayList<>();
                        if (val instanceof Collection<?> col) items.addAll(col); else if (val instanceof Object[] arr) items.addAll(Arrays.asList(arr)); else items.add(val);
                        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
                        for (Object item : items) {
                            if (elem.equals("compound")) list.add(item instanceof CompoundTag t ? t.copy() : AdditionalMinecraft.toNbtTag(item));
                            else list.add(AdditionalMinecraft.toNbtTag(item));
                        }
                        ct.put(k, list);
                        continue;
                    }
                    if (rawType.contains("byte")) ct.putByte(k, (byte) num(val, 0));
                    else if (rawType.contains("short")) ct.putShort(k, (short) num(val, 0));
                    else if (rawType.contains("float")) ct.putFloat(k, (float) num(val, 0));
                    else if (rawType.contains("double")) ct.putDouble(k, num(val, 0));
                    else if (rawType.contains("long")) ct.putLong(k, (long) num(val, 0));
                    else if (rawType.contains("int")) ct.putInt(k, (int) num(val, 0));
                    else if (rawType.contains("bool")) ct.putBoolean(k, Types.truthy(val));
                    else ct.putString(k, Types.str(val));
                }
                if (!touched.isEmpty() && a[2].changeable()) {
                    try { a[2].change(c, Mode.SET, new ArrayList<>(touched)); } catch (RuntimeException ignored) { /* read-only target */ }
                }
            }
        });
        }

        // ------------------------------------------------------------------ item amount / named items and inventories
        expr("%number% of %itemstacks/itemtypes/entitytypes/particles%", a -> Expr.fn(c -> {
            int n = Math.max(0, (int) Types.toNum(a[0].one(c)));
            List<Object> out = new ArrayList<>();
            for (Object o : a[1].all(c)) {
                ItemStack st = Mc.stackOf(o);
                if (st != null) { ItemStack cp = st.copy(); cp.setCount(n); out.add(cp); }
                else for (int i = 0; i < n; i++) out.add(o);
            }
            return out;
        }));
        exprDetailed("%itemtype/inventorytype% (named|with name[s]) %textcomponent%", (a, source) -> {
            if (source != null && source.contains(" with lore ")) return null; // `item named ... with lore ...` belongs to the with-lore expression
            return Expr.fn(c -> {
                Object title = a[1].one(c);
                String name = SkriptTextComponentParity.toComponent(title).getString();
                Object o = a[0].one(c);
                ItemStack st = Mc.stackOf(o);
                if (st != null) {
                    ItemStack cp = st.copy(); cp.set(DataComponents.CUSTOM_NAME, SkriptTextComponentParity.toComponent(title)); return cp;
                }
                int rows = 3;
                try { Object r = Mc.tryInvoke(o, "getDefaultSize"); if (r instanceof Number num) rows = (int) num.doubleValue() / 9; } catch (RuntimeException ignored) { }
                return chest(name, rows);
            });
        });

        // ------------------------------------------------------------------ entity state properties
        for (String pat : new String[]{"[the] no[( |-)](clip|physics) (state|mode) of %entities%", "%entities%'[s] no[( |-)](clip|physics) (state|mode)"}) {
            expr(pat, a -> new Expr() {
                @Override public List<Object> all(Ctx c) { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof Entity e) out.add(e.noPhysics); return out; }
                @Override public boolean changeable() { return true; }
                @Override public void change(Ctx c, Expr.Mode m, List<Object> v) {
                    for (Object o : a[0].all(c)) if (o instanceof Entity e) {
                        boolean cur = e.noPhysics, d = !v.isEmpty() && Types.truthy(v.get(0));
                        e.noPhysics = switch (m) { case SET -> d; case DELETE -> false; case ADD -> cur || d; case REMOVE -> cur && !d; };
                    }
                }
            });
        }
        for (String pat : new String[]{"[the] tick[ing] state of %entities%", "%entities%'[s] tick[ing] state"}) {
            expr(pat, a -> Expr.fn(c -> {
                List<Object> out = new ArrayList<>();
                for (Object o : a[0].all(c)) if (o instanceof Entity e) {
                    Object r = Mc.tryInvoke(e, "isTicking"); if (r == null) r = Mc.tryInvoke(e, "isAlwaysTicking");
                    out.add(r instanceof Boolean b ? b : !e.isRemoved());
                }
                return out;
            }));
        }
        for (String pat : new String[]{"[the] charging attack of %livingentities%", "%livingentities%'[s] charging attack"}) {
            expr(pat, a -> Expr.fn(c -> {
                List<Object> out = new ArrayList<>();
                for (Object o : a[0].all(c)) if (o instanceof LivingEntity le) {
                    Object r = Mc.tryInvoke(le, "isChargingAttack"); if (r == null) r = field(le, "isChargingAttack");
                    if (r instanceof Boolean b) out.add(b);
                }
                return out;
            }));
        }
        for (String pat : new String[]{"[the] (collision|collidable) status of %livingentities%", "%livingentities%'[s] (collision|collidable) status"}) {
            expr(pat, a -> Expr.fn(c -> {
                List<Object> out = new ArrayList<>();
                for (Object o : a[0].all(c)) if (o instanceof LivingEntity le) {
                    Object r = Mc.tryInvoke(le, "isColliding"); if (r instanceof Boolean b) out.add(b);
                }
                return out;
            }));
        }

        // ------------------------------------------------------------------ mob path targets and slot indexes
        for (String pat : new String[]{"[the] [final] path target[s] [with speed %-number%] of %livingentities%", "%livingentities%'[s] [final] path target[s] [with speed %-number%]"}) {
            expr(pat, a -> Expr.fn(c -> {
                List<Object> out = new ArrayList<>();
                Expr who = pat.startsWith("%livingentities%") ? a[0] : (a.length > 1 ? a[1] : null);
                if (who == null) return out;
                for (Object o : who.all(c)) if (o instanceof net.minecraft.world.entity.Mob m) {
                    Object nav = Mc.tryInvoke(m, "getNavigation");
                    Object bp = nav == null ? null : Mc.tryInvoke(nav, "getTargetPos");
                    if (bp instanceof BlockPos pos) {
                        Object lvl = Mc.tryInvoke(m, "level");
                        ServerLevel sl = lvl instanceof ServerLevel x ? x : Mc.overworld();
                        out.add(new Loc(sl, pos.getX(), pos.getY(), pos.getZ(), 0f, 0f));
                    }
                }
                return out;
            }));
        }
        for (String pat : new String[]{"[the] [raw:(raw|unique)] index of %slots%", "%slots%'[s] [raw:(raw|unique)] index"}) {
            expr(pat, a -> Expr.fn(c -> {
                List<Object> out = new ArrayList<>();
                for (Object o : a[0].all(c)) {
                    Object r = Mc.tryInvoke(o, "getIndex"); if (r == null) r = Mc.tryInvoke(o, "getContainerSlot"); if (r == null) r = field(o, "index");
                    if (r instanceof Number n) out.add((double) n.intValue());
                }
                return out;
            }));
        }

        // ------------------------------------------------------------------ queue start/end and event loot
        for (String pat : new String[]{"[the] (:start|end) of %queue%", "%queue%'[s] (:start|end)"}) {
            exprDetailed(pat, (a, src) -> Expr.fn(c -> {
                boolean end = src.toLowerCase(Locale.ROOT).contains("end");
                List<Object> out = new ArrayList<>();
                for (Object o : a[0].all(c)) {
                    if (o instanceof Deque<?> d) { Object v = end ? d.peekLast() : d.peekFirst(); if (v != null) out.add(v); }
                    else if (o instanceof List<?> l && !l.isEmpty()) out.add(end ? l.get(l.size() - 1) : l.get(0));
                }
                return out;
            }));
        }
        expr("[the] loot", a -> Expr.fn(c -> {
            Object v = c.get("loot");
            if (v instanceof Iterable<?> it) { List<Object> out = new ArrayList<>(); for (Object x : it) out.add(x); return out; }
            return v == null ? List.of() : List.of(v);
        }));

        // ------------------------------------------------------------------ block game event wording
        Syntax.event("game event", "block receive game[ ]event [%-gameevent%]", a -> a[0] == null ? null : c -> Types.str(a[0].one(c)).toLowerCase(Locale.ROOT).replace(' ', '_').equals(String.valueOf(c.get("game-event"))));

        // ------------------------------------------------------------------ last attack / interact / click tracking
        for (String pat : new String[]{"[the] last player[s] (who|that) (attacked|1:interacted with|2:clicked [on]) %entities%", "[the] last player[s] to (attack|1:interact with|2:click [on]) %entities%"}) {
            exprDetailed(pat, (a, src) -> Expr.fn(c -> {
                String low = src.toLowerCase(Locale.ROOT);
                Map<UUID, UUID> who = low.contains("interact") ? LAST_INTERACT : low.contains("click") ? LAST_CLICK : LAST_ATTACK;
                return lastPlayers(a[0], c, who);
            }));
        }
        exprDetailed("[the] last (date|time)[s] [that|when] %entities% (were|was) (attacked|1:interacted with|2:clicked [on])", (a, src) -> Expr.fn(c -> {
            String low = src.toLowerCase(Locale.ROOT);
            Map<UUID, Long> when = low.contains("interact") ? TIME_INTERACT : low.contains("click") ? TIME_CLICK : TIME_ATTACK;
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) if (o instanceof Entity e) {
                Long ms = when.get(e.getUUID());
                if (ms != null) out.add(new Types.Date(ms));
            }
            return out;
        }));

        // ------------------------------------------------------------------ brain memory
        Types.resolver("memory|memories", raw -> Mc.val(BuiltInRegistries.MEMORY_MODULE_TYPE, raw.trim()));
        expr("[the] %*memory% memory of %livingentities%", a -> Expr.fn(c -> {
            List<Object> out = new ArrayList<>();
            Object mem = a[0].one(c);
            for (Object o : a[1].all(c)) if (o instanceof LivingEntity le) { Object v = memoryValue(le, mem); if (v != null) out.add(v); }
            return out;
        }));
        expr("%livingentities%'[s] %*memory% memory", a -> Expr.fn(c -> {
            List<Object> out = new ArrayList<>();
            Object mem = a[1].one(c);
            for (Object o : a[0].all(c)) if (o instanceof LivingEntity le) { Object v = memoryValue(le, mem); if (v != null) out.add(v); }
            return out;
        }));

        // ------------------------------------------------------------------ tab completion arguments
        exprDetailed("tab [complete] arg[ument](s|1:[(-| )]%number%)", (a, src) -> Expr.fn(c -> {
            Object cmd = c.get("command");
            if (cmd == null) return List.of();
            String text = Types.str(cmd).trim().replaceFirst("^/", "");
            if (text.isEmpty()) return List.of();
            String[] parts = text.split("\\s+");
            if (a[0] != null) {
                int idx = (int) Types.toNum(a[0].one(c));
                if (idx >= 0 && idx < parts.length) return List.of((Object) parts[idx]);
                if (idx > 0 && idx - 1 < parts.length) return List.of((Object) parts[idx - 1]);
                return List.of();
            }
            List<Object> out = new ArrayList<>();
            for (int i = 1; i < parts.length; i++) out.add(parts[i]);
            return out;
        }));

        // ------------------------------------------------------------------ enchant prepare values
        expr("[all [[of] the]|the] enchant[ment] offers", a -> Expr.fn(c -> enchOffers(enchMenu(c))));
        expr("enchant[ment] offer[s] %integers%", a -> Expr.fn(c -> {
            List<Object> all = enchOffers(enchMenu(c)), out = new ArrayList<>();
            for (Object o : a[0].all(c)) { int i = (int) Types.toNum(o) - 1; if (i >= 0 && i < all.size()) out.add(all.get(i)); }
            return out;
        }));
        expr("[the] %integer%(st|nd|rd|th) enchant[ment] offer", a -> Expr.fn(c -> {
            List<Object> all = enchOffers(enchMenu(c)); int i = (int) Types.toNum(a[0].one(c)) - 1;
            return i >= 0 && i < all.size() ? all.get(i) : null;
        }));
        expr("[the] enchant[:ed] item", a -> Expr.fn(c -> {
            EnchantmentMenu m = enchMenu(c);
            return m == null ? null : m.getSlot(0).getItem();
        }));
        expr("[the] [displayed] ([e]xp[erience]|enchanting) cost", a -> Expr.fn(c -> {
            EnchantmentMenu m = enchMenu(c); List<Object> out = new ArrayList<>();
            if (m != null) for (int i = 0; i < 3; i++) if (m.costs[i] > 0) out.add((double) m.costs[i]);
            return out;
        }));

        // ------------------------------------------------------------------ chest inventories with component names
        expr("[a[n] [new]] chest inventory with component name %textcomp% [with %-number% row[s]]", a -> Expr.fn(c -> chest(Types.str(a[0].one(c)), a[1] == null ? 3 : (int) Types.toNum(a[1].one(c)))));
        expr("[a[n] [new]] chest inventory with %number% row[s] with component name %textcomp%", a -> Expr.fn(c -> chest(Types.str(a[1].one(c)), (int) Types.toNum(a[0].one(c)))));

    }

    private static List<Object> values(Expr e, Ctx c, String fieldName) {
        List<Object> out = new ArrayList<>();
        for (Object o : e.all(c)) {
            Object v = field(o, fieldName);
            if (v == null) continue;
            if (v instanceof Number n) out.add((double) n.doubleValue());
            else if (v instanceof Boolean b) out.add(b);
            else if (v instanceof Enum<?> en) out.add(en.name().toLowerCase(Locale.ROOT));
            else out.add(Types.str(v));
        }
        return out;
    }

    private static Object chest(String name, int rows) {
        var cont = new net.minecraft.world.SimpleContainer(9 * Math.max(1, Math.min(6, rows)));
        McExprs.TITLES.put(cont, name);
        return cont;
    }
}

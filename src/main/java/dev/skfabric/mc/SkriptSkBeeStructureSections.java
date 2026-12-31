package dev.skfabric.mc;

import com.mojang.datafixers.util.Pair;
import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Loc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.*;

/**
 * SkBee section wordings. Parser-handled sections are catalogued for inventory; the sections below execute real work:
 * locate biome/structure, cookie retrieval, click-event callbacks and NBT modification.
 */
public final class SkriptSkBeeStructureSections {
    private SkriptSkBeeStructureSections() {}

    private static void body(String pattern, BodySections.Handler handler) {
        BodySections.register(pattern, handler);
        Syntax.catalogOnly(pattern);
    }

    public static void register() {
        // Type names used only by the SkBee sections below. Values stay as text/identifiers and are resolved against
        // Minecraft registries when the section runs, so scripts can use namespaced ids, tags and display names.
        Types.resolver("biomes|biome", t -> t);
        Types.resolver("tagkeys|tagkey", t -> t);
        Types.resolver("structure|structures|structuretype|structuretypes", t -> t);
        Types.resolver("textcomp|textcomps", t -> t);
        Types.resolver("namespacedkey|namespacedkeys", t -> {
            String s = t.trim(); Identifier id = Mc.id(s);
            return id == null ? t : id;
        });

        // Parser-handled sections and structures: exact wordings recorded for the complete syntax inventory
        for (String p : List.of(
                "loop %objects%",
                "(for [each]|loop) [value] %~object% in %objects%",
                "(for [each]|loop) (key|index) %~object% in %objects%",
                "(for [each]|loop) [key|index] %~object%(,| and) [value] %~object% in %objects%",
                "filter %~objects% to match [:any|all]",
                "catch [run[ ]time] error[s]",
                "[:do] while <.+>",
                "(wait|halt) [for] %timespan%",
                "example", "variables", "aliases", "options",
                "[on] [:uncancelled|:cancelled|any:(any|all)] <.+> [priority:with priority (:(lowest|low|normal|high|highest|monitor))]",
                "[:local] function <.+>",
                "using [[the] experiment] <.+>",
                "auto[matically] reload [(this|the) script]",
                "[:global|local] [(:block|item)] tag aliases",
                "register chunk generator with id %string%",
                "[:async] (run|execute) [task] %timespan% later [repeating every %-timespan%] [globally] [and store [task] id in %-object%]",
                "[:async] (run|execute) [task] %timespan% later [repeating every %-timespan%] [(at|on|for) %-entity/location%] [and store [task] id in %-object%]",
                "[:async] while <.+> repeating every %timespan% [globally]",
                "while <.+> repeating every %timespan% [(at|on|for) %-entity/location%]",
                "switch %object%", "case %objects%", "(default [case]|case default)"))
            Syntax.catalogOnly(p);

        // Event-value expressions from the SkBee section events.
        Syntax.expr("found", a -> Expr.fn(c -> c.get("found")));
        Syntax.expr("nbt", a -> Expr.fn(c -> c.get("nbt")));
        // Direct click-event getter used by callback scripts and property access.
        for (String p : List.of("[the] click event of %textcomps%", "%textcomps%'[s] click event")) {
            Syntax.expr(p, a -> Expr.fn(c -> {
                List<Object> out = new ArrayList<>();
                Props.Def d = Props.find("click event");
                if (d == null) return out;
                for (Object o : a[0].all(c)) {
                    Object v = d.get().apply(o);
                    if (v != null) out.add(v);
                }
                return out;
            }));
        }

        // ---- locate biome
        body("locate biome %biomes/tagkeys% (within|in) radius %number% (around|of) %location%", (c, a, child, next) -> {
            Map<String, Object> values = new LinkedHashMap<>();
            values.put("found", false);
            Object where = a[2].one(c);
            Loc origin = Mc.locOf(where);
            double radius = Types.toNum(a[1].one(c));
            Object subject = a[0].one(c);
            if (origin != null && origin.level() != null && radius > 0 && subject != null) {
                ServerLevel level = origin.level();
                BlockPos from = BlockPos.containing(origin.x(), origin.y(), origin.z());
                String raw = Types.str(subject).trim();
                boolean tag = raw.startsWith("#");
                Identifier id = Mc.id(tag ? raw.substring(1) : raw);
                if (id != null) {
                    Pair<BlockPos, Holder<net.minecraft.world.level.biome.Biome>> hit = level.findClosestBiome3d(h ->
                            tag ? h.is(TagKey.create(Registries.BIOME, id)) : h.unwrapKey().map(k -> k.identifier().equals(id)).orElse(false),
                            from, (int) Math.max(1, radius), 32, 64);
                    if (hit != null) {
                        BlockPos pos = hit.getFirst();
                        Loc foundLoc = new Loc(level, pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
                        values.put("location", foundLoc);
                        values.put("biome", hit.getSecond().unwrapKey().map(k -> k.identifier().toString()).orElse(""));
                        values.put("found", true);
                    }
                }
            }
            Object sender = c.get("sender");
            if (sender != null) values.put("sender", sender);
            BodySections.runWith(c, values, child, next);
        });

        // ---- locate structure (specific unexplored form first, then the exact generic form)
        BodySections.Handler locateStructure = (c, a, child, next) -> locateStructure(c, a, child, next, false);
        body("locate unexplored structure %structure/structuretype% (within|in) radius %number% (around|of) %location%", (c, a, child, next) -> locateStructure(c, a, child, next, true));
        body("locate [:unexplored] structure %structure/structuretype% (within|in) radius %number% (around|of) %location%", locateStructure);

        // ---- retrieve cookie
        body("retrieve cookie with key %namespacedkey/string% [from %player/playerconnection%]", (c, a, child, next) -> {
            Object key = a[0].one(c);
            Object target = a[1] != null ? a[1].one(c) : c.get("player");
            ServerPlayer player = null;
            ServerCommonPacketListenerImpl conn = null;
            if (target instanceof ServerPlayer sp) { player = sp; conn = sp.connection; }
            else if (target instanceof ServerGamePacketListenerImpl g) { player = g.player; conn = g; }
            else if (target instanceof ServerCommonPacketListenerImpl l) { conn = l; if (l instanceof ServerGamePacketListenerImpl g) player = g.player; }
            else if (target instanceof String name && Mc.server != null) { player = Mc.server.getPlayerList().getPlayerByName(name); if (player != null) conn = player.connection; }
            else if (target instanceof Entity e && e instanceof ServerPlayer sp) { player = sp; conn = sp.connection; }
            if (conn == null) { next.run(); return; }
            SkBeeCallbacks.requestCookie(conn, player, key, c, child, next);
        });

        // ---- click-event callbacks (several safe variants; exact SkBee wording stays in the syntax inventory)
        Syntax.catalogOnly("create [a[n]] [new] [click event] callback for %textcomp% [with %-number% use[s]] [[and] with [a[n]] (lifetime|duration) of %-timespan%]");
        body("create [a[n]] [new] [click event] callback for %textcomp% with %number% use[s] [and] with [a[n]] (lifetime|duration) of %timespan%", (c, a, child, next) -> {
            int uses = (int) Types.toNum(a[1].one(c));
            long ms = timespanMillis(a[2].one(c), SkBeeCallbacks.DEFAULT_CLICK_LIFETIME_MS);
            SkBeeCallbacks.registerClick(a[0], c, child, () -> {}, uses, ms);
            next.run();
        });
        body("create [a[n]] [new] [click event] callback for %textcomp% with %number% use[s]", (c, a, child, next) -> {
            int uses = (int) Types.toNum(a[1].one(c));
            SkBeeCallbacks.registerClick(a[0], c, child, () -> {}, uses, SkBeeCallbacks.DEFAULT_CLICK_LIFETIME_MS);
            next.run();
        });
        body("create [a[n]] [new] [click event] callback for %textcomp% [and] with [a[n]] (lifetime|duration) of %timespan%", (c, a, child, next) -> {
            long ms = timespanMillis(a[1].one(c), SkBeeCallbacks.DEFAULT_CLICK_LIFETIME_MS);
            SkBeeCallbacks.registerClick(a[0], c, child, () -> {}, 1, ms);
            next.run();
        });
        body("create [a[n]] [new] [click event] callback for %textcomp%", (c, a, child, next) -> {
            SkBeeCallbacks.registerClick(a[0], c, child, () -> {}, 1, SkBeeCallbacks.DEFAULT_CLICK_LIFETIME_MS);
            next.run();
        });

        // ---- modify NBT
        Syntax.catalogOnly("modify [:custom] nbt of %entity/block/itemstack/itemtype/slot%");
        body("modify custom nbt of %entity/block/itemstack/itemtype/slot%", (c, a, child, next) -> modifyNbt(a[0], c, child, next, true));
        body("modify [:custom] nbt of %entity/block/itemstack/itemtype/slot%", (c, a, child, next) -> modifyNbt(a[0], c, child, next, false));

        registerNbtEditSyntax();
    }

    private static long timespanMillis(Object value, long dflt) {
        if (value == null) return dflt;
        if (value instanceof Types.Timespan ts) return Math.max(1L, ts.ticks() * 50L);
        double n = Types.toNum(value);
        return n > 0 ? (long) n : dflt;
    }

    private static void locateStructure(Ctx c, Expr[] a, Block child, Runnable next, boolean unexplored) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("found", false);
        Object subject = a[0].one(c);
        double radius = Types.toNum(a[1].one(c));
        Loc origin = Mc.locOf(a[2].one(c));
        if (origin != null && origin.level() != null && radius > 0 && subject != null) {
            ServerLevel level = origin.level();
            BlockPos from = BlockPos.containing(origin.x(), origin.y(), origin.z());
            int r = (int) Math.max(1, radius);
            String raw = Types.str(subject).trim();
            boolean tag = raw.startsWith("#");
            Identifier id = Mc.id(tag ? raw.substring(1) : raw);
            BlockPos hitPos = null;
            Holder<Structure> hitHolder = null;
            if (id != null) {
                var lookup = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
                if (tag) {
                    var tagKey = TagKey.create(Registries.STRUCTURE, id);
                    var set = lookup.get(tagKey).orElse(null);
                    if (set != null) {
                        var p = level.getChunkSource().getGenerator().findNearestMapStructure(level, set, from, r, unexplored);
                        if (p != null) { hitPos = p.getFirst(); hitHolder = p.getSecond(); }
                    }
                    if (hitPos == null) {
                        hitPos = level.findNearestMapStructure(tagKey, from, r, unexplored);
                        if (hitPos != null && set != null) hitHolder = set.stream().findFirst().orElse(null);
                    }
                } else {
                    var direct = lookup.get(ResourceKey.create(Registries.STRUCTURE, id)).map(h -> (Holder<Structure>) h).orElse(null);
                    HolderSet<Structure> candidates = null;
                    if (direct != null) candidates = HolderSet.direct(direct);
                    else {
                        var typeLookup = level.registryAccess().lookupOrThrow(Registries.STRUCTURE_TYPE);
                        var type = typeLookup.get(ResourceKey.create(Registries.STRUCTURE_TYPE, id)).orElse(null);
                        if (type != null) {
                            List<Holder<Structure>> holders = new ArrayList<>();
                            lookup.listElements().filter(h -> h.value().type() == type.value()).forEach(h -> holders.add((Holder<Structure>) h));
                            if (!holders.isEmpty()) candidates = HolderSet.direct(holders);
                        }
                    }
                    if (candidates != null) {
                        var p = level.getChunkSource().getGenerator().findNearestMapStructure(level, candidates, from, r, unexplored);
                        if (p != null) { hitPos = p.getFirst(); hitHolder = p.getSecond(); }
                    }
                }
            }
            if (hitPos != null) {
                values.put("location", new Loc(level, hitPos.getX() + .5, hitPos.getY(), hitPos.getZ() + .5, 0, 0));
                values.put("structure", hitHolder == null ? "" : hitHolder.unwrapKey().map(k -> k.identifier().toString()).orElse(""));
                values.put("found", true);
            }
        }
        Object sender = c.get("sender");
        if (sender != null) values.put("sender", sender);
        BodySections.runWith(c, values, child, next);
    }

    private static void modifyNbt(Expr targetExpr, Ctx c, Block child, Runnable next, boolean custom) {
        Object target = null;
        for (Object o : targetExpr.all(c)) { if (o != null) { target = o; break; } }
        if (target == null) { next.run(); return; }
        final CompoundTag tag;
        final Runnable save;
        if (target instanceof Entity e) {
            if (custom) { tag = NbtExtra.entityCustom(e); save = () -> NbtExtra.setEntityCustom(e, tag); }
            else { tag = NbtExtra.readEntity(e); save = () -> NbtExtra.mergeEntity(e, tag); }
        } else if (target instanceof Mc.Blk || target instanceof Mc.Loc) {
            BlockEntity be = NbtExtra.blockEntity(target);
            if (be == null || be.getLevel() == null) throw new SkriptException("modify nbt needs a block with a block entity");
            if (custom) { tag = NbtExtra.blockCustom(be); save = () -> NbtExtra.setBlockCustom(be, tag); }
            else { tag = NbtExtra.readBlockEntity(be); save = () -> NbtExtra.mergeBlockEntity(be, tag); }
        } else {
            ItemStack stack = target instanceof ItemStack s ? s : null;
            if (stack == null) { try { stack = Mc.stackOf(target); } catch (RuntimeException ignored) { } }
            if (stack == null || stack.isEmpty()) throw new SkriptException("modify nbt needs an entity, block entity or item, got " + target.getClass().getSimpleName() + " (" + target + ")");
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            tag = data == null ? new CompoundTag() : data.copyTag();
            final ItemStack item = stack;
            save = () -> {
                if (tag.isEmpty()) item.remove(DataComponents.CUSTOM_DATA);
                else item.set(DataComponents.CUSTOM_DATA, CustomData.of(tag.copy()));
            };
        }
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("nbt", tag);
        values.put("nbt-compound", tag);
        if (target instanceof Entity e) values.put("entity", e);
        else if (target instanceof Mc.Blk) values.put("block", target);
        else if (target instanceof ItemStack s) values.put("item", s);
        BodySections.runWith(c, values, child, () -> {
            save.run();
            next.run();
        });
    }

    private static CompoundTag currentNbt(Ctx c) {
        Object n = c.get("nbt");
        if (n instanceof CompoundTag t) return t;
        Object e = c.get("nbt-compound");
        if (e instanceof CompoundTag t) return t;
        Object ev = c.get("event-nbt");
        if (ev instanceof CompoundTag t) return t;
        throw new SkriptException("No NBT compound is open in this section");
    }

    private static Tag typedTag(String type, Object value) {
        String t = type.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+tag$", "");
        return switch (t) {
            case "byte" -> ByteTag.valueOf((byte) Types.toNum(value));
            case "short" -> ShortTag.valueOf((short) Types.toNum(value));
            case "int", "integer" -> IntTag.valueOf((int) Types.toNum(value));
            case "long" -> LongTag.valueOf((long) Types.toNum(value));
            case "float" -> FloatTag.valueOf((float) Types.toNum(value));
            case "double" -> DoubleTag.valueOf(Types.toNum(value));
            case "boolean" -> ByteTag.valueOf((byte) (Types.truthy(value) ? 1 : 0));
            case "compound" -> value instanceof CompoundTag ct ? ct.copy() : AdditionalMinecraft.toNbtTag(value);
            case "byte array" -> { List<Object> l = Types.list(value); byte[] a = new byte[l.size()]; for (int i = 0; i < a.length; i++) a[i] = (byte) Types.toNum(l.get(i)); yield new ByteArrayTag(a); }
            case "int array" -> { List<Object> l = Types.list(value); int[] a = new int[l.size()]; for (int i = 0; i < a.length; i++) a[i] = (int) Types.toNum(l.get(i)); yield new IntArrayTag(a); }
            case "long array" -> { List<Object> l = Types.list(value); long[] a = new long[l.size()]; for (int i = 0; i < a.length; i++) a[i] = (long) Types.toNum(l.get(i)); yield new LongArrayTag(a); }
            case "uuid" -> { try { UUID u = value instanceof UUID x ? x : UUID.fromString(Types.str(value)); yield new IntArrayTag(new int[]{(int) (u.getMostSignificantBits() >> 32), (int) u.getMostSignificantBits(), (int) (u.getLeastSignificantBits() >> 32), (int) u.getLeastSignificantBits()}); } catch (IllegalArgumentException ex) { yield StringTag.valueOf(Types.str(value)); } }
            default -> {
                if (t.endsWith(" list")) {
                    ListTag list = new ListTag();
                    String elem = t.substring(0, t.length() - 5);
                    for (Object o : Types.list(value)) list.add(typedTag(elem, o));
                    yield list;
                }
                yield StringTag.valueOf(Types.str(value));
            }
        };
    }

    private static void registerNbtEditSyntax() {
        Syntax.effectDetailed("set (byte|short|int|integer|long|float|double|string|boolean|compound|byte array|int array|long array|uuid|double list|float list|long list|int list|compound list|string list) tag %string% of nbt to %objects%", (c, a, src) -> {
            String srcLow = src.trim();
            int tagAt = srcLow.toLowerCase(Locale.ROOT).indexOf(" tag ");
            String type = tagAt > 4 ? srcLow.substring(4, tagAt).trim() : srcLow.split("\\s+")[1];
            List<Object> vals = a[1].all(c);
            Object v = vals.size() > 1 ? vals : (vals.isEmpty() ? null : vals.get(0));
            currentNbt(c).put(Types.str(a[0].one(c)), typedTag(type, v));
        });
        Syntax.effect("set tag %string% of nbt to %object%", (c, a) ->
                currentNbt(c).put(Types.str(a[0].one(c)), AdditionalMinecraft.toNbtTag(a[1].one(c))));
        for (String p : List.of("delete tag %string% of nbt", "remove tag %string% of nbt"))
            Syntax.effect(p, (c, a) -> currentNbt(c).remove(Types.str(a[0].one(c))));
    }
}

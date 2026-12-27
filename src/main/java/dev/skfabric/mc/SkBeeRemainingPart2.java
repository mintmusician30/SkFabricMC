package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Loc;
import dev.skfabric.mc.SkBeeRemainingMinecraft.ChunkRef;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.*;

import static dev.skfabric.engine.Syntax.expr;

/** Remaining-syntax list, part 2 (rows 101-300): properties, chunk/nbt/key expressions, event-value readers. Compiled against the 26.3 jar; not run in game. */
public final class SkBeeRemainingPart2 {
    private SkBeeRemainingPart2() {}

    private static Object n(Number x) { return x == null ? null : (Object) x.doubleValue(); }
    private static void def(String names, java.util.function.Function<Object, Object> get, java.util.function.BiConsumer<Object, Object> set) {
        if (Props.find(names.split("\\|")[0]) == null) Props.def(names, get, set);
    }
    private static BlockEntity be(Object o) { return o instanceof Mc.Blk b ? b.level().getBlockEntity(b.pos()) : null; }
    private static BaseSpawner spawner(Object o) { return be(o) instanceof SpawnerBlockEntity s ? s.getSpawner() : null; }
    private static int iv(Object o) { return (int) Types.toNum(o); }
    private static void spawnerInt(String names, String field) {
        def(names, o -> { BaseSpawner s = spawner(o); return s == null ? null : n((Number) Mc.getField(s, BaseSpawner.class, field)); },
                (o, v) -> { BaseSpawner s = spawner(o); if (s != null && v != null) { Mc.setField(s, BaseSpawner.class, field, iv(v)); be(o).setChanged(); } });
    }

    private static String keyOf(Object o) {
        if (o instanceof net.minecraft.resources.Identifier i) return i.toString();
        if (o instanceof EntityType<?> t) return BuiltInRegistries.ENTITY_TYPE.getKey(t).toString();
        if (o instanceof Entity e) return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
        if (o instanceof ItemStack s) return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
        if (o instanceof BlockState b) return BuiltInRegistries.BLOCK.getKey(b.getBlock()).toString();
        if (o instanceof Mc.Blk b) return BuiltInRegistries.BLOCK.getKey(b.state().getBlock()).toString();
        if (o instanceof Holder<?> h) return h.unwrapKey().map(k -> k.identifier().toString()).orElse(null);
        if (o instanceof String s) { var id = Mc.id(s); return id == null ? null : id.toString(); }
        return null;
    }
    private static String translationKey(Object o) {
        if (o instanceof ItemStack s) return s.getItem().getDescriptionId();
        if (o instanceof Entity e) return e.getType().getDescriptionId();
        if (o instanceof EntityType<?> t) return t.getDescriptionId();
        if (o instanceof BlockState b) return b.getBlock().getDescriptionId();
        if (o instanceof Mc.Blk b) return b.state().getBlock().getDescriptionId();
        return null;
    }
    private static String classInfo(Object o) {
        if (o instanceof ServerPlayer) return "player";
        if (o instanceof LivingEntity) return "livingentity";
        if (o instanceof Entity) return "entity";
        if (o instanceof ItemStack) return "itemstack";
        if (o instanceof ServerLevel) return "world";
        if (o instanceof Mc.Blk) return "block";
        if (o instanceof Mc.Loc) return "location";
        if (o instanceof String) return "string";
        if (o instanceof Number) return "number";
        if (o instanceof Boolean) return "boolean";
        return o == null ? null : o.getClass().getSimpleName().toLowerCase(Locale.ROOT);
    }
    private static void pretty(Tag t, StringBuilder b, String indent, String split) {
        if (t instanceof CompoundTag c) {
            if (c.isEmpty()) { b.append("{}"); return; }
            b.append("{").append(split);
            Iterator<String> it = c.keySet().stream().sorted().iterator();
            while (it.hasNext()) { String k = it.next(); b.append(indent).append("  ").append(k).append(": "); pretty(c.get(k), b, indent + "  ", split); if (it.hasNext()) b.append(","); b.append(split); }
            b.append(indent).append("}");
        } else if (t instanceof ListTag l) {
            if (l.isEmpty()) { b.append("[]"); return; }
            b.append("[").append(split);
            for (int i = 0; i < l.size(); i++) { b.append(indent).append("  "); pretty(l.get(i), b, indent + "  ", split); if (i + 1 < l.size()) b.append(","); b.append(split); }
            b.append(indent).append("]");
        } else b.append(t.toString());
    }
    private static List<Object> expand(Expr e, Ctx c) { return e.all(c); }

    public static void register() {
        Types.resolver("property|properties", t -> t);
        Types.resolver("blockface|blockfaces", t -> { for (Direction d : Direction.values()) if (d.getName().equalsIgnoreCase(t.trim().replace(' ', '_'))) return d; return null; });

        // ---------------------------------------------------------------- properties (work as "X of Y" and "Y's X")
        spawnerInt("spawner spawn count|spawn count", "spawnCount");
        spawnerInt("spawner spawn range|spawn range", "spawnRange");
        spawnerInt("max nearby spawner entities|max nearby entities", "maxNearbyEntities");
        spawnerInt("required player range|required activation range", "requiredPlayerRange");
        def("suspicious item", o -> be(o) instanceof BrushableBlockEntity b ? b.getItem() : null, (o, v) -> { if (be(o) instanceof BrushableBlockEntity b && v != null) { Mc.setField(b, BrushableBlockEntity.class, "item", Mc.stackOf(v)); b.setChanged(); } });
        def("game ticks|game tick", o -> o instanceof ServerLevel l ? n(l.getGameTime()) : null, null);
        def("world autosave|world auto save", o -> o instanceof ServerLevel l ? (Object) !Boolean.TRUE.equals(Mc.getField(l, ServerLevel.class, "noSave")) : null,
                (o, v) -> { if (o instanceof ServerLevel l) Mc.setField(l, ServerLevel.class, "noSave", !Types.truthy(v)); });
        def("inhabited time", o -> o instanceof ChunkRef r ? n(r.load().getInhabitedTime()) : null, null);
        def("mob awareness", o -> o instanceof Mob m ? (Object) !m.isNoAi() : null, (o, v) -> { if (o instanceof Mob m) m.setNoAi(!Types.truthy(v)); });
        def("no clip state|no physics state|noclip state|nophysics state|no clip mode|no physics mode", o -> o instanceof Entity e ? (Object) e.noPhysics : null, (o, v) -> { if (o instanceof Entity e) e.noPhysics = Types.truthy(v); });
        def("visibility", o -> o instanceof Entity e ? (Object) !e.isInvisible() : null, (o, v) -> { if (o instanceof Entity e) e.setInvisible(!Types.truthy(v)); });
        def("minecraft entity type", o -> o instanceof Entity e ? keyOf(e) : null, null);
        def("potion type", o -> { if (!(o instanceof ItemStack s)) return null; var pc = s.get(DataComponents.POTION_CONTENTS); return pc == null ? null : pc.potion().flatMap(h -> h.unwrapKey()).map(k -> k.identifier().toString()).orElse(null); }, null);
        def("armor trim", o -> o instanceof ItemStack s ? s.get(DataComponents.TRIM) : null, (o, v) -> { if (o instanceof ItemStack s) { if (v == null) s.remove(DataComponents.TRIM); else if (v instanceof net.minecraft.world.item.equipment.trim.ArmorTrim t) s.set(DataComponents.TRIM, t); } });
        def("armor trim material|trim material", o -> o instanceof net.minecraft.world.item.equipment.trim.ArmorTrim t ? keyOf(t.material()) : null, null);
        def("armor trim pattern|trim pattern", o -> o instanceof net.minecraft.world.item.equipment.trim.ArmorTrim t ? keyOf(t.pattern()) : null, null);
        def("idle time|idle duration", o -> o instanceof ServerPlayer p && Mc.getField(p, ServerPlayer.class, "lastActionTime") instanceof Long t ? new Types.Timespan(Math.max(0, (System.currentTimeMillis() - t) / 50)) : null, null);
        def("player list order", o -> o instanceof ServerPlayer p ? n(p.getTabListOrder()) : null, null);
        def("attribute modifier id", o -> o instanceof net.minecraft.world.entity.ai.attributes.AttributeModifier m ? m.id().toString() : null, null);
        def("attribute modifier amount", o -> o instanceof net.minecraft.world.entity.ai.attributes.AttributeModifier m ? n(m.amount()) : null, null);
        def("attribute modifier operation", o -> o instanceof net.minecraft.world.entity.ai.attributes.AttributeModifier m ? m.operation().name().toLowerCase(Locale.ROOT) : null, null);
        def("awarded criteria", o -> o instanceof AdvancementProgress p ? new ArrayList<Object>(toList(p.getCompletedCriteria())) : null, null);
        def("remaining criteria", o -> o instanceof AdvancementProgress p ? new ArrayList<Object>(toList(p.getRemainingCriteria())) : null, null);
        def("path points|path", o -> { if (!(o instanceof Mob m) || m.getNavigation().getPath() == null || !(m.level() instanceof ServerLevel l)) return null; var path = m.getNavigation().getPath(); List<Object> out = new ArrayList<>();
            for (int i = 0; i < path.getNodeCount(); i++) { var node = path.getNode(i); out.add(new Loc(l, node.x + .5, node.y, node.z + .5, 0, 0)); } return out; }, null);
        def("block state offsets|blockstate offsets", o -> null, null);
        def("translation key|translation keys", SkBeeRemainingPart2::translationKey, null);
        def("class info|skript type", SkBeeRemainingPart2::classInfo, null);
        def("client brand", o -> o instanceof ServerPlayer p ? Mc.tryInvoke(p.connection, "getClientBrand") : null, null);

        // ---------------------------------------------------------------- expressions
        expr("[the] (minecraft|mc|namespaced|resource)[ ](key|id[entifier]|location)[s] [(from|of)] %objects%", a -> c -> {
            List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) { String k = keyOf(o); if (k != null) out.add(k); } return out; });
        expr("[the] server platform", a -> Expr.fn(c -> "Fabric"));
        expr("[the] (class[ ]info|skript[ ]type) of %objects%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) out.add(classInfo(o)); return out; });
        expr("%objects%'[s] (class[ ]info|skript[ ]type)", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) out.add(classInfo(o)); return out; });
        expr("%*property% property of %objects%", a -> c -> { var d = Props.find(Types.str(a[0].one(c))); List<Object> out = new ArrayList<>(); if (d != null) for (Object o : a[1].all(c)) { Object v = d.get().apply(o); if (v != null) out.add(v); } return out; });
        expr("%objects%'[s] %*property% property", a -> c -> { var d = Props.find(Types.str(a[1].one(c))); List<Object> out = new ArrayList<>(); if (d != null) for (Object o : a[0].all(c)) { Object v = d.get().apply(o); if (v != null) out.add(v); } return out; });

        expr("%nbtcompounds%'[s] pretty nbt [(with|using) split %-string%]", a -> c -> { List<Object> out = new ArrayList<>(); String split = a[1] == null ? "\n" : Mc.str(a[1], c);
            for (Object o : a[0].all(c)) if (o instanceof CompoundTag t) { StringBuilder b = new StringBuilder(); pretty(t, b, "", split); out.add(b.toString()); } return out; });
        expr("[the] pretty nbt of %nbtcompounds% [(with|using) split %-string%]", a -> c -> { List<Object> out = new ArrayList<>(); String split = a[1] == null ? "\n" : Mc.str(a[1], c);
            for (Object o : a[0].all(c)) if (o instanceof CompoundTag t) { StringBuilder b = new StringBuilder(); pretty(t, b, "", split); out.add(b.toString()); } return out; });
        expr("nbt item[s] (from|of) %nbtcompounds%", a -> c -> { List<Object> out = new ArrayList<>(); if (Mc.server == null) return out;
            var ops = Mc.server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            for (Object o : a[0].all(c)) if (o instanceof CompoundTag t) ItemStack.CODEC.parse(ops, t).result().ifPresent(out::add); return out; });

        expr("(give|add) or return %itemtypes% to %inventories%", a -> c -> { List<Object> left = new ArrayList<>();
            for (Object inv : a[1].all(c)) for (Object it : a[0].all(c)) { ItemStack s = Mc.stackOf(it).copy(); var target = inv instanceof ServerPlayer p ? p.getInventory() : inv instanceof net.minecraft.world.entity.player.Inventory i ? i : null;
                if (target != null) { target.add(s); if (!s.isEmpty()) left.add(s); } } return left; });
        expr("[all] [possible] block[ ]data (states|variations) of %itemtypes/blockdatas%", a -> c -> { List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) { BlockState st = o instanceof BlockState b ? b : (Mc.itemOf(o) instanceof net.minecraft.world.item.BlockItem bi ? bi.getBlock().defaultBlockState() : null); if (st != null) out.addAll(st.getBlock().getStateDefinition().getPossibleStates()); } return out; });
        expr("[the] stored entit(y|ies) count of %blocks%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (be(o) instanceof BeehiveBlockEntity h) out.add(n(h.getOccupantCount())); return out; });
        expr("(size|amount) of [all] (stored entities|entities stored) in %blocks%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (be(o) instanceof BeehiveBlockEntity h) out.add(n(h.getOccupantCount())); return out; });
        expr("[new] armor trim (of|from|using) %string% (and|with) %string%", a -> Expr.fn(c -> { if (Mc.server == null) return null;
            var reg = Mc.server.registryAccess();
            var mat = reg.lookupOrThrow(net.minecraft.core.registries.Registries.TRIM_MATERIAL).get(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.TRIM_MATERIAL, Mc.id(Mc.str(a[0], c))));
            var pat = reg.lookupOrThrow(net.minecraft.core.registries.Registries.TRIM_PATTERN).get(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.TRIM_PATTERN, Mc.id(Mc.str(a[1], c))));
            if (mat.isEmpty() || pat.isEmpty()) throw new SkriptException("Unknown trim material or pattern");
            return new net.minecraft.world.item.equipment.trim.ArmorTrim(mat.get(), pat.get()); }));

        // chunks
        expr("chunk (x|z) of %chunk%", a -> Expr.fn(c -> a[0].one(c) instanceof ChunkRef r ? n(r.cx()) : null));
        expr("chunk at [coord[inate]s] %number%,[ ]%-number% [(in|of) %world%] [without (generating|loading)]", a -> Expr.fn(c -> {
            ServerLevel lv = a[2] == null ? Mc.overworld() : McEffects.world(a[2], c);
            return lv == null ? null : new ChunkRef(lv, iv(a[0].one(c)), a[1] == null ? 0 : iv(a[1].one(c))); }));
        expr("chunk key of %chunk%", a -> Expr.fn(c -> a[0].one(c) instanceof ChunkRef r ? n(net.minecraft.world.level.ChunkPos.pack(r.cx(), r.cz())) : null));
        expr("chunk from key %number% [(in|of) %world%] [without (generating|loading)]", a -> Expr.fn(c -> {
            ServerLevel lv = a[1] == null ? Mc.overworld() : McEffects.world(a[1], c); long k = (long) Types.toNum(a[0].one(c));
            return lv == null ? null : new ChunkRef(lv, net.minecraft.world.level.ChunkPos.getX(k), net.minecraft.world.level.ChunkPos.getZ(k)); }));
        expr("block at %number%,[ ]%number%,[ ]%number% (in|of) %chunk%", a -> Expr.fn(c -> { if (!(a[3].one(c) instanceof ChunkRef r) || r.level() == null) return null;
            return new Mc.Blk(r.level(), new BlockPos(r.cx() * 16 + iv(a[0].one(c)), iv(a[1].one(c)), r.cz() * 16 + iv(a[2].one(c)))); }));
        expr("all chunks within %location% and %location%", a -> c -> { Loc p = Mc.needLoc(a[0], c), q = Mc.needLoc(a[1], c); List<Object> out = new ArrayList<>();
            int x1 = (int) Math.floor(Math.min(p.x(), q.x())) >> 4, x2 = (int) Math.floor(Math.max(p.x(), q.x())) >> 4, z1 = (int) Math.floor(Math.min(p.z(), q.z())) >> 4, z2 = (int) Math.floor(Math.max(p.z(), q.z())) >> 4;
            if ((long) (x2 - x1 + 1) * (z2 - z1 + 1) > 4096) throw new SkriptException("That chunk area is too large");
            for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) out.add(new ChunkRef(p.level(), x, z)); return out; });

        // directions / relative blocks
        expr("direction of %blockface% [with distance %-number%]", a -> Expr.fn(c -> { if (!(a[0].one(c) instanceof Direction d)) return null; double k = Mc.num(a[1], c, 1); return new Types.Vector(d.getStepX() * k, d.getStepY() * k, d.getStepZ() * k); }));
        expr("block[s] relative to %block% (from|using) %blockfaces%", a -> c -> { if (!(a[0].one(c) instanceof Mc.Blk b)) return List.of(); List<Object> out = new ArrayList<>();
            for (Object f : a[1].all(c)) if (f instanceof Direction d) out.add(new Mc.Blk(b.level(), b.pos().relative(d))); return out; });

        // nearest entity
        expr("[%-number%] nearest %entitydata% [in radius %-number%] (at|of|around) %location/entity%", a -> c -> {
            Loc l = Mc.needLoc(a[3], c); double r = Mc.num(a[2], c, 32); int cnt = a[0] == null ? 1 : iv(a[0].one(c)); Object t = a[1].one(c);
            List<Entity> found = new ArrayList<>(l.level().getEntitiesOfClass(Entity.class, new AABB(l.x() - r, l.y() - r, l.z() - r, l.x() + r, l.y() + r, l.z() + r), e -> t instanceof EntityType<?> et && e.getType() == et));
            Vec(l, found); return new ArrayList<Object>(found.subList(0, Math.min(cnt, found.size()))); });
        expr("[the] %*entitydatas% in [beacon] effect range of %blocks%", a -> c -> { List<Object> out = new ArrayList<>();
            for (Object o : a[1].all(c)) if (be(o) instanceof BeaconBlockEntity bc && o instanceof Mc.Blk b) { int lv = Mc.getField(bc, BeaconBlockEntity.class, "levels") instanceof Integer i ? i : 0; double range = lv * 10 + 10;
                for (Entity e : b.level().getEntitiesOfClass(Entity.class, new AABB(b.pos()).inflate(range).expandTowards(0, b.level().getHeight(), 0))) for (Object t : a[0].all(c)) if (t instanceof EntityType<?> et && e.getType() == et) out.add(e); }
            return out; });

        // event-value readers (the event that fires must have stored the key; otherwise empty)
        for (String[] k : new String[][]{{"bow force|shot force|shoot force|launch force", "force"}, {"shot bow", "bow"}, {"projectile entity", "projectile"}, {"should consume item", "consume"},
                {"knockback velocity", "velocity"}, {"knockback (attacker|victim)", "attacker"}, {"block dropped (items|item entities)", "dropped-items"}, {"fish[ing] [event] caught entity", "caught"},
                {"fish[ing] [event] experience", "experience"}, {"fish[ing] [event] hook", "hook"}, {"fish[ing] [event] state", "state"}, {"[the] damage source", "damage-source"}})
            expr(k[0], a -> Expr.fn(c -> c.get(k[1])));
        expr("[the] game[ ]tick[s] of %worlds%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof ServerLevel l) out.add(n(l.getGameTime())); return out; });
    }
    private static void Vec(Loc l, List<Entity> es) { es.sort(Comparator.comparingDouble(e -> e.distanceToSqr(l.x(), l.y(), l.z()))); }
    private static List<String> toList(Iterable<String> it) { List<String> l = new ArrayList<>(); for (String s : it) l.add(s); return l; }
}

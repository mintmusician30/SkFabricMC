package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Loc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;

import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;

/** Spawning entities by namespaced id, and locating the nearest biome or structure. */
public final class SkriptSpawnLocateParity {
    private SkriptSpawnLocateParity() {}

    private static Identifier id(Object o) {
        String s = Types.str(o).trim().toLowerCase(java.util.Locale.ROOT).replace(' ', '_'); if (s.startsWith("#")) s = s.substring(1);
        return Identifier.tryParse(s.contains(":") ? s : "minecraft:" + s);
    }
    private static boolean isTag(Object o) { return Types.str(o).trim().startsWith("#"); }
    private static Loc at(BlockPos p, ServerLevel w) { return new Loc(w, p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0f, 0f); }

    public static void register() {
        effect("(minecraft|mc|skbee|le) spawn [%number% of] %strings% [%directions% %locations%]", (c, a) -> {
            Object where = a[3] != null ? a[3].one(c) : c.get("location"); Loc l = Mc.locOf(where); if (l == null || l.level() == null) return;
            int n = a[0] == null ? 1 : (int) Types.toNum(a[0].one(c));
            for (Object s : a[1].all(c)) { Identifier i = id(s); if (i == null) continue;
                EntityType<?> t = BuiltInRegistries.ENTITY_TYPE.getOptional(i).orElse(null); if (t == null) continue;
                for (int k = 0; k < Math.min(n, 1000); k++) t.spawn(l.level(), BlockPos.containing(l.x(), l.y(), l.z()), EntitySpawnReason.COMMAND); }
        });
        effect("(minecraft|mc|skbee|le) spawn [%number% of] %strings% at %location%", (c, a) -> {
            Object where = a[2] != null ? a[2].one(c) : c.get("location"); Loc l = Mc.locOf(where); if (l == null || l.level() == null) return;
            int n = a[0] == null ? 1 : (int) Types.toNum(a[0].one(c));
            for (Object s : a[1].all(c)) { Identifier i = id(s); if (i == null) continue;
                EntityType<?> t = BuiltInRegistries.ENTITY_TYPE.getOptional(i).orElse(null); if (t == null) continue;
                for (int k = 0; k < Math.min(n, 1000); k++) t.spawn(l.level(), BlockPos.containing(l.x(), l.y(), l.z()), EntitySpawnReason.COMMAND); }
        });
        expr("locate biome %strings% (within|in) radius %number% (around|of) %location%", a -> Expr.fn(c -> {
            Loc l = Mc.locOf(a[2].one(c)); if (l == null || l.level() == null) return null; Object key = a[0].one(c); Identifier i = id(key); if (i == null) return null;
            var found = isTag(key) ? l.level().findClosestBiome3d(h -> h.is(TagKey.create(Registries.BIOME, i)), BlockPos.containing(l.x(), l.y(), l.z()), (int) Types.toNum(a[1].one(c)), 32, 64)
                    : l.level().findClosestBiome3d(h -> h.unwrapKey().map(k -> k.identifier().equals(i)).orElse(false), BlockPos.containing(l.x(), l.y(), l.z()), (int) Types.toNum(a[1].one(c)), 32, 64);
            return found == null ? null : at(found.getFirst(), l.level()); }));
        expr("locate [unexplored] structure %strings% (within|in) radius %number% (around|of) %location%", a -> Expr.fn(c -> {
            Loc l = Mc.locOf(a[2].one(c)); if (l == null || l.level() == null) return null; Object key = a[0].one(c); Identifier i = id(key); if (i == null) return null;
            BlockPos from = BlockPos.containing(l.x(), l.y(), l.z()); int r = (int) Types.toNum(a[1].one(c));
            BlockPos p;
            if (isTag(key)) p = l.level().findNearestMapStructure(TagKey.create(Registries.STRUCTURE, i), from, r, false);
            else { var h = l.level().registryAccess().lookupOrThrow(Registries.STRUCTURE).get(ResourceKey.create(Registries.STRUCTURE, i)).orElse(null);
                if (h == null) return null; p = l.level().getChunkSource().getGenerator().findNearestMapStructure(l.level(), HolderSet.direct(h), from, r, false) == null ? null
                        : l.level().getChunkSource().getGenerator().findNearestMapStructure(l.level(), HolderSet.direct(h), from, r, false).getFirst(); }
            return p == null ? null : at(p, l.level()); }));
    }
}

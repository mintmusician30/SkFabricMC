package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Loc;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.util.ArrayList;
import java.util.List;

import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;

/** Loot tables by id, loot contexts at a location, generating loot as items or straight into an inventory. */
public final class SkriptLootTableParity {
    private SkriptLootTableParity() {}

    private static LootTable table(Object o) {
        if (o instanceof LootTable t) return t;
        if (Mc.server == null) return null;
        String s = Types.str(o).trim(); Identifier id = Identifier.tryParse(s.contains(":") ? s : "minecraft:" + s); if (id == null) return null;
        return Mc.server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
    }
    private static LootParams params(Object ctx, ServerLevel fallback) {
        if (ctx instanceof LootParams p) return p;
        return new LootParams.Builder(fallback).withParameter(LootContextParams.ORIGIN, Vec3.ZERO).create(LootContextParamSets.CHEST);
    }

    public static void register() {
        expr("[the] loot[ ]table[s] %strings%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object s : a[0].all(c)) { LootTable t = table(s); if (t != null) out.add(t); } return out; });
        expr("[a[n]] loot context %directions% %locations%", a -> Expr.fn(c -> {
            Loc l = Mc.locOf(a[1].one(c)); if (l == null || l.level() == null) return null;
            return new LootParams.Builder(l.level()).withParameter(LootContextParams.ORIGIN, new Vec3(l.x(), l.y(), l.z())).create(LootContextParamSets.CHEST); }));
        expr("[the] loot of %objects%[ (with|using) [[loot] context] %-objects%]", a -> c -> { List<Object> out = new ArrayList<>(); if (Mc.server == null) return out;
            LootParams p = params(a[1] == null ? null : a[1].one(c), Mc.server.overworld());
            for (Object o : a[0].all(c)) { LootTable t = table(o); if (t != null) out.addAll(t.getRandomItems(p)); } return out; });
        effect("generate [the] loot (of|using) %objects%[ (with|using) %-objects%] in %objects%", (c, a) -> {
            if (Mc.server == null) return; LootTable t = table(a[0].one(c)); if (t == null) return;
            LootParams p = params(a[1] == null ? null : a[1].one(c), Mc.server.overworld());
            for (Object inv : a[2].all(c)) if (inv instanceof Container ct) t.fill(ct, p, Mc.server.overworld().getRandom().nextLong());
        });
    }
}

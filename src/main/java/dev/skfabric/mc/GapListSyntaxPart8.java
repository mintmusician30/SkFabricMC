package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.*;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;

/** Gap-list syntax, part 8: recipe discovery and advancement listing. Recipe ids without a namespace use `minecraft:`. */
public final class GapListSyntaxPart8 {
    private GapListSyntaxPart8() {}

    private static ResourceKey<Recipe<?>> key(Object o) {
        String s = Types.str(o).trim().toLowerCase(Locale.ROOT);
        Identifier id = Identifier.tryParse(s.contains(":") ? s : "minecraft:" + s);
        if (id == null) throw new SkriptException("Invalid recipe id '" + s + "'");
        return ResourceKey.create(Registries.RECIPE, id);
    }
    private static List<RecipeHolder<?>> holders(Expr e, Ctx c) {
        List<RecipeHolder<?>> out = new ArrayList<>();
        for (Object o : e.all(c)) out.add(Mc.server.getRecipeManager().byKey(key(o)).orElseThrow(() -> new SkriptException("No recipe with id '" + Types.str(o) + "'")));
        return out;
    }
    private static boolean discovered(Expr players, Expr ids, Ctx c) {
        var ps = Mc.players(players, c); var rs = ids.all(c);
        if (ps.isEmpty() || rs.isEmpty()) return false;
        for (ServerPlayer p : ps) for (Object r : rs) if (!p.getRecipeBook().contains(key(r))) return false;
        return true;
    }

    public static void register() {
        String ids = "[(custom|mc|minecraft)] recipe[s] [with id[s]] %strings%";
        effect("(discover|unlock) " + ids + " for %players%", (c, a) -> { var h = holders(a[0], c); for (ServerPlayer p : Mc.players(a[1], c)) p.awardRecipes(h); });
        effect("(undiscover|lock) " + ids + " for %players%", (c, a) -> { var h = holders(a[0], c); for (ServerPlayer p : Mc.players(a[1], c)) p.resetRecipes(h); });
        cond("%players% (has|have) discovered recipe[s] %strings%", (c, a) -> discovered(a[0], a[1], c));
        cond("%players% (has|have) not discovered recipe[s] %strings%", (c, a) -> {
            var ps = Mc.players(a[0], c); var rs = a[1].all(c);
            for (ServerPlayer p : ps) for (Object r : rs) if (p.getRecipeBook().contains(key(r))) return false;
            return !ps.isEmpty() && !rs.isEmpty();
        });

        expr("[all] available advancements", a -> c -> new ArrayList<Object>(Mc.server.getAdvancements().getAllAdvancements()));
        for (String pat : new String[]{"criteria of %advancements%", "%advancements%'[s] criteria"})
            expr(pat, a -> c -> { List<Object> o = new ArrayList<>(); for (Object x : a[0].all(c)) if (x instanceof AdvancementHolder h) o.addAll(h.value().criteria().keySet()); return o; });
    }
}

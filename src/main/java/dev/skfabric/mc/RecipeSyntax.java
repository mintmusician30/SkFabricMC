package dev.skfabric.mc;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableMultimap;
import dev.skfabric.engine.*;
import net.minecraft.core.component.predicates.PotionsPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.*;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.*;

import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;
import static dev.skfabric.engine.Syntax.effectDetailed;

/**
 * Recipes at runtime: register shaped/shapeless/cooking/stonecutting recipes, remove recipes, discover/lock for players, and read recipe data.
 * Works by rebuilding the (immutable) RecipeMap through reflection and swapping it into the RecipeManager, then re-sending recipes to players.
 * Recipes added this way are not saved: re-register them on every start (e.g. in an `on load` script). Compiled against 26.3; not run in game.
 */
public final class RecipeSyntax {
    private RecipeSyntax() {}

    private static RecipeManager manager() { if (Mc.server == null) throw new SkriptException("The server is not running"); return Mc.server.getRecipeManager(); }
    @SuppressWarnings("unchecked")
    private static Collection<RecipeHolder<?>> all() { return (Collection<RecipeHolder<?>>) (Collection<?>) manager().getRecipes(); }

    private static ResourceKey<Recipe<?>> key(String id) {
        Identifier i = Mc.id(id.contains(":") ? id : "skfabric:" + id);
        if (i == null) throw new SkriptException("'" + id + "' is not a valid recipe id");
        return ResourceKey.create(Registries.RECIPE, i);
    }
    private static ResourceKey<Recipe<?>> lookupKey(String id, boolean mc) { return key(id.contains(":") ? id : (mc ? "minecraft:" : "skfabric:") + id); }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void replace(Collection<RecipeHolder<?>> holders) {
        try {
            ImmutableMultimap.Builder<RecipeType<?>, RecipeHolder<?>> byType = ImmutableMultimap.builder();
            ImmutableMap.Builder<ResourceKey<Recipe<?>>, RecipeHolder<?>> byKey = ImmutableMap.builder();
            Set<ResourceKey<Recipe<?>>> seen = new HashSet<>();
            for (RecipeHolder<?> h : holders) { if (!seen.add(h.id())) continue; byType.put((RecipeType) h.value().getType(), h); byKey.put(h.id(), h); }
            Constructor<RecipeMap> ctor = RecipeMap.class.getDeclaredConstructor(com.google.common.collect.Multimap.class, Map.class);
            ctor.setAccessible(true);
            RecipeMap map = ctor.newInstance(byType.build(), byKey.build());
            Field f = RecipeManager.class.getDeclaredField("recipes"); f.setAccessible(true);
            f.set(manager(), map);
            manager().finalizeRecipeLoading(Mc.server.getWorldData().enabledFeatures());
            Mc.server.getPlayerList().reloadResources();
        } catch (ReflectiveOperationException e) { throw new SkriptException("Could not update recipes in this version: " + e); }
    }
    private static void add(RecipeHolder<?> h) { List<RecipeHolder<?>> l = new ArrayList<>(all()); l.removeIf(x -> x.id().equals(h.id())); l.add(h); replace(l); }
    private static void remove(java.util.function.Predicate<RecipeHolder<?>> p) { List<RecipeHolder<?>> l = new ArrayList<>(all()); if (l.removeIf(p)) replace(l); }

    /** The item behind an ingredient/result value, or null when the value is not an item at all (so callers can say so instead of treating it as air). */
    private static ItemStack stack(Object o) {
        if (o instanceof ItemStack s) return s;
        if (o instanceof net.minecraft.world.item.Item || o instanceof Mc.Blk) { try { return Mc.stackOf(o); } catch (RuntimeException e) { return null; } }
        return null;
    }
    private static Ingredient ingredient(Object o) {
        if (o instanceof Ingredient ing) return ing;
        if (o instanceof net.minecraft.tags.TagKey<?> tk) {
            if (tk.isFor(Registries.ITEM)) return Ingredient.of(BuiltInRegistries.ITEM.getOrThrow((net.minecraft.tags.TagKey<net.minecraft.world.item.Item>) tk));
            throw new SkriptException("Recipe ingredients must be item tags, got " + Types.str(o));
        }
        if (o instanceof String str && str.startsWith("#")) {
            Identifier id = Mc.id(str.substring(1));
            if (id != null) return Ingredient.of(BuiltInRegistries.ITEM.getOrThrow(net.minecraft.tags.TagKey.create(Registries.ITEM, id)));
        }
        ItemStack s = stack(o);
        if (s == null || s.isEmpty()) throw new SkriptException("Recipe ingredients must be items, got " + Types.str(o));
        return Ingredient.of(s.getItem());
    }
    private static ItemStackTemplate template(Object o) {
        ItemStack s = stack(o);
        if (s == null || s.isEmpty()) throw new SkriptException("A recipe needs a non-air result");
        return new ItemStackTemplate(s.getItem(), s.getCount());
    }
    private static Object resultOf(Recipe<?> r) {
        for (Class<?> k = r.getClass(); k != null; k = k.getSuperclass())
            for (Field f : k.getDeclaredFields()) if (f.getType() == ItemStackTemplate.class) { try { f.setAccessible(true); ItemStackTemplate t = (ItemStackTemplate) f.get(r); return new ItemStack(t.item(), t.count()); } catch (ReflectiveOperationException e) { return null; } }
        return null;
    }
    private static List<RecipeHolder<?>> byIds(List<Object> ids) {
        List<RecipeHolder<?>> out = new ArrayList<>();
        for (Object o : ids) { RecipeHolder<?> h = all().stream().filter(x -> x.id().identifier().equals(Mc.id(Types.str(o).contains(":") ? Types.str(o) : "skfabric:" + Types.str(o)))
                || x.id().identifier().getPath().equals(Types.str(o))).findFirst().orElse(null); if (h != null) out.add(h); }
        return out;
    }

    private static Ingredient one(EntrySections.Entries e, Ctx c, String key) {
        Object o = e.one(key, c); if (o == null) throw new SkriptException("This recipe needs an '" + key + "' entry"); return ingredient(o);
    }
    private static String id(EntrySections.Entries e, Ctx c) { String id = e.str("id", c, ""); if (id.isEmpty()) throw new SkriptException("A recipe needs an 'id' entry"); return id; }
    private static ItemStackTemplate result(EntrySections.Entries e, Ctx c) { Object o = e.one("result", c); if (o == null) throw new SkriptException("A recipe needs a 'result' entry"); return template(o); }

    private static PotionIngredient potionIngredient(Object o, String role) {
        if (o instanceof PotionIngredient p) return p;
        ItemStack s = stack(o);
        if (s == null || s.isEmpty()) throw new SkriptException("Brewing recipe " + role + " must be an item, got " + Types.str(o));
        PotionContents contents = s.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        if (contents != null) {
            var potion = contents.potion();
            if (potion.isPresent()) return PotionIngredient.of(s.getItem(), PotionsPredicate.ofPotion(potion.get()));
        }
        return PotionIngredient.of(s.getItem());
    }

    /** `register ... recipe:` block forms (entries: id, result, ingredient(s), group, experience, cooking time ...). */
    private static void sections() {
        EntrySections.register("register [a] [new] shapeless recipe", (c, a, e) -> {
            List<Ingredient> l = new ArrayList<>(); for (Object o : e.all("ingredients", c)) l.add(ingredient(o));
            if (l.isEmpty() || l.size() > 9) throw new SkriptException("A shapeless recipe needs 1 to 9 'ingredients'");
            add(new RecipeHolder<>(key(id(e, c)), new ShapelessRecipe(new Recipe.CommonInfo(true), new CraftingRecipe.CraftingBookInfo(CraftingBookCategory.MISC, e.str("group", c, "")), result(e, c), l))); });
        EntrySections.register("register [a] [new] shaped recipe", (c, a, e) -> {
            List<Object> ing = e.all("ingredients", c);
            if (ing.isEmpty() || ing.size() > 9) throw new SkriptException("A shaped recipe needs 1 to 9 'ingredients' (row by row; use air for an empty slot)");
            int width = ing.size() <= 4 ? Math.min(2, ing.size()) : 3, rows = (ing.size() + width - 1) / width;
            Map<Character, Ingredient> map = new HashMap<>(); String[] shape = new String[rows]; char ch = 'a';
            for (int r = 0; r < rows; r++) { StringBuilder sb = new StringBuilder(); for (int col = 0; col < width; col++) { int i = r * width + col; ItemStack st = i < ing.size() ? stack(ing.get(i)) : null;
                if (i < ing.size() && st == null) throw new SkriptException("Recipe ingredients must be items, got " + Types.str(ing.get(i)));
                if (st == null || st.isEmpty()) sb.append(' '); else { map.put(ch, Ingredient.of(st.getItem())); sb.append(ch++); } } shape[r] = sb.toString(); }
            if (map.isEmpty()) throw new SkriptException("A shaped recipe needs at least one non-air ingredient");
            add(new RecipeHolder<>(key(id(e, c)), new ShapedRecipe(new Recipe.CommonInfo(true), new CraftingRecipe.CraftingBookInfo(CraftingBookCategory.MISC, e.str("group", c, "")), ShapedRecipePattern.of(map, shape), result(e, c)))); });
        String[][] cooks = {{"furnace", "furnace"}, {"(blast furnace|blasting)", "blast"}, {"smok(er|ing)", "smoke"}, {"campfire", "camp"}};
        for (String[] k : cooks)
            EntrySections.register("register [a] [new] " + k[0] + " recipe", (c, a, e) -> {
                var info = new Recipe.CommonInfo(true); var book = new AbstractCookingRecipe.CookingBookInfo(CookingBookCategory.MISC, e.str("group", c, ""));
                Ingredient in = one(e, c, "ingredient"); ItemStackTemplate res = result(e, c); float xp = (float) e.num("experience", c, 0);
                Object t = e.one("cooking time", c); int time = t instanceof Types.Timespan ts ? (int) ts.ticks() : t == null ? 200 : (int) Types.toNum(t);
                Recipe<?> r = switch (k[1]) { case "blast" -> new BlastingRecipe(info, book, in, res, xp, time); case "smoke" -> new SmokingRecipe(info, book, in, res, xp, time); case "camp" -> new CampfireCookingRecipe(info, book, in, res, xp, time); default -> new SmeltingRecipe(info, book, in, res, xp, time); };
                add(new RecipeHolder<>(key(id(e, c)), r)); });
        EntrySections.registerDetailed("register [a] [new] (furnace|1:smoking|2:blasting|3:campfire) recipe", (c, a, e, src) -> {
            String low = src.toLowerCase(Locale.ROOT);
            String kind = low.contains("smok") ? "smoke" : low.contains("blast") ? "blast" : low.contains("camp") ? "camp" : "furnace";
            var info = new Recipe.CommonInfo(true); var book = new AbstractCookingRecipe.CookingBookInfo(CookingBookCategory.MISC, e.str("group", c, ""));
            Ingredient in = one(e, c, "ingredient"); ItemStackTemplate res = result(e, c); float xp = (float) e.num("experience", c, 0);
            Object t = e.one("cooking time", c); int time = t instanceof Types.Timespan ts ? (int) ts.ticks() : t == null ? 200 : (int) Types.toNum(t);
            Recipe<?> r = switch (kind) { case "blast" -> new BlastingRecipe(info, book, in, res, xp, time); case "smoke" -> new SmokingRecipe(info, book, in, res, xp, time); case "camp" -> new CampfireCookingRecipe(info, book, in, res, xp, time); default -> new SmeltingRecipe(info, book, in, res, xp, time); };
            add(new RecipeHolder<>(key(id(e, c)), r));
        });
        EntrySections.register("register [a] [new] (brewing recipe|potion mix)", (c, a, e) -> {
            String mixId = id(e, c);
            ItemStackTemplate out = result(e, c);
            Object inputObj = e.one("input", c), ingredientObj = e.one("ingredient", c);
            if (inputObj == null) throw new SkriptException("A brewing recipe needs an 'input' entry");
            if (ingredientObj == null) throw new SkriptException("A brewing recipe needs an 'ingredient' entry");
            PotionIngredient input = potionIngredient(inputObj, "input");
            PotionIngredient reagent = potionIngredient(ingredientObj, "ingredient");
            add(new RecipeHolder<>(key(mixId), new BrewingRecipe(input, reagent, out)));
        });
        EntrySections.register("register [a] [new] smithing transform recipe", (c, a, e) -> add(new RecipeHolder<>(key(id(e, c)),
                new SmithingTransformRecipe(new Recipe.CommonInfo(true), e.expr("template") == null ? Optional.empty() : Optional.of(one(e, c, "template")), one(e, c, "base"), e.expr("addition") == null ? Optional.empty() : Optional.of(one(e, c, "addition")), result(e, c)))));
        EntrySections.register("register [a] [new] transmute recipe", (c, a, e) -> add(new RecipeHolder<>(key(id(e, c)),
                new TransmuteRecipe(new Recipe.CommonInfo(true), new CraftingRecipe.CraftingBookInfo(CraftingBookCategory.MISC, e.str("group", c, "")), one(e, c, "input"), one(e, c, "material"),
                        net.minecraft.advancements.predicates.MinMaxBounds.Ints.ANY, TransmuteResult.fromTemplate(result(e, c)), e.bool("add material count to result", c, false)))));
        EntrySections.register("register [a] [new] stone[ ]cutt(ing|er) recipe", (c, a, e) -> add(new RecipeHolder<>(key(id(e, c)), new StonecutterRecipe(new Recipe.CommonInfo(true), one(e, c, "ingredient"), result(e, c)))));
    }

    public static void register() {
        sections();
        // ---- register
        for (String kind : new String[]{"shaped", "shapeless"})
            effect("register [new] " + kind + " recipe for %itemtype% (using|with ingredients) %itemtypes% with id %string% [in group %-string%]", (c, a) -> {
                ItemStackTemplate result = template(a[0].one(c)); List<Object> ing = a[1].all(c); String id = Types.str(a[2].one(c)); String group = a[3] == null ? "" : Types.str(a[3].one(c));
                if (kind.equals("shapeless")) {
                    List<Ingredient> l = new ArrayList<>(); for (Object o : ing) l.add(ingredient(o));
                    if (l.isEmpty() || l.size() > 9) throw new SkriptException("A shapeless recipe needs 1 to 9 ingredients");
                    add(new RecipeHolder<>(key(id), new ShapelessRecipe(new Recipe.CommonInfo(true), new CraftingRecipe.CraftingBookInfo(CraftingBookCategory.MISC, group), result, l)));
                } else {
                    if (ing.isEmpty() || ing.size() > 9) throw new SkriptException("A shaped recipe needs 1 to 9 ingredients (row by row; use air for an empty slot)");
                    int width = ing.size() <= 4 ? Math.min(2, ing.size()) : 3, rows = (ing.size() + width - 1) / width;
                    Map<Character, Ingredient> map = new HashMap<>(); String[] shape = new String[rows]; char ch = 'a';
                    for (int r = 0; r < rows; r++) { StringBuilder sb = new StringBuilder();
                        for (int col = 0; col < width; col++) { int i = r * width + col; ItemStack s = i < ing.size() ? stack(ing.get(i)) : null;
                            if (i < ing.size() && s == null) throw new SkriptException("Recipe ingredients must be items, got " + Types.str(ing.get(i)));
                            if (s == null || s.isEmpty()) sb.append(' '); else { map.put(ch, Ingredient.of(s.getItem())); sb.append(ch++); } }
                        shape[r] = sb.toString(); }
                    if (map.isEmpty()) throw new SkriptException("A shaped recipe needs at least one non-air ingredient");
                    add(new RecipeHolder<>(key(id), new ShapedRecipe(new Recipe.CommonInfo(true), new CraftingRecipe.CraftingBookInfo(CraftingBookCategory.MISC, group), ShapedRecipePattern.of(map, shape), result)));
                } });
        String[][] cooks = {{"furnace", "furnace"}, {"blast furnace|blasting", "blast"}, {"smok(er|ing)", "smoke"}, {"campfire", "camp"}};
        for (String[] k : cooks)
            effect("register [new] (" + k[0] + ") recipe for %itemtype% (using|with ingredient) %itemtype% with id %string% [[and] with (experience|xp) %-number%] [[and] with [cook[ing]] time %-timespan%]", (c, a) -> {
                ItemStackTemplate result = template(a[0].one(c)); Ingredient in = ingredient(a[1].one(c)); String id = Types.str(a[2].one(c));
                float xp = a[3] == null ? 0f : (float) Types.toNum(a[3].one(c)); int time = a[4] == null ? 200 : (int) Mc.ticksOf(a[4].one(c), 0);
                var info = new Recipe.CommonInfo(true); var book = new AbstractCookingRecipe.CookingBookInfo(CookingBookCategory.MISC, "");
                Recipe<?> r = switch (k[1]) { case "blast" -> new BlastingRecipe(info, book, in, result, xp, time); case "smoke" -> new SmokingRecipe(info, book, in, result, xp, time); case "camp" -> new CampfireCookingRecipe(info, book, in, result, xp, time); default -> new SmeltingRecipe(info, book, in, result, xp, time); };
                add(new RecipeHolder<>(key(id), r)); });
        effectDetailed("register [new] (shaped|1:shapeless) recipe for %itemtype% (using|with ingredients) %itemtypes/recipechoices% with id %string% [in group %-string%]", (c, a, src) -> {
            boolean shapeless = src.toLowerCase(Locale.ROOT).contains("shapeless");
            ItemStackTemplate result = template(a[0].one(c)); List<Object> ing = a[1].all(c); String id = Types.str(a[2].one(c)); String group = a[3] == null ? "" : Types.str(a[3].one(c));
            if (shapeless) {
                List<Ingredient> l = new ArrayList<>(); for (Object o : ing) l.add(ingredient(o));
                if (l.isEmpty() || l.size() > 9) throw new SkriptException("A shapeless recipe needs 1 to 9 ingredients");
                add(new RecipeHolder<>(key(id), new ShapelessRecipe(new Recipe.CommonInfo(true), new CraftingRecipe.CraftingBookInfo(CraftingBookCategory.MISC, group), result, l)));
            } else {
                if (ing.isEmpty() || ing.size() > 9) throw new SkriptException("A shaped recipe needs 1 to 9 ingredients (row by row; use air for an empty slot)");
                int width = ing.size() <= 4 ? Math.min(2, ing.size()) : 3, rows = (ing.size() + width - 1) / width;
                Map<Character, Ingredient> map = new HashMap<>(); String[] shape = new String[rows]; char ch = 'a';
                for (int r = 0; r < rows; r++) { StringBuilder sb = new StringBuilder();
                    for (int col = 0; col < width; col++) { int i = r * width + col; Object cell = i < ing.size() ? ing.get(i) : null;
                        Ingredient cIng = null;
                        if (cell instanceof Ingredient ii) cIng = ii;
                        else { ItemStack st = cell == null ? null : stack(cell); if (i < ing.size() && st == null) throw new SkriptException("Recipe ingredients must be items, got " + Types.str(cell)); if (st != null && !st.isEmpty()) cIng = Ingredient.of(st.getItem()); }
                        if (cIng == null) sb.append(' '); else { map.put(ch, cIng); sb.append(ch++); } }
                    shape[r] = sb.toString(); }
                if (map.isEmpty()) throw new SkriptException("A shaped recipe needs at least one non-air ingredient");
                add(new RecipeHolder<>(key(id), new ShapedRecipe(new Recipe.CommonInfo(true), new CraftingRecipe.CraftingBookInfo(CraftingBookCategory.MISC, group), ShapedRecipePattern.of(map, shape), result)));
            }
        });
        effectDetailed("register [new] (furnace|1:(blast furnace|blasting)|2:smok(er|ing)|3:campfire) recipe for %itemtype% (using|with ingredient) %itemtype/recipechoice% with id %string% [[and ]with exp[erience] %-number%] [[and ]with cook[ ]time %-timespan%] [in group %-string%]", (c, a, src) -> {
            ItemStackTemplate result = template(a[0].one(c)); Ingredient in = ingredient(a[1].one(c)); String id = Types.str(a[2].one(c));
            float xp = a[3] == null ? 0f : (float) Types.toNum(a[3].one(c)); int time = a[4] == null ? 200 : (int) Mc.ticksOf(a[4].one(c), 0);
            String group = a[5] == null ? "" : Types.str(a[5].one(c));
            String low = src.toLowerCase(Locale.ROOT); String kind = low.contains("blast") ? "blast" : low.contains("smok") ? "smoke" : low.contains("camp") ? "camp" : "furnace";
            var info = new Recipe.CommonInfo(true); var book = new AbstractCookingRecipe.CookingBookInfo(CookingBookCategory.MISC, group);
            Recipe<?> r = switch (kind) { case "blast" -> new BlastingRecipe(info, book, in, result, xp, time); case "smoke" -> new SmokingRecipe(info, book, in, result, xp, time); case "camp" -> new CampfireCookingRecipe(info, book, in, result, xp, time); default -> new SmeltingRecipe(info, book, in, result, xp, time); };
            add(new RecipeHolder<>(key(id), r));
        });
        effect("register [new] stone[ ]cutt(ing|er) recipe for %itemtype% (using|with ingredient) %itemtype% with id %string% [in group %-string%]", (c, a) ->
                add(new RecipeHolder<>(key(Types.str(a[2].one(c))), new StonecutterRecipe(new Recipe.CommonInfo(true), ingredient(a[1].one(c)), template(a[0].one(c))))));

        // ---- remove
        effect("remove [(custom|mc|minecraft)] recipe[s] %strings%", (c, a) -> { Set<String> ids = new HashSet<>(); for (Object o : a[0].all(c)) ids.add(Types.str(o)); remove(h -> ids.contains(h.id().identifier().toString()) || ids.contains(h.id().identifier().getPath()) && h.id().identifier().getNamespace().equals("skfabric")); });
        effect("remove [(custom|1:(mc|minecraft))] recipe[s] [with id[s]] %strings%", (c, a) -> { Set<String> ids = new HashSet<>(); for (Object o : a[0].all(c)) ids.add(Types.str(o)); remove(h -> ids.contains(h.id().identifier().toString()) || ids.contains(h.id().identifier().getPath())); });
        effect("remove all [(1:(mc|minecraft))] recipe[s]", (c, a) -> remove(h -> true));
        effect("remove [(custom|1:(mc|minecraft))] recipe[s] [with id[s]] %strings% [from plugin %-string%] from %itemtype%", (c, a) -> { Set<String> ids = new HashSet<>(); for (Object o : a[0].all(c)) ids.add(Types.str(o)); remove(h -> ids.contains(h.id().identifier().toString()) || ids.contains(h.id().identifier().getPath())); });

        // ---- players
        effect("(discover|unlock) [(custom|mc|minecraft)] recipe[s] [with id[s]] %strings% for %players%", (c, a) -> { var hs = byIds(a[0].all(c)); for (ServerPlayer p : Mc.players(a[1], c)) p.awardRecipes(hs); });
        effect("(undiscover|lock) [(custom|mc|minecraft)] recipe[s] [with id[s]] %strings% for %players%", (c, a) -> { var hs = byIds(a[0].all(c)); for (ServerPlayer p : Mc.players(a[1], c)) p.resetRecipes(hs); });

        // ---- read
        expr("result[s] of recipe[s] [with id[s]] %strings%", a -> c -> { List<Object> out = new ArrayList<>(); for (var h : byIds(a[0].all(c))) { Object r = resultOf(h.value()); if (r != null) out.add(r); } return out; });
        expr("cook[ ]time of recipe[s] [with id[s]] %strings%", a -> c -> { List<Object> out = new ArrayList<>(); for (var h : byIds(a[0].all(c))) if (h.value() instanceof AbstractCookingRecipe r) out.add(new Types.Timespan(r.cookingTime())); return out; });
        expr("(experience|[e]xp) of recipe[s] [with id[s]] %strings%", a -> c -> { List<Object> out = new ArrayList<>(); for (var h : byIds(a[0].all(c))) if (h.value() instanceof AbstractCookingRecipe r) out.add((double) r.experience()); return out; });
        expr("recipe type of recipe[s] [with id[s]] %strings%", a -> c -> { List<Object> out = new ArrayList<>(); for (var h : byIds(a[0].all(c))) out.add(BuiltInRegistries.RECIPE_TYPE.getKey(h.value().getType()).getPath()); return out; });
        expr("material choice of %itemtypes/minecrafttags%", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) { try { out.add(ingredient(o)); } catch (SkriptException ignored) {} }
            return out;
        });
        expr("[(all [[of] the]|the)] [(1:(mc|minecraft)|2:custom)] recipe[s] [(for|of) %-itemtypes%]", a -> c -> { List<Object> out = new ArrayList<>(); List<Object> want = a[0] == null ? List.of() : a[0].all(c);
            for (var h : all()) { if (!want.isEmpty()) { Object r = resultOf(h.value()); if (r == null || !Mc.itemMatches(r, want)) continue; } out.add(h.id().identifier().toString()); } return out; });
    }
}

package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.event;
import static dev.skfabric.engine.Syntax.expr;
import static dev.skfabric.engine.SkriptPropertyParity.add;

/**
 * Virtual furnaces: furnaces that exist only as an inventory plus a tick loop (no block). Recipes come from registered custom
 * recipes first, then from the vanilla recipe manager if "register all virtual ... recipes" was used. Fuel works the same way.
 */
public final class SkriptVirtualFurnaceParity {
    private SkriptVirtualFurnaceParity() {}

    /** Cook and fuel speed multipliers. */
    public record Props(double cook, double fuel) {}

    public static final class Furnace {
        final UUID id = UUID.randomUUID();
        String name; String kind = "furnace"; Props props = new Props(1, 1);
        final SimpleContainer inv = new SimpleContainer(3);
        final SimpleContainerData data = new SimpleContainerData(4);
        double burn, burnMax, cook, cookTotal;
        @Override public String toString() { return "virtual " + kind + " '" + name + "'"; }
    }

    private record Rec(ItemStack result, int ticks) {}
    private static final Map<UUID, Furnace> ALL = new LinkedHashMap<>();
    private static final Map<Item, Rec> CUSTOM = new LinkedHashMap<>();
    private static final Map<Item, Integer> FUEL = new LinkedHashMap<>();
    private static boolean vanillaFuels;
    private static final java.util.Set<String> VANILLA_RECIPES = new java.util.HashSet<>();

    private static int vanillaBurn(ItemStack s) {
        if (s.is(Items.LAVA_BUCKET)) return 20000; if (s.is(Items.COAL_BLOCK)) return 16000; if (s.is(Items.DRIED_KELP_BLOCK)) return 4000;
        if (s.is(Items.BLAZE_ROD)) return 2400; if (s.is(Items.COAL) || s.is(Items.CHARCOAL)) return 1600;
        if (s.is(ItemTags.LOGS) || s.is(ItemTags.PLANKS)) return 300; if (s.is(ItemTags.WOODEN_SLABS)) return 150;
        if (s.is(Items.STICK) || s.is(ItemTags.SAPLINGS)) return 100; if (s.is(Items.BAMBOO)) return 50; if (s.is(ItemTags.WOOL)) return 100;
        return 0;
    }
    private static int burnTime(ItemStack s) {
        Integer b = FUEL.get(s.getItem()); if (b != null) return b;
        return vanillaFuels ? vanillaBurn(s) : 0;
    }
    private static Rec recipe(Furnace f, ItemStack in) {
        if (in.isEmpty()) return null;
        Rec r = CUSTOM.get(in.getItem()); if (r != null) return r;
        if (!VANILLA_RECIPES.contains(f.kind) || Mc.server == null) return null;
        ServerLevel w = Mc.server.overworld();
        RecipeType<? extends AbstractCookingRecipe> t = f.kind.equals("smoker") ? RecipeType.SMOKING : f.kind.equals("blast furnace") ? RecipeType.BLASTING : RecipeType.SMELTING;
        SingleRecipeInput input = new SingleRecipeInput(in);
        var found = Mc.server.getRecipeManager().getRecipeFor(t, input, w);
        return found.map(h -> new Rec(h.value().assemble(input), h.value().cookingTime())).orElse(null);
    }

    private static void tick(Furnace f) {
        ItemStack in = f.inv.getItem(0), fuel = f.inv.getItem(1), out = f.inv.getItem(2);
        Rec r = recipe(f, in);
        boolean can = r != null && (out.isEmpty() || (ItemStack.isSameItemSameComponents(out, r.result) && out.getCount() + r.result.getCount() <= out.getMaxStackSize()));
        if (f.burn > 0) f.burn = Math.max(0, f.burn - f.props.fuel());
        if (f.burn <= 0 && can && !fuel.isEmpty()) {
            int b = burnTime(fuel);
            if (b > 0) { f.burn = b; f.burnMax = b; ItemStack burned = fuel.copy(); fuel.shrink(1);
                if (Bus.has("virtual furnace fuel burn")) Bus.fire("virtual furnace fuel burn", c -> c.set("furnace", f).set("item", burned)); }
        }
        f.cookTotal = r == null ? 0 : r.ticks;
        if (f.burn > 0 && can) {
            f.cook += f.props.cook();
            if (f.cook >= r.ticks) {
                f.cook = 0; ItemStack source = in.copy(); in.shrink(1);
                if (out.isEmpty()) f.inv.setItem(2, r.result.copy()); else out.grow(r.result.getCount());
                f.inv.setChanged();
                if (Bus.has("virtual furnace smelt")) Bus.fire("virtual furnace smelt", c -> c.set("furnace", f).set("item", source).set("result", r.result.copy()));
            }
        } else if (f.cook > 0) f.cook = Math.max(0, f.cook - 2);
        f.data.set(0, (int) Math.ceil(f.burn)); f.data.set(1, (int) f.burnMax); f.data.set(2, (int) f.cook); f.data.set(3, (int) f.cookTotal);
    }

    private static boolean matches(Expr filter, Ctx c) {
        if (filter == null) return true;
        Object it = c.get("item"); if (!(it instanceof ItemStack have)) return false;
        for (Object w : filter.all(c)) { ItemStack s = Mc.stackOf(w); if (s != null && s.getItem() == have.getItem()) return true; }
        return false;
    }
    private static List<Furnace> machines(Expr e, Ctx c) { List<Furnace> out = new ArrayList<>(); for (Object o : e.all(c)) if (o instanceof Furnace f) out.add(f); return out; }
    private static Props parseProps(String raw) {
        double cook = 1, fuel = 1;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("cook\\s*(?:speed\\s*)?(?:multiplier|speed)?\\s*[:=]?\\s*([0-9]+(?:\\.[0-9]+)?)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(raw == null ? "" : raw);
        if (m.find()) cook = Double.parseDouble(m.group(1));
        m = java.util.regex.Pattern.compile("fuel\\s*(?:speed\\s*)?(?:multiplier|speed)?\\s*[:=]?\\s*([0-9]+(?:\\.[0-9]+)?)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(raw == null ? "" : raw);
        if (m.find()) fuel = Double.parseDouble(m.group(1));
        return new Props(cook, fuel);
    }


    public static void register() {
        expr("virtual furnace (named|with name) %string%[ with [[furnace ]properties] %-objects%]", a -> Expr.fn(c -> {
            Furnace f = new Furnace(); f.name = Types.str(a[0].one(c)); if (a[1] != null && a[1].one(c) instanceof Props p) f.props = p; ALL.put(f.id, f); return f; }));
        expr("[a[n]] [new] virtual (furnace|smoker|blast furnace) (named|with name) %string%", a -> Expr.fn(c -> { Furnace f = new Furnace(); f.name = Types.str(a[0].one(c)); ALL.put(f.id, f); return f; }));
        expr("all virtual (machines|furnaces)", a -> c -> new ArrayList<Object>(ALL.values()));
        expr("[virtual] (machine|furnace)[s] (from|with) (id|uuid)[s] %strings%", a -> c -> { List<Object> out = new ArrayList<>();
            for (Object s : a[0].all(c)) try { Furnace f = ALL.get(UUID.fromString(Types.str(s).trim())); if (f != null) out.add(f); } catch (IllegalArgumentException e) { /* not a uuid */ }
            return out; });
        expr("default (furnace|blast furnace|smoker) properties", a -> Expr.fn(c -> new Props(1, 1)));
        Types.resolver("machineproperty|machineproperties", raw -> parseProps(raw));
        for (String propPat : new String[]{"with %-machineproperty%", "with properties %-machineproperty%", "with furnace properties %-machineproperty%"}) {
            expr(propPat, a -> Expr.fn(c -> {
                Object o = a[0] == null ? null : a[0].one(c);
                if (o instanceof Props p) return p;
                return o == null ? new Props(1, 1) : parseProps(Types.str(o));
            }));
        }
        for (String pat : new String[]{
                "[a[n]] [(:glowing)] virtual furnace item as %itemtype% with (inventory|gui) name %string% [[and ]with cook speed multiplier %number%] [[and ]with fuel speed multiplier %number%]",
                "[a[n]] [(:glowing)] virtual furnace item as %itemtype% with (inventory|gui) name %string% "}) {
            expr(pat, a -> Expr.fn(c -> {
                ItemStack base = Mc.stackOf(a[0].one(c)); if (base == null || base.isEmpty()) base = new ItemStack(Items.FURNACE);
                Furnace f = new Furnace(); f.name = Types.str(a[1].one(c));
                if (a.length > 2 && a[2] != null) f.props = new Props(Types.toNum(a[2].one(c)), a.length > 3 && a[3] != null ? Types.toNum(a[3].one(c)) : 1);
                ALL.put(f.id, f);
                ItemStack out = base.copy(); out.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Mc.text(f.name));
                net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, out, tag -> tag.putString("skfabric:virtual_furnace", f.id.toString()));
                return out;
            }));
        }
        Types.resolver("machineproperty|machineproperties", raw -> parseProps(raw));
        for (String propPat : new String[]{"with %-machineproperty%", "with properties %-machineproperty%", "with furnace properties %-machineproperty%"}) {
            expr(propPat, a -> Expr.fn(c -> {
                Object o = a[0] == null ? null : a[0].one(c);
                if (o instanceof Props p) return p;
                return o == null ? new Props(1, 1) : parseProps(Types.str(o));
            }));
        }
        for (String pat : new String[]{
                "[a[n]] [(:glowing)] virtual furnace item as %itemtype% with (inventory|gui) name %string% [[and ]with cook speed multiplier %number%] [[and ]with fuel speed multiplier %number%]",
                "[a[n]] [(:glowing)] virtual furnace item as %itemtype% with (inventory|gui) name %string% "}) {
            expr(pat, a -> Expr.fn(c -> {
                ItemStack base = Mc.stackOf(a[0].one(c)); if (base == null || base.isEmpty()) base = new ItemStack(Items.FURNACE);
                Furnace f = new Furnace(); f.name = Types.str(a[1].one(c));
                if (a.length > 2 && a[2] != null) f.props = new Props(Types.toNum(a[2].one(c)), a.length > 3 && a[3] != null ? Types.toNum(a[3].one(c)) : 1);
                ALL.put(f.id, f);
                ItemStack out = base.copy(); out.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Mc.text(f.name));
                net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, out, tag -> tag.putString("skfabric:virtual_furnace", f.id.toString()));
                return out;
            }));
        }
        expr("[virtual] furnace properties [[and ]with cook speed multiplier %number%][ [and ]with fuel speed multiplier %number%]", a -> Expr.fn(c -> new Props(a[0] == null ? 1 : Types.toNum(a[0].one(c)), a[1] == null ? 1 : Types.toNum(a[1].one(c)))));
        expr("with cook speed multiplier %number% and [with] fuel speed multiplier %number%", a -> Expr.fn(c -> new Props(Types.toNum(a[0].one(c)), Types.toNum(a[1].one(c)))));
        add("virtual machine id|virtual furnace id|machine id|furnace id|virtual machine uuid|virtual furnace uuid|machine uuid|furnace uuid", o -> o instanceof Furnace f ? f.id.toString() : null, null);
        add("virtual machine name|virtual furnace name|machine name|furnace name", o -> o instanceof Furnace f ? f.name : null, (o, v) -> { if (o instanceof Furnace f && v != null) f.name = Types.str(v); });
        add("virtual machine inventory|virtual furnace inventory|machine inventory|furnace inventory", o -> o instanceof Furnace f ? f.inv : null, null);

        effect("register all vanilla [furnace] fuels", (c, a) -> vanillaFuels = true);
        effect("register all virtual (furnace|smoker|blast furnace) recipes", (c, a) -> { VANILLA_RECIPES.add("furnace"); VANILLA_RECIPES.add("smoker"); VANILLA_RECIPES.add("blast furnace"); });
        effect("register furnace fuel %itemtype% with burn time %timespan%", (c, a) -> { ItemStack s = Mc.stackOf(a[0].one(c)); if (s != null) FUEL.put(s.getItem(), (int) Mc.ticksOf(a[1].one(c), 0)); });
        effect("register virtual furnace recipe for %itemtype% using %itemtype%[ with cooktime %-timespan%]", (c, a) -> {
            ItemStack res = Mc.stackOf(a[0].one(c)), in = Mc.stackOf(a[1].one(c)); if (res == null || in == null) return;
            CUSTOM.put(in.getItem(), new Rec(res.copy(), a[2] == null ? 200 : (int) Mc.ticksOf(a[2].one(c), 0))); });
        effect("open virtual (furnace|machine) %objects% to %players%", (c, a) -> {
            for (Furnace f : machines(a[0], c)) for (ServerPlayer p : Mc.players(a[1], c))
                p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new FurnaceMenu(id, inv, f.inv, f.data), Mc.text(f.name))); });

        event("virtual furnace smelt", "virtual furnace (smelt|cook)[ed|ing] [of %-itemtypes%]", a -> c -> matches(a[0], c));
        event("virtual furnace fuel burn", "virtual furnace fuel burn[ing] [of %-itemtypes%]", a -> c -> matches(a[0], c));
        event("virtual furnace extract", "virtual furnace [item] extract[ion] [of %-itemtypes%]", a -> c -> matches(a[0], c));
    }

    public static void registerHooks() {
        ServerTickEvents.END_SERVER_TICK.register(s -> { for (Furnace f : new ArrayList<>(ALL.values())) tick(f); });
    }
}

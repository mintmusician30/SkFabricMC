package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantable;

import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;

/** Gap-list syntax, part 6: item data components (scalar ones, container-like ones, has/clear/reset). */
public final class GapListSyntaxPart6 {
    private GapListSyntaxPart6() {}

    private static final String ITEMS = "%itemstacks/itemtypes%";

    /** Registers `X's NAME` and `[the] NAME of X` for one component. merge builds the new value from the old one (may be null). */
    private static <T> void comp(String name, DataComponentType<T> type, Function<T, Object> out, BiFunction<T, Object, T> merge, boolean presence) {
        for (String pat : new String[]{ITEMS + "'[s] " + name, "[the] " + name + " of " + ITEMS}) {
            expr(pat, a -> new Expr() {
                @Override public List<Object> all(Ctx c) {
                    List<Object> o = new ArrayList<>();
                    for (ItemStack s : GapListSyntaxPart3.stacks(a[0], c, new boolean[1])) {
                        T v = s.get(type);
                        if (presence) o.add(v != null); else if (v != null) o.add(out.apply(v));
                    }
                    return o;
                }
                @Override public boolean changeable() { return true; }
                @Override public void change(Ctx c, Mode m, List<Object> v) {
                    boolean[] conv = new boolean[1]; List<ItemStack> list = GapListSyntaxPart3.stacks(a[0], c, conv);
                    for (ItemStack s : list) {
                        if (m == Mode.DELETE || v.isEmpty() || (presence && !Types.truthy(v.get(0)))) { s.remove(type); continue; }
                        Object n = v.get(0);
                        if (m == Mode.ADD || m == Mode.REMOVE) { Object cur = s.get(type) == null ? 0.0 : out.apply(s.get(type)); n = Types.toNum(cur) + (m == Mode.ADD ? 1 : -1) * Types.toNum(n); }
                        s.set(type, merge.apply(s.get(type), n));
                    }
                    GapListSyntaxPart3.store(a[0], c, conv, list);
                }
            });
        }
    }
    private static int i(Object o) { return (int) Types.toNum(o); }
    private static Identifier id(Object o) { Identifier x = Identifier.tryParse(Types.str(o)); if (x == null) throw new SkriptException("Invalid id: " + Types.str(o)); return x; }

    private static List<ItemStack> contents(ItemStack s, int which) {
        List<ItemStack> o = new ArrayList<>();
        switch (which) {
            case 0 -> { ItemContainerContents x = s.get(DataComponents.CONTAINER); if (x != null) for (ItemStackTemplate t : x.nonEmptyItems()) o.add(t.create()); }
            case 1 -> { BundleContents x = s.get(DataComponents.BUNDLE_CONTENTS); if (x != null) for (ItemStackTemplate t : x.items()) o.add(t.create()); }
            default -> { ChargedProjectiles x = s.get(DataComponents.CHARGED_PROJECTILES); if (x != null) for (ItemStackTemplate t : x.items()) o.add(t.create()); }
        }
        return o;
    }
    private static void setContents(ItemStack s, int which, List<ItemStack> items) {
        List<ItemStackTemplate> t = items.stream().filter(x -> !x.isEmpty()).map(ItemStackTemplate::fromNonEmptyStack).toList();
        switch (which) {
            case 0 -> s.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items.stream().filter(x -> !x.isEmpty()).toList()));
            case 1 -> s.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(t));
            default -> s.set(DataComponents.CHARGED_PROJECTILES, new ChargedProjectiles(t));
        }
    }
    private static void container(String[] pats, int which) {
        for (String pat : pats) expr(pat, a -> new Expr() {
            @Override public List<Object> all(Ctx c) { List<Object> o = new ArrayList<>(); for (ItemStack s : GapListSyntaxPart3.stacks(a[0], c, new boolean[1])) o.addAll(contents(s, which)); return o; }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) {
                boolean[] conv = new boolean[1]; List<ItemStack> list = GapListSyntaxPart3.stacks(a[0], c, conv);
                for (ItemStack s : list) {
                    List<ItemStack> cur = m == Mode.SET || m == Mode.DELETE ? new ArrayList<>() : new ArrayList<>(contents(s, which));
                    if (m == Mode.REMOVE) { for (Object o : v) cur.removeIf(x -> ItemStack.isSameItemSameComponents(x, Mc.stackOf(o))); }
                    else if (m != Mode.DELETE) for (Object o : v) cur.add(Mc.stackOf(o));
                    setContents(s, which, cur);
                }
                GapListSyntaxPart3.store(a[0], c, conv, list);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static DataComponentType<Object> typeOf(Object o) {
        if (o instanceof DataComponentType<?> d) return (DataComponentType<Object>) d;
        Object t = Mc.val(BuiltInRegistries.DATA_COMPONENT_TYPE, Types.str(o).replace(' ', '_'));
        if (t == null) throw new SkriptException("Unknown item data component '" + Types.str(o) + "'");
        return (DataComponentType<Object>) t;
    }
    private static boolean has(Expr items, Expr types, Ctx c) {
        var list = GapListSyntaxPart3.stacks(items, c, new boolean[1]); var ts = types.all(c);
        if (list.isEmpty() || ts.isEmpty()) return false;
        for (ItemStack s : list) for (Object t : ts) if (!s.has(typeOf(t))) return false;
        return true;
    }

    public static void register() {
        Types.resolver("datacomponenttype|datacomponenttypes", t -> Mc.val(BuiltInRegistries.DATA_COMPONENT_TYPE, t.trim().replace(' ', '_')));
        comp("[enchantment] glint [override]", DataComponents.ENCHANTMENT_GLINT_OVERRIDE, v -> v, (o, n) -> Types.truthy(n), false);
        comp("item model", DataComponents.ITEM_MODEL, Identifier::toString, (o, n) -> id(n), false);
        comp("dyed color [component]", DataComponents.DYED_COLOR, d -> (double) d.rgb(), (o, n) -> new DyedItemColor(i(n)), false);
        comp("enchantable component", DataComponents.ENCHANTABLE, e -> (double) e.value(), (o, n) -> new Enchantable(Math.max(1, i(n))), false);
        comp("food nutrition", DataComponents.FOOD, f -> (double) f.nutrition(), (o, n) -> new FoodProperties(Math.max(0, i(n)), o == null ? 0f : o.saturation(), o != null && o.canAlwaysEat()), false);
        comp("food saturation", DataComponents.FOOD, f -> (double) f.saturation(), (o, n) -> new FoodProperties(o == null ? 0 : o.nutrition(), (float) Types.toNum(n), o != null && o.canAlwaysEat()), false);
        comp("glider component", DataComponents.GLIDER, u -> true, (o, n) -> Unit.INSTANCE, true);
        comp("intangible projectile component", DataComponents.INTANGIBLE_PROJECTILE, u -> true, (o, n) -> Unit.INSTANCE, true);
        comp("max stack size component", DataComponents.MAX_STACK_SIZE, v -> (double) v, (o, n) -> Math.max(1, Math.min(99, i(n))), false);
        comp("min[imum] attack charge [component]", DataComponents.MINIMUM_ATTACK_CHARGE, v -> (double) v, (o, n) -> (float) Math.max(0, Math.min(1, Types.toNum(n))), false);
        comp("repair cost component", DataComponents.REPAIR_COST, v -> (double) v, (o, n) -> Math.max(0, i(n)), false);
        comp("tool[ ]tip style [component]", DataComponents.TOOLTIP_STYLE, Identifier::toString, (o, n) -> id(n), false);

        container(new String[]{"container component [items] of " + ITEMS}, 0);
        container(new String[]{ITEMS + "'[s] bundle contents", "bundle contents of " + ITEMS}, 1);
        container(new String[]{ITEMS + "'[s] charged projectiles [component]", "charged projectiles [component] of " + ITEMS}, 2);

        cond(ITEMS + " has %datacomponenttypes% (item|data) component", (c, a) -> has(a[0], a[1], c));
        cond(ITEMS + " has (item|data) component %datacomponenttypes%", (c, a) -> has(a[0], a[1], c));
        cond(ITEMS + " doesn't have %datacomponenttypes% (item|data) component", (c, a) -> !has(a[0], a[1], c));
        cond(ITEMS + " doesn't have (item|data) component %datacomponenttypes%", (c, a) -> !has(a[0], a[1], c));
        effect("(clear|remove|unset) %datacomponenttypes% (item|data) component[s] of " + ITEMS, (c, a) -> {
            boolean[] conv = new boolean[1]; var list = GapListSyntaxPart3.stacks(a[1], c, conv);
            for (ItemStack s : list) for (Object t : a[0].all(c)) s.remove(typeOf(t));
            GapListSyntaxPart3.store(a[1], c, conv, list);
        });
        effect("reset %datacomponenttypes% (item|data) component[s] of " + ITEMS, (c, a) -> {
            boolean[] conv = new boolean[1]; var list = GapListSyntaxPart3.stacks(a[1], c, conv);
            for (ItemStack s : list) for (Object t : a[0].all(c)) { DataComponentType<Object> ty = typeOf(t); Object def = s.getItem().components().get(ty); if (def != null) s.set(ty, def); else s.remove(ty); }
            GapListSyntaxPart3.store(a[1], c, conv, list);
        });
    }
}

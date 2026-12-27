package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.enchantment.Enchantable;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.ArrayList;
import java.util.List;

import static dev.skfabric.engine.SkriptPropertyParity.add;

/** Item data component properties ("glint override of item", "food nutrition of item", ...). They answer both "X of item" and "item's X". */
public final class SkriptItemComponentParity {
    private SkriptItemComponentParity() {}

    private static boolean bool(Object v) { return v instanceof Boolean b ? b : "true".equalsIgnoreCase(Types.str(v)); }

    private static void flag(String names, DataComponentType<Unit> type) {
        add(names, o -> o instanceof ItemStack s ? (Object) s.has(type) : null, (o, v) -> { if (o instanceof ItemStack s) { if (bool(v)) s.set(type, Unit.INSTANCE); else s.remove(type); } });
    }
    private static void id(String names, DataComponentType<Identifier> type) {
        add(names, o -> o instanceof ItemStack s && s.get(type) != null ? s.get(type).toString() : null,
                (o, v) -> { if (o instanceof ItemStack s) { Identifier i = v == null ? null : Identifier.tryParse(Types.str(v).trim().toLowerCase(java.util.Locale.ROOT)); if (i == null) s.remove(type); else s.set(type, i); } });
    }

    public static void register() {
        add("enchantment glint override|glint override|enchantment glint|glint", o -> o instanceof ItemStack s ? s.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE) : null,
                (o, v) -> { if (o instanceof ItemStack s) { if (v == null) s.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE); else s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, bool(v)); } });
        add("dyed color component|dyed color|dyed colour component|dyed colour", o -> o instanceof ItemStack s && s.get(DataComponents.DYED_COLOR) != null ? (Object) (double) (s.get(DataComponents.DYED_COLOR).rgb() & 0xFFFFFF) : null,
                (o, v) -> { if (o instanceof ItemStack s) { if (v == null) s.remove(DataComponents.DYED_COLOR); else s.set(DataComponents.DYED_COLOR, new DyedItemColor((int) Types.toNum(v) & 0xFFFFFF)); } });
        add("enchantable component|enchantable", o -> o instanceof ItemStack s && s.get(DataComponents.ENCHANTABLE) != null ? (Object) (double) s.get(DataComponents.ENCHANTABLE).value() : null,
                (o, v) -> { if (o instanceof ItemStack s) { if (v == null) s.remove(DataComponents.ENCHANTABLE); else s.set(DataComponents.ENCHANTABLE, new Enchantable(Math.max(1, (int) Types.toNum(v)))); } });
        add("food nutrition", o -> o instanceof ItemStack s && s.get(DataComponents.FOOD) != null ? (Object) (double) s.get(DataComponents.FOOD).nutrition() : null,
                (o, v) -> { if (o instanceof ItemStack s && v != null) { FoodProperties f = s.get(DataComponents.FOOD); s.set(DataComponents.FOOD, new FoodProperties((int) Types.toNum(v), f == null ? 0f : f.saturation(), f != null && f.canAlwaysEat())); } });
        add("food saturation", o -> o instanceof ItemStack s && s.get(DataComponents.FOOD) != null ? (Object) (double) s.get(DataComponents.FOOD).saturation() : null,
                (o, v) -> { if (o instanceof ItemStack s && v != null) { FoodProperties f = s.get(DataComponents.FOOD); s.set(DataComponents.FOOD, new FoodProperties(f == null ? 0 : f.nutrition(), (float) Types.toNum(v), f != null && f.canAlwaysEat())); } });
        flag("glider component|glider", DataComponents.GLIDER);
        flag("intangible projectile component|intangible projectile", DataComponents.INTANGIBLE_PROJECTILE);
        id("item model", DataComponents.ITEM_MODEL);
        id("tooltip style component|tooltip style|tool tip style component|tool tip style", DataComponents.TOOLTIP_STYLE);
        add("max stack size component", o -> o instanceof ItemStack s && s.get(DataComponents.MAX_STACK_SIZE) != null ? (Object) (double) s.get(DataComponents.MAX_STACK_SIZE) : null,
                (o, v) -> { if (o instanceof ItemStack s) { if (v == null) s.remove(DataComponents.MAX_STACK_SIZE); else s.set(DataComponents.MAX_STACK_SIZE, Math.max(1, Math.min(99, (int) Types.toNum(v)))); } });
        add("minimum attack charge component|minimum attack charge|min attack charge component|min attack charge", o -> o instanceof ItemStack s && s.get(DataComponents.MINIMUM_ATTACK_CHARGE) != null ? (Object) (double) s.get(DataComponents.MINIMUM_ATTACK_CHARGE) : null,
                (o, v) -> { if (o instanceof ItemStack s) { if (v == null) s.remove(DataComponents.MINIMUM_ATTACK_CHARGE); else s.set(DataComponents.MINIMUM_ATTACK_CHARGE, (float) Math.max(0, Math.min(1, Types.toNum(v)))); } });
        add("repair cost component", o -> o instanceof ItemStack s && s.get(DataComponents.REPAIR_COST) != null ? (Object) (double) s.get(DataComponents.REPAIR_COST) : null,
                (o, v) -> { if (o instanceof ItemStack s) { if (v == null) s.remove(DataComponents.REPAIR_COST); else s.set(DataComponents.REPAIR_COST, Math.max(0, (int) Types.toNum(v))); } });
        add("stored enchantments|stored enchants|stored enchantment", o -> { if (!(o instanceof ItemStack s)) return null; ItemEnchantments e = s.get(DataComponents.STORED_ENCHANTMENTS);
            List<Object> out = new ArrayList<>(); if (e != null) for (var en : e.entrySet()) out.add(en.getKey().getRegisteredName() + " " + en.getIntValue()); return out; }, null);
    }
}

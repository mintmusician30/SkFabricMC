package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.DeathProtection;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.UseCooldown;
import net.minecraft.world.item.component.UseEffects;
import net.minecraft.world.item.component.Weapon;
import net.minecraft.world.item.equipment.Equippable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * "apply &lt;component&gt; to &lt;items&gt;:" sections. Entry names follow the Minecraft component fields:
 * food (nutrition, saturation, can always eat), consumable (consume seconds, animation, has consume particles),
 * use cooldown (seconds, cooldown group), custom model data (floats, flags, strings, colors), tooltip display (hide tooltip, hidden components),
 * weapon (item damage per attack, disable blocking for seconds), use effects (can sprint, interact vibrations, speed multiplier),
 * equippable (slot, dispensable, swappable, damage on hurt, equip on interact, can be sheared), death protection (no entries).
 */
public final class SkriptItemSectionParity {
    private SkriptItemSectionParity() {}

    private static final String T = " to %itemstacks/itemtypes/slots%";

    private static void each(Expr items, Ctx c, Consumer<ItemStack> f) {
        for (Object o : items.all(c)) { ItemStack s = Mc.stackOf(o); if (s != null && !s.isEmpty()) f.accept(s); }
    }
    private static <E extends Enum<E>> E enumOf(Class<E> k, String s, E dflt) {
        String n = s.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        for (E e : k.getEnumConstants()) if (e.name().equals(n)) return e;
        return dflt;
    }

    public static void register() {
        EntrySections.register("apply food component" + T, (c, a, e) -> {
            FoodProperties f = new FoodProperties((int) e.num("nutrition", c, 0), (float) e.num("saturation", c, 0), e.bool("can always eat", c, false));
            each(a[0], c, s -> s.set(DataComponents.FOOD, f)); });
        EntrySections.register("apply consumable [component]" + T, (c, a, e) -> {
            Consumable k = new Consumable((float) e.num("consume seconds", c, 1.6), enumOf(ItemUseAnimation.class, e.str("animation", c, "eat"), ItemUseAnimation.EAT), SoundEvents.GENERIC_EAT, e.bool("has consume particles", c, true), List.of());
            each(a[0], c, s -> s.set(DataComponents.CONSUMABLE, k)); });
        EntrySections.register("apply use cooldown [component]" + T, (c, a, e) -> {
            String g = e.str("cooldown group", c, ""); Identifier gid = g.isEmpty() ? null : Identifier.tryParse(g.contains(":") ? g : "minecraft:" + g);
            UseCooldown k = new UseCooldown((float) Math.max(0.0001, e.num("seconds", c, 1)), Optional.ofNullable(gid));
            each(a[0], c, s -> s.set(DataComponents.USE_COOLDOWN, k)); });
        EntrySections.register("apply death protection [component]" + T, (c, a, e) -> {
            DeathProtection k = new DeathProtection(List.of());
            each(a[0], c, s -> s.set(DataComponents.DEATH_PROTECTION, k)); });
        EntrySections.register("apply custom model data [component]" + T, (c, a, e) -> {
            List<Float> floats = new ArrayList<>(); for (Object o : e.all("floats", c)) floats.add((float) Types.toNum(o));
            List<Boolean> flags = new ArrayList<>(); for (Object o : e.all("flags", c)) flags.add(o instanceof Boolean b ? b : "true".equalsIgnoreCase(Types.str(o)));
            List<String> strings = new ArrayList<>(); for (Object o : e.all("strings", c)) strings.add(Types.str(o));
            List<Integer> colors = new ArrayList<>(); for (Object o : e.all("colors", c)) colors.add((int) Types.toNum(o));
            CustomModelData k = new CustomModelData(floats, flags, strings, colors);
            each(a[0], c, s -> s.set(DataComponents.CUSTOM_MODEL_DATA, k)); });
        EntrySections.register("apply tooltip display [component]" + T, (c, a, e) -> {
            LinkedHashSet<DataComponentType<?>> hidden = new LinkedHashSet<>();
            for (Object o : e.all("hidden components", c)) { String n = Types.str(o).trim().toLowerCase(Locale.ROOT); Identifier id = Identifier.tryParse(n.contains(":") ? n : "minecraft:" + n.replace(' ', '_'));
                DataComponentType<?> t = id == null ? null : BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(id); if (t != null) hidden.add(t); }
            TooltipDisplay k = new TooltipDisplay(e.bool("hide tooltip", c, false), hidden);
            each(a[0], c, s -> s.set(DataComponents.TOOLTIP_DISPLAY, k)); });
        EntrySections.register("apply weapon component" + T, (c, a, e) -> {
            Weapon k = new Weapon((int) e.num("item damage per attack", c, 1), (float) e.num("disable blocking for seconds", c, 0));
            each(a[0], c, s -> s.set(DataComponents.WEAPON, k)); });
        EntrySections.register("apply use effects component" + T, (c, a, e) -> {
            UseEffects k = new UseEffects(e.bool("can sprint", c, false), e.bool("interact vibrations", c, true), (float) e.num("speed multiplier", c, 0.2));
            each(a[0], c, s -> s.set(DataComponents.USE_EFFECTS, k)); });
        EntrySections.register("apply equippable [component]" + T, (c, a, e) -> {
            EquipmentSlot slot = enumOf(EquipmentSlot.class, e.str("slot", c, "head"), EquipmentSlot.HEAD);
            Equippable k = Equippable.builder(slot).setDispensable(e.bool("dispensable", c, true)).setSwappable(e.bool("swappable", c, true)).setDamageOnHurt(e.bool("damage on hurt", c, true))
                    .setEquipOnInteract(e.bool("equip on interact", c, false)).setCanBeSheared(e.bool("can be sheared", c, false)).build();
            each(a[0], c, s -> s.set(DataComponents.EQUIPPABLE, k)); });
    }
}

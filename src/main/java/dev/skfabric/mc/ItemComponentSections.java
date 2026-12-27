package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.engine.EntrySections.Entries;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.AdventureModePredicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.*;

import java.util.*;

/**
 * `apply <component> component to <items>:` sections (SkBee-style entries), built on {@link EntrySections}. The same head
 * works as a one-line effect that applies vanilla defaults. Compiled against 26.3; the item components cannot be bound in a
 * bare bootstrap, so none of this has been run.
 */
public final class ItemComponentSections {
    private ItemComponentSections() {}

    private interface Apply { void to(ItemStack s, Ctx c, Entries e); }

    private static void forStacks(Expr targets, Ctx c, Entries e, Apply f) {
        if (targets == null) return;
        for (Object o : targets.all(c)) f.to(Mc.liveStack(o, "Applying an item component"), c, e);
    }
    private static <T> Holder<T> holder(ResourceKey<? extends net.minecraft.core.Registry<T>> reg, Object id) {
        if (id == null) return null;
        Identifier key = Mc.id(Types.str(id));
        if (Mc.server == null || key == null) throw new SkriptException("The server is not running; can't look up " + id);
        return Mc.server.registryAccess().lookupOrThrow(reg).get(ResourceKey.create(reg, key))
                .orElseThrow(() -> new SkriptException("Unknown " + reg.identifier() + " entry '" + id + "'"));
    }
    private static int rgb(Object o) {
        if (o instanceof Number n) return n.intValue();
        String s = Types.str(o).trim(); if (s.startsWith("#")) s = s.substring(1);
        try { return Integer.parseInt(s, 16) & 0xFFFFFF; } catch (NumberFormatException ex) { throw new SkriptException("Not a colour: " + Types.str(o)); }
    }
    private static it.unimi.dsi.fastutil.ints.IntList colours(List<Object> l) { var out = new it.unimi.dsi.fastutil.ints.IntArrayList(); for (Object o : l) out.add(rgb(o)); return out; }


    private static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation operation(String raw) {
        String t = raw.toLowerCase(Locale.ROOT).trim().replace(' ', '_');
        return switch (t) {
            case "add_value", "add_number", "add" -> net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE;
            case "add_multiplied_base", "add_scalar" -> net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
            case "add_multiplied_total", "multiply_scalar_1", "multiply_scalar", "multiply" -> net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
            default -> throw new SkriptException("Unknown attribute operation '" + raw + "' (use add value, add multiplied base or add multiplied total)");
        };
    }
    private static void attributeModifier(Expr targets, Ctx c, Entries en, boolean transientMod) {
        Object attr = en.one("attribute", c);
        if (attr == null) throw new SkriptException("apply attribute modifier needs an 'attribute' entry");
        Identifier aid = Mc.id(Types.str(attr));
        Holder<net.minecraft.world.entity.ai.attributes.Attribute> holder = aid == null ? null : BuiltInRegistries.ATTRIBUTE.get(aid).map(r -> (Holder<net.minecraft.world.entity.ai.attributes.Attribute>) r).orElse(null);
        if (holder == null) throw new SkriptException("Unknown attribute '" + Types.str(attr) + "'");
        var mod = new net.minecraft.world.entity.ai.attributes.AttributeModifier(Mc.id(en.str("id", c, "skfabric:modifier")), en.num("amount", c, 0), operation(en.str("operation", c, "add value")));
        String slotName = en.str("slot", c, "any").toUpperCase(Locale.ROOT).replace(' ', '_');
        net.minecraft.world.entity.EquipmentSlotGroup slot; try { slot = net.minecraft.world.entity.EquipmentSlotGroup.valueOf(slotName); } catch (IllegalArgumentException x) { throw new SkriptException("Unknown equipment slot group '" + slotName.toLowerCase(Locale.ROOT) + "'"); }
        for (Object o : targets.all(c)) {
            if (o instanceof net.minecraft.world.entity.LivingEntity l) {
                var inst = l.getAttribute(holder); if (inst == null) throw new SkriptException("That entity has no " + Types.str(attr) + " attribute");
                inst.removeModifier(mod.id());
                if (transientMod) inst.addTransientModifier(mod); else inst.addPermanentModifier(mod);
            } else {
                ItemStack s = o instanceof ItemStack i ? i : null;
                if (s == null) s = Mc.liveStack(o, "Applying this section");
                if (s == null || s.isEmpty()) throw new SkriptException("Can't apply an attribute modifier to " + Types.str(o));
                s.set(DataComponents.ATTRIBUTE_MODIFIERS, s.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).withModifierAdded(holder, mod, slot));
            }
        }
    }
    private static void adventurePredicate(Expr targets, Ctx c, Entries en, boolean place) {
        List<net.minecraft.world.level.block.Block> blocks = new ArrayList<>();
        for (Object b : en.all("blocks", c)) { Identifier id = Mc.id(Types.str(b)); var blk = id == null ? null : BuiltInRegistries.BLOCK.getValue(id); if (blk == null) throw new SkriptException("Unknown block '" + Types.str(b) + "'"); blocks.add(blk); }
        if (blocks.isEmpty()) throw new SkriptException("The predicate needs a 'blocks' entry");
        var pred = new AdventureModePredicate(List.of(net.minecraft.advancements.predicates.BlockPredicate.Builder.block().of(BuiltInRegistries.BLOCK, blocks.toArray(new net.minecraft.world.level.block.Block[0])).build()));
        forStacks(targets, c, en, (s, cc, e2) -> s.set(place ? DataComponents.CAN_PLACE_ON : DataComponents.CAN_BREAK, pred));
    }

    private static Expr expr(Entries e, String... keys) { for (String k : keys) { Expr x = e.expr(k); if (x != null) return x; } return null; }
    private static boolean has(Entries e, String... keys) { for (String k : keys) if (e.has(k)) return true; return false; }
    private static Object one(Entries e, Ctx c, String... keys) { for (String k : keys) { Object v = e.one(k, c); if (v != null) return v; } return null; }
    private static double num(Entries e, Ctx c, double dflt, String... keys) { for (String k : keys) { Expr x = e.expr(k); if (x != null) return Types.toNum(x.one(c)); } return dflt; }
    private static String str(Entries e, Ctx c, String dflt, String... keys) { for (String k : keys) { Expr x = e.expr(k); if (x != null) return Types.str(x.one(c)); } return dflt; }
    private static boolean bool(Entries e, Ctx c, boolean dflt, String... keys) { for (String k : keys) if (e.has(k)) return e.bool(k, c, dflt); return dflt; }
    private static long ticks(Entries e, Ctx c, long dflt, String... keys) {
        for (String k : keys) { Expr x = e.expr(k); if (x == null) continue; Object v = x.one(c);
            if (v instanceof Types.Timespan ts) return ts.ticks();
            return (long) Types.toNum(v);
        }
        return dflt;
    }
    private static String normHead(String h) { return h.toLowerCase(Locale.ROOT).replace('_', ' ').trim(); }
    private static Entries sub(Entries e, String... names) {
        for (EntrySections.Sub s : e.subs()) for (String n : names) if (normHead(s.head()).equals(normHead(n))) return s.entries();
        return null;
    }
    private static Optional<Holder<SoundEvent>> sound(Entries e, Ctx c, String... keys) {
        Object v = one(e, c, keys); if (v == null) return Optional.empty();
        return Optional.ofNullable(holder(Registries.SOUND_EVENT, v));
    }
    private static Optional<HolderSet<DamageType>> damageTypes(Entries e, Ctx c, String... keys) {
        Expr ex = expr(e, keys); if (ex == null) return Optional.empty();
        if (Mc.server == null) throw new SkriptException("The server is not running; can't look up damage types");
        var lookup = Mc.server.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE);
        List<Holder<DamageType>> direct = new ArrayList<>();
        for (Object raw : ex.all(c)) {
            String val = Types.str(raw).trim();
            for (String part : val.split(",")) {
                String s2 = part.trim(); if (s2.isEmpty()) continue;
                boolean tag = s2.startsWith("#");
                if (tag) s2 = s2.substring(1);
                Identifier id = Mc.id(s2);
                if (id == null) throw new SkriptException("Invalid damage type '" + part.trim() + "'");
                var tagOpt = lookup.get(net.minecraft.tags.TagKey.create(Registries.DAMAGE_TYPE, id));
                if (tag && tagOpt.isPresent()) return Optional.of(tagOpt.get());
                var holder = lookup.get(ResourceKey.create(Registries.DAMAGE_TYPE, id));
                if (holder.isPresent()) { direct.add(holder.get()); continue; }
                if (tagOpt.isPresent()) return Optional.of(tagOpt.get());
                throw new SkriptException("Unknown damage type or tag '" + part.trim() + "'");
            }
        }
        return direct.isEmpty() ? Optional.empty() : Optional.of(HolderSet.direct(direct));
    }
    private static net.minecraft.world.item.component.KineticWeapon.Condition kineticCondition(Entries e, Ctx c) {
        int max = (int) ticks(e, c, 1, "max duration ticks", "max_duration_ticks");
        float minSpeed = (float) num(e, c, 0, "min speed", "min_speed");
        float minRel = (float) num(e, c, 0, "min relative speed", "min_relative_speed");
        return new net.minecraft.world.item.component.KineticWeapon.Condition(max, minSpeed, minRel);
    }
    private static Optional<net.minecraft.world.item.component.KineticWeapon.Condition> kineticSub(Entries en, Ctx c, String name) {
        Entries holder = sub(en, name, name.replace(' ', '_'));
        if (holder == null) return Optional.empty();
        Entries cond = sub(holder, "apply kinetic weapon condition");
        return Optional.of(kineticCondition(cond == null ? holder : cond, c));
    }
    private static BlocksAttacks.DamageReduction damageReduction(Entries e, Ctx c) {
        float angle = (float) num(e, c, 90, "horizontal blocking angle", "horizontal_blocking_angle");
        float base = (float) num(e, c, 0, "base");
        float factor = (float) num(e, c, 1, "factor");
        return new BlocksAttacks.DamageReduction(angle, damageTypes(e, c, "type"), base, factor);
    }
    private static List<BlocksAttacks.DamageReduction> damageReductions(Entries en, Ctx c) {
        Entries subs = sub(en, "damage reductions", "damage_reductions");
        List<BlocksAttacks.DamageReduction> out = new ArrayList<>();
        if (subs != null) for (EntrySections.Sub s : subs.subs())
            if (normHead(s.head()).equals("apply damage reduction")) out.add(damageReduction(s.entries(), c));
        if (out.isEmpty()) out.add(new BlocksAttacks.DamageReduction(90f, Optional.empty(), 0f, 1f));
        return out;
    }
    private static float blockDelaySeconds(Entries e, Ctx c) {
        Object v = one(e, c, "block delay seconds", "block_delay_seconds");
        if (v == null) return 0f;
        if (v instanceof Types.Timespan ts) return ts.ticks() / 20f;
        return (float) Types.toNum(v);
    }
    private static Optional<HolderSet<DamageType>> bypassedBy(Entries e, Ctx c) {
        Object v = one(e, c, "bypassed by", "bypassed_by"); if (v == null) return Optional.empty();
        if (Mc.server == null) throw new SkriptException("The server is not running; can't look up damage type tags");
        String s = Types.str(v).trim(); if (s.startsWith("#")) s = s.substring(1);
        Identifier id = Mc.id(s); if (id == null) throw new SkriptException("Invalid bypassed_by tag '" + Types.str(v) + "'");
        var lookup = Mc.server.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE);
        var tag = lookup.get(net.minecraft.tags.TagKey.create(Registries.DAMAGE_TYPE, id));
        if (tag.isEmpty()) throw new SkriptException("Unknown damage type tag '" + Types.str(v) + "'");
        return Optional.of(tag.get());
    }

    public static void register() {
        EntrySections.register("apply attribute modifier to %itemtypes/livingentities%", (c, a, e) -> attributeModifier(a[0], c, e, false));
        EntrySections.register("apply transient attribute modifier to %itemtypes/livingentities%", (c, a, e) -> attributeModifier(a[0], c, e, true));
        EntrySections.register("apply can place on [adventure] predicate to %itemstacks/itemtypes/slots%", (c, a, e) -> adventurePredicate(a[0], c, e, true));
        EntrySections.register("apply can break [adventure] predicate to %itemstacks/itemtypes/slots%", (c, a, e) -> adventurePredicate(a[0], c, e, false));
        EntrySections.registerDetailed("apply (place:can place on|can break) [adventure] predicate to %itemstacks/itemtypes/slots%", (c, a, e, src) ->
                adventurePredicate(a[0], c, e, !src.toLowerCase(Locale.ROOT).contains("can break")));
        EntrySections.register("apply kinetic weapon condition", (c, a, e) -> { throw new SkriptException("'apply kinetic weapon condition' can only be used inside 'apply kinetic weapon component'"); });
        EntrySections.register("apply damage reduction", (c, a, e) -> { throw new SkriptException("'apply damage reduction' can only be used inside 'apply blocks attacks'"); });
        EntrySections.register("apply tool component to %itemstacks/itemtypes/slots%", (c, a, e) -> forStacks(a[0], c, e, (s, cc, en) -> {
            List<Tool.Rule> rules = new ArrayList<>();
            for (var sub : en.subs()) {
                if (!sub.head().toLowerCase(Locale.ROOT).startsWith("apply tool rule")) continue;
                var blocks = new ArrayList<Holder<net.minecraft.world.level.block.Block>>();
                for (Object b : sub.entries().all("blocks", cc)) { Identifier id = Mc.id(Types.str(b)); var blk = id == null ? null : BuiltInRegistries.BLOCK.getValue(id); if (blk != null) blocks.add(BuiltInRegistries.BLOCK.wrapAsHolder(blk)); }
                Object speed = sub.entries().one("speed", cc);
                rules.add(new Tool.Rule(HolderSet.direct(blocks), speed == null ? Optional.empty() : Optional.of((float) Types.toNum(speed)),
                        sub.entries().has("correct for drops") ? Optional.of(sub.entries().bool("correct for drops", cc, true)) : Optional.empty()));
            }
            s.set(DataComponents.TOOL, new Tool(rules, (float) en.num("default mining speed", cc, 1.0), (int) en.num("damage per block", cc, 1), en.bool("can destroy blocks in creative", cc, true)));
        }));
        EntrySections.register("apply tool rule", (c, a, e) -> { throw new SkriptException("'apply tool rule' can only be used inside 'apply tool component'"); });

        EntrySections.register("apply instrument [component] to %itemstacks/itemtypes/slots%", (c, a, e) -> forStacks(a[0], c, e, (s, cc, en) ->
                s.set(DataComponents.INSTRUMENT, new InstrumentComponent(holder(Registries.INSTRUMENT, en.one("instrument", cc))))));
        EntrySections.register("apply jukebox playable [component] to %itemstacks/itemtypes/slots%", (c, a, e) -> forStacks(a[0], c, e, (s, cc, en) ->
                s.set(DataComponents.JUKEBOX_PLAYABLE, new net.minecraft.world.item.JukeboxPlayable(holder(Registries.JUKEBOX_SONG, en.one("song", cc))))));
        EntrySections.register("apply potion contents [component] to %itemstacks/itemtypes/slots%", (c, a, e) -> forStacks(a[0], c, e, (s, cc, en) -> {
            Object pot = en.one("potion", cc), col = en.one("color", cc), name = en.one("custom name", cc);
            Optional<Holder<net.minecraft.world.item.alchemy.Potion>> ph = Optional.empty();
            if (pot != null) { Identifier id = Mc.id(Types.str(pot)); var p = id == null ? null : BuiltInRegistries.POTION.getValue(id); if (p == null) throw new SkriptException("Unknown potion '" + Types.str(pot) + "'"); ph = Optional.of(BuiltInRegistries.POTION.wrapAsHolder(p)); }
            s.set(DataComponents.POTION_CONTENTS, new net.minecraft.world.item.alchemy.PotionContents(ph, col == null ? Optional.empty() : Optional.of(rgb(col)), List.of(), name == null ? Optional.empty() : Optional.of(Types.str(name))));
        }));
        EntrySections.register("apply profile [component] to %itemstacks/itemtypes/slots/blocks/entities%", (c, a, e) -> {
            if (a[0] == null) return;
            for (Object o : a[0].all(c)) {
                ItemStack s = o instanceof ItemStack i ? i : null;
                if (s == null) s = Mc.liveStack(o, "Applying this section");
                if (s == null || s.isEmpty()) throw new SkriptException("apply profile only supports items here, got " + Types.str(o));
                Object uuid = e.one("uuid", c), name = e.one("name", c);
                if (uuid != null) s.set(DataComponents.PROFILE, ResolvableProfile.createUnresolved(uuid instanceof UUID u ? u : UUID.fromString(Types.str(uuid))));
                else if (name != null) s.set(DataComponents.PROFILE, ResolvableProfile.createUnresolved(Types.str(name)));
                else throw new SkriptException("apply profile needs a 'name' or 'uuid' entry");
            }
        });
        EntrySections.register("apply attack range component to %itemstacks/itemtypes/slots%", (c, a, e) -> forStacks(a[0], c, e, (s, cc, en) ->
                s.set(DataComponents.ATTACK_RANGE, new AttackRange((float) en.num("min reach", cc, 0), (float) en.num("max reach", cc, 3), (float) en.num("min creative reach", cc, 0), (float) en.num("max creative reach", cc, 5), (float) en.num("hitbox margin", cc, 0.3), (float) en.num("mob factor", cc, 1)))));
        EntrySections.register("apply piercing weapon component to %itemstacks/itemtypes/slots%", (c, a, e) -> forStacks(a[0], c, e, (s, cc, en) ->
                s.set(DataComponents.PIERCING_WEAPON, new PiercingWeapon(en.bool("deals knockback", cc, true), en.bool("dismounts", cc, false), Optional.empty(), Optional.empty()))));
        EntrySections.register("apply kinetic weapon [component] to %itemstacks/itemtypes/slots%", (c, a, e) -> forStacks(a[0], c, e, (s, cc, en) ->
                s.set(DataComponents.KINETIC_WEAPON, new KineticWeapon(
                        (int) num(en, cc, 10, "contact cooldown ticks", "contact_cooldown_ticks"),
                        (int) ticks(en, cc, 0, "delay ticks", "delay_ticks"),
                        kineticSub(en, cc, "dismount conditions"),
                        kineticSub(en, cc, "knockback conditions"),
                        kineticSub(en, cc, "damage conditions"),
                        (float) num(en, cc, 0, "forward movement", "forward_movement"),
                        (float) num(en, cc, 1, "damage multiplier", "damage_multiplier"),
                        sound(en, cc, "sound"), sound(en, cc, "hit sound", "hit_sound")))));
        EntrySections.register("apply blocks attacks [component] to %itemstacks/itemtypes/slots%", (c, a, e) -> forStacks(a[0], c, e, (s, cc, en) ->
                s.set(DataComponents.BLOCKS_ATTACKS, new BlocksAttacks(
                        blockDelaySeconds(en, cc),
                        (float) num(en, cc, 1, "disable cooldown scale", "disable_cooldown_scale"),
                        damageReductions(en, cc),
                        new BlocksAttacks.ItemDamageFunction(
                                (float) num(en, cc, 0, "item damage threshold", "item_damage_threshold"),
                                (float) num(en, cc, 0, "item damage base", "item_damage_base"),
                                (float) num(en, cc, 1.5, "item damage factor", "item_damage_factor")),
                        bypassedBy(en, cc),
                        sound(en, cc, "block sound", "block_sound"),
                        sound(en, cc, "disabled sound", "disabled_sound")))));
        EntrySections.register("apply (swing|interact|:attack) animation component to %itemstacks/itemtypes/slots%", (c, a, e) -> forStacks(a[0], c, e, (s, cc, en) -> {
            boolean interact = en.bool("interact", cc, false);
            String t = en.str("type", cc, "whack").toUpperCase(Locale.ROOT);
            SwingAnimationType type; try { type = SwingAnimationType.valueOf(t); } catch (IllegalArgumentException ex) { throw new SkriptException("Unknown swing animation type '" + t.toLowerCase(Locale.ROOT) + "'"); }
            s.set(interact ? DataComponents.INTERACT_ANIMATION : DataComponents.ATTACK_ANIMATION, new SwingAnimation(type, (int) en.num("duration", cc, 6)));
        }));
        EntrySections.register("apply fireworks [component] to %itemstacks/itemtypes/slots%", (c, a, e) -> forStacks(a[0], c, e, (s, cc, en) -> {
            List<FireworkExplosion> ex = new ArrayList<>();
            for (Object o : en.all("explosions", cc)) if (o instanceof FireworkExplosion x) ex.add(x);
            s.set(DataComponents.FIREWORKS, new Fireworks((int) en.num("flight duration", cc, 1), ex));
        }));
        EntrySections.register("apply firework explosion [component] [to %-itemstacks/itemtypes/slots%]", (c, a, e) -> forStacks(a[0], c, e, (s, cc, en) -> {
            String shape = en.str("shape", cc, "small ball").toUpperCase(Locale.ROOT).replace(' ', '_');
            FireworkExplosion.Shape sh; try { sh = FireworkExplosion.Shape.valueOf(shape); } catch (IllegalArgumentException x) { throw new SkriptException("Unknown firework shape '" + shape.toLowerCase(Locale.ROOT).replace('_', ' ') + "'"); }
            s.set(DataComponents.FIREWORK_EXPLOSION, new FireworkExplosion(sh, colours(en.all("colors", cc)), colours(en.all("fade colors", cc)), en.bool("trail", cc, false), en.bool("twinkle", cc, false)));
        }));
    }
}

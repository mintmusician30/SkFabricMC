package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.border.WorldBorder;

import java.util.*;
import java.util.function.Predicate;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.condDetailed;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.effectDetailed;
import static dev.skfabric.engine.Syntax.expr;
import static dev.skfabric.engine.Syntax.exprDetailed;

/**
 * Real implementations for Skript/SkBee rows that previously only "parsed" through a catch-all pattern
 * (e.g. `%number% of %itemstacks%`, `%blocks% is %itemtype%`) and therefore did nothing useful:
 * item components, display/interaction entity data, entity abilities, signs, world borders, offline-player skulls.
 * Compiled against the 26.3 server jar; not run in game.
 */
public final class EntityItemWorldGapSyntax {
    private EntityItemWorldGapSyntax() {}

    // ------------------------------------------------------------------ helpers
    private static Object sfield(Class<?> owner, String name) {
        try { var f = owner.getDeclaredField(name); f.setAccessible(true); return f.get(null); }
        catch (ReflectiveOperationException e) { throw new SkriptException("Minecraft field " + owner.getSimpleName() + "." + name + " is not available in this version"); }
    }
    @SuppressWarnings("unchecked")
    private static <T> T dget(Entity e, Class<?> owner, String f) { return e.getEntityData().get((EntityDataAccessor<T>) sfield(owner, f)); }
    @SuppressWarnings("unchecked")
    private static <T> void dset(Entity e, Class<?> owner, String f, T v) { e.getEntityData().set((EntityDataAccessor<T>) sfield(owner, f), v); }

    private static ItemStack stack(Object o) {
        if (o instanceof ItemStack i) return i;
        try { return Mc.stackOf(o); } catch (RuntimeException e) { return null; }
    }
    /** The real item to edit in place (a copy would silently lose the change); fails with a clear message for item types and blocks. */
    private static ItemStack live(Object o) { return Mc.liveStack(o, "Changing an item component"); }
    private static String idOf(Identifier id) { return id == null ? null : id.toString(); }
    private static String enumName(Enum<?> e) { return e.name().toLowerCase(Locale.ROOT); }
    private static <E extends Enum<E>> E enumOf(Class<E> k, Object v) {
        String s = Types.str(v).trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        for (E e : k.getEnumConstants()) if (e.name().equals(s)) return e;
        throw new SkriptException("Unknown " + k.getSimpleName().toLowerCase(Locale.ROOT) + " '" + Types.str(v) + "'");
    }
    private static float flt(Object v) { return (float) Types.toNum(v); }
    private static int ticks(Object v) { return v instanceof Types.Timespan t ? (int) t.ticks() : (int) Types.toNum(v); }

    private static boolean all(Expr e, Ctx c, Predicate<Object> p) {
        List<Object> l = e.all(c);
        if (l.isEmpty()) return false;
        for (Object o : l) if (!p.test(o)) return false;
        return true;
    }
    private static boolean none(Expr e, Ctx c, Predicate<Object> p) {
        List<Object> l = e.all(c);
        if (l.isEmpty()) return false;
        for (Object o : l) if (p.test(o)) return false;
        return true;
    }
    /** Positive and negated condition wordings sharing one test. */
    private static void pair(String pos, String neg, Predicate<Object> t) {
        cond(pos, (c, a) -> all(a[0], c, t));
        cond(neg, (c, a) -> none(a[0], c, t));
    }

    // ------------------------------------------------------------------ registration
    public static void register() {
        itemComponents();
        displays();
        entities();
        signsAndBlocks();
        worldBorders();
        players();
        moreItemsAndBlocks();
        rayTraces();
        events();
    }

    private static void itemComponents() {
        Props.defPriority("item model", o -> { var s = stack(o); return s == null ? null : idOf(s.get(DataComponents.ITEM_MODEL)); },
                (o, v) -> { var s = live(o); if (v == null) s.remove(DataComponents.ITEM_MODEL); else s.set(DataComponents.ITEM_MODEL, Mc.id(Types.str(v))); });
        Props.defPriority("bundle contents", o -> { var s = stack(o); var b = s == null ? null : s.get(DataComponents.BUNDLE_CONTENTS); return b == null ? null : new ArrayList<Object>(b.itemCopies().toList()); }, null);
        Props.defPriority("book author|book writer|book publisher|author|writer|publisher", o -> { var s = stack(o); var b = s == null ? null : s.get(DataComponents.WRITTEN_BOOK_CONTENT); return b == null ? null : b.author(); }, null);
        Props.defPriority("book title|book name", o -> { var s = stack(o); var b = s == null ? null : s.get(DataComponents.WRITTEN_BOOK_CONTENT); return b == null ? null : b.title().raw(); }, null);
        Props.defPriority("item rarity|rarity", o -> { var s = stack(o); return s == null ? null : enumName(s.getRarity()); },
                (o, v) -> live(o).set(DataComponents.RARITY, enumOf(Rarity.class, v)));
        Props.defPriority("tooltip style|tool tip style|tooltip style component|tool tip style component", o -> { var s = stack(o); return s == null ? null : idOf(s.get(DataComponents.TOOLTIP_STYLE)); },
                (o, v) -> { var s = live(o); if (v == null) s.remove(DataComponents.TOOLTIP_STYLE); else s.set(DataComponents.TOOLTIP_STYLE, Mc.id(Types.str(v))); });
        Props.defPriority("use remainder|use remainder component", o -> { var s = stack(o); var r = s == null ? null : s.get(DataComponents.USE_REMAINDER); return r == null ? null : r.convertInto().create(); }, null);
        Props.defPriority("charged projectiles|charged projectiles component", o -> { var s = stack(o); var r = s == null ? null : s.get(DataComponents.CHARGED_PROJECTILES); return r == null ? null : new ArrayList<Object>(r.itemCopies().toList()); }, null);
        Props.defPriority("repair cost|anvil repair cost|item repair cost", o -> { var s = stack(o); return s == null ? null : (Object) (double) s.getOrDefault(DataComponents.REPAIR_COST, 0); },
                (o, v) -> live(o).set(DataComponents.REPAIR_COST, Math.max(0, (int) Types.toNum(v))));
        Props.defPriority("container component items|container component|container items", o -> { var s = stack(o); var r = s == null ? null : s.get(DataComponents.CONTAINER); return r == null ? null : new ArrayList<Object>(r.nonEmptyItemCopyStream().toList()); },
                (o, v) -> { List<ItemStack> l = new ArrayList<>(); if (v instanceof Collection<?> col) for (Object x : col) l.add(stack(x)); else if (v != null) l.add(stack(v)); live(o).set(DataComponents.CONTAINER, ItemContainerContents.fromItems(l)); });
        Props.defPriority("skull texture|head texture", o -> {
            var s = stack(o); var p = s == null ? null : s.get(DataComponents.PROFILE); if (p == null) return null;
            for (var prop : p.partialProfile().properties().get("textures")) return prop.value();
            return null; }, null);
        // glint override / fire resistance / custom model data as conditions
        pair("%itemtypes% (has|have) enchantment glint overrid(den|e)", "%itemtypes% (doesn't|does not|do not|don't) have enchantment glint overrid(den|e)", o -> { var s = stack(o); return s != null && s.has(DataComponents.ENCHANTMENT_GLINT_OVERRIDE); });
        pair("%itemtypes% (has|have) [custom] model data", "%itemtypes% (doesn't|does not|do not|don't) have [custom] model data", o -> { var s = stack(o); return s != null && s.has(DataComponents.CUSTOM_MODEL_DATA); });
        cond("%itemtypes% (has|have) [custom] model data [1:floats|2:flags|3:strings|4:colo[u]rs]", (c, a) -> all(a[0], c, o -> { var s = stack(o); var m = s == null ? null : s.get(DataComponents.CUSTOM_MODEL_DATA); return m != null; }));
        cond("%itemtypes% (doesn't|does not|do not|don't) have [custom] model data [1:floats|2:flags|3:strings|4:colo[u]rs]", (c, a) -> none(a[0], c, o -> { var s = stack(o); return s != null && s.has(DataComponents.CUSTOM_MODEL_DATA); }));
        cond("%itemtypes% (is|are) (fire resistant|resistant to fire)", (c, a) -> all(a[0], c, o -> { var s = stack(o); return s != null && Mc.isFireResistant(s); }));
        // block-state data component of items
        expr("[the] item [block[ ]](data|state) of %itemtypes%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) { var s = stack(o); var b = s == null ? null : s.get(DataComponents.BLOCK_STATE); if (b != null) out.add(b.properties().toString()); } return out; });
        expr("[the] item [block[ ]](data|state) tags of %itemtypes%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) { var s = stack(o); var b = s == null ? null : s.get(DataComponents.BLOCK_STATE); if (b != null) out.addAll(b.properties().keySet()); } return out; });
        expr("[the] item [block[ ]](data|state) tag %string% of %itemtypes%", a -> c -> { List<Object> out = new ArrayList<>(); String k = Types.str(a[0].one(c)); for (Object o : a[1].all(c)) { var s = stack(o); var b = s == null ? null : s.get(DataComponents.BLOCK_STATE); if (b != null && b.properties().get(k) != null) out.add(b.properties().get(k)); } return out; });
        expr("%itemtypes%'[s] item [block[ ]](data|state)", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) { var s = stack(o); var b = s == null ? null : s.get(DataComponents.BLOCK_STATE); if (b != null) out.add(b.properties().toString()); } return out; });
        expr("%itemtypes%'[s] item [block[ ]](data|state) tags", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) { var s = stack(o); var b = s == null ? null : s.get(DataComponents.BLOCK_STATE); if (b != null) out.addAll(b.properties().keySet()); } return out; });
        expr("%itemtypes%'[s] item [block[ ]](data|state) tag %string%", a -> c -> { List<Object> out = new ArrayList<>(); String k = Types.str(a[1].one(c)); for (Object o : a[0].all(c)) { var s = stack(o); var b = s == null ? null : s.get(DataComponents.BLOCK_STATE); if (b != null && b.properties().get(k) != null) out.add(b.properties().get(k)); } return out; });
    }

    private static void displays() {
        final Class<?> D = Display.class, T = Display.TextDisplay.class, I = Display.ItemDisplay.class;
        Props.defPriority("interpolation delay", o -> o instanceof Display d ? new Types.Timespan((int) dget(d, D, "DATA_TRANSFORMATION_INTERPOLATION_START_DELTA_TICKS")) : null,
                (o, v) -> { if (o instanceof Display d) dset(d, D, "DATA_TRANSFORMATION_INTERPOLATION_START_DELTA_TICKS", ticks(v)); });
        Props.defPriority("interpolation duration", o -> o instanceof Display d ? new Types.Timespan((int) dget(d, D, "DATA_TRANSFORMATION_INTERPOLATION_DURATION_ID")) : null,
                (o, v) -> { if (o instanceof Display d) dset(d, D, "DATA_TRANSFORMATION_INTERPOLATION_DURATION_ID", ticks(v)); });
        Props.defPriority("teleport duration|teleportation duration", o -> o instanceof Display d ? new Types.Timespan((int) dget(d, D, "DATA_POS_ROT_INTERPOLATION_DURATION_ID")) : null,
                (o, v) -> { if (o instanceof Display d) dset(d, D, "DATA_POS_ROT_INTERPOLATION_DURATION_ID", Math.max(0, Math.min(59, ticks(v)))); });
        Props.defPriority("view range|display view range|view radius|display view radius", o -> o instanceof Display d ? (Object) (double) (float) dget(d, D, "DATA_VIEW_RANGE_ID") : null,
                (o, v) -> { if (o instanceof Display d) dset(d, D, "DATA_VIEW_RANGE_ID", flt(v)); });
        Props.defPriority("billboard|billboarding|billboard setting|billboarding setting", o -> o instanceof Display d ? Display.BillboardConstraints.values()[((byte) dget(d, D, "DATA_BILLBOARD_RENDER_CONSTRAINTS_ID")) & 3].getSerializedName() : null,
                (o, v) -> { if (o instanceof Display d) dset(d, D, "DATA_BILLBOARD_RENDER_CONSTRAINTS_ID", (byte) enumOf(Display.BillboardConstraints.class, v).ordinal()); });
        Props.defPriority("display width", o -> o instanceof Display d ? (Object) (double) (float) dget(d, D, "DATA_WIDTH_ID") : null, (o, v) -> { if (o instanceof Display d) dset(d, D, "DATA_WIDTH_ID", flt(v)); });
        Props.defPriority("display height", o -> o instanceof Display d ? (Object) (double) (float) dget(d, D, "DATA_HEIGHT_ID") : null, (o, v) -> { if (o instanceof Display d) dset(d, D, "DATA_HEIGHT_ID", flt(v)); });
        Props.defPriority("shadow radius", o -> o instanceof Display d ? (Object) (double) (float) dget(d, D, "DATA_SHADOW_RADIUS_ID") : null, (o, v) -> { if (o instanceof Display d) dset(d, D, "DATA_SHADOW_RADIUS_ID", flt(v)); });
        Props.defPriority("shadow strength", o -> o instanceof Display d ? (Object) (double) (float) dget(d, D, "DATA_SHADOW_STRENGTH_ID") : null, (o, v) -> { if (o instanceof Display d) dset(d, D, "DATA_SHADOW_STRENGTH_ID", flt(v)); });
        Props.defPriority("glow color override|glowing color override|glow colour override|glowing colour override|glow color overrides|glowing color overrides", o -> o instanceof Display d ? (Object) (double) (int) dget(d, D, "DATA_GLOW_COLOR_OVERRIDE_ID") : null,
                (o, v) -> { if (o instanceof Display d) dset(d, D, "DATA_GLOW_COLOR_OVERRIDE_ID", v == null ? -1 : (int) Types.toNum(v)); });
        Props.defPriority("line width", o -> o instanceof Display.TextDisplay d ? (Object) (double) (int) dget(d, T, "DATA_LINE_WIDTH_ID") : null, (o, v) -> { if (o instanceof Display.TextDisplay d) dset(d, T, "DATA_LINE_WIDTH_ID", (int) Types.toNum(v)); });
        Props.defPriority("text opacity|display opacity|display text opacity", o -> o instanceof Display.TextDisplay d ? (Object) (double) (((byte) dget(d, T, "DATA_TEXT_OPACITY_ID")) & 0xFF) : null,
                (o, v) -> { if (o instanceof Display.TextDisplay d) dset(d, T, "DATA_TEXT_OPACITY_ID", (byte) Math.max(0, Math.min(255, (int) Types.toNum(v)))); });
        Props.defPriority("text alignment|text alignments", o -> { if (!(o instanceof Display.TextDisplay d)) return null; int f = ((byte) dget(d, T, "DATA_STYLE_FLAGS_ID")); return (f & 8) != 0 ? "left" : (f & 16) != 0 ? "right" : "center"; },
                (o, v) -> { if (o instanceof Display.TextDisplay d) { int f = ((byte) dget(d, T, "DATA_STYLE_FLAGS_ID")) & ~(8 | 16); String s = Types.str(v).toLowerCase(Locale.ROOT); if (s.equals("left")) f |= 8; else if (s.equals("right")) f |= 16; dset(d, T, "DATA_STYLE_FLAGS_ID", (byte) f); } });
        Props.defPriority("display text|text display text", o -> o instanceof Display.TextDisplay d ? ((Component) dget(d, T, "DATA_TEXT_ID")).getString() : null,
                (o, v) -> { if (o instanceof Display.TextDisplay d) dset(d, T, "DATA_TEXT_ID", v instanceof Component x ? x : Mc.text(Types.str(v))); });
        Props.defPriority("item display transform|item transform|display item transform", o -> o instanceof Display.ItemDisplay d ? enumName(net.minecraft.world.item.ItemDisplayContext.BY_ID.apply(((byte) dget(d, I, "DATA_ITEM_DISPLAY_ID")) & 0xFF)) : null,
                (o, v) -> { if (o instanceof Display.ItemDisplay d) dset(d, I, "DATA_ITEM_DISPLAY_ID", (byte) enumOf(net.minecraft.world.item.ItemDisplayContext.class, v).getId()); });
        // drop shadow
        pair("%displays%'[s] text (has|have) [a[n]] (drop|text) shadow", "%displays%'[s] text (doesn't|does not|do not|don't) have [a[n]] (drop|text) shadow", o -> shadowed(o));
        pair("[[the] text of] %displays% (has|have) [a[n]] (drop|text) shadow", "[[the] text of] %displays% (doesn't|does not|do not|don't) have [a[n]] (drop|text) shadow", o -> shadowed(o));
        for (String p : new String[]{"(remove|clear) (drop|text) shadow from %displays%'[s] text", "(remove|clear) (drop|text) shadow from [[the] text of] %displays%"})
            effect(p, (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof Display.TextDisplay d) dset(d, T, "DATA_STYLE_FLAGS_ID", (byte) (((byte) dget(d, T, "DATA_STYLE_FLAGS_ID")) & ~1)); });
        cond("%displays% (is|are) visible through (blocks|walls)", (c, a) -> all(a[0], c, o -> o instanceof Display.TextDisplay d && (((byte) dget(d, T, "DATA_STYLE_FLAGS_ID")) & 2) != 0));
        expr("[the] text[s] of %displays%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof Display.TextDisplay d) out.add(((Component) dget(d, T, "DATA_TEXT_ID")).getString()); return out; });
        // interaction entities
        Props.defPriority("interaction width", o -> o instanceof Interaction i ? (Object) (double) (float) dget(i, Interaction.class, "DATA_WIDTH_ID") : null, (o, v) -> { if (o instanceof Interaction i) dset(i, Interaction.class, "DATA_WIDTH_ID", flt(v)); });
        Props.defPriority("interaction height", o -> o instanceof Interaction i ? (Object) (double) (float) dget(i, Interaction.class, "DATA_HEIGHT_ID") : null, (o, v) -> { if (o instanceof Interaction i) dset(i, Interaction.class, "DATA_HEIGHT_ID", flt(v)); });
        pair("%entities% (is|are) (responsive|:unresponsive)", "%entities% (isn't|is not|aren't|are not) (responsive|:unresponsive)", o -> o instanceof Interaction i && (boolean) dget(i, Interaction.class, "DATA_RESPONSE_ID"));
        effect("make %entities% responsive", (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof Interaction i) dset(i, Interaction.class, "DATA_RESPONSE_ID", true); });
        effect("make %entities% (unresponsive|not responsive)", (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof Interaction i) dset(i, Interaction.class, "DATA_RESPONSE_ID", false); });
    }
    private static boolean shadowed(Object o) { return o instanceof Display.TextDisplay d && (((byte) dget(d, Display.TextDisplay.class, "DATA_STYLE_FLAGS_ID")) & 1) != 0; }

    private static void entities() {
        Props.defPriority("pose|fixed pose", o -> o instanceof Entity e ? enumName(e.getPose()) : null, (o, v) -> { if (o instanceof Entity e) e.setPose(enumOf(Pose.class, v)); });
        Props.defPriority("spawn egg", o -> {
            var type = o instanceof Entity e ? e.getType() : null;
            if (type == null) return null;
            return SpawnEggItem.byId(type).map(h -> new ItemStack(h)).orElse(null); }, null);
        Props.defPriority("loot table|loot tables", o -> o instanceof Mob m ? m.getLootTable().map(k -> k.identifier().toString()).orElse(null) : null, null);
        Props.defPriority("loot table seed|loot seed|loot table seeds", o -> o instanceof Mob m ? (Object) (double) m.getLootTableSeed() : null, null);
        Props.defPriority("love time|loved time", o -> o instanceof Animal a ? new Types.Timespan(a.getInLoveTime()) : null, (o, v) -> { if (o instanceof Animal a) a.setInLoveTime(ticks(v)); });
        Props.defPriority("age", o -> o instanceof net.minecraft.world.entity.AgeableMob m ? new Types.Timespan(Math.abs(m.getAge())) : null,
                (o, v) -> { if (o instanceof net.minecraft.world.entity.AgeableMob m) m.setAge(-Math.abs(ticks(v))); });
        pair("%livingentities% (is|are) in lov(e|ing) [state|mode]", "%livingentities% (isn't|is not|aren't|are not) in lov(e|ing) [state|mode]", o -> o instanceof Animal a && a.isInLove());
        cond("%livingentities% (is|are) [a[n]] adult", (c, a) -> all(a[0], c, o -> o instanceof net.minecraft.world.entity.AgeableMob m ? m.getAge() >= 0 : o instanceof LivingEntity l && !l.isBaby()));
        cond("%livingentities% (is|are) playing dead", (c, a) -> all(a[0], c, o -> o instanceof Axolotl x && x.isPlayingDead()));
        pair("%livingentities% (has|have) (ai|artificial intelligence)", "%livingentities% (doesn't|does not|do not|don't) have (ai|artificial intelligence)", o -> o instanceof Mob m && !m.isNoAi());
        cond("%livingentities% (has|have) ((any|a[n]) horn|left:[a[n]] left horn[s]|right:[a[n]] right horn[s]|both:both horns)", (c, a) -> all(a[0], c, o -> o instanceof Goat g && (g.hasLeftHorn() || g.hasRightHorn())));
        cond("%livingentities% (doesn't|does not|do not|don't) have ((any|a[n]) horn|left:[a[n]] left horn[s]|right:[a[n]] right horn[s]|both:both horns)", (c, a) -> none(a[0], c, o -> o instanceof Goat g && (g.hasLeftHorn() || g.hasRightHorn())));
        cond("%livingentities% (has|have) ([any|a[n]] [active] potion effect[s]|[any|a[n]] potion effect[s] active)", (c, a) -> all(a[0], c, o -> o instanceof LivingEntity l && !l.getActiveEffects().isEmpty()));
        cond("%livingentities% (doesn't|does not|do not|don't) have ([any|a[n]] [active] potion effect[s]|[any|a[n]] potion effect[s] active)", (c, a) -> none(a[0], c, o -> o instanceof LivingEntity l && !l.getActiveEffects().isEmpty()));
        cond("%entities% (has|have) [the] score[ ]board tag[s] %strings%", (c, a) -> { Set<String> t = tags(a[1], c); return all(a[0], c, o -> o instanceof Entity e && e.entityTags().containsAll(t)); });
        cond("%entities% (doesn't|does not|do not|don't) have [the] score[ ]board tag[s] %strings%", (c, a) -> { Set<String> t = tags(a[1], c); return none(a[0], c, o -> o instanceof Entity e && e.entityTags().containsAll(t)); });
        cond("%entities% (is|are) riding [%-entitydatas/entities%]", (c, a) -> { List<Object> specs = a[1] == null ? List.of() : a[1].all(c); return all(a[0], c, o -> o instanceof Entity e && e.getVehicle() != null && (specs.isEmpty() || Mc.entityMatches(e.getVehicle(), specs))); });
        cond("%livingentities% (is|are) wearing %itemtypes%", (c, a) -> { List<Object> specs = a[1].all(c); return all(a[0], c, o -> { if (!(o instanceof LivingEntity l)) return false; for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) if (slot.isArmor() && !l.getItemBySlot(slot).isEmpty() && Mc.itemMatches(l.getItemBySlot(slot), specs)) return true; return false; }); });
        cond("%blocks/entities% (has|have) [a[n]] loot[ ]table", (c, a) -> all(a[0], c, o -> lootTable(o) != null));
        cond("%blocks/entities% (doesn't|does not|do not|don't) have [a[n]] loot[ ]table", (c, a) -> none(a[0], c, o -> lootTable(o) != null));
        cond("%blocks/entities% (is|are) lootable", (c, a) -> all(a[0], c, o -> lootTable(o) != null));
        effect("close inventory view of %players%", (c, a) -> { for (ServerPlayer p : Mc.of(a[0], c, ServerPlayer.class)) p.closeContainer(); });
    }
    private static Set<String> tags(Expr e, Ctx c) { Set<String> s = new HashSet<>(); for (Object o : e.all(c)) s.add(Types.str(o)); return s; }
    private static Object lootTable(Object o) {
        if (o instanceof Mob m) return m.getLootTable().orElse(null);
        if (o instanceof Mc.Blk b && b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity r) return r.getLootTable();
        return null;
    }

    private static void signsAndBlocks() {
        pair("%blocks/itemtypes% (has|have) glowing text", "%blocks/itemtypes% (doesn't|does not|do not|don't) have glowing text", o -> glowing(o));
        effectDetailed("make [[the] (front|:back) [side[s]] of] %blocks/itemtypes% have glowing text", (c, a, src) -> setGlow(a[0], c, true, src));
        effectDetailed("make [[the] (front|:back) [side[s]] of] %blocks/itemtypes% have (normal|non[-| ]glowing) text", (c, a, src) -> setGlow(a[0], c, false, src));
    }
    private static SignBlockEntity sign(Object o) { return o instanceof Mc.Blk b && b.level().getBlockEntity(b.pos()) instanceof SignBlockEntity s ? s : null; }
    private static boolean glowing(Object o) { var s = sign(o); return s != null && (s.getText(SignTextSlot.FRONT).hasGlowingText() || s.getText(SignTextSlot.BACK).hasGlowingText()); }
    private static void setGlow(Expr targets, Ctx c, boolean on, String src) {
        String t = src.toLowerCase(Locale.ROOT); boolean back = t.contains("back"), front = t.contains("front");
        for (Object o : targets.all(c)) {
            var s = sign(o); if (s == null) continue;
            if (front || !back) s.updateText(x -> x.withGlowingText(on), SignTextSlot.FRONT);
            if (back || !front) s.updateText(x -> x.withGlowingText(on), SignTextSlot.BACK);
        }
    }

    private static final Map<UUID, WorldBorder> PLAYER_BORDERS = new java.util.concurrent.ConcurrentHashMap<>();

    private static void copyBorder(WorldBorder src, WorldBorder dst) {
        dst.setCenter(src.getCenterX(), src.getCenterZ());
        dst.setSize(src.getSize());
        dst.setDamagePerBlock(src.getDamagePerBlock());
        dst.setSafeZone(src.getSafeZone());
        dst.setWarningBlocks(src.getWarningBlocks());
        dst.setWarningTime(src.getWarningTime());
    }

    private static WorldBorder playerBorder(ServerPlayer p) {
        return PLAYER_BORDERS.computeIfAbsent(p.getUUID(), k -> {
            WorldBorder b = new WorldBorder();
            if (Mc.lvl(p) != null) copyBorder(Mc.lvl(p).getWorldBorder(), b);
            return b;
        });
    }

    static WorldBorder border(Object o) {
        if (o instanceof WorldBorder b) return b;
        if (o instanceof ServerLevel l) return l.getWorldBorder();
        if (o instanceof ServerPlayer p) return playerBorder(p);
        return null;
    }

    private static void syncBorder(WorldBorder b, ServerPlayer only) {
        if (b == null || Mc.server == null) return;
        for (ServerPlayer p : Mc.online()) {
            if (p == null || p.connection == null) continue;
            if (only != null) { if (p != only) continue; }
            else if (PLAYER_BORDERS.get(p.getUUID()) != b) continue;
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket(b));
        }
    }

    private static void worldBorders() {
        expr("[a[n]] [new] virtual world[ ]border", a -> c -> new ArrayList<Object>(List.of(new WorldBorder())));
        Props.defPriority("world border|worldborder|border",
                o -> o instanceof WorldBorder ? null : border(o),
                (o, v) -> {
                    if (!(o instanceof ServerPlayer p) || !(v instanceof WorldBorder nb)) return;
                    WorldBorder dst = playerBorder(p);
                    if (nb == dst) return;
                    boolean isLevel = false;
                    if (Mc.server != null) for (ServerLevel l : Mc.server.getAllLevels()) if (l.getWorldBorder() == nb) { isLevel = true; break; }
                    if (isLevel) { copyBorder(nb, dst); syncBorder(dst, p); }
                    else { PLAYER_BORDERS.put(p.getUUID(), nb); syncBorder(nb, p); }
                });
        Props.defPriority("world border center|world border middle|worldborder center|border center",
                o -> border(o) instanceof WorldBorder b ? new Mc.Loc(null, b.getCenterX(), 0, b.getCenterZ(), 0, 0) : null,
                (o, v) -> { WorldBorder b = border(o); if (b != null) { Mc.Loc l = Mc.locOf(v); if (l != null) { b.setCenter(l.x(), l.z()); syncBorder(b, o instanceof ServerPlayer sp ? sp : null); } } });
        Props.defPriority("world border size|world border diameter|worldborder size|border size",
                o -> border(o) instanceof WorldBorder b ? (Object) b.getSize() : null,
                (o, v) -> { WorldBorder b = border(o); if (b != null) { b.setSize(Types.toNum(v)); syncBorder(b, o instanceof ServerPlayer sp ? sp : null); } });
        Props.defPriority("world border radius|worldborder radius|border radius",
                o -> border(o) instanceof WorldBorder b ? (Object) (b.getSize() / 2) : null,
                (o, v) -> { WorldBorder b = border(o); if (b != null) { b.setSize(Types.toNum(v) * 2); syncBorder(b, o instanceof ServerPlayer sp ? sp : null); } });
        Props.defPriority("world border damage amount|worldborder damage amount",
                o -> border(o) instanceof WorldBorder b ? (Object) b.getDamagePerBlock() : null,
                (o, v) -> { WorldBorder b = border(o); if (b != null) { b.setDamagePerBlock(Types.toNum(v)); syncBorder(b, o instanceof ServerPlayer sp ? sp : null); } });
        Props.defPriority("world border damage buffer|worldborder damage buffer",
                o -> border(o) instanceof WorldBorder b ? (Object) b.getSafeZone() : null,
                (o, v) -> { WorldBorder b = border(o); if (b != null) { b.setSafeZone(Types.toNum(v)); syncBorder(b, o instanceof ServerPlayer sp ? sp : null); } });
        Props.defPriority("world border warning distance|worldborder warning distance",
                o -> border(o) instanceof WorldBorder b ? (Object) (double) b.getWarningBlocks() : null,
                (o, v) -> { WorldBorder b = border(o); if (b != null) { b.setWarningBlocks((int) Types.toNum(v)); syncBorder(b, o instanceof ServerPlayer sp ? sp : null); } });
        Props.defPriority("world border warning time|worldborder warning time",
                o -> border(o) instanceof WorldBorder b ? new Types.Timespan(b.getWarningTime() * 20L) : null,
                (o, v) -> { WorldBorder b = border(o); if (b != null) { b.setWarningTime((int) (v instanceof Types.Timespan t ? t.ticks() / 20 : (long) Types.toNum(v))); syncBorder(b, o instanceof ServerPlayer sp ? sp : null); } });
        Props.defPriority("min height", o -> o instanceof ServerLevel l ? (Object) (double) l.getMinY() : null, null);
        Props.defPriority("max height", o -> o instanceof ServerLevel l ? (Object) (double) l.getMaxY() : null, null);
        for (String[] w : new String[][]{{"expand|grow", "+"}, {"contract|shrink", "-"}}) {
            final boolean grow = w[1].equals("+");
            for (String p : new String[]{"(" + w[0] + ") %worldborders%['s (diameter|:radius)] (by|:to) %number% [over [a[n] period of] %-timespan%]", "(" + w[0] + ") [[the] (diameter|:radius) of] %worldborders% (by|:to) %number% [over [a[n] period of] %-timespan%]"})
                effectDetailed(p, (c, a, src) -> {
                    String lc = src.toLowerCase(Locale.ROOT); boolean radius = lc.contains("radius"), to = lc.matches(".*\\bto\\b.*");
                    double amount = Types.toNum(a[1].one(c)) * (radius ? 2 : 1);
                    long ticks = a[2] == null ? 0 : (a[2].one(c) instanceof Types.Timespan t ? t.ticks() : 0);
                    for (Object o : a[0].all(c)) {
                        WorldBorder b = border(o); if (b == null) continue;
                        double target = to ? amount : b.getSize() + (grow ? amount : -amount);
                        if (ticks <= 0) b.setSize(Math.max(1, target)); else b.lerpSizeBetween(b.getSize(), Math.max(1, target), ticks * 50L, Mc.server == null ? 0 : Mc.server.overworld().getGameTime());
                        syncBorder(b, o instanceof ServerPlayer sp ? sp : null);
                    }
                });
        }
    }

    private static void players() {
        Props.defPriority("skull|head", o -> {
            if (o instanceof McTypes.Off f) { ItemStack s = new ItemStack(Items.PLAYER_HEAD); s.set(DataComponents.PROFILE, f.name() != null ? ResolvableProfile.createUnresolved(f.name()) : ResolvableProfile.createUnresolved(f.id())); return s; }
            if (o instanceof ServerPlayer p) { ItemStack s = new ItemStack(Items.PLAYER_HEAD); s.set(DataComponents.PROFILE, ResolvableProfile.createResolved(p.getGameProfile())); return s; }
            return null; }, null);
        pair("%players% (has|have) (chat|text) filtering (on|enabled)", "%players% (doesn't|does not|do not|don't) have (chat|text) filtering (on|enabled)", o -> o instanceof ServerPlayer p && p.isTextFilteringEnabled());
        cond("%players% can see chat colo[u]r[s|ing]", (c, a) -> all(a[0], c, o -> o instanceof ServerPlayer p && p.canChatInColor()));
        Props.defPriority("simulation distance|simulation distances", o -> o instanceof ServerLevel && Mc.server != null ? (Object) (double) Mc.server.getPlayerList().getSimulationDistance() : null,
                (o, v) -> { if (o instanceof ServerLevel && Mc.server != null) Mc.server.getPlayerList().setSimulationDistance((int) Types.toNum(v)); });
        for (boolean yaw : new boolean[]{true, false})
            expr("%locations% with [a[n]] " + (yaw ? "yaw" : "pitch") + " [of] %number%", a -> c -> {
                List<Object> out = new ArrayList<>();
                for (Object o : a[0].all(c)) { Mc.Loc l = Mc.locOf(o); if (l == null) continue; float v = flt(a[1].one(c)); out.add(yaw ? new Mc.Loc(l.level(), l.x(), l.y(), l.z(), v, l.pitch()) : new Mc.Loc(l.level(), l.x(), l.y(), l.z(), l.yaw(), v)); }
                return out; });
    }

    // ------------------------------------------------------------------ part 2
    private static net.minecraft.world.level.block.state.BlockState stateOf(Object o) {
        if (o instanceof Mc.Blk b) return b.level().getBlockState(b.pos());
        if (o instanceof net.minecraft.world.level.block.state.BlockState s) return s;
        if (o instanceof ItemStack stack) o = Mc.itemOf(stack);
        if (o instanceof net.minecraft.world.item.BlockItem bi) return bi.getBlock().defaultBlockState();
        if (o instanceof String str) {
            try {
                Object r = Types.resolve("blockdata", str);
                if (r instanceof net.minecraft.world.level.block.state.BlockState s) return s;
            } catch (RuntimeException ignored) {}
        }
        return null;
    }
    private static String valueName(Comparable<?> v) { return v instanceof net.minecraft.util.StringRepresentable r ? r.getSerializedName() : String.valueOf(v); }

    private static void moreItemsAndBlocks() {
        // block data / block state properties
        for (String p : new String[]{"[the] block(data|state) tags of %blocks/blockdatas%", "%blocks/blockdatas%'[s] block(data|state) tags"})
            expr(p, a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) { var st = stateOf(o); if (st != null) for (var pr : st.getProperties()) out.add(pr.getName()); } return out; });
        exprDetailed("block(data|state) tag %string% of %blocks/blockdatas% [1:without updates]", (a, src) ->
                blockStateTag(a[0], a[1], false, !src.toLowerCase(Locale.ROOT).contains("without updates")));
        exprDetailed("%blocks/blockdatas%'[s] block(data|state) tag %string%", (a, src) -> blockStateTag(a[1], a[0], true, true));

        // break naturally with effects
        effect("break %blocks% [naturally] with effects [exp:[and] with (experience|exp|xp)] [using %-itemtype%]", (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof Mc.Blk b) b.level().destroyBlock(b.pos(), true); });

        // type checks
        cond("%itemstacks/entities% (is|are) of type[s] %itemtypes/entitydatas%", (c, a) -> { List<Object> specs = a[1].all(c); return all(a[0], c, o -> o instanceof Entity ? Mc.entityMatches(o, specs) : Mc.itemMatches(o, specs)); });
        cond("%itemtypes% (is|are) %blocks%'s preferred tool[s]", (c, a) -> { List<Object> bl = a[1].all(c); return all(a[0], c, o -> { var s = stack(o); if (s == null) return false; for (Object b : bl) { var st = stateOf(b); if (st != null && s.isCorrectToolForDrops(st)) return true; } return false; }); });
        cond("%itemtypes% (isn't|is not|aren't|are not) %blocks%'s preferred tool[s]", (c, a) -> { List<Object> bl = a[1].all(c); return none(a[0], c, o -> { var s = stack(o); if (s == null) return false; for (Object b : bl) { var st = stateOf(b); if (st != null && s.isCorrectToolForDrops(st)) return true; } return false; }); });

        // item held by an entity
        expr("[the] item [inside] of %entities%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) {
            if (o instanceof net.minecraft.world.entity.item.ItemEntity i) out.add(i.getItem());
            else if (o instanceof net.minecraft.world.entity.decoration.ItemFrame f) out.add(f.getItem());
            else if (o instanceof Display.ItemDisplay d) out.add(dget(d, Display.ItemDisplay.class, "DATA_ITEM_STACK_ID")); } return out; });

        // armour worn
        expr("[the] armo[u]r[s] item[s] of %livingentities%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof LivingEntity l)
            for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) if (slot.isArmor() && !l.getItemBySlot(slot).isEmpty()) out.add(l.getItemBySlot(slot)); return out; });

        // offline/online players by uuid
        for (String pp : new String[]{"offline player[s] from %uuids%", "offline[ ]player[s] from %uuids%", "player[s] from %uuids%"})
            expr(pp, a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) {
            UUID id; try { id = o instanceof UUID u ? u : UUID.fromString(Types.str(o)); } catch (IllegalArgumentException ex) { continue; }
            ServerPlayer p = Mc.server == null ? null : Mc.server.getPlayerList().getPlayer(id);
            if (p != null) out.add(p); else out.add(new McTypes.Off(id, Mc.server == null ? null : Mc.server.services().nameToIdCache().get(id).map(e -> e.name()).orElse(null))); } return out; });

        // brewing stand timer
        Props.defPriority("brewing time|current brewing time|remaining brewing time", o -> o instanceof Mc.Blk b && b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.BrewingStandBlockEntity e && Mc.getField(e, e.getClass(), "brewTime") instanceof Number n ? new Types.Timespan(n.longValue()) : null,
                (o, v) -> { if (o instanceof Mc.Blk b && b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.BrewingStandBlockEntity e) { Mc.setField(e, e.getClass(), "brewTime", Math.max(0, ticks(v))); e.setChanged(); } });

        // data component presence
        condDetailed("%itemstacks/itemtypes/slots% (has|neg:doesn't have) %datacomponenttypes% (item|data) component[s]", (c, a, src) -> componentCheck(a, c, src));
        condDetailed("%itemstacks/itemtypes/slots% (has|neg:doesn't have) (item|data) component %datacomponenttypes%", (c, a, src) -> componentCheck(a, c, src));
        Props.defPriority("damage resistant|damage resistant component", o -> { var s = stack(o); var r = s == null ? null : s.get(DataComponents.DAMAGE_RESISTANT); return r == null ? null : r.types().unwrapKey().map(k -> k.location().toString()).orElse(null); }, null);
        Props.defPriority("repairable items|repairable component items|repairable", o -> { var s = stack(o); var r = s == null ? null : s.get(DataComponents.REPAIRABLE); if (r == null) return null;
            List<Object> out = new ArrayList<>(); r.items().forEach(h -> out.add(BuiltInRegistries.ITEM.getKey(h.value()).toString())); return out; }, null);

        // equippable component: negated wordings and camera overlay
        for (String[] w : new String[][]{{"be (equipped|put) on[to] entities", "equip"}, {"be dispensed", "disp"}, {"be sheared off [of entities]", "shear"}, {"swap equipment [on right click|when right clicked]", "swap"}}) {
            final String k = w[1];
            Predicate<SkriptEquippableParity.Box> t = b -> switch (k) { case "equip" -> b.value.equipOnInteract(); case "disp" -> b.value.dispensable(); case "shear" -> b.value.canBeSheared(); default -> b.value.swappable(); };
            cond("%equippablecomponents% (can't|cannot|can not) " + w[0], (c, a) -> none(a[0], c, o -> o instanceof SkriptEquippableParity.Box b && t.test(b)));
        }
        cond("%equippablecomponents% (is|are) (able to be dispensed|dispensable)", (c, a) -> all(a[0], c, o -> o instanceof SkriptEquippableParity.Box b && b.value.dispensable()));
        Props.defPriority("camera overlay", o -> o instanceof SkriptEquippableParity.Box b ? b.value.cameraOverlay().map(Identifier::toString).orElse(null) : null, null);
    }
    private static Expr blockStateTag(Expr tagExpr, Expr targetExpr, boolean swap, boolean physics) {
        return new Expr() {
            private String key(Ctx c) { return Types.str(tagExpr.one(c)); }
            @Override public List<Object> all(Ctx c) {
                List<Object> out = new ArrayList<>(); String k = key(c);
                for (Object o : targetExpr.all(c)) { var st = stateOf(o); if (st == null) continue;
                    for (var pr : st.getProperties()) if (pr.getName().equalsIgnoreCase(k)) out.add(valueName(st.getValue(pr))); }
                return out;
            }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Expr.Mode m, List<Object> v) {
                if (m != Mode.SET) throw new SkriptException("Block state tags can only be set, not changed in this way");
                String k = key(c); Object val = v.isEmpty() ? null : v.get(0); if (val == null) throw new SkriptException("Missing value for block state tag '" + k + "'");
                List<Object> updated = new ArrayList<>(); boolean hasStandalone = false, hasBlock = false;
                for (Object o : targetExpr.all(c)) {
                    var st = stateOf(o); if (st == null) continue;
                    var ns = setBlockStateTag(st, k, val);
                    if (o instanceof Mc.Blk b) { b.level().setBlock(b.pos(), ns, physics ? 3 : 2); hasBlock = true; }
                    else { updated.add(ns); hasStandalone = true; }
                }
                if (hasStandalone && !hasBlock && targetExpr.changeable()) targetExpr.change(c, Mode.SET, updated);
                else if (hasStandalone && hasBlock && targetExpr.changeable()) targetExpr.change(c, Mode.SET, updated);
            }
            @Override public String toString() { return "block state tag " + tagExpr + " of " + targetExpr; }
        };
    }
    private static net.minecraft.world.level.block.state.BlockState setBlockStateTag(net.minecraft.world.level.block.state.BlockState st, String key, Object value) {
        for (var pr : st.getProperties()) {
            if (!pr.getName().equalsIgnoreCase(key)) continue;
            Object parsed = parsePropertyValue(pr, value);
            if (parsed == null) throw new SkriptException("Invalid value '" + Types.str(value) + "' for block state tag '" + key + "'");
            return withProperty(st, pr, parsed);
        }
        throw new SkriptException("This block has no block state tag '" + key + "'");
    }
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static net.minecraft.world.level.block.state.BlockState withProperty(net.minecraft.world.level.block.state.BlockState st,
            net.minecraft.world.level.block.state.properties.Property pr, Object parsed) {
        return st.setValue(pr, (Comparable) parsed);
    }
    private static Object parsePropertyValue(net.minecraft.world.level.block.state.properties.Property<?> pr, Object value) {
        if (pr instanceof net.minecraft.world.level.block.state.properties.BooleanProperty) return Types.truthy(value);
        if (pr instanceof net.minecraft.world.level.block.state.properties.IntegerProperty) return (int) Types.toNum(value);
        String want = Types.str(value).trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        for (Object possible : pr.getPossibleValues()) {
            String n = valueName((Comparable<?>) possible);
            if (n.equalsIgnoreCase(want) || String.valueOf(possible).equalsIgnoreCase(want)) return possible;
        }
        return null;
    }
    private static boolean componentCheck(Expr[] a, Ctx c, String src) {
        boolean neg = src.toLowerCase(Locale.ROOT).contains("doesn't");
        List<Object> types = a[1].all(c);
        return (neg ? none(a[0], c, o -> hasAny(o, types)) : all(a[0], c, o -> hasAny(o, types)));
    }
    private static boolean hasAny(Object o, List<Object> types) {
        var s = stack(o); if (s == null) return false;
        for (Object t : types) { var id = Mc.id(Types.str(t)); var type = id == null ? null : BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(id); if (type != null && s.has(type)) return true; }
        return false;
    }

    // ------------------------------------------------------------------ part 3: ray tracing and misc
    /** Result of a ray trace; any of block/entity may be null. */
    public record Ray(net.minecraft.world.phys.Vec3 pos, Mc.Blk block, Entity entity, String face) {
        @Override public String toString() { return "ray trace result"; }
    }
    /** Like Props.def but keeps an earlier definition of the same name as a fallback when this one returns null. */
    private static void chain(String names, java.util.function.Function<Object, Object> get, java.util.function.BiConsumer<Object, Object> set) {
        for (String n : names.split("\\|")) {
            Props.Def old = Props.find(n);
            Props.defPriority(n, o -> { Object v = get.apply(o); return v != null || old == null || old.get() == null ? v : old.get().apply(o); },
                    set == null && old != null ? old.set() : (o, v) -> { if (set != null) set.accept(o, v); });
        }
    }
    static Ray trace(ServerLevel level, Entity src, net.minecraft.world.phys.Vec3 from, net.minecraft.world.phys.Vec3 dir, double max, double size) {
        var to = from.add(dir.normalize().scale(max));
        var hit = level.clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, src == null ? net.minecraft.world.phys.shapes.CollisionContext.empty() : net.minecraft.world.phys.shapes.CollisionContext.of(src)));
        double limit = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? max * max : hit.getLocation().distanceToSqr(from);
        Entity best = null; net.minecraft.world.phys.Vec3 bestPos = null; double bestD = limit;
        var box = new net.minecraft.world.phys.AABB(from, to).inflate(1 + size);
        for (Entity e : level.getEntities(src, box, x -> x != src && !x.isSpectator() && x.isPickable())) {
            var opt = e.getBoundingBox().inflate(Math.max(size, e.getPickRadius())).clip(from, to);
            if (opt.isPresent()) { double d = from.distanceToSqr(opt.get()); if (d < bestD) { bestD = d; best = e; bestPos = opt.get(); } }
        }
        if (best != null) return new Ray(bestPos, null, best, null);
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) return new Ray(null, null, null, null);
        return new Ray(hit.getLocation(), new Mc.Blk(level, hit.getBlockPos()), null, hit.getDirection().getName());
    }
    private static void rayTraces() {
        expr("ray[ ]trace from %livingentities% [with max distance %-number%] [with ray size %-number%] [ignoring blocks]", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) if (o instanceof LivingEntity l && l.level() instanceof ServerLevel lv)
                out.add(trace(lv, l, l.getEyePosition(), l.getLookAngle(), a[1] == null ? 50 : Types.toNum(a[1].one(c)), a[2] == null ? 0 : Types.toNum(a[2].one(c))));
            return out; });
        expr("ray[ ]trace from %location% along %vectors% [with max distance %-number%] [with ray size %-number%]", a -> c -> {
            Mc.Loc l = Mc.locOf(a[0].one(c)); List<Object> out = new ArrayList<>(); if (l == null || l.level() == null) return out;
            for (Object v : a[1].all(c)) { if (!(v instanceof Types.Vector d)) continue;
                out.add(trace((ServerLevel) l.level(), null, new net.minecraft.world.phys.Vec3(l.x(), l.y(), l.z()), new net.minecraft.world.phys.Vec3(d.x(), d.y(), d.z()), a[2] == null ? 50 : Types.toNum(a[2].one(c)), a[3] == null ? 0 : Types.toNum(a[3].one(c)))); }
            return out; });
        expr("ray[ ]trace from %location% along %vectors% [with max distance %-number%] [with ray size %-number%] [ignore:while ignoring passable blocks] [while (ignoring|allowing:only allowing) %-entities/entitydatas%] [while going through %-blocks/itemtypes%]", a -> c -> {
            Mc.Loc l = Mc.locOf(a[0].one(c)); List<Object> out = new ArrayList<>(); if (l == null || l.level() == null) return out;
            for (Object v : a[1].all(c)) { if (!(v instanceof Types.Vector d)) continue;
                out.add(trace((ServerLevel) l.level(), null, new net.minecraft.world.phys.Vec3(l.x(), l.y(), l.z()), new net.minecraft.world.phys.Vec3(d.x(), d.y(), d.z()), a[2] == null ? 50 : Types.toNum(a[2].one(c)), a[3] == null ? 0 : Types.toNum(a[3].one(c)))); }
            return out; });
        expr("ray[ ]trace from %livingentities% [with max distance %-number%] [with ray size %-number%] [ignore:while ignoring passable blocks] [while (ignoring|allowing:only allowing) %-entities/entitydatas%][while going through %-blocks/itemtypes%]", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) if (o instanceof LivingEntity le && le.level() instanceof ServerLevel lv)
                out.add(trace(lv, le, le.getEyePosition(), le.getLookAngle(), a[1] == null ? 50 : Types.toNum(a[1].one(c)), a[2] == null ? 0 : Types.toNum(a[2].one(c))));
            return out; });
        chain("ray trace hit block|raytrace hit block|ray trace hit blocks|hit block", o -> o instanceof Ray r ? r.block() : null, null);
        chain("ray trace hit blockface|raytrace hit blockface|ray trace hit block face|hit blockface", o -> o instanceof Ray r ? r.face() : null, null);
        chain("ray trace hit entity|raytrace hit entity|hit entity", o -> o instanceof Ray r ? r.entity() : null, null);
        chain("ray trace hit location|raytrace hit location|hit location|ray trace hit position|raytrace hit position|ray trace hit vector|hit position|hit vector",
                o -> o instanceof Ray r && r.pos() != null ? new Types.Vector(r.pos().x, r.pos().y, r.pos().z) : null, null);
        Props.defPriority("path target|final path target|path targets|final path targets", o -> o instanceof Mob m && m.getNavigation().getTargetPos() != null ? new Mc.Blk((ServerLevel) m.level(), m.getNavigation().getTargetPos()) : null, null);
        expr("item type[s] (from|of) %namespacedkeys/blockdatas%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) {
            var st = o instanceof net.minecraft.world.level.block.state.BlockState b ? b : null;
            if (st != null) out.add(new ItemStack(st.getBlock().asItem()));
            else { var id = Mc.id(Types.str(o)); var it = id == null ? null : BuiltInRegistries.ITEM.getValue(id); if (it != null && it != Items.AIR) out.add(new ItemStack(it)); } } return out; });
    }

    private static void events() {
        Syntax.event("entities load", "entities load[ed]", null);
        Syntax.event("entities unload", "entities unload[ed]", null);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((e, w) -> { if (Bus.has("entities load")) Bus.fire("entities load", c -> c.set("entity", e).set("world", w)); });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_UNLOAD.register((e, w) -> { if (Bus.has("entities unload")) Bus.fire("entities unload", c -> c.set("entity", e).set("world", w)); });
    }
}

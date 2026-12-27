package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;

/** Captured block states, attribute modifiers, tooltips, hex colours, scale, mob-effect category, suggestion inputs, objectives, team options, persistent data tags. Compiled against 26.3; not run in game. */
public final class BlockStateAttributeScoreSyntax {
    private BlockStateAttributeScoreSyntax() {}

    /** A block state captured together with where it was. */
    public record BlockSnap(ServerLevel level, BlockPos pos, BlockState state) { @Override public String toString() { return "blockstate of " + state.getBlock().getDescriptionId(); } }
    /** An attribute modifier together with the slot group it applies to (items only). */
    public record Mod(Holder<Attribute> attribute, AttributeModifier modifier, String slot) { @Override public String toString() { return modifier.id() + " " + modifier.amount(); } }

    private static void chain(String names, Function<Object, Object> get, BiConsumer<Object, Object> set) {
        for (String n : names.split("\\|")) {
            Props.Def old = Props.find(n);
            Props.defPriority(n, o -> { Object v = get.apply(o); return v != null || old == null || old.get() == null ? v : old.get().apply(o); },
                    set == null && old != null ? old.set() : (o, v) -> { if (set != null) set.accept(o, v); });
        }
    }
    private static boolean all(Expr e, Ctx c, Predicate<Object> p) { List<Object> l = e.all(c); if (l.isEmpty()) return false; for (Object o : l) if (!p.test(o)) return false; return true; }
    private static boolean none(Expr e, Ctx c, Predicate<Object> p) { List<Object> l = e.all(c); if (l.isEmpty()) return false; for (Object o : l) if (p.test(o)) return false; return true; }
    private static ItemStack stack(Object o) { if (o instanceof ItemStack i) return i; try { return Mc.stackOf(o); } catch (RuntimeException e) { return null; } }

    private static CompoundTag customData(Object o) {
        if (o instanceof net.minecraft.world.entity.Entity e) return ((net.fabricmc.fabric.api.attachment.v1.AttachmentTarget) e).getAttached(NbtExtra.ENTITY_CUSTOM);
        ItemStack s = stack(o); if (s == null || s.isEmpty()) return null;
        var cd = s.get(DataComponents.CUSTOM_DATA); return cd == null ? null : cd.copyTag();
    }

    public static void register() {
        // ---- block states
        expr("[the] (captured|block)[ ]state[s] of %blocks%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof Mc.Blk b) out.add(new BlockSnap((ServerLevel) b.level(), b.pos(), b.level().getBlockState(b.pos()))); return out; });
        expr("[the] block[ ]state block[ ]data[s] of %blockstates%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof BlockSnap s) out.add(s.state()); return out; });
        expr("block[ ]state [item[ ]]type of %blockstates%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof BlockSnap s) out.add(new ItemStack(s.state().getBlock().asItem())); return out; });
        for (String p : new String[]{"[:force] apply %blockstates% (to|into|onto) %block/location%", "[:force] apply %blockstates% (to|into|onto) %block/location% without (neighbo[u]r|physics) updates"})
            effect(p, (c, a) -> { Mc.Blk target = a[1].one(c) instanceof Mc.Blk b ? b : null; Mc.Loc l = target == null ? Mc.locOf(a[1].one(c)) : null;
                for (Object o : a[0].all(c)) if (o instanceof BlockSnap s) {
                    ServerLevel lv = target != null ? (ServerLevel) target.level() : (ServerLevel) l.level(); BlockPos pos = target != null ? target.pos() : BlockPos.containing(l.x(), l.y(), l.z());
                    lv.setBlock(pos, s.state(), p.contains("without") ? 2 | 16 : 3);
                } });

        // ---- attribute modifiers
        expr("%attributetype% [attribute] modifier[s] of %itemtypes/livingentities%", a -> c -> {
            Identifier want = Mc.id(Types.str(a[0].one(c))); List<Object> out = new ArrayList<>();
            for (Object o : a[1].all(c)) {
                if (o instanceof LivingEntity l) { for (var h : BuiltInRegistries.ATTRIBUTE.listElements().toList()) if (want == null || h.key().identifier().equals(want)) { var inst = l.getAttribute(h); if (inst != null) for (var m : inst.getModifiers()) out.add(new Mod(h, m, "any")); } }
                else { ItemStack s = stack(o); var im = s == null ? null : s.get(DataComponents.ATTRIBUTE_MODIFIERS);
                    if (im != null) for (var e : im.modifiers()) if (want == null || e.attribute().unwrapKey().map(k -> k.identifier().equals(want)).orElse(false)) out.add(new Mod(e.attribute(), e.modifier(), e.slot().getSerializedName())); }
            }
            return out; });
        chain("attribute modifier id|modifier id", o -> o instanceof Mod m ? m.modifier().id().toString() : null, null);
        chain("attribute modifier amount|modifier amount", o -> o instanceof Mod m ? (Object) m.modifier().amount() : null, null);
        chain("attribute modifier slot|modifier slot", o -> o instanceof Mod m ? m.slot() : null, null);
        chain("attribute modifier operation|modifier operation", o -> o instanceof Mod m ? m.modifier().operation().name().toLowerCase(Locale.ROOT) : null, null);
        expr("[advanced:advanced] [creative:[and] creative] [computed] tool[ ]tip lines of %itemtypes%", a -> c -> { List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) { ItemStack s = stack(o); if (s != null && !s.isEmpty()) for (Component l : s.getTooltipLines(Item.TooltipContext.EMPTY, null, TooltipFlag.NORMAL)) out.add(l.getString()); } return out; });
        expr("[advanced:advanced] [creative:[and] creative] tool[ ]tip lines of %itemtypes%", a -> c -> { List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) { ItemStack s = stack(o); if (s != null && !s.isEmpty()) for (Component l : s.getTooltipLines(Item.TooltipContext.EMPTY, null, TooltipFlag.ADVANCED)) out.add(l.getString()); } return out; });

        // ---- colours from hex codes
        expr("[the] colo[u]r[s] (from|of) hex[adecimal] code[s] %strings%", a -> c -> { List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) { String s = Types.str(o).trim(); if (s.startsWith("#")) s = s.substring(1); try { out.add(Integer.parseInt(s, 16) & 0xFFFFFF); } catch (NumberFormatException e) { throw new SkriptException("'" + Types.str(o) + "' is not a hexadecimal colour code"); } }
            return out; });

        // ---- scale attribute, mob-effect category
        chain("scale|scales", o -> o instanceof LivingEntity l && l.getAttribute(Attributes.SCALE) != null ? (Object) l.getAttributeValue(Attributes.SCALE) : null,
                (o, v) -> { if (o instanceof LivingEntity l && l.getAttribute(Attributes.SCALE) != null) l.getAttribute(Attributes.SCALE).setBaseValue(Types.toNum(v)); });
        chain("potion effect category|potion category|effect category", o -> { Object e = o instanceof MobEffectInstance i ? i.getEffect() : o; MobEffect m = e instanceof Holder<?> h && h.value() instanceof MobEffect x ? x : e instanceof MobEffect y ? y : null; return m == null ? null : m.getCategory().name().toLowerCase(Locale.ROOT); }, null);

        // ---- command suggestion inputs (values of the `tab complete` event)
        expr("[the] [command] [suggestion|tab completion] (full|complete) input", a -> c -> c.get("command") == null ? List.of() : List.of((Object) String.valueOf(c.get("command"))));
        expr("[the] [command] [suggestion|tab completion] (current|arg[ument]) input", a -> c -> { if (c.get("command") == null) return List.of(); String s = String.valueOf(c.get("command")); int i = s.lastIndexOf(' '); return List.of((Object) (i < 0 ? s : s.substring(i + 1))); });

        // ---- objectives, team options, boss bar flags
        expr("objective with id %string% with [criteria] %criteria/string% named %string%", a -> c -> {
            if (Mc.server == null) throw new SkriptException("The server is not running");
            var sb = Mc.server.getScoreboard(); String id = Types.str(a[0].one(c)); Objective existing = sb.getObjective(id);
            if (existing != null) return List.of(existing);
            ObjectiveCriteria crit = ObjectiveCriteria.byName(Types.str(a[1].one(c))).orElseThrow(() -> new SkriptException("Unknown criteria '" + Types.str(a[1].one(c)) + "'"));
            return List.of(sb.addObjective(id, crit, Mc.text(Types.str(a[2].one(c))), ObjectiveCriteria.RenderType.INTEGER, true, null)); });
        expr("objectives (from|by) criteria[s] %criterias%", a -> c -> { List<Object> out = new ArrayList<>(); if (Mc.server == null) return out;
            for (Object o : a[0].all(c)) ObjectiveCriteria.byName(Types.str(o)).ifPresent(cr -> { for (Objective ob : Mc.server.getScoreboard().getObjectives()) if (ob.getCriteria().equals(cr)) out.add(ob); }); return out; });
        expr("team option %teamoption% of %teams%", a -> c -> { String opt = Types.str(a[0].one(c)).toLowerCase(Locale.ROOT).replace('_', ' '); List<Object> out = new ArrayList<>();
            for (Object o : a[1].all(c)) if (o instanceof PlayerTeam t) out.add(switch (opt) { case "name tag visibility" -> t.getNameTagVisibility().name; case "death message visibility" -> t.getDeathMessageVisibility().name; case "collision rule" -> t.getCollisionRule().name; default -> throw new SkriptException("Unknown team option '" + opt + "'"); });
            return out; });
        Types.resolver("teamoption|teamoptions", t -> switch (t.toLowerCase(Locale.ROOT).replace('_', ' ')) { case "name tag visibility", "death message visibility", "collision rule" -> t.toLowerCase(Locale.ROOT); default -> null; });
        Types.resolver("bossbarflag|bossbarflags", t -> switch (t.toLowerCase(Locale.ROOT).replace('_', ' ')) { case "darken sky", "darken the sky", "play boss music", "create fog" -> t.toLowerCase(Locale.ROOT).replace('_', ' '); default -> null; });
        expr("[boss[ ]]bar flag %bossbarflag% of %bossbar%", a -> c -> { String f = Types.str(a[0].one(c)); List<Object> out = new ArrayList<>();
            for (Object o : a[1].all(c)) if (o instanceof net.minecraft.server.level.ServerBossEvent b) out.add(f.contains("darken") ? b.shouldDarkenScreen() : f.contains("fog") ? b.shouldCreateWorldFog() : b.shouldPlayBossMusic()); return out; });

        // ---- persistent data tags
        cond("%objects% (has|have) [persistent] data tag[s] %strings%", (c, a) -> { List<Object> keys = a[1].all(c); return all(a[0], c, o -> { CompoundTag t = customData(o); if (t == null) return false; for (Object k : keys) if (!t.contains(Types.str(k))) return false; return true; }); });
        cond("%objects% (doesn't|does not|do not|don't) have [persistent] data tag[s] %strings%", (c, a) -> { List<Object> keys = a[1].all(c); return none(a[0], c, o -> { CompoundTag t = customData(o); if (t == null) return false; for (Object k : keys) if (!t.contains(Types.str(k))) return false; return true; }); });
    }
}

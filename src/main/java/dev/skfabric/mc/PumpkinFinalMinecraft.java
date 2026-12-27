package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.CropBlock;

import java.util.*;
import java.util.function.Predicate;

import static dev.skfabric.engine.Syntax.*;

/**
 * Last pass over the remaining catalog rows that have a real hook in 26.3. Every mixin target used here was checked with javap against the 26.3 server jar
 * and the whole project compiles against it; none of it has run in a live server.
 * Events: bell resonate, item enchant, tree grow, block drop, block form, harvest, area effect cloud, inventory pickup, ready arrow, enderman anger,
 * beacon change effect, broadcast, elytra boost, vault display item, stonecutting, entity transform, player unleash.
 * Effects/conditions: keep inventory / experience, firework consumption, incendiary explosions, resource-pack state conditions, egg hatching.
 */
public final class PumpkinFinalMinecraft {
    private PumpkinFinalMinecraft() {}

    /** Entity tag that marks an entity whose explosions set things on fire (`make %entities% incendiary`). */
    public static final String INCENDIARY_TAG = "skfabric_incendiary";

    private static Predicate<Ctx> blockOrItem(Expr spec, String key) {
        return spec == null ? null : c -> Mc.itemMatches(c.get(c.get(key) != null ? key : "block"), spec.all(c));
    }
    private static Predicate<Ctx> itemIs(Expr spec) { return spec == null ? null : c -> Mc.itemMatches(c.get("item"), spec.all(c)); }
    private static Predicate<Ctx> entityIs(Expr spec, String key) { return spec == null ? null : c -> Mc.entityMatches(c.get(key), spec.all(c)); }

    public static void register() {
        // ---- events fed by the new Gen*Mixin hooks ----
        event("bell resonate", "bell resonat(e|ing)", a -> null);
        event("item enchant", "[item] enchant", a -> null);
        event("tree grow", "grow[th] [of %-itemtypes/blockdatas%]", a -> blockOrItem(a[0], "block"));
        event("tree grow", "grow[th] from %itemtypes/blockdatas%", a -> blockOrItem(a[0], "block"));
        event("tree grow", "grow[th] [in]to %treetypes%", a -> c -> {
            Object b = c.get("block");
            String id = b instanceof Mc.Blk blk ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(blk.state().getBlock()).getPath() : "";
            for (Object t : a[0].all(c)) if (id.startsWith(Types.str(t).toLowerCase(Locale.ROOT))) return true;
            return false;
        });
        event("block drop", "block drop[ping] [[of] %-itemtypes/blockdatas%]", a -> blockOrItem(a[0], "block-item"));
        event("block form", "[block] form[ing] [[of] %-itemtypes/blockdatas%]", a -> blockOrItem(a[0], "block"));
        event("harvest", "[player] [block|crop] harvest[ing] [of %-itemtypes/blockdatas%]", a -> blockOrItem(a[0], "block-item"));
        event("area effect cloud effect", "(area|AoE) [cloud] effect", a -> null);
        event("inventory pickup", "inventory pick[ ]up", a -> null);
        event("ready arrow", "[player] ((ready|choose|draw|load) arrow|arrow (choose|draw|load))", a -> null);
        event("enderman anger", "enderman (enrage|anger)", a -> null);
        for (String p : new String[]{"beacon change effect", "beacon effect change", "player chang(e[s]|ing) [of] beacon effect"})
            event("beacon change effect", p, a -> null);
        event("broadcast", "broadcast", a -> null);
        event("elytra boost", "elytra boost", a -> null);
        event("vault display item", "vault display[ing] item", a -> null);
        event("stonecutting", "stonecutting [[of] %-itemtypes%]", a -> itemIs(a[0]));
        event("entity transform", "entity transform[ing]", a -> null);
        event("entity transform", "%entitydatas% transform[ing]", a -> entityIs(a[0], "entity"));
        event("resource pack response", "resource pack [request] (downloaded|discarded|invalid)", a -> null);

        // ---- last shot entity (set from the shoot event in McEvents) ----
        expr("[the] [last[ly]] shot %entitydata%", a -> Expr.fn(c -> {
            Entity e = lastShot;
            return e != null && Mc.entityMatches(e, a[0].all(c)) ? e : null; }));
        Syntax.exprDetailed("[the] [last[ly]] (0:spawned|1:shot) %*entitydata%", (a, src) -> Expr.fn(c -> {
            Entity e = src.toLowerCase(Locale.ROOT).contains("shot") ? lastShot : Mc.lastSpawned;
            return e != null && Mc.entityMatches(e, a[0].all(c)) ? e : null; }));

        // ---- item flags: copy of the item with tooltip lines hidden ----
        Types.resolver("itemflag|itemflags", s -> FLAG_NAMES.contains(s.toLowerCase(Locale.ROOT).replace(' ', '_')) ? s.toLowerCase(Locale.ROOT).replace(' ', '_') : null);
        expr("%itemtypes% with [the] item flag[s] %itemflags%", a -> Expr.fn(c -> withFlags(a[0], a[1].all(c), c)));
        expr("%itemtypes% with [the] %itemflags% item flag[s]", a -> Expr.fn(c -> withFlags(a[0], a[1].all(c), c)));
        expr("%itemtypes% with all [the] item flags", a -> Expr.fn(c -> withFlags(a[0], new ArrayList<>(FLAG_NAMES), c)));

        // ---- keep inventory / experience (death event; GenPlayerDeathMixin fires it before the drops) ----
        effectDetailed("keep [the] (inventory|items) [and [e]xp[erience][s] [point[s]]]", (c, a, s) -> {
            c.set("keep-inventory", true);
            if (s.toLowerCase(Locale.ROOT).contains("xp") || s.toLowerCase(Locale.ROOT).contains("exp")) c.set("keep-xp", true);
        });
        effectDetailed("keep [the] [e]xp[erience][s] [point[s]] [and (inventory|items)]", (c, a, s) -> {
            c.set("keep-xp", true);
            if (s.toLowerCase(Locale.ROOT).contains("inventory") || s.toLowerCase(Locale.ROOT).contains("items")) c.set("keep-inventory", true);
        });

        // ---- firework consumption (elytra boost event) ----
        effect("(prevent|disallow) [the] (boosting|used) firework from being consumed", (c, a) -> c.set("firework-consumed", false));
        effect("allow [the] (boosting|used) firework to be consumed", (c, a) -> c.set("firework-consumed", true));
        cond("[the] (boosting|used) firework will be consumed", (c, a) -> !Boolean.FALSE.equals(c.get("firework-consumed")));
        cond("[the] (boosting|used) firework (will not|won't) be consumed", (c, a) -> Boolean.FALSE.equals(c.get("firework-consumed")));

        // ---- incendiary explosions (entity tag read by ServerExplosionBoomMixin; `event-explosion` flag edited in the explosion event) ----
        effectDetailed("make %entities% [not] incendiary", (c, a, s) -> markIncendiary(a[0], c, !s.toLowerCase(Locale.ROOT).contains(" not ")));
        effectDetailed("make %entities%'[s] explosion [not] (incendiary|fiery)", (c, a, s) -> markIncendiary(a[0], c, !s.toLowerCase(Locale.ROOT).contains(" not ")));
        effectDetailed("make [the] [event(-| )]explosion [not] (incendiary|fiery)", (c, a, s) -> c.set("incendiary", !s.toLowerCase(Locale.ROOT).contains(" not ")));
        cond("%entities% ((is|are) incendiary|cause[s] a[n] (incendiary|fiery) explosion)", (c, a) -> incendiary(a[0], c));
        cond("%entities% ((is not|are not|isn't|aren't) incendiary|(does not|do not|doesn't|don't) cause[s] a[n] (incendiary|fiery) explosion)", (c, a) -> !incendiary(a[0], c));
        cond("[the] [event(-| )]explosion is (incendiary|fiery)", (c, a) -> Boolean.TRUE.equals(c.get("incendiary")));
        cond("[the] [event(-| )]explosion (is not|isn't) (incendiary|fiery)", (c, a) -> !Boolean.TRUE.equals(c.get("incendiary")));

        // ---- resource pack state conditions (resource pack response event, `state` = ServerboundResourcePackPacket.Action name) ----
        Types.resolver("resourcepackstate", s -> s.trim().toLowerCase(Locale.ROOT));
        condDetailed("[the] resource pack (was|is|has) [been] %resourcepackstate%", (c, a, s) -> packStateValue(c, a[0]));
        condDetailed("[the] resource pack (was|is|has)(n't| not) [been] %resourcepackstate%", (c, a, s) -> !packStateValue(c, a[0]));
        condDetailed("[the] resource pack (was|is|has) (accepted|declined|loaded|failed|downloaded|discarded|invalid)", (c, a, s) -> packState(c, s));
        condDetailed("[the] resource pack (was|is|has)(n't| not) [been] (accepted|declined|loaded|failed|downloaded|discarded|invalid)", (c, a, s) -> !packState(c, s));
        condDetailed("[the] resource pack hasn't been (accepted|declined|loaded|failed|downloaded|discarded|invalid)", (c, a, s) -> !packState(c, s));

        // ---- egg hatching (egg throw event; `make the egg not hatch` cancels it) ----
        cond("[the] egg will hatch", (c, a) -> !c.cancelled);
        cond("[the] egg (will not|won't) hatch", (c, a) -> c.cancelled);
    }

    /** Fabric callbacks that do not need a mixin. Called once at startup (not part of the pure registry check). */
    public static void hooks() {
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, be) -> {
            if (!(world instanceof ServerLevel lv) || !(player instanceof ServerPlayer sp) || !Bus.has("harvest")) return;
            boolean mature = state.getBlock() instanceof CropBlock crop ? crop.isMaxAge(state) : state.getBlock() instanceof net.minecraft.world.level.block.NetherWartBlock && state.getValue(net.minecraft.world.level.block.NetherWartBlock.AGE) >= 3;
            if (!mature) return;
            McHooks.fireAt("harvest", lv, pos, "player", sp, "entity", sp, "block-item", new ItemStack(state.getBlock().asItem()));
        });
    }

    /** Called by GenElytraBoostMixin on a firework's first tick while it is attached to a gliding entity. Honours `prevent the boosting firework from being consumed`. */
    public static void onElytraBoost(LivingEntity user, FireworkRocketEntity rocket) {
        if (!Bus.has("elytra boost")) return;
        Ctx r;
        try {
            r = Bus.fire("elytra boost", c -> {
                c.set("entity", user).set("firework", rocket).set("item", rocket.getItem()).set("world", Mc.lvl(user)).set("firework-consumed", true);
                if (user instanceof ServerPlayer p) c.set("player", p);
            });
        } catch (RuntimeException e) { Bus.error("[hooks] elytra boost: " + e, e); return; }
        if (Boolean.FALSE.equals(r.get("firework-consumed")) && user instanceof ServerPlayer p && !p.isCreative()) {
            ItemStack refund = rocket.getItem().copyWithCount(1);
            if (!p.getInventory().add(refund)) p.spawnAtLocation((ServerLevel) p.level(), refund);
        }
    }

    /** Most recent projectile reported by the `shoot` event. */
    public static volatile Entity lastShot;

    /** Built lazily: DataComponents needs the game registries bootstrapped, which is not the case when the syntax registry is only loaded. */
    private static final class Flags {
        static final Map<String, List<net.minecraft.core.component.DataComponentType<?>>> MAP = new LinkedHashMap<>();
        static {
            MAP.put("hide_enchants", List.of(net.minecraft.core.component.DataComponents.ENCHANTMENTS));
            MAP.put("hide_attributes", List.of(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS));
            MAP.put("hide_unbreakable", List.of(net.minecraft.core.component.DataComponents.UNBREAKABLE));
            MAP.put("hide_destroys", List.of(net.minecraft.core.component.DataComponents.CAN_BREAK));
            MAP.put("hide_placed_on", List.of(net.minecraft.core.component.DataComponents.CAN_PLACE_ON));
            MAP.put("hide_dye", List.of(net.minecraft.core.component.DataComponents.DYED_COLOR));
            MAP.put("hide_armor_trim", List.of(net.minecraft.core.component.DataComponents.TRIM));
            MAP.put("hide_additional_tooltip", List.of(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS, net.minecraft.core.component.DataComponents.POTION_CONTENTS, net.minecraft.core.component.DataComponents.JUKEBOX_PLAYABLE));
        }
    }
    private static final Set<String> FLAG_NAMES = new LinkedHashSet<>(List.of("hide_enchants", "hide_attributes", "hide_unbreakable", "hide_destroys", "hide_placed_on", "hide_dye", "hide_armor_trim", "hide_additional_tooltip"));
    private static ItemStack withFlags(Expr items, List<?> flags, Ctx c) {
        List<?> src = items.all(c);
        if (src.isEmpty()) return null;
        ItemStack st = Mc.stackOf(src.get(0)).copy();
        var display = st.getOrDefault(net.minecraft.core.component.DataComponents.TOOLTIP_DISPLAY, net.minecraft.world.item.component.TooltipDisplay.DEFAULT);
        for (Object f : flags) {
            var comps = Flags.MAP.get(String.valueOf(f).toLowerCase(Locale.ROOT).replace(' ', '_'));
            if (comps != null) for (var comp : comps) display = display.withHidden(comp, true);
        }
        st.set(net.minecraft.core.component.DataComponents.TOOLTIP_DISPLAY, display);
        return st;
    }

    private static void markIncendiary(Expr who, Ctx c, boolean on) {
        for (Entity e : Mc.entities(who, c)) { if (on) e.addTag(INCENDIARY_TAG); else e.removeTag(INCENDIARY_TAG); }
    }
    private static boolean incendiary(Expr who, Ctx c) {
        List<Entity> es = Mc.entities(who, c);
        if (es.isEmpty()) return false;
        for (Entity e : es) if (!e.entityTags().contains(INCENDIARY_TAG)) return false;
        return true;
    }
    private static final Map<String, Set<String>> PACK = Map.of(
            "accepted", Set.of("ACCEPTED"), "declined", Set.of("DECLINED"), "loaded", Set.of("SUCCESSFULLY_LOADED"),
            "downloaded", Set.of("DOWNLOADED"), "discarded", Set.of("DISCARDED"),
            "failed", Set.of("FAILED_DOWNLOAD", "FAILED_RELOAD"), "invalid", Set.of("INVALID_URL"));
    private static boolean packStateValue(Ctx c, Expr state) {
        String wanted = Types.str(state.one(c)).trim().toLowerCase(Locale.ROOT);
        Set<String> names = PACK.get(wanted);
        return names != null && names.contains(String.valueOf(c.get("state")));
    }
    private static boolean packState(Ctx c, String source) {
        String word = source.trim().toLowerCase(Locale.ROOT);
        word = word.substring(word.lastIndexOf(' ') + 1);
        Set<String> names = PACK.get(word);
        return names != null && names.contains(String.valueOf(c.get("state")));
    }
}
